package com.example.droidsample.ui.blepro

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGattCharacteristic
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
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
            if (recentNotifications.size > 25) recentNotifications.removeAt(recentNotifications.lastIndex)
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

    val isConnectedOrReady = connectionState is BleConnectionState.Connected || connectionState is BleConnectionState.Ready
    val (statusLabel, statusTone) = connectionStateStatus(connectionState)
    val (mtu, rssi, txPhy, rxPhy) = extractLinkMetrics(connectionState)

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Link Telemetry",
                badge = { LabStatusBadge(statusLabel, statusTone) },
                columns = 4,
                metrics = listOf(
                    LabMetric("MTU", "$mtu", tone = LabTone.INFO),
                    LabMetric("RSSI", rssi?.let { "$it dBm" } ?: "—", tone = if (rssi != null) LabTone.PRIMARY else LabTone.NEUTRAL),
                    LabMetric("TX PHY", txPhy?.label ?: "—", tone = LabTone.NEUTRAL),
                    LabMetric("RX PHY", rxPhy?.label ?: "—", tone = LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabSectionCard(title = "GATT Connection") {
                LabTextField(macAddress, { macAddress = it }, "Peripheral MAC Address", placeholder = "00:11:22:33:44:55", monospace = true)
                LabSwitchRow("Auto-Connect", autoConnect, { autoConnect = it }, subtitle = "Reconnect automatically when peripheral is in range")
                LabActionRow(
                    listOf(
                        LabAction("Connect", {
                            scope.launch {
                                engine.connect(macAddress.trim(), autoConnect = autoConnect)
                                    .onFailure { onFeedback(it.message ?: "Connection failed") }
                                    .onSuccess { onFeedback("Connected to ${macAddress.trim()}") }
                            }
                        }, Icons.Filled.BluetoothConnected, enabled = connectionState !is BleConnectionState.Connecting),
                        LabAction("Disconnect", {
                            scope.launch {
                                engine.disconnect()
                                    .onFailure { onFeedback(it.message ?: "Disconnect failed") }
                                    .onSuccess { onFeedback("Disconnected") }
                            }
                        }, Icons.Filled.BluetoothDisabled, LabActionStyle.OUTLINED, enabled = isConnectedOrReady || connectionState is BleConnectionState.Connecting),
                        LabAction("Discover Services", {
                            scope.launch {
                                engine.discoverServices()
                                    .onFailure { onFeedback(it.message ?: "Service discovery failed") }
                                    .onSuccess { onFeedback("Discovered ${it.size} service(s)") }
                            }
                        }, Icons.Filled.Search, LabActionStyle.TONAL, enabled = isConnectedOrReady),
                    ),
                )
            }
        }

        item {
            LabCollapsibleSection(title = "MTU, RSSI & Preferred PHY (BLE 5.0)", initialExpanded = false) {
                LabLabeledSlider(
                    label = "Request ATT MTU",
                    value = mtuSliderValue,
                    onValueChange = { mtuSliderValue = it },
                    valueText = "${mtuSliderValue.roundToInt()} B",
                    valueRange = 23f..517f,
                )
                LabActionRow(
                    listOf(
                        LabAction("Request MTU", {
                            val requested = mtuSliderValue.roundToInt()
                            scope.launch {
                                engine.requestMtu(requested)
                                    .onSuccess { onFeedback("MTU negotiated: $it") }
                                    .onFailure { onFeedback(it.message ?: "MTU request failed") }
                            }
                        }, enabled = isConnectedOrReady),
                        LabAction("Read RSSI", {
                            scope.launch {
                                engine.readRemoteRssi()
                                    .onSuccess { onFeedback("RSSI: $it dBm") }
                                    .onFailure { onFeedback(it.message ?: "Read RSSI failed") }
                            }
                        }, Icons.Filled.Refresh, LabActionStyle.OUTLINED, enabled = isConnectedOrReady),
                    ),
                )
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    Text(
                        text = "BLE 2M / Coded PHY selection requires Android 8.0 (API 26+).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text("TX PHY", style = MaterialTheme.typography.labelMedium)
                    LabChipSelector(BlePhy.entries, selectedTxPhy, { selectedTxPhy = it }, { it.label })
                    Text("RX PHY", style = MaterialTheme.typography.labelMedium)
                    LabChipSelector(BlePhy.entries, selectedRxPhy, { selectedRxPhy = it }, { it.label })
                    if (selectedTxPhy == BlePhy.LE_CODED || selectedRxPhy == BlePhy.LE_CODED) {
                        val codedOptions = listOf(
                            BluetoothDevice.PHY_OPTION_NO_PREFERRED to "No Preferred",
                            BluetoothDevice.PHY_OPTION_S2 to "S2 (500 kbps)",
                            BluetoothDevice.PHY_OPTION_S8 to "S8 (125 kbps)",
                        )
                        Text("Coded PHY Coding Option", style = MaterialTheme.typography.labelMedium)
                        LabChipSelector(
                            options = codedOptions,
                            selected = codedOptions.firstOrNull { it.first == codedPhyOption } ?: codedOptions.first(),
                            onSelect = { codedPhyOption = it.first },
                            labelProvider = { it.second },
                        )
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val option = if (selectedTxPhy == BlePhy.LE_CODED || selectedRxPhy == BlePhy.LE_CODED) codedPhyOption else 0
                                engine.setPreferredPhy(selectedTxPhy, selectedRxPhy, option)
                                    .onSuccess { (tx, rx) -> onFeedback("PHY updated: TX=${tx.label}, RX=${rx.label}") }
                                    .onFailure { onFeedback(it.message ?: "PHY update failed") }
                            }
                        },
                        enabled = isConnectedOrReady,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Apply Preferred PHY") }
                }
            }
        }

        item {
            LabSectionCard(
                title = "Reliable Write Transaction",
                subtitle = if (isReliableWriteActive) "Active: queue writes then Execute or Abort." else "Idle",
                badge = { LabStatusBadge(if (isReliableWriteActive) "ACTIVE" else "IDLE", if (isReliableWriteActive) LabTone.WARNING else LabTone.NEUTRAL) },
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Begin", {
                            engine.beginReliableWrite()
                                .onSuccess { onFeedback("Reliable write begun") }
                                .onFailure { onFeedback(it.message ?: "Begin reliable write failed") }
                        }, style = LabActionStyle.OUTLINED, enabled = isConnectedOrReady && !isReliableWriteActive),
                        LabAction("Execute", {
                            scope.launch {
                                engine.executeReliableWrite()
                                    .onSuccess { onFeedback("Reliable write executed") }
                                    .onFailure { onFeedback(it.message ?: "Execute reliable write failed") }
                            }
                        }, enabled = isConnectedOrReady && isReliableWriteActive),
                        LabAction("Abort", {
                            engine.abortReliableWrite()
                                .onSuccess { onFeedback("Reliable write aborted") }
                                .onFailure { onFeedback(it.message ?: "Abort reliable write failed") }
                        }, style = LabActionStyle.DESTRUCTIVE, enabled = isConnectedOrReady && isReliableWriteActive),
                    ),
                )
            }
        }

        if (services.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.AutoMirrored.Filled.BluetoothSearching,
                    title = "GATT Services (0)",
                    subtitle = if (isConnectedOrReady) "No services discovered yet. Tap \"Discover Services\"." else "Connect to a BLE peripheral and discover services to inspect characteristics.",
                )
            }
        } else {
            items(services, key = { it.uuid }) { service ->
                GattServiceCard(
                    service = service,
                    onRead = { char ->
                        scope.launch {
                            engine.readCharacteristic(UUID.fromString(char.serviceUuid), UUID.fromString(char.uuid))
                                .onSuccess { onFeedback("Read ${it.size} byte(s) from ${char.uuid.take(8)}") }
                                .onFailure { onFeedback(it.message ?: "Read failed") }
                        }
                    },
                    onDecode = { char ->
                        engine.decodeCharacteristic(UUID.fromString(char.serviceUuid), UUID.fromString(char.uuid))
                            .onSuccess { decoded -> onFeedback("Decoded ${char.uuid.take(8)}: ${decoded.entries.joinToString { "${it.key}=${it.value}" }}") }
                            .onFailure { onFeedback(it.message ?: "Decode failed") }
                    },
                    onWriteClick = { writeTarget = it },
                    onToggleNotify = { char, enable ->
                        scope.launch {
                            engine.setCharacteristicNotification(UUID.fromString(char.serviceUuid), UUID.fromString(char.uuid), enable)
                                .onSuccess { onFeedback(if (enable) "Subscribed to ${char.uuid.take(8)}" else "Unsubscribed from ${char.uuid.take(8)}") }
                                .onFailure { onFeedback(it.message ?: "Notification toggle failed") }
                        }
                    },
                    onReadDescriptor = { char, descUuid ->
                        scope.launch {
                            engine.readDescriptor(UUID.fromString(char.serviceUuid), UUID.fromString(char.uuid), UUID.fromString(descUuid))
                                .onSuccess { onFeedback("Read descriptor ${descUuid.take(8)} (${it.size} B)") }
                                .onFailure { onFeedback(it.message ?: "Descriptor read failed") }
                        }
                    },
                    onWriteDescriptor = { char, descUuid ->
                        scope.launch {
                            engine.writeDescriptor(UUID.fromString(char.serviceUuid), UUID.fromString(char.uuid), UUID.fromString(descUuid), byteArrayOf(0x01, 0x00))
                                .onSuccess { onFeedback("Wrote descriptor ${descUuid.take(8)}") }
                                .onFailure { onFeedback(it.message ?: "Descriptor write failed") }
                        }
                    },
                )
            }
        }

        if (recentNotifications.isNotEmpty()) {
            item { NotificationsFeedCard(notifications = recentNotifications) }
        }

        item { BleLogSection(title = "GATT Client Log", logs = logs) }
    }

    writeTarget?.let { target ->
        WriteCharacteristicDialog(
            characteristic = target,
            onDismiss = { writeTarget = null },
            onSend = { payload, writeType ->
                writeTarget = null
                scope.launch {
                    engine.writeCharacteristic(UUID.fromString(target.serviceUuid), UUID.fromString(target.uuid), payload, writeType)
                        .onSuccess { onFeedback("Wrote ${payload.size} byte(s) to ${target.uuid.take(8)}") }
                        .onFailure { onFeedback(it.message ?: "Write failed") }
                }
            },
        )
    }
}

