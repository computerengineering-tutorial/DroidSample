package com.example.droidsample.ui.ranging

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTone
import java.util.Locale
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
    modifier: Modifier = Modifier,
) {
    val state by manager.sessionState.collectAsState()

    LabScrollPage(modifier = modifier) {
        LiveTelemetryCard(latestSample = state.latestSample, historyCount = state.sampleHistory.size, sessionState = state.sessionState, isSessionActive = state.isSessionActive)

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
            },
        )

        SessionConfigurationCard(
            state = state,
            onSelectTech = manager::selectTechnology,
            onSelectRole = manager::selectRole,
            onSelectSessionType = manager::selectSessionType,
            onSelectUpdateRate = manager::selectUpdateRate,
            onToggleSensorFusion = manager::setSensorFusionEnabled,
            onToggleAoA = manager::setAngleOfArrivalNeeded,
            onSelectNotificationMode = { manager.updateDataNotificationConfig(it) },
            onUpdateUwb = { ch, slot, provisioned -> manager.updateUwbParams(channel = ch, slotDurationMs = slot, provisionedKeyEnabled = provisioned) },
            onUpdateCs = { secOne, loc, sight -> manager.updateBleCsParams(secOne, loc, sight) },
            onToggleRttPeriodic = { manager.updateRttParams(periodicHwEnabled = it) },
            onUpdateOob = { mode, sec -> manager.updateOobParams(mode, sec) },
            onInspectAndLoopback = { sendProbe ->
                manager.inspectCurrentConfigAndLoopback(sendLoopbackProbe = sendProbe)
                onShowMessage(if (sendProbe) "Sent OOB TransportHandle loopback frame" else "Inspected RangingPreference configuration")
            },
        )

        LabLogConsole(
            title = "Session Event Log",
            logs = state.eventLog,
            emptyMessage = "No session events recorded.",
        )
    }
}

/**
 * KPI telemetry card displaying live `RangingData` measurements and confidence levels.
 */
@Composable
private fun LiveTelemetryCard(
    latestSample: RangingDataSample?,
    historyCount: Int,
    sessionState: String,
    isSessionActive: Boolean,
) {
    LabMetricCard(
        title = "Live RangingData Telemetry",
        subtitle = "Samples recorded: $historyCount",
        icon = Icons.Default.Sensors,
        columns = 2,
        badge = { LabStatusBadge(sessionState, if (isSessionActive) LabTone.SUCCESS else LabTone.NEUTRAL) },
        metrics = listOf(
            LabMetric("Distance", latestSample?.distanceMeters?.let { String.format(Locale.US, "%.2f m", it) } ?: "—", Icons.Default.Radar, if (latestSample?.distanceMeters != null) LabTone.INFO else LabTone.NEUTRAL),
            LabMetric("Azimuth", latestSample?.azimuthDegrees?.let { String.format(Locale.US, "%.1f°", it) } ?: "—", tone = if (latestSample?.azimuthDegrees != null) LabTone.PRIMARY else LabTone.NEUTRAL),
            LabMetric("RSSI", latestSample?.rssiDbm?.let { "$it dBm" } ?: "—"),
            LabMetric("Samples", "$historyCount", tone = if (historyCount > 0) LabTone.SUCCESS else LabTone.NEUTRAL),
        ),
    )

    if (latestSample == null) {
        LabBanner(
            message = "Start a session with a peer device to observe live distance, angle, and RSSI updates.",
            tone = LabTone.INFO,
        )
    } else {
        LabSectionCard(title = "Measurement Details", icon = Icons.Default.Radar) {
            LabKeyValueList(
                "Technology" to latestSample.technology.label,
                "Peer UUID" to latestSample.peerUuid,
                "Distance" to (latestSample.distanceMeters?.let { String.format(Locale.US, "%.2f m (%s)", it, latestSample.distanceConfidence.label) } ?: "N/A"),
                "Azimuth" to (latestSample.azimuthDegrees?.let { String.format(Locale.US, "%.1f° (%s)", it, latestSample.azimuthConfidence.label) } ?: "N/A"),
                "Elevation" to (latestSample.elevationDegrees?.let { String.format(Locale.US, "%.1f° (%s)", it, latestSample.elevationConfidence.label) } ?: "N/A"),
                "RSSI" to (latestSample.rssiDbm?.let { "$it dBm" } ?: "N/A"),
                "Timestamp (ms)" to latestSample.timestampMillis.toString(),
                monospace = true,
                copyable = true,
            )
        }
    }
}

