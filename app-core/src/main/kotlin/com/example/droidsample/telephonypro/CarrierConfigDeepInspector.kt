package com.example.droidsample.telephonypro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import android.service.carrier.CarrierIdentifier
import android.service.carrier.CarrierMessagingClientService
import android.service.carrier.CarrierService
import android.telephony.CarrierConfigManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.telephony.ims.stub.ImsRegistrationImplBase
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Inspects [CarrierConfigManager] for VoNR, Wi-Fi Calling, Call Composer, RCS, and Satellite flags,
 * and observes live carrier configuration changes on API 34+.
 */
class CarrierConfigDeepInspector(private val context: Context) {

    private val carrierConfigManager: CarrierConfigManager? =
        context.getSystemService(CarrierConfigManager::class.java)

    private val _latestAudit = MutableStateFlow<CarrierConfigAudit?>(null)
    val latestAudit: StateFlow<CarrierConfigAudit?> = _latestAudit.asStateFlow()

    /**
     * Inspects carrier configuration for [subId] (defaults to the system default subscription ID)
     * and updates [latestAudit].
     */
    fun refresh(subId: Int = SubscriptionManager.getDefaultSubscriptionId()): CarrierConfigAudit {
        val audit = inspect(subId)
        _latestAudit.value = audit
        return audit
    }

    /**
     * Reads deep carrier configuration flags for [subId], handling missing permissions or
     * unavailable telephony hardware gracefully.
     */
    @SuppressLint("MissingPermission")
    fun inspect(subId: Int = SubscriptionManager.getDefaultSubscriptionId()): CarrierConfigAudit {
        val manager = carrierConfigManager ?: return emptyAudit(
            subId = subId,
            errorMessage = "CarrierConfigManager is unavailable on this device."
        )

        if (!hasReadPhoneStatePermission()) {
            return emptyAudit(
                subId = subId,
                errorMessage = "READ_PHONE_STATE permission is required to read CarrierConfig."
            )
        }

        val bundle: PersistableBundle = try {
            @Suppress("DEPRECATION")
            manager.getConfigForSubId(subId)
        } catch (se: SecurityException) {
            return emptyAudit(
                subId = subId,
                errorMessage = "SecurityException reading CarrierConfig: ${se.message}"
            )
        } catch (t: Throwable) {
            return emptyAudit(
                subId = subId,
                errorMessage = "Failed to read CarrierConfig: ${t.message}"
            )
        } ?: return emptyAudit(
            subId = subId,
            errorMessage = "No CarrierConfig bundle returned for subId=$subId."
        )

        val isIdentifiedCarrier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            CarrierConfigManager.isConfigForIdentifiedCarrier(bundle)
        } else {
            false
        }

