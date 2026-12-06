package com.example.droidsample.ui.blepro

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGattCharacteristic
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.blepro.BleConnectionState
import com.example.droidsample.blepro.BleGattCharacteristicNode
import com.example.droidsample.blepro.BleGattClientEngine
import com.example.droidsample.blepro.BleGattServiceNode
import com.example.droidsample.blepro.BleNotificationEvent
import com.example.droidsample.blepro.BlePhy
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Interactive BLE GATT Client tab wired to [BleGattClientEngine].
 */
@Composable
fun BleGattClientTab(
    engine: BleGattClientEngine,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val connectionState by engine.connectionState.collectAsStateWithLifecycle()
    val services by engine.services.collectAsStateWithLifecycle()
    val logs by engine.logs.collectAsStateWithLifecycle()
    val isReliableWriteActive by engine.isReliableWriteActive.collectAsStateWithLifecycle()

    val recentNotifications = remember { mutableStateListOf<BleNotificationEvent>() }
    LaunchedEffect(engine) {
        engine.incomingNotifications.collect { event ->
            recentNotifications.add(0, event)
            if (recentNotifications.size > 25) {
                recentNotifications.removeAt(recentNotifications.lastIndex)
            }
        }
    }

    val scope = rememberCoroutineScope()
    var macAddress by rememberSaveable { mutableStateOf("00:11:22:33:44:55") }
    var autoConnect by rememberSaveable { mutableStateOf(false) }
    var mtuSliderValue by rememberSaveable { mutableFloatStateOf(247f) }
    var selectedTxPhy by rememberSaveable { mutableStateOf(BlePhy.LE_2M) }
    var selectedRxPhy by rememberSaveable { mutableStateOf(BlePhy.LE_2M) }
    var codedPhyOption by rememberSaveable { mutableIntStateOf(0) }
    var writeTarget by remember { mutableStateOf<BleGattCharacteristicNode?>(null) }

    val isConnectedOrReady = connectionState is BleConnectionState.Connected ||
        connectionState is BleConnectionState.Ready

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ConnectionControlCard(
                connectionState = connectionState,
                macAddress = macAddress,
                onMacAddressChange = { macAddress = it },
                autoConnect = autoConnect,
                onAutoConnectChange = { autoConnect = it },
                isConnectedOrReady = isConnectedOrReady,
                onConnect = {
                    scope.launch {
                        val result = engine.connect(macAddress.trim(), autoConnect = autoConnect)
                        result.onFailure { onFeedback(it.message ?: "Connection failed") }
                            .onSuccess { onFeedback("Connected to ${macAddress.trim()}") }
                    }
                },
                onDisconnect = {
                    scope.launch {
                        engine.disconnect()
                            .onFailure { onFeedback(it.message ?: "Disconnect failed") }
                            .onSuccess { onFeedback("Disconnected") }
                    }
                },
                onDiscoverServices = {
                    scope.launch {
                        engine.discoverServices()
                            .onFailure { onFeedback(it.message ?: "Service discovery failed") }
                            .onSuccess { discovered ->
                                onFeedback("Discovered ${discovered.size} service(s)")
                            }
                    }
                },
            )
        }

        item {
            LinkMetricsAndPhyCard(
                connectionState = connectionState,
                isConnectedOrReady = isConnectedOrReady,
                mtuSliderValue = mtuSliderValue,
                onMtuSliderChange = { mtuSliderValue = it },
                selectedTxPhy = selectedTxPhy,
                onSelectTxPhy = { selectedTxPhy = it },
                selectedRxPhy = selectedRxPhy,
                onSelectRxPhy = { selectedRxPhy = it },
                codedPhyOption = codedPhyOption,
                onSelectCodedPhyOption = { codedPhyOption = it },
                onRequestMtu = {
                    val requested = mtuSliderValue.roundToInt()
                    scope.launch {
                        engine.requestMtu(requested)
                            .onSuccess { negotiated -> onFeedback("MTU negotiated: $negotiated") }
                            .onFailure { onFeedback(it.message ?: "MTU request failed") }
                    }
                },
                onReadRssi = {
                    scope.launch {
                        engine.readRemoteRssi()
                            .onSuccess { rssi -> onFeedback("RSSI: $rssi dBm") }
                            .onFailure { onFeedback(it.message ?: "Read RSSI failed") }
                    }
                },
                onSetPreferredPhy = {
                    scope.launch {
                        val option = if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                            (selectedTxPhy == BlePhy.LE_CODED || selectedRxPhy == BlePhy.LE_CODED)
                        ) {
                            codedPhyOption
                        } else {
                            0
                        }
                        engine.setPreferredPhy(selectedTxPhy, selectedRxPhy, option)
                            .onSuccess { (tx, rx) ->
                                onFeedback("PHY updated: TX=${tx.label}, RX=${rx.label}")
                            }
                            .onFailure { onFeedback(it.message ?: "PHY update failed") }
                    }
                },
            )
        }

        item {
            ReliableWriteCard(
                isConnectedOrReady = isConnectedOrReady,
                isReliableWriteActive = isReliableWriteActive,
                onBegin = {
                    engine.beginReliableWrite()
                        .onSuccess { onFeedback("Reliable write begun") }
                        .onFailure { onFeedback(it.message ?: "Begin reliable write failed") }
                },
                onExecute = {
                    scope.launch {
                        engine.executeReliableWrite()
                            .onSuccess { onFeedback("Reliable write executed") }
                            .onFailure { onFeedback(it.message ?: "Execute reliable write failed") }
                    }
                },
                onAbort = {
                    engine.abortReliableWrite()
                        .onSuccess { onFeedback("Reliable write aborted") }
                        .onFailure { onFeedback(it.message ?: "Abort reliable write failed") }
                },
            )
        }

        item {
            Text(
                text = "GATT Services (${services.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (services.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Text(
                        text = if (isConnectedOrReady) {
                            "No services discovered yet. Tap \"Discover Services\"."
                        } else {
                            "Connect to a BLE peripheral and discover services to inspect characteristics."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(services, key = { it.uuid }) { service ->
                GattServiceCard(
                    service = service,
                    onRead = { char ->
                        scope.launch {
                            engine.readCharacteristic(
                                UUID.fromString(char.serviceUuid),
                                UUID.fromString(char.uuid),
                            ).onSuccess { bytes ->
                                onFeedback("Read ${bytes.size} byte(s) from ${char.uuid.take(8)}")
                            }.onFailure {
                                onFeedback(it.message ?: "Read failed")
                            }
                        }
                    },
                    onDecode = { char ->
                        engine.decodeCharacteristic(
                            UUID.fromString(char.serviceUuid),
                            UUID.fromString(char.uuid),
                        ).onSuccess { decoded ->
                            onFeedback("Decoded ${char.uuid.take(8)}: ${decoded.entries.joinToString { "${it.key}=${it.value}" }}")
                        }.onFailure {
                            onFeedback(it.message ?: "Decode failed")
                        }
                    },
                    onWriteClick = { char -> writeTarget = char },
                    onToggleNotify = { char, enable ->
                        scope.launch {
                            engine.setCharacteristicNotification(
                                UUID.fromString(char.serviceUuid),
                                UUID.fromString(char.uuid),
                                enable,
                            ).onSuccess {
                                onFeedback(
                                    if (enable) "Subscribed to ${char.uuid.take(8)}"
                                    else "Unsubscribed from ${char.uuid.take(8)}",
                                )
                            }.onFailure {
                                onFeedback(it.message ?: "Notification toggle failed")
                            }
                        }
                    },
                    onReadDescriptor = { char, descUuid ->
                        scope.launch {
                            engine.readDescriptor(
                                UUID.fromString(char.serviceUuid),
                                UUID.fromString(char.uuid),
                                UUID.fromString(descUuid),
                            ).onSuccess { bytes ->
                                onFeedback("Read descriptor ${descUuid.take(8)} (${bytes.size} B)")
                            }.onFailure {
                                onFeedback(it.message ?: "Descriptor read failed")
                            }
                        }
                    },
                    onWriteDescriptor = { char, descUuid ->
                        scope.launch {
                            engine.writeDescriptor(
                                UUID.fromString(char.serviceUuid),
                                UUID.fromString(char.uuid),
                                UUID.fromString(descUuid),
                                byteArrayOf(0x01, 0x00),
                            ).onSuccess {
                                onFeedback("Wrote descriptor ${descUuid.take(8)}")
                            }.onFailure {
                                onFeedback(it.message ?: "Descriptor write failed")
                            }
                        }
                    },
                )
            }
        }

        if (recentNotifications.isNotEmpty()) {
            item {
                NotificationsFeedCard(notifications = recentNotifications)
            }
        }

        item {
            BleLogSection(title = "GATT Client Log", logs = logs)
        }
    }

    writeTarget?.let { target ->
        WriteCharacteristicDialog(
            characteristic = target,
            onDismiss = { writeTarget = null },
            onSend = { payload, writeType ->
                writeTarget = null
                scope.launch {
                    engine.writeCharacteristic(
                        serviceUuid = UUID.fromString(target.serviceUuid),
                        characteristicUuid = UUID.fromString(target.uuid),
                        value = payload,
                        writeType = writeType,
                    ).onSuccess {
                        onFeedback("Wrote ${payload.size} byte(s) to ${target.uuid.take(8)}")
                    }.onFailure {
                        onFeedback(it.message ?: "Write failed")
                    }
                }
            },
        )
    }
}

