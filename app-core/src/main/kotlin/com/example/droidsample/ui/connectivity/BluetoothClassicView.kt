package com.example.droidsample.ui.connectivity

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.example.droidsample.connectivity.BluetoothAdapterCapabilities
import com.example.droidsample.connectivity.BluetoothAdapterStatus
import com.example.droidsample.connectivity.BluetoothClassicManager
import com.example.droidsample.connectivity.BluetoothDeviceKind
import com.example.droidsample.connectivity.BluetoothScanMode
import com.example.droidsample.connectivity.ClassicDeviceInfo
import com.example.droidsample.connectivity.DeviceBondStatus
import com.example.droidsample.connectivity.HeadsetProfileSnapshot
import java.util.UUID

/** Displays the Classic Bluetooth management view with adapter status, discovery controls, and paired/discovered device lists. */
@Composable
fun BluetoothClassicView(
    classicManager: BluetoothClassicManager,
    modifier: Modifier = Modifier
) {
    val adapterStatus by classicManager.adapterStatus.collectAsState()
    val isDiscovering by classicManager.isDiscovering.collectAsState()
    val pairedDevices by classicManager.pairedDevices.collectAsState()
    val discoveredDevices by classicManager.discoveredDevices.collectAsState()
    val lastError by classicManager.lastError.collectAsState()
    val scanMode by classicManager.scanMode.collectAsState()
    val localName by classicManager.localName.collectAsState()
    val capabilities by classicManager.adapterCapabilities.collectAsState()
    val headsetProfile by classicManager.headsetProfile.collectAsState()
    val lastPairingEvent by classicManager.lastPairingEvent.collectAsState()

    var selectedDeviceForDetails by remember { mutableStateOf<ClassicDeviceInfo?>(null) }
    var showCapabilities by remember { mutableStateOf(false) }
    var localNameInput by remember(localName) { mutableStateOf(localName.orEmpty()) }
    var serverSocketFeedback by remember { mutableStateOf<String?>(null) }
    var leLookupAddress by remember { mutableStateOf("00:11:22:33:44:55") }
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Status & Controls Header
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (adapterStatus == BluetoothAdapterStatus.ON)
                                Icons.Default.BluetoothConnected
                            else
                                Icons.Default.BluetoothDisabled,
                            contentDescription = null,
                            tint = if (adapterStatus == BluetoothAdapterStatus.ON)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Classic Bluetooth",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Status: ${adapterStatus.name} · Scan: ${formatScanModeLabel(scanMode)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { showCapabilities = !showCapabilities }) {
                            Text(if (showCapabilities) "Hide Info" else "Adapter Info", fontSize = 11.sp)
                        }
                        IconButton(
                            onClick = {
                                classicManager.refreshPairedDevices()
                                classicManager.refreshAdapterCapabilities()
                            }
                        ) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isDiscovering) {
                                classicManager.cancelDiscovery()
                            } else {
                                classicManager.startDiscovery()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = adapterStatus == BluetoothAdapterStatus.ON,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDiscovering) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = if (isDiscovering) Icons.Default.Stop else Icons.Default.Search,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isDiscovering) "Cancel Discovery" else "Start Discovery")
                    }
                }
            }
        }

        if (isDiscovering) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        AnimatedVisibility(visible = showCapabilities) {
            AdapterCapabilitiesCard(
                capabilities = capabilities,
                localNameInput = localNameInput,
                onLocalNameInputChange = { localNameInput = it },
                onSetLocalName = { classicManager.setLocalName(localNameInput) },
                onRefreshCapabilities = { classicManager.refreshAdapterCapabilities() },
                headsetState = classicManager.getProfileConnectionState(BluetoothProfile.HEADSET),
                a2dpState = classicManager.getProfileConnectionState(BluetoothProfile.A2DP),
                gattState = classicManager.getProfileConnectionState(BluetoothProfile.GATT),
                headsetProfile = headsetProfile,
                onRefreshHeadset = { classicManager.refreshHeadsetProfile() },
                onStartVoiceRecognition = { classicManager.setHeadsetVoiceRecognition(true) },
                onStopVoiceRecognition = { classicManager.setHeadsetVoiceRecognition(false) },
                onSendHeadsetVendorCommand = {
                    val sent = classicManager.sendHeadsetVendorCommand()
                    serverSocketFeedback = if (sent) "Sent HFP AT+XEVENT" else "HFP AT command failed"
                },
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        lastError?.let { err ->
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        lastPairingEvent?.let { evt ->
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = evt,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Device Lists (Paired and Discovered)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Paired Devices Section
            item {
                Text(
                    text = "Paired Devices (${pairedDevices.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (pairedDevices.isEmpty()) {
                item {
                    Text(
                        text = "No bonded Bluetooth devices found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            } else {
                items(pairedDevices, key = { "paired_" + it.address }) { device ->
                    ClassicDeviceCard(
                        device = device,
                        onDetailsClick = { selectedDeviceForDetails = device },
                        onPairClick = null
                    )
                }
            }

            // Discovered Devices Section
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Discovered Devices (${discoveredDevices.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (discoveredDevices.isEmpty()) {
                item {
                    Text(
                        text = if (isDiscovering) "Scanning for nearby Bluetooth devices..." else "Start discovery to find nearby devices.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            } else {
                items(discoveredDevices, key = { "discovered_" + it.address }) { device ->
                    ClassicDeviceCard(
                        device = device,
                        onDetailsClick = { selectedDeviceForDetails = device },
                        onPairClick = {
                            val raw = device.rawDevice
                            if (raw != null) {
                                classicManager.pairDevice(raw)
                            } else {
                                classicManager.pairDeviceByAddress(device.address)
                            }
                        }
                    )
                }
            }

            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Server Sockets & Remote LE Lookup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val srv = classicManager.listenRfcommServer(
                                        "DroidSampleSPP",
                                        UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                                    )
                                    serverSocketFeedback = if (srv != null) {
                                        runCatching { srv.close() }
                                        "RFCOMM server socket opened & closed"
                                    } else {
                                        "RFCOMM server failed"
                                    }
                                },
                                enabled = adapterStatus == BluetoothAdapterStatus.ON
                            ) {
                                Text("RFCOMM Listen", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val srv = classicManager.listenL2capServer(secure = true)
                                    serverSocketFeedback = if (srv != null) {
                                        val psm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) srv.psm else -1
                                        runCatching { srv.close() }
                                        "L2CAP secure server PSM=$psm"
                                    } else {
                                        "L2CAP secure listen failed"
                                    }
                                },
                                enabled = adapterStatus == BluetoothAdapterStatus.ON
                            ) {
                                Text("L2CAP Listen", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val srv = classicManager.listenL2capServer(secure = false)
                                    serverSocketFeedback = if (srv != null) {
                                        val psm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) srv.psm else -1
                                        runCatching { srv.close() }
                                        "L2CAP insecure server PSM=$psm"
                                    } else {
                                        "L2CAP insecure listen failed"
                                    }
                                },
                                enabled = adapterStatus == BluetoothAdapterStatus.ON
                            ) {
                                Text("L2CAP Insecure", fontSize = 11.sp)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            val srv = classicManager.listenUsingSocketSettings(useL2cap = true)
                                            val msg = if (srv != null) {
                                                classicManager.acceptServerSocketOnce(srv, timeoutMs = 150)
                                            } else {
                                                "listenUsingSocketSettings failed"
                                            }
                                            serverSocketFeedback = msg
                                        }
                                    },
                                    enabled = adapterStatus == BluetoothAdapterStatus.ON
                                ) {
                                    Text("Settings Listen", fontSize = 11.sp)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = leLookupAddress,
                            onValueChange = { leLookupAddress = it },
                            label = { Text("LE Address (API 33+)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    BluetoothDevice.ADDRESS_TYPE_RANDOM
                                } else {
                                    0
                                }
                                val leDev = classicManager.getRemoteLeDevice(leLookupAddress, type)
                                serverSocketFeedback = if (leDev != null) {
                                    "Resolved LE device ${leDev.address} (${classicManager.decodeAddressType(type)})"
                                } else {
                                    "getRemoteLeDevice failed"
                                }
                            }
                        ) {
                            Text("Resolve Remote LE Device", fontSize = 11.sp)
                        }
                        serverSocketFeedback?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }

    // Details Dialog
    selectedDeviceForDetails?.let { device ->
        ClassicDeviceDetailsDialog(
            device = device,
            classicManager = classicManager,
            onDismiss = { selectedDeviceForDetails = null }
        )
    }
}

/** Renders a card for a Classic Bluetooth device showing its name, address, class, bond state, optional RSSI, and pair/info actions. */
@Composable
fun ClassicDeviceCard(
    device: ClassicDeviceInfo,
    onDetailsClick: () -> Unit,
    onPairClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = device.address,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = device.majorClass,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = formatDeviceKindLabel(device.deviceKind),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Surface(
                        color = when (device.bondState) {
                            DeviceBondStatus.BONDED -> Color(0xFFC8E6C9)
                            DeviceBondStatus.BONDING -> Color(0xFFFFF9C4)
                            DeviceBondStatus.NONE -> Color(0xFFEEEEEE)
                        },
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = device.bondState.name,
                            fontSize = 10.sp,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    device.rssi?.let { rssi ->
                        Text(
                            text = "$rssi dBm",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onPairClick != null && device.bondState == DeviceBondStatus.NONE) {
                    FilledTonalButton(
                        onClick = onPairClick,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(imageVector = Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pair")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                IconButton(onClick = onDetailsClick) {
                    Icon(imageVector = Icons.Default.Info, contentDescription = "Device info")
                }
            }
        }
    }
}

/** Shows a modal dialog with technical details and socket/alias/SDP actions for the selected Classic Bluetooth [device]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassicDeviceDetailsDialog(
    device: ClassicDeviceInfo,
    classicManager: BluetoothClassicManager,
    onDismiss: () -> Unit
) {
    var aliasInput by remember(device.address) { mutableStateOf(device.alias.orEmpty()) }
    var psmInput by remember { mutableStateOf("4097") }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Device Technical Specs") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow("Name", device.name)
                device.alias?.let { DetailRow("Alias", it) }
                DetailRow("MAC Address", device.address)
                DetailRow("Bond State", device.bondState.name)
                DetailRow("Device Kind", formatDeviceKindLabel(device.deviceKind))
                DetailRow("Major Class", device.majorClass)
                DetailRow("Class Details", device.classSummary)
                device.rssi?.let { DetailRow("Signal RSSI", "$it dBm") }
                if (device.uuids.isNotEmpty()) {
                    DetailRow("SDP UUIDs", "${device.uuids.size} cached")
                }

                val rawDevice = device.rawDevice
                if (rawDevice != null) {
                    DetailRow("Identity Address", classicManager.getIdentityAddressSummary(rawDevice))
                    OutlinedTextField(
                        value = aliasInput,
                        onValueChange = { aliasInput = it },
                        label = { Text("Device Alias") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val ok = classicManager.setDeviceAlias(rawDevice, aliasInput.ifBlank { null })
                                actionFeedback = if (ok) "Alias updated" else "Alias update failed"
                            }
                        ) {
                            Text("Set Alias", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                val ok = classicManager.fetchDeviceUuids(rawDevice)
                                actionFeedback = if (ok) "SDP UUID query started" else "SDP query failed"
                            }
                        ) {
                            Text("Fetch UUIDs", fontSize = 11.sp)
                        }

                        if (device.bondState == DeviceBondStatus.NONE) {
                            FilledTonalButton(
                                onClick = {
                                    val ok = classicManager.pairDevice(rawDevice)
                                    actionFeedback = if (ok) "Pairing started" else "Pairing failed"
                                }
                            ) {
                                Text("Pair", fontSize = 11.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val sppUuid = device.uuids.firstOrNull()?.let {
                                    runCatching { UUID.fromString(it) }.getOrNull()
                                } ?: UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                                val socket = classicManager.openRfcommSocket(rawDevice, sppUuid, secure = true)
                                actionFeedback = if (socket != null) {
                                    val snap = classicManager.inspectSocket(socket)
                                    runCatching { socket.close() }
                                    "Socket ${snap.connectionTypeLabel}: rx=${snap.maxReceivePacketSize} tx=${snap.maxTransmitPacketSize} conn=${snap.isConnected}"
                                } else {
                                    "RFCOMM socket failed"
                                }
                            }
                        ) {
                            Text("RFCOMM Socket", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                val sppUuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                                val socket = classicManager.createSocketUsingSettings(
                                    device = rawDevice,
                                    useL2cap = false,
                                    serviceUuid = sppUuid
                                )
                                actionFeedback = if (socket != null) {
                                    val result = classicManager.connectAndExchangeSocket(socket, "PING".toByteArray())
                                    result.getOrElse { "SocketSettings connect failed: ${it.message}" }
                                } else {
                                    "createUsingSocketSettings unavailable/failed"
                                }
                            }
                        ) {
                            Text("SocketSettings (36+)", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                val ok = classicManager.confirmPairing(rawDevice, true)
                                actionFeedback = "setPairingConfirmation(true) -> $ok"
                            }
                        ) {
                            Text("Confirm Pair", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                val ok = classicManager.submitPairingPin(rawDevice, "0000")
                                actionFeedback = "setPin(0000) -> $ok"
                            }
                        ) {
                            Text("Set PIN", fontSize = 11.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = psmInput,
                            onValueChange = { psmInput = it },
                            label = { Text("L2CAP PSM") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val psm = psmInput.toIntOrNull() ?: 4097
                                val socket = classicManager.openL2capChannel(rawDevice, psm, secure = true)
                                actionFeedback = if (socket != null) {
                                    val snap = classicManager.inspectSocket(socket)
                                    runCatching { socket.close() }
                                    "Socket ${snap.connectionTypeLabel} (PSM $psm): rx=${snap.maxReceivePacketSize} tx=${snap.maxTransmitPacketSize}"
                                } else {
                                    "L2CAP channel failed"
                                }
                            }
                        ) {
                            Text("Open L2CAP", fontSize = 11.sp)
                        }
                    }
                }

                actionFeedback?.let { feedback ->
                    Text(
                        text = feedback,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

/** Displays local Bluetooth adapter capabilities, local name editing, scan mode, and profile connection states. */
@Composable
fun AdapterCapabilitiesCard(
    capabilities: BluetoothAdapterCapabilities,
    localNameInput: String,
    onLocalNameInputChange: (String) -> Unit,
    onSetLocalName: () -> Unit,
    onRefreshCapabilities: () -> Unit,
    headsetState: Int,
    a2dpState: Int,
    gattState: Int,
    headsetProfile: HeadsetProfileSnapshot,
    onRefreshHeadset: () -> Unit,
    onStartVoiceRecognition: () -> Unit,
    onStopVoiceRecognition: () -> Unit,
    onSendHeadsetVendorCommand: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Adapter Capabilities & Profiles",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onRefreshCapabilities) {
                    Text("Refresh")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = localNameInput,
                    onValueChange = onLocalNameInputChange,
                    label = { Text("Local Adapter Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onSetLocalName,
                    enabled = localNameInput.isNotBlank()
                ) {
                    Text("Rename")
                }
            }

            DetailRow("Scan Mode", formatScanModeLabel(capabilities.scanMode))
            DetailRow("LE 2M PHY", if (capabilities.isLe2MPhySupported) "Supported" else "No")
            DetailRow("LE Coded PHY", if (capabilities.isLeCodedPhySupported) "Supported" else "No")
            DetailRow("Extended Adv", if (capabilities.isLeExtendedAdvertisingSupported) "Supported" else "No")
            DetailRow("LE Audio", if (capabilities.isLeAudioSupported) "Supported" else "No")
            DetailRow("Max Adv Bytes", "${capabilities.leMaximumAdvertisingDataLength} B")
            DetailRow("Max Audio Devices", "${capabilities.maxConnectedAudioDevices}")
            DetailRow(
                "Profiles (HFP/A2DP/GATT)",
                "${formatProfileState(headsetState)}/${formatProfileState(a2dpState)}/${formatProfileState(gattState)}"
            )
            DetailRow(
                "HFP Proxy",
                if (headsetProfile.isProxyConnected) {
                    "${headsetProfile.connectedDeviceCount} dev · ${headsetProfile.activeDeviceName ?: "None"} · ${headsetProfile.audioStateLabel}"
                } else {
                    "Unbound"
                }
            )
            if (headsetProfile.isProxyConnected && headsetProfile.connectedDeviceCount > 0) {
                DetailRow(
                    "HFP Features",
                    "NR=${headsetProfile.isNoiseReductionSupported} · VR=${headsetProfile.isVoiceRecognitionSupported}"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onRefreshHeadset) {
                        Text("Refresh HFP", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onStartVoiceRecognition) {
                        Text("Start VR", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onStopVoiceRecognition) {
                        Text("Stop VR", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onSendHeadsetVendorCommand) {
                        Text("HFP AT", fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

/** Maps a [BluetoothScanMode] value to a concise display label. */
private fun formatScanModeLabel(mode: BluetoothScanMode): String = when (mode) {
    BluetoothScanMode.NONE -> "None"
    BluetoothScanMode.CONNECTABLE -> "Connectable"
    BluetoothScanMode.CONNECTABLE_DISCOVERABLE -> "Discoverable"
}

/** Maps a [BluetoothDeviceKind] value to a concise radio transport label. */
private fun formatDeviceKindLabel(kind: BluetoothDeviceKind): String = when (kind) {
    BluetoothDeviceKind.CLASSIC -> "Classic"
    BluetoothDeviceKind.LE -> "BLE"
    BluetoothDeviceKind.DUAL -> "Dual"
    BluetoothDeviceKind.UNKNOWN -> "Unknown"
}

/** Formats a [BluetoothAdapter] profile connection state constant to a short label. */
private fun formatProfileState(state: Int): String = when (state) {
    BluetoothAdapter.STATE_CONNECTED -> "ON"
    BluetoothAdapter.STATE_CONNECTING -> "..."
    else -> "OFF"
}

/** Displays a single label-value row inside [ClassicDeviceDetailsDialog]. */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
