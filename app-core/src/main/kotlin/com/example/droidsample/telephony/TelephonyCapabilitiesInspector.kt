@file:Suppress("DEPRECATION")

package com.example.droidsample.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Snapshot of hardware, modem, SIM slot, and radio capabilities exposed by [TelephonyManager].
 */
data class TelephonyCapabilitiesSnapshot(
    val hasTelephonyHardware: Boolean,
    val isVoiceCapable: Boolean,
    val isSmsCapable: Boolean,
    val isDataCapable: Boolean,
    val isDataEnabled: Boolean,
    val isDataConnectionAllowed: Boolean,
    val isDataRoamingEnabled: Boolean,
    val isWorldPhone: Boolean,
    val isHearingAidCompatibilitySupported: Boolean,
    val isTtyModeSupported: Boolean,
    val isRttSupported: Boolean,
    val isConcurrentVoiceAndDataSupported: Boolean,
    val isManualNetworkSelectionAllowed: Boolean,
    val activeModemCount: Int,
    val supportedModemCount: Int,
    val phoneTypeLabel: String,
    val simStateLabel: String,
    val slotSimStates: Map<Int, String>,
    val hasIccCard: Boolean,
    val callStateLabel: String,
    val dataActivityLabel: String,
    val dataNetworkType: Int,
    val voiceNetworkType: Int,
    val simOperator: String,
    val simOperatorName: String,
    val simCarrierId: Int,
    val simCarrierIdName: String,
    val visualVoicemailPackageName: String?,
    val mmsUserAgent: String?,
    val mmsUaProfUrl: String?,
    val typeAllocationCode: String?,
    val manufacturerCode: String?,
    val emergencyNumberCount: Int,
    val allowedNetworkTypesUser: Long,
    val allowedNetworkTypesCarrier: Long
)

/**
 * Inspects [TelephonyManager] device capabilities, modem counts, per-slot SIM states,
 * call/data states, carrier IDs, and hardware/MMS metadata.
 */
class TelephonyCapabilitiesInspector(private val context: Context) {

    private val telephonyManager: TelephonyManager? by lazy {
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    }

