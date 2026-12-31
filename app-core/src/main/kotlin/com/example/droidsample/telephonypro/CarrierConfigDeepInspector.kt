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
import android.telephony.data.ApnSetting
import android.telephony.data.NetworkSlicingConfig
import android.telephony.data.TrafficDescriptor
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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            close()
            return@callbackFlow
        }
        val listener = object : CarrierConfigManager.CarrierConfigChangeListener {
            override fun onCarrierConfigChanged(
                slotIndex: Int,
                subId: Int,
                carrierId: Int,
                specificCarrierId: Int
            ) {
                trySend(
                    CarrierConfigChangeEvent(
                        slotIndex = slotIndex,
                        subId = subId,
                        carrierId = carrierId,
                        specificCarrierId = specificCarrierId
                    )
                )
            }
        }
        try {
            manager.registerCarrierConfigChangeListener(context.mainExecutor, listener)
        } catch (se: SecurityException) {
            close(se)
            return@callbackFlow
        }
        awaitClose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                manager.unregisterCarrierConfigChangeListener(listener)
            }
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

    /**
     * Requests the system to reload carrier configuration for [subId] via
     * [CarrierConfigManager.notifyConfigChangedForSubId]. Requires MODIFY_PHONE_STATE or carrier privileges.
     */
    @SuppressLint("MissingPermission")
    fun notifyConfigChanged(subId: Int): Boolean {
        val manager = carrierConfigManager ?: return false
        return try {
            manager.notifyConfigChangedForSubId(subId)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Reads selected [keys] from the default subscription's carrier configuration on API 33+
     * via [CarrierConfigManager.getConfig].
     */
    @SuppressLint("MissingPermission")
    fun getConfigKeys(vararg keys: String): PersistableBundle? {
        val manager = carrierConfigManager ?: return null
        if (!hasReadPhoneStatePermission()) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                manager.getConfig(*keys)
            } else {
                @Suppress("DEPRECATION")
                manager.config
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Reads selected [keys] from [subId]'s carrier configuration on API 33+
     * via [CarrierConfigManager.getConfigForSubId].
     */
    @SuppressLint("MissingPermission")
    fun getConfigKeysForSubId(subId: Int, vararg keys: String): PersistableBundle? {
        val manager = carrierConfigManager ?: return null
        if (!hasReadPhoneStatePermission()) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                manager.getConfigForSubId(subId, *keys)
            } else {
                @Suppress("DEPRECATION")
                manager.getConfigForSubId(subId)
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Returns a catalog of [CarrierConfigManager.ACTION_*], [CarrierConfigManager.Apn],
     * [CarrierConfigManager.Gps], and [CarrierConfigManager.Ims] constants.
     */
    fun inspectCarrierConfigConstants(): Map<String, List<String>> {
        val apnConstants = listOf(
            CarrierConfigManager.Apn.KEY_PREFIX,
            CarrierConfigManager.Apn.KEY_SETTINGS_DEFAULT_PROTOCOL_STRING,
            CarrierConfigManager.Apn.KEY_SETTINGS_DEFAULT_ROAMING_PROTOCOL_STRING,
            CarrierConfigManager.Apn.PROTOCOL_IPV4,
            CarrierConfigManager.Apn.PROTOCOL_IPV4V6,
            CarrierConfigManager.Apn.PROTOCOL_IPV6
        )

        val gpsConstants = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            listOf(
                CarrierConfigManager.Gps.KEY_PREFIX,
                CarrierConfigManager.Gps.KEY_PERSIST_LPP_MODE_BOOL,
                CarrierConfigManager.Gps.KEY_ENABLE_NI_SUPL_MESSAGE_INJECTION_BOOL
            )
        } else {
            listOf(
                CarrierConfigManager.Gps.KEY_PREFIX,
                CarrierConfigManager.Gps.KEY_PERSIST_LPP_MODE_BOOL
            )
        }

        val imsConstants = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(CarrierConfigManager.Ims.KEY_CAPABILITY_TYPE_CALL_COMPOSER_INT_ARRAY)
                add(CarrierConfigManager.Ims.KEY_CAPABILITY_TYPE_OPTIONS_UCE_INT_ARRAY)
                add(CarrierConfigManager.Ims.KEY_CAPABILITY_TYPE_PRESENCE_UCE_INT_ARRAY)
                add(CarrierConfigManager.Ims.KEY_CAPABILITY_TYPE_SMS_INT_ARRAY)
                add(CarrierConfigManager.Ims.KEY_CAPABILITY_TYPE_UT_INT_ARRAY)
                add(CarrierConfigManager.Ims.KEY_CAPABILITY_TYPE_VIDEO_INT_ARRAY)
                add(CarrierConfigManager.Ims.KEY_CAPABILITY_TYPE_VOICE_INT_ARRAY)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add("E911_RTCP_INACTIVITY=${CarrierConfigManager.Ims.E911_RTCP_INACTIVITY_ON_CONNECTED}")
                add("E911_RTP_INACTIVITY=${CarrierConfigManager.Ims.E911_RTP_INACTIVITY_ON_CONNECTED}")
                add("GEO_EMERG_CELL=${CarrierConfigManager.Ims.GEOLOCATION_PIDF_FOR_EMERGENCY_ON_CELLULAR}")
                add("GEO_EMERG_WIFI=${CarrierConfigManager.Ims.GEOLOCATION_PIDF_FOR_EMERGENCY_ON_WIFI}")
                add("GEO_NON_EMERG_CELL=${CarrierConfigManager.Ims.GEOLOCATION_PIDF_FOR_NON_EMERGENCY_ON_CELLULAR}")
                add("GEO_NON_EMERG_WIFI=${CarrierConfigManager.Ims.GEOLOCATION_PIDF_FOR_NON_EMERGENCY_ON_WIFI}")
                add("IPSEC_AUTH_MD5=${CarrierConfigManager.Ims.IPSEC_AUTHENTICATION_ALGORITHM_HMAC_MD5}")
                add("IPSEC_AUTH_SHA1=${CarrierConfigManager.Ims.IPSEC_AUTHENTICATION_ALGORITHM_HMAC_SHA1}")
                add("IPSEC_ENC_AES_CBC=${CarrierConfigManager.Ims.IPSEC_ENCRYPTION_ALGORITHM_AES_CBC}")
                add("IPSEC_ENC_DES_EDE3_CBC=${CarrierConfigManager.Ims.IPSEC_ENCRYPTION_ALGORITHM_DES_EDE3_CBC}")
                add("IPSEC_ENC_NULL=${CarrierConfigManager.Ims.IPSEC_ENCRYPTION_ALGORITHM_NULL}")
            }
        }

        val actionConstants = listOf(
            CarrierConfigManager.ACTION_CARRIER_CONFIG_CHANGED
        )

        return mapOf(
            "actions" to actionConstants,
            "apn" to apnConstants,
            "gps" to gpsConstants,
            "ims" to imsConstants
        )
    }

    /**
     * Extracts extended [ApnSetting] fields (API 28+, proxy string API 29+, isAlwaysOn API 35+).
     */
    fun inspectApnSettingDetails(apnSetting: ApnSetting): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return "Requires API 28+"
        val proxyAddressString = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            apnSetting.proxyAddressAsString
        } else {
            null
        }
        val alwaysOn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            apnSetting.isAlwaysOn
        } else {
            null
        }
        return "id=${apnSetting.id}, " +
            "operator=${apnSetting.operatorNumeric}, " +
            "networkTypeBitmask=${apnSetting.networkTypeBitmask}, " +
            "proxy=$proxyAddressString:${apnSetting.proxyPort}, " +
            "roamingProtocol=${apnSetting.roamingProtocol}, " +
            "alwaysOn=$alwaysOn"
    }

    /**
     * Builds a sample [ApnSetting] exercising `setProxyPort(Int)` (API 28+),
     * `setProxyAddress(String)` (API 29+), and `setAlwaysOn(Boolean)` (API 35+).
     */
    fun buildSampleApnSetting(
        entryName: String = "SampleAPN",
        apnName: String = "internet",
        proxyAddress: String = "10.0.0.1",
        proxyPort: Int = 8080,
        alwaysOn: Boolean = false
    ): ApnSetting? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            val builder = ApnSetting.Builder()
                .setEntryName(entryName)
                .setApnName(apnName)
                .setProxyPort(proxyPort)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setProxyAddress(proxyAddress)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                builder.setAlwaysOn(alwaysOn)
            }
            builder.build()
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Constructs an empty [NetworkSlicingConfig] on API 31+.
     */
    fun buildEmptyNetworkSlicingConfig(): NetworkSlicingConfig? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return try {
            NetworkSlicingConfig()
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Builds a sample [TrafficDescriptor] using [TrafficDescriptor.Builder] on API 31+.
     */
    fun buildSampleTrafficDescriptor(
        dnn: String = "internet",
        osAppId: ByteArray = byteArrayOf(0x01, 0x02, 0x03)
    ): TrafficDescriptor? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return try {
            TrafficDescriptor.Builder()
                .setDataNetworkName(dnn)
                .setOsAppId(osAppId)
                .build()
        } catch (_: Throwable) {
            null
        }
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
