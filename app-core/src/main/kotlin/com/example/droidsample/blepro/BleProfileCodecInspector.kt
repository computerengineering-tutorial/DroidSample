package com.example.droidsample.blepro

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothAssignedNumbers
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothCodecStatus
import android.bluetooth.BluetoothCodecType
import android.bluetooth.BluetoothCsipSetCoordinator
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHearingAid
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothLeAudio
import android.bluetooth.BluetoothLeAudioCodecConfig
import android.bluetooth.BluetoothLeAudioCodecStatus
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Snapshot of a connected or bound [BluetoothProfile] (`A2DP`, `LE_AUDIO`, `CSIP_SET_COORDINATOR`).
 */
data class BluetoothProfileSnapshot(
    val profileId: Int,
    val profileName: String,
    val isSupportedOnApi: Boolean,
    val isProxyConnected: Boolean = false,
    val connectedDevices: List<String> = emptyList(),
    val statusNote: String = "Not queried",
)

/**
 * Decoded [BluetoothCodecType] metadata from `BluetoothA2dp.getSupportedCodecTypes()` (API 33+).
 */
data class CodecTypeSummary(
    val codecName: String,
    val codecId: Long,
    val codecIdLabel: String = "",
    val isMandatory: Boolean,
)

/**
 * Decoded [BluetoothCodecConfig] summary for UI inspection.
 */
data class CodecConfigSummary(
    val codecName: String,
    val sampleRateLabel: String,
    val bitsPerSampleLabel: String,
    val channelModeLabel: String,
    val priorityLabel: String,
    val isMandatory: Boolean,
    val codecSpecificSummary: String = "",
)

/**
 * HID subclass options mapped to [BluetoothHidDevice]` SUBCLASS1_*` constants on API 28+.
 */
enum class HidSubclassOption(
    /** Human-readable label for UI chips. */
    val label: String,
) {
    /** Generic uncategorized HID device (`SUBCLASS1_NONE`). */
    NONE("None"),
    /** Keyboard HID subclass (`SUBCLASS1_KEYBOARD`). */
    KEYBOARD("Keyboard"),
    /** Mouse HID subclass (`SUBCLASS1_MOUSE`). */
    MOUSE("Mouse"),
    /** Combo keyboard + mouse HID subclass (`SUBCLASS1_COMBO`). */
    COMBO("Combo"),
}

/**
 * HID report types mapped to [BluetoothHidDevice]` REPORT_TYPE_*` constants on API 28+.
 */
enum class HidReportTypeOption(
    /** Human-readable label for UI chips. */
    val label: String,
) {
    /** Input report (`REPORT_TYPE_INPUT`). */
    INPUT("Input"),
    /** Output report (`REPORT_TYPE_OUTPUT`). */
    OUTPUT("Output"),
    /** Feature report (`REPORT_TYPE_FEATURE`). */
    FEATURE("Feature"),
}

/**
 * HID handshake error codes mapped to [BluetoothHidDevice]` ERROR_RSP_*` constants on API 28+.
 */
enum class HidErrorResponseOption(
    /** Human-readable label for UI chips. */
    val label: String,
) {
    /** Handshake success (`ERROR_RSP_SUCCESS`). */
    SUCCESS("Success"),
    /** Device not ready (`ERROR_RSP_NOT_READY`). */
    NOT_READY("Not Ready"),
    /** Invalid report ID (`ERROR_RSP_INVALID_RPT_ID`). */
    INVALID_RPT_ID("Invalid Rpt ID"),
    /** Unsupported request (`ERROR_RSP_UNSUPPORTED_REQ`). */
    UNSUPPORTED_REQ("Unsupported"),
    /** Invalid parameter (`ERROR_RSP_INVALID_PARAM`). */
    INVALID_PARAM("Invalid Param"),
    /** Unknown error (`ERROR_RSP_UNKNOWN`). */
    UNKNOWN("Unknown"),
}

/**
 * Summary of [BluetoothHidDeviceAppSdpSettings] registered with [BluetoothHidDevice].
 */
data class HidSdpSummary(
    val name: String,
    val description: String,
    val provider: String,
    val subclassLabel: String,
    val descriptorByteCount: Int,
)

/**
 * Summary of [BluetoothHidDeviceAppQosSettings] for IN or OUT HID channels.
 */
data class HidQosSummary(
    val direction: String,
    val serviceTypeLabel: String,
    val tokenRate: Int,
    val tokenBucketSize: Int,
    val peakBandwidth: Int,
    val latency: Int,
    val delayVariation: Int,
)

/**
 * Connected or matching HID host device inspected via [BluetoothHidDevice].
 */
data class HidDeviceConnectionInfo(
    val name: String,
    val address: String,
    val connectionStateLabel: String,
    val isMatchingConnectedOrConnecting: Boolean,
)

/**
 * Selectable LC3 sample rates for building [BluetoothLeAudioCodecConfig] on API 33+.
 */
enum class LeAudioSampleRateOption(
    /** Human-readable label for UI chips. */
    val label: String,
) {
    /** 16 kHz (`SAMPLE_RATE_16000`). */
    RATE_16000("16 kHz"),
    /** 24 kHz (`SAMPLE_RATE_24000`). */
    RATE_24000("24 kHz"),
    /** 32 kHz (`SAMPLE_RATE_32000`). */
    RATE_32000("32 kHz"),
    /** 48 kHz (`SAMPLE_RATE_48000`). */
    RATE_48000("48 kHz"),
}

/**
 * Selectable bit depths for building [BluetoothLeAudioCodecConfig] on API 33+.
 */
enum class LeAudioBitsOption(
    /** Human-readable label for UI chips. */
    val label: String,
) {
    /** 16-bit PCM (`BITS_PER_SAMPLE_16`). */
    BITS_16("16-bit"),
    /** 24-bit PCM (`BITS_PER_SAMPLE_24`). */
    BITS_24("24-bit"),
    /** 32-bit PCM (`BITS_PER_SAMPLE_32`). */
    BITS_32("32-bit"),
}

/**
 * Selectable channel counts for building [BluetoothLeAudioCodecConfig] on API 33+.
 */
enum class LeAudioChannelOption(
    /** Human-readable label for UI chips. */
    val label: String,
) {
    /** Single mono channel (`CHANNEL_COUNT_1`). */
    MONO("Mono (1ch)"),
    /** Dual stereo channels (`CHANNEL_COUNT_2`). */
    STEREO("Stereo (2ch)"),
}

/**
 * Selectable LC3 frame durations for building [BluetoothLeAudioCodecConfig] on API 33+.
 */
enum class LeAudioFrameDurationOption(
    /** Human-readable label for UI chips. */
    val label: String,
) {
    /** 7.5 ms frame duration (`FRAME_DURATION_7500`). */
    US_7500("7.5 ms"),
    /** 10 ms frame duration (`FRAME_DURATION_10000`). */
    US_10000("10 ms"),
}

/**
 * Connected or matching LE Audio device inspected via [BluetoothLeAudio] on API 33+.
 */
data class LeAudioDeviceInfo(
    val name: String,
    val address: String,
    val connectionStateLabel: String,
    val groupId: Int,
    val isValidGroup: Boolean,
    val groupLeadDeviceLabel: String,
)

/**
 * Decoded [BluetoothLeAudioCodecConfig] metadata for UI inspection on API 33+.
 */
data class LeAudioCodecConfigSummary(
    val codecType: Int,
    val codecTypeLabel: String,
    val codecName: String,
    val codecPriorityLabel: String,
    val sampleRateLabel: String,
    val bitsPerSampleLabel: String,
    val channelCountLabel: String,
    val frameDurationLabel: String,
    val octetsPerFrame: Int,
    val minOctetsPerFrame: Int,
    val maxOctetsPerFrame: Int,
)

/**
 * Decoded [BluetoothLeAudioCodecStatus] snapshot with input/output configs and capabilities.
 */
data class LeAudioCodecStatusSummary(
    val inputCodecConfig: LeAudioCodecConfigSummary?,
    val outputCodecConfig: LeAudioCodecConfigSummary?,
    val isInputSelectable: Boolean,
    val isOutputSelectable: Boolean,
    val inputLocalCapabilities: List<LeAudioCodecConfigSummary>,
    val outputLocalCapabilities: List<LeAudioCodecConfigSummary>,
    val inputSelectableCapabilities: List<LeAudioCodecConfigSummary>,
    val outputSelectableCapabilities: List<LeAudioCodecConfigSummary>,
    val sourceNote: String,
)

