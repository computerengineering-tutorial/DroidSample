package com.example.droidsample.ui.graphics

import android.hardware.HardwareBuffer
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.droidsample.graphics.HardwareBufferAllocationReport
import com.example.droidsample.graphics.HardwareBufferInspector
import com.example.droidsample.graphics.HardwareBufferProbeResult
import com.example.droidsample.graphics.HardwareBufferSupportEntry
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Predefined buffer dimension presets for probing `HardwareBuffer` support.
 *
 * @property label Human-readable resolution label.
 * @property width Buffer width in pixels.
 * @property height Buffer height in pixels.
 */
private enum class BufferDimensionPreset(val label: String, val width: Int, val height: Int) {
    /** 64x64 small tile buffer. */
    SMALL("64 x 64", 64, 64),

    /** 256x256 medium texture buffer. */
    DEFAULT("256 x 256", 256, 256),

    /** 1280x720 HD frame buffer. */
    HD("1280 x 720", 1280, 720),

    /** 1920x1080 Full HD frame buffer. */
    FHD("1920 x 1080", 1920, 1080),
}

/** Tab displaying a capability matrix of `HardwareBuffer` format and usage support. */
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
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(DroidSpacing.lg),
        ) {
            LabBanner(
                title = "HardwareBuffer.isSupported Requires API 29+",
                message = "HardwareBuffer capability probing was introduced in Android 10 (API 29). " +
                    "This device is running API ${Build.VERSION.SDK_INT}.",
                tone = LabTone.WARNING,
                icon = Icons.Default.WarningAmber,
            )
        }
        return
    }

    val entries = (probeResult as HardwareBufferProbeResult.Supported).entries
    val supportedCount = entries.count { it.isSupported }
    val formats = entries.map { it.formatName }.distinct()
    val usages = entries.map { it.usageName }.distinct()

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "HardwareBuffer Probe Dimensions",
                badge = {
                    LabStatusBadge(
                        text = "$supportedCount / ${entries.size} supported",
                        tone = LabTone.PRIMARY,
                    )
                },
            ) {
                LabChipSelector(
                    options = BufferDimensionPreset.entries,
                    selected = selectedPreset,
                    onSelect = { selectedPreset = it },
                    labelProvider = { it.label },
                )

                Text(
                    text = "Layers",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
                LabChipSelector(
                    options = listOf(1, 2, 4),
                    selected = layers,
                    onSelect = { layers = it },
                    labelProvider = { "$it" },
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Re-Probe",
                            icon = Icons.Default.Refresh,
                            onClick = { probeTrigger++ },
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "Format × Usage Support Matrix") {
                Column(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = DroidSpacing.sm),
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

                    formats.forEach { format ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = DroidSpacing.sm),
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            item {
                CustomHardwareBufferCheckCard(
                    width = selectedPreset.width,
                    height = selectedPreset.height,
                    layers = layers,
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "Format Codes & Usage Bitmasks",
                subtitle = "Raw HardwareBuffer formatCode and usageFlags values",
                initialExpanded = false,
            ) {
                entries.distinctBy { it.formatName }.forEach { entry ->
                    LabKeyValueRow(
                        label = entry.formatName,
                        value = "formatCode=${entry.formatCode} (0x${Integer.toHexString(entry.formatCode)})",
                        monospace = true,
                    )
                }
                HorizontalDivider()
                entries.distinctBy { it.usageName }.forEach { entry ->
                    LabKeyValueRow(
                        label = entry.usageName,
                        value = "usageFlags=0x${java.lang.Long.toHexString(entry.usageFlags)}",
                        monospace = true,
                    )
                }
            }
        }

        item {
            var allocReport by remember { mutableStateOf<HardwareBufferAllocationReport?>(null) }
            LabSectionCard(
                title = "HardwareBuffer Allocation Lifecycle (API 26+)",
                subtitle = "Creates an RGBA_8888 buffer, reads layers/usage, closes, and checks isClosed",
            ) {
                LabQuickActions(
                    "Probe Allocation & Close" to {
                        allocReport = HardwareBufferInspector.probeAllocationLifecycle(
                            width = selectedPreset.width.coerceAtMost(256),
                            height = selectedPreset.height.coerceAtMost(256),
                        )
                    },
                    style = LabActionStyle.TONAL,
                )
                allocReport?.let { rep ->
                    LabBooleanList(
                        "Created Successfully" to rep.createdSuccessfully,
                        "Closed After close()" to rep.isClosedAfterClose,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                    LabKeyValueList(
                        "Dimensions" to "${rep.width}x${rep.height}",
                        "Format" to rep.format.toString(),
                        "Layers" to rep.layers.toString(),
                        "Usage" to "0x${java.lang.Long.toHexString(rep.usage)}",
                        monospace = true,
                    )
                }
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
        LabStatusBadge(
            text = if (supported) "YES" else "NO",
            tone = if (supported) LabTone.SUCCESS else LabTone.ERROR,
            icon = if (supported) Icons.Default.CheckCircle else Icons.Default.Cancel,
        )
    }
}

/** Card checking combined GPU sampled/color-output `HardwareBuffer` support on API 29+. */
@RequiresApi(Build.VERSION_CODES.Q)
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

    LabSectionCard(
        title = "Combined GPU Sampled + Color Output",
        subtitle = "RGBA_8888 @ ${width}x$height ($layers layers)",
    ) {
        LabBooleanRow(
            label = "Hardware Support",
            enabled = combinedSupported,
        )
    }
}
