package com.example.droidsample.ui.audio

import android.media.AudioDeviceInfo
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.MicrophoneDirection
import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.droidsample.audio.AudioRoutingManager
import com.example.droidsample.audio.MediaAudioRecorder
import com.example.droidsample.audio.MicrophoneCharacteristicsManager
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabDropdownSelector
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Displays recording status, peak level meter, configuration controls, preferred input device
 * routing, privacy-sensitive capture, microphone directionality, active recording diagnostics,
 * recorder metrics, and playback actions for [MediaAudioRecorder].
 */
@Composable
fun MediaRecorderView(
    recorder: MediaAudioRecorder,
    routingManager: AudioRoutingManager? = null,
    modifier: Modifier = Modifier,
) {
    val stats by recorder.stats.collectAsState()
    val state by recorder.state.collectAsState()
    val routingState = routingManager?.routingState?.collectAsState()?.value
    val inputDevices = routingState?.inputDevices ?: emptyList()

    var selectedSource by remember { mutableIntStateOf(MediaRecorder.AudioSource.MIC) }
    var selectedFormat by remember { mutableIntStateOf(MediaRecorder.OutputFormat.MPEG_4) }
    var selectedEncoder by remember { mutableIntStateOf(MediaRecorder.AudioEncoder.AAC) }
    var sampleRate by remember { mutableIntStateOf(44100) }
    var bitRate by remember { mutableIntStateOf(128000) }
    var channels by remember { mutableIntStateOf(1) }
    var preferredDevice by remember { mutableStateOf<AudioDeviceInfo?>(null) }
    var micDirection by remember { mutableIntStateOf(MicrophoneDirection.MIC_DIRECTION_UNSPECIFIED) }
    var micZoom by remember { mutableFloatStateOf(0f) }
    var activeMics by remember { mutableStateOf<List<MicrophoneCharacteristicsManager.MicrophoneDetail>>(emptyList()) }
    var activeConfigSummary by remember { mutableStateOf<MediaAudioRecorder.ActiveRecordingSummary?>(null) }
    var metricsEntries by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var encoderDrmSnapshot by remember { mutableStateOf<MediaAudioRecorder.EncoderAndDrmSnapshot?>(null) }
    var privacyStatusText by remember { mutableStateOf("") }
    val maxSourceId = remember { recorder.getMaxAudioSourceId() }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    val audioSources = remember {
        listOf(
            MediaRecorder.AudioSource.MIC to "MIC (Built-in)",
            MediaRecorder.AudioSource.DEFAULT to "DEFAULT",
            MediaRecorder.AudioSource.CAMCORDER to "CAMCORDER",
            MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
            MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION",
            MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED (Raw)",
            MediaRecorder.AudioSource.VOICE_PERFORMANCE to "VOICE_PERFORMANCE",
        )
    }
    val outputFormats = remember {
        listOf(
            MediaRecorder.OutputFormat.MPEG_4 to "MPEG-4 (.m4a)",
            MediaRecorder.OutputFormat.THREE_GPP to "3GPP (.3gp)",
            MediaRecorder.OutputFormat.AAC_ADTS to "AAC ADTS (.aac)",
            MediaRecorder.OutputFormat.AMR_NB to "AMR-NB (.amr)",
            MediaRecorder.OutputFormat.AMR_WB to "AMR-WB (.awb)",
            MediaRecorder.OutputFormat.OGG to "OGG (.ogg)",
        )
    }
    val audioEncoders = remember {
        listOf(
            MediaRecorder.AudioEncoder.AAC to "AAC (Advanced Audio Coding)",
            MediaRecorder.AudioEncoder.AAC_ELD to "AAC-ELD (Enhanced Low Delay)",
            MediaRecorder.AudioEncoder.HE_AAC to "HE-AAC (High Efficiency)",
            MediaRecorder.AudioEncoder.AMR_NB to "AMR-NB (Narrowband)",
            MediaRecorder.AudioEncoder.AMR_WB to "AMR-WB (Wideband)",
            MediaRecorder.AudioEncoder.OPUS to "Opus",
        )
    }
    val directionOptions = remember {
        listOf(
            MicrophoneDirection.MIC_DIRECTION_UNSPECIFIED to "Unspecified",
            MicrophoneDirection.MIC_DIRECTION_TOWARDS_USER to "Towards User",
            MicrophoneDirection.MIC_DIRECTION_AWAY_FROM_USER to "Away",
            MicrophoneDirection.MIC_DIRECTION_EXTERNAL to "External",
        )
    }

    val seconds = stats.durationMs / 1000
    val durationText = String.format(Locale.US, "%02d:%02d.%01d", seconds / 60, seconds % 60, (stats.durationMs % 1000) / 100)
    val stateTone = when (state) {
        MediaAudioRecorder.State.RECORDING, MediaAudioRecorder.State.ERROR -> LabTone.ERROR
        MediaAudioRecorder.State.PAUSED -> LabTone.WARNING
        MediaAudioRecorder.State.STOPPED -> LabTone.PRIMARY
        else -> LabTone.NEUTRAL
    }

    LabTabPage(modifier = modifier) {
        item(key = "status") {
            LabSectionCard(
                title = "MediaRecorder",
                subtitle = "Duration $durationText",
                icon = Icons.Default.Mic,
                tone = stateTone,
                badge = { LabStatusBadge(text = state.name, tone = stateTone) },
            ) {
                LabKeyValueRow("Peak Level", "${String.format(Locale.US, "%.1f", stats.currentPeakDb)} dBFS", monospace = true, tone = if (stats.currentPeakDb > -3f) LabTone.ERROR else null)
                LabKeyValueRow("Max Amp / Info Event", "${stats.currentMaxAmplitude} / code=${stats.infoEventCode}", monospace = true)
                LinearProgressIndicator(
                    progress = { ((stats.currentPeakDb + 60f) / 60f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = if (stats.currentPeakDb > -3f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                stats.errorMessage?.let { LabBanner(message = it, tone = LabTone.ERROR) }
                val startRecording: () -> Unit = {
                    recorder.prepare(MediaAudioRecorder.Config(selectedSource, selectedFormat, selectedEncoder, sampleRate, bitRate, channels))
                    recorder.start()
                    Unit
                }
                val transportActions = when (state) {
                    MediaAudioRecorder.State.IDLE, MediaAudioRecorder.State.STOPPED, MediaAudioRecorder.State.ERROR ->
                        listOf(LabAction("Record", startRecording, Icons.Default.FiberManualRecord, LabActionStyle.DESTRUCTIVE))
                    MediaAudioRecorder.State.RECORDING -> listOf(
                        LabAction("Pause", { recorder.pause() }, Icons.Default.Pause, LabActionStyle.FILLED),
                        LabAction("Stop", { recorder.stop() }, Icons.Default.Stop, LabActionStyle.TONAL),
                    )
                    MediaAudioRecorder.State.PAUSED -> listOf(
                        LabAction("Resume", { recorder.resume() }, Icons.Default.PlayArrow, LabActionStyle.FILLED),
                        LabAction("Stop", { recorder.stop() }, Icons.Default.Stop, LabActionStyle.TONAL),
                    )
                    MediaAudioRecorder.State.INITIALIZED ->
                        listOf(LabAction("Start", { recorder.start() }, Icons.Default.FiberManualRecord, LabActionStyle.DESTRUCTIVE))
                }
                LabActionRow(actions = transportActions)
            }
        }

        item(key = "configuration") {
            LabSectionCard(title = "Configuration", icon = Icons.Default.Settings) {
                LabDropdownSelector("Audio Source", audioSources.map { it.first }, selectedSource, { selectedSource = it }, { id -> audioSources.firstOrNull { it.first == id }?.second ?: "Source $id" })
                LabDropdownSelector("Container Format", outputFormats.map { it.first }, selectedFormat, { selectedFormat = it }, { id -> outputFormats.firstOrNull { it.first == id }?.second ?: "Format $id" })
                LabDropdownSelector("Audio Encoder", audioEncoders.map { it.first }, selectedEncoder, { selectedEncoder = it }, { id -> audioEncoders.firstOrNull { it.first == id }?.second ?: "Encoder $id" })

                Text(text = "Sample Rate ($sampleRate Hz)", style = MaterialTheme.typography.labelLarge)
                LabChipSelector(listOf(16000, 44100, 48000), sampleRate, { sampleRate = it }, { when (it) { 16000 -> "16k"; 44100 -> "44.1k"; else -> "48k" } })
                LabLabeledSlider("Bitrate", bitRate.toFloat(), { bitRate = it.toInt() }, "${bitRate / 1000} kbps", valueRange = 12000f..320000f, steps = 10)
                Text(text = "Channels", style = MaterialTheme.typography.labelLarge)
                LabChipSelector(listOf(1, 2), channels, { channels = it }, { if (it == 1) "Mono (1)" else "Stereo (2)" })
                LabKeyValueList(
                    "Max Audio Source ID" to maxSourceId.toString(),
                    "Routed Device" to (stats.routedDeviceName ?: recorder.routedDevice?.productName?.toString() ?: "Default"),
                    monospace = true,
                )
            }
        }

        item(key = "hardware_diagnostics") {
            LabCollapsibleSection(title = "Hardware Routing, Privacy & Diagnostics", icon = Icons.Default.GraphicEq, initialExpanded = true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    LabSwitchRow(
                        title = "Privacy-Sensitive Capture",
                        subtitle = "Current: ${recorder.isPrivacySensitive()} $privacyStatusText".trim(),
                        checked = stats.isPrivacySensitive,
                        onCheckedChange = { privacyStatusText = "(set=${recorder.setPrivacySensitive(it)})" },
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    LabKeyValueRow("Preferred Input Device", preferredDevice?.productName?.toString() ?: "Auto / Default")
                    val deviceOptions: List<AudioRoutingManager.DeviceInfoSummary?> = remember(inputDevices) { listOf(null) + inputDevices }
                    LabChipSelector(
                        options = deviceOptions,
                        selected = deviceOptions.firstOrNull { it?.id == preferredDevice?.id },
                        onSelect = {
                            recorder.setPreferredDevice(it?.rawDevice)
                            preferredDevice = recorder.getPreferredDevice()
                        },
                        labelProvider = { it?.productName ?: "Auto" },
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Text(text = "Microphone Directionality", style = MaterialTheme.typography.labelLarge)
                    LabChipSelector(
                        options = directionOptions.map { it.first },
                        selected = micDirection,
                        onSelect = { dir -> micDirection = dir; recorder.setPreferredMicrophoneDirection(dir) },
                        labelProvider = { dir -> directionOptions.firstOrNull { it.first == dir }?.second ?: "$dir" },
                    )
                    LabLabeledSlider(
                        label = "Mic Field Dimension (Zoom)",
                        value = micZoom,
                        onValueChange = { micZoom = it; recorder.setPreferredMicrophoneFieldDimension(it) },
                        valueText = String.format(Locale.US, "%.2f", micZoom),
                        valueRange = -1f..1f,
                    )
                }
                LabQuickActions(
                    "Active Mics (${stats.activeMicrophonesCount})" to { activeMics = recorder.getActiveMicrophones() },
                    "Active Config" to { activeConfigSummary = recorder.getActiveRecordingConfigurationSummary() },
                    "Fetch Recorder Metrics" to {
                        val bundle = recorder.getRecorderMetrics()
                        metricsEntries = bundle?.keySet()?.sorted()?.map { key ->
                            @Suppress("DEPRECATION")
                            key to (bundle.get(key)?.toString() ?: "null")
                        } ?: listOf("Metrics" to "Unavailable (not recording or API < 26)")
                    },
                    style = LabActionStyle.OUTLINED,
                )
                val diagRows = buildList {
                    activeMics.forEach { mic ->
                        val mapLabel = mic.channelMapping.firstOrNull()?.let { MicrophoneCharacteristicsManager.formatChannelMapping(it.second) } ?: "N/A"
                        add("Mic #${mic.id}" to "${mic.typeName} (${mic.locationName}, ${mic.directionalityName}, idx=${mic.indexInGroup}, map=$mapLabel, ${mic.description})")
                    }
                    activeConfigSummary?.let { s -> add("Session #${s.clientAudioSessionId}" to "${s.sampleRate} Hz, ${s.channelCount}ch | Silenced=${s.isClientSilenced}") }
                    addAll(metricsEntries)
                }
                if (diagRows.isNotEmpty()) LabKeyValueList(items = diagRows, monospace = true)
            }
        }

        item(key = "encoder_profiles_drm") {
            LabSectionCard(
                title = "EncoderProfiles & DrmInitData",
                subtitle = "CamcorderProfile.getAll (API 31+) & DrmInitData.SchemeInitData (API 24+/30+)",
                icon = Icons.Default.Settings,
                tone = LabTone.INFO,
            ) {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Inspect Profiles & DRM",
                            onClick = { encoderDrmSnapshot = recorder.inspectEncoderProfilesAndDrmInitData() },
                            style = LabActionStyle.TONAL,
                        ),
                    ),
                )
                encoderDrmSnapshot?.let { snap ->
                    LabBooleanRow("EncoderProfiles (API 31+)", snap.encoderProfilesSupported)
                    LabBooleanRow("DrmInitData Count (API 30+)", snap.drmInitDataCountSupported)
                    LabKeyValueList(
                        items = listOf(
                            "Default Duration" to "${snap.defaultDurationSeconds}s",
                            "Recommended Format" to snap.recommendedFileFormat.toString(),
                            "DRM Scheme Count" to snap.drmSchemeCount.toString(),
                            "DRM SchemeInitData" to snap.drmSummary,
                        ),
                        monospace = true,
                    )
                    LabCodeBlock(
                        title = "EncoderProfiles VideoProfiles",
                        text = snap.videoProfilesSummary,
                    )
                    LabCodeBlock(
                        title = "EncoderProfiles AudioProfiles",
                        text = snap.audioProfilesSummary,
                    )
                }
            }
        }

        val lastFile = stats.outputFile
        if (lastFile != null && lastFile.exists()) {
            item(key = "playback_preview") {
                LabSectionCard(title = "Recorded File Preview", subtitle = lastFile.name, icon = Icons.Default.PlayArrow, tone = LabTone.INFO) {
                    LabKeyValueRow("Size", LabFormatters.formatBytes(lastFile.length()), monospace = true)
                    LabActionRow(
                        listOf(
                            LabAction(
                                label = if (isPlaying) "Stop Player" else "Play Recording",
                                onClick = {
                                    if (isPlaying) {
                                        mediaPlayer?.stop()
                                        mediaPlayer?.release()
                                        mediaPlayer = null
                                        isPlaying = false
                                    } else {
                                        try {
                                            mediaPlayer = MediaPlayer().apply {
                                                setDataSource(lastFile.absolutePath)
                                                prepare()
                                                setOnCompletionListener { isPlaying = false }
                                                start()
                                            }
                                            isPlaying = true
                                        } catch (_: Exception) {
                                            isPlaying = false
                                        }
                                    }
                                },
                                icon = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                style = LabActionStyle.FILLED,
                            ),
                        ),
                    )
                }
            }
        }
    }
}
