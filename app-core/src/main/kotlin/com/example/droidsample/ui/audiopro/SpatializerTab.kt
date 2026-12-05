package com.example.droidsample.ui.audiopro

import android.media.AudioAttributes
import android.media.AudioFormat
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.audiopro.SpatialAudioController
import com.example.droidsample.audiopro.SpatializerState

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
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Spatializer Unavailable",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = "android.media.Spatializer requires Android 12L (API 32) or higher. Current API level: ${Build.VERSION.SDK_INT}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** Tab for inspecting [SpatialAudioController] state, listener updates, and audio format spatialization probes. */
@RequiresApi(Build.VERSION_CODES.S_V2)
@OptIn(ExperimentalLayoutApi::class)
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Listener & Refresh Controls
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.SurroundSound, contentDescription = null)
                        Column {
                            Text(
                                text = "Live State Listener",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    "Spatializer + Head Tracker callbacks"
                                } else {
                                    "Spatializer state callbacks (Head Tracker requires API 33+)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = isListening,
                        enabled = isControllerSupported,
                        onCheckedChange = onToggleListening,
                    )
                }

                StatusRow(
                    label = "Spatializer API (32+)",
                    value = if (isControllerSupported) "Supported" else "Unsupported",
                    positive = isControllerSupported,
                )

                OutlinedButton(
                    onClick = { controller.refreshStatus() },
                    enabled = isControllerSupported,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh Spatializer Status")
                }
            }
        }

        when (spatializerState) {
            is SpatializerState.Unsupported -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Text(
                        text = spatializerState.reason,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            is SpatializerState.Error -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Text(
                        text = spatializerState.message,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            is SpatializerState.Ready -> {
                val status = spatializerState.status

                // Capabilities Summary
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Spatializer Capabilities",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        StatusRow("Available", if (status.available) "Yes" else "No", status.available)
                        StatusRow("Enabled", if (status.enabled) "Yes" else "No", status.enabled)
                        StatusRow(
                            "Head Tracker",
                            if (status.headTrackerAvailable) "Available" else "Unavailable",
                            status.headTrackerAvailable,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Immersive Level", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = status.immersiveLevel.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                // Compatible Formats List
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Probed Formats",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        status.compatibleFormats.forEachIndexed { idx, cap ->
                            if (idx > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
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
                                AssistChip(
                                    onClick = {},
                                    label = {
                                        Text(if (cap.canBeSpatialized) "Spatializable" else "No")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (cap.canBeSpatialized) {
                                                Icons.Filled.CheckCircle
                                            } else {
                                                Icons.Filled.Close
                                            },
                                            contentDescription = null,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Custom Format Probe Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Custom Format Probe (canBeSpatialized)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                Text("Sample Rate", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SAMPLE_RATES.forEach { rate ->
                        FilterChip(
                            selected = selectedSampleRate == rate,
                            onClick = {
                                selectedSampleRate = rate
                                customProbeResult = null
                            },
                            label = { Text("${rate / 1000.0} kHz") },
                        )
                    }
                }

                Text("Channel Mask", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CHANNEL_OPTIONS.forEachIndexed { idx, option ->
                        FilterChip(
                            selected = selectedChannelIndex == idx,
                            onClick = {
                                selectedChannelIndex = idx
                                customProbeResult = null
                            },
                            label = { Text(option.label) },
                        )
                    }
                }

                Text("Encoding", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ENCODING_OPTIONS.forEachIndexed { idx, option ->
                        FilterChip(
                            selected = selectedEncodingIndex == idx,
                            onClick = {
                                selectedEncodingIndex = idx
                                customProbeResult = null
                            },
                            label = { Text(option.label) },
                        )
                    }
                }

                Text("AudioAttributes Usage", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    USAGE_OPTIONS.forEachIndexed { idx, option ->
                        FilterChip(
                            selected = selectedUsageIndex == idx,
                            onClick = {
                                selectedUsageIndex = idx
                                customProbeResult = null
                            },
                            label = { Text(option.label) },
                        )
                    }
                }

                Button(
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
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Probe Format")
                }

                customProbeResult?.let { supported ->
                    Text(
                        text = if (supported) {
                            "Result: Format CAN be spatialized"
                        } else {
                            "Result: Format CANNOT be spatialized on this output"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (supported) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }
        }
    }
}

/** Row displaying a [label] and highlighted status [value]. */
@Composable
private fun StatusRow(
    label: String,
    value: String,
    positive: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (positive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}
