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
import com.example.droidsample.ranging.CsLocationTypeOption
import com.example.droidsample.ranging.CsSightTypeOption
import com.example.droidsample.ranging.DataNotificationMode
import com.example.droidsample.ranging.OobRangingModeOption
import com.example.droidsample.ranging.OobSecurityLevelOption
import com.example.droidsample.ranging.RangingDataSample
import com.example.droidsample.ranging.RangingLabManager
import com.example.droidsample.ranging.RangingRole
import com.example.droidsample.ranging.RangingSessionType
import com.example.droidsample.ranging.RangingSessionUiState
import com.example.droidsample.ranging.RangingTech
import com.example.droidsample.ranging.RangingUpdateRateOption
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
                onSelectSessionType = manager::selectSessionType,
                onSelectUpdateRate = manager::selectUpdateRate,
                onToggleSensorFusion = manager::setSensorFusionEnabled,
                onToggleAoA = manager::setAngleOfArrivalNeeded,
                onSelectNotificationMode = { manager.updateDataNotificationConfig(it) },
                onUpdateUwb = { ch, slot, provisioned ->
                    manager.updateUwbParams(
                        channel = ch,
                        slotDurationMs = slot,
                        provisionedKeyEnabled = provisioned
                    )
                },
                onUpdateCs = { secOne, loc, sight ->
                    manager.updateBleCsParams(
                        securityLevelOne = secOne,
                        locationType = loc,
                        sightType = sight
                    )
                },
                onToggleRttPeriodic = { manager.updateRttParams(periodicHwEnabled = it) },
                onUpdateOob = { mode, sec ->
                    manager.updateOobParams(mode = mode, securityLevel = sec)
                },
                onInspectAndLoopback = { sendProbe ->
                    manager.inspectCurrentConfigAndLoopback(sendLoopbackProbe = sendProbe)
                    onShowMessage(
                        if (sendProbe) "Sent OOB TransportHandle loopback frame"
                        else "Inspected RangingPreference configuration"
                    )
                }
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

