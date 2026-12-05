package com.example.droidsample.ui.connectivity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.connectivity.UsbAccessoryItem
import com.example.droidsample.connectivity.UsbDeviceItem
import com.example.droidsample.connectivity.UsbEndpointDirection
import com.example.droidsample.connectivity.UsbEndpointKind
import com.example.droidsample.connectivity.UsbEndpointSpec
import com.example.droidsample.connectivity.UsbHostManager
import com.example.droidsample.connectivity.UsbInterfaceSpec

/** Displays the USB Host inspector with attached device count, activity logs, and expandable device cards. */
@Composable
fun UsbDevicesView(
    usbManager: UsbHostManager,
    modifier: Modifier = Modifier
) {
    val devices by usbManager.devices.collectAsState()
    val accessories by usbManager.accessories.collectAsState()
    val logs by usbManager.statusLogs.collectAsState()

    var showLogs by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // USB Header Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Usb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "USB Host Inspector",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${devices.size} device(s) · ${accessories.size} accessory(ies)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row {
                    OutlinedButton(onClick = { showLogs = !showLogs }) {
                        Text(if (showLogs) "Hide Logs" else "Logs")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            usbManager.refreshDevices()
                            usbManager.refreshAccessories()
                        }
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            }
        }

        AnimatedVisibility(visible = showLogs) {
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "USB Host Activity Logs",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    ) {
                        items(logs) { log ->
                            Text(
                                text = log,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (devices.isEmpty() && accessories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Usb,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "No USB devices connected via OTG/Host.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Plug in a USB keyboard, flash drive, or accessory to inspect its endpoints.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(devices, key = { it.deviceId }) { deviceItem ->
                    UsbDeviceCard(
                        deviceItem = deviceItem,
                        onRequestPermission = { usbManager.requestPermission(deviceItem.rawDevice) },
                        onTestTransfer = { endpointAddress ->
                            usbManager.performBulkTransfer(
                                deviceItem.rawDevice,
                                endpointAddress,
                                byteArrayOf(0x00, 0x01, 0x02, 0x03)
                            )
                        },
                        onTestUsbRequest = { endpointAddress ->
                            usbManager.performUsbRequest(
                                deviceItem.rawDevice,
                                endpointAddress,
                                byteArrayOf(0x00, 0x01, 0x02, 0x03)
                            )
                        },
                        onInspectDescriptors = {
                            usbManager.inspectConnectionDescriptors(deviceItem.rawDevice)
                        },
                        onControlTransfer = {
                            usbManager.performControlTransfer(deviceItem.rawDevice)
                        },
                        onApplyConfigAndInterface = {
                            usbManager.applyConfigurationAndInterface(deviceItem.rawDevice)
                        }
                    )
                }

                if (accessories.isNotEmpty()) {
                    item {
                        Text(
                            text = "USB Accessories (${accessories.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    items(accessories, key = { "${it.manufacturer}_${it.model}_${it.serial ?: ""}" }) { accessoryItem ->
                        UsbAccessoryCard(
                            accessoryItem = accessoryItem,
                            onRequestPermission = { usbManager.requestAccessoryPermission(accessoryItem.rawAccessory) },
                            onOpenAccessory = {
                                val pfd = usbManager.openAccessory(accessoryItem.rawAccessory)
                                val opened = pfd != null
                                pfd?.close()
                                opened
                            },
                            onOpenStreams = {
                                val streams = usbManager.openAccessoryStreams(accessoryItem.rawAccessory)
                                val opened = streams != null
                                streams?.let { (input, output) ->
                                    try {
                                        input.close()
                                    } catch (_: Exception) {}
                                    try {
                                        output.close()
                                    } catch (_: Exception) {}
                                }
                                opened
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Renders a card for an attached USB [accessoryItem] with metadata, authorization, and descriptor/stream test actions. */
@Composable
fun UsbAccessoryCard(
    accessoryItem: UsbAccessoryItem,
    onRequestPermission: () -> Unit,
    onOpenAccessory: () -> Boolean,
    onOpenStreams: () -> Boolean,
    modifier: Modifier = Modifier
) {
    var actionStatus by remember { mutableStateOf<String?>(null) }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${accessoryItem.manufacturer} ${accessoryItem.model}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    accessoryItem.description?.let { desc ->
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (accessoryItem.hasPermission) {
                    Surface(
                        color = Color(0xFFC8E6C9),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Permission OK", fontSize = 10.sp, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = onRequestPermission,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(imageVector = Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Authorize")
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            accessoryItem.version?.let { ver ->
                Text(text = "Version: $ver", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            accessoryItem.uri?.let { uri ->
                Text(text = "URI: $uri", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            accessoryItem.serial?.let { serial ->
                Text(
                    text = "Serial: $serial",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            if (accessoryItem.hasPermission) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            actionStatus = if (onOpenAccessory()) "Accessory FD opened" else "Failed to open FD"
                        }
                    ) {
                        Text("Open FD", fontSize = 11.sp)
                    }
                    FilledTonalButton(
                        onClick = {
                            actionStatus = if (onOpenStreams()) "Accessory streams opened" else "Failed to open streams"
                        }
                    ) {
                        Text("Open Streams", fontSize = 11.sp)
                    }
                }
            }

            actionStatus?.let { status ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** Renders a card for an attached USB [deviceItem] showing VID/PID, permission status, metadata, and expandable interfaces. */
@Composable
fun UsbDeviceCard(
    deviceItem: UsbDeviceItem,
    onRequestPermission: () -> Unit,
    onTestTransfer: (Int) -> Unit,
    onTestUsbRequest: (Int) -> Unit = {},
    onInspectDescriptors: () -> Unit = {},
    onControlTransfer: () -> Unit = {},
    onApplyConfigAndInterface: () -> Unit = {},
) {
    var isExpanded by remember { mutableStateOf(false) }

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deviceItem.productName ?: deviceItem.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "VID: ${deviceItem.vidHex} | PID: ${deviceItem.pidHex}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (deviceItem.hasPermission) {
                    Surface(
                        color = Color(0xFFC8E6C9),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Permission OK", fontSize = 10.sp, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = onRequestPermission,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(imageVector = Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Authorize")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Class info
            Text(
                text = "Class: ${deviceItem.className}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
            deviceItem.manufacturerName?.let {
                Text(
                    text = "Manufacturer: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            deviceItem.serialNumber?.let {
                Text(
                    text = "Serial: $it",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            if (deviceItem.configurations.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                deviceItem.configurations.forEach { cfg ->
                    Text(
                        text = "Config #${cfg.id} (${cfg.name ?: "Default"}): ${cfg.maxPowerMa}mA, " +
                            "selfPowered=${cfg.isSelfPowered}, remoteWakeup=${cfg.isRemoteWakeup}, ifaces=${cfg.interfaceCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (deviceItem.hasPermission) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(onClick = onInspectDescriptors) {
                        Text("FD/Raw", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onControlTransfer) {
                        Text("EP0 Ctrl", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onApplyConfigAndInterface) {
                        Text("Set Cfg/Iface", fontSize = 10.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Toggle Expand Interfaces
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ArrowDropDown else Icons.AutoMirrored.Filled.ArrowRight,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${deviceItem.interfaces.size} Interface(s) & Endpoints",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    deviceItem.interfaces.forEach { iface ->
                        UsbInterfaceCard(
                            iface = iface,
                            hasPermission = deviceItem.hasPermission,
                            onTestTransfer = onTestTransfer,
                            onTestUsbRequest = onTestUsbRequest
                        )
                    }
                }
            }
        }
    }
}

/** Displays a USB interface card with its class/subclass/protocol identifiers and constituent endpoints. */
@Composable
fun UsbInterfaceCard(
    iface: UsbInterfaceSpec,
    hasPermission: Boolean,
    onTestTransfer: (Int) -> Unit,
    onTestUsbRequest: (Int) -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = "Interface #${iface.id}: ${iface.className}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Class 0x%02X / Subclass 0x%02X / Protocol 0x%02X".format(
                    iface.interfaceClass,
                    iface.interfaceSubclass,
                    iface.interfaceProtocol
                ),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))

            iface.endpoints.forEach { ep ->
                UsbEndpointItem(
                    endpoint = ep,
                    hasPermission = hasPermission,
                    onTestTransfer = { onTestTransfer(ep.address) },
                    onTestUsbRequest = { onTestUsbRequest(ep.address) }
                )
            }
        }
    }
}

/** Displays a USB [endpoint] row with direction badge, transfer kind, packet size, and a bulk transfer test button when authorized. */
@Composable
fun UsbEndpointItem(
    endpoint: UsbEndpointSpec,
    hasPermission: Boolean,
    onTestTransfer: () -> Unit,
    onTestUsbRequest: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = when (endpoint.direction) {
                        UsbEndpointDirection.IN -> Color(0xFFE1F5FE)
                        UsbEndpointDirection.OUT -> Color(0xFFFBE9E7)
                    },
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = endpoint.direction.name,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (endpoint.direction) {
                            UsbEndpointDirection.IN -> Color(0xFF0277BD)
                            UsbEndpointDirection.OUT -> Color(0xFFD84315)
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${endpoint.kind.name} (Addr: 0x%02X)".format(endpoint.address),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                text = "Max Packet: ${endpoint.maxPacketSize} B | Interval: ${endpoint.interval} ms",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (endpoint.kind == UsbEndpointKind.BULK && hasPermission) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(
                    onClick = onTestTransfer,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Bulk", fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onTestUsbRequest,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    Text("UsbReq", fontSize = 11.sp)
                }
            }
        }
    }
}
