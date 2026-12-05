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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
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
import java.util.Locale

/**
 * Displays live PCM audio visualizations (oscilloscope, VU meter, and frequency spectrum), stream
 * configuration selectors (including 24-bit and 32-bit PCM on API 31+), buffer sizing, format
 * details, monotonic timestamps, routing, microphone directionality, and playback controls for
 * [PcmAudioRecorder].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PcmRecorderView(
    pcmRecorder: PcmAudioRecorder,
    routingManager: AudioRoutingManager? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val micManager = remember { MicrophoneCharacteristicsManager(context) }
    val stats by pcmRecorder.stats.collectAsState()
    val state by pcmRecorder.state.collectAsState()
    val metrics by pcmRecorder.audioMetricsFlow.collectAsState(
        initial = AudioAnalyzer.AudioMetrics(0f, 0f, -100f, FloatArray(100), FloatArray(8))
    )
    val routingState = routingManager?.routingState?.collectAsState()?.value
    val inputDevices = routingState?.inputDevices ?: emptyList()

    // Configuration selections
    var selectedSampleRate by remember { mutableIntStateOf(44100) }
    var selectedEncoding by remember { mutableIntStateOf(AudioFormat.ENCODING_PCM_16BIT) }
    var selectedChannels by remember { mutableIntStateOf(AudioFormat.CHANNEL_IN_MONO) }
    var selectedSource by remember { mutableIntStateOf(MediaRecorder.AudioSource.MIC) }

    // Diagnostics & Routing states
    var preferredDevice by remember { mutableStateOf<AudioDeviceInfo?>(null) }
    var routedDeviceName by remember { mutableStateOf("Default") }
    var formatDetails by remember { mutableStateOf<PcmAudioRecorder.FormatDetails?>(null) }
    var timestamp by remember { mutableStateOf<AudioTimestamp?>(null) }
    var activeConfigText by remember { mutableStateOf<String?>(null) }
    var activeMicsSummary by remember { mutableStateOf<String?>(null) }
    var pcmDecodeSummary by remember { mutableStateOf<String?>(null) }
    var micDirection by remember { mutableIntStateOf(MicrophoneDirection.MIC_DIRECTION_UNSPECIFIED) }
    var micZoom by remember { mutableFloatStateOf(0f) }

    val previewConfig = PcmAudioRecorder.Config(
        audioSource = selectedSource,
        sampleRate = selectedSampleRate,
        channelConfig = selectedChannels,
        audioEncoding = selectedEncoding
    )
    val minBufferSizeBytes = remember(selectedSampleRate, selectedChannels, selectedEncoding) {
        pcmRecorder.calculateMinBufferSize(previewConfig)
    }

    // Playback
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Live Oscilloscope Screen
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF101418))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LIVE OSCILLOSCOPE (PCM)",
                        color = Color(0xFF00FFCC),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${selectedSampleRate} Hz | ${if (selectedChannels == AudioFormat.CHANNEL_IN_STEREO) "Stereo" else "Mono"}",
                        color = Color.LightGray,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OscilloscopeCanvas(
                    waveform = metrics.downsampledWaveform,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }

        // Live VU Meter & Peak Level
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("RMS Level: ${String.format(Locale.US, "%.3f", metrics.rms)}", style = MaterialTheme.typography.bodySmall)
                    Text("Peak: ${String.format(Locale.US, "%.1f", metrics.dbFs)} dBFS", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))

                VuMeterCanvas(
                    rms = metrics.rms,
                    peakDb = metrics.dbFs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                )
            }
        }

        // Live 8-Band Frequency Spectrum Visualizer
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141923))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "FFT SPECTRUM BANDS",
                    color = Color(0xFFFF9900),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                SpectrumBarsCanvas(
                    frequencyBands = metrics.frequencyBands,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }

        // Stream Status & Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                PcmAudioRecorder.State.RECORDING -> {
                    Button(
                        onClick = { pcmRecorder.pause() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause")
                    }
                    Button(
                        onClick = { pcmRecorder.stopRecording() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop PCM Stream")
                    }
                }
                PcmAudioRecorder.State.PAUSED -> {
                    Button(
                        onClick = { pcmRecorder.resume() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume")
                    }
                    Button(
                        onClick = { pcmRecorder.stopRecording() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop PCM Stream")
                    }
                }
                else -> {
                    Button(
                        onClick = {
                            val config = PcmAudioRecorder.Config(
                                audioSource = selectedSource,
                                sampleRate = selectedSampleRate,
                                channelConfig = selectedChannels,
                                audioEncoding = selectedEncoding
                            )
                            pcmRecorder.startRecording(config)
                            pcmRecorder.setRoutingChangedCallback { device ->
                                routedDeviceName = device?.productName?.toString() ?: "Default"
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.FiberManualRecord, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Start PCM Stream")
                    }
                }
            }
        }

        // Configuration Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("AudioRecord Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                // Sample Rate Dropdown
                SampleRateDropdown(
                    selected = selectedSampleRate,
                    onSelected = { selectedSampleRate = it }
                )

                // Encoding Dropdown
                EncodingDropdown(
                    selected = selectedEncoding,
                    onSelected = { selectedEncoding = it }
                )

                // Channel Dropdown
                ChannelDropdown(
                    selected = selectedChannels,
                    onSelected = { selectedChannels = it }
                )

                Text(
                    text = "Min Buffer Size: $minBufferSizeBytes bytes | Native State: ${if (pcmRecorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) "RECORDING" else "STOPPED"} | Privacy Sensitive: ${pcmRecorder.isPrivacySensitive()}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // PCM Stream Routing, Format Details & Timestamps
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Stream Diagnostics & Routing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Routed Device: $routedDeviceName | Session #${pcmRecorder.audioSessionId}",
                    style = MaterialTheme.typography.bodySmall
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Text(
                        text = "Preferred Input: ${preferredDevice?.productName ?: "Auto"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = preferredDevice == null,
                            onClick = {
                                pcmRecorder.setPreferredDevice(null)
                                preferredDevice = pcmRecorder.getPreferredDevice()
                            },
                            label = { Text("Auto") }
                        )
                        inputDevices.forEach { dev ->
                            FilterChip(
                                selected = preferredDevice?.id == dev.id,
                                onClick = {
                                    pcmRecorder.setPreferredDevice(dev.rawDevice)
                                    preferredDevice = pcmRecorder.getPreferredDevice()
                                },
                                label = { Text(dev.productName) }
                            )
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            MicrophoneDirection.MIC_DIRECTION_UNSPECIFIED to "Unspecified",
                            MicrophoneDirection.MIC_DIRECTION_TOWARDS_USER to "Towards User",
                            MicrophoneDirection.MIC_DIRECTION_AWAY_FROM_USER to "Away",
                            MicrophoneDirection.MIC_DIRECTION_EXTERNAL to "External"
                        ).forEach { (dir, label) ->
                            FilterChip(
                                selected = micDirection == dir,
                                onClick = {
                                    micDirection = dir
                                    pcmRecorder.setPreferredMicrophoneDirection(dir)
                                    micManager.setDirection(pcmRecorder.getActiveAudioRecord(), dir)
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text(
                        text = String.format(Locale.US, "Mic Field Dimension: %.2f", micZoom),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = micZoom,
                        onValueChange = {
                            micZoom = it
                            pcmRecorder.setPreferredMicrophoneFieldDimension(it)
                            micManager.setFieldDimension(pcmRecorder.getActiveAudioRecord(), it)
                        },
                        valueRange = -1f..1f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { formatDetails = pcmRecorder.getFormatDetails() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Format Details")
                    }
                    OutlinedButton(
                        onClick = { timestamp = pcmRecorder.getCurrentTimestamp() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Timestamp")
                    }
                }

                OutlinedButton(
                    onClick = {
                        val cfg = pcmRecorder.getActiveRecordingConfiguration()
                        activeConfigText = if (cfg != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            "Session #${cfg.clientAudioSessionId} | Source=${cfg.clientAudioSource} | ${cfg.format.sampleRate} Hz, ${cfg.format.channelCount}ch | Silenced=${cfg.isClientSilenced}"
                        } else {
                            "No active recording configuration"
                        }
                        val activeMics = micManager.queryActiveMicrophones(pcmRecorder.getActiveAudioRecord())
                        activeMicsSummary = if (activeMics.isNotEmpty()) {
                            "Active Mics (${activeMics.size}): " + activeMics.joinToString { "${it.typeName} (#${it.id})" }
                        } else {
                            "Active Mics: Start recording on API 28+ to query active microphones"
                        }
                        val sampleBytes = byteArrayOf(0x00, 0x10, 0x00, 0x20, 0x00, 0x30, 0x00, 0x40)
                        val shorts = AudioAnalyzer.byteArrayToShortArray(sampleBytes)
                        pcmDecodeSummary = "PCM16 LE Probe: ${shorts.joinToString(", ")}"
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Inspect Active Recording Config & Mics")
                }

                activeMicsSummary?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall)
                }
                pcmDecodeSummary?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall)
                }

                formatDetails?.let { details ->
                    Text(
                        text = "Format: ${details.sampleRate} Hz, ${details.channelCount}ch, frame=${details.frameSizeInBytes}B, buf=${details.bufferSizeInFrames} frames, mask=${details.channelMask}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                timestamp?.let { ts ->
                    Text(
                        text = "AudioTimestamp: frame=${ts.framePosition}, nanoTime=${ts.nanoTime}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                activeConfigText?.let { cfgText ->
                    Text(
                        text = cfgText,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Recorded WAV Playback Preview
        val lastFile = stats.outputFile
        if (lastFile != null && lastFile.exists()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Captured PCM / WAV File",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = lastFile.name, style = MaterialTheme.typography.bodyMedium)
                    Text(text = "Size: ${lastFile.length() / 1024} KB (${stats.totalBytesRecorded} bytes)", style = MaterialTheme.typography.bodySmall)

                    Spacer(modifier = Modifier.height(10.dp))

                    if (lastFile.extension == "wav") {
                        Button(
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
                                    } catch (e: Exception) {
                                        isPlaying = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isPlaying) "Stop WAV Playback" else "Play Generated WAV")
                        }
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
    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val centerY = height / 2f

        // Draw center reference line
        drawLine(
            color = Color(0xFF253342),
            start = Offset(0f, centerY),
            end = Offset(width, centerY),
            strokeWidth = 1.dp.toPx()
        )

        if (waveform.isEmpty()) return@Canvas

        val path = Path()
        val stepX = width / (waveform.size - 1).coerceAtLeast(1)

        for (i in waveform.indices) {
            val x = i * stepX
            val y = centerY - (waveform[i] * (height / 2f) * 0.9f)
            if (i == 0) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
        }

        drawPath(
            path = path,
            color = Color(0xFF00FFCC),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Renders an animated horizontal VU meter bar from [rms] with a peak hold marker at [peakDb].
 */
