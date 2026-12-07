package com.example.droidsample.ui.audio

import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.MicrophoneDirection
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.audio.AudioAnalyzer
import com.example.droidsample.audio.AudioRoutingManager
import com.example.droidsample.audio.MicrophoneCharacteristicsManager
import com.example.droidsample.audio.PcmAudioRecorder
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabDropdownSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Displays live PCM audio visualizations (oscilloscope, VU meter, and frequency spectrum), stream
 * configuration selectors (including 24-bit and 32-bit PCM on API 31+), buffer sizing, format
 * details, monotonic timestamps, routing, microphone directionality, and playback controls for
 * [PcmAudioRecorder].
 */
@Composable
fun PcmRecorderView(
    pcmRecorder: PcmAudioRecorder,
    routingManager: AudioRoutingManager? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val droid = MaterialTheme.droidColors
    val micManager = remember { MicrophoneCharacteristicsManager(context) }
    val stats by pcmRecorder.stats.collectAsState()
    val state by pcmRecorder.state.collectAsState()
    val metrics by pcmRecorder.audioMetricsFlow.collectAsState(
        initial = AudioAnalyzer.AudioMetrics(0f, 0f, -100f, FloatArray(100), FloatArray(8)),
    )
    val inputDevices = routingManager?.routingState?.collectAsState()?.value?.inputDevices ?: emptyList()

    var selectedSampleRate by remember { mutableIntStateOf(44100) }
    var selectedEncoding by remember { mutableIntStateOf(AudioFormat.ENCODING_PCM_16BIT) }
    var selectedChannels by remember { mutableIntStateOf(AudioFormat.CHANNEL_IN_MONO) }
    val selectedSource = MediaRecorder.AudioSource.MIC

    var preferredDevice by remember { mutableStateOf<AudioDeviceInfo?>(null) }
    var routedDeviceName by remember { mutableStateOf("Default") }
    var formatDetails by remember { mutableStateOf<PcmAudioRecorder.FormatDetails?>(null) }
    var timestamp by remember { mutableStateOf<AudioTimestamp?>(null) }
    var activeConfigText by remember { mutableStateOf<String?>(null) }
    var activeMicsSummary by remember { mutableStateOf<String?>(null) }
    var pcmDecodeSummary by remember { mutableStateOf<String?>(null) }
    var recorderDiagSummary by remember { mutableStateOf<String?>(null) }
    var monitorSnapshot by remember { mutableStateOf<PcmAudioRecorder.AudioRecordingMonitorSnapshot?>(null) }
    var recordingCallbackEnabled by remember { mutableStateOf(false) }
    var micDirection by remember { mutableIntStateOf(MicrophoneDirection.MIC_DIRECTION_UNSPECIFIED) }
    var micZoom by remember { mutableFloatStateOf(0f) }

    val minBufferSizeBytes = remember(selectedSampleRate, selectedChannels, selectedEncoding) {
        pcmRecorder.calculateMinBufferSize(PcmAudioRecorder.Config(selectedSource, selectedSampleRate, selectedChannels, selectedEncoding))
    }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    val sampleRateOptions = remember { listOf(8000, 11025, 16000, 22050, 32000, 44100, 48000, 96000, 192000).map { it to "$it Hz" } }
    val encodingOptions = remember {
        buildList {
            add(AudioFormat.ENCODING_PCM_16BIT to "16-Bit Signed Integer (Default)")
            add(AudioFormat.ENCODING_PCM_FLOAT to "32-Bit Float PCM (Direct)")
            add(AudioFormat.ENCODING_PCM_8BIT to "8-Bit Unsigned Integer")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AudioFormat.ENCODING_PCM_24BIT_PACKED to "24-Bit Packed PCM (API 31+)")
                add(AudioFormat.ENCODING_PCM_32BIT to "32-Bit Signed Integer PCM (API 31+)")
            }
        }
    }
    val channelOptions = remember { listOf(AudioFormat.CHANNEL_IN_MONO to "Mono (1 Channel)", AudioFormat.CHANNEL_IN_STEREO to "Stereo (2 Channels)") }
    val directionOptions = remember {
        listOf(
            MicrophoneDirection.MIC_DIRECTION_UNSPECIFIED to "Unspecified",
            MicrophoneDirection.MIC_DIRECTION_TOWARDS_USER to "Towards User",
            MicrophoneDirection.MIC_DIRECTION_AWAY_FROM_USER to "Away",
            MicrophoneDirection.MIC_DIRECTION_EXTERNAL to "External",
        )
    }
    val oscilloscopeAccent = droid.chartPalette.getOrElse(4) { droid.success }

    LabTabPage(modifier = modifier) {
        item(key = "oscilloscope") {
            Surface(modifier = Modifier.fillMaxWidth().height(200.dp), shape = RoundedCornerShape(DroidSpacing.tileCorner), color = droid.terminalSurface, contentColor = droid.onTerminalSurface) {
                Column(modifier = Modifier.padding(DroidSpacing.md)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("LIVE OSCILLOSCOPE (PCM)", color = oscilloscopeAccent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("$selectedSampleRate Hz | ${if (selectedChannels == AudioFormat.CHANNEL_IN_STEREO) "Stereo" else "Mono"}", color = droid.terminalMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(modifier = Modifier.height(DroidSpacing.sm))
                    OscilloscopeCanvas(metrics.downsampledWaveform, Modifier.fillMaxWidth().weight(1f))
                }
            }
        }

        item(key = "vu_meter") {
            LabSectionCard(
                title = "Input Level & VU Meter",
                icon = Icons.Default.GraphicEq,
                badge = {
                    LabStatusBadge(
                        text = state.name,
                        tone = when (state) {
                            PcmAudioRecorder.State.RECORDING -> LabTone.SUCCESS
                            PcmAudioRecorder.State.PAUSED -> LabTone.WARNING
                            else -> LabTone.NEUTRAL
                        },
                    )
                },
            ) {
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("RMS Level", String.format(Locale.US, "%.3f", metrics.rms), tone = LabTone.PRIMARY),
                        LabMetric("Peak Level", "${String.format(Locale.US, "%.1f", metrics.dbFs)} dBFS", tone = if (metrics.dbFs > -3f) LabTone.ERROR else LabTone.INFO),
                    ),
                    columns = 2,
                )
                VuMeterCanvas(metrics.rms, metrics.dbFs, Modifier.fillMaxWidth().height(24.dp))
                val streamActions = when (state) {
                    PcmAudioRecorder.State.RECORDING -> listOf(
                        LabAction("Pause", { pcmRecorder.pause() }, Icons.Default.Pause, LabActionStyle.FILLED),
                        LabAction("Stop PCM Stream", { pcmRecorder.stopRecording() }, Icons.Default.Stop, LabActionStyle.DESTRUCTIVE),
                    )
                    PcmAudioRecorder.State.PAUSED -> listOf(
                        LabAction("Resume", { pcmRecorder.resume() }, Icons.Default.PlayArrow, LabActionStyle.FILLED),
                        LabAction("Stop PCM Stream", { pcmRecorder.stopRecording() }, Icons.Default.Stop, LabActionStyle.DESTRUCTIVE),
                    )
                    else -> listOf(
                        LabAction("Start PCM Stream", {
                            pcmRecorder.startRecording(PcmAudioRecorder.Config(selectedSource, selectedSampleRate, selectedChannels, selectedEncoding))
                            pcmRecorder.setRoutingChangedCallback { routedDeviceName = it?.productName?.toString() ?: "Default" }
                        }, Icons.Default.FiberManualRecord, LabActionStyle.FILLED),
                    )
                }
                LabActionRow(actions = streamActions)
            }
        }

        item(key = "spectrum") {
            Surface(modifier = Modifier.fillMaxWidth().height(180.dp), shape = RoundedCornerShape(DroidSpacing.tileCorner), color = droid.terminalSurface, contentColor = droid.onTerminalSurface) {
                Column(modifier = Modifier.padding(DroidSpacing.md)) {
                    Text("FFT SPECTRUM BANDS", color = droid.warning, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = AudioAnalyzer.FREQUENCY_BANDS.joinToString(" • ") { band: AudioAnalyzer.BandDef -> band.name },
                        color = droid.terminalMuted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Spacer(modifier = Modifier.height(DroidSpacing.sm))
                    SpectrumBarsCanvas(metrics.frequencyBands, Modifier.fillMaxWidth().weight(1f))
                }
            }
        }

        item(key = "configuration") {
            LabSectionCard(title = "AudioRecord Configuration", icon = Icons.Default.Settings) {
                LabDropdownSelector("Sample Rate", sampleRateOptions.map { it.first }, selectedSampleRate, { selectedSampleRate = it }, { v -> sampleRateOptions.firstOrNull { it.first == v }?.second ?: "$v Hz" })
                LabDropdownSelector("PCM Audio Format", encodingOptions.map { it.first }, selectedEncoding, { selectedEncoding = it }, { v -> encodingOptions.firstOrNull { it.first == v }?.second ?: "Format $v" })
                LabDropdownSelector("Channel Configuration", channelOptions.map { it.first }, selectedChannels, { selectedChannels = it }, { v -> channelOptions.firstOrNull { it.first == v }?.second ?: "Channels $v" })
                val isRecNative = pcmRecorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING
                LabKeyValueRow("Min Buffer Size", "$minBufferSizeBytes bytes", monospace = true)
                LabKeyValueRow("Native State", if (isRecNative) "RECORDING" else "STOPPED", tone = if (isRecNative) LabTone.SUCCESS else null)
                LabBooleanRow("Privacy Sensitive", pcmRecorder.isPrivacySensitive(), trueLabel = "Yes", falseLabel = "No")
            }
        }

        item(key = "diagnostics_routing") {
            LabCollapsibleSection(title = "Stream Diagnostics & Routing", icon = Icons.Default.GraphicEq, initialExpanded = true) {
                LabKeyValueList("Routed Device" to routedDeviceName, "Audio Session" to "#${pcmRecorder.audioSessionId}", monospace = true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    LabKeyValueRow("Preferred Input", preferredDevice?.productName?.toString() ?: "Auto")
                    val deviceOptions: List<AudioRoutingManager.DeviceInfoSummary?> = remember(inputDevices) { listOf(null) + inputDevices }
                    LabChipSelector(
                        options = deviceOptions,
                        selected = deviceOptions.firstOrNull { it?.id == preferredDevice?.id },
                        onSelect = { pcmRecorder.setPreferredDevice(it?.rawDevice); preferredDevice = pcmRecorder.getPreferredDevice() },
                        labelProvider = { it?.productName ?: "Auto" },
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Text(text = "Microphone Directionality", style = MaterialTheme.typography.labelLarge)
                    LabChipSelector(
                        options = directionOptions.map { it.first },
                        selected = micDirection,
                        onSelect = { dir ->
                            micDirection = dir
                            pcmRecorder.setPreferredMicrophoneDirection(dir)
                            micManager.setDirection(pcmRecorder.getActiveAudioRecord(), dir)
                        },
                        labelProvider = { dir -> directionOptions.firstOrNull { it.first == dir }?.second ?: "$dir" },
                    )
                    LabLabeledSlider(
                        label = "Mic Field Dimension",
                        value = micZoom,
                        onValueChange = {
                            micZoom = it
                            pcmRecorder.setPreferredMicrophoneFieldDimension(it)
                            micManager.setFieldDimension(pcmRecorder.getActiveAudioRecord(), it)
                        },
                        valueText = String.format(Locale.US, "%.2f", micZoom),
                        valueRange = -1f..1f,
                    )
                }
                LabQuickActions(
                    "Format Details" to { formatDetails = pcmRecorder.getFormatDetails() },
                    "Timestamp" to { timestamp = pcmRecorder.getCurrentTimestamp() },
                    "Inspect AudioRecord" to { recorderDiagSummary = pcmRecorder.inspectRecorderDiagnostics() },
                    "Attach LogSessionId" to { recorderDiagSummary = pcmRecorder.attachLogSessionId() },
                    "Marker & Period" to {
                        recorderDiagSummary = pcmRecorder.configurePositionNotifications { evt ->
                            recorderDiagSummary = evt
                        }
                    },
                    (if (recordingCallbackEnabled) "Unreg RecCb" else "Reg RecCb") to {
                        val next = !recordingCallbackEnabled
                        recordingCallbackEnabled = next
                        recorderDiagSummary = pcmRecorder.toggleRecordingCallback(next) { count ->
                            recorderDiagSummary = "AudioRecordingCallback: $count active config(s)"
                        }
                    },
                    "Inspect Active Config & Mics" to {
                        val cfg = pcmRecorder.getActiveRecordingConfiguration()
                        activeConfigText = if (cfg != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            "Session #${cfg.clientAudioSessionId} | Source=${cfg.clientAudioSource} | ${cfg.format.sampleRate} Hz, ${cfg.format.channelCount}ch | Silenced=${cfg.isClientSilenced}"
                        } else "No active recording configuration"
                        val activeMics = micManager.queryActiveMicrophones(pcmRecorder.getActiveAudioRecord())
                        activeMicsSummary = if (activeMics.isNotEmpty()) {
                            "Active Mics (${activeMics.size}): " + activeMics.joinToString { "${it.typeName} (#${it.id})" }
                        } else "Active Mics: Start recording on API 28+ to query active microphones"
                        val shorts = AudioAnalyzer.byteArrayToShortArray(byteArrayOf(0x00, 0x10, 0x00, 0x20, 0x00, 0x30, 0x00, 0x40))
                        pcmDecodeSummary = "PCM16 LE Probe: ${shorts.joinToString(", ")}"
                    },
                    style = LabActionStyle.OUTLINED,
                )
                LabKeyValueRow("Stats RMS / Peak", "RMS=${String.format(Locale.US, "%.3f", stats.currentRms)}, Peak=${String.format(Locale.US, "%.1f", stats.currentPeakDb)} dBFS", monospace = true)
                recorderDiagSummary?.let { LabKeyValueRow("AudioRecord Diagnostics", it, monospace = true, maxLines = 4) }
                activeMicsSummary?.let { LabKeyValueRow("Active Mics", it, maxLines = 3) }
                pcmDecodeSummary?.let { LabKeyValueRow("PCM16 LE Probe", it, monospace = true) }
                formatDetails?.let { d -> LabKeyValueRow("Format", "${d.sampleRate} Hz, ${d.channelCount}ch, frame=${d.frameSizeInBytes}B, buf=${d.bufferSizeInFrames} frames, mask=${d.channelMask}", monospace = true, maxLines = 3) }
                timestamp?.let { LabKeyValueRow("AudioTimestamp", "frame=${it.framePosition}, nanoTime=${it.nanoTime}", monospace = true) }
                activeConfigText?.let { LabKeyValueRow("Active Config", it, monospace = true, maxLines = 3) }
            }
        }

        item(key = "recording_monitor_metadata") {
            LabSectionCard(
                title = "Recording Monitor & AudioMetadata",
                subtitle = "AudioRecordingMonitor, AudioRecordingConfiguration & AudioMetadataMap (API 29+/30+)",
                icon = Icons.Default.GraphicEq,
                tone = LabTone.INFO,
            ) {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Inspect Monitor & Metadata",
                            onClick = { monitorSnapshot = pcmRecorder.inspectRecordingMonitorAndMetadata() },
                            style = LabActionStyle.TONAL,
                        ),
                    ),
                )
                monitorSnapshot?.let { snap ->
                    LabBooleanRow("AudioRecordingMonitor (API 29+)", snap.monitorSupported)
                    LabBooleanRow("AudioMetadataMap (API 30+)", snap.metadataSupported)
                    LabBooleanRow("Active Configuration", snap.hasActiveConfiguration, trueLabel = "Active", falseLabel = "None")
                    LabBooleanRow("Client Silenced", snap.isClientSilenced, trueLabel = "Silenced", falseLabel = "Active")
                    LabKeyValueList(
                        items = listOf(
                            "Callback Probe" to snap.callbackProbeResult,
                            "Client Session ID" to snap.clientAudioSessionId.toString(),
                            "Client Audio Source" to snap.clientAudioSource.toString(),
                            "Resolved Audio Source" to snap.resolvedAudioSource.toString(),
                            "Device Format" to snap.formatSummary,
                            "Client Format" to snap.clientFormatSummary,
                            "Audio Device" to snap.audioDeviceSummary,
                            "Metadata Entries" to snap.metadataEntryCount.toString(),
                        ),
                        monospace = true,
                    )
                    LabCodeBlock(
                        title = "AudioMetadataMap Dump",
                        text = snap.metadataSummary,
                    )
                }
            }
        }

        val lastFile = stats.outputFile
        if (lastFile != null && lastFile.exists()) {
            item(key = "wav_playback") {
                LabSectionCard(title = "Captured PCM / WAV File", subtitle = lastFile.name, icon = Icons.Default.PlayArrow, tone = LabTone.INFO) {
                    LabKeyValueRow("File Size", "${lastFile.length() / 1024} KB (${stats.totalBytesRecorded} bytes)", monospace = true)
                    if (lastFile.extension == "wav") {
                        LabActionRow(
                            listOf(
                                LabAction(
                                    label = if (isPlaying) "Stop WAV Playback" else "Play Generated WAV",
                                    onClick = {
                                        if (isPlaying) {
                                            mediaPlayer?.stop(); mediaPlayer?.release(); mediaPlayer = null; isPlaying = false
                                        } else {
                                            try {
                                                mediaPlayer = MediaPlayer().apply {
                                                    setDataSource(lastFile.absolutePath); prepare()
                                                    setOnCompletionListener { isPlaying = false }; start()
                                                }
                                                isPlaying = true
                                            } catch (_: Exception) { isPlaying = false }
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
}

/**
 * Renders a real-time waveform path from normalized [waveform] samples on a canvas.
 */
@Composable
private fun OscilloscopeCanvas(waveform: FloatArray, modifier: Modifier = Modifier) {
    val droid = MaterialTheme.droidColors
    val referenceColor = droid.terminalMuted.copy(alpha = 0.35f)
    val traceColor = droid.chartPalette.getOrElse(4) { droid.success }

    Canvas(modifier = modifier) {
        val centerY = size.height / 2f
        drawLine(referenceColor, Offset(0f, centerY), Offset(size.width, centerY), strokeWidth = 1.dp.toPx())
        if (waveform.isEmpty()) return@Canvas
        val path = Path()
        val stepX = size.width / (waveform.size - 1).coerceAtLeast(1)
        for (i in waveform.indices) {
            val x = i * stepX
            val y = centerY - (waveform[i] * centerY * 0.9f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, traceColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/**
 * Renders an animated horizontal VU meter bar from [rms] with a peak hold marker at [peakDb].
 */
@Composable
private fun VuMeterCanvas(rms: Float, peakDb: Float, modifier: Modifier = Modifier) {
    val animatedRms by animateFloatAsState(targetValue = rms.coerceIn(0f, 1f), label = "vuRms")
    val droid = MaterialTheme.droidColors
    val trackColor = droid.terminalSurface
    val lowColor = droid.success
    val midColor = droid.warning
    val highColor = MaterialTheme.colorScheme.error
    val peakTickColor = droid.onTerminalSurface

    Canvas(modifier = modifier) {
        drawRect(trackColor, size = Size(size.width, size.height))
        drawRect(Brush.horizontalGradient(0.0f to lowColor, 0.7f to midColor, 1.0f to highColor), size = Size(size.width * animatedRms, size.height))
        val peakX = size.width * ((peakDb + 60f) / 60f).coerceIn(0f, 1f)
        drawLine(peakTickColor, Offset(peakX, 0f), Offset(peakX, size.height), strokeWidth = 2.dp.toPx())
    }
}

/**
 * Renders vertical gradient bars representing magnitude levels across [frequencyBands].
 */
@Composable
private fun SpectrumBarsCanvas(frequencyBands: FloatArray, modifier: Modifier = Modifier) {
    val droid = MaterialTheme.droidColors
    val highColor = MaterialTheme.colorScheme.error
    val midColor = droid.warning
    val lowColor = droid.success

    Canvas(modifier = modifier) {
        val numBars = frequencyBands.size.coerceAtLeast(1)
        val barSpacing = 8.dp.toPx()
        val barWidth = (size.width - barSpacing * (numBars + 1)) / numBars
        for (i in frequencyBands.indices) {
            val barHeight = size.height * frequencyBands[i].coerceIn(0f, 1f)
            val left = barSpacing + i * (barWidth + barSpacing)
            val top = size.height - barHeight
            drawRect(Brush.verticalGradient(listOf(highColor, midColor, lowColor), startY = top, endY = size.height), topLeft = Offset(left, top), size = Size(barWidth, barHeight))
        }
    }
}
