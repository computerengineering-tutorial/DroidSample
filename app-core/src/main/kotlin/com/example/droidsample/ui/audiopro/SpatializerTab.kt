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
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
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
                badge = {
                    LabStatusBadge(
                        text = if (isListening) "Listening" else "Idle",
                        tone = if (isListening) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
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

                LabBooleanRow(
                    label = "Spatializer API (32+)",
                    enabled = isControllerSupported,
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Refresh Spatializer Status",
                            icon = Icons.Filled.Refresh,
                            style = LabActionStyle.OUTLINED,
                            enabled = isControllerSupported,
                            onClick = { controller.refreshStatus() },
                        ),
                    ),
                )
            }
        }

        when (spatializerState) {
            is SpatializerState.Unsupported -> {
                item {
                    LabBanner(
                        title = "Unsupported",
                        message = spatializerState.reason,
                        tone = LabTone.ERROR,
                    )
                }
            }

            is SpatializerState.Error -> {
                item {
                    LabBanner(
                        title = "Spatializer Error",
                        message = spatializerState.message,
                        tone = LabTone.ERROR,
                    )
                }
            }

            is SpatializerState.Ready -> {
                val status = spatializerState.status

                item {
                    LabSectionCard(title = "Spatializer Capabilities") {
                        LabBooleanRow(
                            label = "Available",
                            enabled = status.available,
                            trueLabel = "Yes",
                            falseLabel = "No",
                        )
                        LabBooleanRow(
                            label = "Enabled",
                            enabled = status.enabled,
                            trueLabel = "Yes",
                            falseLabel = "No",
                        )
                        LabBooleanRow(
                            label = "Head Tracker",
                            enabled = status.headTrackerAvailable,
                            trueLabel = "Available",
                            falseLabel = "Unavailable",
                        )
                        LabKeyValueRow(
                            label = "Immersive Level",
                            value = status.immersiveLevel.label,
                            tone = LabTone.PRIMARY,
                        )
                    }
                }

                item {
                    LabSectionCard(
                        title = "Probed Formats",
                        badge = {
                            LabStatusBadge(
                                text = status.compatibleFormats.size.toString(),
                                tone = LabTone.NEUTRAL,
                            )
                        },
                    ) {
                        status.compatibleFormats.forEachIndexed { idx, cap ->
                            if (idx > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = DroidSpacing.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cap.label, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${cap.sampleRateHz} Hz",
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
            LabSectionCard(
                title = "Custom Format Probe (canBeSpatialized)",
                icon = Icons.Filled.Tune,
            ) {
                Text("Sample Rate", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(
                    options = SAMPLE_RATES,
                    selected = selectedSampleRate,
                    onSelect = { rate ->
                        selectedSampleRate = rate
                        customProbeResult = null
                    },
                    labelProvider = { "${it / 1000.0} kHz" },
                )

                Text("Channel Mask", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(
                    options = CHANNEL_OPTIONS,
                    selected = CHANNEL_OPTIONS[selectedChannelIndex],
                    onSelect = { option ->
                        selectedChannelIndex = CHANNEL_OPTIONS.indexOf(option)
                        customProbeResult = null
                    },
                    labelProvider = { it.label },
                )

                Text("Encoding", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(
                    options = ENCODING_OPTIONS,
                    selected = ENCODING_OPTIONS[selectedEncodingIndex],
                    onSelect = { option ->
                        selectedEncodingIndex = ENCODING_OPTIONS.indexOf(option)
                        customProbeResult = null
                    },
                    labelProvider = { it.label },
                )

                Text("AudioAttributes Usage", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(
                    options = USAGE_OPTIONS,
                    selected = USAGE_OPTIONS[selectedUsageIndex],
                    onSelect = { option ->
                        selectedUsageIndex = USAGE_OPTIONS.indexOf(option)
                        customProbeResult = null
                    },
                    labelProvider = { it.label },
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Probe Format",
                            style = LabActionStyle.FILLED,
                            onClick = {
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
                            },
                        ),
                    ),
                )

                customProbeResult?.let { supported ->
                    LabBanner(
                        message = if (supported) {
                            "Result: Format CAN be spatialized"
                        } else {
                            "Result: Format CANNOT be spatialized on this output"
                        },
                        tone = if (supported) LabTone.SUCCESS else LabTone.ERROR,
                    )
                }
            }
        }
    }
}
