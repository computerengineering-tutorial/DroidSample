package com.example.droidsample.telephonypro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import android.telephony.CarrierConfigManager
import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.telephony.satellite.SatelliteManager
import android.telephony.satellite.SatelliteStateChangeListener
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Inspects Android 15/16 (API 35/36) Satellite & Non-Terrestrial Network (NTN) carrier
 * configuration keys and [TelephonyManager] / [ServiceState] NTN capabilities safely.
 */
class SatelliteNtnCapabilityChecker(private val context: Context) {

    private val carrierConfigManager: CarrierConfigManager? =
        context.getSystemService(CarrierConfigManager::class.java)

    private val telephonyManager: TelephonyManager? =
        context.getSystemService(TelephonyManager::class.java)

    private val _latestSnapshot = MutableStateFlow<SatelliteNtnSnapshot?>(null)
    val latestSnapshot: StateFlow<SatelliteNtnSnapshot?> = _latestSnapshot.asStateFlow()

    /**
     * Refreshes NTN / satellite capability state for [subId] and updates [latestSnapshot].
     */
    fun refresh(subId: Int = SubscriptionManager.getDefaultSubscriptionId()): SatelliteNtnSnapshot {
        val snapshot = inspect(subId)
        _latestSnapshot.value = snapshot
        return snapshot
    }

    /**
     * Inspects satellite/NTN carrier config flags and current modem NTN state for [subId].
     */
    @SuppressLint("MissingPermission")
    fun inspect(subId: Int = SubscriptionManager.getDefaultSubscriptionId()): SatelliteNtnSnapshot {
        val isApi35 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        val isApi36 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

        val bundle: PersistableBundle? = readCarrierConfigBundle(subId)

        val attachSupported: Boolean
        val entitlementSupported: Boolean
        if (isApi35 && bundle != null) {
            attachSupported = bundle.getBoolean(
                CarrierConfigManager.KEY_SATELLITE_ATTACH_SUPPORTED_BOOL,
                false
            )
            entitlementSupported = bundle.getBoolean(
                CarrierConfigManager.KEY_SATELLITE_ENTITLEMENT_SUPPORTED_BOOL,
                false
            )
        } else {
            attachSupported = false
            entitlementSupported = false
        }

        val roamingP2pSmsSupported: Boolean
        val handoverType: SatelliteEmergencyHandoverType
        if (isApi36 && bundle != null) {
            roamingP2pSmsSupported = bundle.getBoolean(
                CarrierConfigManager.KEY_SATELLITE_ROAMING_P2P_SMS_SUPPORTED_BOOL,
                false
            )
            val rawHandover = if (bundle.containsKey(
                    CarrierConfigManager.KEY_CARRIER_ROAMING_NTN_EMERGENCY_CALL_TO_SATELLITE_HANDOVER_TYPE_INT
                )
            ) {
                bundle.getInt(
                    CarrierConfigManager.KEY_CARRIER_ROAMING_NTN_EMERGENCY_CALL_TO_SATELLITE_HANDOVER_TYPE_INT
                )
            } else {
                null
            }
            handoverType = SatelliteEmergencyHandoverType.fromRaw(rawHandover)
        } else {
            roamingP2pSmsSupported = false
            handoverType = SatelliteEmergencyHandoverType.UNKNOWN
        }

        val scopedTm = telephonyManager?.createForSubscriptionId(subId)
        val isUsingNtn = readIsUsingNonTerrestrialNetwork(scopedTm)
        val signalLevel = readSignalLevel(scopedTm)
        val satelliteManagerAvailable = isSatelliteManagerAvailable()

        val error = when {
            telephonyManager == null -> "TelephonyManager is unavailable on this device."
            !hasReadPhoneStatePermission() ->
                "READ_PHONE_STATE permission missing; carrier config and ServiceState may be restricted."
            !isApi35 -> "Satellite/NTN APIs require Android 15 (API 35+)."
            else -> null
        }

        return SatelliteNtnSnapshot(
            subId = subId,
            isApi35Supported = isApi35,
            isApi36Supported = isApi36,
            isSatelliteManagerAvailable = satelliteManagerAvailable,
            satelliteAttachSupported = attachSupported,
            satelliteEntitlementSupported = entitlementSupported,
            satelliteRoamingP2pSmsSupported = roamingP2pSmsSupported,
            emergencyCallHandoverType = handoverType,
            isCurrentlyUsingNonTerrestrialNetwork = isUsingNtn,
            signalLevel = signalLevel,
            errorMessage = error
        )
    }

