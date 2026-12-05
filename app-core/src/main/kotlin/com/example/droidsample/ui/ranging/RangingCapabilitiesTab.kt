package com.example.droidsample.ui.ranging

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.ranging.CsCapabilityInfo
import com.example.droidsample.ranging.RangingCapabilitiesSnapshot
import com.example.droidsample.ranging.RangingLabManager
import com.example.droidsample.ranging.RangingTech
import com.example.droidsample.ranging.RttCapabilityInfo
import com.example.droidsample.ranging.TechAvailability
import com.example.droidsample.ranging.UwbCapabilityInfo

/**
 * Displays Android 16 `RangingCapabilities` availability for `UWB`, `BLE_CS`, `BLE_RSSI`,
 * and `WIFI_NAN_RTT`, plus hardware-specific capability details and a refresh trigger.
 */
@Composable
fun RangingCapabilitiesTab(
    manager: RangingLabManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot by manager.capabilitiesState.collectAsState()

    LaunchedEffect(manager) {
        manager.refreshCapabilities()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CapabilitiesStatusCard(
                snapshot = snapshot,
                onRefresh = {
                    manager.refreshCapabilities()
                    onShowMessage("Refreshed ranging capabilities")
                },
                onUnregister = {
                    manager.unregisterCapabilities()
                    onShowMessage("Unregistered capabilities callback")
                }
            )
        }

        item {
            TechnologyAvailabilityCard(availability = snapshot.availability)
        }

        item {
            UwbDetailsCard(uwb = snapshot.uwb)
        }

        item {
            CsAndRttDetailsCard(cs = snapshot.cs, rtt = snapshot.rtt)
        }
    }
}

/**
 * Displays the current `RangingManager` availability status and refresh/unregister controls.
 */
@Composable
private fun CapabilitiesStatusCard(
    snapshot: RangingCapabilitiesSnapshot,
    onRefresh: () -> Unit,
    onUnregister: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (snapshot.isApi36Supported) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (snapshot.isApi36Supported) {
                    "RangingManager (API 36+)"
                } else {
                    "Compatibility Mode (API < 36)"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = snapshot.statusMessage,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRefresh) {
                    Text("Refresh Capabilities")
                }
                if (snapshot.isApi36Supported) {
                    OutlinedButton(onClick = onUnregister) {
                        Text("Unregister")
                    }
                }
            }
        }
    }
}

/**
 * Displays per-technology availability chips for all [RangingTech] entries.
 */
@Composable
private fun TechnologyAvailabilityCard(
    availability: Map<RangingTech, TechAvailability>
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Technology Availability",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            RangingTech.entries.forEachIndexed { index, tech ->
                val state = availability[tech] ?: TechAvailability.UNKNOWN
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = tech.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = tech.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AvailabilityChip(state = state)
                }
                if (index < RangingTech.entries.lastIndex) {
                    HorizontalDivider()
                }
            }
        }
    }
}

/**
 * Renders a color-coded status chip for a [TechAvailability] value.
 */
@Composable
private fun AvailabilityChip(state: TechAvailability) {
    val containerColor = when (state) {
        TechAvailability.ENABLED -> MaterialTheme.colorScheme.primaryContainer
        TechAvailability.NOT_SUPPORTED -> MaterialTheme.colorScheme.surfaceVariant
        TechAvailability.DISABLED_USER,
        TechAvailability.DISABLED_REGULATORY,
        TechAvailability.DISABLED_USER_RESTRICTIONS -> MaterialTheme.colorScheme.errorContainer
        TechAvailability.UNKNOWN -> MaterialTheme.colorScheme.surfaceVariant
    }
    AssistChip(
        onClick = {},
        label = { Text(state.label) },
        colors = AssistChipDefaults.assistChipColors(containerColor = containerColor)
    )
}

/**
 * Displays detailed `UwbRangingCapabilities` fields including channels, config IDs, and feature badges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UwbDetailsCard(uwb: UwbCapabilityInfo?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "UwbRangingCapabilities",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (uwb == null) {
                Text(
                    text = "No UWB capability details reported.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Supported channels: ${uwb.supportedChannels.ifEmpty { listOf("None") }.joinToString(", ")}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (uwb.supportedConfigIds.isNotEmpty()) {
                    Text(
                        text = "Config IDs: ${uwb.supportedConfigIds.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (uwb.supportedPreambleIndexes.isNotEmpty()) {
                    Text(
                        text = "Preamble indexes: ${uwb.supportedPreambleIndexes.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (uwb.supportedSlotDurations.isNotEmpty()) {
                    Text(
                        text = "Slot durations (ms): ${uwb.supportedSlotDurations.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                uwb.minimumRangingIntervalMs?.let { minMs ->
                    Text(
                        text = "Min ranging interval: ${minMs} ms",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CapabilityBadge("Distance", uwb.isDistanceSupported)
                    CapabilityBadge("Azimuth AoA", uwb.isAzimuthSupported)
                    CapabilityBadge("Elevation AoA", uwb.isElevationSupported)
                    CapabilityBadge("Interval Reconfigure", uwb.isRangingIntervalReconfigureSupported)
                    CapabilityBadge("Background Ranging", uwb.isBackgroundRangingSupported)
                }
            }
        }
    }
}

/**
 * Displays BLE Channel Sounding (`BleCsRangingCapabilities`) and Wi-Fi NAN RTT (`RttRangingCapabilities`) details.
 */
@Composable
private fun CsAndRttDetailsCard(
    cs: CsCapabilityInfo?,
    rtt: RttCapabilityInfo?
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "BLE CS & Wi-Fi NAN RTT Capabilities",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (cs == null) {
                    "BleCsRangingCapabilities: Unavailable"
                } else {
                    "BleCsRangingCapabilities security levels: ${cs.supportedSecurityLevels.joinToString().ifEmpty { "None" }}"
                },
                style = MaterialTheme.typography.bodyMedium
            )
            HorizontalDivider()
            Text(
                text = if (rtt == null) {
                    "RttRangingCapabilities: Unavailable"
                } else {
                    "RttRangingCapabilities periodic ranging HW: ${if (rtt.hasPeriodicRangingHardwareFeature) "Supported" else "Not Supported"}"
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/**
 * Renders a Yes/No capability badge chip.
 */
@Composable
private fun CapabilityBadge(label: String, supported: Boolean) {
    AssistChip(
        onClick = {},
        label = { Text("$label: ${if (supported) "Yes" else "No"}") },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = if (supported) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    )
}
