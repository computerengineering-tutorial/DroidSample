package com.example.droidsample.ui.audiopro

import android.media.AudioAttributes
import android.media.AudioFormat
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.droidsample.audiopro.SpatialAudioController
import com.example.droidsample.audiopro.SpatializerState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/** Selectable audio channel configuration pairing a display [label] with an [AudioFormat] channel [mask]. */
private data class ChannelOption(val label: String, val mask: Int)

/** Selectable audio encoding pairing a display [label] with an [AudioFormat] [encoding] constant. */
private data class EncodingOption(val label: String, val encoding: Int)

/** Selectable audio usage pairing a display [label] with an [AudioAttributes] [usage] constant. */
private data class UsageOption(val label: String, val usage: Int)

private val SAMPLE_RATES = listOf(44_100, 48_000, 96_000)

private val CHANNEL_OPTIONS = listOf(
    ChannelOption("Stereo", AudioFormat.CHANNEL_OUT_STEREO),
    ChannelOption("5.1", AudioFormat.CHANNEL_OUT_5POINT1),
    ChannelOption("7.1", AudioFormat.CHANNEL_OUT_7POINT1_SURROUND),
    ChannelOption("5.1.2", AudioFormat.CHANNEL_OUT_5POINT1POINT2),
)

private val ENCODING_OPTIONS = listOf(
    EncodingOption("PCM 16-bit", AudioFormat.ENCODING_PCM_16BIT),
    EncodingOption("PCM Float", AudioFormat.ENCODING_PCM_FLOAT),
    EncodingOption("E-AC3-JOC", AudioFormat.ENCODING_E_AC3_JOC),
)

private val USAGE_OPTIONS = listOf(
    UsageOption("Media", AudioAttributes.USAGE_MEDIA),
    UsageOption("Game", AudioAttributes.USAGE_GAME),
)

/** Fallback tab displayed on devices below Android 12L where Spatializer is unsupported. */
@Composable
internal fun SpatializerUnsupportedTab(modifier: Modifier = Modifier) {
    LabScrollPage(modifier = modifier) {
        LabEmptyState(
            icon = Icons.Filled.SurroundSound,
            title = "Spatializer Unavailable",
            subtitle = "android.media.Spatializer requires Android 12L (API 32) or higher. Current API level: ${Build.VERSION.SDK_INT}.",
        )
    }
}