/**
 * Aggregated state for [BleProfileCodecInspector].
 */
data class ProfileCodecInspectorState(
    val isBluetoothEnabled: Boolean = false,
    val profiles: List<BluetoothProfileSnapshot> = emptyList(),
    val a2dpPlayingDevices: List<String> = emptyList(),
    val supportedA2dpCodecTypes: List<CodecTypeSummary> = emptyList(),
    val csipSummary: String = "CSIP Set Coordinator not queried",
    val hearingAidSummary: String = "Hearing Aid not queried",
    val hidDeviceSummary: String = "HID Device not queried",
    val hidAppRegistered: Boolean = false,
    val hidAppStatusNote: String = "HID app not registered",
    val hidProtocolMode: String = "Report Mode",
    val hidConnectedDevices: List<HidDeviceConnectionInfo> = emptyList(),
    val hidSdpSummary: HidSdpSummary? = null,
    val hidQosInSummary: HidQosSummary? = null,
    val hidQosOutSummary: HidQosSummary? = null,
    val hidCallbackLog: List<String> = emptyList(),
    val leAudioSummary: String = "LE Audio not queried",
    val leAudioDevices: List<LeAudioDeviceInfo> = emptyList(),
    val leAudioCodecStatus: LeAudioCodecStatusSummary? = null,
    val activeCodecStatusSummary: String = "No BluetoothCodecStatus received yet.",
    val localCodecCapabilities: List<CodecConfigSummary> = emptyList(),
    val selectableCodecCapabilities: List<CodecConfigSummary> = emptyList(),
    val lastUpdatedMillis: Long = 0L,
)

/**
 * Inspects [BluetoothProfile] proxies (`A2DP`, `LE_AUDIO`, `CSIP_SET_COORDINATOR`),
 * [BluetoothA2dp] playback/codec capabilities, and [BluetoothCodecConfig] / [BluetoothCodecStatus].
 */