/**
 * Card for configuring target MAC address, auto-connect, GATT connection, and service discovery.
 */
@Composable
private fun ConnectionControlCard(
    connectionState: BleConnectionState,
    macAddress: String,
    onMacAddressChange: (String) -> Unit,
    autoConnect: Boolean,
    onAutoConnectChange: (Boolean) -> Unit,
    isConnectedOrReady: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onDiscoverServices: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "GATT Connection",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                ConnectionStateBadge(connectionState)
            }

            OutlinedTextField(
                value = macAddress,
                onValueChange = onMacAddressChange,
                label = { Text("Peripheral MAC Address") },
                placeholder = { Text("00:11:22:33:44:55") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Connect", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Reconnect automatically when peripheral is in range",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = autoConnect, onCheckedChange = onAutoConnectChange)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onConnect,
                    enabled = connectionState !is BleConnectionState.Connecting,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.BluetoothConnected, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Connect")
                }

                OutlinedButton(
                    onClick = onDisconnect,
                    enabled = isConnectedOrReady || connectionState is BleConnectionState.Connecting,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.BluetoothDisabled, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Disconnect")
                }
            }

            OutlinedButton(
                onClick = onDiscoverServices,
                enabled = isConnectedOrReady,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Discover Services")
            }
        }
    }
}