        val volteAvailable = bundle.getBoolean(
            CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL,
            false
        )
        val wfcAvailable = bundle.getBoolean(
            CarrierConfigManager.KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL,
            false
        )
        val wfcDefaultMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            bundle.containsKey(CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_MODE_INT)
        ) {
            bundle.getInt(CarrierConfigManager.KEY_CARRIER_DEFAULT_WFC_IMS_MODE_INT)
        } else {
            null
        }

        val callComposerSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bundle.getBoolean(CarrierConfigManager.KEY_SUPPORTS_CALL_COMPOSER_BOOL, false)
        } else {
            false
        }

        val vonrEnabled: Boolean
        val vonrOnByDefault: Boolean
        val businessCallComposerSupported: Boolean
        val rcsConfigUrl: String?
        val useAcsForRcs: Boolean
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vonrEnabled = bundle.getBoolean(CarrierConfigManager.KEY_VONR_ENABLED_BOOL, false)
            vonrOnByDefault = bundle.getBoolean(
                CarrierConfigManager.KEY_VONR_ON_BY_DEFAULT_BOOL,
                false
            )
            businessCallComposerSupported = bundle.getBoolean(
                CarrierConfigManager.KEY_SUPPORTS_BUSINESS_CALL_COMPOSER_BOOL,
                false
            )
            rcsConfigUrl = bundle.getString(CarrierConfigManager.KEY_RCS_CONFIG_SERVER_URL_STRING)
            useAcsForRcs = bundle.getBoolean(CarrierConfigManager.KEY_USE_ACS_FOR_RCS_BOOL, false)
        } else {
            vonrEnabled = false
            vonrOnByDefault = false
            businessCallComposerSupported = false
            rcsConfigUrl = null
            useAcsForRcs = false
        }

        val satelliteAttachSupported: Boolean
        val satelliteEntitlementSupported: Boolean
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            satelliteAttachSupported = bundle.getBoolean(
                CarrierConfigManager.KEY_SATELLITE_ATTACH_SUPPORTED_BOOL,
                false
            )
            satelliteEntitlementSupported = bundle.getBoolean(
                CarrierConfigManager.KEY_SATELLITE_ENTITLEMENT_SUPPORTED_BOOL,
                false
            )
        } else {
            satelliteAttachSupported = false
            satelliteEntitlementSupported = false
        }

        return CarrierConfigAudit(
            subId = subId,
            isIdentifiedCarrier = isIdentifiedCarrier,
            volteAvailable = volteAvailable,
            vonrEnabled = vonrEnabled,
            vonrOnByDefault = vonrOnByDefault,
            wfcAvailable = wfcAvailable,
            wfcDefaultMode = wfcDefaultMode,
            callComposerSupported = callComposerSupported,
            businessCallComposerSupported = businessCallComposerSupported,
            rcsConfigUrl = rcsConfigUrl,
            useAcsForRcs = useAcsForRcs,
            satelliteAttachSupported = satelliteAttachSupported,
            satelliteEntitlementSupported = satelliteEntitlementSupported,
            rawKeysCount = bundle.keySet().size
        )
    }

    /**
     * Observes carrier configuration change callbacks on API 34+, or returns an empty flow on
     * earlier Android versions or when [CarrierConfigManager] is unavailable.
     */
    fun observeCarrierConfigChanges(): Flow<CarrierConfigChangeEvent> {
        val manager = carrierConfigManager ?: return emptyFlow()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return emptyFlow()
        }
        return observeChangesApi34(manager)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun observeChangesApi34(
        manager: CarrierConfigManager
    ): Flow<CarrierConfigChangeEvent> = callbackFlow {
        val listener = CarrierConfigManager.CarrierConfigChangeListener {
                slotIndex, subId, carrierId, specificCarrierId ->
            trySend(
                CarrierConfigChangeEvent(
                    slotIndex = slotIndex,
                    subId = subId,
                    carrierId = carrierId,
                    specificCarrierId = specificCarrierId
                )
            )
        }
        try {
            manager.registerCarrierConfigChangeListener(context.mainExecutor, listener)
        } catch (se: SecurityException) {
            close(se)
            return@callbackFlow
        }
        awaitClose {
            manager.unregisterCarrierConfigChangeListener(listener)
        }
    }

    /**
     * Inspects [CarrierService], [CarrierMessagingClientService], [CarrierIdentifier], and
     * [ImsRegistrationImplBase] capabilities for [subId].
     */
    fun inspectCarrierAndImsCapabilities(
        subId: Int = SubscriptionManager.getDefaultSubscriptionId(),
    ): CarrierAndImsSnapshot {
        val tm = (context.getSystemService(TelephonyManager::class.java))?.let { base ->
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                base.createForSubscriptionId(subId)
            } else {
                base
            }
        }
        val simOp = tm?.simOperator.orEmpty()
        val mcc = if (simOp.length >= 3) simOp.substring(0, 3) else "310"
        val mnc = if (simOp.length >= 5) simOp.substring(3) else "260"
        val spn = tm?.simOperatorName?.ifBlank { "Carrier" } ?: "Carrier"
        val simCarrierId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                tm?.simCarrierId ?: TelephonyManager.UNKNOWN_CARRIER_ID
            } catch (_: Throwable) {
                -1
            }
        } else {
            -1
        }
        val specificCarrierId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                tm?.simSpecificCarrierId ?: TelephonyManager.UNKNOWN_CARRIER_ID
            } catch (_: Throwable) {
                -1
            }
        } else {
            -1
        }

        val identifierSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val id = CarrierIdentifier(mcc, mnc, spn, null, null, null, simCarrierId, specificCarrierId)
            "${id.mcc}-${id.mnc} (${id.spn}) carrierId=${id.carrierId}, specific=${id.specificCarrierId}"
        } else {
            val id = CarrierIdentifier(mcc, mnc, spn, null, null, null)
            "${id.mcc}-${id.mnc} (${id.spn})"
        }

        val messagingClientSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val services = context.packageManager.queryIntentServices(
                Intent(TelephonyManager.ACTION_CARRIER_MESSAGING_CLIENT_SERVICE),
                0
            )
            CarrierMessagingClientService::class.java.simpleName.isNotEmpty() && services.isNotEmpty()
        } else {
            false
        }

        val imsTechSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            buildImsTechSummaryApi33()
        } else {
            "Requires API 33+"
        }

        val hasPrivileges = try {
            tm?.hasCarrierPrivileges() ?: false
        } catch (_: Throwable) {
            false
        }

        return CarrierAndImsSnapshot(
            carrierServiceInterface = CarrierService.CARRIER_SERVICE_INTERFACE,
            carrierIdentifierSummary = identifierSummary,
            carrierMessagingClientSupported = messagingClientSupported,
            imsRegistrationTechsSummary = imsTechSummary,
            hasCarrierPrivileges = hasPrivileges,
            simCarrierId = simCarrierId,
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun buildImsTechSummaryApi33(): String {
        val techs = mutableListOf(
            "NONE(${ImsRegistrationImplBase.REGISTRATION_TECH_NONE})",
            "LTE(${ImsRegistrationImplBase.REGISTRATION_TECH_LTE})",
            "IWLAN(${ImsRegistrationImplBase.REGISTRATION_TECH_IWLAN})",
            "CROSS_SIM(${ImsRegistrationImplBase.REGISTRATION_TECH_CROSS_SIM})",
            "NR(${ImsRegistrationImplBase.REGISTRATION_TECH_NR})",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            techs.add("3G(${ImsRegistrationImplBase.REGISTRATION_TECH_3G})")
        }
        return techs.joinToString(", ")
    }

    private fun hasReadPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

    private fun emptyAudit(subId: Int, errorMessage: String): CarrierConfigAudit =
        CarrierConfigAudit(
            subId = subId,
            isIdentifiedCarrier = false,
            volteAvailable = false,
            vonrEnabled = false,
            vonrOnByDefault = false,
            wfcAvailable = false,
            wfcDefaultMode = null,
            callComposerSupported = false,
            businessCallComposerSupported = false,
            rcsConfigUrl = null,
            useAcsForRcs = false,
            satelliteAttachSupported = false,
            satelliteEntitlementSupported = false,
            rawKeysCount = 0,
            errorMessage = errorMessage
        )
}