    /**
     * Observes live [ServiceState.isUsingNonTerrestrialNetwork] changes on API 35+.
     * Emits `false` on earlier Android versions or when required permissions are missing.
     */
    fun observeNtnAttachState(
        subId: Int = SubscriptionManager.getDefaultSubscriptionId()
    ): Flow<Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return flowOf(false)
        }
        val scopedTm = telephonyManager?.createForSubscriptionId(subId) ?: return flowOf(false)
        if (!hasReadPhoneStatePermission()) {
            return flowOf(false)
        }
        return observeNtnAttachStateApi35(scopedTm)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    @SuppressLint("MissingPermission")
    private fun observeNtnAttachStateApi35(tm: TelephonyManager): Flow<Boolean> = callbackFlow {
        val callback = object : TelephonyCallback(), TelephonyCallback.ServiceStateListener {
            override fun onServiceStateChanged(serviceState: ServiceState) {
                trySend(serviceState.isUsingNonTerrestrialNetwork)
            }
        }
        try {
            tm.registerTelephonyCallback(context.mainExecutor, callback)
        } catch (_: SecurityException) {
            trySend(false)
            close()
            return@callbackFlow
        } catch (_: Throwable) {
            trySend(false)
            close()
            return@callbackFlow
        }
        awaitClose {
            tm.unregisterTelephonyCallback(callback)
        }
    }

    /**
     * Checks whether [SatelliteManager] (`Context.SATELLITE_SERVICE`) is available on API 36+.
     */
    fun isSatelliteManagerAvailable(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        return getSatelliteManagerApi36() != null
    }

    /**
     * Observes live [SatelliteManager] enabled state via [SatelliteStateChangeListener] on API 36+.
     * Emits `null` on earlier Android versions or when [SatelliteManager] is unavailable.
     */
    fun observeSatelliteEnabledState(): Flow<Boolean?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return flowOf(null)
        }
        val manager = getSatelliteManagerApi36() ?: return flowOf(null)
        return observeSatelliteEnabledStateApi36(manager)
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun getSatelliteManagerApi36(): SatelliteManager? = try {
        context.getSystemService(SatelliteManager::class.java)
    } catch (_: Throwable) {
        null
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun observeSatelliteEnabledStateApi36(manager: SatelliteManager): Flow<Boolean?> = callbackFlow {
        val listener = SatelliteStateChangeListener { enabled ->
            trySend(enabled)
        }
        try {
            manager.registerStateChangeListener(context.mainExecutor, listener)
        } catch (_: SecurityException) {
            trySend(null)
            close()
            return@callbackFlow
        } catch (_: Throwable) {
            trySend(null)
            close()
            return@callbackFlow
        }
        awaitClose {
            try {
                manager.unregisterStateChangeListener(listener)
            } catch (_: Throwable) {
                // Ignore cleanup errors on teardown
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun readCarrierConfigBundle(subId: Int): PersistableBundle? {
        val manager = carrierConfigManager ?: return null
        if (!hasReadPhoneStatePermission()) return null
        return try {
            @Suppress("DEPRECATION")
            manager.getConfigForSubId(subId)
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun readIsUsingNonTerrestrialNetwork(tm: TelephonyManager?): Boolean {
        if (tm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return false
        }
        if (!hasReadPhoneStatePermission() || !hasLocationPermission()) {
            return false
        }
        return try {
            tm.serviceState?.isUsingNonTerrestrialNetwork == true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun readSignalLevel(tm: TelephonyManager?): Int? {
        if (tm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            tm.signalStrength?.level
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun hasReadPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
}