@Composable
private fun VuMeterCanvas(rms: Float, peakDb: Float, modifier: Modifier = Modifier) {
    val animatedRms by animateFloatAsState(targetValue = rms.coerceIn(0f, 1f), label = "vuRms")

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height

        // Background track
        drawRect(
            color = Color(0xFF222222),
            size = Size(width, height)
        )

        // RMS gradient bar (green -> yellow -> red)
        val fillWidth = width * animatedRms
        val gradient = Brush.horizontalGradient(
            0.0f to Color(0xFF00E676),
            0.7f to Color(0xFFFFD600),
            1.0f to Color(0xFFFF1744)
        )
        drawRect(
            brush = gradient,
            size = Size(fillWidth, height)
        )

        // Peak dB indicator tick
        val peakNormalized = ((peakDb + 60f) / 60f).coerceIn(0f, 1f)
        val peakX = width * peakNormalized
        drawLine(
            color = Color.White,
            start = Offset(peakX, 0f),
            end = Offset(peakX, height),
            strokeWidth = 2.dp.toPx()
        )
    }
}

/**
 * Renders vertical gradient bars representing magnitude levels across [frequencyBands].
 */
@Composable
private fun SpectrumBarsCanvas(frequencyBands: FloatArray, modifier: Modifier = Modifier) {
    val labels = listOf("Sub", "Bass", "LoMid", "Mid", "HiMid", "Pres", "Brill", "Ultra")

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val numBars = frequencyBands.size.coerceAtLeast(1)
        val barSpacing = 8.dp.toPx()
        val totalSpacing = barSpacing * (numBars + 1)
        val barWidth = (width - totalSpacing) / numBars

        for (i in frequencyBands.indices) {
            val mag = frequencyBands[i].coerceIn(0f, 1f)
            val barHeight = height * mag
            val left = barSpacing + i * (barWidth + barSpacing)
            val top = height - barHeight

            val gradient = Brush.verticalGradient(
                colors = listOf(Color(0xFFFF1744), Color(0xFFFF9900), Color(0xFF00E676)),
                startY = top,
                endY = height
            )

            drawRect(
                brush = gradient,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight)
            )
        }
    }
}

