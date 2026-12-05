package com.example.droidsample.ui.graphics

import android.hardware.HardwareBuffer
import android.os.Build
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.droidsample.graphics.HardwareBufferInspector
import com.example.droidsample.graphics.HardwareBufferProbeResult
import com.example.droidsample.graphics.HardwareBufferSupportEntry

/** Predefined buffer dimension presets for probing `HardwareBuffer` support. */
private enum class BufferDimensionPreset(val label: String, val width: Int, val height: Int) {
    SMALL("64 x 64", 64, 64),
    DEFAULT("256 x 256", 256, 256),
    HD("1280 x 720", 1280, 720),
    FHD("1920 x 1080", 1920, 1080),
}

/** Tab displaying a capability matrix of `HardwareBuffer` format and usage support. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HardwareBufferMatrixTab(
    modifier: Modifier = Modifier,
) {
    var selectedPreset by remember { mutableStateOf(BufferDimensionPreset.DEFAULT) }
    var layers by remember { mutableIntStateOf(1) }
    var probeTrigger by remember { mutableIntStateOf(0) }

    val probeResult = remember(selectedPreset, layers, probeTrigger) {
        HardwareBufferInspector.probeAll(
            width = selectedPreset.width,
            height = selectedPreset.height,
            layers = layers,
        )
    }

    if (probeResult is HardwareBufferProbeResult.UnsupportedApiLevel) {
        ApiRequirementCard(
            title = "HardwareBuffer.isSupported Requires API 29+",
            description = "HardwareBuffer capability probing was introduced in Android 10 (API 29). " +
                "This device is running API ${Build.VERSION.SDK_INT}.",
            modifier = modifier.padding(16.dp),
        )
        return
    }

    val entries = (probeResult as HardwareBufferProbeResult.Supported).entries
    val supportedCount = entries.count { it.isSupported }
    val formats = entries.map { it.formatName }.distinct()
    val usages = entries.map { it.usageName }.distinct()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Probe Configuration
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "HardwareBuffer Probe Dimensions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BufferDimensionPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = selectedPreset == preset,
                                onClick = { selectedPreset = preset },
                                label = { Text(preset.label) },
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Layers:",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        listOf(1, 2, 4).forEach { count ->
                            FilterChip(
                                selected = layers == count,
                                onClick = { layers = count },
                                label = { Text("$count") },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "$supportedCount / ${entries.size} combinations supported",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Button(onClick = { probeTrigger++ }) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Re-Probe")
                        }
                    }
                }
            }
        }

        // Format x Usage Support Matrix Table
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    // Header row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        Text(
                            text = "Format \\ Usage",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(130.dp),
                        )
                        usages.forEach { usage ->
                            Text(
                                text = usage.replace('_', '\n'),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(105.dp),
                            )
                        }
                    }

                    HorizontalDivider()

                    // Data rows
                    formats.forEach { format ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            val firstEntry = entries.firstOrNull { it.formatName == format }
                            Column(modifier = Modifier.width(130.dp)) {
                                Text(
                                    text = format,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (firstEntry != null) {
                                    Text(
                                        text = "${firstEntry.width}x${firstEntry.height}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            usages.forEach { usage ->
                                val entry = entries.firstOrNull {
                                    it.formatName == format && it.usageName == usage
                                }
                                SupportCell(
                                    entry = entry,
                                    modifier = Modifier.width(105.dp),
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
        }

        // Direct HardwareBufferInspector.isSupported Custom Check
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            item {
                CustomHardwareBufferCheckCard(
                    width = selectedPreset.width,
                    height = selectedPreset.height,
                    layers = layers,
                )
            }
        }
    }
}

/** Table cell badge indicating whether a probed `HardwareBuffer` entry is supported. */
@Composable
private fun SupportCell(
    entry: HardwareBufferSupportEntry?,
    modifier: Modifier = Modifier,
) {
    val supported = entry?.isSupported == true
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (supported) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (supported) Icons.Default.CheckCircle else Icons.Default.Cancel,
                    contentDescription = if (supported) "Supported" else "Unsupported",
                    tint = if (supported) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (supported) "YES" else "NO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Card checking combined GPU sampled/color-output `HardwareBuffer` support on API 29+. */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
@Composable
private fun CustomHardwareBufferCheckCard(
    width: Int,
    height: Int,
    layers: Int,
) {
    val combinedUsage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
    val combinedSupported = remember(width, height, layers) {
        HardwareBufferInspector.isSupported(
            width = width,
            height = height,
            format = HardwareBuffer.RGBA_8888,
            layers = layers,
            usage = combinedUsage,
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Combined GPU Sampled + Color Output",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "RGBA_8888 @ ${width}x$height ($layers layers)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = if (combinedSupported) "Supported" else "Unsupported",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (combinedSupported) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
        }
    }
}
