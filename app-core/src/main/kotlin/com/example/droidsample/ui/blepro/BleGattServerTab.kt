package com.example.droidsample.ui.blepro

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.blepro.BleGattServerEngine
import com.example.droidsample.blepro.BleProUuids
import com.example.droidsample.blepro.BleServerClientInfo
import com.example.droidsample.blepro.BleServerState
import com.example.droidsample.blepro.toHexString
import com.example.droidsample.blepro.toPrintableUtf8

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
@OptIn(ExperimentalLayoutApi::class)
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
                IncomingWriteUiEvent(
                    address = address,
                    valueHex = bytes.toHexString(),
                    valueUtf8 = bytes.toPrintableUtf8(),
                    timestampMillis = System.currentTimeMillis(),
                ),
            )
            if (incomingWriteEvents.size > 20) {
                incomingWriteEvents.removeAt(incomingWriteEvents.lastIndex)
            }
        }
    }

    var readValueText by rememberSaveable { mutableStateOf("DroidSample-Telemetry-v1") }
    var readValueIsHex by rememberSaveable { mutableStateOf(false) }

    var notifyPayloadText by rememberSaveable { mutableStateOf("TEMP=24.5C;BAT=98%") }
    var notifyPayloadIsHex by rememberSaveable { mutableStateOf(false) }
    var targetAddress by rememberSaveable { mutableStateOf("") }
    var connectionSnapshotText by rememberSaveable { mutableStateOf<String?>(null) }

    val isRunning = serverState is BleServerState.Running

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ServerControlCard(
                serverState = serverState,
                connectedCount = connectedClients.size,
                subscribedCount = subscribedCount,
                onStart = {
                    engine.startServer()
                        .onSuccess { onFeedback("Starting GATT Server...") }
                        .onFailure { onFeedback(it.message ?: "Failed to start GATT Server") }
                },
                onStop = {
                    engine.stopServer()
                        .onSuccess { onFeedback("GATT Server stopped") }
                        .onFailure { onFeedback(it.message ?: "Failed to stop GATT Server") }
                },
            )
        }

        item {
            ReadCharacteristicCard(
                readValueText = readValueText,
                onReadValueTextChange = { readValueText = it },
                isHex = readValueIsHex,
                onIsHexChange = { readValueIsHex = it },
                onApply = {
                    parsePayloadInput(readValueText, readValueIsHex)
                        .onSuccess { bytes ->
                            engine.updateReadCharacteristicValue(bytes)
                            onFeedback("Updated Read characteristic (${bytes.size} bytes)")
                        }
                        .onFailure { onFeedback(it.message ?: "Invalid Read payload") }
                },
            )
        }

        item {
            BroadcastNotificationCard(
                isRunning = isRunning,
                subscribedCount = subscribedCount,
                payloadText = notifyPayloadText,
                onPayloadTextChange = { notifyPayloadText = it },
                isHex = notifyPayloadIsHex,
                onIsHexChange = { notifyPayloadIsHex = it },
                onBroadcast = {
                    parsePayloadInput(notifyPayloadText, notifyPayloadIsHex)
                        .onSuccess { bytes ->
                            engine.broadcastNotification(bytes)
                                .onSuccess { sent ->
                                    onFeedback("Notification sent to $sent subscribed central(s)")
                                }
                                .onFailure { onFeedback(it.message ?: "Broadcast failed") }
                        }
                        .onFailure { onFeedback(it.message ?: "Invalid notification payload") }
                },
            )
        }

        item {
            ServerOperationsCard(
                isRunning = isRunning,
                targetAddress = targetAddress,
                onTargetAddressChange = { targetAddress = it },
                snapshotText = connectionSnapshotText,
                onConnect = {
                    engine.connectToDevice(targetAddress)
                        .onSuccess { onFeedback("Server connect initiated for $targetAddress") }
                        .onFailure { onFeedback(it.message ?: "Server connect failed") }
                },
                onCancelConnection = {
                    engine.cancelDeviceConnection(targetAddress)
                        .onSuccess { onFeedback("Cancelled server connection for $targetAddress") }
                        .onFailure { onFeedback(it.message ?: "Cancel connection failed") }
                },
                onQuerySnapshot = {
                    engine.queryServerConnectionSnapshot(targetAddress.takeIf { it.isNotBlank() })
                        .onSuccess { summary ->
                            connectionSnapshotText = summary
                            onFeedback("Snapshot: $summary")
                        }
                        .onFailure { onFeedback(it.message ?: "Snapshot query failed") }
                },
                onInspectServices = {
                    val uuids = engine.listHostedServices()
                    connectionSnapshotText = "Hosted services (${uuids.size}): ${uuids.joinToString()}"
                    onFeedback("Hosted services: ${uuids.size}")
                },
                onRemoveTelemetry = {
                    engine.removeHostedService(BleProUuids.TELEMETRY_SERVICE_UUID)
                        .onSuccess { removed -> onFeedback("removeService(Telemetry) -> $removed") }
                        .onFailure { onFeedback(it.message ?: "Remove service failed") }
                },
                onReadPhy = {
                    engine.readClientPhy(targetAddress)
                        .onSuccess { onFeedback("Requested readPhy for $targetAddress") }
                        .onFailure { onFeedback(it.message ?: "readPhy failed") }
                },
                onSetPreferredPhy = {
                    engine.setClientPreferredPhy(targetAddress)
                        .onSuccess { onFeedback("Requested 2M PHY for $targetAddress") }
                        .onFailure { onFeedback(it.message ?: "setPreferredPhy failed") }
                },
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Last Written Command",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val lastCmd = lastWrittenCommand
                    if (lastCmd == null) {
                        Text(
                            text = "No write commands received yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "UTF-8: ${lastCmd.toPrintableUtf8()}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "HEX: ${lastCmd.toHexString()}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        )
                    }

                    if (incomingWriteEvents.isNotEmpty()) {
                        Text(
                            text = "Recent Writes (${incomingWriteEvents.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        incomingWriteEvents.take(5).forEach { evt ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = evt.address,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                        Text(
                                            text = formatBleTimestamp(evt.timestampMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                    Text(
                                        text = "${evt.valueUtf8} [${evt.valueHex}]",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Connected Centrals (${connectedClients.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (connectedClients.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Text(
                        text = "No centrals connected to the local GATT server.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(connectedClients, key = { it.address }) { client ->
                ConnectedCentralCard(client = client)
            }
        }

        item {
            BleLogSection(title = "GATT Server Log", logs = logs)
        }
    }
}

/**
 * Card displaying GATT server state, connected/subscribed client counts, and start/stop controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerControlCard(
    serverState: BleServerState,
    connectedCount: Int,
    subscribedCount: Int,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Local GATT Server",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                ServerStateBadge(serverState)
            }

            Text(
                text = "Service UUID: ${BleProUuids.TELEMETRY_SERVICE_UUID}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Read: ${BleProUuids.TELEMETRY_READ_CHAR_UUID.toString().take(8)} | " +
                    "Write: ${BleProUuids.TELEMETRY_WRITE_CHAR_UUID.toString().take(8)} | " +
                    "Notify: ${BleProUuids.TELEMETRY_NOTIFY_CHAR_UUID.toString().take(8)}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text("Centrals: $connectedCount") })
                AssistChip(onClick = {}, label = { Text("Subscribed: $subscribedCount") })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onStart,
                    enabled = serverState !is BleServerState.Running && serverState !is BleServerState.Starting,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Start Server")
                }

                OutlinedButton(
                    onClick = onStop,
                    enabled = serverState is BleServerState.Running || serverState is BleServerState.Starting,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Server")
                }
            }
        }
    }
}

/**
 * Renders a status badge reflecting the current [BleServerState].
 */
@Composable
private fun ServerStateBadge(state: BleServerState) {
    val (label, containerColor, contentColor) = when (state) {
        BleServerState.Stopped -> Triple(
            "Stopped",
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )

        BleServerState.Starting -> Triple(
            "Starting...",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )

        is BleServerState.Running -> Triple(
            "Running",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )

        is BleServerState.Error -> Triple(
            "Error: ${state.message}",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )

        is BleServerState.Unsupported -> Triple(
            "Unsupported: ${state.reason}",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
    }

    Surface(color = containerColor, shape = MaterialTheme.shapes.small) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * Card for configuring and applying the characteristic value served to central read requests.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadCharacteristicCard(
    readValueText: String,
    onReadValueTextChange: (String) -> Unit,
    isHex: Boolean,
    onIsHexChange: (Boolean) -> Unit,
    onApply: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Telemetry Read Characteristic",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !isHex,
                    onClick = { onIsHexChange(false) },
                    label = { Text("UTF-8") },
                )
                FilterChip(
                    selected = isHex,
                    onClick = { onIsHexChange(true) },
                    label = { Text("Hex") },
                )
            }
            OutlinedTextField(
                value = readValueText,
                onValueChange = onReadValueTextChange,
                label = { Text(if (isHex) "Read Value (Hex)" else "Read Value (UTF-8)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
                onClick = onApply,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Update Read Value")
            }
        }
    }
}

/**
 * Card for composing a UTF-8 or hex payload and broadcasting notifications to subscribed centrals.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BroadcastNotificationCard(
    isRunning: Boolean,
    subscribedCount: Int,
    payloadText: String,
    onPayloadTextChange: (String) -> Unit,
    isHex: Boolean,
    onIsHexChange: (Boolean) -> Unit,
    onBroadcast: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Broadcast Telemetry Notification",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !isHex,
                    onClick = { onIsHexChange(false) },
                    label = { Text("UTF-8") },
                )
                FilterChip(
                    selected = isHex,
                    onClick = { onIsHexChange(true) },
                    label = { Text("Hex") },
                )
            }
            OutlinedTextField(
                value = payloadText,
                onValueChange = onPayloadTextChange,
                label = { Text(if (isHex) "Notification Payload (Hex)" else "Notification Payload (UTF-8)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = onBroadcast,
                enabled = isRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Campaign, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Broadcast to $subscribedCount Subscribed Central(s)")
            }
        }
    }
}

/**
 * Card displaying connection and subscription details for a connected BLE central client.
 */
@Composable
private fun ConnectedCentralCard(client: BleServerClientInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = client.name ?: "Unknown Central",
                    style = MaterialTheme.typography.titleSmall,
                )
                Surface(
                    color = if (client.isSubscribedToTelemetry) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = if (client.isSubscribedToTelemetry) "Subscribed" else "Not Subscribed",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = "MAC: ${client.address} | MTU: ${client.mtu}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "Connected: ${formatBleTimestamp(client.connectedAtMillis)}" +
                    (client.lastNotificationSentAtMillis?.let {
                        " | Last Notify: ${formatBleTimestamp(it)}"
                    } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Controls for server-initiated connections, connection state snapshots, hosted service inspection,
 * and API 26+ PHY negotiation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerOperationsCard(
    isRunning: Boolean,
    targetAddress: String,
    onTargetAddressChange: (String) -> Unit,
    snapshotText: String?,
    onConnect: () -> Unit,
    onCancelConnection: () -> Unit,
    onQuerySnapshot: () -> Unit,
    onInspectServices: () -> Unit,
    onRemoveTelemetry: () -> Unit,
    onReadPhy: () -> Unit,
    onSetPreferredPhy: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Server Connection & Service Controls",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
                value = targetAddress,
                onValueChange = onTargetAddressChange,
                label = { Text("Central MAC Address (e.g. AA:BB:CC:DD:EE:FF)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(onClick = onConnect, enabled = isRunning && targetAddress.isNotBlank()) {
                    Text("Connect")
                }
                OutlinedButton(onClick = onCancelConnection, enabled = isRunning && targetAddress.isNotBlank()) {
                    Text("Cancel")
                }
                OutlinedButton(onClick = onQuerySnapshot, enabled = isRunning) {
                    Text("Snapshot")
                }
                OutlinedButton(onClick = onInspectServices, enabled = isRunning) {
                    Text("Services")
                }
                OutlinedButton(onClick = onRemoveTelemetry, enabled = isRunning) {
                    Text("Remove Telemetry")
                }
                OutlinedButton(onClick = onReadPhy, enabled = isRunning && targetAddress.isNotBlank()) {
                    Text("Read PHY")
                }
                OutlinedButton(onClick = onSetPreferredPhy, enabled = isRunning && targetAddress.isNotBlank()) {
                    Text("Set 2M PHY")
                }
            }
            if (!snapshotText.isNullOrBlank()) {
                Text(
                    text = snapshotText,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}
