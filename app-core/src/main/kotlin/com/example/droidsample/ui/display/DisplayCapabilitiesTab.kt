package com.example.droidsample.ui.display

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.display.DisplayCapabilitiesEngine
import com.example.droidsample.display.DisplayCapabilitiesState
import com.example.droidsample.display.DisplayInfoSnapshot
import com.example.droidsample.display.HingeBounds
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive tab displaying connected displays, refresh rates, HDR capabilities,
 * supported display modes, and window bounds from [DisplayCapabilitiesEngine].
 */
@Composable
internal fun DisplayCapabilitiesTab(
    engine: DisplayCapabilitiesEngine,
    modifier: Modifier = Modifier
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Controls & Summary Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Live DisplayListener",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Observe display additions, removals, and mode changes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = liveListenerEnabled,
                        onCheckedChange = { liveListenerEnabled = it }
                    )
                }

                HorizontalDivider()

                MetricRow("Connected Displays", displayState.displays.size.toString())
                MetricRow(
                    "Last Updated",
                    formatTimestamp(displayState.lastUpdatedTimestampMs)
                )
                MetricRow(
                    "State Window Bounds",
                    formatBounds(displayState.currentWindowBounds)
                )
                if (queriedWindowBounds != null) {
                    MetricRow(
                        "Direct Bounds Query",
                        formatBounds(queriedWindowBounds)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { engine.refresh() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("Refresh")
                    }
                    OutlinedButton(
                        onClick = { queriedWindowBounds = engine.getCurrentWindowBounds() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Query Bounds")
                    }
                }
            }
        }

        if (displayState.errorMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = displayState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        if (displayState.displays.isEmpty() && displayState.errorMessage == null) {
            InfoBanner("No displays reported by DisplayManager.")
        } else {
            displayState.displays.forEach { snapshot ->
                DisplaySnapshotCard(snapshot = snapshot)
            }
        }
    }
}

/**
 * Card presenting metrics and expandable display modes for a single [DisplayInfoSnapshot].
 */
@Composable
private fun DisplaySnapshotCard(snapshot: DisplayInfoSnapshot) {
    var modesExpanded by remember(snapshot.displayId) { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${snapshot.name} (ID ${snapshot.displayId})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (snapshot.isDefaultDisplay) {
                        Text(
                            text = "Default Display",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                StatusBadge(
                    text = snapshot.state.label,
                    highlighted = snapshot.state.name == "ON"
                )
            }

            HorizontalDivider()

            MetricRow("Resolution", "${snapshot.widthPx} × ${snapshot.heightPx} px")
            MetricRow(
                "Density",
                "${snapshot.densityDpi} dpi (${String.format("%.2fx", snapshot.density)})"
            )
            MetricRow("Active Refresh Rate", "${snapshot.refreshRateHz.roundToInt()} Hz")
            MetricRow("Rotation", "${snapshot.rotationDegrees}°")
            MetricRow("Wide Color Gamut", if (snapshot.isWideColorGamut) "Supported" else "No")

            // Refresh Rates
            if (snapshot.supportedRefreshRates.isNotEmpty()) {
                Text(
                    text = "Supported Refresh Rates",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    snapshot.supportedRefreshRates.forEach { rate ->
                        AssistChip(
                            onClick = {},
                            label = { Text("${rate.roundToInt()} Hz") }
                        )
                    }
                }
            }

            // HDR Capabilities
            HorizontalDivider()
            Text(
                text = "HDR Capabilities",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val hdr = snapshot.hdrCapabilities
            MetricRow(
                "HDR Support",
                if (hdr.isHdrSupported) {
                    hdr.supportedFormats.joinToString(", ") { it.label }
                } else {
                    "Not Supported"
                }
            )
            if (hdr.isHdrSupported) {
                MetricRow(
                    "Luminance (Min / Avg / Max)",
                    "${hdr.minLuminanceNits.roundToInt()} / " +
                        "${hdr.maxAverageLuminanceNits.roundToInt()} / " +
                        "${hdr.maxLuminanceNits.roundToInt()} nits"
                )
            }

            // Supported Display Modes
            if (snapshot.supportedModes.isNotEmpty()) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Supported Modes (${snapshot.supportedModes.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { modesExpanded = !modesExpanded }) {
                        Text(if (modesExpanded) "Hide" else "Show")
                    }
                }
                if (modesExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        snapshot.supportedModes.forEach { mode ->
                            MetricRow(
                                "Mode #${mode.modeId}",
                                "${mode.physicalWidthPx} × ${mode.physicalHeightPx} @ " +
                                    "${String.format("%.1f", mode.refreshRateHz)} Hz"
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Formats [HingeBounds] coordinates and dimensions into a human-readable string.
 */
private fun formatBounds(bounds: HingeBounds?): String {
    return bounds?.let {
        "[${it.left}, ${it.top}, ${it.right}, ${it.bottom}] (${it.widthPx} × ${it.heightPx} px)"
    } ?: "Unavailable"
}

/**
 * Formats an epoch millisecond timestamp as `HH:mm:ss`, or `"Never"` if non-positive.
 */
private fun formatTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Never"
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return formatter.format(Date(timestampMs))
}
