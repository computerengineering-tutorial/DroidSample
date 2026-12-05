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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.ranging.RangingDataSample
import com.example.droidsample.ranging.RangingLabManager
import com.example.droidsample.ranging.RangingRole
import com.example.droidsample.ranging.RangingSessionType
import com.example.droidsample.ranging.RangingSessionUiState
import com.example.droidsample.ranging.RangingTech
import kotlin.math.roundToInt

/**
 * Interactive Ranging Session Lab tab for configuring technology, role, session type,
 * lifecycle actions (`start`, `stop`, `reconfigureRangingInterval`, add/remove peer),
 * and viewing live `RangingData` telemetry.
 */
@Composable
fun RangingSessionTab(
    manager: RangingLabManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by manager.sessionState.collectAsState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SessionConfigurationCard(
                state = state,
                onSelectTech = manager::selectTechnology,
                onSelectRole = manager::selectRole,
                onSelectSessionType = manager::selectSessionType
            )
        }

        item {
            SessionControlsCard(
                state = state,
                onStart = {
                    manager.startSession()
                    onShowMessage("Requested RangingSession start")
                },
                onStop = {
                    manager.stopSession()
                    onShowMessage("Stopped RangingSession")
                },
                onReconfigureInterval = { intervalMs ->
                    manager.reconfigureInterval(intervalMs)
                    onShowMessage("Reconfigured interval: ${intervalMs}ms")
                },
                onAddPeer = {
                    manager.addPeerDevice()
                    onShowMessage("Requested addDeviceToRangingSession")
                },
                onRemovePeer = {
                    manager.removePeerDevice()
                    onShowMessage("Requested removeDeviceFromRangingSession")
                }
            )
        }

        item {
            LiveTelemetryCard(
                latestSample = state.latestSample,
                historyCount = state.sampleHistory.size
            )
        }

        item {
            EventLogCard(events = state.eventLog)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionConfigurationCard(
    state: RangingSessionUiState,
    onSelectTech: (RangingTech) -> Unit,
    onSelectRole: (RangingRole) -> Unit,
    onSelectSessionType: (RangingSessionType) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "RangingPreference Configuration",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Text("Technology", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                RangingTech.entries.forEach { tech ->
                    FilterChip(
                        selected = state.selectedTech == tech,
                        onClick = { onSelectTech(tech) },
                        enabled = !state.isSessionActive,
                        label = { Text(tech.label) }
                    )
                }
            }

            Text("Device Role", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RangingRole.entries.forEach { role ->
                    FilterChip(
                        selected = state.selectedRole == role,
                        onClick = { onSelectRole(role) },
                        enabled = !state.isSessionActive,
                        label = { Text(role.label) }
                    )
                }
            }

            Text("Session Type (RangingConfig)", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RangingSessionType.entries.forEach { sessionType ->
                    FilterChip(
                        selected = state.selectedSessionType == sessionType,
                        onClick = { onSelectSessionType(sessionType) },
                        enabled = !state.isSessionActive,
                        label = { Text(sessionType.label) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionControlsCard(
    state: RangingSessionUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onReconfigureInterval: (Int) -> Unit,
    onAddPeer: () -> Unit,
    onRemovePeer: () -> Unit
) {
    var sliderInterval by remember(state.rangingIntervalMs) {
        mutableFloatStateOf(state.rangingIntervalMs.toFloat())
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (state.isSessionActive) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Session Lifecycle — ${state.sessionState}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStart,
                    enabled = !state.isSessionActive
                ) {
                    Text("Start Session")
                }
                OutlinedButton(
                    onClick = onStop,
                    enabled = state.isSessionActive
                ) {
                    Text("Stop & Close")
                }
                OutlinedButton(
                    onClick = onAddPeer,
                    enabled = state.isSessionActive
                ) {
                    Text("Add Peer")
                }
                OutlinedButton(
                    onClick = onRemovePeer,
                    enabled = state.isSessionActive
                ) {
                    Text("Remove Peer")
                }
            }

            HorizontalDivider()

            Text(
                text = "Ranging Interval: ${sliderInterval.roundToInt()} ms",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Slider(
                value = sliderInterval,
                onValueChange = { sliderInterval = it },
                valueRange = 100f..2000f,
                steps = 18
            )
            OutlinedButton(
                onClick = { onReconfigureInterval(sliderInterval.roundToInt()) }
            ) {
                Text("Apply Interval (reconfigureRangingInterval)")
            }
        }
    }
}

@Composable
private fun LiveTelemetryCard(
    latestSample: RangingDataSample?,
    historyCount: Int
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Live RangingData Telemetry (samples: $historyCount)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            if (latestSample == null) {
                Text(
                    text = "No RangingData measurements received yet. Start a session with a peer device to observe live distance, angle, and RSSI updates.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                TelemetryRow("Technology", latestSample.technology.label)
                TelemetryRow("Peer UUID", latestSample.peerUuid)
                TelemetryRow(
                    "Distance",
                    latestSample.distanceMeters?.let { String.format("%.2f m", it) } ?: "N/A"
                )
                TelemetryRow(
                    "Azimuth",
                    latestSample.azimuthDegrees?.let { String.format("%.1f°", it) } ?: "N/A"
                )
                TelemetryRow(
                    "Elevation",
                    latestSample.elevationDegrees?.let { String.format("%.1f°", it) } ?: "N/A"
                )
                TelemetryRow(
                    "RSSI",
                    latestSample.rssiDbm?.let { "$it dBm" } ?: "N/A"
                )
                TelemetryRow("Timestamp (ms)", latestSample.timestampMillis.toString())
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun EventLogCard(events: List<String>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Session Event Log",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (events.isEmpty()) {
                Text(
                    text = "No session events recorded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                events.forEach { entry ->
                    Text(
                        text = "• $entry",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}