class BleProfileCodecInspector(
    private val context: Context,
) {
    private val _state = MutableStateFlow(ProfileCodecInspectorState())
    /** Current [ProfileCodecInspectorState] exposed to the UI. */
    val state: StateFlow<ProfileCodecInspectorState> = _state.asStateFlow()

    private val activeProxies = mutableMapOf<Int, BluetoothProfile>()

    /**
     * Queries [BluetoothProfile.A2DP], [BluetoothProfile.LE_AUDIO], and
     * [BluetoothProfile.CSIP_SET_COORDINATOR] via [BluetoothAdapter.getProfileProxy].
     */
    @SuppressLint("MissingPermission")
    fun refreshProfiles() {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _state.update {
                it.copy(
                    isBluetoothEnabled = false,
                    profiles = buildUnavailableSnapshots("Bluetooth adapter disabled or unavailable"),
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
            return
        }

        if (!hasConnectPermission()) {
            _state.update {
                it.copy(
                    isBluetoothEnabled = true,
                    profiles = buildUnavailableSnapshots("Missing BLUETOOTH_CONNECT permission"),
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
            return
        }

        releaseProxies()
        _state.update {
            it.copy(
                isBluetoothEnabled = true,
                profiles = buildInitialSnapshots(),
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }

        bindProfile(adapter, BluetoothProfile.A2DP, "A2DP")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            bindProfile(adapter, BluetoothProfile.HID_DEVICE, "HID Device")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            bindProfile(adapter, BluetoothProfile.HEARING_AID, "Hearing Aid")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bindProfile(adapter, BluetoothProfile.LE_AUDIO, "LE Audio")
            bindProfile(adapter, BluetoothProfile.CSIP_SET_COORDINATOR, "CSIP Set Coordinator")
        }
    }

    /**
     * Decodes a [BluetoothCodecStatus] instance (for example from [BluetoothCodecStatus.EXTRA_CODEC_STATUS])
     * into UI-ready [CodecConfigSummary] lists.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun inspectCodecStatus(status: BluetoothCodecStatus) {
        val current = status.codecConfig?.let { summarizeCodecConfig(it) }
        val localCaps = status.codecsLocalCapabilities.map { summarizeCodecConfig(it) }
        val selectableCaps = status.codecsSelectableCapabilities.map { summarizeCodecConfig(it) }
        val selectableCheck = status.codecConfig?.let { status.isCodecConfigSelectable(it) } ?: false

        _state.update {
            it.copy(
                activeCodecStatusSummary = current?.let { cfg ->
                    "${cfg.codecName} @ ${cfg.sampleRateLabel}, ${cfg.bitsPerSampleLabel}, ${cfg.channelModeLabel} (selectable=$selectableCheck)"
                } ?: "CodecConfig is null",
                localCodecCapabilities = localCaps,
                selectableCodecCapabilities = selectableCaps,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    /**
     * Closes all bound [BluetoothProfile] proxies via [BluetoothAdapter.closeProfileProxy],
     * unregisters any active [BluetoothHidDevice] app on API 28+, and closes any
     * [BluetoothCsipSetCoordinator] or [BluetoothLeAudio] instance on API 33+.
     */
    @SuppressLint("MissingPermission")
    fun releaseProxies() {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: return
        activeProxies.forEach { (profileId, proxy) ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    proxy is BluetoothHidDevice &&
                    _state.value.hidAppRegistered
                ) {
                    proxy.unregisterApp()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (proxy is BluetoothCsipSetCoordinator) {
                        proxy.close()
                    } else if (proxy is BluetoothLeAudio) {
                        proxy.close()
                    }
                }
                adapter.closeProfileProxy(profileId, proxy)
            } catch (_: Throwable) {
            }
        }
        activeProxies.clear()
        _state.update {
            it.copy(
                hidAppRegistered = false,
                hidAppStatusNote = "HID app unregistered (proxies released)",
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    /**
     * Decodes A2DP, HID Device, Hearing Aid, LE Audio, CSIP, and codec-status broadcast [Intent] updates from
     * [BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED],
     * [BluetoothA2dp.ACTION_PLAYING_STATE_CHANGED],
     * [BluetoothHidDevice.ACTION_CONNECTION_STATE_CHANGED],
     * [BluetoothHearingAid.ACTION_CONNECTION_STATE_CHANGED],
     * [BluetoothLeAudio.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED],
     * [BluetoothCsipSetCoordinator.ACTION_CSIS_CONNECTION_STATE_CHANGED],
     * [BluetoothCodecStatus.EXTRA_CODEC_STATUS], and
     * [BluetoothLeAudioCodecStatus.EXTRA_LE_AUDIO_CODEC_STATUS].
     */
    fun handleProfileBroadcastIntent(intent: Intent): String {
        val action = intent.action ?: return "No action"
        val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
        val prevState = intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, -1)
        return when (action) {
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ->
                "A2DP connection: $prevState -> $state"
            BluetoothA2dp.ACTION_PLAYING_STATE_CHANGED -> {
                val playLabel = when (state) {
                    BluetoothA2dp.STATE_PLAYING -> "PLAYING"
                    BluetoothA2dp.STATE_NOT_PLAYING -> "NOT_PLAYING"
                    else -> "STATE($state)"
                }
                "A2DP playing state: $playLabel"
            }
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    action == BluetoothCsipSetCoordinator.ACTION_CSIS_CONNECTION_STATE_CHANGED
                ) {
                    "CSIP connection: $prevState -> $state"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    action == BluetoothLeAudio.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED
                ) {
                    refreshLeAudioState()
                    "LE Audio connection: ${decodeProfileState(prevState)} -> ${decodeProfileState(state)}"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    action == BluetoothHearingAid.ACTION_CONNECTION_STATE_CHANGED
                ) {
                    "Hearing Aid connection: $prevState -> $state"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    action == BluetoothHidDevice.ACTION_CONNECTION_STATE_CHANGED
                ) {
                    refreshHidDeviceState()
                    "HID Device connection: ${decodeProfileState(prevState)} -> ${decodeProfileState(state)}"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    intent.hasExtra(BluetoothLeAudioCodecStatus.EXTRA_LE_AUDIO_CODEC_STATUS)
                ) {
                    val leCodecStatus = intent.getParcelableExtra(
                        BluetoothLeAudioCodecStatus.EXTRA_LE_AUDIO_CODEC_STATUS,
                        BluetoothLeAudioCodecStatus::class.java,
                    )
                    if (leCodecStatus != null) {
                        inspectLeAudioCodecStatus(leCodecStatus, "Broadcast EXTRA_LE_AUDIO_CODEC_STATUS")
                        "LE Audio CodecStatus updated"
                    } else {
                        "LE Audio CodecStatus extra null"
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    intent.hasExtra(BluetoothCodecStatus.EXTRA_CODEC_STATUS)
                ) {
                    val codecStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(
                            BluetoothCodecStatus.EXTRA_CODEC_STATUS,
                            BluetoothCodecStatus::class.java,
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothCodecStatus.EXTRA_CODEC_STATUS)
                    }
                    if (codecStatus != null) {
                        inspectCodecStatus(codecStatus)
                        "CodecStatus updated"
                    } else {
                        "CodecStatus extra null"
                    }
                } else {
                    "Unhandled action: $action"
                }
            }
        }
    }

    /**
     * Builds an [IntentFilter] covering A2DP, HID Device, Hearing Aid, LE Audio, and CSIP state actions.
     */
    fun buildProfileBroadcastFilter(): IntentFilter = IntentFilter().apply {
        addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        addAction(BluetoothA2dp.ACTION_PLAYING_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            addAction(BluetoothHidDevice.ACTION_CONNECTION_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            addAction(BluetoothHearingAid.ACTION_CONNECTION_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            addAction(BluetoothLeAudio.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED)
            addAction(BluetoothCsipSetCoordinator.ACTION_CSIS_CONNECTION_STATE_CHANGED)
        }
    }

    @SuppressLint("MissingPermission")
    private fun bindProfile(adapter: BluetoothAdapter, profileId: Int, name: String) {
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                activeProxies[profile] = proxy
                val devices = try {
                    proxy.connectedDevices.map { dev ->
                        "${safeDeviceName(dev) ?: "Unknown"} (${dev.address})"
                    }
                } catch (_: SecurityException) {
                    emptyList()
                }

                updateProfileSnapshot(
                    profileId = profile,
                    snapshot = BluetoothProfileSnapshot(
                        profileId = profile,
                        profileName = name,
                        isSupportedOnApi = true,
                        isProxyConnected = true,
                        connectedDevices = devices,
                        statusNote = if (devices.isEmpty()) "Bound (0 connected)" else "Bound (${devices.size} connected)",
                    ),
                )

                if (profile == BluetoothProfile.A2DP && proxy is BluetoothA2dp) {
                    inspectA2dpProxy(proxy)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    profile == BluetoothProfile.HID_DEVICE &&
                    proxy is BluetoothHidDevice
                ) {
                    inspectHidDeviceProxyApi28(proxy)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    profile == BluetoothProfile.HEARING_AID &&
                    proxy is BluetoothHearingAid
                ) {
                    inspectHearingAidProxyApi29(proxy)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    profile == BluetoothProfile.LE_AUDIO &&
                    proxy is BluetoothLeAudio
                ) {
                    inspectLeAudioProxyApi33(proxy)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    profile == BluetoothProfile.CSIP_SET_COORDINATOR &&
                    proxy is BluetoothCsipSetCoordinator
                ) {
                    inspectCsipProxyApi33(proxy)
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                activeProxies.remove(profile)
                updateProfileSnapshot(
                    profileId = profile,
                    snapshot = BluetoothProfileSnapshot(
                        profileId = profile,
                        profileName = name,
                        isSupportedOnApi = true,
                        isProxyConnected = false,
                        statusNote = "Disconnected",
                    ),
                )
            }
        }

        try {
            val requested = adapter.getProfileProxy(context, listener, profileId)
            if (!requested) {
                updateProfileSnapshot(
                    profileId = profileId,
                    snapshot = BluetoothProfileSnapshot(
                        profileId = profileId,
                        profileName = name,
                        isSupportedOnApi = true,
                        isProxyConnected = false,
                        statusNote = "getProfileProxy returned false",
                    ),
                )
            }
        } catch (se: SecurityException) {
            updateProfileSnapshot(
                profileId = profileId,
                snapshot = BluetoothProfileSnapshot(
                    profileId = profileId,
                    profileName = name,
                    isSupportedOnApi = true,
                    isProxyConnected = false,
                    statusNote = "SecurityException: ${se.message}",
                ),
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun inspectA2dpProxy(a2dp: BluetoothA2dp) {
        val playing = try {
            a2dp.connectedDevices
                .filter { a2dp.isA2dpPlaying(it) }
                .map { "${safeDeviceName(it) ?: "Unknown"} (${it.address})" }
        } catch (_: SecurityException) {
            emptyList()
        }

        val codecTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            inspectSupportedCodecTypesApi33(a2dp)
        } else {
            emptyList()
        }

        _state.update {
            it.copy(
                a2dpPlayingDevices = playing,
                supportedA2dpCodecTypes = codecTypes,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    @SuppressLint("MissingPermission")
    private fun inspectCsipProxyApi33(csip: BluetoothCsipSetCoordinator) {
        val summary = try {
            val connected = csip.connectedDevices
            val matching = csip.getDevicesMatchingConnectionStates(
                intArrayOf(BluetoothProfile.STATE_CONNECTED, BluetoothProfile.STATE_CONNECTING),
            )
            val states = connected.joinToString { dev ->
                "${safeDeviceName(dev) ?: dev.address}:${csip.getConnectionState(dev)}"
            }
            "CSIP bound · connected=${connected.size} · matching=${matching.size}" +
                if (states.isNotEmpty()) " [$states]" else ""
        } catch (e: SecurityException) {
            "CSIP SecurityException: ${e.message}"
        }
        _state.update {
            it.copy(
                csipSummary = summary,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun inspectHearingAidProxyApi29(hearingAid: BluetoothHearingAid) {
        val summary = try {
            val connected = hearingAid.connectedDevices
            val matching = hearingAid.getDevicesMatchingConnectionStates(
                intArrayOf(BluetoothProfile.STATE_CONNECTED, BluetoothProfile.STATE_CONNECTING),
            )
            val states = connected.joinToString { dev ->
                "${safeDeviceName(dev) ?: dev.address}:${hearingAid.getConnectionState(dev)}"
            }
            "Hearing Aid bound · connected=${connected.size} · matching=${matching.size}" +
                if (states.isNotEmpty()) " [$states]" else ""
        } catch (e: SecurityException) {
            "Hearing Aid SecurityException: ${e.message}"
        }
        _state.update {
            it.copy(
                hearingAidSummary = summary,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun inspectHidDeviceProxyApi28(hid: BluetoothHidDevice) {
        val qosIn = buildHidQosSettingsApi28(BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT)
        val qosOut = buildHidQosSettingsApi28(BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT)
        val qosInSummary = summarizeHidQosApi28("IN", qosIn)
        val qosOutSummary = summarizeHidQosApi28("OUT", qosOut)
        val devicesInfo = queryHidDevicesApi28(hid)
        val states = devicesInfo.joinToString { "${it.name}:${it.connectionStateLabel}" }
        val summary = "HID Device bound · connected=${devicesInfo.size} · IN/OUT QoS ready" +
            if (states.isNotEmpty()) " [$states]" else ""
        _state.update {
            it.copy(
                hidDeviceSummary = summary,
                hidConnectedDevices = devicesInfo,
                hidQosInSummary = it.hidQosInSummary ?: qosInSummary,
                hidQosOutSummary = it.hidQosOutSummary ?: qosOutSummary,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    /**
     * Registers a virtual HID peripheral app on the bound [BluetoothHidDevice] proxy (API 28+)
     * with [BluetoothHidDeviceAppSdpSettings], IN/OUT [BluetoothHidDeviceAppQosSettings],
     * and a full [BluetoothHidDevice.Callback] handler.
     */
    @SuppressLint("MissingPermission")
    fun registerHidApp(
        appName: String,
        description: String,
        provider: String,
        subclass: HidSubclassOption,
        qosGuaranteedOut: Boolean = false,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "BluetoothHidDevice requires API 28+"
        }
        if (!hasConnectPermission()) {
            return "Missing BLUETOOTH_CONNECT permission"
        }
        val hid = activeProxies[BluetoothProfile.HID_DEVICE] as? BluetoothHidDevice
            ?: return "HID Device proxy is not bound. Tap Refresh Profiles first."

        return registerHidAppApi28(
            hid = hid,
            appName = appName,
            description = description,
            provider = provider,
            subclass = subclass,
            qosGuaranteedOut = qosGuaranteedOut,
        )
    }

    /**
     * Unregisters the active HID peripheral app via [BluetoothHidDevice.unregisterApp] (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun unregisterHidApp(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "BluetoothHidDevice requires API 28+"
        }
        val hid = activeProxies[BluetoothProfile.HID_DEVICE] as? BluetoothHidDevice
            ?: return "HID Device proxy is not bound"
        return try {
            val ok = hid.unregisterApp()
            appendHidLog("unregisterApp() -> $ok")
            _state.update {
                it.copy(
                    hidAppRegistered = if (ok) false else it.hidAppRegistered,
                    hidAppStatusNote = if (ok) "HID app unregistered" else "unregisterApp() returned false",
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
            if (ok) "HID app unregistered" else "unregisterApp() returned false"
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        }
    }

    /**
     * Refreshes connected HID hosts using [BluetoothHidDevice.getConnectedDevices],
     * [BluetoothHidDevice.getDevicesMatchingConnectionStates], and
     * [BluetoothHidDevice.getConnectionState] on API 28+.
     */
    @SuppressLint("MissingPermission")
    fun refreshHidDeviceState(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "BluetoothHidDevice requires API 28+"
        }
        val hid = activeProxies[BluetoothProfile.HID_DEVICE] as? BluetoothHidDevice
            ?: return "HID Device proxy is not bound"
        inspectHidDeviceProxyApi28(hid)
        return "Refreshed HID Device state (${_state.value.hidConnectedDevices.size} connected)"
    }

    /**
     * Sends an interrupt HID report to a connected host via [BluetoothHidDevice.sendReport] (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun sendHidReport(
        deviceAddress: String,
        reportId: Int,
        payload: ByteArray,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "BluetoothHidDevice requires API 28+"
        }
        val hid = activeProxies[BluetoothProfile.HID_DEVICE] as? BluetoothHidDevice
            ?: return "HID Device proxy is not bound"
        val target = resolveHidTargetDeviceApi28(hid, deviceAddress)
            ?: return "No matching connected HID host device"
        return try {
            val ok = hid.sendReport(target, reportId, payload)
            val msg = "sendReport(${target.address}, id=$reportId, len=${payload.size}) -> $ok"
            appendHidLog(msg)
            msg
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        }
    }

    /**
     * Replies to a host `GET_REPORT` request via [BluetoothHidDevice.replyReport] (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun replyHidReport(
        deviceAddress: String,
        reportType: HidReportTypeOption,
        reportId: Int,
        payload: ByteArray,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "BluetoothHidDevice requires API 28+"
        }
        val hid = activeProxies[BluetoothProfile.HID_DEVICE] as? BluetoothHidDevice
            ?: return "HID Device proxy is not bound"
        val target = resolveHidTargetDeviceApi28(hid, deviceAddress)
            ?: return "No matching connected HID host device"
        val typeByte = toSdkReportTypeByteApi28(reportType)
        return try {
            val ok = hid.replyReport(target, typeByte, reportId.toByte(), payload)
            val msg = "replyReport(${target.address}, ${reportType.label}, id=$reportId, len=${payload.size}) -> $ok"
            appendHidLog(msg)
            msg
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        }
    }

    /**
     * Reports a HID handshake error to a connected host via [BluetoothHidDevice.reportError] (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun reportHidError(
        deviceAddress: String,
        errorResponse: HidErrorResponseOption,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "BluetoothHidDevice requires API 28+"
        }
        val hid = activeProxies[BluetoothProfile.HID_DEVICE] as? BluetoothHidDevice
            ?: return "HID Device proxy is not bound"
        val target = resolveHidTargetDeviceApi28(hid, deviceAddress)
            ?: return "No matching connected HID host device"
        val errByte = toSdkErrorByteApi28(errorResponse)
        return try {
            val ok = hid.reportError(target, errByte)
            val msg = "reportError(${target.address}, ${errorResponse.label}) -> $ok"
            appendHidLog(msg)
            msg
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        }
    }

    /**
     * Initiates a HID connection to a bonded host via [BluetoothHidDevice.connect] (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun connectHidHost(deviceAddress: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "BluetoothHidDevice requires API 28+"
        }
        val hid = activeProxies[BluetoothProfile.HID_DEVICE] as? BluetoothHidDevice
            ?: return "HID Device proxy is not bound"
        val target = resolveBondedOrConnectedDevice(deviceAddress)
            ?: return "Enter a bonded/connected device MAC address"
        return try {
            val ok = hid.connect(target)
            val msg = "connect(${target.address}) -> $ok"
            appendHidLog(msg)
            msg
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        }
    }

    /**
     * Disconnects a connected HID host via [BluetoothHidDevice.disconnect] (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun disconnectHidHost(deviceAddress: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "BluetoothHidDevice requires API 28+"
        }
        val hid = activeProxies[BluetoothProfile.HID_DEVICE] as? BluetoothHidDevice
            ?: return "HID Device proxy is not bound"
        val target = resolveHidTargetDeviceApi28(hid, deviceAddress)
            ?: return "No matching connected HID host device"
        return try {
            val ok = hid.disconnect(target)
            val msg = "disconnect(${target.address}) -> $ok"
            appendHidLog(msg)
            msg
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        }
    }

    /**
     * Refreshes connected LE Audio devices, group IDs, and group lead devices via [BluetoothLeAudio] (API 33+).
     */
    @SuppressLint("MissingPermission")
    fun refreshLeAudioState(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return "BluetoothLeAudio requires API 33+"
        }
        val leAudio = activeProxies[BluetoothProfile.LE_AUDIO] as? BluetoothLeAudio
            ?: return "LE Audio proxy is not bound"
        inspectLeAudioProxyApi33(leAudio)
        return "Refreshed LE Audio state (${_state.value.leAudioDevices.size} connected)"
    }

    /**
     * Builds an LC3 [BluetoothLeAudioCodecConfig] via [BluetoothLeAudioCodecConfig.Builder] and
     * inspects a [BluetoothLeAudioCodecStatus] snapshot (local/selectable capabilities and
     * [BluetoothLeAudioCodecStatus.isInputCodecConfigSelectable] /
     * [BluetoothLeAudioCodecStatus.isOutputCodecConfigSelectable]) on API 33+.
     */
    fun previewLeAudioCodecStatus(
        sampleRate: LeAudioSampleRateOption,
        bitsPerSample: LeAudioBitsOption,
        channelCount: LeAudioChannelOption,
        frameDuration: LeAudioFrameDurationOption,
        octetsPerFrame: Int,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return "BluetoothLeAudioCodecConfig requires API 33+"
        }
        return previewLeAudioCodecStatusApi33(
            sampleRate = sampleRate,
            bitsPerSample = bitsPerSample,
            channelCount = channelCount,
            frameDuration = frameDuration,
            octetsPerFrame = octetsPerFrame.coerceIn(20, 400),
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun registerHidAppApi28(
        hid: BluetoothHidDevice,
        appName: String,
        description: String,
        provider: String,
        subclass: HidSubclassOption,
        qosGuaranteedOut: Boolean,
    ): String {
        val subclassByte = toSdkSubclassByteApi28(subclass)
        val descriptors = buildHidReportDescriptor(subclass)
        val sdp = BluetoothHidDeviceAppSdpSettings(
            appName.ifBlank { "DroidSample HID" },
            description.ifBlank { "BLE Pro Virtual HID Device" },
            provider.ifBlank { "DroidSample" },
            subclassByte,
            descriptors,
        )
        val sdpSummary = HidSdpSummary(
            name = sdp.name,
            description = sdp.description,
            provider = sdp.provider,
            subclassLabel = decodeHidSubclassApi28(sdp.subclass),
            descriptorByteCount = sdp.descriptors.size,
        )
        val qosIn = buildHidQosSettingsApi28(BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT)
        val qosOut = buildHidQosSettingsApi28(
            if (qosGuaranteedOut) {
                BluetoothHidDeviceAppQosSettings.SERVICE_GUARANTEED
            } else {
                BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT
            },
        )
        val callback = object : BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                val devLabel = pluggedDevice?.let { "${safeDeviceName(it) ?: "Host"} (${it.address})" } ?: "none"
                appendHidLog("onAppStatusChanged(device=$devLabel, registered=$registered)")
                _state.update {
                    it.copy(
                        hidAppRegistered = registered,
                        hidAppStatusNote = if (registered) "Registered (plugged=$devLabel)" else "Unregistered",
                        lastUpdatedMillis = System.currentTimeMillis(),
                    )
                }
                inspectHidDeviceProxyApi28(hid)
            }

            override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
                val devLabel = device?.let { "${safeDeviceName(it) ?: "Host"} (${it.address})" } ?: "unknown"
                appendHidLog("onConnectionStateChanged($devLabel -> ${decodeProfileState(state)})")
                inspectHidDeviceProxyApi28(hid)
            }

            override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
                val typeLabel = decodeHidReportTypeApi28(type)
                appendHidLog("onGetReport(${device?.address}, type=$typeLabel, id=$id, buf=$bufferSize)")
            }

            override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
                val typeLabel = decodeHidReportTypeApi28(type)
                val hex = data?.toHexString() ?: ""
                appendHidLog("onSetReport(${device?.address}, type=$typeLabel, id=$id, data=$hex)")
            }

            override fun onSetProtocol(device: BluetoothDevice?, protocol: Byte) {
                val protoLabel = decodeHidProtocolApi28(protocol)
                appendHidLog("onSetProtocol(${device?.address}, protocol=$protoLabel)")
                _state.update {
                    it.copy(
                        hidProtocolMode = protoLabel,
                        lastUpdatedMillis = System.currentTimeMillis(),
                    )
                }
            }

            override fun onInterruptData(device: BluetoothDevice?, reportId: Byte, data: ByteArray?) {
                val hex = data?.toHexString() ?: ""
                appendHidLog("onInterruptData(${device?.address}, id=$reportId, data=$hex)")
            }

            override fun onVirtualCableUnplug(device: BluetoothDevice?) {
                appendHidLog("onVirtualCableUnplug(${device?.address})")
                inspectHidDeviceProxyApi28(hid)
            }
        }

        return try {
            val ok = hid.registerApp(
                sdp,
                qosIn,
                qosOut,
                ContextCompat.getMainExecutor(context),
                callback,
            )
            appendHidLog("registerApp(subclass=${sdpSummary.subclassLabel}) -> $ok")
            _state.update {
                it.copy(
                    hidSdpSummary = sdpSummary,
                    hidQosInSummary = summarizeHidQosApi28("IN", qosIn),
                    hidQosOutSummary = summarizeHidQosApi28("OUT", qosOut),
                    hidAppStatusNote = if (ok) "Registration requested…" else "registerApp() returned false",
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
            if (ok) "HID app registration requested" else "registerApp() returned false"
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildHidQosSettingsApi28(serviceType: Int): BluetoothHidDeviceAppQosSettings {
        return BluetoothHidDeviceAppQosSettings(
            serviceType,
            800,
            9,
            0,
            11250,
            BluetoothHidDeviceAppQosSettings.MAX,
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun summarizeHidQosApi28(
        direction: String,
        qos: BluetoothHidDeviceAppQosSettings,
    ): HidQosSummary {
        val typeLabel = when (qos.serviceType) {
            BluetoothHidDeviceAppQosSettings.SERVICE_NO_TRAFFIC -> "NO_TRAFFIC"
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT -> "BEST_EFFORT"
            BluetoothHidDeviceAppQosSettings.SERVICE_GUARANTEED -> "GUARANTEED"
            else -> "TYPE(${qos.serviceType})"
        }
        return HidQosSummary(
            direction = direction,
            serviceTypeLabel = typeLabel,
            tokenRate = qos.tokenRate,
            tokenBucketSize = qos.tokenBucketSize,
            peakBandwidth = qos.peakBandwidth,
            latency = qos.latency,
            delayVariation = qos.delayVariation,
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun queryHidDevicesApi28(hid: BluetoothHidDevice): List<HidDeviceConnectionInfo> {
        return try {
            val connected = hid.connectedDevices
            val matching = hid.getDevicesMatchingConnectionStates(
                intArrayOf(
                    BluetoothProfile.STATE_CONNECTED,
                    BluetoothProfile.STATE_CONNECTING,
                    BluetoothProfile.STATE_DISCONNECTING,
                ),
            )
            val matchingAddresses = matching.map { it.address }.toSet()
            val allDevices = (connected + matching).distinctBy { it.address }
            allDevices.map { dev ->
                HidDeviceConnectionInfo(
                    name = safeDeviceName(dev) ?: "Unknown HID Host",
                    address = dev.address,
                    connectionStateLabel = decodeProfileState(hid.getConnectionState(dev)),
                    isMatchingConnectedOrConnecting = dev.address in matchingAddresses,
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun resolveHidTargetDeviceApi28(
        hid: BluetoothHidDevice,
        deviceAddress: String,
    ): BluetoothDevice? {
        return try {
            val connected = hid.connectedDevices
            val trimmed = deviceAddress.trim()
            if (trimmed.isEmpty()) {
                connected.firstOrNull()
            } else {
                connected.firstOrNull { it.address.equals(trimmed, ignoreCase = true) }
                    ?: resolveBondedOrConnectedDevice(trimmed)
            }
        } catch (_: SecurityException) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveBondedOrConnectedDevice(deviceAddress: String): BluetoothDevice? {
        val trimmed = deviceAddress.trim()
        if (trimmed.isEmpty() || !hasConnectPermission()) return null
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: return null
        return try {
            adapter.bondedDevices.firstOrNull { it.address.equals(trimmed, ignoreCase = true) }
                ?: runCatching { adapter.getRemoteDevice(trimmed) }.getOrNull()
        } catch (_: SecurityException) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun toSdkSubclassByteApi28(option: HidSubclassOption): Byte = when (option) {
        HidSubclassOption.NONE -> BluetoothHidDevice.SUBCLASS1_NONE
        HidSubclassOption.KEYBOARD -> BluetoothHidDevice.SUBCLASS1_KEYBOARD
        HidSubclassOption.MOUSE -> BluetoothHidDevice.SUBCLASS1_MOUSE
        HidSubclassOption.COMBO -> BluetoothHidDevice.SUBCLASS1_COMBO
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeHidSubclassApi28(subclass: Byte): String = when (subclass) {
        BluetoothHidDevice.SUBCLASS1_NONE -> "SUBCLASS1_NONE"
        BluetoothHidDevice.SUBCLASS1_KEYBOARD -> "SUBCLASS1_KEYBOARD"
        BluetoothHidDevice.SUBCLASS1_MOUSE -> "SUBCLASS1_MOUSE"
        BluetoothHidDevice.SUBCLASS1_COMBO -> "SUBCLASS1_COMBO"
        BluetoothHidDevice.SUBCLASS2_UNCATEGORIZED -> "SUBCLASS2_UNCATEGORIZED"
        BluetoothHidDevice.SUBCLASS2_JOYSTICK -> "SUBCLASS2_JOYSTICK"
        BluetoothHidDevice.SUBCLASS2_GAMEPAD -> "SUBCLASS2_GAMEPAD"
        BluetoothHidDevice.SUBCLASS2_REMOTE_CONTROL -> "SUBCLASS2_REMOTE_CONTROL"
        BluetoothHidDevice.SUBCLASS2_SENSING_DEVICE -> "SUBCLASS2_SENSING_DEVICE"
        BluetoothHidDevice.SUBCLASS2_DIGITIZER_TABLET -> "SUBCLASS2_DIGITIZER_TABLET"
        BluetoothHidDevice.SUBCLASS2_CARD_READER -> "SUBCLASS2_CARD_READER"
        else -> "SUBCLASS(0x${(subclass.toInt() and 0xFF).toString(16).uppercase()})"
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun toSdkReportTypeByteApi28(option: HidReportTypeOption): Byte = when (option) {
        HidReportTypeOption.INPUT -> BluetoothHidDevice.REPORT_TYPE_INPUT
        HidReportTypeOption.OUTPUT -> BluetoothHidDevice.REPORT_TYPE_OUTPUT
        HidReportTypeOption.FEATURE -> BluetoothHidDevice.REPORT_TYPE_FEATURE
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeHidReportTypeApi28(type: Byte): String = when (type) {
        BluetoothHidDevice.REPORT_TYPE_INPUT -> "REPORT_TYPE_INPUT"
        BluetoothHidDevice.REPORT_TYPE_OUTPUT -> "REPORT_TYPE_OUTPUT"
        BluetoothHidDevice.REPORT_TYPE_FEATURE -> "REPORT_TYPE_FEATURE"
        else -> "REPORT_TYPE($type)"
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun toSdkErrorByteApi28(option: HidErrorResponseOption): Byte = when (option) {
        HidErrorResponseOption.SUCCESS -> BluetoothHidDevice.ERROR_RSP_SUCCESS
        HidErrorResponseOption.NOT_READY -> BluetoothHidDevice.ERROR_RSP_NOT_READY
        HidErrorResponseOption.INVALID_RPT_ID -> BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID
        HidErrorResponseOption.UNSUPPORTED_REQ -> BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ
        HidErrorResponseOption.INVALID_PARAM -> BluetoothHidDevice.ERROR_RSP_INVALID_PARAM
        HidErrorResponseOption.UNKNOWN -> BluetoothHidDevice.ERROR_RSP_UNKNOWN
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeHidProtocolApi28(protocol: Byte): String = when (protocol) {
        BluetoothHidDevice.PROTOCOL_BOOT_MODE -> "PROTOCOL_BOOT_MODE"
        BluetoothHidDevice.PROTOCOL_REPORT_MODE -> "PROTOCOL_REPORT_MODE"
        else -> "PROTOCOL($protocol)"
    }

    private fun buildHidReportDescriptor(subclass: HidSubclassOption): ByteArray {
        return when (subclass) {
            HidSubclassOption.MOUSE -> byteArrayOf(
                0x05, 0x01, 0x09, 0x02, 0xA1.toByte(), 0x01,
                0x85.toByte(), 0x02, 0x09, 0x01, 0xA1.toByte(), 0x00,
                0x05, 0x09, 0x19, 0x01, 0x29, 0x03, 0x15, 0x00, 0x25, 0x01,
                0x95.toByte(), 0x03, 0x75, 0x01, 0x81.toByte(), 0x02,
                0x95.toByte(), 0x01, 0x75, 0x05, 0x81.toByte(), 0x01,
                0x05, 0x01, 0x09, 0x30, 0x09, 0x31, 0x15, 0x81.toByte(), 0x25, 0x7F,
                0x75, 0x08, 0x95.toByte(), 0x02, 0x81.toByte(), 0x06,
                0xC0.toByte(), 0xC0.toByte(),
            )
            HidSubclassOption.KEYBOARD, HidSubclassOption.COMBO, HidSubclassOption.NONE -> byteArrayOf(
                0x05, 0x01, 0x09, 0x06, 0xA1.toByte(), 0x01,
                0x85.toByte(), 0x01,
                0x05, 0x07, 0x19, 0xE0.toByte(), 0x29, 0xE7.toByte(),
                0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95.toByte(), 0x08, 0x81.toByte(), 0x02,
                0x95.toByte(), 0x01, 0x75, 0x08, 0x81.toByte(), 0x01,
                0x95.toByte(), 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65,
                0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81.toByte(), 0x00,
                0xC0.toByte(),
            )
        }
    }

    private fun appendHidLog(message: String) {
        _state.update { current ->
            val next = (current.hidCallbackLog + message).takeLast(20)
            current.copy(
                hidCallbackLog = next,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    @SuppressLint("MissingPermission")
    private fun inspectLeAudioProxyApi33(leAudio: BluetoothLeAudio) {
        val deviceInfos = try {
            val connected = leAudio.connectedDevices
            val matching = leAudio.getDevicesMatchingConnectionStates(
                intArrayOf(
                    BluetoothProfile.STATE_CONNECTED,
                    BluetoothProfile.STATE_CONNECTING,
                    BluetoothProfile.STATE_DISCONNECTING,
                ),
            )
            (connected + matching).distinctBy { it.address }.map { dev ->
                val connState = leAudio.getConnectionState(dev)
                val groupId = leAudio.getGroupId(dev)
                val validGroup = groupId != BluetoothLeAudio.GROUP_ID_INVALID
                val leadLabel = if (validGroup) {
                    val lead = leAudio.getConnectedGroupLeadDevice(groupId)
                    lead?.let { "${safeDeviceName(it) ?: "Lead"} (${it.address})" } ?: "None"
                } else {
                    "N/A"
                }
                LeAudioDeviceInfo(
                    name = safeDeviceName(dev) ?: "Unknown LE Audio",
                    address = dev.address,
                    connectionStateLabel = decodeProfileState(connState),
                    groupId = groupId,
                    isValidGroup = validGroup,
                    groupLeadDeviceLabel = leadLabel,
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        }

        val summary = try {
            val connected = leAudio.connectedDevices
            val matching = leAudio.getDevicesMatchingConnectionStates(
                intArrayOf(BluetoothProfile.STATE_CONNECTED, BluetoothProfile.STATE_CONNECTING),
            )
            "LE Audio bound · connected=${connected.size} · matching=${matching.size}" +
                if (deviceInfos.isNotEmpty()) {
                    " [" + deviceInfos.joinToString { "${it.name}:grp=${it.groupId}" } + "]"
                } else {
                    ""
                }
        } catch (e: SecurityException) {
            "LE Audio SecurityException: ${e.message}"
        }

        _state.update {
            it.copy(
                leAudioSummary = summary,
                leAudioDevices = deviceInfos,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun previewLeAudioCodecStatusApi33(
        sampleRate: LeAudioSampleRateOption,
        bitsPerSample: LeAudioBitsOption,
        channelCount: LeAudioChannelOption,
        frameDuration: LeAudioFrameDurationOption,
        octetsPerFrame: Int,
    ): String {
        val sdkSampleRate = when (sampleRate) {
            LeAudioSampleRateOption.RATE_16000 -> BluetoothLeAudioCodecConfig.SAMPLE_RATE_16000
            LeAudioSampleRateOption.RATE_24000 -> BluetoothLeAudioCodecConfig.SAMPLE_RATE_24000
            LeAudioSampleRateOption.RATE_32000 -> BluetoothLeAudioCodecConfig.SAMPLE_RATE_32000
            LeAudioSampleRateOption.RATE_48000 -> BluetoothLeAudioCodecConfig.SAMPLE_RATE_48000
        }
        val sdkBits = when (bitsPerSample) {
            LeAudioBitsOption.BITS_16 -> BluetoothLeAudioCodecConfig.BITS_PER_SAMPLE_16
            LeAudioBitsOption.BITS_24 -> BluetoothLeAudioCodecConfig.BITS_PER_SAMPLE_24
            LeAudioBitsOption.BITS_32 -> BluetoothLeAudioCodecConfig.BITS_PER_SAMPLE_32
        }
        val sdkChannels = when (channelCount) {
            LeAudioChannelOption.MONO -> BluetoothLeAudioCodecConfig.CHANNEL_COUNT_1
            LeAudioChannelOption.STEREO -> BluetoothLeAudioCodecConfig.CHANNEL_COUNT_2
        }
        val sdkFrameDuration = when (frameDuration) {
            LeAudioFrameDurationOption.US_7500 -> BluetoothLeAudioCodecConfig.FRAME_DURATION_7500
            LeAudioFrameDurationOption.US_10000 -> BluetoothLeAudioCodecConfig.FRAME_DURATION_10000
        }

        val activeOutputConfig = BluetoothLeAudioCodecConfig.Builder()
            .setCodecType(BluetoothLeAudioCodecConfig.SOURCE_CODEC_TYPE_LC3)
            .setCodecPriority(BluetoothLeAudioCodecConfig.CODEC_PRIORITY_HIGHEST)
            .setSampleRate(sdkSampleRate)
            .setBitsPerSample(sdkBits)
            .setChannelCount(sdkChannels)
            .setFrameDuration(sdkFrameDuration)
            .setOctetsPerFrame(octetsPerFrame)
            .setMinOctetsPerFrame(30)
            .setMaxOctetsPerFrame(155)
            .build()

        val activeInputConfig = BluetoothLeAudioCodecConfig.Builder()
            .setCodecType(BluetoothLeAudioCodecConfig.SOURCE_CODEC_TYPE_LC3)
            .setCodecPriority(BluetoothLeAudioCodecConfig.CODEC_PRIORITY_DEFAULT)
            .setSampleRate(BluetoothLeAudioCodecConfig.SAMPLE_RATE_16000)
            .setBitsPerSample(BluetoothLeAudioCodecConfig.BITS_PER_SAMPLE_16)
            .setChannelCount(BluetoothLeAudioCodecConfig.CHANNEL_COUNT_1)
            .setFrameDuration(sdkFrameDuration)
            .setOctetsPerFrame(40)
            .setMinOctetsPerFrame(30)
            .setMaxOctetsPerFrame(80)
            .build()

        val localCap48 = BluetoothLeAudioCodecConfig.Builder(activeOutputConfig)
            .setSampleRate(BluetoothLeAudioCodecConfig.SAMPLE_RATE_48000)
            .build()
        val localCap24 = BluetoothLeAudioCodecConfig.Builder(activeInputConfig)
            .setSampleRate(BluetoothLeAudioCodecConfig.SAMPLE_RATE_24000)
            .build()

        val status = BluetoothLeAudioCodecStatus(
            activeInputConfig,
            activeOutputConfig,
            listOf(activeInputConfig, localCap24),
            listOf(activeOutputConfig, localCap48),
            listOf(activeInputConfig),
            listOf(activeOutputConfig),
        )
        inspectLeAudioCodecStatus(status, "Local LC3 Builder + Selectability Check")
        return "Inspected LC3 ${sampleRate.label} · ${bitsPerSample.label} · ${channelCount.label} · ${frameDuration.label}"
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun inspectLeAudioCodecStatus(
        status: BluetoothLeAudioCodecStatus,
        sourceNote: String,
    ) {
        val inputCfg = status.inputCodecConfig
        val outputCfg = status.outputCodecConfig
        val summary = LeAudioCodecStatusSummary(
            inputCodecConfig = inputCfg?.let { summarizeLeAudioCodecConfig(it) },
            outputCodecConfig = outputCfg?.let { summarizeLeAudioCodecConfig(it) },
            isInputSelectable = inputCfg?.let { status.isInputCodecConfigSelectable(it) } ?: false,
            isOutputSelectable = outputCfg?.let { status.isOutputCodecConfigSelectable(it) } ?: false,
            inputLocalCapabilities = status.inputCodecLocalCapabilities.map { summarizeLeAudioCodecConfig(it) },
            outputLocalCapabilities = status.outputCodecLocalCapabilities.map { summarizeLeAudioCodecConfig(it) },
            inputSelectableCapabilities = status.inputCodecSelectableCapabilities.map { summarizeLeAudioCodecConfig(it) },
            outputSelectableCapabilities = status.outputCodecSelectableCapabilities.map { summarizeLeAudioCodecConfig(it) },
            sourceNote = sourceNote,
        )
        _state.update {
            it.copy(
                leAudioCodecStatus = summary,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun summarizeLeAudioCodecConfig(config: BluetoothLeAudioCodecConfig): LeAudioCodecConfigSummary {
        val codecTypeLabel = when {
            config.codecType == BluetoothLeAudioCodecConfig.SOURCE_CODEC_TYPE_LC3 -> "SOURCE_CODEC_TYPE_LC3"
            config.codecType == BluetoothLeAudioCodecConfig.SOURCE_CODEC_TYPE_INVALID -> "SOURCE_CODEC_TYPE_INVALID"
            Build.VERSION.SDK_INT >= 36 && config.codecType == BluetoothLeAudioCodecConfig.SOURCE_CODEC_TYPE_OPUS ->
                "SOURCE_CODEC_TYPE_OPUS"
            else -> "TYPE(${config.codecType})"
        }
        val priorityLabel = when (config.codecPriority) {
            BluetoothLeAudioCodecConfig.CODEC_PRIORITY_HIGHEST -> "Highest"
            BluetoothLeAudioCodecConfig.CODEC_PRIORITY_DISABLED -> "Disabled"
            BluetoothLeAudioCodecConfig.CODEC_PRIORITY_DEFAULT -> "Default"
            else -> "Priority(${config.codecPriority})"
        }
        val sampleRateLabel = when (config.sampleRate) {
            BluetoothLeAudioCodecConfig.SAMPLE_RATE_8000 -> "8 kHz"
            BluetoothLeAudioCodecConfig.SAMPLE_RATE_16000 -> "16 kHz"
            BluetoothLeAudioCodecConfig.SAMPLE_RATE_24000 -> "24 kHz"
            BluetoothLeAudioCodecConfig.SAMPLE_RATE_32000 -> "32 kHz"
            BluetoothLeAudioCodecConfig.SAMPLE_RATE_44100 -> "44.1 kHz"
            BluetoothLeAudioCodecConfig.SAMPLE_RATE_48000 -> "48 kHz"
            BluetoothLeAudioCodecConfig.SAMPLE_RATE_NONE -> "None"
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                when (config.sampleRate) {
                    BluetoothLeAudioCodecConfig.SAMPLE_RATE_11025 -> "11.025 kHz"
                    BluetoothLeAudioCodecConfig.SAMPLE_RATE_22050 -> "22.05 kHz"
                    BluetoothLeAudioCodecConfig.SAMPLE_RATE_88200 -> "88.2 kHz"
                    BluetoothLeAudioCodecConfig.SAMPLE_RATE_96000 -> "96 kHz"
                    BluetoothLeAudioCodecConfig.SAMPLE_RATE_176400 -> "176.4 kHz"
                    BluetoothLeAudioCodecConfig.SAMPLE_RATE_192000 -> "192 kHz"
                    BluetoothLeAudioCodecConfig.SAMPLE_RATE_384000 -> "384 kHz"
                    else -> "Rate(${config.sampleRate})"
                }
            } else {
                "Rate(${config.sampleRate})"
            }
        }
        val bitsLabel = when (config.bitsPerSample) {
            BluetoothLeAudioCodecConfig.BITS_PER_SAMPLE_16 -> "16-bit"
            BluetoothLeAudioCodecConfig.BITS_PER_SAMPLE_24 -> "24-bit"
            BluetoothLeAudioCodecConfig.BITS_PER_SAMPLE_32 -> "32-bit"
            BluetoothLeAudioCodecConfig.BITS_PER_SAMPLE_NONE -> "None"
            else -> "Bits(${config.bitsPerSample})"
        }
        val channelLabel = when (config.channelCount) {
            BluetoothLeAudioCodecConfig.CHANNEL_COUNT_1 -> "1 ch"
            BluetoothLeAudioCodecConfig.CHANNEL_COUNT_2 -> "2 ch"
            BluetoothLeAudioCodecConfig.CHANNEL_COUNT_NONE -> "None"
            else -> "Ch(${config.channelCount})"
        }
        val frameDurationLabel = when (config.frameDuration) {
            BluetoothLeAudioCodecConfig.FRAME_DURATION_7500 -> "7.5 ms"
            BluetoothLeAudioCodecConfig.FRAME_DURATION_10000 -> "10 ms"
            BluetoothLeAudioCodecConfig.FRAME_DURATION_NONE -> "None"
            else -> "Frame(${config.frameDuration})"
        }
        return LeAudioCodecConfigSummary(
            codecType = config.codecType,
            codecTypeLabel = codecTypeLabel,
            codecName = config.codecName,
            codecPriorityLabel = priorityLabel,
            sampleRateLabel = sampleRateLabel,
            bitsPerSampleLabel = bitsLabel,
            channelCountLabel = channelLabel,
            frameDurationLabel = frameDurationLabel,
            octetsPerFrame = config.octetsPerFrame,
            minOctetsPerFrame = config.minOctetsPerFrame,
            maxOctetsPerFrame = config.maxOctetsPerFrame,
        )
    }

    private fun decodeProfileState(state: Int): String = when (state) {
        BluetoothProfile.STATE_DISCONNECTED -> "DISCONNECTED"
        BluetoothProfile.STATE_CONNECTING -> "CONNECTING"
        BluetoothProfile.STATE_CONNECTED -> "CONNECTED"
        BluetoothProfile.STATE_DISCONNECTING -> "DISCONNECTING"
        else -> "STATE($state)"
    }

    /**
     * Decodes a Bluetooth SIG 16-bit Company Identifier using [BluetoothAssignedNumbers].
     */
    fun decodeAssignedCompanyId(companyId: Int): String = when (companyId) {
        BluetoothAssignedNumbers.BLUETOOTH_SIG -> "Bluetooth SIG"
        BluetoothAssignedNumbers.APPLE -> "Apple Inc."
        BluetoothAssignedNumbers.GOOGLE -> "Google LLC"
        BluetoothAssignedNumbers.MICROSOFT -> "Microsoft"
        BluetoothAssignedNumbers.SAMSUNG_ELECTRONICS -> "Samsung Electronics"
        BluetoothAssignedNumbers.QUALCOMM -> "Qualcomm"
        BluetoothAssignedNumbers.BROADCOM -> "Broadcom"
        BluetoothAssignedNumbers.TEXAS_INSTRUMENTS -> "Texas Instruments"
        BluetoothAssignedNumbers.NORDIC_SEMICONDUCTOR -> "Nordic Semiconductor"
        BluetoothAssignedNumbers.INTEL -> "Intel"
        BluetoothAssignedNumbers.BOSE -> "Bose"
        BluetoothAssignedNumbers.SONY_ERICSSON -> "Sony Ericsson"
        BluetoothAssignedNumbers.GARMIN_INTERNATIONAL -> "Garmin International"
        BluetoothAssignedNumbers.HARMAN_INTERNATIONAL -> "Harman International"
        BluetoothAssignedNumbers.SENNHEISER_COMMUNICATIONS -> "Sennheiser"
        else -> "Company(0x${companyId.toString(16).uppercase()})"
    }

    /**
     * Decodes a [BluetoothCodecType] numeric identifier on API 33+.
     */
    fun decodeCodecTypeId(codecId: Long): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return "ID=$codecId"
        return when (codecId) {
            BluetoothCodecType.CODEC_ID_SBC -> "CODEC_ID_SBC"
            BluetoothCodecType.CODEC_ID_AAC -> "CODEC_ID_AAC"
            BluetoothCodecType.CODEC_ID_APTX -> "CODEC_ID_APTX"
            BluetoothCodecType.CODEC_ID_APTX_HD -> "CODEC_ID_APTX_HD"
            BluetoothCodecType.CODEC_ID_LDAC -> "CODEC_ID_LDAC"
            BluetoothCodecType.CODEC_ID_OPUS -> "CODEC_ID_OPUS"
            else -> "CODEC_ID_$codecId"
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    @SuppressLint("MissingPermission")
    private fun inspectSupportedCodecTypesApi33(a2dp: BluetoothA2dp): List<CodecTypeSummary> {
        return try {
            a2dp.supportedCodecTypes.map { type: BluetoothCodecType ->
                CodecTypeSummary(
                    codecName = type.codecName,
                    codecId = type.codecId,
                    codecIdLabel = decodeCodecTypeId(type.codecId),
                    isMandatory = type.isMandatoryCodec,
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @Suppress("DEPRECATION")
    private fun summarizeCodecConfig(config: BluetoothCodecConfig): CodecConfigSummary {
        val codecName = when (config.codecType) {
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> "SBC"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC -> "AAC"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX -> "aptX"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX_HD -> "aptX HD"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC -> "LDAC"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_LC3 -> "LC3"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_OPUS -> "Opus"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_INVALID -> "Invalid"
            else -> "Codec(${config.codecType})"
        }
        val sampleRate = when (config.sampleRate) {
            BluetoothCodecConfig.SAMPLE_RATE_44100 -> "44.1 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_48000 -> "48 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_88200 -> "88.2 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_96000 -> "96 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_176400 -> "176.4 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_192000 -> "192 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_NONE -> "None"
            else -> "None"
        }
        val bits = when (config.bitsPerSample) {
            BluetoothCodecConfig.BITS_PER_SAMPLE_16 -> "16-bit"
            BluetoothCodecConfig.BITS_PER_SAMPLE_24 -> "24-bit"
            BluetoothCodecConfig.BITS_PER_SAMPLE_32 -> "32-bit"
            BluetoothCodecConfig.BITS_PER_SAMPLE_NONE -> "None"
            else -> "None"
        }
        val channel = when (config.channelMode) {
            BluetoothCodecConfig.CHANNEL_MODE_MONO -> "Mono"
            BluetoothCodecConfig.CHANNEL_MODE_STEREO -> "Stereo"
            BluetoothCodecConfig.CHANNEL_MODE_NONE -> "None"
            else -> "None"
        }
        val priority = when (config.codecPriority) {
            BluetoothCodecConfig.CODEC_PRIORITY_HIGHEST -> "Highest"
            BluetoothCodecConfig.CODEC_PRIORITY_DISABLED -> "Disabled"
            BluetoothCodecConfig.CODEC_PRIORITY_DEFAULT -> "Default"
            else -> "Default"
        }
        val extendedTypeLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            config.extendedCodecType?.codecName
        } else {
            null
        }
        val specific = buildString {
            append("s1=${config.codecSpecific1}, s2=${config.codecSpecific2}, s3=${config.codecSpecific3}, s4=${config.codecSpecific4}")
            if (!extendedTypeLabel.isNullOrBlank()) {
                append(", ext=$extendedTypeLabel")
            }
        }
        return CodecConfigSummary(
            codecName = codecName,
            sampleRateLabel = sampleRate,
            bitsPerSampleLabel = bits,
            channelModeLabel = channel,
            priorityLabel = priority,
            isMandatory = config.isMandatoryCodec,
            codecSpecificSummary = specific,
        )
    }

    private fun updateProfileSnapshot(profileId: Int, snapshot: BluetoothProfileSnapshot) {
        _state.update { current ->
            val updated = current.profiles.map {
                if (it.profileId == profileId) snapshot else it
            }
            current.copy(
                profiles = if (updated.any { it.profileId == profileId }) updated else updated + snapshot,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    private fun buildInitialSnapshots(): List<BluetoothProfileSnapshot> {
        val isApi28 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        val isApi29 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val isApi33 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        return listOf(
            BluetoothProfileSnapshot(BluetoothProfile.A2DP, "A2DP", true, statusNote = "Binding…"),
            BluetoothProfileSnapshot(
                profileId = if (isApi28) BluetoothProfile.HID_DEVICE else 19,
                profileName = "HID Device",
                isSupportedOnApi = isApi28,
                statusNote = if (isApi28) "Binding…" else "Requires API 28+",
            ),
            BluetoothProfileSnapshot(
                profileId = if (isApi29) BluetoothProfile.HEARING_AID else 21,
                profileName = "Hearing Aid",
                isSupportedOnApi = isApi29,
                statusNote = if (isApi29) "Binding…" else "Requires API 29+",
            ),
            BluetoothProfileSnapshot(
                profileId = if (isApi33) BluetoothProfile.LE_AUDIO else 22,
                profileName = "LE Audio",
                isSupportedOnApi = isApi33,
                statusNote = if (isApi33) "Binding…" else "Requires API 33+",
            ),
            BluetoothProfileSnapshot(
                profileId = if (isApi33) BluetoothProfile.CSIP_SET_COORDINATOR else 25,
                profileName = "CSIP Set Coordinator",
                isSupportedOnApi = isApi33,
                statusNote = if (isApi33) "Binding…" else "Requires API 33+",
            ),
        )
    }

    private fun buildUnavailableSnapshots(reason: String): List<BluetoothProfileSnapshot> {
        val isApi28 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        val isApi29 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val isApi33 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        return listOf(
            BluetoothProfileSnapshot(BluetoothProfile.A2DP, "A2DP", true, statusNote = reason),
            BluetoothProfileSnapshot(
                profileId = if (isApi28) BluetoothProfile.HID_DEVICE else 19,
                profileName = "HID Device",
                isSupportedOnApi = isApi28,
                statusNote = reason,
            ),
            BluetoothProfileSnapshot(
                profileId = if (isApi29) BluetoothProfile.HEARING_AID else 21,
                profileName = "Hearing Aid",
                isSupportedOnApi = isApi29,
                statusNote = reason,
            ),
            BluetoothProfileSnapshot(
                profileId = if (isApi33) BluetoothProfile.LE_AUDIO else 22,
                profileName = "LE Audio",
                isSupportedOnApi = isApi33,
                statusNote = reason,
            ),
            BluetoothProfileSnapshot(
                profileId = if (isApi33) BluetoothProfile.CSIP_SET_COORDINATOR else 25,
                profileName = "CSIP Set Coordinator",
                isSupportedOnApi = isApi33,
                statusNote = reason,
            ),
        )
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String? {
        return if (hasConnectPermission()) {
            try {
                device.name
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }
    }
}
