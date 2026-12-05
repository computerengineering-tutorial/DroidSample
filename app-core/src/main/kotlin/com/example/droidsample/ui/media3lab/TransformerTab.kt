package com.example.droidsample.ui.media3lab

import androidx.annotation.OptIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import com.example.droidsample.media3lab.Media3TransformerEngine
import com.example.droidsample.media3lab.TranscodeProgress
import com.example.droidsample.media3lab.TranscodeRequest
import com.example.droidsample.media3lab.VideoEncoderCapability
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Target output video MIME type preset for transcoding. */
private data class VideoMimePreset(
    val label: String,
    val mimeType: String
)

private val VIDEO_MIME_PRESETS = listOf(
    VideoMimePreset("H.264 (AVC)", MimeTypes.VIDEO_H264),
    VideoMimePreset("H.265 (HEVC)", MimeTypes.VIDEO_H265),
    VideoMimePreset("AV1", MimeTypes.VIDEO_AV1)
)

private val TARGET_HEIGHT_PRESETS: List<Pair<String, Int?>> = listOf(
    "Original" to null,
    "1080p" to 1080,
    "720p" to 720,
    "480p" to 480,
    "360p" to 360
)

/** Tab UI for configuring and running Media3 Transformer transcoding jobs via [Media3TransformerEngine]. */
@OptIn(UnstableApi::class)
@Composable
internal fun TransformerTab(
    engine: Media3TransformerEngine,
    defaultCacheDir: String,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    var inputUri by rememberSaveable {
        mutableStateOf("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4")
    }
    var outputPath by rememberSaveable {
        mutableStateOf("$defaultCacheDir/media3_transcode_output.mp4")
    }
    var trimStartMsInput by rememberSaveable { mutableStateOf("0") }
    var trimEndMsInput by rememberSaveable { mutableStateOf("5000") }
    var selectedMimeType by rememberSaveable { mutableStateOf(MimeTypes.VIDEO_H264) }
    var selectedTargetHeight by rememberSaveable { mutableStateOf<Int?>(720) }
    var removeAudio by rememberSaveable { mutableStateOf(false) }

    var progress by remember { mutableStateOf<TranscodeProgress>(TranscodeProgress.Idle) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    var encoders by remember {
        mutableStateOf<List<VideoEncoderCapability>>(engine.querySupportedVideoEncoders())
    }

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
            activeJob = null
        }
    }

    val isRunning = progress is TranscodeProgress.Preparing || progress is TranscodeProgress.Running

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Transcode Configuration
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Media3 Transformer Job", style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = inputUri,
                    onValueChange = { inputUri = it },
                    label = { Text("Input URI / File Path") },
                    singleLine = true,
                    enabled = !isRunning,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = outputPath,
                    onValueChange = { outputPath = it },
                    label = { Text("Output File Path") },
                    singleLine = true,
                    enabled = !isRunning,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = trimStartMsInput,
                        onValueChange = { trimStartMsInput = it.filter(Char::isDigit) },
                        label = { Text("Trim Start (ms)") },
                        singleLine = true,
                        enabled = !isRunning,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = trimEndMsInput,
                        onValueChange = { trimEndMsInput = it.filter(Char::isDigit) },
                        label = { Text("Trim End (ms, optional)") },
                        singleLine = true,
                        enabled = !isRunning,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Target Video Codec", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VIDEO_MIME_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = selectedMimeType == preset.mimeType,
                            onClick = { if (!isRunning) selectedMimeType = preset.mimeType },
                            label = { Text(preset.label) }
                        )
                    }
                }

                Text("Target Height", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TARGET_HEIGHT_PRESETS.forEach { (label, height) ->
                        FilterChip(
                            selected = selectedTargetHeight == height,
                            onClick = { if (!isRunning) selectedTargetHeight = height },
                            label = { Text(label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Remove Audio Track", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = removeAudio,
                        onCheckedChange = { removeAudio = it },
                        enabled = !isRunning
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val startMs = trimStartMsInput.toLongOrNull() ?: 0L
                            val endMs = trimEndMsInput.toLongOrNull()
                            val request = TranscodeRequest(
                                inputUri = inputUri.trim(),
                                outputPath = outputPath.trim(),
                                trimStartMs = startMs,
                                trimEndMs = endMs,
                                targetVideoMimeType = selectedMimeType,
                                targetHeight = selectedTargetHeight,
                                removeAudio = removeAudio
                            )
                            activeJob?.cancel()
                            activeJob = scope.launch {
                                engine.transcode(request).collect { state ->
                                    progress = state
                                }
                            }
                        },
                        enabled = !isRunning && inputUri.isNotBlank() && outputPath.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Start Transcode")
                    }

                    OutlinedButton(
                        onClick = {
                            activeJob?.cancel()
                            activeJob = null
                            progress = TranscodeProgress.Cancelled
                        },
                        enabled = isRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }

        // Progress Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Transcode Progress", style = MaterialTheme.typography.titleMedium)

                when (val current = progress) {
                    TranscodeProgress.Idle -> {
                        Text("Idle — configure parameters and tap Start Transcode.", style = MaterialTheme.typography.bodyMedium)
                    }

                    TranscodeProgress.Preparing -> {
                        Text("Preparing pipeline…", style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    is TranscodeProgress.Running -> {
                        Text("Transcoding: ${current.progressPercent}%", style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { current.progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is TranscodeProgress.Completed -> {
                        Text("Completed", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        TelemetryRow("Output", current.outputPath)
                        TelemetryRow("Duration", "${current.durationMs} ms")
                        TelemetryRow("File Size", "${current.fileSizeBytes} bytes")
                    }

                    TranscodeProgress.Cancelled -> {
                        Text("Cancelled", style = MaterialTheme.typography.bodyMedium)
                    }

                    is TranscodeProgress.Failed -> {
                        Text(
                            text = "Failed${current.errorCode?.let { " (code $it)" } ?: ""}: ${current.message}",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // Supported Video Encoders
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Supported Video Encoders (${encoders.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = { encoders = engine.querySupportedVideoEncoders() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Encoders")
                    }
                }

                if (encoders.isEmpty()) {
                    Text(
                        text = "No H.264, HEVC, or AV1 encoders reported by MediaCodecList.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    encoders.forEachIndexed { index, encoder ->
                        if (index > 0) {
                            HorizontalDivider()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(encoder.codecName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = encoder.mimeType,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            val accelLabel = when (encoder.isHardwareAccelerated) {
                                true -> "HW"
                                false -> "SW"
                                null -> "API < 29"
                            }
                            Text(
                                text = accelLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (encoder.isHardwareAccelerated == true) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
