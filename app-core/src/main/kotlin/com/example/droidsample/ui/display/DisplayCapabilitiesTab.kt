package com.example.droidsample.ui.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.display.DisplayCapabilitiesEngine
import com.example.droidsample.display.DisplayCapabilitiesState
import com.example.droidsample.display.DisplayInfoSnapshot
import com.example.droidsample.display.HingeBounds
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive tab displaying connected displays, refresh rates, HDR capabilities,
 * supported display modes, and window bounds from [DisplayCapabilitiesEngine].
 */
@Composable
internal fun DisplayCapabilitiesTab(
    engine: DisplayCapabilitiesEngine,
    modifier: Modifier = Modifier,
) {
    var liveListenerEnabled by remember { mutableStateOf(true) }
    val observedFlow = remember(engine, liveListenerEnabled) {
        if (liveListenerEnabled) engine.observeDisplays() else null
    }
    val engineState by engine.state.collectAsState()
    val liveState by (observedFlow?.collectAsState(initial = engineState)
        ?: remember { mutableStateOf(engineState) })

    val displayState: DisplayCapabilitiesState = if (liveListenerEnabled) liveState else engineState
    var queriedWindowBounds by remember { mutableStateOf<HingeBounds?>(null) }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Display Telemetry",
                columns = 3,
                metrics = listOf(
                    LabMetric("Displays", "${displayState.displays.size}", Icons.Default.Monitor, LabTone.PRIMARY),
                    LabMetric("Listener", if (liveListenerEnabled) "Live" else "Paused", Icons.Default.Sensors, if (liveListenerEnabled) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Updated", LabFormatters.formatTimestamp(displayState.lastUpdatedTimestampMs), Icons.Default.Schedule, LabTone.INFO),
                ),
            )
        }

        item {
            LabSectionCard(title = "DisplayListener & Bounds", icon = Icons.Default.Tune) {
                LabSwitchRow(
                    title = "Live DisplayListener",
                    subtitle = "Observe display additions, removals, and mode changes",
                    checked = liveListenerEnabled,
                    onCheckedChange = { liveListenerEnabled = it },
                )
                LabKeyValueList(
                    items = listOfNotNull(
                        "State Window Bounds" to formatBounds(displayState.currentWindowBounds),
                        queriedWindowBounds?.let { "Direct Bounds Query" to formatBounds(it) },
                    ),
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Refresh", { engine.refresh() }, Icons.Default.Refresh),
                        LabAction("Query Bounds", { queriedWindowBounds = engine.getCurrentWindowBounds() }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        if (displayState.errorMessage != null) {
            item {
                LabBanner(message = displayState.errorMessage.orEmpty(), title = "Display Error", tone = LabTone.ERROR)
            }
        }

        if (displayState.displays.isEmpty() && displayState.errorMessage == null) {
            item {
                LabEmptyState(
                    icon = Icons.Default.Monitor,
                    title = "No Displays Reported",
                    subtitle = "No displays reported by DisplayManager.",
                    actionLabel = "Refresh",
                    onAction = { engine.refresh() },
                )
            }
        } else {
            items(displayState.displays, key = { it.displayId }) { snapshot ->
                DisplaySnapshotCard(snapshot = snapshot)
            }
        }
    }
}

/**
 * Card presenting metrics and expandable display modes for a single [DisplayInfoSnapshot].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplaySnapshotCard(snapshot: DisplayInfoSnapshot) {
    val hdr = snapshot.hdrCapabilities
    val rows = buildList {
        add("Resolution" to "${snapshot.widthPx} × ${snapshot.heightPx} px")
        add("Density" to "${snapshot.densityDpi} dpi (${String.format(Locale.US, "%.2fx", snapshot.density)})")
        add("Active Refresh Rate" to "${snapshot.refreshRateHz.roundToInt()} Hz")
        add("Rotation" to "${snapshot.rotationDegrees}°")
        add("HDR Support" to if (hdr.isHdrSupported) hdr.supportedFormats.joinToString(", ") { it.label } else "Not Supported")
        if (hdr.isHdrSupported) {
            add("Luminance (Min/Avg/Max)" to "${hdr.minLuminanceNits.roundToInt()} / ${hdr.maxAverageLuminanceNits.roundToInt()} / ${hdr.maxLuminanceNits.roundToInt()} nits")
        }
    }

    LabSectionCard(
        title = "${snapshot.name} (ID ${snapshot.displayId})",
        subtitle = if (snapshot.isDefaultDisplay) "Default Display" else null,
        icon = Icons.Default.Monitor,
        badge = { LabStatusBadge(snapshot.state.label, tone = if (snapshot.state.name == "ON") LabTone.SUCCESS else LabTone.NEUTRAL) },
    ) {
        LabKeyValueList(items = rows, monospace = true)
        LabBooleanRow("Wide Color Gamut", snapshot.isWideColorGamut, trueLabel = "Supported", falseLabel = "No")

        if (snapshot.supportedRefreshRates.isNotEmpty()) {
            Text("Supported Refresh Rates", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
            ) {
                snapshot.supportedRefreshRates.forEach { rate ->
                    LabStatusBadge("${rate.roundToInt()} Hz", tone = LabTone.INFO)
                }
            }
        }

        if (snapshot.supportedModes.isNotEmpty()) {
            LabCollapsibleSection(
                title = "Supported Modes (${snapshot.supportedModes.size})",
                initialExpanded = false,
            ) {
                LabKeyValueList(
                    items = snapshot.supportedModes.map { mode ->
                        "Mode #${mode.modeId}" to "${mode.physicalWidthPx} × ${mode.physicalHeightPx} @ ${String.format(Locale.US, "%.1f", mode.refreshRateHz)} Hz"
                    },
                    monospace = true,
                )
            }
        }
    }
}

/**
 * Formats [HingeBounds] coordinates and dimensions into a human-readable string.
 */
private fun formatBounds(bounds: HingeBounds?): String = bounds?.let {
    "[${it.left}, ${it.top}, ${it.right}, ${it.bottom}] (${it.widthPx} × ${it.heightPx} px)"
} ?: "Unavailable"
