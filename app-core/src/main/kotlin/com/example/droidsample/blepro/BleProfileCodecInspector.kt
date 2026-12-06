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
     * Closes all bound [BluetoothProfile] proxies via [BluetoothAdapter.closeProfileProxy]
     * and closes any [BluetoothCsipSetCoordinator] instance on API 33+.
     */
    fun releaseProxies() {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: return
        activeProxies.forEach { (profileId, proxy) ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    proxy is BluetoothCsipSetCoordinator
                ) {
                    proxy.close()
                }
                adapter.closeProfileProxy(profileId, proxy)
            } catch (_: Throwable) {
            }
        }
        activeProxies.clear()
    }

    /**
     * Decodes A2DP, CSIP, and codec-status broadcast [Intent] updates from
     * [BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED],
     * [BluetoothA2dp.ACTION_PLAYING_STATE_CHANGED],
     * [BluetoothCsipSetCoordinator.ACTION_CSIS_CONNECTION_STATE_CHANGED], and
     * [BluetoothCodecStatus.EXTRA_CODEC_STATUS].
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
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    action == BluetoothHearingAid.ACTION_CONNECTION_STATE_CHANGED
                ) {
                    "Hearing Aid connection: $prevState -> $state"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    action == BluetoothHidDevice.ACTION_CONNECTION_STATE_CHANGED
                ) {
                    "HID Device connection: $prevState -> $state"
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
     * Builds an [IntentFilter] covering A2DP connection/playing state and API 33+ CSIP state actions.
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
        val qos = BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
            800,
            9,
            0,
            11250,
            BluetoothHidDeviceAppQosSettings.MAX,
        )
        val qosSummary = "QoS(type=${qos.serviceType}, rate=${qos.tokenRate}, bucket=${qos.tokenBucketSize}, " +
            "peak=${qos.peakBandwidth}, latency=${qos.latency}, delay=${qos.delayVariation})"
        val summary = try {
            val connected = hid.connectedDevices
            val matching = hid.getDevicesMatchingConnectionStates(
                intArrayOf(BluetoothProfile.STATE_CONNECTED, BluetoothProfile.STATE_CONNECTING),
            )
            val states = connected.joinToString { dev ->
                "${safeDeviceName(dev) ?: dev.address}:${hid.getConnectionState(dev)}"
            }
            "HID Device bound · connected=${connected.size} · matching=${matching.size} · $qosSummary" +
                if (states.isNotEmpty()) " [$states]" else ""
        } catch (e: SecurityException) {
            "HID Device SecurityException: ${e.message} · $qosSummary"
        }
        _state.update {
            it.copy(
                hidDeviceSummary = summary,
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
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
