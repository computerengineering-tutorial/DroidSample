package com.example.droidsample.ui.blepro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.blepro.BleGattServerEngine
import com.example.droidsample.blepro.BleProUuids
import com.example.droidsample.blepro.BleServerClientInfo
import com.example.droidsample.blepro.BleServerState
import com.example.droidsample.blepro.toHexString
import com.example.droidsample.blepro.toPrintableUtf8
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * UI representation of an incoming GATT characteristic write event from a central device.
 */
private data class IncomingWriteUiEvent(
    val address: String,
    val valueHex: String,
    val valueUtf8: String,
    val timestampMillis: Long,
)

/**
 * Interactive BLE GATT Server tab wired to [BleGattServerEngine].
 */
@Composable
fun BleGattServerTab(
    engine: BleGattServerEngine,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val serverState by engine.serverState.collectAsStateWithLifecycle()
    val connectedClients by engine.connectedClients.collectAsStateWithLifecycle()
    val subscribedCount by engine.subscribedDeviceCount.collectAsStateWithLifecycle()
    val lastWrittenCommand by engine.lastWrittenCommand.collectAsStateWithLifecycle()
    val logs by engine.logs.collectAsStateWithLifecycle()

    val incomingWriteEvents = remember { mutableStateListOf<IncomingWriteUiEvent>() }
    LaunchedEffect(engine) {
        engine.incomingWrites.collect { (address, bytes) ->
            incomingWriteEvents.add(
                0,
                IncomingWriteUiEvent(address, bytes.toHexString(), bytes.toPrintableUtf8(), System.currentTimeMillis()),
            )
            if (incomingWriteEvents.size > 20) incomingWriteEvents.removeAt(incomingWriteEvents.lastIndex)
        }
    }

    var readValueText by rememberSaveable { mutableStateOf("DroidSample-Telemetry-v1") }
    var readValueIsHex by rememberSaveable { mutableStateOf(false) }
    var notifyPayloadText by rememberSaveable { mutableStateOf("TEMP=24.5C;BAT=98%") }
    var notifyPayloadIsHex by rememberSaveable { mutableStateOf(false) }
    var targetAddress by rememberSaveable { mutableStateOf("") }
    var connectionSnapshotText by rememberSaveable { mutableStateOf<String?>(null) }

    val isRunning = serverState is BleServerState.Running
    val isStarting = serverState is BleServerState.Starting
    val (statusLabel, statusTone) = serverStateStatus(serverState)

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Local GATT Server",
                icon = Icons.Filled.Dns,
                badge = { LabStatusBadge(text = statusLabel, tone = statusTone) },
                metrics = listOf(
                    LabMetric("Centrals", "${connectedClients.size}", tone = if (connectedClients.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Subscribed", "$subscribedCount", tone = if (subscribedCount > 0) LabTone.INFO else LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabSectionCard(title = "Server Controls & Service UUIDs") {
                LabKeyValueList(
                    "Service" to BleProUuids.TELEMETRY_SERVICE_UUID.toString(),
                    "Read / Write / Notify" to "${BleProUuids.TELEMETRY_READ_CHAR_UUID.toString().take(8)} / " +
                        "${BleProUuids.TELEMETRY_WRITE_CHAR_UUID.toString().take(8)} / " +
                        BleProUuids.TELEMETRY_NOTIFY_CHAR_UUID.toString().take(8),
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Start Server", {
                            engine.startServer()
                                .onSuccess { onFeedback("Starting GATT Server...") }
                                .onFailure { onFeedback(it.message ?: "Failed to start GATT Server") }
                        }, Icons.Filled.PlayArrow, LabActionStyle.FILLED, enabled = !isRunning && !isStarting),
                        LabAction("Stop Server", {
                            engine.stopServer()
                                .onSuccess { onFeedback("GATT Server stopped") }
                                .onFailure { onFeedback(it.message ?: "Failed to stop GATT Server") }
                        }, Icons.Filled.Stop, LabActionStyle.OUTLINED, enabled = isRunning || isStarting),
                    ),
                )
            }
        }

        item {
            PayloadEditorCard(
                title = "Telemetry Read Characteristic",
                value = readValueText,
                onValueChange = { readValueText = it },
                isHex = readValueIsHex,
                onIsHexChange = { readValueIsHex = it },
                fieldLabel = if (readValueIsHex) "Read Value (Hex)" else "Read Value (UTF-8)",
            ) {
                OutlinedButton(
                    onClick = {
                        parsePayloadInput(readValueText, readValueIsHex)
                            .onSuccess { bytes ->
                                engine.updateReadCharacteristicValue(bytes)
                                onFeedback("Updated Read characteristic (${bytes.size} bytes)")
                            }
                            .onFailure { onFeedback(it.message ?: "Invalid Read payload") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Update Read Value") }
            }
        }

        item {
            PayloadEditorCard(
                title = "Broadcast Telemetry Notification",
                value = notifyPayloadText,
                onValueChange = { notifyPayloadText = it },
                isHex = notifyPayloadIsHex,
                onIsHexChange = { notifyPayloadIsHex = it },
                fieldLabel = if (notifyPayloadIsHex) "Notification Payload (Hex)" else "Notification Payload (UTF-8)",
            ) {
                Button(
                    onClick = {
                        parsePayloadInput(notifyPayloadText, notifyPayloadIsHex)
                            .onSuccess { bytes ->
                                engine.broadcastNotification(bytes)
                                    .onSuccess { sent -> onFeedback("Notification sent to $sent subscribed central(s)") }
                                    .onFailure { onFeedback(it.message ?: "Broadcast failed") }
                            }
                            .onFailure { onFeedback(it.message ?: "Invalid notification payload") }
                    },
                    enabled = isRunning,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Campaign, contentDescription = null)
                    Text(" Broadcast to $subscribedCount Subscribed Central(s)")
                }
            }
        }

        item {
            LabCollapsibleSection(title = "Server Connection & Service Controls", initialExpanded = false) {
                LabTextField(
                    value = targetAddress,
                    onValueChange = { targetAddress = it },
                    label = "Central MAC Address (e.g. AA:BB:CC:DD:EE:FF)",
                    monospace = true,
                )
                val hasTarget = isRunning && targetAddress.isNotBlank()
                LabActionRow(
                    listOf(
                        LabAction("Connect", {
                            engine.connectToDevice(targetAddress)
                                .onSuccess { onFeedback("Server connect initiated for $targetAddress") }
                                .onFailure { onFeedback(it.message ?: "Server connect failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = hasTarget),
                        LabAction("Cancel", {
                            engine.cancelDeviceConnection(targetAddress)
                                .onSuccess { onFeedback("Cancelled server connection for $targetAddress") }
                                .onFailure { onFeedback(it.message ?: "Cancel connection failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = hasTarget),
                        LabAction("Snapshot", {
                            engine.queryServerConnectionSnapshot(targetAddress.takeIf { it.isNotBlank() })
                                .onSuccess { summary ->
                                    connectionSnapshotText = summary
                                    onFeedback("Snapshot: $summary")
                                }
                                .onFailure { onFeedback(it.message ?: "Snapshot query failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = isRunning),
                        LabAction("Services", {
                            val uuids = engine.listHostedServices()
                            connectionSnapshotText = "Hosted services (${uuids.size}): ${uuids.joinToString()}"
                            onFeedback("Hosted services: ${uuids.size}")
                        }, style = LabActionStyle.OUTLINED, enabled = isRunning),
                        LabAction("Remove Telemetry", {
                            engine.removeHostedService(BleProUuids.TELEMETRY_SERVICE_UUID)
                                .onSuccess { removed -> onFeedback("removeService(Telemetry) -> $removed") }
                                .onFailure { onFeedback(it.message ?: "Remove service failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = isRunning),
                        LabAction("Read PHY", {
                            engine.readClientPhy(targetAddress)
                                .onSuccess { onFeedback("Requested readPhy for $targetAddress") }
                                .onFailure { onFeedback(it.message ?: "readPhy failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = hasTarget),
                        LabAction("Set 2M PHY", {
                            engine.setClientPreferredPhy(targetAddress)
                                .onSuccess { onFeedback("Requested 2M PHY for $targetAddress") }
                                .onFailure { onFeedback(it.message ?: "setPreferredPhy failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = hasTarget),
                    ),
                )
                connectionSnapshotText?.takeIf { it.isNotBlank() }?.let { snapshot ->
                    LabCodeBlock(text = snapshot, title = "Connection / Service Snapshot")
                }
            }
        }

        item {
            LabSectionCard(
                title = "Last Written Command",
                badge = if (incomingWriteEvents.isNotEmpty()) {
                    { LabStatusBadge("${incomingWriteEvents.size} writes", LabTone.INFO) }
                } else null,
            ) {
                val lastCmd = lastWrittenCommand
                if (lastCmd == null) {
                    Text(
                        text = "No write commands received yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LabKeyValueList(
                        "UTF-8" to lastCmd.toPrintableUtf8(),
                        "HEX" to lastCmd.toHexString(),
                        monospace = true,
                        copyable = true,
                    )
                }
                incomingWriteEvents.take(5).forEach { evt ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.4f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(DroidSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "${evt.address} · ${LabFormatters.formatTimestamp(evt.timestampMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text("${evt.valueUtf8} [${evt.valueHex}]", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (connectedClients.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.AutoMirrored.Filled.BluetoothSearching,
                    title = "Connected Centrals (0)",
                    subtitle = "No centrals connected to the local GATT server.",
                )
            }
        } else {
            items(connectedClients, key = { it.address }) { client ->
                ConnectedCentralCard(client = client)
            }
        }

        item { BleLogSection(title = "GATT Server Log", logs = logs) }
    }
}

/**
 * Reusable UTF-8 / Hex payload editor section card with a custom action slot.
 */
@Composable
private fun PayloadEditorCard(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    isHex: Boolean,
    onIsHexChange: (Boolean) -> Unit,
    fieldLabel: String,
    actionButton: @Composable () -> Unit,
) {
    LabSectionCard(title = title) {
        LabChipSelector(
            options = listOf(false, true),
            selected = isHex,
            onSelect = onIsHexChange,
            labelProvider = { if (it) "Hex" else "UTF-8" },
        )
        LabTextField(value = value, onValueChange = onValueChange, label = fieldLabel, monospace = isHex)
        actionButton()
    }
}

/**
 * Card displaying connection and subscription details for a connected BLE central client.
 */
@Composable
private fun ConnectedCentralCard(client: BleServerClientInfo) {
    LabSectionCard(
        title = client.name ?: "Unknown Central",
        badge = {
            LabStatusBadge(
                text = if (client.isSubscribedToTelemetry) "Subscribed" else "Not Subscribed",
                tone = if (client.isSubscribedToTelemetry) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        LabKeyValueList(
            buildList {
                add("MAC" to client.address)
                add("MTU" to "${client.mtu}")
                add("Connected" to LabFormatters.formatTimestamp(client.connectedAtMillis))
                client.lastNotificationSentAtMillis?.let {
                    add("Last Notify" to LabFormatters.formatTimestamp(it))
                }
            },
            monospace = true,
        )
    }
}

/**
 * Maps [BleServerState] to a human-readable badge label and semantic [LabTone].
 */
private fun serverStateStatus(state: BleServerState): Pair<String, LabTone> = when (state) {
    BleServerState.Stopped -> "Stopped" to LabTone.NEUTRAL
    BleServerState.Starting -> "Starting..." to LabTone.WARNING
    is BleServerState.Running -> "Running" to LabTone.SUCCESS
    is BleServerState.Error -> "Error: ${state.message}" to LabTone.ERROR
    is BleServerState.Unsupported -> "Unsupported: ${state.reason}" to LabTone.ERROR
}