/**
 * Dropdown selector for choosing the PCM capture sample rate in Hz.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SampleRateDropdown(selected: Int, onSelected: (Int) -> Unit) {
    val rates = listOf(8000, 11025, 16000, 22050, 32000, 44100, 48000, 96000, 192000)
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = "$selected Hz",
            onValueChange = {},
            readOnly = true,
            label = { Text("Sample Rate") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            rates.forEach { rate ->
                DropdownMenuItem(
                    text = { Text("$rate Hz") },
                    onClick = {
                        onSelected(rate)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * Dropdown selector for choosing the [AudioFormat] PCM sample encoding.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EncodingDropdown(selected: Int, onSelected: (Int) -> Unit) {
    val encodings = buildList {
        add(AudioFormat.ENCODING_PCM_16BIT to "16-Bit Signed Integer (Default)")
        add(AudioFormat.ENCODING_PCM_FLOAT to "32-Bit Float PCM (Direct)")
        add(AudioFormat.ENCODING_PCM_8BIT to "8-Bit Unsigned Integer")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(AudioFormat.ENCODING_PCM_24BIT_PACKED to "24-Bit Packed PCM (API 31+)")
            add(AudioFormat.ENCODING_PCM_32BIT to "32-Bit Signed Integer PCM (API 31+)")
        }
    }
    var expanded by remember { mutableStateOf(false) }
    val label = encodings.firstOrNull { it.first == selected }?.second ?: "Format $selected"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            label = { Text("PCM Audio Format") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            encodings.forEach { (enc, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelected(enc)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * Dropdown selector for choosing mono or stereo [AudioFormat] input channels.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelDropdown(selected: Int, onSelected: (Int) -> Unit) {
    val channels = listOf(
        AudioFormat.CHANNEL_IN_MONO to "Mono (1 Channel)",
        AudioFormat.CHANNEL_IN_STEREO to "Stereo (2 Channels)"
    )
    var expanded by remember { mutableStateOf(false) }
    val label = channels.firstOrNull { it.first == selected }?.second ?: "Channels $selected"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            label = { Text("Channel Configuration") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            channels.forEach { (ch, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelected(ch)
                        expanded = false
                    }
                )
            }
        }
    }
}