/**
 * Card for configuring `RangingPreference`, `SessionConfig`, technology-specific parameters,
 * and OOB `TransportHandle` loopback inspection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionConfigurationCard(
    state: RangingSessionUiState,
    onSelectTech: (RangingTech) -> Unit,
    onSelectRole: (RangingRole) -> Unit,
    onSelectSessionType: (RangingSessionType) -> Unit,
    onSelectUpdateRate: (RangingUpdateRateOption) -> Unit,
    onToggleSensorFusion: (Boolean) -> Unit,
    onToggleAoA: (Boolean) -> Unit,
    onSelectNotificationMode: (DataNotificationMode) -> Unit,
    onUpdateUwb: (Int, Int, Boolean) -> Unit,
    onUpdateCs: (Boolean, CsLocationTypeOption, CsSightTypeOption) -> Unit,
    onToggleRttPeriodic: (Boolean) -> Unit,
    onUpdateOob: (OobRangingModeOption, OobSecurityLevelOption) -> Unit,
    onInspectAndLoopback: (Boolean) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "RangingPreference & SessionConfig",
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

            HorizontalDivider()
            Text("SessionConfig (SensorFusion & DataNotificationConfig)", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = state.sensorFusionEnabled,
                    onClick = { onToggleSensorFusion(!state.sensorFusionEnabled) },
                    enabled = !state.isSessionActive,
                    label = { Text("Sensor Fusion") }
                )
                FilterChip(
                    selected = state.angleOfArrivalNeeded,
                    onClick = { onToggleAoA(!state.angleOfArrivalNeeded) },
                    enabled = !state.isSessionActive,
                    label = { Text("AoA Needed") }
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DataNotificationMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.dataNotificationMode == mode,
                        onClick = { onSelectNotificationMode(mode) },
                        enabled = !state.isSessionActive,
                        label = { Text(mode.label) }
                    )
                }
            }

            if (state.selectedSessionType == RangingSessionType.RAW) {
                Text("Update Rate (${state.selectedTech.label})", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RangingUpdateRateOption.entries.forEach { rate ->
                        FilterChip(
                            selected = state.updateRate == rate,
                            onClick = { onSelectUpdateRate(rate) },
                            enabled = !state.isSessionActive,
                            label = { Text(rate.label) }
                        )
                    }
                }
                when (state.selectedTech) {
                    RangingTech.UWB -> {
                        Text("UwbRangingParams & UwbComplexChannel", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(5, 9).forEach { ch ->
                                FilterChip(
                                    selected = state.uwbChannel == ch,
                                    onClick = { onUpdateUwb(ch, state.uwbSlotDurationMs, state.uwbProvisionedKeyEnabled) },
                                    enabled = !state.isSessionActive,
                                    label = { Text("Ch $ch") }
                                )
                            }
                            listOf(1, 2).forEach { slot ->
                                FilterChip(
                                    selected = state.uwbSlotDurationMs == slot,
                                    onClick = { onUpdateUwb(state.uwbChannel, slot, state.uwbProvisionedKeyEnabled) },
                                    enabled = !state.isSessionActive,
                                    label = { Text("${slot}ms Slot") }
                                )
                            }
                            FilterChip(
                                selected = state.uwbProvisionedKeyEnabled,
                                onClick = { onUpdateUwb(state.uwbChannel, state.uwbSlotDurationMs, !state.uwbProvisionedKeyEnabled) },
                                enabled = !state.isSessionActive,
                                label = { Text("Provisioned Key") }
                            )
                        }
                    }
                    RangingTech.BLE_CS -> {
                        Text("BleCsRangingParams", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = state.csSecurityLevelOne,
                                onClick = { onUpdateCs(!state.csSecurityLevelOne, state.csLocationType, state.csSightType) },
                                enabled = !state.isSessionActive,
                                label = { Text(if (state.csSecurityLevelOne) "Sec L1" else "Sec L4") }
                            )
                            CsLocationTypeOption.entries.forEach { loc ->
                                FilterChip(
                                    selected = state.csLocationType == loc,
                                    onClick = { onUpdateCs(state.csSecurityLevelOne, loc, state.csSightType) },
                                    enabled = !state.isSessionActive,
                                    label = { Text(loc.label) }
                                )
                            }
                            CsSightTypeOption.entries.forEach { sight ->
                                FilterChip(
                                    selected = state.csSightType == sight,
                                    onClick = { onUpdateCs(state.csSecurityLevelOne, state.csLocationType, sight) },
                                    enabled = !state.isSessionActive,
                                    label = { Text(sight.label) }
                                )
                            }
                        }
                    }
                    RangingTech.BLE_RSSI -> {
                        Text(
                            text = "BleRssiRangingParams peer: ${state.peerBluetoothAddress}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    RangingTech.WIFI_NAN_RTT -> {
                        FilterChip(
                            selected = state.rttPeriodicHwEnabled,
                            onClick = { onToggleRttPeriodic(!state.rttPeriodicHwEnabled) },
                            enabled = !state.isSessionActive,
                            label = { Text("RTT Periodic HW Feature") }
                        )
                    }
                }
            } else {
                Text("OobInitiatorRangingConfig & TransportHandle", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OobRangingModeOption.entries.forEach { mode ->
                        FilterChip(
                            selected = state.oobRangingMode == mode,
                            onClick = { onUpdateOob(mode, state.oobSecurityLevel) },
                            enabled = !state.isSessionActive,
                            label = { Text(mode.label) }
                        )
                    }
                    OobSecurityLevelOption.entries.forEach { sec ->
                        FilterChip(
                            selected = state.oobSecurityLevel == sec,
                            onClick = { onUpdateOob(state.oobRangingMode, sec) },
                            enabled = !state.isSessionActive,
                            label = { Text(sec.label) }
                        )
                    }
                }
                Text(
                    text = "TransportHandle: ${state.oobTransport.lastEvent} | Sent=${state.oobTransport.sentPackets}, Recv=${state.oobTransport.receivedPackets}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(onClick = { onInspectAndLoopback(false) }) {
                    Text("Inspect Config")
                }
                OutlinedButton(onClick = { onInspectAndLoopback(true) }) {
                    Text("OOB Loopback Probe")
                }
            }
            if (state.builtConfigSummary.isNotEmpty()) {
                Text(
                    text = state.builtConfigSummary,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Card providing session lifecycle controls (`start`, `stop`, `addPeer`, `removePeer`) and interval slider.
 */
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

/**
 * Card displaying live `RangingData` and `RangingMeasurement` telemetry (value + confidence).
 */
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
                    latestSample.distanceMeters?.let {
                        String.format("%.2f m (%s)", it, latestSample.distanceConfidence.label)
                    } ?: "N/A"
                )
                TelemetryRow(
                    "Azimuth",
                    latestSample.azimuthDegrees?.let {
                        String.format("%.1f° (%s)", it, latestSample.azimuthConfidence.label)
                    } ?: "N/A"
                )
                TelemetryRow(
                    "Elevation",
                    latestSample.elevationDegrees?.let {
                        String.format("%.1f° (%s)", it, latestSample.elevationConfidence.label)
                    } ?: "N/A"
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

/**
 * Renders a single key-value row in the live ranging telemetry card.
 */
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

/**
 * Card displaying the chronological log of ranging session lifecycle events.
 */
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
