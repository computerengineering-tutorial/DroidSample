package com.example.droidsample.enterprise

import android.content.Context
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.AccessNetworkConstants
import android.telephony.SubscriptionManager
import android.telephony.ims.ImsException
import android.telephony.ims.ImsManager
import android.telephony.ims.ImsMmTelManager
import android.telephony.ims.ImsRcsManager
import android.telephony.ims.ImsReasonInfo
import android.telephony.ims.ImsRegistrationAttributes
import android.telephony.ims.ImsStateCallback
import android.telephony.ims.RegistrationManager
import android.telephony.ims.feature.MmTelFeature
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor
import java.util.function.Consumer

/**
 * Represents a selectable SIM / telephony subscription for IMS inspection.
 */
data class SubscriptionOption(
    val subscriptionId: Int,
    val displayName: String,
    val carrierName: String,
    val isDefault: Boolean
)

/**
 * Diagnostic snapshot of [ImsMmTelManager] VoLTE, VoWiFi, VT, Cross-SIM, TTY, and registration state.
 */
data class ImsMmTelSnapshot(
    val subscriptionId: Int,
    val supportedApiLevel: Boolean,
    val registrationStateLabel: String,
    val transportTypeLabel: String,
    val voWiFiModeSetting: Int?,
    val voWiFiModeLabel: String,
    val advancedCallingEnabled: Boolean?,
    val crossSimCallingEnabled: Boolean?,
    val ttyOverVolteEnabled: Boolean?,
    val voWiFiRoamingEnabled: Boolean?,
    val voWiFiSettingEnabled: Boolean?,
    val vtSettingEnabled: Boolean?,
    val provisioningManagerAvailable: Boolean,
    val wfcErrorAction: String,
    val diagnostics: List<String>
)

/**
 * Diagnostic snapshot of [ImsRcsManager] registration state, transport type, and UCE capability info.
 */
data class ImsRcsSnapshot(
    val subscriptionId: Int,
    val supportedApiLevel: Boolean,
    val registrationStateLabel: String,
    val transportTypeLabel: String,
    val uceSettingEnabled: Boolean?,
    val capabilityTypesSummary: List<String>,
    val diagnostics: List<String>
)

/**
 * Lab wrapping [ImsManager], [ImsMmTelManager], and [ImsRcsManager] (API 30+) with
 * [Build.VERSION.SDK_INT] guards and [SecurityException] / [ImsException] handling.
 */