    /**
     * Checks whether the device has cellular telephony hardware feature.
     */
    fun hasTelephonyHardware(): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    }

    /**
     * Checks whether READ_PHONE_STATE permission is granted.
     */
    fun hasReadPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Returns a [TelephonyManager] instance scoped to [subscriptionId] on API 24+,
     * or the default [TelephonyManager] if unavailable.
     */
    fun forSubscription(subscriptionId: Int): TelephonyManager? {
        val tm = telephonyManager ?: return null
        return try {
            tm.createForSubscriptionId(subscriptionId)
        } catch (_: Exception) {
            tm
        }
    }

    /**
     * Collects a safe, permission- and API-guarded snapshot of [TelephonyManager] capabilities
     * for the default or specified [subscriptionId].
     */
    @SuppressLint("MissingPermission")
    fun inspectCapabilities(subscriptionId: Int? = null): TelephonyCapabilitiesSnapshot {
        val baseTm = telephonyManager
        val tm = if (subscriptionId != null && baseTm != null) {
            forSubscription(subscriptionId)
        } else {
            baseTm
        }

        val hasHardware = hasTelephonyHardware()
        if (tm == null) {
            return TelephonyCapabilitiesSnapshot(
                hasTelephonyHardware = hasHardware,
                isVoiceCapable = false,
                isSmsCapable = false,
                isDataCapable = false,
                isDataEnabled = false,
                isDataConnectionAllowed = false,
                isDataRoamingEnabled = false,
                isWorldPhone = false,
                isHearingAidCompatibilitySupported = false,
                isTtyModeSupported = false,
                isRttSupported = false,
                isConcurrentVoiceAndDataSupported = false,
                isManualNetworkSelectionAllowed = false,
                activeModemCount = 0,
                supportedModemCount = 0,
                phoneTypeLabel = "None",
                simStateLabel = "Unknown",
                slotSimStates = emptyMap(),
                hasIccCard = false,
                callStateLabel = "Idle",
                dataActivityLabel = "None",
                dataNetworkType = TelephonyManager.NETWORK_TYPE_UNKNOWN,
                voiceNetworkType = TelephonyManager.NETWORK_TYPE_UNKNOWN,
                simOperator = "",
                simOperatorName = "",
                simCarrierId = TelephonyManager.UNKNOWN_CARRIER_ID,
                simCarrierIdName = "",
                visualVoicemailPackageName = null,
                mmsUserAgent = null,
                mmsUaProfUrl = null,
                typeAllocationCode = null,
                manufacturerCode = null,
                emergencyNumberCount = 0,
                allowedNetworkTypesUser = 0L,
                allowedNetworkTypesCarrier = 0L
            )
        }

        val hasPhoneState = hasReadPhoneStatePermission()

        val activeModems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            safeCall(1) { tm.activeModemCount }
        } else {
            // [LEGACY - API 30] minSdk 24 fallback for TelephonyManager.phoneCount. Modern equivalent: activeModemCount [30+].
            safeCall(1) { tm.phoneCount }
        }

        val supportedModems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            safeCall(activeModems) { tm.supportedModemCount }
        } else {
            activeModems
        }

        val slotStates = mutableMapOf<Int, String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            for (slot in 0 until activeModems.coerceAtLeast(1)) {
                val state = safeCall(TelephonyManager.SIM_STATE_UNKNOWN) { tm.getSimState(slot) }
                slotStates[slot] = simStateToLabel(state)
            }
        }

        val simState = safeCall(TelephonyManager.SIM_STATE_UNKNOWN) { tm.simState }
        val phoneType = safeCall(TelephonyManager.PHONE_TYPE_NONE) { tm.phoneType }
        val dataActivity = safeCall(TelephonyManager.DATA_ACTIVITY_NONE) { tm.dataActivity }

        val callState = if (hasPhoneState) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                safeCall(TelephonyManager.CALL_STATE_IDLE) { tm.callStateForSubscription }
            } else {
                // [LEGACY - API 31] minSdk 24 fallback for TelephonyManager.callState. Modern equivalent: callStateForSubscription [31+].
                safeCall(TelephonyManager.CALL_STATE_IDLE) { tm.callState }
            }
        } else {
            TelephonyManager.CALL_STATE_IDLE
        }

        val dataNetworkType = if (hasPhoneState) {
            safeCall(TelephonyManager.NETWORK_TYPE_UNKNOWN) { tm.dataNetworkType }
        } else {
            TelephonyManager.NETWORK_TYPE_UNKNOWN
        }

        val voiceNetworkType = if (hasPhoneState) {
            safeCall(TelephonyManager.NETWORK_TYPE_UNKNOWN) { tm.voiceNetworkType }
        } else {
            TelephonyManager.NETWORK_TYPE_UNKNOWN
        }

        val isDataCapable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            safeCall(false) { tm.isDataCapable }
        } else {
            hasHardware
        }

        val isDataEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasPhoneState) {
            safeCall(false) { tm.isDataEnabled }
        } else {
            false
        }

        val isDataConnectionAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasPhoneState) {
            safeCall(false) { tm.isDataConnectionAllowed }
        } else {
            isDataEnabled
        }

        val isDataRoamingEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasPhoneState) {
            safeCall(false) { tm.isDataRoamingEnabled }
        } else {
            false
        }

        val isTtySupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // [LEGACY - API 28] Legacy comparison demo. Modern equivalent: TelecomManager.isTtySupported [23+/28+].
            safeCall(false) { tm.isTtyModeSupported }
        } else {
            false
        }

        val isRttSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            safeCall(false) { tm.isRttSupported }
        } else {
            false
        }

        val isConcurrentVoiceData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            safeCall(false) { tm.isConcurrentVoiceAndDataSupported }
        } else {
            false
        }

        val isManualNetAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasPhoneState) {
            safeCall(false) { tm.isManualNetworkSelectionAllowed }
        } else {
            false
        }

        val simCarrierId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            safeCall(TelephonyManager.UNKNOWN_CARRIER_ID) { tm.simCarrierId }
        } else {
            TelephonyManager.UNKNOWN_CARRIER_ID
        }

        val simCarrierIdName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            safeCall("") { tm.simCarrierIdName?.toString().orEmpty() }
        } else {
            ""
        }

        val vvmPackage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasPhoneState) {
            safeCall<String?>(null) { tm.visualVoicemailPackageName }
        } else {
            null
        }

        val tac = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            safeCall<String?>(null) { tm.typeAllocationCode }
        } else {
            null
        }

        val mfrCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // [LEGACY - API 36] Deprecated above targetSdk 34. Modern equivalent: none (restricted identifier).
            safeCall<String?>(null) { tm.manufacturerCode }
        } else {
            null
        }

        val emergencyCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            safeCall(0) { tm.emergencyNumberList.values.sumOf { it.size } }
        } else {
            0
        }

        val allowedUser = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && hasPhoneState) {
            safeCall(0L) {
                tm.getAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER)
            }
        } else {
            0L
        }

        val allowedCarrier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && hasPhoneState) {
            safeCall(0L) {
                tm.getAllowedNetworkTypesForReason(TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_CARRIER)
            }
        } else {
            0L
        }

        return TelephonyCapabilitiesSnapshot(
            hasTelephonyHardware = hasHardware,
            // [LEGACY - API 35] isVoiceCapable/isSmsCapable deprecated above targetSdk 34. Modern equivalent: PackageManager.FEATURE_TELEPHONY_CALLING/MESSAGING [33+] (isDeviceVoiceCapable/isDeviceSmsCapable [35+]).
            isVoiceCapable = safeCall(false) { tm.isVoiceCapable },
            isSmsCapable = safeCall(false) { tm.isSmsCapable },
            isDataCapable = isDataCapable,
            isDataEnabled = isDataEnabled,
            isDataConnectionAllowed = isDataConnectionAllowed,
            isDataRoamingEnabled = isDataRoamingEnabled,
            isWorldPhone = safeCall(false) { tm.isWorldPhone },
            isHearingAidCompatibilitySupported = safeCall(false) { tm.isHearingAidCompatibilitySupported },
            isTtyModeSupported = isTtySupported,
            isRttSupported = isRttSupported,
            isConcurrentVoiceAndDataSupported = isConcurrentVoiceData,
            isManualNetworkSelectionAllowed = isManualNetAllowed,
            activeModemCount = activeModems,
            supportedModemCount = supportedModems,
            phoneTypeLabel = phoneTypeToLabel(phoneType),
            simStateLabel = simStateToLabel(simState),
            slotSimStates = slotStates,
            hasIccCard = safeCall(false) { tm.hasIccCard() },
            callStateLabel = callStateToLabel(callState),
            dataActivityLabel = dataActivityToLabel(dataActivity),
            dataNetworkType = dataNetworkType,
            voiceNetworkType = voiceNetworkType,
            simOperator = safeCall("") { tm.simOperator.orEmpty() },
            simOperatorName = safeCall("") { tm.simOperatorName.orEmpty() },
            simCarrierId = simCarrierId,
            simCarrierIdName = simCarrierIdName,
            visualVoicemailPackageName = vvmPackage,
            mmsUserAgent = safeCall<String?>(null) { tm.mmsUserAgent },
            mmsUaProfUrl = safeCall<String?>(null) { tm.mmsUAProfUrl },
            typeAllocationCode = tac,
            manufacturerCode = mfrCode,
            emergencyNumberCount = emergencyCount,
            allowedNetworkTypesUser = allowedUser,
            allowedNetworkTypesCarrier = allowedCarrier
        )
    }

    /**
     * Checks whether the modem for [slotIndex] is currently enabled (API 30+).
     */
    fun isModemEnabledForSlot(slotIndex: Int): Boolean {
        val tm = telephonyManager ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return true
        return safeCall(false) { tm.isModemEnabledForSlot(slotIndex) }
    }

    /**
     * Queries the carrier restriction status asynchronously on Android 14 (API 34)+.
     * Invokes [onResult] with a human-readable status label.
     */
    fun queryCarrierRestrictionStatus(onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("Unsupported")
            return
        }
        try {
            tm.getCarrierRestrictionStatus(context.mainExecutor) { status ->
                val label = when (status) {
                    TelephonyManager.CARRIER_RESTRICTION_STATUS_NOT_RESTRICTED -> "Not Restricted"
                    TelephonyManager.CARRIER_RESTRICTION_STATUS_RESTRICTED -> "Restricted"
                    TelephonyManager.CARRIER_RESTRICTION_STATUS_RESTRICTED_TO_CALLER -> "Restricted to Caller"
                    else -> "Unknown"
                }
                onResult(label)
            }
        } catch (_: SecurityException) {
            onResult("Permission Denied")
        } catch (_: Exception) {
            onResult("Unknown")
        }
    }

    /**
     * Checks whether the device supports all [PackageManager] `FEATURE_TELEPHONY_*` flags
     * applicable to the current OS version.
     */
    fun inspectTelephonyFeatureFlags(): Map<String, Boolean> {
        val pm = context.packageManager
        val features = linkedMapOf<String, Boolean>()
        features["FEATURE_TELEPHONY"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        features["FEATURE_TELEPHONY_CDMA"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_CDMA)
        features["FEATURE_TELEPHONY_GSM"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_GSM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            features["FEATURE_TELEPHONY_EUICC"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_EUICC)
            features["FEATURE_TELEPHONY_MBMS"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MBMS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            features["FEATURE_TELEPHONY_IMS"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_IMS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            features["FEATURE_TELEPHONY_CALLING"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_CALLING)
            features["FEATURE_TELEPHONY_DATA"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_DATA)
            features["FEATURE_TELEPHONY_EUICC_MEP"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_EUICC_MEP)
            features["FEATURE_TELEPHONY_MESSAGING"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MESSAGING)
            features["FEATURE_TELEPHONY_RADIO_ACCESS"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)
            features["FEATURE_TELEPHONY_SUBSCRIPTION"] = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_SUBSCRIPTION)
        }
        return features
    }

    private fun phoneTypeToLabel(phoneType: Int): String = when (phoneType) {
        TelephonyManager.PHONE_TYPE_GSM -> "GSM"
        TelephonyManager.PHONE_TYPE_CDMA -> "CDMA"
        TelephonyManager.PHONE_TYPE_SIP -> "SIP"
        TelephonyManager.PHONE_TYPE_NONE -> "None"
        else -> "Unknown"
    }

    private fun simStateToLabel(simState: Int): String = when (simState) {
        TelephonyManager.SIM_STATE_ABSENT -> "Absent"
        TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN Required"
        TelephonyManager.SIM_STATE_PUK_REQUIRED -> "PUK Required"
        TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "Network Locked"
        TelephonyManager.SIM_STATE_READY -> "Ready"
        TelephonyManager.SIM_STATE_NOT_READY -> "Not Ready"
        TelephonyManager.SIM_STATE_PERM_DISABLED -> "Permanently Disabled"
        TelephonyManager.SIM_STATE_CARD_IO_ERROR -> "Card I/O Error"
        TelephonyManager.SIM_STATE_CARD_RESTRICTED -> "Card Restricted"
        TelephonyManager.SIM_STATE_UNKNOWN -> "Unknown"
        else -> "Unknown"
    }

    private fun callStateToLabel(callState: Int): String = when (callState) {
        TelephonyManager.CALL_STATE_IDLE -> "Idle"
        TelephonyManager.CALL_STATE_RINGING -> "Ringing"
        TelephonyManager.CALL_STATE_OFFHOOK -> "Off-Hook"
        else -> "Unknown"
    }

    private fun dataActivityToLabel(activity: Int): String = when (activity) {
        TelephonyManager.DATA_ACTIVITY_NONE -> "None"
        TelephonyManager.DATA_ACTIVITY_IN -> "In (Rx)"
        TelephonyManager.DATA_ACTIVITY_OUT -> "Out (Tx)"
        TelephonyManager.DATA_ACTIVITY_INOUT -> "In/Out (Tx+Rx)"
        TelephonyManager.DATA_ACTIVITY_DORMANT -> "Dormant"
        else -> "Unknown"
    }

    private inline fun <T> safeCall(default: T, block: () -> T): T {
        return try {
            block()
        } catch (_: SecurityException) {
            default
        } catch (_: UnsupportedOperationException) {
            default
        } catch (_: Exception) {
            default
        }
    }
}
