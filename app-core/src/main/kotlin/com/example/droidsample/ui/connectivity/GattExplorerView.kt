package com.example.droidsample.ui.connectivity

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.connectivity.BleConnectionPriority
import com.example.droidsample.connectivity.BleGattClientManager
import com.example.droidsample.connectivity.BlePhyInfo
import com.example.droidsample.connectivity.CharacteristicProperty
import com.example.droidsample.connectivity.GattCharacteristicInfo
import com.example.droidsample.connectivity.GattConnectionState
import com.example.droidsample.connectivity.GattServiceInfo
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabDropdownSelector
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import java.util.UUID

/**
 * Displays the GATT client explorer for inspecting connected peripheral services, characteristics,
 * link/PHY parameters, and transaction logs.
 */
@Composable
fun GattExplorerView(
    gattManager: BleGattClientManager,
    modifier: Modifier = Modifier,
) {
    val connectionState by gattManager.connectionState.collectAsState()
    val deviceName by gattManager.connectedDeviceName.collectAsState()
    val deviceAddress by gattManager.connectedDeviceAddress.collectAsState()
    val services by gattManager.services.collectAsState()
    val logs by gattManager.logMessages.collectAsState()
    val remoteRssi by gattManager.remoteRssi.collectAsState()
    val currentMtu by gattManager.currentMtu.collectAsState()
    val currentPhy by gattManager.currentPhy.collectAsState()

    var writeTargetChar by remember { mutableStateOf<Pair<UUID, GattCharacteristicInfo>?>(null) }
    var selectedPriority by remember { mutableStateOf(BleConnectionPriority.BALANCED) }
    var mtuInput by remember { mutableStateOf("247") }
    var isReliableWriteActive by remember { mutableStateOf(false) }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = deviceName ?: "No Device Selected",
                subtitle = deviceAddress ?: "00:00:00:00:00:00",
                icon = Icons.Default.BluetoothConnected,
                badge = { GattStateBadge(connectionState = connectionState) },
            ) {
                LabMetricGrid(
                    columns = 2,
                    metrics = listOf(
                        LabMetric("ATT MTU", "$currentMtu B", tone = LabTone.PRIMARY),
                        LabMetric("Remote RSSI", remoteRssi?.let { "$it dBm" } ?: "—", tone = LabTone.INFO),
                        LabMetric("Active PHY", currentPhy?.let { "${it.txLabel}/${it.rxLabel}" } ?: "—", tone = LabTone.NEUTRAL),
                        LabMetric("Services", "${services.size}", tone = if (services.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL),
                    ),
                )

                if (connectionState == GattConnectionState.CONNECTING ||
                    connectionState == GattConnectionState.DISCOVERING_SERVICES
                ) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (connectionState != GattConnectionState.DISCONNECTED) {
                    LabActionRow(
                        listOf(LabAction("Disconnect", { gattManager.disconnect() }, style = LabActionStyle.DESTRUCTIVE)),
                    )
                }
            }
        }

        if (connectionState == GattConnectionState.READY) {
            item {
                GattLinkControlsCard(
                    currentMtu = currentMtu,
                    remoteRssi = remoteRssi,
                    currentPhy = currentPhy,
                    mtuInput = mtuInput,
                    onMtuInputChange = { mtuInput = it },
                    onRequestMtu = { gattManager.requestMtu(it) },
                    onReadRssi = { gattManager.readRemoteRssi() },
                    selectedPriority = selectedPriority,
                    onSelectPriority = { priority ->
                        selectedPriority = priority
                        gattManager.requestConnectionPriority(priority)
                    },
                    onReadPhy = { gattManager.readPhy() },
                    onSetPreferredPhy = { txMask, rxMask ->
                        gattManager.setPreferredPhy(txPhyMask = txMask, rxPhyMask = rxMask)
                    },
                    isReliableWriteActive = isReliableWriteActive,
                    onBeginReliableWrite = {
                        if (gattManager.beginReliableWrite()) isReliableWriteActive = true
                    },
                    onExecuteReliableWrite = {
                        gattManager.executeReliableWrite()
                        isReliableWriteActive = false
                    },
                    onAbortReliableWrite = {
                        gattManager.abortReliableWrite()
                        isReliableWriteActive = false
                    },
                    statusSummary = gattManager.formatGattStatus(BluetoothGatt.GATT_SUCCESS),
                )
            }
        }

        if (services.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.BluetoothConnected,
                    title = if (connectionState == GattConnectionState.READY) "No GATT Services Found" else "No Peripheral Connected",
                    subtitle = if (connectionState == GattConnectionState.READY) {
                        "No GATT Services found on peripheral."
                    } else {
                        "Connect to a peripheral from the BLE Scanner tab to explore its GATT services & characteristics."
                    },
                )
            }
        } else {
            items(services, key = { it.uuid }) { service ->
                GattServiceCard(
                    service = service,
                    onRead = { char -> gattManager.readCharacteristic(service.uuid, char.uuid) },
                    onWrite = { char -> writeTargetChar = service.uuid to char },
                    onToggleNotify = { char -> gattManager.setNotification(service.uuid, char.uuid, !char.isNotifying) },
                    onReadDescriptor = { char, descUuid -> gattManager.readDescriptor(service.uuid, char.uuid, descUuid) },
                )
            }
        }

        item {
            LabLogConsole(title = "GATT Transaction Logs", logs = logs)
        }
    }

    writeTargetChar?.let { (serviceUuid, charInfo) ->
        GattWriteDialog(
            characteristic = charInfo,
            onDismiss = { writeTargetChar = null },
            onConfirmWrite = { text, isHex ->
                val bytes = if (isHex) {
                    text.replace(" ", "").chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
                } else {
                    text.toByteArray(Charsets.UTF_8)
                }
                gattManager.writeCharacteristic(serviceUuid, charInfo.uuid, bytes)
                writeTargetChar = null
            },
        )
    }
}