/**
 * Card providing session lifecycle controls (`start`, `stop`, `addPeer`, `removePeer`) and interval slider.
 */
@Composable
private fun SessionControlsCard(
    state: RangingSessionUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onReconfigureInterval: (Int) -> Unit,
    onAddPeer: () -> Unit,
    onRemovePeer: () -> Unit,
) {
    var sliderInterval by remember(state.rangingIntervalMs) { mutableFloatStateOf(state.rangingIntervalMs.toFloat()) }

    LabSectionCard(
        title = "Session Lifecycle",
        subtitle = state.sessionState,
        icon = Icons.Default.PlayArrow,
        tone = if (state.isSessionActive) LabTone.SUCCESS else LabTone.PRIMARY,
        badge = { LabStatusBadge(if (state.isSessionActive) "Active" else "Idle", if (state.isSessionActive) LabTone.SUCCESS else LabTone.NEUTRAL) },
    ) {
        LabActionRow(
            listOf(
                LabAction("Start Session", onStart, Icons.Default.PlayArrow, LabActionStyle.FILLED, !state.isSessionActive),
                LabAction("Stop & Close", onStop, Icons.Default.Stop, LabActionStyle.DESTRUCTIVE, state.isSessionActive),
                LabAction("Add Peer", onAddPeer, style = LabActionStyle.OUTLINED, enabled = state.isSessionActive),
                LabAction("Remove Peer", onRemovePeer, style = LabActionStyle.OUTLINED, enabled = state.isSessionActive),
            ),
        )
        HorizontalDivider()
        LabLabeledSlider(
            label = "Ranging Interval",
            value = sliderInterval,
            onValueChange = { sliderInterval = it },
            valueText = "${sliderInterval.roundToInt()} ms",
            valueRange = 100f..2000f,
            steps = 18,
        )
        LabQuickActions(
            "Apply Interval (reconfigureRangingInterval)" to { onReconfigureInterval(sliderInterval.roundToInt()) },
            style = LabActionStyle.OUTLINED,
        )
    }
}