/** Tab for inspecting [SpatialAudioController] state, listener updates, and audio format spatialization probes. */
@RequiresApi(Build.VERSION_CODES.S_V2)
@Composable
internal fun SpatializerTab(
    controller: SpatialAudioController,
    spatializerState: SpatializerState,
    isListening: Boolean,
    onToggleListening: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedSampleRate by remember { mutableIntStateOf(48_000) }
    var selectedChannelIndex by remember { mutableIntStateOf(1) }
    var selectedEncodingIndex by remember { mutableIntStateOf(0) }
    var selectedUsageIndex by remember { mutableIntStateOf(0) }
    var customProbeResult by remember { mutableStateOf<Boolean?>(null) }
    val isControllerSupported = remember { SpatialAudioController.isSupported() }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Live State Listener",
                icon = Icons.Filled.SurroundSound,
                badge = { LabStatusBadge(if (isListening) "Listening" else "Idle", if (isListening) LabTone.SUCCESS else LabTone.NEUTRAL) },
            ) {
                LabSwitchRow(
                    title = "Callback Listener",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        "Spatializer + Head Tracker callbacks"
                    } else {
                        "Spatializer state callbacks (Head Tracker requires API 33+)"
                    },
                    checked = isListening,
                    enabled = isControllerSupported,
                    onCheckedChange = onToggleListening,
                )
                LabBooleanRow("Spatializer API (32+)", isControllerSupported)
                LabActionRow(
                    listOf(
                        LabAction("Refresh Spatializer Status", { controller.refreshStatus(); Unit }, Icons.Filled.Refresh, LabActionStyle.OUTLINED, isControllerSupported),
                    ),
                )
            }
        }

        when (spatializerState) {
            is SpatializerState.Unsupported -> item { LabBanner(title = "Unsupported", message = spatializerState.reason, tone = LabTone.ERROR) }
            is SpatializerState.Error -> item { LabBanner(title = "Spatializer Error", message = spatializerState.message, tone = LabTone.ERROR) }
            is SpatializerState.Ready -> {
                val status = spatializerState.status
                item {
                    LabSectionCard("Spatializer Capabilities") {
                        LabBooleanList("Available" to status.available, "Enabled" to status.enabled, trueLabel = "Yes", falseLabel = "No")
                        LabBooleanRow("Head Tracker", status.headTrackerAvailable, trueLabel = "Available", falseLabel = "Unavailable")
                        LabKeyValueRow("Immersive Level", status.immersiveLevel.label, tone = LabTone.PRIMARY)
                        LabKeyValueRow(
                            label = "Spatialized Masks (API 33+)",
                            value = status.spatializedChannelMasks.joinToString { "0x${it.toString(16)}" }.ifBlank { "None" },
                            monospace = true,
                        )
                    }
                }
                item {
                    LabCollapsibleSection(
                        title = "Probed Formats",
                        initialExpanded = true,
                        badge = { LabStatusBadge(status.compatibleFormats.size.toString(), LabTone.NEUTRAL) },
                    ) {
                        status.compatibleFormats.forEachIndexed { idx, cap ->
                            if (idx > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = DroidSpacing.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cap.label, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${cap.sampleRateHz} Hz • mask=0x${cap.channelMask.toString(16)} • enc=${cap.encoding}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                LabStatusBadge(
                                    text = if (cap.canBeSpatialized) "Spatializable" else "No",
                                    tone = if (cap.canBeSpatialized) LabTone.SUCCESS else LabTone.NEUTRAL,
                                    icon = if (cap.canBeSpatialized) Icons.Filled.CheckCircle else Icons.Filled.Close,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard("Custom Format Probe (canBeSpatialized)", icon = Icons.Filled.Tune) {
                Text("Sample Rate", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(SAMPLE_RATES, selectedSampleRate, { selectedSampleRate = it; customProbeResult = null }, { "${it / 1000.0} kHz" })

                Text("Channel Mask", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(CHANNEL_OPTIONS, CHANNEL_OPTIONS[selectedChannelIndex], { selectedChannelIndex = CHANNEL_OPTIONS.indexOf(it); customProbeResult = null }, { it.label })

                Text("Encoding", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(ENCODING_OPTIONS, ENCODING_OPTIONS[selectedEncodingIndex], { selectedEncodingIndex = ENCODING_OPTIONS.indexOf(it); customProbeResult = null }, { it.label })

                Text("AudioAttributes Usage", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(USAGE_OPTIONS, USAGE_OPTIONS[selectedUsageIndex], { selectedUsageIndex = USAGE_OPTIONS.indexOf(it); customProbeResult = null }, { it.label })

                LabActionRow(
                    listOf(
                        LabAction("Probe Format", {
                            val attrs = AudioAttributes.Builder()
                                .setUsage(USAGE_OPTIONS[selectedUsageIndex].usage)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                .build()
                            val format = AudioFormat.Builder()
                                .setSampleRate(selectedSampleRate)
                                .setChannelMask(CHANNEL_OPTIONS[selectedChannelIndex].mask)
                                .setEncoding(ENCODING_OPTIONS[selectedEncodingIndex].encoding)
                                .build()
                            customProbeResult = controller.canBeSpatialized(attrs, format)
                        }, style = LabActionStyle.FILLED),
                    ),
                )
                customProbeResult?.let { supported ->
                    LabBanner(
                        message = if (supported) "Result: Format CAN be spatialized" else "Result: Format CANNOT be spatialized on this output",
                        tone = if (supported) LabTone.SUCCESS else LabTone.ERROR,
                    )
                }
            }
        }
    }
}