/**
 * Renders a status badge reflecting the current [BleConnectionState].
 */
@Composable
private fun ConnectionStateBadge(state: BleConnectionState) {
    val (label, containerColor, contentColor) = when (state) {
        is BleConnectionState.Disconnected -> Triple(
            state.reason?.let { "Disconnected: $it" } ?: "Disconnected",
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )

        is BleConnectionState.Connecting -> Triple(
            "Connecting...",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )

        is BleConnectionState.Connected -> Triple(
            "Connected (${state.deviceAddress})",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )

        is BleConnectionState.DiscoveringServices -> Triple(
            "Discovering...",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )

        is BleConnectionState.Ready -> Triple(
            "Ready (${state.deviceAddress})",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )

        is BleConnectionState.Error -> Triple(
            "Error: ${state.message}",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )

        is BleConnectionState.Unavailable -> Triple(
            "Unavailable: ${state.reason}",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
    }

    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * Card displaying link metrics and controls for requesting MTU, reading RSSI, and configuring TX/RX PHY.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkMetricsAndPhyCard(
    connectionState: BleConnectionState,
    isConnectedOrReady: Boolean,
    mtuSliderValue: Float,
    onMtuSliderChange: (Float) -> Unit,
    selectedTxPhy: BlePhy,
    onSelectTxPhy: (BlePhy) -> Unit,
    selectedRxPhy: BlePhy,
    onSelectRxPhy: (BlePhy) -> Unit,
    codedPhyOption: Int,
    onSelectCodedPhyOption: (Int) -> Unit,
    onRequestMtu: () -> Unit,
    onReadRssi: () -> Unit,
    onSetPreferredPhy: () -> Unit,
) {
    val mtu = when (connectionState) {
        is BleConnectionState.Connected -> connectionState.mtu
        is BleConnectionState.Ready -> connectionState.mtu
        else -> 23
    }
    val rssi = when (connectionState) {
        is BleConnectionState.Connected -> connectionState.rssi
        is BleConnectionState.Ready -> connectionState.rssi
        else -> null
    }
    val txPhy = when (connectionState) {
        is BleConnectionState.Connected -> connectionState.txPhy
        is BleConnectionState.Ready -> connectionState.txPhy
        else -> null
    }
    val rxPhy = when (connectionState) {
        is BleConnectionState.Connected -> connectionState.rxPhy
        is BleConnectionState.Ready -> connectionState.rxPhy
        else -> null
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Link Telemetry & PHY",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(onClick = {}, label = { Text("MTU: $mtu") })
                AssistChip(
                    onClick = {},
                    label = { Text("RSSI: ${rssi?.let { "$it dBm" } ?: "—"}") },
                )
                AssistChip(
                    onClick = {},
                    label = { Text("TX PHY: ${txPhy?.label ?: "—"}") },
                )
                AssistChip(
                    onClick = {},
                    label = { Text("RX PHY: ${rxPhy?.label ?: "—"}") },
                )
            }

            HorizontalDivider()

            Column {
                Text(
                    text = "Request ATT MTU: ${mtuSliderValue.roundToInt()} bytes",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = mtuSliderValue,
                    onValueChange = onMtuSliderChange,
                    valueRange = 23f..517f,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onRequestMtu,
                        enabled = isConnectedOrReady,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Request MTU")
                    }
                    OutlinedButton(
                        onClick = onReadRssi,
                        enabled = isConnectedOrReady,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Read RSSI")
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = "Preferred PHY (BLE 5.0)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
            )

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                Text(
                    text = "BLE 2M / Coded PHY selection requires Android 8.0 (API 26+).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("TX PHY", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BlePhy.entries.forEach { phy ->
                        FilterChip(
                            selected = selectedTxPhy == phy,
                            onClick = { onSelectTxPhy(phy) },
                            label = { Text(phy.label) },
                        )
                    }
                }

                Text("RX PHY", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BlePhy.entries.forEach { phy ->
                        FilterChip(
                            selected = selectedRxPhy == phy,
                            onClick = { onSelectRxPhy(phy) },
                            label = { Text(phy.label) },
                        )
                    }
                }

                if (selectedTxPhy == BlePhy.LE_CODED || selectedRxPhy == BlePhy.LE_CODED) {
                    Text("Coded PHY Coding Option", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            BluetoothDevice.PHY_OPTION_NO_PREFERRED to "No Preferred",
                            BluetoothDevice.PHY_OPTION_S2 to "S2 (500 kbps)",
                            BluetoothDevice.PHY_OPTION_S8 to "S8 (125 kbps)",
                        ).forEach { (option, label) ->
                            FilterChip(
                                selected = codedPhyOption == option,
                                onClick = { onSelectCodedPhyOption(option) },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                Button(
                    onClick = onSetPreferredPhy,
                    enabled = isConnectedOrReady,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Apply Preferred PHY")
                }
            }
        }
    }
}

/**
 * Card for controlling GATT reliable write transactions (`beginReliableWrite`, `executeReliableWrite`, `abortReliableWrite`).
 */
@Composable
private fun ReliableWriteCard(
    isConnectedOrReady: Boolean,
    isReliableWriteActive: Boolean,
    onBegin: () -> Unit,
    onExecute: () -> Unit,
    onAbort: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Reliable Write Transaction",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (isReliableWriteActive) "Active: queue writes then Execute or Abort." else "Idle",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onBegin,
                    enabled = isConnectedOrReady && !isReliableWriteActive,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Begin")
                }
                Button(
                    onClick = onExecute,
                    enabled = isConnectedOrReady && isReliableWriteActive,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Execute")
                }
                OutlinedButton(
                    onClick = onAbort,
                    enabled = isConnectedOrReady && isReliableWriteActive,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Abort")
                }
            }
        }
    }
}