/** Renders a semantic status badge for the current GATT [connectionState]. */
@Composable
fun GattStateBadge(connectionState: GattConnectionState) {
    val (label, tone) = when (connectionState) {
        GattConnectionState.READY -> "Ready" to LabTone.SUCCESS
        GattConnectionState.CONNECTED -> "Connected" to LabTone.INFO
        GattConnectionState.CONNECTING -> "Connecting" to LabTone.WARNING
        GattConnectionState.DISCOVERING_SERVICES -> "Discovering..." to LabTone.PRIMARY
        GattConnectionState.DISCONNECTED -> "Disconnected" to LabTone.NEUTRAL
    }
    LabStatusBadge(text = label, tone = tone)
}

/** Renders an expandable card for a GATT [service] listing its UUID, primary/secondary type, and characteristics. */
@Composable
fun GattServiceCard(
    service: GattServiceInfo,
    onRead: (GattCharacteristicInfo) -> Unit,
    onWrite: (GattCharacteristicInfo) -> Unit,
    onToggleNotify: (GattCharacteristicInfo) -> Unit,
    onReadDescriptor: (GattCharacteristicInfo, UUID) -> Unit,
) {
    LabCollapsibleSection(
        title = "Service: ${formatUuidToCommonName(service.uuid)}",
        subtitle = service.uuid.toString(),
        initialExpanded = true,
        badge = { LabStatusBadge(if (service.isPrimary) "Primary" else "Secondary", LabTone.NEUTRAL) },
    ) {
        service.characteristics.forEach { char ->
            GattCharacteristicItem(
                characteristic = char,
                onRead = { onRead(char) },
                onWrite = { onWrite(char) },
                onToggleNotify = { onToggleNotify(char) },
                onReadDescriptor = { descUuid -> onReadDescriptor(char, descUuid) },
            )
        }
    }
}