/**
 * Card for configuring `RangingPreference`, `SessionConfig`, technology-specific parameters,
 * and OOB `TransportHandle` loopback inspection.
 */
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
    onInspectAndLoopback: (Boolean) -> Unit,
) {
    val editable = !state.isSessionActive

    LabCollapsibleSection(
        title = "RangingPreference & SessionConfig",
        subtitle = "${state.selectedTech.label} • ${state.selectedRole.label} • ${state.selectedSessionType.label}",
        icon = Icons.Default.Tune,
        initialExpanded = true,
    ) {
        SessionChipGroup("Technology", RangingTech.entries, state.selectedTech, editable, { it.label }, onSelectTech)
        SessionChipGroup("Device Role", RangingRole.entries, state.selectedRole, editable, { it.label }, onSelectRole)
        SessionChipGroup("Session Type (RangingConfig)", RangingSessionType.entries, state.selectedSessionType, editable, { it.label }, onSelectSessionType)

        HorizontalDivider()
        LabSwitchRow("Sensor Fusion", state.sensorFusionEnabled, onToggleSensorFusion, enabled = editable)
        LabSwitchRow("AoA Needed", state.angleOfArrivalNeeded, onToggleAoA, enabled = editable)
        SessionChipGroup("DataNotificationConfig", DataNotificationMode.entries, state.dataNotificationMode, editable, { it.label }, onSelectNotificationMode)

        if (state.selectedSessionType == RangingSessionType.RAW) {
            SessionChipGroup("Update Rate (${state.selectedTech.label})", RangingUpdateRateOption.entries, state.updateRate, editable, { it.label }, onSelectUpdateRate)
            when (state.selectedTech) {
                RangingTech.UWB -> {
                    SessionChipGroup("UwbComplexChannel", listOf(5, 9), state.uwbChannel, editable, { "Ch $it" }) {
                        onUpdateUwb(it, state.uwbSlotDurationMs, state.uwbProvisionedKeyEnabled)
                    }
                    SessionChipGroup("Slot Duration", listOf(1, 2), state.uwbSlotDurationMs, editable, { "${it}ms Slot" }) {
                        onUpdateUwb(state.uwbChannel, it, state.uwbProvisionedKeyEnabled)
                    }
                    LabSwitchRow("Provisioned Key", state.uwbProvisionedKeyEnabled, { onUpdateUwb(state.uwbChannel, state.uwbSlotDurationMs, it) }, enabled = editable)
                }
                RangingTech.BLE_CS -> {
                    LabSwitchRow(
                        title = if (state.csSecurityLevelOne) "BLE CS Security Level 1" else "BLE CS Security Level 4",
                        checked = state.csSecurityLevelOne,
                        onCheckedChange = { onUpdateCs(it, state.csLocationType, state.csSightType) },
                        enabled = editable,
                    )
                    SessionChipGroup("Location Type", CsLocationTypeOption.entries, state.csLocationType, editable, { it.label }) {
                        onUpdateCs(state.csSecurityLevelOne, it, state.csSightType)
                    }
                    SessionChipGroup("Sight Type", CsSightTypeOption.entries, state.csSightType, editable, { it.label }) {
                        onUpdateCs(state.csSecurityLevelOne, state.csLocationType, it)
                    }
                }
                RangingTech.BLE_RSSI -> {
                    LabKeyValueList("BleRssiRangingParams Peer" to state.peerBluetoothAddress, monospace = true)
                }
                RangingTech.WIFI_NAN_RTT -> {
                    LabSwitchRow("RTT Periodic HW Feature", state.rttPeriodicHwEnabled, onToggleRttPeriodic, enabled = editable)
                }
            }
        } else {
            SessionChipGroup("OobInitiatorRangingConfig Mode", OobRangingModeOption.entries, state.oobRangingMode, editable, { it.label }) {
                onUpdateOob(it, state.oobSecurityLevel)
            }
            SessionChipGroup("OOB Security Level", OobSecurityLevelOption.entries, state.oobSecurityLevel, editable, { it.label }) {
                onUpdateOob(state.oobRangingMode, it)
            }
            val oob = state.oobTransport
            LabBooleanRow(
                label = "TransportHandle Registered",
                enabled = oob.isRegistered,
                trueLabel = "Registered",
                falseLabel = "Unregistered",
            )
            LabKeyValueList(
                "TransportHandle Event" to "${oob.lastEvent} | Sent=${oob.sentPackets}, Recv=${oob.receivedPackets}",
                "Last Sent Hex" to oob.lastSentHex.ifEmpty { "None" },
                "Last Received Hex" to oob.lastReceivedHex.ifEmpty { "None" },
                monospace = true,
                copyable = true,
            )
        }

        LabQuickActions(
            "Inspect Config" to { onInspectAndLoopback(false) },
            "OOB Loopback Probe" to { onInspectAndLoopback(true) },
            style = LabActionStyle.OUTLINED,
        )

        if (state.builtConfigSummary.isNotEmpty()) {
            LabCodeBlock(text = state.builtConfigSummary, title = "Built RangingPreference")
        }
    }
}

/**
 * Compact labeled [FilterChip] selector row with explicit [enabled] support for session-locked options.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> SessionChipGroup(
    label: String,
    options: List<T>,
    selected: T,
    enabled: Boolean,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                enabled = enabled,
                label = { Text(labelProvider(option)) },
            )
        }
    }
}