/**
 * Collapsible GATT service card displaying its characteristics, descriptors, and read/write/notify actions.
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
    LabCollapsibleSection(
        title = "Service (${service.type.name})",
        subtitle = service.uuid,
        initialExpanded = true,
        badge = { LabStatusBadge("${service.characteristics.size} char(s)", LabTone.INFO) },
    ) {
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
                Column(modifier = Modifier.padding(DroidSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(char.uuid, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        char.properties.forEach { LabStatusBadge(it.label, LabTone.PRIMARY) }
                    }
                    if (char.rawValue.isNotEmpty()) {
                        LabKeyValueList(
                            "Instance ID" to "${char.instanceId}",
                            "HEX" to char.valueHex,
                            "UTF-8" to char.valueUtf8,
                            monospace = true,
                            copyable = true,
                        )
                        if (char.decodedFormats.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                char.decodedFormats.forEach { (fmt, valStr) -> LabStatusBadge("$fmt=$valStr", LabTone.INFO) }
                            }
                        }
                    }
                    char.descriptors.forEach { desc ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Descriptor: ${desc.uuid.take(8)} | Perms: ${desc.permissions.joinToString { it.label }.ifEmpty { "NONE" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (desc.valueHex.isNotEmpty()) {
                                Text("Desc Value: ${desc.valueHex} (${desc.valueUtf8})", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            }
                            LabQuickActions(
                                "Read Desc" to { onReadDescriptor(char, desc.uuid) },
                                "Write Desc" to { onWriteDescriptor(char, desc.uuid) },
                                style = LabActionStyle.OUTLINED,
                            )
                        }
                    }
                    val charActions = buildList {
                        if (char.canRead) add(LabAction("Read", { onRead(char) }, style = LabActionStyle.OUTLINED))
                        if (char.rawValue.isNotEmpty()) add(LabAction("Decode", { onDecode(char) }, style = LabActionStyle.OUTLINED))
                        if (char.canWrite) add(LabAction("Write", { onWriteClick(char) }, Icons.Filled.Edit, LabActionStyle.OUTLINED))
                    }
                    if (charActions.isNotEmpty()) LabActionRow(charActions)
                    if (char.canNotify || char.canIndicate) {
                        LabSwitchRow(
                            title = if (char.canNotify) "Notify" else "Indicate",
                            checked = char.isNotifying,
                            onCheckedChange = { onToggleNotify(char, it) },
                        )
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
    LabSectionCard(
        title = "Incoming Notifications",
        icon = Icons.Filled.NotificationsActive,
        tone = LabTone.INFO,
        badge = { LabStatusBadge("${notifications.size}", LabTone.INFO) },
    ) {
        notifications.take(10).forEach { event ->
            Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(DroidSpacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(event.characteristicUuid.take(18), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                        Text(LabFormatters.formatTimestamp(event.timestampMillis), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("UTF-8: ${event.valueUtf8}", style = MaterialTheme.typography.bodySmall)
                    Text("HEX: ${event.valueHex}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
}

/**
 * Dialog for composing UTF-8 or hex payloads and selecting the write type for a GATT characteristic.
 */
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

    val writeTypes = listOf(
        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT to "Default",
        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE to "No Response",
        BluetoothGattCharacteristic.WRITE_TYPE_SIGNED to "Signed",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Write Characteristic") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(characteristic.uuid, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                LabChipSelector(listOf(false, true), isHexMode, { isHexMode = it; errorMessage = null }, { if (it) "Hex" else "UTF-8" })
                LabTextField(
                    value = payloadText,
                    onValueChange = { payloadText = it; errorMessage = null },
                    label = if (isHexMode) "Hex bytes (e.g. 01 A0 FF)" else "UTF-8 text",
                    singleLine = false,
                    monospace = isHexMode,
                )
                Text("Write Type", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(
                    options = writeTypes,
                    selected = writeTypes.firstOrNull { it.first == selectedWriteType } ?: writeTypes.first(),
                    onSelect = { selectedWriteType = it.first },
                    labelProvider = { it.second },
                )
                errorMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                parsePayloadInput(payloadText, isHexMode)
                    .onSuccess { onSend(it, selectedWriteType) }
                    .onFailure { errorMessage = it.message ?: "Invalid payload" }
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Snapshot of active BLE link telemetry extracted from [BleConnectionState].
 */
private data class BleLinkSnapshot(val mtu: Int, val rssi: Int?, val txPhy: BlePhy?, val rxPhy: BlePhy?)

/**
 * Extracts link metrics (`mtu`, `rssi`, `txPhy`, `rxPhy`) from [state].
 */
private fun extractLinkMetrics(state: BleConnectionState): BleLinkSnapshot = when (state) {
    is BleConnectionState.Connected -> BleLinkSnapshot(state.mtu, state.rssi, state.txPhy, state.rxPhy)
    is BleConnectionState.Ready -> BleLinkSnapshot(state.mtu, state.rssi, state.txPhy, state.rxPhy)
    else -> BleLinkSnapshot(23, null, null, null)
}

/**
 * Maps [BleConnectionState] to a human-readable badge label and semantic [LabTone].
 */
private fun connectionStateStatus(state: BleConnectionState): Pair<String, LabTone> = when (state) {
    is BleConnectionState.Disconnected -> buildString {
        append("Disconnected")
        state.reason?.let { append(": $it") }
        state.statusCode?.let { append(" (status=$it)") }
    } to LabTone.NEUTRAL
    is BleConnectionState.Connecting -> "Connecting..." to LabTone.WARNING
    is BleConnectionState.Connected -> "Connected (${state.deviceAddress})" to LabTone.SUCCESS
    is BleConnectionState.DiscoveringServices -> (state.deviceName?.let { "Discovering ($it)..." } ?: "Discovering (${state.deviceAddress})...") to LabTone.INFO
    is BleConnectionState.Ready -> "Ready (${state.deviceAddress})" to LabTone.SUCCESS
    is BleConnectionState.Error -> "Error: ${state.message}" to LabTone.ERROR
    is BleConnectionState.Unavailable -> "Unavailable: ${state.reason}" to LabTone.ERROR
}
