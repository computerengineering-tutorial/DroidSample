package com.example.droidsample.ui.audio

import android.app.Activity
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecord
import android.media.Spatializer
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.audio.AudioPlaybackCaptureHelper
import com.example.droidsample.audio.AudioRoutingManager
import com.example.droidsample.audio.MicrophoneCharacteristicsManager
import com.example.droidsample.audio.NativeAudioBridge
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale
import kotlin.math.abs

/**
 * Displays audio routing controls for communication devices, speakerphone and Bluetooth SCO
 * toggles, microphone mute, audio mode, stream volume in dB, spatializer and haptic capabilities,
 * playback capture policy, attribute-based device queries, audio focus management, internal
 * playback capture diagnostics, native AAudio bridge diagnostics, connected input/output devices,
 * and microphone characteristics.
 */
@Composable
fun AudioRoutingView(
    routingManager: AudioRoutingManager,
    modifier: Modifier = Modifier,
) {
    val routingState by routingManager.routingState.collectAsState()
    val context = LocalContext.current
    val micManager = remember { MicrophoneCharacteristicsManager(context) }
    val microphones = remember { micManager.queryAvailableMicrophones() }

    var commDevices by remember { mutableStateOf(routingManager.getAvailableCommunicationDevices()) }
    var generatedSessionId by remember { mutableStateOf<Int?>(null) }
    var activePlaybackCount by remember { mutableIntStateOf(routingManager.getActivePlaybackCount()) }
    var activeRecordingCount by remember { mutableIntStateOf(routingManager.getActiveRecordingCount()) }
    var streamVolumeDb by remember {
        mutableStateOf(routingManager.getStreamVolumeDb(AudioManager.STREAM_MUSIC, routingState.musicStreamVolume, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
    }

    var selectedAttrUsage by remember { mutableIntStateOf(AudioAttributes.USAGE_MEDIA) }
    var selectedAttrContentType by remember { mutableIntStateOf(AudioAttributes.CONTENT_TYPE_MUSIC) }
    var attributeDevices by remember { mutableStateOf(routingManager.getAudioDevicesForAttributes(selectedAttrUsage, selectedAttrContentType)) }

    var playbackCaptureStatus by remember { mutableStateOf("Not tested yet") }
    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val projManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = projManager.getMediaProjection(result.resultCode, result.data!!)
                if (projection != null) {
                    val captureConfig = AudioPlaybackCaptureHelper.buildCaptureConfiguration(projection)
                    val record = AudioPlaybackCaptureHelper.createPlaybackCaptureRecord(projection)
                    val isReady = record?.state == AudioRecord.STATE_INITIALIZED
                    playbackCaptureStatus = "Config built ($captureConfig); AudioRecord initialized=$isReady, session=${record?.audioSessionId ?: 0}"
                    record?.release()
                    projection.stop()
                } else {
                    playbackCaptureStatus = "MediaProjection returned null"
                }
            } catch (e: Exception) {
                playbackCaptureStatus = "Capture setup error: ${e.message}"
            }
        } else {
            playbackCaptureStatus = "MediaProjection consent cancelled or unavailable"
        }
    }

    val nativeDiagnostics = remember { NativeAudioBridge.getHardwareDiagnostics() }
    var nativeStreamStatus by remember { mutableStateOf("Idle") }
    var nativeCallbackStatus by remember { mutableStateOf("No native callbacks received yet") }
    val nativeCallback = remember {
        object : NativeAudioBridge.NativeAudioCallback {
            override fun onAudioData(audioData: FloatArray, numFrames: Int) {
                var peak = 0f
                for (i in 0 until minOf(numFrames, audioData.size)) {
                    val sampleAbs = abs(audioData[i])
                    if (sampleAbs > peak) peak = sampleAbs
                }
                nativeCallbackStatus = String.format(Locale.US, "onAudioData: %d frames (buf=%d, peak=%.3f)", numFrames, audioData.size, peak)
            }

            override fun onError(errorCode: Int, errorMessage: String) {
                nativeCallbackStatus = "onError($errorCode): $errorMessage"
            }
        }
    }

    val audioModes = remember {
        buildList {
            add(AudioManager.MODE_NORMAL to "Normal")
            add(AudioManager.MODE_RINGTONE to "Ringtone")
            add(AudioManager.MODE_IN_CALL to "In Call")
            add(AudioManager.MODE_IN_COMMUNICATION to "In Comm")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add(AudioManager.MODE_CALL_SCREENING to "Screening")
        }
    }
    val capturePolicies = remember {
        listOf(
            AudioAttributes.ALLOW_CAPTURE_BY_ALL to "All",
            AudioAttributes.ALLOW_CAPTURE_BY_SYSTEM to "System Only",
            AudioAttributes.ALLOW_CAPTURE_BY_NONE to "None",
        )
    }
    val attrUsageOptions = remember {
        listOf(
            AudioAttributes.USAGE_MEDIA to "Media",
            AudioAttributes.USAGE_VOICE_COMMUNICATION to "Voice Comm",
            AudioAttributes.USAGE_GAME to "Game",
            AudioAttributes.USAGE_ALARM to "Alarm",
        )
    }
    val attrContentOptions = remember {
        listOf(
            AudioAttributes.CONTENT_TYPE_MUSIC to "Music",
            AudioAttributes.CONTENT_TYPE_SPEECH to "Speech",
            AudioAttributes.CONTENT_TYPE_MOVIE to "Movie",
        )
    }

    LabTabPage(modifier = modifier) {
        item(key = "comm_routing") {
            LabSectionCard(
                title = "Communication Routing",
                icon = Icons.Default.Router,
                tone = LabTone.PRIMARY,
                badge = { LabStatusBadge(routingState.activeCommunicationDevice?.typeName ?: "Default", tone = if (routingState.activeCommunicationDevice != null) LabTone.SUCCESS else LabTone.NEUTRAL) },
            ) {
                LabKeyValueRow("Active Comm Device", routingState.activeCommunicationDevice?.productName ?: "System Default")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val commActions = buildList {
                        add(LabAction("Refresh Comm (${commDevices.size})", { commDevices = routingManager.getAvailableCommunicationDevices() }, Icons.Default.Refresh, LabActionStyle.OUTLINED))
                        if (routingState.activeCommunicationDevice != null) {
                            add(LabAction("Reset Default", { routingManager.clearCommunicationDevice() }, style = LabActionStyle.TONAL))
                        }
                    }
                    LabActionRow(actions = commActions)
                    if (commDevices.isNotEmpty()) {
                        LabChipSelector<AudioRoutingManager.DeviceInfoSummary?>(
                            options = commDevices,
                            selected = commDevices.firstOrNull { it.id == routingState.activeCommunicationDevice?.id },
                            onSelect = { dev -> dev?.let { routingManager.setCommunicationDevice(it.rawDevice) } },
                            labelProvider = { dev -> dev?.let { "${it.productName} (${it.typeName})" }.orEmpty() },
                        )
                    }
                }
                LabSwitchList(
                    Triple("Speakerphone On", routingState.isSpeakerphoneOn) { routingManager.setSpeakerphoneOn(it) },
                    Triple("Bluetooth SCO On", routingState.isBluetoothScoOn) { routingManager.setBluetoothScoOn(it) },
                    Triple("Microphone Mute", routingState.isMicrophoneMute) { routingManager.setMicrophoneMute(it) },
                )
            }
        }

        item(key = "mode_volume_sessions") {
            LabSectionCard(title = "Audio Mode, Volume & Sessions", icon = Icons.AutoMirrored.Filled.VolumeUp) {
                LabKeyValueRow("Current Mode", getAudioModeName(routingState.audioMode), tone = LabTone.PRIMARY)
                LabChipSelector(
                    options = audioModes.map { it.first },
                    selected = routingState.audioMode,
                    onSelect = { routingManager.setAudioMode(it) },
                    labelProvider = { mode -> audioModes.firstOrNull { it.first == mode }?.second ?: "$mode" },
                )
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Music Vol", "${routingState.musicStreamVolume}/${routingState.musicStreamMaxVolume}", tone = LabTone.PRIMARY),
                        LabMetric("Gain (dB)", String.format(Locale.US, "%.2f", streamVolumeDb), tone = LabTone.INFO),
                        LabMetric("Playbacks", activePlaybackCount.toString(), tone = LabTone.SUCCESS),
                        LabMetric("Recordings", activeRecordingCount.toString(), tone = LabTone.WARNING),
                    ),
                    columns = 2,
                )
                LabKeyValueList(
                    "Volume Range" to "min ${routingState.musicStreamMinVolume} .. max ${routingState.musicStreamMaxVolume}",
                    "Ringer Mode" to getRingerModeName(routingState.ringerMode),
                    monospace = true,
                )
                LabBooleanRow("Music Active", routingState.isMusicActive, trueLabel = "Active", falseLabel = "Idle")
                LabBooleanRow("Haptic Playback", routingState.isHapticPlaybackSupported)
                LabActionRow(
                    listOf(
                        LabAction("Refresh Stats", {
                            routingManager.refreshDevices()
                            activePlaybackCount = routingManager.getActivePlaybackCount()
                            activeRecordingCount = routingManager.getActiveRecordingCount()
                            streamVolumeDb = routingManager.getStreamVolumeDb(AudioManager.STREAM_MUSIC, routingState.musicStreamVolume, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                        }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                        LabAction("New Session ID", { generatedSessionId = routingManager.generateAudioSessionId() }, style = LabActionStyle.FILLED),
                    ),
                )
                generatedSessionId?.let { LabKeyValueRow("Generated Session ID", "#$it", monospace = true, tone = LabTone.SUCCESS) }
            }
        }

        item(key = "spatializer_capture") {
            LabSectionCard(title = "Spatializer & Capture Policy", icon = Icons.Default.Headset) {
                LabBooleanRow("Spatializer Available", routingState.isSpatializerAvailable)
                LabBooleanRow("Spatializer Enabled", routingState.isSpatializerEnabled, trueLabel = "Enabled", falseLabel = "Disabled")
                LabKeyValueRow("Immersive Level", getSpatializerLevelName(routingState.spatializerImmersiveLevel))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    LabKeyValueRow("Allowed Capture Policy", getCapturePolicyName(routingState.allowedCapturePolicy))
                    LabChipSelector(
                        options = capturePolicies.map { it.first },
                        selected = routingState.allowedCapturePolicy,
                        onSelect = { routingManager.setAllowedCapturePolicy(it) },
                        labelProvider = { policy -> capturePolicies.firstOrNull { it.first == policy }?.second ?: "$policy" },
                    )
                }
            }
        }

        item(key = "attributes_routing") {
            LabSectionCard(title = "Devices for AudioAttributes", subtitle = "API 33+", icon = Icons.Default.Speaker) {
                Text(text = "Usage", style = MaterialTheme.typography.labelLarge)
                LabChipSelector(attrUsageOptions.map { it.first }, selectedAttrUsage, { selectedAttrUsage = it }, { u -> attrUsageOptions.firstOrNull { it.first == u }?.second ?: "$u" })
                Text(text = "Content Type", style = MaterialTheme.typography.labelLarge)
                LabChipSelector(attrContentOptions.map { it.first }, selectedAttrContentType, { selectedAttrContentType = it }, { c -> attrContentOptions.firstOrNull { it.first == c }?.second ?: "$c" })
                LabQuickActions(
                    "Query Devices for Attributes (${attributeDevices.size})" to { attributeDevices = routingManager.getAudioDevicesForAttributes(selectedAttrUsage, selectedAttrContentType) },
                    style = LabActionStyle.FILLED,
                )
                if (attributeDevices.isNotEmpty()) {
                    LabKeyValueList(items = attributeDevices.map { it.productName to "${it.typeName} (ID ${it.id})" })
                }
            }
        }

        item(key = "playback_capture") {
            LabSectionCard(title = "Internal Playback Capture", subtitle = "API 29+") {
                LabBooleanRow("Playback Capture", AudioPlaybackCaptureHelper.isPlaybackCaptureSupported)
                LabKeyValueRow("Status", playbackCaptureStatus, maxLines = 3)
                if (AudioPlaybackCaptureHelper.isPlaybackCaptureSupported) {
                    LabQuickActions(
                        "Test MediaProjection Capture Setup" to {
                            val projManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            projectionLauncher.launch(projManager.createScreenCaptureIntent())
                        },
                        style = LabActionStyle.OUTLINED,
                    )
                }
            }
        }

        item(key = "native_aaudio") {
            val streamConfig = remember { NativeAudioBridge.StreamConfig() }
            val streamStats = remember(nativeStreamStatus) { NativeAudioBridge.getStreamStats() }
            fun runNative(name: String, op: () -> Boolean) {
                val ok = op()
                nativeStreamStatus = "$name -> $ok"
                if (!ok) nativeCallback.onError(-1, "$name failed (nativeAvailable=${NativeAudioBridge.isNativeEngineAvailable})")
            }
            LabSectionCard(
                title = "Native Low-Latency Audio",
                subtitle = "AAudio / Oboe",
                icon = Icons.Default.Memory,
                badge = { LabStatusBadge(if (NativeAudioBridge.isNativeEngineAvailable) "Ready" else "Unavailable", tone = if (NativeAudioBridge.isNativeEngineAvailable) LabTone.SUCCESS else LabTone.NEUTRAL) },
            ) {
                LabBooleanRow("Native Engine Available", NativeAudioBridge.isNativeEngineAvailable)
                LabKeyValueList(items = nativeDiagnostics.toList() + ("Stream Action" to nativeStreamStatus), monospace = true)
                LabKeyValueRow("Callback Status", nativeCallbackStatus, maxLines = 3)
                LabKeyValueRow(
                    "Stream Config",
                    "${streamConfig.sampleRate} Hz | ${streamConfig.channelCount}ch | burst=${streamConfig.framesPerBurst} frames",
                    monospace = true,
                )
                LabKeyValueRow(
                    "AAudio Stats",
                    "state=${streamStats.state} | xRuns=${streamStats.xRunCount} | buf=${streamStats.bufferSizeInFrames}/${streamStats.bufferCapacityInFrames} | read=${streamStats.framesRead} | written=${streamStats.framesWritten} | mmap=${streamStats.isMMapUsed} | latency=${String.format(Locale.US, "%.2f", streamStats.estimatedLatencyMs)} ms",
                    monospace = true,
                    maxLines = 4,
                )
                LabQuickActions(
                    "Open" to { runNative("openStream") { NativeAudioBridge.openStream(streamConfig) } },
                    "Start" to { runNative("startStream") { NativeAudioBridge.startStream() } },
                    "Stop" to { runNative("stopStream") { NativeAudioBridge.stopStream() } },
                    "Close" to { runNative("closeStream") { NativeAudioBridge.closeStream() } },
                    style = LabActionStyle.OUTLINED,
                )
                LabActionRow(
                    listOf(
                        LabAction("Probe Audio Callback", {
                            val probeBuffer = FloatArray(192) { if (it % 2 == 0) 0.25f else -0.25f }
                            nativeCallback.onAudioData(probeBuffer, probeBuffer.size)
                        }, style = LabActionStyle.TONAL),
                        LabAction("Probe Error Callback", { nativeCallback.onError(-1, "Simulated AAudio XRun / error") }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item(key = "audio_focus") {
            LabSectionCard(title = "Audio Focus Management") {
                LabKeyValueRow("Focus Status", getFocusStateName(routingState.audioFocusState))
                LabActionRow(
                    listOf(
                        LabAction("Gain Focus", { routingManager.requestAudioFocus(AudioManager.AUDIOFOCUS_GAIN) }, style = LabActionStyle.FILLED),
                        LabAction("Duck Focus", { routingManager.requestAudioFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) }, style = LabActionStyle.TONAL),
                        LabAction("Abandon Focus", { routingManager.abandonAudioFocus() }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item(key = "input_devices") {
            LabCollapsibleSection(
                title = "Audio Input Devices",
                icon = Icons.Default.Mic,
                initialExpanded = true,
                badge = { LabStatusBadge("${routingState.inputDevices.size}", tone = LabTone.PRIMARY) },
            ) {
                if (routingState.inputDevices.isEmpty()) LabBanner(message = "No input devices detected", tone = LabTone.NEUTRAL)
                routingState.inputDevices.forEach { device ->
                    AudioDeviceCard(device, includeChannels = true, onRouteVoice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { { routingManager.setCommunicationDevice(device.rawDevice) } } else null)
                }
            }
        }

        item(key = "output_devices") {
            LabCollapsibleSection(
                title = "Audio Output Devices",
                icon = Icons.Default.Speaker,
                initialExpanded = true,
                badge = { LabStatusBadge("${routingState.outputDevices.size}", tone = LabTone.PRIMARY) },
            ) {
                routingState.outputDevices.forEach { device ->
                    AudioDeviceCard(device, includeChannels = false, onRouteVoice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { { routingManager.setCommunicationDevice(device.rawDevice) } } else null)
                }
            }
        }

        item(key = "mic_characteristics") {
            LabCollapsibleSection(
                title = "Microphone Characteristics",
                icon = Icons.Default.Mic,
                badge = { LabStatusBadge("${microphones.size}", tone = LabTone.INFO) },
            ) {
                if (microphones.isEmpty()) {
                    LabBanner(message = "No MicrophoneInfo available on this platform (API 28+ required)", tone = LabTone.NEUTRAL)
                }
                microphones.forEach { mic ->
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(DroidSpacing.tileCorner), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(modifier = Modifier.padding(DroidSpacing.md), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                            Text("Mic #${mic.id} (${mic.locationName})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            val rows = buildList {
                                add("Type" to mic.typeName)
                                add("Directionality" to mic.directionalityName)
                                add("Position (x,y,z)" to String.format(Locale.US, "(%.3f, %.3f, %.3f) m", mic.positionX, mic.positionY, mic.positionZ))
                                add("Orientation" to String.format(Locale.US, "Az=%.1f°, El=%.1f°, Roll=%.1f°", mic.orientationAzimuth, mic.orientationElevation, mic.orientationRoll))
                                add("Sensitivity / SPL" to String.format(Locale.US, "%.1f dBFS | Max %.1f dB | Min %.1f dB", mic.sensitivityDbFs, mic.maxSplDb, mic.minSplDb))
                                if (mic.frequencyResponse.isNotEmpty()) add("Freq Curve Points" to "${mic.frequencyResponse.size} calibration points")
                            }
                            LabKeyValueList(items = rows, monospace = true)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders a compact summary tile for an audio input or output [device], with an optional voice
 * communication routing action on API 31+.
 */
@Composable
private fun AudioDeviceCard(
    device: AudioRoutingManager.DeviceInfoSummary,
    includeChannels: Boolean,
    onRouteVoice: (() -> Unit)?,
) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(DroidSpacing.tileCorner), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(modifier = Modifier.padding(DroidSpacing.md), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
            Text(text = device.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val rows = buildList {
                add("ID" to device.id.toString())
                add("Type" to device.typeName)
                add("Address" to device.address)
                if (device.sampleRates.isNotEmpty()) add("Sample Rates" to "${device.sampleRates.joinToString()} Hz")
                if (includeChannels && device.channelCounts.isNotEmpty()) add("Channels" to device.channelCounts.joinToString())
                if (device.channelMasks.isNotEmpty()) add("Channel Masks" to device.channelMasks.joinToString { "0x${it.toString(16)}" })
                if (device.channelIndexMasks.isNotEmpty()) add("Index Masks" to device.channelIndexMasks.joinToString { "0x${it.toString(16)}" })
                if (device.encapsulationModes.isNotEmpty()) add("Encap Modes" to device.encapsulationModes.joinToString())
                if (device.encapsulationMetadataTypes.isNotEmpty()) add("Encap Meta" to device.encapsulationMetadataTypes.joinToString())
                add("Profiles (${device.descriptorsCount} desc)" to device.profilesSummary)
                add("Speaker Layout" to device.speakerLayoutMask)
            }
            LabKeyValueList(items = rows, monospace = true)
            if (onRouteVoice != null) LabQuickActions("Route Voice Here" to onRouteVoice, style = LabActionStyle.TONAL)
        }
    }
}

/**
 * Returns a human-readable label for the given [AudioManager] audio focus [state] constant.
 */
private fun getFocusStateName(state: Int): String = when (state) {
    AudioManager.AUDIOFOCUS_NONE -> "None"
    AudioManager.AUDIOFOCUS_GAIN -> "Active (AUDIOFOCUS_GAIN)"
    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> "Active Transient"
    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> "Active Transient (May Duck)"
    AudioManager.AUDIOFOCUS_LOSS -> "Focus Lost Permanently"
    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> "Focus Lost Temporarily"
    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> "Focus Lost (Ducking)"
    else -> "State $state"
}

/**
 * Returns a human-readable label for the given [AudioManager] audio [mode] constant.
 */
private fun getAudioModeName(mode: Int): String = when (mode) {
    AudioManager.MODE_NORMAL -> "Normal"
    AudioManager.MODE_RINGTONE -> "Ringtone"
    AudioManager.MODE_IN_CALL -> "In Call"
    AudioManager.MODE_IN_COMMUNICATION -> "In Communication"
    AudioManager.MODE_CALL_SCREENING -> "Call Screening"
    else -> "Mode $mode"
}

/**
 * Returns a human-readable label for the given [AudioManager] ringer [mode] constant.
 */
private fun getRingerModeName(mode: Int): String = when (mode) {
    AudioManager.RINGER_MODE_SILENT -> "Silent"
    AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
    AudioManager.RINGER_MODE_NORMAL -> "Normal"
    else -> "Ringer $mode"
}

/**
 * Returns a human-readable label for the given [Spatializer] immersive audio [level] constant.
 */
private fun getSpatializerLevelName(level: Int): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
        when (level) {
            Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE -> "None"
            Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL -> "Multichannel"
            else -> "Level $level"
        }
    } else "Unsupported"

/**
 * Returns a human-readable label for the given [AudioAttributes] playback capture [policy] constant.
 */
private fun getCapturePolicyName(policy: Int): String = when (policy) {
    AudioAttributes.ALLOW_CAPTURE_BY_ALL -> "Allow All"
    AudioAttributes.ALLOW_CAPTURE_BY_SYSTEM -> "System Only"
    AudioAttributes.ALLOW_CAPTURE_BY_NONE -> "Disallow All"
    else -> "Policy $policy"
}
