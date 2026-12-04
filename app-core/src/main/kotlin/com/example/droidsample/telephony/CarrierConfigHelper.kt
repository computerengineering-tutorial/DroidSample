package com.example.droidsample.telephony

import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.telephony.CarrierConfigManager
import android.telephony.SubscriptionManager

/**
 * Detailed 5G NR signal thresholds and availability flags from [CarrierConfigManager].
 */
data class NrCarrierConfig(
    val isNsaSupported: Boolean = false,
    val isSaSupported: Boolean = false,
    val ssRsrpThresholds: List<Int> = emptyList(),
    val ssRsrqThresholds: List<Int> = emptyList(),
    val ssSinrThresholds: List<Int> = emptyList()
)

/**
 * Detailed VoLTE / VoWiFi / call-setting flags from [CarrierConfigManager].
 */
data class VoiceAndWifiCallingConfig(
    val isVoLteAvailable: Boolean = false,
    val isEditableEnhanced4gLte: Boolean = false,
    val isVoWifiAvailable: Boolean = false,
    val isWfcWifiOnlySupported: Boolean = false,
    val allowMergeWifiCallsWhenVoWifiOff: Boolean = false,
    val isCallerIdSettingsVisible: Boolean = false,
    val isCallWaitingSettingsVisible: Boolean = false
)

/**
 * Summary of carrier network flags and capabilities read from [CarrierConfigManager].
 */
data class CarrierConfigSummary(
    val subId: Int,
    val isVoLteAvailable: Boolean,
    val isVoWifiAvailable: Boolean,
    val isVtAvailable: Boolean,
    val isDataRoamingAllowed: Boolean,
    val is5gNrEnabled: Boolean,
    val maxMmsSizeBytes: Int,
    val carrierProperties: Map<String, String> = emptyMap(),
    val isIdentifiedCarrier: Boolean = false,
    val alwaysShowDataRatIcon: Boolean = false,
    val nrConfig: NrCarrierConfig = NrCarrierConfig(),
    val voiceAndWifiConfig: VoiceAndWifiCallingConfig = VoiceAndWifiCallingConfig()
)

/**
 * Helper to inspect Android's [CarrierConfigManager] configuration bundles
 * for carrier-specific telephony features (VoLTE, VoWiFi / Wi-Fi calling, 5G SA/NSA, MMS limits).
 */
@Suppress("DEPRECATION")
object CarrierConfigHelper {

    /**
     * Inspects carrier configuration bundle for the given [subId] or default subscription.
     */
    fun getCarrierConfig(context: Context, subId: Int? = null): CarrierConfigSummary {
        val ccm = context.getSystemService(Context.CARRIER_CONFIG_SERVICE) as? CarrierConfigManager
        val effectiveSubId = subId ?: SubscriptionManager.getDefaultSubscriptionId()

        if (ccm == null) {
            return CarrierConfigSummary(
                subId = effectiveSubId,
                isVoLteAvailable = false,
                isVoWifiAvailable = false,
                isVtAvailable = false,
                isDataRoamingAllowed = false,
                is5gNrEnabled = false,
                maxMmsSizeBytes = 0
            )
        }

        val bundle: PersistableBundle? = try {
            if (effectiveSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                ccm.getConfigForSubId(effectiveSubId)
            } else {
                ccm.config
            }
        } catch (_: Exception) {
            null
        }

        if (bundle == null) {
            return CarrierConfigSummary(
                subId = effectiveSubId,
                isVoLteAvailable = false,
                isVoWifiAvailable = false,
                isVtAvailable = false,
                isDataRoamingAllowed = false,
                is5gNrEnabled = false,
                maxMmsSizeBytes = 0
            )
        }

        val isVoLte = bundle.getBoolean(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, false)
        val isVoWifi = bundle.getBoolean(CarrierConfigManager.KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL, false)
        val isVt = bundle.getBoolean(CarrierConfigManager.KEY_CARRIER_VT_AVAILABLE_BOOL, false)
        val isRoaming = bundle.getBoolean(CarrierConfigManager.KEY_SHOW_ROAMING_INDICATOR_BOOL, false)

        val nrConfig = parseNrCarrierConfig(bundle)
        val is5gEnabled = nrConfig.isNsaSupported || nrConfig.isSaSupported

        val voiceAndWifiConfig = parseVoiceAndWifiConfig(bundle, isVoLte, isVoWifi)

        val isIdentified = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                CarrierConfigManager.isConfigForIdentifiedCarrier(bundle)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        val alwaysShowDataRat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            bundle.getBoolean(CarrierConfigManager.KEY_ALWAYS_SHOW_DATA_RAT_ICON_BOOL, false)
        } else {
            false
        }

        val maxMms = bundle.getInt(CarrierConfigManager.KEY_MMS_MAX_MESSAGE_SIZE_INT, 0)

        val properties = mutableMapOf<String, String>()
        for (key in bundle.keySet()) {
            val value = bundle.get(key)
            if (value != null) {
                properties[key] = value.toString()
            }
        }