class ImsDiagnosticsLab(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { runnable -> mainHandler.post(runnable) }

    /**
     * Loads available active subscriptions, falling back to default subscription IDs if
     * `READ_PHONE_STATE` is not granted.
     */
    fun loadSubscriptions(): List<SubscriptionOption> {
        val defaultSubId = SubscriptionManager.getDefaultSubscriptionId()
        val options = mutableListOf<SubscriptionOption>()
        val subManager =
            context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager

        if (subManager != null) {
            try {
                @Suppress("MissingPermission")
                val activeList = subManager.activeSubscriptionInfoList
                if (!activeList.isNullOrEmpty()) {
                    activeList.forEach { info ->
                        options += SubscriptionOption(
                            subscriptionId = info.subscriptionId,
                            displayName = info.displayName?.toString().orEmpty()
                                .ifBlank { "SIM ${info.simSlotIndex + 1}" },
                            carrierName = info.carrierName?.toString().orEmpty()
                                .ifBlank { "Carrier" },
                            isDefault = info.subscriptionId == defaultSubId
                        )
                    }
                }
            } catch (_: SecurityException) {
                // Fall back to default subscription IDs below.
            }
        }

        if (options.isEmpty()) {
            if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                options += SubscriptionOption(
                    subscriptionId = defaultSubId,
                    displayName = "Default Subscription",
                    carrierName = "System Default",
                    isDefault = true
                )
            }
            val voiceSubId = SubscriptionManager.getDefaultVoiceSubscriptionId()
            if (voiceSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID &&
                options.none { it.subscriptionId == voiceSubId }
            ) {
                options += SubscriptionOption(
                    subscriptionId = voiceSubId,
                    displayName = "Default Voice Subscription",
                    carrierName = "Voice",
                    isDefault = false
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val dataSubId = SubscriptionManager.getActiveDataSubscriptionId()
                if (dataSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID &&
                    options.none { it.subscriptionId == dataSubId }
                ) {
                    options += SubscriptionOption(
                        subscriptionId = dataSubId,
                        displayName = "Active Data Subscription",
                        carrierName = "Data",
                        isDefault = false
                    )
                }
            }
        }

        if (options.isEmpty()) {
            options += SubscriptionOption(
                subscriptionId = 1,
                displayName = "Fallback Sub #1",
                carrierName = "No active SIM",
                isDefault = true
            )
        }

        return options
    }

    /**
     * Inspects [ImsMmTelManager] settings and asynchronous registration state for [subscriptionId].
     */
    fun inspectMmTel(subscriptionId: Int, onResult: (ImsMmTelSnapshot) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onResult(
                ImsMmTelSnapshot(
                    subscriptionId = subscriptionId,
                    supportedApiLevel = false,
                    registrationStateLabel = "Requires API 30+",
                    transportTypeLabel = "Requires API 30+",
                    voWiFiModeSetting = null,
                    voWiFiModeLabel = "Requires API 30+",
                    advancedCallingEnabled = null,
                    crossSimCallingEnabled = null,
                    ttyOverVolteEnabled = null,
                    voWiFiRoamingEnabled = null,
                    voWiFiSettingEnabled = null,
                    vtSettingEnabled = null,
                    provisioningManagerAvailable = false,
                    wfcErrorAction = "android.telephony.ims.action.WFC_IMS_REGISTRATION_ERROR",
                    diagnostics = listOf(
                        "ImsManager & ImsMmTelManager require Android 11 (API 30+); current SDK is ${Build.VERSION.SDK_INT}."
                    )
                )
            )
            return
        }

        inspectMmTelApi30(subscriptionId, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun inspectMmTelApi30(subscriptionId: Int, onResult: (ImsMmTelSnapshot) -> Unit) {
        val imsManager = context.getSystemService(ImsManager::class.java)
        if (imsManager == null) {
            onResult(
                ImsMmTelSnapshot(
                    subscriptionId = subscriptionId,
                    supportedApiLevel = true,
                    registrationStateLabel = "ImsManager unavailable",
                    transportTypeLabel = "ImsManager unavailable",
                    voWiFiModeSetting = null,
                    voWiFiModeLabel = "Unavailable",
                    advancedCallingEnabled = null,
                    crossSimCallingEnabled = null,
                    ttyOverVolteEnabled = null,
                    voWiFiRoamingEnabled = null,
                    voWiFiSettingEnabled = null,
                    vtSettingEnabled = null,
                    provisioningManagerAvailable = false,
                    wfcErrorAction = ImsManager.ACTION_WFC_IMS_REGISTRATION_ERROR,
                    diagnostics = listOf("ImsManager system service is null on this device.")
                )
            )
            return
        }

        val diagnostics = mutableListOf<String>()
        val mmTelManager = try {
            imsManager.getImsMmTelManager(subscriptionId)
        } catch (e: Exception) {
            diagnostics += "getImsMmTelManager($subscriptionId): ${e.javaClass.simpleName}: ${e.message}"
            null
        }

        val provisioningAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                imsManager.getProvisioningManager(subscriptionId)
                true
            } catch (e: Exception) {
                diagnostics += "getProvisioningManager($subscriptionId): ${e.javaClass.simpleName}: ${e.message}"
                false
            }
        } else {
            diagnostics += "ImsManager.getProvisioningManager requires API 33+ (current: ${Build.VERSION.SDK_INT})."
            false
        }

        if (mmTelManager == null) {
            onResult(
                ImsMmTelSnapshot(
                    subscriptionId = subscriptionId,
                    supportedApiLevel = true,
                    registrationStateLabel = "Unavailable",
                    transportTypeLabel = "Unavailable",
                    voWiFiModeSetting = null,
                    voWiFiModeLabel = "Unavailable",
                    advancedCallingEnabled = null,
                    crossSimCallingEnabled = null,
                    ttyOverVolteEnabled = null,
                    voWiFiRoamingEnabled = null,
                    voWiFiSettingEnabled = null,
                    vtSettingEnabled = null,
                    provisioningManagerAvailable = provisioningAvailable,
                    wfcErrorAction = ImsManager.ACTION_WFC_IMS_REGISTRATION_ERROR,
                    diagnostics = diagnostics
                )
            )
            return
        }

        val voWiFiMode = guardImsCall("getVoWiFiModeSetting", diagnostics) {
            mmTelManager.voWiFiModeSetting
        }
        val advancedCalling = guardImsCall("isAdvancedCallingSettingEnabled", diagnostics) {
            mmTelManager.isAdvancedCallingSettingEnabled
        }
        val crossSimCalling = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            guardImsCall("isCrossSimCallingEnabled", diagnostics) {
                mmTelManager.isCrossSimCallingEnabled
            }
        } else {
            diagnostics += "isCrossSimCallingEnabled requires API 33+ (current: ${Build.VERSION.SDK_INT})."
            null
        }
        val ttyOverVolte = guardImsCall("isTtyOverVolteEnabled", diagnostics) {
            mmTelManager.isTtyOverVolteEnabled
        }
        val voWiFiRoaming = guardImsCall("isVoWiFiRoamingSettingEnabled", diagnostics) {
            mmTelManager.isVoWiFiRoamingSettingEnabled
        }
        val voWiFiSetting = guardImsCall("isVoWiFiSettingEnabled", diagnostics) {
            mmTelManager.isVoWiFiSettingEnabled
        }
        val vtSetting = guardImsCall("isVtSettingEnabled", diagnostics) {
            mmTelManager.isVtSettingEnabled
        }

        var snapshot = ImsMmTelSnapshot(
            subscriptionId = subscriptionId,
            supportedApiLevel = true,
            registrationStateLabel = "Querying...",
            transportTypeLabel = "Querying...",
            voWiFiModeSetting = voWiFiMode,
            voWiFiModeLabel = voWiFiMode?.let(::voWiFiModeLabel) ?: "Restricted / Unavailable",
            advancedCallingEnabled = advancedCalling,
            crossSimCallingEnabled = crossSimCalling,
            ttyOverVolteEnabled = ttyOverVolte,
            voWiFiRoamingEnabled = voWiFiRoaming,
            voWiFiSettingEnabled = voWiFiSetting,
            vtSettingEnabled = vtSetting,
            provisioningManagerAvailable = provisioningAvailable,
            wfcErrorAction = ImsManager.ACTION_WFC_IMS_REGISTRATION_ERROR,
            diagnostics = diagnostics.toList()
        )
        onResult(snapshot)

        try {
            mmTelManager.getRegistrationState(
                mainExecutor,
                Consumer { state ->
                    snapshot = snapshot.copy(registrationStateLabel = registrationStateLabel(state))
                    onResult(snapshot)
                }
            )
        } catch (e: SecurityException) {
            diagnostics += "getRegistrationState: SecurityException: ${e.message}"
            snapshot = snapshot.copy(
                registrationStateLabel = "Permission Denied",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        } catch (e: ImsException) {
            diagnostics += "getRegistrationState: ImsException(${e.code}): ${e.message}"
            snapshot = snapshot.copy(
                registrationStateLabel = "IMS Error (${e.code})",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        } catch (e: Exception) {
            diagnostics += "getRegistrationState: ${e.javaClass.simpleName}: ${e.message}"
            snapshot = snapshot.copy(
                registrationStateLabel = "Unavailable",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        }

        try {
            mmTelManager.getRegistrationTransportType(
                mainExecutor,
                Consumer { transport ->
                    snapshot = snapshot.copy(transportTypeLabel = transportTypeLabel(transport))
                    onResult(snapshot)
                }
            )
        } catch (e: SecurityException) {
            diagnostics += "getRegistrationTransportType: SecurityException: ${e.message}"
            snapshot = snapshot.copy(
                transportTypeLabel = "Permission Denied",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        } catch (e: ImsException) {
            diagnostics += "getRegistrationTransportType: ImsException(${e.code}): ${e.message}"
            snapshot = snapshot.copy(
                transportTypeLabel = "IMS Error (${e.code})",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        } catch (e: Exception) {
            diagnostics += "getRegistrationTransportType: ${e.javaClass.simpleName}: ${e.message}"
            snapshot = snapshot.copy(
                transportTypeLabel = "Unavailable",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        }
    }

    /**
     * Inspects [ImsRcsManager] registration state, transport type, and UCE capability info.
     */
    fun inspectRcs(subscriptionId: Int, onResult: (ImsRcsSnapshot) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onResult(
                ImsRcsSnapshot(
                    subscriptionId = subscriptionId,
                    supportedApiLevel = false,
                    registrationStateLabel = "Requires API 30+",
                    transportTypeLabel = "Requires API 30+",
                    uceSettingEnabled = null,
                    capabilityTypesSummary = listOf("RCS UCE requires API 31+"),
                    diagnostics = listOf(
                        "ImsRcsManager requires Android 11 (API 30+); current SDK is ${Build.VERSION.SDK_INT}."
                    )
                )
            )
            return
        }

        inspectRcsApi30(subscriptionId, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun inspectRcsApi30(subscriptionId: Int, onResult: (ImsRcsSnapshot) -> Unit) {
        val imsManager = context.getSystemService(ImsManager::class.java)
        if (imsManager == null) {
            onResult(
                ImsRcsSnapshot(
                    subscriptionId = subscriptionId,
                    supportedApiLevel = true,
                    registrationStateLabel = "ImsManager unavailable",
                    transportTypeLabel = "ImsManager unavailable",
                    uceSettingEnabled = null,
                    capabilityTypesSummary = emptyList(),
                    diagnostics = listOf("ImsManager system service is null on this device.")
                )
            )
            return
        }

        val diagnostics = mutableListOf<String>()
        val rcsManager: ImsRcsManager? = try {
            imsManager.getImsRcsManager(subscriptionId)
        } catch (e: Exception) {
            diagnostics += "getImsRcsManager($subscriptionId): ${e.javaClass.simpleName}: ${e.message}"
            null
        }

        if (rcsManager == null) {
            onResult(
                ImsRcsSnapshot(
                    subscriptionId = subscriptionId,
                    supportedApiLevel = true,
                    registrationStateLabel = "Unavailable",
                    transportTypeLabel = "Unavailable",
                    uceSettingEnabled = null,
                    capabilityTypesSummary = emptyList(),
                    diagnostics = diagnostics
                )
            )
            return
        }

        val capabilitySummaries = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                rcsCapabilityTypeLabel(ImsRcsManager.CAPABILITY_TYPE_NONE),
                rcsCapabilityTypeLabel(ImsRcsManager.CAPABILITY_TYPE_OPTIONS_UCE),
                rcsCapabilityTypeLabel(ImsRcsManager.CAPABILITY_TYPE_PRESENCE_UCE)
            )
        } else {
            diagnostics += "ImsRcsManager UCE adapter & capability constants require API 31+."
            listOf("Requires API 31+")
        }

        val uceEnabled: Boolean? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            guardImsCall("getUceAdapter().isUceSettingEnabled", diagnostics) {
                rcsManager.uceAdapter.isUceSettingEnabled
            }
        } else {
            null
        }

        var snapshot = ImsRcsSnapshot(
            subscriptionId = subscriptionId,
            supportedApiLevel = true,
            registrationStateLabel = "Querying...",
            transportTypeLabel = "Querying...",
            uceSettingEnabled = uceEnabled,
            capabilityTypesSummary = capabilitySummaries,
            diagnostics = diagnostics.toList()
        )
        onResult(snapshot)

        try {
            rcsManager.getRegistrationState(
                mainExecutor,
                Consumer { state ->
                    snapshot = snapshot.copy(registrationStateLabel = registrationStateLabel(state))
                    onResult(snapshot)
                }
            )
        } catch (e: SecurityException) {
            diagnostics += "RCS getRegistrationState: SecurityException: ${e.message}"
            snapshot = snapshot.copy(
                registrationStateLabel = "Permission Denied",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        } catch (e: ImsException) {
            diagnostics += "RCS getRegistrationState: ImsException(${e.code}): ${e.message}"
            snapshot = snapshot.copy(
                registrationStateLabel = "IMS Error (${e.code})",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        } catch (e: Exception) {
            diagnostics += "RCS getRegistrationState: ${e.javaClass.simpleName}: ${e.message}"
            snapshot = snapshot.copy(
                registrationStateLabel = "Unavailable",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        }

        try {
            rcsManager.getRegistrationTransportType(
                mainExecutor,
                Consumer { transport ->
                    snapshot = snapshot.copy(transportTypeLabel = transportTypeLabel(transport))
                    onResult(snapshot)
                }
            )
        } catch (e: SecurityException) {
            diagnostics += "RCS getRegistrationTransportType: SecurityException: ${e.message}"
            snapshot = snapshot.copy(
                transportTypeLabel = "Permission Denied",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        } catch (e: ImsException) {
            diagnostics += "RCS getRegistrationTransportType: ImsException(${e.code}): ${e.message}"
            snapshot = snapshot.copy(
                transportTypeLabel = "IMS Error (${e.code})",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        } catch (e: Exception) {
            diagnostics += "RCS getRegistrationTransportType: ${e.javaClass.simpleName}: ${e.message}"
            snapshot = snapshot.copy(
                transportTypeLabel = "Unavailable",
                diagnostics = diagnostics.toList()
            )
            onResult(snapshot)
        }
    }

    /**
     * Maps [ImsMmTelManager] VoWiFi mode constants to human-readable labels.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun voWiFiModeLabel(mode: Int): String = when (mode) {
        ImsMmTelManager.WIFI_MODE_WIFI_ONLY -> "Wi-Fi Only (WIFI_MODE_WIFI_ONLY)"
        ImsMmTelManager.WIFI_MODE_CELLULAR_PREFERRED -> "Cellular Preferred (WIFI_MODE_CELLULAR_PREFERRED)"
        ImsMmTelManager.WIFI_MODE_WIFI_PREFERRED -> "Wi-Fi Preferred (WIFI_MODE_WIFI_PREFERRED)"
        else -> "Unknown Mode ($mode)"
    }

    /**
     * Maps [ImsRcsManager] capability type constants to human-readable labels.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun rcsCapabilityTypeLabel(capabilityType: Int): String = when (capabilityType) {
        ImsRcsManager.CAPABILITY_TYPE_NONE -> "None (CAPABILITY_TYPE_NONE)"
        ImsRcsManager.CAPABILITY_TYPE_OPTIONS_UCE -> "SIP OPTIONS UCE (CAPABILITY_TYPE_OPTIONS_UCE)"
        ImsRcsManager.CAPABILITY_TYPE_PRESENCE_UCE -> "Presence UCE (CAPABILITY_TYPE_PRESENCE_UCE)"
        else -> "Capability ($capabilityType)"
    }

    /**
     * Builds an [IntentFilter] for [ImsManager.ACTION_WFC_IMS_REGISTRATION_ERROR] on API 30+.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun buildWfcErrorIntentFilter(): IntentFilter =
        IntentFilter(ImsManager.ACTION_WFC_IMS_REGISTRATION_ERROR)

    /**
     * Registers live [RegistrationManager.RegistrationCallback], [ImsMmTelManager.CapabilityCallback],
     * and (on API 33+) [ImsStateCallback] on [ImsMmTelManager] for [subscriptionId].
     * Returns an unregister lambda that cleans up all registered callbacks.
     */
    fun registerMmTelCallbacks(subscriptionId: Int, onEvent: (String) -> Unit): () -> Unit {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onEvent("MMTEL callbacks require API 30+ (current: ${Build.VERSION.SDK_INT})")
            return {}
        }
        return registerMmTelCallbacksApi30(subscriptionId, onEvent)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun registerMmTelCallbacksApi30(subscriptionId: Int, onEvent: (String) -> Unit): () -> Unit {
        val imsManager = context.getSystemService(ImsManager::class.java)
        val mmTelManager = runCatching { imsManager?.getImsMmTelManager(subscriptionId) }.getOrNull()
        if (mmTelManager == null) {
            onEvent("ImsMmTelManager unavailable for subId=$subscriptionId")
            return {}
        }

        val regCallback = object : RegistrationManager.RegistrationCallback() {
            override fun onRegistered(attributes: ImsRegistrationAttributes) {
                onEvent("MMTEL Reg: Registered (${transportTypeLabel(attributes.transportType)})")
            }

            override fun onRegistering(attributes: ImsRegistrationAttributes) {
                onEvent("MMTEL Reg: Registering (${transportTypeLabel(attributes.transportType)})")
            }

            override fun onUnregistered(info: ImsReasonInfo) {
                onEvent("MMTEL Reg: Unregistered (code=${info.code}, msg=${info.extraMessage})")
            }

            override fun onTechnologyChangeFailed(imsTransportType: Int, info: ImsReasonInfo) {
                onEvent("MMTEL Reg: TechChangeFailed (${transportTypeLabel(imsTransportType)}, code=${info.code})")
            }
        }

        val capCallback = object : ImsMmTelManager.CapabilityCallback() {
            override fun onCapabilitiesStatusChanged(capabilities: MmTelFeature.MmTelCapabilities) {
                val voice = capabilities.isCapable(MmTelFeature.MmTelCapabilities.CAPABILITY_TYPE_VOICE)
                val video = capabilities.isCapable(MmTelFeature.MmTelCapabilities.CAPABILITY_TYPE_VIDEO)
                val sms = capabilities.isCapable(MmTelFeature.MmTelCapabilities.CAPABILITY_TYPE_SMS)
                val ut = capabilities.isCapable(MmTelFeature.MmTelCapabilities.CAPABILITY_TYPE_UT)
                onEvent("MMTEL Cap: voice=$voice, video=$video, sms=$sms, ut=$ut")
            }
        }

        var regRegistered = false
        var capRegistered = false
        try {
            mmTelManager.registerImsRegistrationCallback(mainExecutor, regCallback)
            regRegistered = true
            onEvent("Registered MMTEL RegistrationCallback (subId=$subscriptionId)")
        } catch (e: Exception) {
            onEvent("registerImsRegistrationCallback: ${e.javaClass.simpleName}: ${e.message}")
        }

        try {
            mmTelManager.registerMmTelCapabilityCallback(mainExecutor, capCallback)
            capRegistered = true
            onEvent("Registered MMTEL CapabilityCallback (subId=$subscriptionId)")
        } catch (e: Exception) {
            onEvent("registerMmTelCapabilityCallback: ${e.javaClass.simpleName}: ${e.message}")
        }

        val unregisterState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerMmTelStateCallbackApi33(mmTelManager, subscriptionId, onEvent)
        } else {
            {}
        }

        return {
            if (regRegistered) {
                runCatching { mmTelManager.unregisterImsRegistrationCallback(regCallback) }
                onEvent("Unregistered MMTEL RegistrationCallback")
            }
            if (capRegistered) {
                runCatching { mmTelManager.unregisterMmTelCapabilityCallback(capCallback) }
                onEvent("Unregistered MMTEL CapabilityCallback")
            }
            unregisterState()
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun registerMmTelStateCallbackApi33(
        mmTelManager: ImsMmTelManager,
        subscriptionId: Int,
        onEvent: (String) -> Unit
    ): () -> Unit {
        val stateCallback = object : ImsStateCallback() {
            override fun onAvailable() {
                onEvent("MMTEL State (subId=$subscriptionId): Available")
            }

            override fun onUnavailable(reason: Int) {
                onEvent("MMTEL State (subId=$subscriptionId): Unavailable (reason=$reason)")
            }

            override fun onError() {
                onEvent("MMTEL State (subId=$subscriptionId): Error")
            }
        }
        var registered = false
        try {
            mmTelManager.registerImsStateCallback(mainExecutor, stateCallback)
            registered = true
            onEvent("Registered MMTEL ImsStateCallback (subId=$subscriptionId)")
        } catch (e: Exception) {
            onEvent("MMTEL registerImsStateCallback: ${e.javaClass.simpleName}: ${e.message}")
        }
        return {
            if (registered) {
                runCatching { mmTelManager.unregisterImsStateCallback(stateCallback) }
                onEvent("Unregistered MMTEL ImsStateCallback")
            }
        }
    }

    /**
     * Registers live [RegistrationManager.RegistrationCallback] and (on API 33+) [ImsStateCallback]
     * on [ImsRcsManager] for [subscriptionId]. Returns an unregister lambda.
     */
    fun registerRcsCallbacks(subscriptionId: Int, onEvent: (String) -> Unit): () -> Unit {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onEvent("RCS callbacks require API 30+ (current: ${Build.VERSION.SDK_INT})")
            return {}
        }
        return registerRcsCallbacksApi30(subscriptionId, onEvent)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun registerRcsCallbacksApi30(subscriptionId: Int, onEvent: (String) -> Unit): () -> Unit {
        val imsManager = context.getSystemService(ImsManager::class.java)
        val rcsManager = runCatching { imsManager?.getImsRcsManager(subscriptionId) }.getOrNull()
        if (rcsManager == null) {
            onEvent("ImsRcsManager unavailable for subId=$subscriptionId")
            return {}
        }

        val regCallback = object : RegistrationManager.RegistrationCallback() {
            override fun onRegistered(attributes: ImsRegistrationAttributes) {
                onEvent("RCS Reg: Registered (${transportTypeLabel(attributes.transportType)})")
            }

            override fun onRegistering(attributes: ImsRegistrationAttributes) {
                onEvent("RCS Reg: Registering (${transportTypeLabel(attributes.transportType)})")
            }

            override fun onUnregistered(info: ImsReasonInfo) {
                onEvent("RCS Reg: Unregistered (code=${info.code}, msg=${info.extraMessage})")
            }

            override fun onTechnologyChangeFailed(imsTransportType: Int, info: ImsReasonInfo) {
                onEvent("RCS Reg: TechChangeFailed (${transportTypeLabel(imsTransportType)}, code=${info.code})")
            }
        }

        var regRegistered = false
        try {
            rcsManager.registerImsRegistrationCallback(mainExecutor, regCallback)
            regRegistered = true
            onEvent("Registered RCS RegistrationCallback (subId=$subscriptionId)")
        } catch (e: Exception) {
            onEvent("RCS registerImsRegistrationCallback: ${e.javaClass.simpleName}: ${e.message}")
        }

        val unregisterState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerRcsStateCallbackApi33(rcsManager, subscriptionId, onEvent)
        } else {
            {}
        }

        return {
            if (regRegistered) {
                runCatching { rcsManager.unregisterImsRegistrationCallback(regCallback) }
                onEvent("Unregistered RCS RegistrationCallback")
            }
            unregisterState()
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun registerRcsStateCallbackApi33(
        rcsManager: ImsRcsManager,
        subscriptionId: Int,
        onEvent: (String) -> Unit
    ): () -> Unit {
        val stateCallback = object : ImsStateCallback() {
            override fun onAvailable() {
                onEvent("RCS State (subId=$subscriptionId): Available")
            }

            override fun onUnavailable(reason: Int) {
                onEvent("RCS State (subId=$subscriptionId): Unavailable (reason=$reason)")
            }

            override fun onError() {
                onEvent("RCS State (subId=$subscriptionId): Error")
            }
        }
        var registered = false
        try {
            rcsManager.registerImsStateCallback(mainExecutor, stateCallback)
            registered = true
            onEvent("Registered RCS ImsStateCallback (subId=$subscriptionId)")
        } catch (e: Exception) {
            onEvent("RCS registerImsStateCallback: ${e.javaClass.simpleName}: ${e.message}")
        }
        return {
            if (registered) {
                runCatching { rcsManager.unregisterImsStateCallback(stateCallback) }
                onEvent("Unregistered RCS ImsStateCallback")
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun registrationStateLabel(state: Int): String = when (state) {
        RegistrationManager.REGISTRATION_STATE_NOT_REGISTERED -> "Not Registered"
        RegistrationManager.REGISTRATION_STATE_REGISTERING -> "Registering"
        RegistrationManager.REGISTRATION_STATE_REGISTERED -> "Registered"
        else -> "State ($state)"
    }

    private fun transportTypeLabel(transport: Int): String = when (transport) {
        AccessNetworkConstants.TRANSPORT_TYPE_WWAN -> "WWAN (Cellular)"
        AccessNetworkConstants.TRANSPORT_TYPE_WLAN -> "WLAN (Wi-Fi)"
        else -> "Transport ($transport)"
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private inline fun <T> guardImsCall(
        label: String,
        diagnostics: MutableList<String>,
        block: () -> T
    ): T? {
        return try {
            block()
        } catch (e: SecurityException) {
            diagnostics += "$label: SecurityException (requires carrier privilege / READ_PRIVILEGED_PHONE_STATE): ${e.message}"
            null
        } catch (e: ImsException) {
            diagnostics += "$label: ImsException(${e.code}): ${e.message}"
            null
        } catch (e: Exception) {
            diagnostics += "$label: ${e.javaClass.simpleName}: ${e.message}"
            null
        }
    }
}