/**
 * Card displaying a discovered GATT service and its characteristics with read, write, and notify actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GattServiceCard(
    service: BleGattServiceNode,
    onRead: (BleGattCharacteristicNode) -> Unit,
    onDecode: (BleGattCharacteristicNode) -> Unit,
    onWriteClick: (BleGattCharacteristicNode) -> Unit,
    onToggleNotify: (BleGattCharacteristicNode, Boolean) -> Unit,
    onReadDescriptor: (BleGattCharacteristicNode, String) -> Unit,
    onWriteDescriptor: (BleGattCharacteristicNode, String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Service (${service.type.name})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${service.characteristics.size} char(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = service.uuid,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            if (service.includedServiceUuids.isNotEmpty()) {
                Text(
                    text = "Included: ${service.includedServiceUuids.joinToString { it.take(8) }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            service.characteristics.forEach { char ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = char.uuid,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            char.properties.forEach { prop ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = MaterialTheme.shapes.extraSmall,
                                ) {
                                    Text(
                                        text = prop.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        if (char.rawValue.isNotEmpty()) {
                            Text(
                                text = "Instance ID: ${char.instanceId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "HEX: ${char.valueHex}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                            )
                            Text(
                                text = "UTF-8: ${char.valueUtf8}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (char.decodedFormats.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    char.decodedFormats.forEach { (fmt, valStr) ->
                                        Surface(
                                            shape = MaterialTheme.shapes.extraSmall,
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                        ) {
                                            Text(
                                                text = "$fmt=$valStr",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (char.descriptors.isNotEmpty()) {
                            char.descriptors.forEach { desc ->
                                Column(
                                    modifier = Modifier.padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "Descriptor: ${desc.uuid.take(8)} | Perms: ${desc.permissions.joinToString { it.label }.ifEmpty { "NONE" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (desc.valueHex.isNotEmpty()) {
                                        Text(
                                            text = "Desc Value: ${desc.valueHex} (${desc.valueUtf8})",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { onReadDescriptor(char, desc.uuid) }) {
                                            Text("Read Desc")
                                        }
                                        OutlinedButton(onClick = { onWriteDescriptor(char, desc.uuid) }) {
                                            Text("Write Desc")
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (char.canRead) {
                                OutlinedButton(onClick = { onRead(char) }) {
                                    Text("Read")
                                }
                            }
                            if (char.rawValue.isNotEmpty()) {
                                OutlinedButton(onClick = { onDecode(char) }) {
                                    Text("Decode")
                                }
                            }
                            if (char.canWrite) {
                                OutlinedButton(onClick = { onWriteClick(char) }) {
                                    Icon(Icons.Filled.Edit, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Write")
                                }
                            }
                            if (char.canNotify || char.canIndicate) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = if (char.canNotify) "Notify" else "Indicate",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    Switch(
                                        checked = char.isNotifying,
                                        onCheckedChange = { enable -> onToggleNotify(char, enable) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Card displaying a feed of incoming BLE characteristic notification events.
 */