        return CarrierConfigSummary(
            subId = effectiveSubId,
            isVoLteAvailable = isVoLte,
            isVoWifiAvailable = isVoWifi,
            isVtAvailable = isVt,
            isDataRoamingAllowed = isRoaming,
            is5gNrEnabled = is5gEnabled,
            maxMmsSizeBytes = maxMms,
            carrierProperties = properties,
            isIdentifiedCarrier = isIdentified,
            alwaysShowDataRatIcon = alwaysShowDataRat,
            nrConfig = nrConfig,
            voiceAndWifiConfig = voiceAndWifiConfig
        )
    }

    /**
     * Reads component-scoped carrier configuration keys (e.g., `"wfc_"`, `"ims_"`, `"5g_"`)
     * for [subId] on Android 14 (API 34)+ using [CarrierConfigManager.getConfigByComponentForSubId].
     * Returns an empty map on older API levels or if unavailable.
     */
    fun getComponentConfig(
        context: Context,
        keyPrefix: String,
        subId: Int = SubscriptionManager.getDefaultSubscriptionId()
    ): Map<String, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return emptyMap()
        }
        val ccm = context.getSystemService(Context.CARRIER_CONFIG_SERVICE) as? CarrierConfigManager
            ?: return emptyMap()

        return try {
            val bundle = ccm.getConfigByComponentForSubId(keyPrefix, subId) ?: return emptyMap()
            val result = mutableMapOf<String, String>()
            for (key in bundle.keySet()) {
                bundle.get(key)?.let { result[key] = it.toString() }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun parseNrCarrierConfig(bundle: PersistableBundle): NrCarrierConfig {
        val nrAvailabilities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bundle.getIntArray(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY)
                ?.toList()
                ?: emptyList()
        } else {
            emptyList()
        }

        val isNsa = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            nrAvailabilities.contains(CarrierConfigManager.CARRIER_NR_AVAILABILITY_NSA)
        } else {
            false
        }
        val isSa = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            nrAvailabilities.contains(CarrierConfigManager.CARRIER_NR_AVAILABILITY_SA)
        } else {
            false
        }

        val ssRsrp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            bundle.getIntArray(CarrierConfigManager.KEY_5G_NR_SSRSRP_THRESHOLDS_INT_ARRAY)
                ?.toList()
                ?: emptyList()
        } else {
            emptyList()
        }
        val ssRsrq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            bundle.getIntArray(CarrierConfigManager.KEY_5G_NR_SSRSRQ_THRESHOLDS_INT_ARRAY)
                ?.toList()
                ?: emptyList()
        } else {
            emptyList()
        }
        val ssSinr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            bundle.getIntArray(CarrierConfigManager.KEY_5G_NR_SSSINR_THRESHOLDS_INT_ARRAY)
                ?.toList()
                ?: emptyList()
        } else {
            emptyList()
        }

        return NrCarrierConfig(
            isNsaSupported = isNsa,
            isSaSupported = isSa,
            ssRsrpThresholds = ssRsrp,
            ssRsrqThresholds = ssRsrq,
            ssSinrThresholds = ssSinr
        )
    }

    private fun parseVoiceAndWifiConfig(
        bundle: PersistableBundle,
        isVoLte: Boolean,
        isVoWifi: Boolean
    ): VoiceAndWifiCallingConfig {
        val editableEnhanced4g = bundle.getBoolean(
            CarrierConfigManager.KEY_EDITABLE_ENHANCED_4G_LTE_BOOL,
            false
        )
        val wfcWifiOnly = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            bundle.getBoolean(
                CarrierConfigManager.KEY_CARRIER_WFC_SUPPORTS_WIFI_ONLY_BOOL,
                false
            )
        } else {
            false
        }
        val mergeWifiWhenOff = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            bundle.getBoolean(
                CarrierConfigManager.KEY_ALLOW_MERGE_WIFI_CALLS_WHEN_VOWIFI_OFF_BOOL,
                false
            )
        } else {
            false
        }
        val callerIdVisible = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            bundle.getBoolean(
                CarrierConfigManager.KEY_ADDITIONAL_SETTINGS_CALLER_ID_VISIBILITY_BOOL,
                false
            )
        } else {
            false
        }
        val callWaitingVisible = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            bundle.getBoolean(
                CarrierConfigManager.KEY_ADDITIONAL_SETTINGS_CALL_WAITING_VISIBILITY_BOOL,
                false
            )
        } else {
            false
        }

        return VoiceAndWifiCallingConfig(
            isVoLteAvailable = isVoLte,
            isEditableEnhanced4gLte = editableEnhanced4g,
            isVoWifiAvailable = isVoWifi,
            isWfcWifiOnlySupported = wfcWifiOnly,
            allowMergeWifiCallsWhenVoWifiOff = mergeWifiWhenOff,
            isCallerIdSettingsVisible = callerIdVisible,
            isCallWaitingSettingsVisible = callWaitingVisible
        )
    }
}
