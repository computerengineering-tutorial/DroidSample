@file:Suppress("DEPRECATION")

package com.example.droidsample.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.OutcomeReceiver
import android.os.ParcelUuid
import android.os.PersistableBundle
import android.telecom.PhoneAccountHandle
import android.telephony.AccessNetworkConstants
import android.telephony.AvailableNetworkInfo
import android.telephony.BarringInfo
import android.telephony.CellIdentity
import android.telephony.CellIdentityCdma
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityTdscdma
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoNr
import android.telephony.CellLocation
import android.telephony.CellSignalStrengthCdma
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthTdscdma
import android.telephony.ClosedSubscriberGroupInfo
import android.telephony.DataFailCause
import android.telephony.DisconnectCause as TelephonyDisconnectCause
import android.telephony.NetworkRegistrationInfo
import android.telephony.NetworkScan
import android.telephony.NetworkScanRequest
import android.telephony.PhysicalChannelConfig
import android.telephony.PreciseDataConnectionState
import android.telephony.RadioAccessSpecifier
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.SignalStrengthUpdateRequest
import android.telephony.SignalThresholdInfo
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.SubscriptionPlan
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import android.telephony.TelephonyScanManager
import android.telephony.UiccCardInfo
import android.telephony.UiccPortInfo
import android.telephony.VisualVoicemailSmsFilterSettings
import android.telephony.data.ApnSetting
import android.telephony.data.NetworkSliceInfo
import android.telephony.data.NetworkSlicingConfig
import android.telephony.data.RouteSelectionDescriptor
import android.telephony.data.TrafficDescriptor
import android.telephony.data.UrspRule
import android.telephony.ims.ImsManager
import android.telephony.ims.ImsRegistrationAttributes
import android.telephony.ims.ImsStateCallback
import android.telephony.ims.ProvisioningManager
import android.telephony.ims.RcsUceAdapter
import android.telephony.ims.RegistrationManager
import android.telephony.ims.feature.MmTelFeature
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.InetAddress
import java.nio.file.Path
import java.time.Period
import java.time.ZonedDateTime
import java.util.function.Consumer

/**
 * Snapshot of read-only extended [TelephonyManager] diagnostics across API levels 24–36.
 */
data class TelephonyExtendedSnapshot(
    val canChangeDtmfToneLength: String = "N/A",
    val doesSwitchMultiSimConfigTriggerReboot: String = "N/A",
    val callComposerStatus: String = "N/A",
    val cardIdForDefaultEuicc: String = "N/A",
    val carrierConfigSummary: String = "N/A",
    val carrierIdFromSimMccMnc: String = "N/A",
    val cellLocationSummary: String = "N/A",
    val deviceSoftwareVersion: String = "N/A",
    val equivalentHomePlmns: String = "N/A",
    val forbiddenPlmns: String = "N/A",
    val groupIdLevel1: String = "N/A",
    val manualNetworkSelectionPlmn: String = "N/A",
    val maximumCallComposerPictureSize: String = "N/A",
    val nai: String = "N/A",
    val networkSelectionMode: String = "N/A",
    val networkSpecifier: String = "N/A",
    val phoneAccountHandleSummary: String = "N/A",
    val preferredOpportunisticDataSub: String = "N/A",
    val primaryImei: String = "N/A",
    val simSpecificCarrierId: String = "N/A",
    val simSpecificCarrierIdName: String = "N/A",
    val voiceMailAlphaTag: String = "N/A",
    val voiceMailNumber: String = "N/A",
    val isDataEnabledForUserReason: String = "N/A",
    val isDeviceSmsCapable: String = "N/A",
    val isDeviceVoiceCapable: String = "N/A",
    val isRadioInterfaceCapSupported: String = "N/A",
    val isPremiumCapAvailable: String = "N/A"
)

/**
 * Provides safe, API-guarded wrappers for all extended [TelephonyManager] diagnostic,
 * voicemail, ICC/APDU, call composer, slicing, and configuration APIs.
 */
class TelephonyExtendedApiManager(private val context: Context) {

    private val telephonyManager: TelephonyManager? by lazy {
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    }

    /**
     * Collects a safe diagnostic snapshot of all read-only extended [TelephonyManager] APIs.
     */
    fun inspectAll(): TelephonyExtendedSnapshot {
        return TelephonyExtendedSnapshot(
            canChangeDtmfToneLength = canChangeDtmfToneLength(),
            doesSwitchMultiSimConfigTriggerReboot = doesSwitchMultiSimConfigTriggerReboot(),
            callComposerStatus = getCallComposerStatus(),
            cardIdForDefaultEuicc = getCardIdForDefaultEuicc(),
            carrierConfigSummary = getCarrierConfig(),
            carrierIdFromSimMccMnc = getCarrierIdFromSimMccMnc(),
            cellLocationSummary = getCellLocation(),
            deviceSoftwareVersion = getDeviceSoftwareVersion(),
            equivalentHomePlmns = getEquivalentHomePlmns(),
            forbiddenPlmns = getForbiddenPlmns(),
            groupIdLevel1 = getGroupIdLevel1(),
            manualNetworkSelectionPlmn = getManualNetworkSelectionPlmn(),
            maximumCallComposerPictureSize = getMaximumCallComposerPictureSize(),
            nai = getNai(),
            networkSelectionMode = getNetworkSelectionMode(),
            networkSpecifier = getNetworkSpecifier(),
            phoneAccountHandleSummary = getPhoneAccountHandleSummary(),
            preferredOpportunisticDataSub = getPreferredOpportunisticDataSubscription(),
            primaryImei = getPrimaryImei(),
            simSpecificCarrierId = getSimSpecificCarrierId(),
            simSpecificCarrierIdName = getSimSpecificCarrierIdName(),
            voiceMailAlphaTag = getVoiceMailAlphaTag(),
            voiceMailNumber = getVoiceMailNumber(),
            isDataEnabledForUserReason = isDataEnabledForReason(TelephonyManager.DATA_ENABLED_REASON_USER),
            isDeviceSmsCapable = isDeviceSmsCapable(),
            isDeviceVoiceCapable = isDeviceVoiceCapable(),
            isRadioInterfaceCapSupported = isRadioInterfaceCapabilitySupported(),
            isPremiumCapAvailable = isPremiumCapabilityAvailableForPurchase()
        )
    }

    /**
     * Checks whether the device can change DTMF tone length ([TelephonyManager.canChangeDtmfToneLength]).
     */
    fun canChangeDtmfToneLength(): String = safeExec("canChangeDtmfToneLength") { tm ->
        tm.canChangeDtmfToneLength().toString()
    }