/**
 * Displays a GATT [characteristic] with its property chips, last read/notified hex and ASCII values,
 * descriptor read chips, and read/write/notify actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GattCharacteristicItem(
    characteristic: GattCharacteristicInfo,
    onRead: () -> Unit,
    onWrite: () -> Unit,
    onToggleNotify: () -> Unit,
    onReadDescriptor: (UUID) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column {
                Text(
                    text = "Char: ${formatUuidToCommonName(characteristic.uuid)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = characteristic.uuid.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                characteristic.properties.forEach { prop ->
                    LabStatusBadge(text = prop.label, tone = LabTone.PRIMARY)
                }
            }

            if (characteristic.lastValue != null) {
                val payloadText = buildString {
                    append("HEX: ${characteristic.hexValue}")
                    if (characteristic.asciiValue.isNotBlank()) append("\nASCII: \"${characteristic.asciiValue}\"")
                }
                LabCodeBlock(text = payloadText, title = "Last Value")
            }

            if (characteristic.descriptors.isNotEmpty()) {
                Text("Descriptors (${characteristic.descriptors.size}):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    characteristic.descriptors.forEach { descUuid ->
                        FilterChip(
                            selected = false,
                            onClick = { onReadDescriptor(descUuid) },
                            label = {
                                Text(
                                    text = "Read ${descUuid.toString().take(8)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            },
                        )
                    }
                }
            }

            val hasRead = characteristic.properties.any { it == CharacteristicProperty.READ }
            val hasWrite = characteristic.properties.any {
                it == CharacteristicProperty.WRITE || it == CharacteristicProperty.WRITE_NO_RESPONSE
            }
            val hasNotify = characteristic.properties.any {
                it == CharacteristicProperty.NOTIFY || it == CharacteristicProperty.INDICATE
            }
            val actions = buildList {
                if (hasRead) add(LabAction("Read", onRead, Icons.Default.Refresh, LabActionStyle.TONAL))
                if (hasWrite) add(LabAction("Write", onWrite, Icons.Default.Edit, LabActionStyle.TONAL))
                if (hasNotify) {
                    add(
                        LabAction(
                            label = if (characteristic.isNotifying) "Mute" else "Notify",
                            onClick = onToggleNotify,
                            icon = if (characteristic.isNotifying) Icons.Default.NotificationsOff else Icons.Default.Notifications,
                            style = LabActionStyle.FILLED,
                        ),
                    )
                }
            }
            if (actions.isNotEmpty()) LabActionRow(actions)
        }
    }
}

/** Shows a dialog for writing a text/ASCII or hex payload to the specified GATT [characteristic]. */
@Composable
fun GattWriteDialog(
    characteristic: GattCharacteristicInfo,
    onDismiss: () -> Unit,
    onConfirmWrite: (String, Boolean) -> Unit,
) {
    var textInput by remember { mutableStateOf("") }
    var isHexMode by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Write Characteristic") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = characteristic.uuid.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LabChipSelector(
                    options = listOf(false, true),
                    selected = isHexMode,
                    onSelect = { isHexMode = it },
                    labelProvider = { if (it) "HEX Bytes" else "Text/ASCII" },
                )
                LabTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = if (isHexMode) "e.g. 01 02 A0 FF" else "e.g. Hello",
                    monospace = isHexMode,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirmWrite(textInput, isHexMode) }, enabled = textInput.isNotBlank()) {
                Text("Send Write")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** Maps standard or custom echo [uuid] values to a human-readable name, falling back to the first 8 hex characters. */
fun formatUuidToCommonName(uuid: UUID): String {
    val hex = uuid.toString().lowercase()
    return when {
        hex.startsWith("00001800") -> "Generic Access"
        hex.startsWith("00001801") -> "Generic Attribute"
        hex.startsWith("0000180a") -> "Device Information"
        hex.startsWith("0000180f") -> "Battery Service"
        hex.startsWith("0000180d") -> "Heart Rate Service"
        hex.startsWith("00002a00") -> "Device Name"
        hex.startsWith("00002a19") -> "Battery Level"
        hex.startsWith("00002a37") -> "Heart Rate Measurement"
        hex.startsWith("0000ffe0") -> "Custom Echo Service"
        hex.startsWith("0000ffe1") -> "Echo Read/Write Char"
        hex.startsWith("0000ffe2") -> "Echo Telemetry Char"
        else -> hex.take(8)
    }
}

/** Displays collapsible BLE link tuning controls for RSSI, ATT MTU, connection priority, PHY selection, and reliable writes. */
@Composable
fun GattLinkControlsCard(
    currentMtu: Int,
    remoteRssi: Int?,
    currentPhy: BlePhyInfo?,
    mtuInput: String,
    onMtuInputChange: (String) -> Unit,
    onRequestMtu: (Int) -> Unit,
    onReadRssi: () -> Unit,
    selectedPriority: BleConnectionPriority,
    onSelectPriority: (BleConnectionPriority) -> Unit,
    onReadPhy: () -> Unit,
    onSetPreferredPhy: (Int, Int) -> Unit,
    isReliableWriteActive: Boolean,
    onBeginReliableWrite: () -> Unit,
    onExecuteReliableWrite: () -> Unit,
    onAbortReliableWrite: () -> Unit,
    statusSummary: String,
    modifier: Modifier = Modifier,
) {
    LabCollapsibleSection(
        title = "GATT Link & PHY Controls",
        subtitle = statusSummary,
        icon = Icons.Default.Tune,
        initialExpanded = false,
        modifier = modifier,
    ) {
        LabTextField(mtuInput, onMtuInputChange, "Target ATT MTU (current $currentMtu)", monospace = true)
        LabQuickActions(
            "Set MTU" to { mtuInput.toIntOrNull()?.let(onRequestMtu) },
            "Read RSSI${remoteRssi?.let { " ($it)" } ?: ""}" to onReadRssi,
            style = LabActionStyle.TONAL,
        )

        LabDropdownSelector(
            label = "Connection Priority",
            options = BleConnectionPriority.entries,
            selected = selectedPriority,
            onSelect = onSelectPriority,
            labelProvider = { it.name },
        )

        LabQuickActions(
            "Read PHY${currentPhy?.let { " (${it.txLabel})" } ?: ""}" to onReadPhy,
            "Prefer LE 2M" to { onSetPreferredPhy(BluetoothDevice.PHY_LE_2M_MASK, BluetoothDevice.PHY_LE_2M_MASK) },
            "Prefer LE Coded" to { onSetPreferredPhy(BluetoothDevice.PHY_LE_CODED_MASK, BluetoothDevice.PHY_LE_CODED_MASK) },
            style = LabActionStyle.OUTLINED,
        )
        if (currentPhy != null) {
            LabKeyValueRow(
                label = "Active PHY IDs",
                value = "TX=${currentPhy.txPhy} (${currentPhy.txLabel}) · RX=${currentPhy.rxPhy} (${currentPhy.rxLabel})",
                monospace = true,
            )
        }

        Text("Reliable Write Transaction", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        LabActionRow(
            listOf(
                LabAction("Begin", onBeginReliableWrite, style = LabActionStyle.OUTLINED, enabled = !isReliableWriteActive),
                LabAction("Execute", onExecuteReliableWrite, style = LabActionStyle.TONAL, enabled = isReliableWriteActive),
                LabAction("Abort", onAbortReliableWrite, style = LabActionStyle.OUTLINED, enabled = isReliableWriteActive),
            ),
        )
    }
}
