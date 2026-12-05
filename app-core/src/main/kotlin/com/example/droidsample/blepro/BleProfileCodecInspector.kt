package com.example.droidsample.blepro

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothCodecStatus
import android.bluetooth.BluetoothCodecType
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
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
)

/**
 * Aggregated state for [BleProfileCodecInspector].
 */
data class ProfileCodecInspectorState(
    val isBluetoothEnabled: Boolean = false,
    val profiles: List<BluetoothProfileSnapshot> = emptyList(),
    val a2dpPlayingDevices: List<String> = emptyList(),
    val supportedA2dpCodecTypes: List<CodecTypeSummary> = emptyList(),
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
     * Closes all bound [BluetoothProfile] proxies via [BluetoothAdapter.closeProfileProxy].
     */
    fun releaseProxies() {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: return
        activeProxies.forEach { (profileId, proxy) ->
            try {
                adapter.closeProfileProxy(profileId, proxy)
            } catch (_: Throwable) {
            }
        }
        activeProxies.clear()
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
    private fun inspectSupportedCodecTypesApi33(a2dp: BluetoothA2dp): List<CodecTypeSummary> {
        return try {
            a2dp.supportedCodecTypes.map { type: BluetoothCodecType ->
                CodecTypeSummary(
                    codecName = type.codecName,
                    codecId = type.codecId,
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
            else -> "Codec(${config.codecType})"
        }
        val sampleRate = when (config.sampleRate) {
            BluetoothCodecConfig.SAMPLE_RATE_44100 -> "44.1 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_48000 -> "48 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_88200 -> "88.2 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_96000 -> "96 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_176400 -> "176.4 kHz"
            BluetoothCodecConfig.SAMPLE_RATE_192000 -> "192 kHz"
            else -> "None"
        }
        val bits = when (config.bitsPerSample) {
            BluetoothCodecConfig.BITS_PER_SAMPLE_16 -> "16-bit"
            BluetoothCodecConfig.BITS_PER_SAMPLE_24 -> "24-bit"
            BluetoothCodecConfig.BITS_PER_SAMPLE_32 -> "32-bit"
            else -> "None"
        }
        val channel = when (config.channelMode) {
            BluetoothCodecConfig.CHANNEL_MODE_MONO -> "Mono"
            BluetoothCodecConfig.CHANNEL_MODE_STEREO -> "Stereo"
            else -> "None"
        }
        val priority = when (config.codecPriority) {
            BluetoothCodecConfig.CODEC_PRIORITY_HIGHEST -> "Highest"
            BluetoothCodecConfig.CODEC_PRIORITY_DISABLED -> "Disabled"
            else -> "Default"
        }
        return CodecConfigSummary(
            codecName = codecName,
            sampleRateLabel = sampleRate,
            bitsPerSampleLabel = bits,
            channelModeLabel = channel,
            priorityLabel = priority,
            isMandatory = config.isMandatoryCodec,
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
        val isApi33 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        return listOf(
            BluetoothProfileSnapshot(BluetoothProfile.A2DP, "A2DP", true, statusNote = "Binding…"),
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
        val isApi33 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        return listOf(
            BluetoothProfileSnapshot(BluetoothProfile.A2DP, "A2DP", true, statusNote = reason),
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