    /**
     * Checks whether switching multi-SIM config triggers a reboot (API 29+).
     */
    fun doesSwitchMultiSimConfigTriggerReboot(): String = safeExec("doesSwitchMultiSimConfigTriggerReboot") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tm.doesSwitchMultiSimConfigTriggerReboot().toString()
        } else {
            "Requires API 29+"
        }
    }

    /**
     * Returns the current call composer status (API 31+).
     */
    @SuppressLint("MissingPermission")
    fun getCallComposerStatus(): String = safeExec("getCallComposerStatus") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            when (tm.callComposerStatus) {
                TelephonyManager.CALL_COMPOSER_STATUS_ON -> "ON"
                TelephonyManager.CALL_COMPOSER_STATUS_OFF -> "OFF"
                else -> "Unknown (${tm.callComposerStatus})"
            }
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Returns the card ID for the default eUICC (API 29+).
     */
    fun getCardIdForDefaultEuicc(): String = safeExec("getCardIdForDefaultEuicc") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tm.cardIdForDefaultEuicc.toString()
        } else {
            "Requires API 29+"
        }
    }

    /**
     * Reads the carrier configuration [PersistableBundle] size and key sample (API 26+).
     */
    @SuppressLint("MissingPermission")
    fun getCarrierConfig(): String = safeExec("getCarrierConfig") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val bundle: PersistableBundle? = tm.carrierConfig
            if (bundle == null) "null" else "${bundle.size()} keys"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Returns the carrier ID derived from SIM MCC+MNC (API 29+).
     */
    fun getCarrierIdFromSimMccMnc(): String = safeExec("getCarrierIdFromSimMccMnc") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tm.carrierIdFromSimMccMnc.toString()
        } else {
            "Requires API 29+"
        }
    }

    /**
     * Returns the current [CellLocation] summary (deprecated in API 26).
     */
    @SuppressLint("MissingPermission")
    fun getCellLocation(): String = safeExec("getCellLocation") { tm ->
        val loc: CellLocation? = tm.cellLocation
        loc?.toString() ?: "null"
    }

    /**
     * Returns the device software version (IMEI/SV).
     */
    @SuppressLint("MissingPermission")
    fun getDeviceSoftwareVersion(): String = safeExec("getDeviceSoftwareVersion") { tm ->
        tm.deviceSoftwareVersion ?: "null"
    }

    /**
     * Returns equivalent home PLMNs from the SIM (API 30+).
     */
    @SuppressLint("MissingPermission")
    fun getEquivalentHomePlmns(): String = safeExec("getEquivalentHomePlmns") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val list = tm.equivalentHomePlmns
            if (list.isEmpty()) "[]" else list.joinToString(", ")
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Returns the forbidden PLMNs stored on the USIM (API 26+).
     */
    @SuppressLint("MissingPermission")
    fun getForbiddenPlmns(): String = safeExec("getForbiddenPlmns") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tm.forbiddenPlmns?.joinToString(", ")?.ifEmpty { "[]" } ?: "null"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Returns Group Identifier Level 1 (GID1) for a GSM phone.
     */
    @SuppressLint("MissingPermission")
    fun getGroupIdLevel1(): String = safeExec("getGroupIdLevel1") { tm ->
        tm.groupIdLevel1 ?: "null"
    }

    /**
     * Returns the manual network selection PLMN (API 30+).
     */
    @SuppressLint("MissingPermission")
    fun getManualNetworkSelectionPlmn(): String = safeExec("getManualNetworkSelectionPlmn") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tm.manualNetworkSelectionPlmn.ifEmpty { "(none)" }
        } else {
            "Requires API 30+"
        }
    }

    /**
     * Returns the maximum allowed call composer picture size in bytes (API 31+).
     */
    fun getMaximumCallComposerPictureSize(): String = safeExec("getMaximumCallComposerPictureSize") { _ ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "${TelephonyManager.getMaximumCallComposerPictureSize()} bytes"
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Returns the Network Access Identifier (NAI) (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun getNai(): String = safeExec("getNai") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            tm.nai ?: "null"
        } else {
            "Requires API 28+"
        }
    }

    /**
     * Returns the current network selection mode (API 30+).
     */
    @SuppressLint("MissingPermission")
    fun getNetworkSelectionMode(): String = safeExec("getNetworkSelectionMode") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when (tm.networkSelectionMode) {
                TelephonyManager.NETWORK_SELECTION_MODE_AUTO -> "Auto"
                TelephonyManager.NETWORK_SELECTION_MODE_MANUAL -> "Manual"
                else -> "Unknown (${tm.networkSelectionMode})"
            }
        } else {
            "Requires API 30+"
        }
    }

    /**
     * Returns the network specifier for the default subscription (API 26+).
     */
    fun getNetworkSpecifier(): String = safeExec("getNetworkSpecifier") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tm.networkSpecifier ?: "null"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Returns the [PhoneAccountHandle] associated with this [TelephonyManager] (API 31+),
     * or null if unavailable.
     */
    fun getPhoneAccountHandle(): PhoneAccountHandle? {
        val tm = telephonyManager ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                tm.phoneAccountHandle
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    /**
     * Returns a formatted summary of [TelephonyManager.getPhoneAccountHandle] (API 31+).
     */
    fun getPhoneAccountHandleSummary(): String = safeExec("getPhoneAccountHandle") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            tm.phoneAccountHandle?.let { "${it.componentName.shortClassName} (${it.id})" } ?: "null"
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Returns the preferred opportunistic data subscription ID (API 29+).
     */
    @SuppressLint("MissingPermission")
    fun getPreferredOpportunisticDataSubscription(): String = safeExec("getPreferredOpportunisticDataSubscription") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tm.preferredOpportunisticDataSubscription.toString()
        } else {
            "Requires API 29+"
        }
    }

    /**
     * Returns the device primary IMEI (API 33+).
     */
    @SuppressLint("MissingPermission")
    fun getPrimaryImei(): String = safeExec("getPrimaryImei") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            tm.primaryImei
        } else {
            "Requires API 34+"
        }
    }

    /**
     * Returns the SIM-specific carrier ID (API 29+).
     */
    fun getSimSpecificCarrierId(): String = safeExec("getSimSpecificCarrierId") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tm.simSpecificCarrierId.toString()
        } else {
            "Requires API 29+"
        }
    }

    /**
     * Returns the SIM-specific carrier ID name (API 29+).
     */
    fun getSimSpecificCarrierIdName(): String = safeExec("getSimSpecificCarrierIdName") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tm.simSpecificCarrierIdName?.toString() ?: "null"
        } else {
            "Requires API 29+"
        }
    }

    /**
     * Returns the alphabetic identifier associated with the voicemail number.
     */
    @SuppressLint("MissingPermission")
    fun getVoiceMailAlphaTag(): String = safeExec("getVoiceMailAlphaTag") { tm ->
        tm.voiceMailAlphaTag ?: "null"
    }

    /**
     * Returns the voice mail number.
     */
    @SuppressLint("MissingPermission")
    fun getVoiceMailNumber(): String = safeExec("getVoiceMailNumber") { tm ->
        tm.voiceMailNumber ?: "null"
    }

    /**
     * Checks whether mobile data is enabled for the given [reason] (API 31+).
     */
    @SuppressLint("MissingPermission")
    fun isDataEnabledForReason(reason: Int): String = safeExec("isDataEnabledForReason") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            tm.isDataEnabledForReason(reason).toString()
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Checks whether the device hardware/software is SMS-capable (API 34+).
     */
    fun isDeviceSmsCapable(): String = safeExec("isDeviceSmsCapable") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            tm.isDeviceSmsCapable.toString()
        } else {
            "Requires API 35+"
        }
    }

    /**
     * Checks whether the device hardware/software is voice-capable (API 35+).
     */
    fun isDeviceVoiceCapable(): String = safeExec("isDeviceVoiceCapable") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            tm.isDeviceVoiceCapable.toString()
        } else {
            "Requires API 35+"
        }
    }

    /**
     * Checks whether a given [number] is recognized as an emergency number (API 29+).
     */
    fun isEmergencyNumber(number: String): String = safeExec("isEmergencyNumber") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "$number -> ${tm.isEmergencyNumber(number)}"
        } else {
            "Requires API 29+"
        }
    }

    /**
     * Checks whether a radio interface capability is supported (API 30+).
     */
    @SuppressLint("MissingPermission")
    fun isRadioInterfaceCapabilitySupported(
        capability: String = TelephonyManager.CAPABILITY_SLICING_CONFIG_SUPPORTED
    ): String = safeExec("isRadioInterfaceCapabilitySupported") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            tm.isRadioInterfaceCapabilitySupported(capability).toString()
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Checks whether a premium capability is available for purchase (API 34+).
     */
    fun isPremiumCapabilityAvailableForPurchase(
        capability: Int = TelephonyManager.PREMIUM_CAPABILITY_PRIORITIZE_LATENCY
    ): String = safeExec("isPremiumCapabilityAvailableForPurchase") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            tm.isPremiumCapabilityAvailableForPurchase(capability).toString()
        } else {
            "Requires API 34+"
        }
    }

    // --- PhoneAccountHandle & Voicemail APIs ---

    private fun resolveAccountHandle(): PhoneAccountHandle {
        return getPhoneAccountHandle() ?: PhoneAccountHandle(
            ComponentName(context.packageName, "${context.packageName}.MainActivity"),
            "default"
        )
    }

    /**
     * Creates a [TelephonyManager] scoped to a [PhoneAccountHandle] (API 26+).
     */
    fun createForPhoneAccountHandle(): String = safeExec("createForPhoneAccountHandle") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val scoped = tm.createForPhoneAccountHandle(resolveAccountHandle())
            if (scoped != null) "Created scoped TelephonyManager" else "Returned null"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Returns the voicemail ringtone URI for the resolved [PhoneAccountHandle].
     */
    fun getVoicemailRingtoneUri(): String = safeExec("getVoicemailRingtoneUri") { tm ->
        tm.getVoicemailRingtoneUri(resolveAccountHandle())?.toString() ?: "null"
    }

    /**
     * Checks whether voicemail vibration is enabled for the resolved [PhoneAccountHandle].
     */
    fun isVoicemailVibrationEnabled(): String = safeExec("isVoicemailVibrationEnabled") { tm ->
        tm.isVoicemailVibrationEnabled(resolveAccountHandle()).toString()
    }

    /**
     * Sets the voicemail ringtone URI for the resolved [PhoneAccountHandle].
     */
    fun setVoicemailRingtoneUri(uriString: String?): String = safeExec("setVoicemailRingtoneUri") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val uri = uriString?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            tm.setVoicemailRingtoneUri(resolveAccountHandle(), uri)
            "Voicemail ringtone URI updated"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Sets voicemail vibration enabled state for the resolved [PhoneAccountHandle] (API 26+).
     */
    fun setVoicemailVibrationEnabled(enabled: Boolean): String = safeExec("setVoicemailVibrationEnabled") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tm.setVoicemailVibrationEnabled(resolveAccountHandle(), enabled)
            "Voicemail vibration set to $enabled"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Sets the voicemail number and alpha tag.
     */
    fun setVoiceMailNumber(alphaTag: String, number: String): String = safeExec("setVoiceMailNumber") { tm ->
        val ok = tm.setVoiceMailNumber(alphaTag, number)
        "setVoiceMailNumber -> $ok"
    }

    /**
     * Sends a visual voicemail SMS (API 26+).
     */
    fun sendVisualVoicemailSms(
        number: String,
        port: Int,
        text: String,
        sentIntent: PendingIntent? = null
    ): String = safeExec("sendVisualVoicemailSms") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tm.sendVisualVoicemailSms(number, port, text, sentIntent)
            "Visual voicemail SMS dispatched"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Sets visual voicemail SMS filter settings (API 26+).
     */
    fun setVisualVoicemailSmsFilterSettings(clientPrefix: String = "//VVM"): String =
        safeExec("setVisualVoicemailSmsFilterSettings") { tm ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val settings = VisualVoicemailSmsFilterSettings.Builder()
                    .setClientPrefix(clientPrefix)
                    .build()
                tm.setVisualVoicemailSmsFilterSettings(settings)
                "Filter settings updated (prefix=$clientPrefix)"
            } else {
                "Requires API 26+"
            }
        }

    // --- Async, Network Slicing, Cell Update, Call Composer & Premium APIs ---

    /**
     * Queries the current 5G network slicing configuration asynchronously (API 31+).
     */
    fun getNetworkSlicingConfiguration(onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onResult("Requires API 31+")
            return
        }
        try {
            tm.getNetworkSlicingConfiguration(
                context.mainExecutor,
                object : OutcomeReceiver<NetworkSlicingConfig, TelephonyManager.NetworkSlicingException> {
                    override fun onResult(result: NetworkSlicingConfig) {
                        onResult(formatNetworkSlicingConfig(result))
                    }

                    override fun onError(error: TelephonyManager.NetworkSlicingException) {
                        onResult("Error: ${error.message}")
                    }
                }
            )
        } catch (t: Throwable) {
            onResult("Blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Requests a fresh cell info update from the modem asynchronously (API 29+).
     */
    @SuppressLint("MissingPermission")
    fun requestCellInfoUpdate(onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onResult("Requires API 29+")
            return
        }
        try {
            tm.requestCellInfoUpdate(
                context.mainExecutor,
                object : TelephonyManager.CellInfoCallback() {
                    override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                        onResult("Updated ${cellInfo.size} cell(s)")
                    }

                    override fun onError(errorCode: Int, detail: Throwable?) {
                        onResult("Error code $errorCode: ${detail?.message}")
                    }
                }
            )
        } catch (t: Throwable) {
            onResult("Blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Requests purchase of a premium capability asynchronously (API 34+).
     */
    fun purchasePremiumCapability(
        capability: Int = TelephonyManager.PREMIUM_CAPABILITY_PRIORITIZE_LATENCY,
        onResult: (String) -> Unit
    ) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("Requires API 34+")
            return
        }
        try {
            tm.purchasePremiumCapability(
                capability,
                context.mainExecutor,
                Consumer { status -> onResult("Purchase result code: $status") }
            )
        } catch (t: Throwable) {
            onResult("Blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Uploads a sample call composer picture asynchronously (API 31+).
     */
    fun uploadCallComposerPicture(onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onResult("Requires API 31+")
            return
        }
        try {
            val sampleBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
            tm.uploadCallComposerPicture(
                ByteArrayInputStream(sampleBytes),
                "image/jpeg",
                context.mainExecutor,
                object : OutcomeReceiver<ParcelUuid, TelephonyManager.CallComposerException> {
                    override fun onResult(result: ParcelUuid) {
                        onResult("Uploaded UUID: $result")
                    }

                    override fun onError(error: TelephonyManager.CallComposerException) {
                        onResult("Upload error ${error.errorCode}: ${error.message}")
                    }
                }
            )
        } catch (t: Throwable) {
            onResult("Blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Sets call composer status (API 31+).
     */
    fun setCallComposerStatus(enabled: Boolean): String = safeExec("setCallComposerStatus") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val status = if (enabled) {
                TelephonyManager.CALL_COMPOSER_STATUS_ON
            } else {
                TelephonyManager.CALL_COMPOSER_STATUS_OFF
            }
            tm.setCallComposerStatus(status)
            "Call composer status set to ${if (enabled) "ON" else "OFF"}"
        } else {
            "Requires API 31+"
        }
    }

    // --- ICC / APDU & Dialer APIs ---

    /**
     * Requests ICC authentication challenge response (API 24+).
     */
    fun getIccAuthentication(
        appType: Int = TelephonyManager.APPTYPE_USIM,
        authType: Int = TelephonyManager.AUTHTYPE_EAP_AKA,
        data: String = "AAAA"
    ): String = safeExec("getIccAuthentication") { tm ->
        tm.getIccAuthentication(appType, authType, data) ?: "null"
    }

    /**
     * Exchanges low-level SIM I/O commands with the ICC.
     */
    fun iccExchangeSimIO(
        fileId: Int = 0x2FE2,
        command: Int = 0xB0,
        p1: Int = 0,
        p2: Int = 0,
        p3: Int = 10,
        filePath: String? = "3F00"
    ): String = safeExec("iccExchangeSimIO") { tm ->
        val result = tm.iccExchangeSimIO(fileId, command, p1, p2, p3, filePath)
        "Response ${result.size} bytes"
    }

    /**
     * Transmits an APDU command over the ICC basic logical channel.
     */
    fun iccTransmitApduBasicChannel(
        cla: Int = 0x00,
        instruction: Int = 0xA4,
        p1: Int = 0x00,
        p2: Int = 0x04,
        p3: Int = 0x00,
        data: String? = null
    ): String = safeExec("iccTransmitApduBasicChannel") { tm ->
        tm.iccTransmitApduBasicChannel(cla, instruction, p1, p2, p3, data) ?: "null"
    }

    /**
     * Sends a CAT/STK envelope command to the UICC and returns status.
     */
    fun sendEnvelopeWithStatus(content: String = "D3070202010180"): String =
        safeExec("sendEnvelopeWithStatus") { tm ->
            tm.sendEnvelopeWithStatus(content) ?: "null"
        }

    /**
     * Sends a dialer special code (e.g., *#*#4636#*#*) (API 26+).
     */
    fun sendDialerSpecialCode(inputCode: String = "4636"): String =
        safeExec("sendDialerSpecialCode") { tm ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                tm.sendDialerSpecialCode(inputCode)
                "Special code '$inputCode' sent"
            } else {
                "Requires API 26+"
            }
        }

    // --- Network, Data & Multi-SIM Configuration APIs ---

    /**
     * Enables or disables mobile data (API 26+, deprecated in API 31).
     */
    fun setDataEnabled(enabled: Boolean): String = safeExec("setDataEnabled") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tm.setDataEnabled(enabled)
            "setDataEnabled($enabled) invoked"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Enables or disables mobile data for a specific reason (API 31+).
     */
    fun setDataEnabledForReason(
        reason: Int = TelephonyManager.DATA_ENABLED_REASON_USER,
        enabled: Boolean
    ): String = safeExec("setDataEnabledForReason") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            tm.setDataEnabledForReason(reason, enabled)
            "setDataEnabledForReason($reason, $enabled) invoked"
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Sets allowed network types bitmask for a specific reason (API 31+).
     */
    fun setAllowedNetworkTypesForReason(
        reason: Int = TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER,
        allowedTypes: Long = TelephonyManager.NETWORK_TYPE_BITMASK_LTE or TelephonyManager.NETWORK_TYPE_BITMASK_NR
    ): String = safeExec("setAllowedNetworkTypesForReason") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            tm.setAllowedNetworkTypesForReason(reason, allowedTypes)
            "Allowed network types updated"
        } else {
            "Requires API 33+"
        }
    }

    /**
     * Sets network selection mode to automatic (API 28+).
     */
    fun setNetworkSelectionModeAutomatic(): String = safeExec("setNetworkSelectionModeAutomatic") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            tm.setNetworkSelectionModeAutomatic()
            "Automatic network selection requested"
        } else {
            "Requires API 28+"
        }
    }

    /**
     * Sets network selection mode to manual for [operatorNumeric] (API 28+).
     */
    fun setNetworkSelectionModeManual(
        operatorNumeric: String = "310260",
        persistSelection: Boolean = false
    ): String = safeExec("setNetworkSelectionModeManual") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ok = tm.setNetworkSelectionModeManual(operatorNumeric, persistSelection)
            "Manual selection ($operatorNumeric) -> $ok"
        } else {
            "Requires API 28+"
        }
    }

    /**
     * Sets preferred network type to global (deprecated in API 28).
     */
    fun setPreferredNetworkTypeToGlobal(): String = safeExec("setPreferredNetworkTypeToGlobal") { tm ->
        val ok = tm.setPreferredNetworkTypeToGlobal()
        "setPreferredNetworkTypeToGlobal -> $ok"
    }

    /**
     * Sets the preferred opportunistic data subscription asynchronously (API 29+).
     */
    fun setPreferredOpportunisticDataSubscription(
        subId: Int,
        needValidation: Boolean = false,
        onResult: (String) -> Unit
    ) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onResult("Requires API 29+")
            return
        }
        try {
            tm.setPreferredOpportunisticDataSubscription(
                subId,
                needValidation,
                context.mainExecutor,
                Consumer { status -> onResult("Set opportunistic sub ($subId) -> status $status") }
            )
        } catch (t: Throwable) {
            onResult("Blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Updates the forbidden PLMNs list on the SIM (API 30+).
     */
    fun setForbiddenPlmns(fplmns: List<String> = emptyList()): String = safeExec("setForbiddenPlmns") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val count = tm.setForbiddenPlmns(fplmns)
            "setForbiddenPlmns -> $count"
        } else {
            "Requires API 30+"
        }
    }

    /**
     * Sets the Line 1 alpha tag and phone number for display.
     */
    fun setLine1NumberForDisplay(alphaTag: String?, number: String?): String =
        safeExec("setLine1NumberForDisplay") { tm ->
            val ok = tm.setLine1NumberForDisplay(alphaTag, number)
            "setLine1NumberForDisplay -> $ok"
        }

    /**
     * Overrides the operator brand string.
     */
    fun setOperatorBrandOverride(brand: String?): String = safeExec("setOperatorBrandOverride") { tm ->
        val ok = tm.setOperatorBrandOverride(brand)
        "setOperatorBrandOverride -> $ok"
    }

    private fun buildSampleSignalStrengthUpdateRequest(): SignalStrengthUpdateRequest? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val thresholdInfo = SignalThresholdInfo.Builder()
            .setRadioAccessNetworkType(AccessNetworkConstants.AccessNetworkType.GERAN)
            .setSignalMeasurementType(SignalThresholdInfo.SIGNAL_MEASUREMENT_TYPE_RSSI)
            .setThresholds(intArrayOf(-100, -90, -80, -70))
            .build()
        return SignalStrengthUpdateRequest.Builder()
            .setSignalThresholdInfos(listOf(thresholdInfo))
            .setReportingRequestedWhileIdle(false)
            .build()
    }

    private var activeSignalRequest: SignalStrengthUpdateRequest? = null

    /**
     * Registers a [SignalStrengthUpdateRequest] with the modem (API 31+).
     */
    fun setSignalStrengthUpdateRequest(): String = safeExec("setSignalStrengthUpdateRequest") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val req = buildSampleSignalStrengthUpdateRequest()
                ?: return@safeExec "Unable to build SignalStrengthUpdateRequest"
            activeSignalRequest = req
            tm.setSignalStrengthUpdateRequest(req)
            "SignalStrengthUpdateRequest registered"
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Clears a previously registered [SignalStrengthUpdateRequest] (API 31+).
     */
    fun clearSignalStrengthUpdateRequest(): String = safeExec("clearSignalStrengthUpdateRequest") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val req = activeSignalRequest ?: buildSampleSignalStrengthUpdateRequest()
                ?: return@safeExec "Unable to build SignalStrengthUpdateRequest"
            tm.clearSignalStrengthUpdateRequest(req)
            "SignalStrengthUpdateRequest cleared"
        } else {
            "Requires API 31+"
        }
    }

    /**
     * Switches the active multi-SIM configuration (e.g., 1 for single-SIM, 2 for DSDS) (API 29+).
     */
    fun switchMultiSimConfig(numOfSims: Int = 2): String = safeExec("switchMultiSimConfig") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tm.switchMultiSimConfig(numOfSims)
            "switchMultiSimConfig($numOfSims) invoked"
        } else {
            "Requires API 29+"
        }
    }

    /**
     * Reboots the cellular modem (API 31+).
     */
    fun rebootModem(): String = safeExec("rebootModem") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            tm.rebootModem()
            "rebootModem invoked"
        } else {
            "Requires API 33+"
        }
    }

    /**
     * Updates available opportunistic networks asynchronously (API 29+).
     */
    fun updateAvailableNetworks(subId: Int, onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onResult("Requires API 29+")
            return
        }
        try {
            val info = AvailableNetworkInfo(
                subId,
                AvailableNetworkInfo.PRIORITY_HIGH,
                emptyList(),
                emptyList()
            )
            tm.updateAvailableNetworks(
                listOf(info),
                context.mainExecutor,
                Consumer { status -> onResult("updateAvailableNetworks -> status $status") }
            )
        } catch (t: Throwable) {
            onResult("Blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Formats a [NetworkSlicingConfig] including [NetworkSliceInfo], [UrspRule],
     * [TrafficDescriptor], and [RouteSelectionDescriptor] details (API 31+).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun formatNetworkSlicingConfig(config: NetworkSlicingConfig): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "Requires API 31+"
        }
        val slicesSummary = config.sliceInfo.joinToString("; ") { slice: NetworkSliceInfo ->
            "SST=${slice.sliceServiceType}, SD=${slice.sliceDifferentiator}, status=${slice.status}, hplmnSST=${slice.mappedHplmnSliceServiceType}"
        }.ifEmpty { "none" }
        val urspSummary = config.urspRules.joinToString("; ") { rule: UrspRule ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return@joinToString "Requires API 31+"
            }
            val tds = rule.trafficDescriptors.joinToString(",") { td: TrafficDescriptor ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "DNN=${td.dataNetworkName ?: "-"}, appId=${td.osAppId?.size ?: 0}B"
                } else {
                    "Requires API 31+"
                }
            }
            val rsds = rule.routeSelectionDescriptor.joinToString(",") { rsd: RouteSelectionDescriptor ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "prec=${rsd.precedence}, sess=${rsd.sessionType}, ssc=${rsd.sscMode}, dnns=${rsd.dataNetworkName.size}, slices=${rsd.sliceInfo.size}"
                } else {
                    "Requires API 31+"
                }
            }
            "rule(prec=${rule.precedence}, TDs=[$tds], RSDs=[$rsds])"
        }.ifEmpty { "none" }
        return "Slices(${config.sliceInfo.size}): [$slicesSummary] | URSP(${config.urspRules.size}): [$urspSummary]"
    }

    /**
     * Builds and inspects a sample [ApnSetting] using [ApnSetting.Builder] (API 28+).
     */
    fun buildAndInspectApnSetting(
        apnName: String = "internet.example.net",
        entryName: String = "DroidSample APN"
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "ApnSetting.Builder requires API 28+"
        }
        return buildAndInspectApnSettingApi28(apnName, entryName)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildAndInspectApnSettingApi28(apnName: String, entryName: String): String {
        return try {
            val apn = ApnSetting.Builder()
                .setApnName(apnName.ifBlank { "internet" })
                .setEntryName(entryName.ifBlank { "Sample" })
                .setApnTypeBitmask(ApnSetting.TYPE_DEFAULT or ApnSetting.TYPE_SUPL)
                .setProtocol(ApnSetting.PROTOCOL_IPV4V6)
                .setRoamingProtocol(ApnSetting.PROTOCOL_IPV4V6)
                .setAuthType(ApnSetting.AUTH_TYPE_NONE)
                .setCarrierEnabled(true)
                .build()
            "ApnSetting(entry=${apn.entryName}, apn=${apn.apnName}, types=${apn.apnTypeBitmask}, " +
                "proto=${apn.protocol}, enabled=${apn.isEnabled})"
        } catch (t: Throwable) {
            "ApnSetting error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Builds and inspects a [SignalThresholdInfo] via [SignalThresholdInfo.Builder] (API 31+).
     */
    fun inspectSignalThresholdBuilder(
        thresholds: IntArray = intArrayOf(-115, -105, -95, -85),
        hysteresisDb: Int = 2
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "SignalThresholdInfo.Builder requires API 31+"
        }
        return inspectSignalThresholdBuilderApi31(thresholds, hysteresisDb)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun inspectSignalThresholdBuilderApi31(
        thresholds: IntArray,
        hysteresisDb: Int
    ): String {
        return try {
            val builder = SignalThresholdInfo.Builder()
                .setRadioAccessNetworkType(AccessNetworkConstants.AccessNetworkType.NGRAN)
                .setSignalMeasurementType(SignalThresholdInfo.SIGNAL_MEASUREMENT_TYPE_SSRSRP)
                .setThresholds(thresholds)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                builder.setHysteresisDb(hysteresisDb)
            }
            val info = builder.build()
            val minAllowed = SignalThresholdInfo.getMinimumNumberOfThresholdsAllowed()
            val maxAllowed = SignalThresholdInfo.getMaximumNumberOfThresholdsAllowed()
            val hystStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                "${info.hysteresisDb}dB"
            } else {
                "N/A"
            }
            "SignalThresholdInfo(ran=${info.radioAccessNetworkType}, type=${info.signalMeasurementType}, " +
                "thresholds=${info.thresholds.joinToString(",")}, hyst=$hystStr, " +
                "allowedRange=$minAllowed..$maxAllowed)"
        } catch (t: Throwable) {
            "SignalThresholdInfo error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Inspects [SubscriptionPlan] entries, [SubscriptionManager.canManageSubscription], and
     * [SubscriptionManager.createSubscriptionGroup] capabilities (API 28+/29+).
     */
    @SuppressLint("MissingPermission")
    fun inspectSubscriptionPlansAndGrouping(subId: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "SubscriptionPlan & canManageSubscription require API 28+"
        }
        val sm = context.getSystemService(SubscriptionManager::class.java)
            ?: return "SubscriptionManager unavailable"
        return inspectSubscriptionPlansApi28(sm, subId)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun inspectSubscriptionPlansApi28(sm: SubscriptionManager, subId: Int): String {
        val plansSummary = try {
            val plans: List<SubscriptionPlan> = sm.getSubscriptionPlans(subId)
            if (plans.isEmpty()) {
                "Plans(0)"
            } else {
                "Plans(${plans.size}): " + plans.joinToString("; ") { plan ->
                    val status = if (Build.VERSION.SDK_INT >= 36) plan.subscriptionStatus.toString() else "N/A"
                    "${plan.title ?: "Plan"}(limit=${plan.dataLimitBytes}, usage=${plan.dataUsageBytes}, status=$status)"
                }
            }
        } catch (t: Throwable) {
            "Plans blocked (${t.javaClass.simpleName})"
        }

        val manageSummary = try {
            val info: SubscriptionInfo? = sm.getActiveSubscriptionInfo(subId)
            if (info != null) {
                "canManageSub=${sm.canManageSubscription(info)}"
            } else {
                "canManageSub=N/A (no active sub)"
            }
        } catch (t: Throwable) {
            "canManageSub blocked (${t.javaClass.simpleName})"
        }

        return "$plansSummary | $manageSummary"
    }

    /**
     * Attempts [SubscriptionManager.createSubscriptionGroup] for [subIds] (API 29+, carrier/privileged).
     */
    @SuppressLint("MissingPermission")
    fun tryCreateSubscriptionGroup(subIds: List<Int>): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "createSubscriptionGroup requires API 29+"
        }
        val sm = context.getSystemService(SubscriptionManager::class.java)
            ?: return "SubscriptionManager unavailable"
        return try {
            val groupUuid = sm.createSubscriptionGroup(subIds)
            "Created subscription group UUID: $groupUuid"
        } catch (se: SecurityException) {
            "Permission/Carrier privilege required: ${se.message}"
        } catch (t: Throwable) {
            "createSubscriptionGroup failed: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Inspects 5G NR [CellSignalStrengthNr] CSI/CQI metrics from [TelephonyManager.getAllCellInfo] (API 29+/31+).
     */
    @SuppressLint("MissingPermission")
    fun inspectNrCsiCqi(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "CellSignalStrengthNr requires API 29+"
        }
        val tm = telephonyManager ?: return "TelephonyManager unavailable"
        if (!hasLocationPermission()) {
            return "ACCESS_FINE_LOCATION required to read getAllCellInfo()"
        }
        return inspectNrCsiCqiApi29(tm)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun inspectNrCsiCqiApi29(tm: TelephonyManager): String {
        val cells: List<CellInfo> = try {
            tm.allCellInfo ?: emptyList()
        } catch (t: Throwable) {
            return "getAllCellInfo failed: ${t.javaClass.simpleName}: ${t.message}"
        }
        val nrCells = cells.filterIsInstance<CellInfoNr>()
        if (nrCells.isEmpty()) {
            return "No CellInfoNr cells currently reported (total cells=${cells.size})"
        }
        return nrCells.joinToString(" | ") { cell ->
            val ss = cell.cellSignalStrength as? CellSignalStrengthNr
            if (ss == null) {
                "NR(signal=unavailable)"
            } else {
                val cqiPart = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ", cqiTable=${ss.csiCqiTableIndex}, cqiReport=${ss.csiCqiReport}"
                } else {
                    ""
                }
                "NR(ssRsrp=${ss.ssRsrp}, ssRsrq=${ss.ssRsrq}, ssSinr=${ss.ssSinr}, " +
                    "csiRsrp=${ss.csiRsrp}, csiRsrq=${ss.csiRsrq}, csiSinr=${ss.csiSinr}$cqiPart)"
            }
        }
    }

    /**
     * Registers a one-shot [TelephonyCallback.BarringInfoListener] to inspect [BarringInfo] (API 31+).
     */
    @SuppressLint("MissingPermission")
    fun inspectBarringInfoOnce(onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onResult("BarringInfoListener requires API 31+")
            return
        }
        inspectBarringInfoApi31(tm, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @SuppressLint("MissingPermission")
    private fun inspectBarringInfoApi31(tm: TelephonyManager, onResult: (String) -> Unit) {
        lateinit var callback: TelephonyCallback
        callback = object : TelephonyCallback(), TelephonyCallback.BarringInfoListener {
            override fun onBarringInfoChanged(barringInfo: BarringInfo) {
                try {
                    tm.unregisterTelephonyCallback(callback)
                } catch (_: Throwable) {
                }
                val services = listOf(
                    "CS_VOICE" to BarringInfo.BARRING_SERVICE_TYPE_CS_VOICE,
                    "PS_SERVICE" to BarringInfo.BARRING_SERVICE_TYPE_PS_SERVICE,
                    "MMTEL_VOICE" to BarringInfo.BARRING_SERVICE_TYPE_MMTEL_VOICE,
                    "MO_DATA" to BarringInfo.BARRING_SERVICE_TYPE_MO_DATA,
                    "EMERGENCY" to BarringInfo.BARRING_SERVICE_TYPE_EMERGENCY
                )
                val summary = services.joinToString(", ") { (label, type) ->
                    val info = barringInfo.getBarringServiceInfo(type)
                    "$label(barred=${info.isBarred}, cond=${info.isConditionallyBarred}, " +
                        "type=${info.barringType}, factor=${info.conditionalBarringFactor}, " +
                        "time=${info.conditionalBarringTimeSeconds})"
                }
                onResult("BarringInfo: $summary")
            }
        }
        try {
            tm.registerTelephonyCallback(context.mainExecutor, callback)
        } catch (t: Throwable) {
            onResult("BarringInfo blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Registers a one-shot [TelephonyCallback.DisplayInfoListener] to inspect [TelephonyDisplayInfo] (API 31+).
     */
    @SuppressLint("MissingPermission")
    fun inspectDisplayInfoOnce(onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onResult("DisplayInfoListener requires API 31+")
            return
        }
        inspectDisplayInfoApi31(tm, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @SuppressLint("MissingPermission")
    private fun inspectDisplayInfoApi31(tm: TelephonyManager, onResult: (String) -> Unit) {
        lateinit var callback: TelephonyCallback
        callback = object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener {
            override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                try {
                    tm.unregisterTelephonyCallback(callback)
                } catch (_: Throwable) {
                }
                val overrideLabel = when (telephonyDisplayInfo.overrideNetworkType) {
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE -> "NONE"
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> "LTE_CA"
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> "LTE_ADVANCED_PRO"
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> "NR_NSA"
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA_MMWAVE -> "NR_NSA_MMWAVE"
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> "NR_ADVANCED"
                    else -> "OVERRIDE_${telephonyDisplayInfo.overrideNetworkType}"
                }
                val roamingLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    telephonyDisplayInfo.isRoaming.toString()
                } else {
                    "N/A"
                }
                onResult(
                    "DisplayInfo(netType=${telephonyDisplayInfo.networkType}, " +
                        "override=$overrideLabel, isRoaming=$roamingLabel)"
                )
            }
        }
        try {
            tm.registerTelephonyCallback(context.mainExecutor, callback)
        } catch (t: Throwable) {
            onResult("DisplayInfo blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Deeply inspects [ApnSetting] fields including carrierId, MTU, MVNO, and network bitmasks (API 28+).
     */
    fun inspectApnSettingDetails(
        apnName: String = "droidsample.apn",
        entryName: String = "DroidSample Pro APN"
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "ApnSetting.Builder requires API 28+"
        }
        return inspectApnSettingDetailsApi28(apnName, entryName)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun inspectApnSettingDetailsApi28(apnName: String, entryName: String): String {
        return try {
            val proxyAddr = InetAddress.getByAddress(byteArrayOf(10, 0, 0, 172.toByte()))
            val builder = ApnSetting.Builder()
                .setEntryName(entryName)
                .setApnName(apnName)
                .setApnTypeBitmask(ApnSetting.TYPE_DEFAULT or ApnSetting.TYPE_SUPL or ApnSetting.TYPE_MMS)
                .setProtocol(ApnSetting.PROTOCOL_IPV4V6)
                .setRoamingProtocol(ApnSetting.PROTOCOL_IPV4V6)
                .setAuthType(ApnSetting.AUTH_TYPE_PAP_OR_CHAP)
                .setOperatorNumeric("310260")
                .setMvnoType(ApnSetting.MVNO_TYPE_SPN)
                .setMmsc(Uri.parse("http://mmsc.example.net/mms/wapenc"))
                .setMmsProxyAddress(proxyAddr)
                .setMmsProxyPort(8080)
                .setUser("apn_user")
                .setPassword("apn_pass")
                .setCarrierEnabled(true)
                .setNetworkTypeBitmask(TelephonyManager.NETWORK_TYPE_BITMASK_LTE.toInt())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMmsProxyAddress("10.0.0.172")
                builder.setCarrierId(1)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                builder.setProfileId(1)
                builder.setMtuV4(1500).setMtuV6(1420).setPersistent(true)
            }
            val apn = builder.build() ?: return "ApnSetting.Builder.build() returned null"
            val carrierPart = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "carrierId=${apn.carrierId}, mmsProxyStr=${apn.mmsProxyAddressAsString}, "
            } else {
                ""
            }
            val mtuPart = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "profile=${apn.profileId}, mtuV4=${apn.mtuV4}, mtuV6=${apn.mtuV6}, persistent=${apn.isPersistent}"
            } else {
                "mtu=N/A"
            }
            "ApnSetting(entry=${apn.entryName}, apn=${apn.apnName}, ${carrierPart}mmsc=${apn.mmsc}, " +
                "mmsProxy=${apn.mmsProxyAddress?.hostAddress}:${apn.mmsProxyPort}, user=${apn.user}, " +
                "pwSet=${!apn.password.isNullOrEmpty()}, auth=${apn.authType}, mvno=${apn.mvnoType}, " +
                "enabled=${apn.isEnabled}, $mtuPart)"
        } catch (t: Throwable) {
            "ApnSetting error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Builds and inspects [NetworkSliceInfo] (API 31+), [RadioAccessSpecifier] (API 28+), and
     * [AvailableNetworkInfo] (API 29+/30+).
     */
    fun inspectNetworkSliceAndAvailableNetwork(mccMnc: String = "310260"): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val slice = NetworkSliceInfo.Builder()
                .setSliceServiceType(NetworkSliceInfo.SLICE_SERVICE_TYPE_EMBB)
                .setSliceDifferentiator(0x010203)
                .setMappedHplmnSliceServiceType(NetworkSliceInfo.SLICE_SERVICE_TYPE_URLLC)
                .setMappedHplmnSliceDifferentiator(0x000001)
                .setStatus(NetworkSliceInfo.SLICE_STATUS_ALLOWED)
                .build()
            parts.add(
                "NetworkSliceInfo(sst=${slice.sliceServiceType}, sd=${slice.sliceDifferentiator}, " +
                    "hplmnSst=${slice.mappedHplmnSliceServiceType}, hplmnSd=${slice.mappedHplmnSliceDifferentiator}, " +
                    "status=${slice.status})"
            )
        } else {
            parts.add("NetworkSliceInfo requires API 31+")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ras = RadioAccessSpecifier(
                AccessNetworkConstants.AccessNetworkType.EUTRAN,
                intArrayOf(AccessNetworkConstants.EutranBand.BAND_2, AccessNetworkConstants.EutranBand.BAND_4),
                intArrayOf(100, 200)
            )
            parts.add(
                "RadioAccessSpecifier(ran=${ras.radioAccessNetwork}, bands=${ras.bands.contentToString()}, " +
                    "channels=${ras.channels.contentToString()})"
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rasCountPart = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val avail = AvailableNetworkInfo.Builder(SubscriptionManager.getDefaultSubscriptionId())
                        .setPriority(AvailableNetworkInfo.PRIORITY_HIGH)
                        .setMccMncs(listOf(mccMnc))
                        .setRadioAccessSpecifiers(listOf(ras))
                        .build()
                    val rasList = avail.radioAccessSpecifiers
                    parts.add(
                        "AvailableNetworkInfo(subId=${avail.subId}, prio=${avail.priority}, " +
                            "mccMncs=${avail.mccMncs}, bands=${avail.bands}, rasCount=${rasList.size})"
                    )
                    null
                } else {
                    AvailableNetworkInfo(
                        SubscriptionManager.getDefaultSubscriptionId(),
                        AvailableNetworkInfo.PRIORITY_HIGH,
                        listOf(mccMnc),
                        listOf(AccessNetworkConstants.EutranBand.BAND_2)
                    )
                }
                if (rasCountPart != null) {
                    parts.add(
                        "AvailableNetworkInfo(subId=${rasCountPart.subId}, prio=${rasCountPart.priority}, " +
                            "mccMncs=${rasCountPart.mccMncs}, bands=${rasCountPart.bands})"
                    )
                }
            }
        } else {
            parts.add("RadioAccessSpecifier/AvailableNetworkInfo require API 28+/29+")
        }
        return parts.joinToString(" | ")
    }

    /**
     * Inspects [SignalStrengthUpdateRequest] (API 31+) configuration and live [SignalStrength]
     * (API 28+) getters including [CellSignalStrengthCdma] and [CellSignalStrengthTdscdma].
     */
    @SuppressLint("MissingPermission")
    fun inspectSignalStrengthUpdateAndLive(): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val req = buildSampleSignalStrengthUpdateRequest()
            if (req != null) {
                val sysIdle = req.isReportingRequestedWhileIdle.toString()
                parts.add(
                    "UpdateReq(thresholds=${req.signalThresholdInfos.size}, " +
                        "idle=${req.isReportingRequestedWhileIdle}, sysIdle=$sysIdle)"
                )
            }
        }
        if (telephonyManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val ss: SignalStrength? = telephonyManager?.signalStrength
            if (ss != null) {
                val cellDetails = ss.cellSignalStrengths.joinToString(", ") { css ->
                    when {
                        css is CellSignalStrengthCdma -> "CDMA(dbm=${css.dbm}, evdo=${css.evdoDbm})"
                        css is CellSignalStrengthTdscdma ->
                            "TDSCDMA(dbm=${css.dbm}, rscp=${css.rscp})"
                        else -> "${css.javaClass.simpleName}(dbm=${css.dbm}, lvl=${css.level})"
                    }
                }
                val ts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ss.timestampMillis else -1L
                parts.add("SignalStrength(level=${ss.level}, ts=$ts, cells=[$cellDetails])")
            } else {
                parts.add("SignalStrength=null")
            }
        } else {
            parts.add("SignalStrength requires API 29+")
        }
        return parts.joinToString(" | ")
    }

    /**
     * Inspects [CellIdentity] subtypes, [ClosedSubscriberGroupInfo] (API 30+), and [ServiceState]
     * (API 26+/30+) fields.
     */
    @SuppressLint("MissingPermission")
    fun inspectCellIdentityAndServiceState(): String = safeExec("inspectCellIdentityAndServiceState") { tm ->
        val sb = StringBuilder()
        val ss: ServiceState? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) tm.serviceState else null
        if (ss != null) {
            val duplex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) ss.duplexMode else -1
            val ch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) ss.channelNumber else -1
            val regCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ss.networkRegistrationInfoList.size else -1
            sb.append(
                "ServiceState(state=${ss.state}, roaming=${ss.roaming}, op=${ss.operatorAlphaShort}, " +
                    "numeric=${ss.operatorNumeric}, manual=${ss.isManualSelection}, duplex=$duplex, ch=$ch, regs=$regCount)"
            )
        } else {
            sb.append("ServiceState=unavailable")
        }

        if (hasLocationPermission() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cells: List<CellInfo> = tm.allCellInfo ?: emptyList()
            val idSummaries = cells.take(3).map { cell ->
                val id: CellIdentity = cell.cellIdentity
                val csg: ClosedSubscriberGroupInfo? = when (id) {
                    is CellIdentityLte -> id.closedSubscriberGroupInfo
                    is CellIdentityWcdma -> id.closedSubscriberGroupInfo
                    is CellIdentityTdscdma -> id.closedSubscriberGroupInfo
                    else -> null
                }
                val csgStr = if (csg != null) {
                    "csg(id=${csg.csgIdentity}, ind=${csg.csgIndicator}, name=${csg.homeNodebName})"
                } else {
                    "csg=none"
                }
                val typeTag = when (id) {
                    is CellIdentityNr -> "NR(nci=${id.nci})"
                    is CellIdentityLte -> "LTE(ci=${id.ci})"
                    is CellIdentityGsm -> "GSM(cid=${id.cid})"
                    is CellIdentityWcdma -> "WCDMA(cid=${id.cid})"
                    is CellIdentityCdma -> "CDMA(bid=${id.basestationId})"
                    is CellIdentityTdscdma -> "TDSCDMA(cid=${id.cid})"
                    else -> id.javaClass.simpleName
                }
                "$typeTag[$csgStr]"
            }
            sb.append(" | CellIdentities(${cells.size}): ${idSummaries.joinToString()}")
        } else {
            sb.append(" | CellIdentity requires location permission & API 30+")
        }
        sb.toString()
    }

    /**
     * Builds and inspects a sample [SubscriptionPlan] via [SubscriptionPlan.Builder] (API 28+),
     * including [SubscriptionPlan.cycleIterator] and usage/limit getters.
     */
    fun inspectSubscriptionPlanBuilder(subId: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "SubscriptionPlan.Builder requires API 28+"
        }
        return inspectSubscriptionPlanBuilderApi28(subId)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun inspectSubscriptionPlanBuilderApi28(subId: Int): String {
        return try {
            val start = ZonedDateTime.now().minusDays(5)
            val plan = SubscriptionPlan.Builder
                .createRecurring(start, Period.ofMonths(1))
                .setTitle("DroidSample Unlimited Plan")
                .setSummary("5G High-Speed Data")
                .setDataLimit(50L * 1024 * 1024 * 1024, SubscriptionPlan.LIMIT_BEHAVIOR_THROTTLED)
                .setDataUsage(4L * 1024 * 1024 * 1024, System.currentTimeMillis())
                .build()
            val cycleCount = plan.cycleIterator().asSequence().take(1).count()
            val sm = context.getSystemService(SubscriptionManager::class.java)
            val systemPlans = try {
                sm?.getSubscriptionPlans(subId)?.size ?: 0
            } catch (_: SecurityException) {
                -1
            }
            "SubscriptionPlan(title=${plan.title}, summary=${plan.summary}, " +
                "limitBytes=${plan.dataLimitBytes}, behavior=${plan.dataLimitBehavior}, " +
                "usageBytes=${plan.dataUsageBytes}, cyclesPreview=$cycleCount, systemPlans=$systemPlans)"
        } catch (t: Throwable) {
            "SubscriptionPlan error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Inspects extended [SubscriptionManager] APIs (grouping, all/complete lists, D2D, actions, and
     * service capabilities) via [SubscriptionInfoManager].
     */
    fun inspectSubscriptionManagerExtended(subId: Int): String {
        val groupUuid = ParcelUuid(java.util.UUID.randomUUID())
        return SubscriptionInfoManager(context).inspectExtendedSubscriptionManager(subId, groupUuid)
    }

    /**
     * Inspects IMS [ProvisioningManager], [RcsUceAdapter], [ImsStateCallback], and
     * [ImsRegistrationAttributes] for [subId] on API 30–33+.
     */
    @SuppressLint("MissingPermission")
    fun inspectImsProvisioningAndUce(subId: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return "IMS Manager APIs require API 30+"
        }
        val imsManager = context.getSystemService(Context.TELEPHONY_IMS_SERVICE) as? ImsManager
            ?: return "ImsManager unavailable"
        val sb = StringBuilder()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val rcsMgr = imsManager.getImsRcsManager(subId)
                val uceAdapter: RcsUceAdapter = rcsMgr.uceAdapter
                sb.append("RcsUceEnabled=${uceAdapter.isUceSettingEnabled}\n")
            } catch (t: Throwable) {
                sb.append("RcsUceAdapter: ${t.javaClass.simpleName}\n")
            }

            try {
                val mmTel = imsManager.getImsMmTelManager(subId)
                val regCallback = object : RegistrationManager.RegistrationCallback() {
                    override fun onRegistered(attributes: ImsRegistrationAttributes) {
                        val tags = attributes.featureTags.joinToString()
                        val sipCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            attributes.sipDetails?.responseCode
                        } else {
                            null
                        }
                        sb.append(
                            "ImsReg(transport=${attributes.transportType}, " +
                                "flags=${attributes.attributeFlags}, tags=$tags, sip=$sipCode)\n"
                        )
                    }
                }
                mmTel.registerImsRegistrationCallback(context.mainExecutor, regCallback)
                mmTel.unregisterImsRegistrationCallback(regCallback)
                sb.append("ImsRegistrationAttributes callback probed\n")
            } catch (t: Throwable) {
                sb.append("ImsRegistrationCallback: ${t.javaClass.simpleName}\n")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val prov: ProvisioningManager = imsManager.getProvisioningManager(subId)
                val capVoice = MmTelFeature.MmTelCapabilities.CAPABILITY_TYPE_VOICE
                val regTech = ImsRegistrationAttributes.ATTR_EPDG_OVER_CELL_INTERNET
                val provStatus = prov.getProvisioningStatusForCapability(capVoice, regTech)
                val provReq = prov.isProvisioningRequiredForCapability(capVoice, regTech)
                val rcsReq = prov.isRcsProvisioningRequiredForCapability(1, 0)
                val rcsStatus = prov.getRcsProvisioningStatusForCapability(1, 0)
                val provCb = object : ProvisioningManager.FeatureProvisioningCallback() {
                    override fun onFeatureProvisioningChanged(capability: Int, tech: Int, isProvisioned: Boolean) {}
                    override fun onRcsFeatureProvisioningChanged(capability: Int, tech: Int, isProvisioned: Boolean) {}
                }
                prov.registerFeatureProvisioningChangedCallback(context.mainExecutor, provCb)
                prov.unregisterFeatureProvisioningChangedCallback(provCb)
                sb.append("Provisioning(voice=$provStatus/req=$provReq, rcs=$rcsStatus/req=$rcsReq)\n")
            } catch (t: Throwable) {
                sb.append("ProvisioningManager: ${t.javaClass.simpleName}\n")
            }

            try {
                val mmTel = imsManager.getImsMmTelManager(subId)
                val stateCb = object : ImsStateCallback() {
                    override fun onAvailable() {}
                    override fun onUnavailable(reason: Int) {}
                    override fun onError() {}
                }
                mmTel.registerImsStateCallback(context.mainExecutor, stateCb)
                mmTel.unregisterImsStateCallback(stateCb)
                sb.append("ImsStateCallback: registered & unregistered")
            } catch (t: Throwable) {
                sb.append("ImsStateCallback: ${t.javaClass.simpleName}")
            }
        }
        return sb.toString().trim()
    }

    /**
     * Probes [NetworkScanRequest], [NetworkScan], [ServiceState.getNetworkRegistrationInfoList]
     * ([NetworkRegistrationInfo]), and [DataFailCause] decoding.
     */
    @SuppressLint("MissingPermission")
    fun inspectNetworkScanAndRegistrationInfo(): String = safeExec("NetworkScan & RegInfo") { tm ->
        val sb = StringBuilder()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val specifiers = arrayOf(
                RadioAccessSpecifier(AccessNetworkConstants.AccessNetworkType.EUTRAN, intArrayOf(), intArrayOf())
            )
            val request = NetworkScanRequest(
                NetworkScanRequest.SCAN_TYPE_ONE_SHOT,
                specifiers,
                5,
                60,
                false,
                1,
                arrayListOf()
            )
            val scanCb = object : TelephonyScanManager.NetworkScanCallback() {
                override fun onResults(results: MutableList<CellInfo>?) {}
                override fun onComplete() {}
                override fun onError(error: Int) {}
            }
            try {
                val scan: NetworkScan? = tm.requestNetworkScan(request, context.mainExecutor, scanCb)
                scan?.stopScan()
                sb.append("NetworkScan(type=${request.scanType}, maxTime=${request.maxSearchTime}s): stopped cleanly\n")
            } catch (t: Throwable) {
                sb.append("NetworkScan(${request.scanType}): ${t.javaClass.simpleName}\n")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val regInfos: List<NetworkRegistrationInfo> = tm.serviceState?.networkRegistrationInfoList.orEmpty()
            sb.append("NetworkRegistrationInfo count=${regInfos.size}\n")
            regInfos.take(3).forEach { info ->
                val ntn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    info.isNonTerrestrialNetwork
                } else {
                    false
                }
                val regStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    "reg=${info.isNetworkRegistered}, roam=${info.isNetworkRoaming}, searching=${info.isNetworkSearching}"
                } else {
                    "reg=N/A, roam=N/A, searching=N/A"
                }
                val cellIdSummary = info.cellIdentity?.toString() ?: "none"
                val rejectStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    info.rejectCause.toString()
                } else {
                    "N/A"
                }
                sb.append(
                    "  domain=${info.domain}, transport=${info.transportType}, " +
                        "rat=${info.accessNetworkTechnology}, plmn=${info.registeredPlmn}, " +
                        "$regStr, cellId=$cellIdSummary, " +
                        "ntn=$ntn, reject=$rejectStr, svcs=${info.availableServices}\n"
                )
            }
            sb.append("Sample DataFailCause: ${decodeDataFailCause(DataFailCause.OPERATOR_BARRED)}")
        } else {
            sb.append("NetworkRegistrationInfo & DataFailCause require API 30+")
        }
        sb.toString().trim()
    }

    /**
     * Registers a one-shot [TelephonyCallback.PhysicalChannelConfigListener] to inspect
     * [PhysicalChannelConfig] carrier aggregation and bandwidth metrics (API 31+).
     */
    @SuppressLint("MissingPermission")
    fun inspectPhysicalChannelConfigOnce(onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onResult("PhysicalChannelConfigListener requires API 31+")
            return
        }
        inspectPhysicalChannelConfigApi31(tm, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @SuppressLint("MissingPermission")
    private fun inspectPhysicalChannelConfigApi31(tm: TelephonyManager, onResult: (String) -> Unit) {
        lateinit var callback: TelephonyCallback
        callback = object : TelephonyCallback(), TelephonyCallback.PhysicalChannelConfigListener {
            override fun onPhysicalChannelConfigChanged(configs: List<PhysicalChannelConfig>) {
                try {
                    tm.unregisterTelephonyCallback(callback)
                } catch (_: Throwable) {
                }
                if (configs.isEmpty()) {
                    onResult("PhysicalChannelConfig: empty (0 active channels)")
                    return
                }
                val summary = configs.joinToString(" | ") { formatPhysicalChannelConfig(it) }
                onResult("PhysicalChannelConfig(${configs.size}): $summary")
            }
        }
        try {
            tm.registerTelephonyCallback(context.mainExecutor, callback)
        } catch (t: Throwable) {
            onResult("PhysicalChannelConfig blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Formats a [PhysicalChannelConfig] instance covering connection status, network type, band,
     * DL/UL channel numbers, DL/UL bandwidths in kHz, and physical cell ID (API 31+).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun formatPhysicalChannelConfig(config: PhysicalChannelConfig): String {
        val statusLabel = when (config.connectionStatus) {
            PhysicalChannelConfig.CONNECTION_PRIMARY_SERVING -> "PRIMARY"
            PhysicalChannelConfig.CONNECTION_SECONDARY_SERVING -> "SECONDARY"
            PhysicalChannelConfig.CONNECTION_UNKNOWN -> "UNKNOWN"
            else -> "STATUS_${config.connectionStatus}"
        }
        return "PCC(status=$statusLabel, netType=${config.networkType}, band=${config.band}, " +
            "dlCh=${config.downlinkChannelNumber}, ulCh=${config.uplinkChannelNumber}, " +
            "dlFreqKhz=${config.downlinkFrequencyKhz}, ulFreqKhz=${config.uplinkFrequencyKhz}, " +
            "dlBwKhz=${config.cellBandwidthDownlinkKhz}, ulBwKhz=${config.cellBandwidthUplinkKhz}, " +
            "pci=${config.physicalCellId})"
    }

    /**
     * Registers a one-shot [TelephonyCallback.PreciseDataConnectionStateListener] to inspect
     * [PreciseDataConnectionState] fields (API 30+ model, API 31+ callback).
     */
    @SuppressLint("MissingPermission")
    fun inspectPreciseDataConnectionStateOnce(onResult: (String) -> Unit) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onResult("PreciseDataConnectionStateListener requires API 31+")
            return
        }
        inspectPreciseDataConnectionStateApi31(tm, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @SuppressLint("MissingPermission")
    private fun inspectPreciseDataConnectionStateApi31(tm: TelephonyManager, onResult: (String) -> Unit) {
        lateinit var callback: TelephonyCallback
        callback = object : TelephonyCallback(), TelephonyCallback.PreciseDataConnectionStateListener {
            override fun onPreciseDataConnectionStateChanged(dataState: PreciseDataConnectionState) {
                try {
                    tm.unregisterTelephonyCallback(callback)
                } catch (_: Throwable) {
                }
                onResult(formatPreciseDataConnectionState(dataState))
            }
        }
        try {
            tm.registerTelephonyCallback(context.mainExecutor, callback)
        } catch (t: Throwable) {
            onResult("PreciseDataConnectionState blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Formats a [PreciseDataConnectionState] instance including state, network type, APN setting,
     * link properties, fail cause ([PreciseDataConnectionState.getLastCauseCode]), and transport type (API 30+/31+).
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun formatPreciseDataConnectionState(dataState: PreciseDataConnectionState): String {
        val stateLabel = when (dataState.state) {
            TelephonyManager.DATA_DISCONNECTED -> "DISCONNECTED"
            TelephonyManager.DATA_CONNECTING -> "CONNECTING"
            TelephonyManager.DATA_CONNECTED -> "CONNECTED"
            TelephonyManager.DATA_SUSPENDED -> "SUSPENDED"
            TelephonyManager.DATA_DISCONNECTING -> "DISCONNECTING"
            else -> "STATE_${dataState.state}"
        }
        val apnName = dataState.apnSetting?.apnName ?: "none"
        val linkProps = dataState.linkProperties
        val linkSummary = if (linkProps != null) {
            "${linkProps.interfaceName ?: "iface"}(addrs=${linkProps.linkAddresses.size})"
        } else {
            "none"
        }
        val failCause = decodeDataFailCause(dataState.lastCauseCode)
        val transportPart = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val transportLabel = when (dataState.transportType) {
                AccessNetworkConstants.TRANSPORT_TYPE_WWAN -> "WWAN"
                AccessNetworkConstants.TRANSPORT_TYPE_WLAN -> "WLAN"
                else -> "TRANSPORT_${dataState.transportType}"
            }
            ", transport=$transportLabel, id=${dataState.id}"
        } else {
            ""
        }
        val validationPart = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            ", validation=${dataState.networkValidationStatus}"
        } else {
            ""
        }
        return "PreciseData(state=$stateLabel, netType=${dataState.networkType}, apn=$apnName, " +
            "link=$linkSummary, failCause=$failCause$transportPart$validationPart)"
    }

    /**
     * Inspects [UiccPortInfo] entries across all [UiccCardInfo.getPorts] collections (API 33+).
     */
    @SuppressLint("MissingPermission")
    fun inspectUiccPortInfo(): String = safeExec("inspectUiccPortInfo") { tm ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return@safeExec "UiccPortInfo requires API 33+"
        }
        inspectUiccPortInfoApi33(tm)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    @SuppressLint("MissingPermission")
    private fun inspectUiccPortInfoApi33(tm: TelephonyManager): String {
        val cards: List<UiccCardInfo> = tm.uiccCardsInfo
        if (cards.isEmpty()) {
            return "UiccPortInfo: 0 UICC cards reported"
        }
        return cards.joinToString(" | ") { card ->
            val ports: Collection<UiccPortInfo> = card.ports
            val portSummary = if (ports.isEmpty()) {
                "ports=0"
            } else {
                ports.joinToString(", ") { port ->
                    "Port(slot=${port.logicalSlotIndex}, idx=${port.portIndex}, " +
                        "active=${port.isActive}, iccId=${port.iccId})"
                }
            }
            "Card(id=${card.cardId}, euicc=${card.isEuicc}, [$portSummary])"
        }
    }

    /**
     * Decodes an [android.telephony.DisconnectCause] integer code into its constant name (API 31+).
     */
    fun decodeTelephonyDisconnectCause(cause: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "DisconnectCause($cause) (Requires API 31+)"
        }
        return decodeTelephonyDisconnectCauseApi31(cause)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun decodeTelephonyDisconnectCauseApi31(cause: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
            cause == TelephonyDisconnectCause.SATELLITE_ENABLED
        ) {
            return "SATELLITE_ENABLED"
        }
        return when (cause) {
            TelephonyDisconnectCause.NOT_DISCONNECTED -> "NOT_DISCONNECTED"
            TelephonyDisconnectCause.INCOMING_MISSED -> "INCOMING_MISSED"
            TelephonyDisconnectCause.NORMAL -> "NORMAL"
            TelephonyDisconnectCause.LOCAL -> "LOCAL"
            TelephonyDisconnectCause.BUSY -> "BUSY"
            TelephonyDisconnectCause.CONGESTION -> "CONGESTION"
            TelephonyDisconnectCause.MMI -> "MMI"
            TelephonyDisconnectCause.INVALID_NUMBER -> "INVALID_NUMBER"
            TelephonyDisconnectCause.LOST_SIGNAL -> "LOST_SIGNAL"
            TelephonyDisconnectCause.LIMIT_EXCEEDED -> "LIMIT_EXCEEDED"
            TelephonyDisconnectCause.INCOMING_REJECTED -> "INCOMING_REJECTED"
            TelephonyDisconnectCause.POWER_OFF -> "POWER_OFF"
            TelephonyDisconnectCause.OUT_OF_SERVICE -> "OUT_OF_SERVICE"
            TelephonyDisconnectCause.ICC_ERROR -> "ICC_ERROR"
            TelephonyDisconnectCause.CALL_BARRED -> "CALL_BARRED"
            TelephonyDisconnectCause.FDN_BLOCKED -> "FDN_BLOCKED"
            TelephonyDisconnectCause.CS_RESTRICTED -> "CS_RESTRICTED"
            TelephonyDisconnectCause.CS_RESTRICTED_NORMAL -> "CS_RESTRICTED_NORMAL"
            TelephonyDisconnectCause.CS_RESTRICTED_EMERGENCY -> "CS_RESTRICTED_EMERGENCY"
            TelephonyDisconnectCause.UNOBTAINABLE_NUMBER -> "UNOBTAINABLE_NUMBER"
            TelephonyDisconnectCause.CDMA_LOCKED_UNTIL_POWER_CYCLE -> "CDMA_LOCKED_UNTIL_POWER_CYCLE"
            TelephonyDisconnectCause.CDMA_DROP -> "CDMA_DROP"
            TelephonyDisconnectCause.CDMA_INTERCEPT -> "CDMA_INTERCEPT"
            TelephonyDisconnectCause.CDMA_REORDER -> "CDMA_REORDER"
            TelephonyDisconnectCause.CDMA_SO_REJECT -> "CDMA_SO_REJECT"
            TelephonyDisconnectCause.CDMA_RETRY_ORDER -> "CDMA_RETRY_ORDER"
            TelephonyDisconnectCause.CDMA_ACCESS_FAILURE -> "CDMA_ACCESS_FAILURE"
            TelephonyDisconnectCause.CDMA_PREEMPTED -> "CDMA_PREEMPTED"
            TelephonyDisconnectCause.CDMA_NOT_EMERGENCY -> "CDMA_NOT_EMERGENCY"
            TelephonyDisconnectCause.CDMA_ACCESS_BLOCKED -> "CDMA_ACCESS_BLOCKED"
            TelephonyDisconnectCause.ERROR_UNSPECIFIED -> "ERROR_UNSPECIFIED"
            TelephonyDisconnectCause.OUTGOING_FAILURE -> "OUTGOING_FAILURE"
            TelephonyDisconnectCause.OUTGOING_CANCELED -> "OUTGOING_CANCELED"
            TelephonyDisconnectCause.IMS_MERGED_SUCCESSFULLY -> "IMS_MERGED_SUCCESSFULLY"
            TelephonyDisconnectCause.DIALED_MMI -> "DIALED_MMI"
            TelephonyDisconnectCause.NUMBER_UNREACHABLE -> "NUMBER_UNREACHABLE"
            TelephonyDisconnectCause.SERVER_UNREACHABLE -> "SERVER_UNREACHABLE"
            TelephonyDisconnectCause.INVALID_CREDENTIALS -> "INVALID_CREDENTIALS"
            TelephonyDisconnectCause.OUT_OF_NETWORK -> "OUT_OF_NETWORK"
            TelephonyDisconnectCause.SERVER_ERROR -> "SERVER_ERROR"
            TelephonyDisconnectCause.TIMED_OUT -> "TIMED_OUT"
            TelephonyDisconnectCause.MEDIA_TIMEOUT -> "MEDIA_TIMEOUT"
            TelephonyDisconnectCause.WIFI_LOST -> "WIFI_LOST"
            TelephonyDisconnectCause.ANSWERED_ELSEWHERE -> "ANSWERED_ELSEWHERE"
            TelephonyDisconnectCause.CALL_PULLED -> "CALL_PULLED"
            TelephonyDisconnectCause.MAXIMUM_NUMBER_OF_CALLS_REACHED -> "MAXIMUM_NUMBER_OF_CALLS_REACHED"
            TelephonyDisconnectCause.DATA_DISABLED -> "DATA_DISABLED"
            TelephonyDisconnectCause.DATA_LIMIT_REACHED -> "DATA_LIMIT_REACHED"
            TelephonyDisconnectCause.LOW_BATTERY -> "LOW_BATTERY"
            TelephonyDisconnectCause.DIAL_LOW_BATTERY -> "DIAL_LOW_BATTERY"
            TelephonyDisconnectCause.EMERGENCY_TEMP_FAILURE -> "EMERGENCY_TEMP_FAILURE"
            TelephonyDisconnectCause.EMERGENCY_PERM_FAILURE -> "EMERGENCY_PERM_FAILURE"
            TelephonyDisconnectCause.NORMAL_UNSPECIFIED -> "NORMAL_UNSPECIFIED"
            TelephonyDisconnectCause.WFC_SERVICE_NOT_AVAILABLE_IN_THIS_LOCATION -> "WFC_SERVICE_NOT_AVAILABLE_IN_THIS_LOCATION"
            TelephonyDisconnectCause.OUTGOING_EMERGENCY_CALL_PLACED -> "OUTGOING_EMERGENCY_CALL_PLACED"
            TelephonyDisconnectCause.IMS_ACCESS_BLOCKED -> "IMS_ACCESS_BLOCKED"
            TelephonyDisconnectCause.CALLING_DISABLED -> "CALLING_DISABLED"
            TelephonyDisconnectCause.CANT_CALL_WHILE_RINGING -> "CANT_CALL_WHILE_RINGING"
            TelephonyDisconnectCause.TOO_MANY_ONGOING_CALLS -> "TOO_MANY_ONGOING_CALLS"
            TelephonyDisconnectCause.INCOMING_AUTO_REJECTED -> "INCOMING_AUTO_REJECTED"
            TelephonyDisconnectCause.IMEI_NOT_ACCEPTED -> "IMEI_NOT_ACCEPTED"
            TelephonyDisconnectCause.NO_PHONE_NUMBER_SUPPLIED -> "NO_PHONE_NUMBER_SUPPLIED"
            TelephonyDisconnectCause.NOT_VALID -> "NOT_VALID"
            TelephonyDisconnectCause.ALREADY_DIALING -> "ALREADY_DIALING"
            TelephonyDisconnectCause.VOICEMAIL_NUMBER_MISSING -> "VOICEMAIL_NUMBER_MISSING"
            TelephonyDisconnectCause.OTASP_PROVISIONING_IN_PROCESS -> "OTASP_PROVISIONING_IN_PROCESS"
            TelephonyDisconnectCause.DIAL_MODIFIED_TO_DIAL -> "DIAL_MODIFIED_TO_DIAL"
            TelephonyDisconnectCause.DIAL_MODIFIED_TO_DIAL_VIDEO -> "DIAL_MODIFIED_TO_DIAL_VIDEO"
            TelephonyDisconnectCause.DIAL_MODIFIED_TO_SS -> "DIAL_MODIFIED_TO_SS"
            TelephonyDisconnectCause.DIAL_MODIFIED_TO_USSD -> "DIAL_MODIFIED_TO_USSD"
            TelephonyDisconnectCause.DIAL_VIDEO_MODIFIED_TO_DIAL -> "DIAL_VIDEO_MODIFIED_TO_DIAL"
            TelephonyDisconnectCause.DIAL_VIDEO_MODIFIED_TO_DIAL_VIDEO -> "DIAL_VIDEO_MODIFIED_TO_DIAL_VIDEO"
            TelephonyDisconnectCause.DIAL_VIDEO_MODIFIED_TO_SS -> "DIAL_VIDEO_MODIFIED_TO_SS"
            TelephonyDisconnectCause.DIAL_VIDEO_MODIFIED_TO_USSD -> "DIAL_VIDEO_MODIFIED_TO_USSD"
            TelephonyDisconnectCause.DIALED_CALL_FORWARDING_WHILE_ROAMING -> "DIALED_CALL_FORWARDING_WHILE_ROAMING"
            TelephonyDisconnectCause.VIDEO_CALL_NOT_ALLOWED_WHILE_TTY_ENABLED -> "VIDEO_CALL_NOT_ALLOWED_WHILE_TTY_ENABLED"
            TelephonyDisconnectCause.EMERGENCY_CALL_OVER_WFC_NOT_AVAILABLE -> "EMERGENCY_CALL_OVER_WFC_NOT_AVAILABLE"
            TelephonyDisconnectCause.IMS_SIP_ALTERNATE_EMERGENCY_CALL -> "IMS_SIP_ALTERNATE_EMERGENCY_CALL"
            TelephonyDisconnectCause.CDMA_ALREADY_ACTIVATED -> "CDMA_ALREADY_ACTIVATED"
            else -> "DISCONNECT_CAUSE_$cause"
        }
    }

    /**
     * Returns a formatted summary of key [android.telephony.DisconnectCause] constants (API 31+).
     */
    fun inspectTelephonyDisconnectCauses(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "android.telephony.DisconnectCause requires API 31+"
        }
        val keyCauses = listOf(
            TelephonyDisconnectCause.NOT_DISCONNECTED,
            TelephonyDisconnectCause.NORMAL,
            TelephonyDisconnectCause.LOCAL,
            TelephonyDisconnectCause.BUSY,
            TelephonyDisconnectCause.CONGESTION,
            TelephonyDisconnectCause.INVALID_NUMBER,
            TelephonyDisconnectCause.LOST_SIGNAL,
            TelephonyDisconnectCause.OUT_OF_SERVICE,
            TelephonyDisconnectCause.CALL_BARRED,
            TelephonyDisconnectCause.FDN_BLOCKED,
            TelephonyDisconnectCause.OUTGOING_CANCELED,
            TelephonyDisconnectCause.OUTGOING_FAILURE,
            TelephonyDisconnectCause.INCOMING_MISSED,
            TelephonyDisconnectCause.INCOMING_REJECTED,
            TelephonyDisconnectCause.IMS_ACCESS_BLOCKED,
            TelephonyDisconnectCause.ERROR_UNSPECIFIED
        )
        return "DisconnectCause: " + keyCauses.joinToString(", ") { code ->
            "$code=${decodeTelephonyDisconnectCause(code)}"
        }
    }

    /**
     * Decodes a [DataFailCause] code into a human-readable label on API 30+.
     */
    fun decodeDataFailCause(cause: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return "DataFailCause($cause)"
        return when (cause) {
            DataFailCause.NONE -> "NONE (0)"
            DataFailCause.OPERATOR_BARRED -> "OPERATOR_BARRED"
            DataFailCause.INSUFFICIENT_RESOURCES -> "INSUFFICIENT_RESOURCES"
            DataFailCause.MISSING_UNKNOWN_APN -> "MISSING_UNKNOWN_APN"
            DataFailCause.USER_AUTHENTICATION -> "USER_AUTHENTICATION"
            DataFailCause.SERVICE_OPTION_NOT_SUPPORTED -> "SERVICE_OPTION_NOT_SUPPORTED"
            DataFailCause.NETWORK_FAILURE -> "NETWORK_FAILURE"
            DataFailCause.SIGNAL_LOST -> "SIGNAL_LOST"
            DataFailCause.REGISTRATION_FAIL -> "REGISTRATION_FAIL"
            else -> "DataFailCause($cause)"
        }
    }

    /**
     * Exercises [SubscriptionManager] mutation APIs ([SubscriptionManager.switchToSubscription],
     * [SubscriptionManager.setSubscriptionPlans], [SubscriptionManager.setSubscriptionOverrideUnmetered],
     * [SubscriptionManager.setCarrierPhoneNumber]) via [SubscriptionInfoManager].
     */
    fun manageSubscriptionExtensions(subId: Int, callbackIntent: PendingIntent): String {
        val plans = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val start = ZonedDateTime.now().minusDays(1)
            listOf(
                SubscriptionPlan.Builder
                    .createRecurring(start, Period.ofMonths(1))
                    .setTitle("DroidSample Plan")
                    .build()
            )
        } else {
            emptyList()
        }
        return SubscriptionInfoManager(context).manageSubscriptionOverridesAndNumber(subId, plans, callbackIntent)
    }

    // --- 10 Extended TelephonyManager Overloads & ACTION_* Catalog ---

    /**
     * Returns the IMEI for a specific SIM [slotIndex] (API 26+).
     */
    @SuppressLint("HardwareIds", "MissingPermission")
    fun getImeiForSlot(slotIndex: Int): String = safeExec("getImei(slotIndex)") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tm.getImei(slotIndex) ?: "null"
        } else {
            "Requires API 26+"
        }
    }

    /**
     * Returns emergency numbers filtered by [categories] bitmask (API 29+).
     */
    @SuppressLint("MissingPermission")
    fun getEmergencyNumberListByCategories(categories: Int): String =
        safeExec("getEmergencyNumberList(categories)") { tm ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val map = tm.getEmergencyNumberList(categories)
                "categories=$categories, subscriptions=${map.size}, total=${map.values.sumOf { it.size }}"
            } else {
                "Requires API 29+"
            }
        }

    /**
     * Returns the Type Allocation Code (TAC) for a specific SIM [slotIndex] (API 29+).
     */
    @SuppressLint("MissingPermission")
    fun getTypeAllocationCodeForSlot(slotIndex: Int): String =
        safeExec("getTypeAllocationCode(slotIndex)") { tm ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tm.getTypeAllocationCode(slotIndex) ?: "null"
            } else {
                "Requires API 29+"
            }
        }

    /**
     * Returns the ISO country code for the network operator on [slotIndex] (API 30+).
     */
    fun getNetworkCountryIsoForSlot(slotIndex: Int): String =
        safeExec("getNetworkCountryIso(slotIndex)") { tm ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                tm.getNetworkCountryIso(slotIndex)
            } else {
                "Requires API 30+"
            }
        }

    /**
     * Returns the subscription ID associated with this [TelephonyManager] (API 30+).
     */
    fun getSubscriptionIdCurrent(): String = safeExec("getSubscriptionId()") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tm.subscriptionId.toString()
        } else {
            "Requires API 30+"
        }
    }

    /**
     * Sets manual network selection mode for a specific [slotIndex] (API 30+).
     */
    @SuppressLint("MissingPermission")
    fun setNetworkSelectionModeManualForSlot(
        operatorNumeric: String = "310260",
        persistSelection: Boolean = false,
        slotIndex: Int = 0
    ): String = safeExec("setNetworkSelectionModeManual(op, persist, slot)") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val ok = tm.setNetworkSelectionModeManual(operatorNumeric, persistSelection, slotIndex)
            "Manual selection ($operatorNumeric, slot=$slotIndex) -> $ok"
        } else {
            "Requires API 30+"
        }
    }

    /**
     * Uploads a call composer picture from a file [Path] asynchronously (API 31+).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun uploadCallComposerPictureFromPath(
        picturePath: Path,
        contentType: String = "image/jpeg",
        onResult: (String) -> Unit
    ) {
        val tm = telephonyManager
        if (tm == null) {
            onResult("TelephonyManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onResult("Requires API 31+")
            return
        }
        try {
            tm.uploadCallComposerPicture(
                picturePath,
                contentType,
                context.mainExecutor,
                object : OutcomeReceiver<ParcelUuid, TelephonyManager.CallComposerException> {
                    override fun onResult(result: ParcelUuid) {
                        onResult("Uploaded UUID: $result")
                    }

                    override fun onError(error: TelephonyManager.CallComposerException) {
                        onResult("Upload error ${error.errorCode}: ${error.message} (io=${error.getIOException()?.message})")
                    }
                }
            )
        } catch (se: SecurityException) {
            onResult("Permission/Privilege required: ${se.message}")
        } catch (t: Throwable) {
            onResult("Blocked: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Constructs and inspects a [TelephonyManager.CallComposerException] (API 31+).
     */
    fun inspectCallComposerException(errorCode: Int = 0): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "CallComposerException requires API 31+"
        }
        return try {
            val ex = TelephonyManager.CallComposerException(errorCode, IOException("Call composer I/O probe"))
            val ioMsg = ex.getIOException()?.message ?: "null"
            "CallComposerException(code=${ex.errorCode}, io=$ioMsg)"
        } catch (t: Throwable) {
            "CallComposerException error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Returns the current [ServiceState] with an explicit location-data flag (API 33+).
     */
    @SuppressLint("MissingPermission")
    fun getServiceStateForLocation(includeLocationData: Int): String =
        safeExec("getServiceState(includeLocationData)") { tm ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val ss = tm.getServiceState(includeLocationData)
                ss?.let { "state=${it.state}, operator=${it.operatorAlphaLong}" } ?: "null"
            } else {
                "Requires API 33+"
            }
        }

    /**
     * Registers a [TelephonyCallback] with an explicit [includeLocationData] flag (API 33+).
     */
    @SuppressLint("MissingPermission")
    fun registerTelephonyCallbackWithLocationFlag(
        includeLocationData: Int,
        callback: TelephonyCallback
    ): String = safeExec("registerTelephonyCallback(includeLocationData, executor, callback)") { tm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            tm.registerTelephonyCallback(includeLocationData, context.mainExecutor, callback)
            "Registered TelephonyCallback (includeLocationData=$includeLocationData)"
        } else {
            "Requires API 33+"
        }
    }

    /**
     * Requests a network scan with an explicit [includeLocationData] flag (API 33+).
     */
    @SuppressLint("MissingPermission")
    fun requestNetworkScanWithLocationFlag(
        includeLocationData: Int,
        request: NetworkScanRequest,
        callback: TelephonyScanManager.NetworkScanCallback
    ): NetworkScan? {
        val tm = telephonyManager ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return try {
            tm.requestNetworkScan(includeLocationData, request, context.mainExecutor, callback)
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Catalog of all 14 additional [TelephonyManager] `ACTION_*` broadcast/intent constants
     * with appropriate OS version guards.
     */
    fun getTelephonyActionCatalog(): Map<String, String> {
        val actions = linkedMapOf<String, String>()
        actions["ACTION_CONFIGURE_VOICEMAIL"] = TelephonyManager.ACTION_CONFIGURE_VOICEMAIL
        actions["ACTION_PHONE_STATE_CHANGED"] = TelephonyManager.ACTION_PHONE_STATE_CHANGED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            actions["ACTION_SHOW_VOICEMAIL_NOTIFICATION"] = TelephonyManager.ACTION_SHOW_VOICEMAIL_NOTIFICATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            actions["ACTION_SUBSCRIPTION_CARRIER_IDENTITY_CHANGED"] =
                TelephonyManager.ACTION_SUBSCRIPTION_CARRIER_IDENTITY_CHANGED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            actions["ACTION_NETWORK_COUNTRY_CHANGED"] = TelephonyManager.ACTION_NETWORK_COUNTRY_CHANGED
            actions["ACTION_SECRET_CODE"] = TelephonyManager.ACTION_SECRET_CODE
            actions["ACTION_SUBSCRIPTION_SPECIFIC_CARRIER_IDENTITY_CHANGED"] =
                TelephonyManager.ACTION_SUBSCRIPTION_SPECIFIC_CARRIER_IDENTITY_CHANGED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            actions["ACTION_MULTI_SIM_CONFIG_CHANGED"] = TelephonyManager.ACTION_MULTI_SIM_CONFIG_CHANGED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            actions["ACTION_CARRIER_SIGNAL_DEFAULT_NETWORK_AVAILABLE"] =
                TelephonyManager.ACTION_CARRIER_SIGNAL_DEFAULT_NETWORK_AVAILABLE
            actions["ACTION_CARRIER_SIGNAL_PCO_VALUE"] = TelephonyManager.ACTION_CARRIER_SIGNAL_PCO_VALUE
            actions["ACTION_CARRIER_SIGNAL_REDIRECTED"] = TelephonyManager.ACTION_CARRIER_SIGNAL_REDIRECTED
            actions["ACTION_CARRIER_SIGNAL_REQUEST_NETWORK_FAILED"] =
                TelephonyManager.ACTION_CARRIER_SIGNAL_REQUEST_NETWORK_FAILED
            actions["ACTION_CARRIER_SIGNAL_RESET"] = TelephonyManager.ACTION_CARRIER_SIGNAL_RESET
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            actions["ACTION_RESET_MOBILE_NETWORK_SETTINGS"] =
                TelephonyManager.ACTION_RESET_MOBILE_NETWORK_SETTINGS
        }
        return actions
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

    private inline fun safeExec(label: String, block: (TelephonyManager) -> String): String {
        val tm = telephonyManager ?: return "TelephonyManager unavailable"
        return try {
            block(tm)
        } catch (se: SecurityException) {
            "Permission/Privilege required ($label): ${se.message}"
        } catch (uoe: UnsupportedOperationException) {
            "Unsupported ($label): ${uoe.message}"
        } catch (t: Throwable) {
            "Error ($label): ${t.javaClass.simpleName}: ${t.message}"
        }
    }
}