@Composable
private fun NotificationsFeedCard(notifications: List<BleNotificationEvent>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Incoming Notifications (${notifications.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            notifications.take(10).forEach { event ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = event.characteristicUuid.take(18),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = formatBleTimestamp(event.timestampMillis),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "UTF-8: ${event.valueUtf8}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "HEX: ${event.valueHex}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dialog for composing UTF-8 or hex payloads and selecting the write type for a GATT characteristic.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WriteCharacteristicDialog(
    characteristic: BleGattCharacteristicNode,
    onDismiss: () -> Unit,
    onSend: (ByteArray, Int) -> Unit,
) {
    var payloadText by remember { mutableStateOf("") }
    var isHexMode by remember { mutableStateOf(false) }
    var selectedWriteType by remember {
        mutableStateOf(
            if ((characteristic.propertiesBitmask and BluetoothGattCharacteristic.PROPERTY_WRITE) == 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            },
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Write Characteristic") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = characteristic.uuid,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isHexMode,
                        onClick = { isHexMode = false; errorMessage = null },
                        label = { Text("UTF-8") },
                    )
                    FilterChip(
                        selected = isHexMode,
                        onClick = { isHexMode = true; errorMessage = null },
                        label = { Text("Hex") },
                    )
                }
                OutlinedTextField(
                    value = payloadText,
                    onValueChange = { payloadText = it; errorMessage = null },
                    label = { Text(if (isHexMode) "Hex bytes (e.g. 01 A0 FF)" else "UTF-8 text") },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Write Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = selectedWriteType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                        onClick = { selectedWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT },
                        label = { Text("Default") },
                    )
                    FilterChip(
                        selected = selectedWriteType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
                        onClick = { selectedWriteType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE },
                        label = { Text("No Response") },
                    )
                    FilterChip(
                        selected = selectedWriteType == BluetoothGattCharacteristic.WRITE_TYPE_SIGNED,
                        onClick = { selectedWriteType = BluetoothGattCharacteristic.WRITE_TYPE_SIGNED },
                        label = { Text("Signed") },
                    )
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    parsePayloadInput(payloadText, isHexMode)
                        .onSuccess { bytes ->
                            onSend(bytes, selectedWriteType)
                        }
                        .onFailure { err ->
                            errorMessage = err.message ?: "Invalid payload"
                        }
                },
            ) {
                Text("Send")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
