package com.example.droidsample.ui.media3lab

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import com.example.droidsample.media3lab.Media3TransformerEngine
import com.example.droidsample.media3lab.TranscodeProgress
import com.example.droidsample.media3lab.TranscodeRequest
import com.example.droidsample.media3lab.VideoEncoderCapability
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Target output video MIME type preset for transcoding. */
private data class VideoMimePreset(val label: String, val mimeType: String)

private val VIDEO_MIME_PRESETS = listOf(
    VideoMimePreset("H.264 (AVC)", MimeTypes.VIDEO_H264),
    VideoMimePreset("H.265 (HEVC)", MimeTypes.VIDEO_H265),
    VideoMimePreset("AV1", MimeTypes.VIDEO_AV1),
)

private val TARGET_HEIGHT_PRESETS: List<Pair<String, Int?>> = listOf(
    "Original" to null, "1080p" to 1080, "720p" to 720, "480p" to 480, "360p" to 360,
)

/** Tab UI for configuring and running Media3 Transformer transcoding jobs via [Media3TransformerEngine]. */
@OptIn(UnstableApi::class)
@Composable
internal fun TransformerTab(
    engine: Media3TransformerEngine,
    defaultCacheDir: String,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var inputUri by rememberSaveable { mutableStateOf("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4") }
    var outputPath by rememberSaveable { mutableStateOf("$defaultCacheDir/media3_transcode_output.mp4") }
    var trimStartMsInput by rememberSaveable { mutableStateOf("0") }
    var trimEndMsInput by rememberSaveable { mutableStateOf("5000") }
    var selectedMimeType by rememberSaveable { mutableStateOf(MimeTypes.VIDEO_H264) }
    var selectedTargetHeight by rememberSaveable { mutableStateOf<Int?>(720) }
    var removeAudio by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableStateOf<TranscodeProgress>(TranscodeProgress.Idle) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var encoders by remember { mutableStateOf<List<VideoEncoderCapability>>(engine.querySupportedVideoEncoders()) }

    DisposableEffect(Unit) { onDispose { activeJob?.cancel(); activeJob = null } }
    val isRunning = progress is TranscodeProgress.Preparing || progress is TranscodeProgress.Running

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard("Media3 Transformer Job", icon = Icons.Default.Movie) {
                LabTextField(inputUri, { inputUri = it }, "Input URI / File Path", enabled = !isRunning, monospace = true)
                LabTextField(outputPath, { outputPath = it }, "Output File Path", enabled = !isRunning, monospace = true)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(trimStartMsInput, { trimStartMsInput = it.filter(Char::isDigit) }, "Trim Start (ms)", Modifier.weight(1f), keyboardType = KeyboardType.Number, enabled = !isRunning)
                    LabTextField(trimEndMsInput, { trimEndMsInput = it.filter(Char::isDigit) }, "Trim End (ms, optional)", Modifier.weight(1f), keyboardType = KeyboardType.Number, enabled = !isRunning)
                }
                Text("Target Video Codec", style = MaterialTheme.typography.labelLarge)
                LabChipSelector(
                    options = VIDEO_MIME_PRESETS,
                    selected = VIDEO_MIME_PRESETS.firstOrNull { it.mimeType == selectedMimeType } ?: VIDEO_MIME_PRESETS.first(),
                    onSelect = { if (!isRunning) selectedMimeType = it.mimeType },
                    labelProvider = { it.label },
                    scrollable = true,
                )
                Text("Target Height", style = MaterialTheme.typography.labelLarge)
                LabChipSelector(
                    options = TARGET_HEIGHT_PRESETS,
                    selected = TARGET_HEIGHT_PRESETS.firstOrNull { it.second == selectedTargetHeight } ?: TARGET_HEIGHT_PRESETS.first(),
                    onSelect = { if (!isRunning) selectedTargetHeight = it.second },
                    labelProvider = { it.first },
                    scrollable = true,
                )
                LabSwitchRow("Remove Audio Track", removeAudio, { removeAudio = it }, enabled = !isRunning)
                LabActionRow(
                    listOf(
                        LabAction("Start Transcode", {
                            val request = TranscodeRequest(
                                inputUri = inputUri.trim(),
                                outputPath = outputPath.trim(),
                                trimStartMs = trimStartMsInput.toLongOrNull() ?: 0L,
                                trimEndMs = trimEndMsInput.toLongOrNull(),
                                targetVideoMimeType = selectedMimeType,
                                targetHeight = selectedTargetHeight,
                                removeAudio = removeAudio,
                            )
                            activeJob?.cancel()
                            activeJob = scope.launch { engine.transcode(request).collect { progress = it } }
                        }, Icons.Default.PlayArrow, LabActionStyle.FILLED, !isRunning && inputUri.isNotBlank() && outputPath.isNotBlank()),
                        LabAction("Cancel", { activeJob?.cancel(); activeJob = null; progress = TranscodeProgress.Cancelled }, Icons.Default.Stop, LabActionStyle.OUTLINED, isRunning),
                    ),
                )
            }
        }

        item {
            val statusBadge = when (val current = progress) {
                TranscodeProgress.Idle -> "IDLE" to LabTone.NEUTRAL
                TranscodeProgress.Preparing -> "PREPARING" to LabTone.INFO
                is TranscodeProgress.Running -> "${current.progressPercent}%" to LabTone.PRIMARY
                is TranscodeProgress.Completed -> "COMPLETED" to LabTone.SUCCESS
                TranscodeProgress.Cancelled -> "CANCELLED" to LabTone.WARNING
                is TranscodeProgress.Failed -> "FAILED" to LabTone.ERROR
            }
            LabSectionCard("Transcode Progress", tone = statusBadge.second, badge = { LabStatusBadge(statusBadge.first, statusBadge.second) }) {
                when (val current = progress) {
                    TranscodeProgress.Idle -> Text("Idle — configure parameters and tap Start Transcode.", style = MaterialTheme.typography.bodyMedium)
                    TranscodeProgress.Preparing -> {
                        Text("Preparing pipeline…", style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    is TranscodeProgress.Running -> {
                        Text("Transcoding: ${current.progressPercent}%", style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(progress = { current.progressPercent / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    is TranscodeProgress.Completed -> {
                        LabBanner(message = "Transcoding completed successfully.", tone = LabTone.SUCCESS)
                        LabKeyValueRow("Output", current.outputPath, monospace = true, copyable = true)
                        LabKeyValueList("Duration" to LabFormatters.formatDurationMs(current.durationMs), "File Size" to LabFormatters.formatBytes(current.fileSizeBytes))
                    }
                    TranscodeProgress.Cancelled -> LabBanner(message = "Transcode cancelled.", tone = LabTone.WARNING)
                    is TranscodeProgress.Failed -> LabBanner(title = "Transcode Failed", message = "Failed${current.errorCode?.let { " (code $it)" } ?: ""}: ${current.message}", tone = LabTone.ERROR)
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "Supported Video Encoders",
                icon = Icons.Default.VideoSettings,
                initialExpanded = true,
                badge = { LabStatusBadge(encoders.size.toString(), LabTone.NEUTRAL) },
            ) {
                LabQuickActions("Refresh Encoders" to { encoders = engine.querySupportedVideoEncoders(); Unit }, style = LabActionStyle.OUTLINED)
                if (encoders.isEmpty()) {
                    LabEmptyState(Icons.Default.VideoSettings, "No Video Encoders Reported", "No H.264, HEVC, or AV1 encoders reported by MediaCodecList.")
                } else {
                    encoders.forEachIndexed { index, encoder ->
                        if (index > 0) HorizontalDivider()
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = DroidSpacing.xs), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(encoder.codecName, style = MaterialTheme.typography.bodyMedium)
                                Text(encoder.mimeType, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(DroidSpacing.sm))
                            val accelLabel = when (encoder.isHardwareAccelerated) {
                                true -> "HW"
                                false -> "SW"
                                null -> "API < 29"
                            }
                            LabStatusBadge(accelLabel, if (encoder.isHardwareAccelerated == true) LabTone.SUCCESS else LabTone.NEUTRAL)
                        }
                    }
                }
            }
        }
    }
}
