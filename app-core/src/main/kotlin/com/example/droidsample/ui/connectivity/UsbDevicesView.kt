package com.example.droidsample.ui.connectivity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.connectivity.UsbAccessoryItem
import com.example.droidsample.connectivity.UsbDeviceItem
import com.example.droidsample.connectivity.UsbEndpointDirection
import com.example.droidsample.connectivity.UsbEndpointKind
import com.example.droidsample.connectivity.UsbEndpointSpec
import com.example.droidsample.connectivity.UsbHostManager
import com.example.droidsample.connectivity.UsbInterfaceSpec
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/** Displays the USB Host inspector with attached device counts, expandable device/accessory cards, and activity logs. */
@Composable
fun UsbDevicesView(
    usbManager: UsbHostManager,
    modifier: Modifier = Modifier,
) {
    val devices by usbManager.devices.collectAsState()
    val accessories by usbManager.accessories.collectAsState()
    val logs by usbManager.statusLogs.collectAsState()

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "USB Host Inspector",
                subtitle = "${devices.size} device(s) · ${accessories.size} accessory(ies)",
                icon = Icons.Default.Usb,
                columns = 2,
                headerAction = {
                    IconButton(onClick = {
                        usbManager.refreshDevices()
                        usbManager.refreshAccessories()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
                metrics = listOf(
                    LabMetric("USB Devices", "${devices.size}", tone = if (devices.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Accessories", "${accessories.size}", tone = if (accessories.isNotEmpty()) LabTone.INFO else LabTone.NEUTRAL),
                ),
            )
        }

        if (devices.isEmpty() && accessories.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.Usb,
                    title = "No USB devices connected via OTG/Host",
                    subtitle = "Plug in a USB keyboard, flash drive, or accessory to inspect its endpoints.",
                )
            }
        } else {
            items(devices, key = { it.deviceId }) { deviceItem ->
                UsbDeviceCard(
                    deviceItem = deviceItem,
                    onRequestPermission = { usbManager.requestPermission(deviceItem.rawDevice) },
                    onTestTransfer = { ep -> usbManager.performBulkTransfer(deviceItem.rawDevice, ep, byteArrayOf(0x00, 0x01, 0x02, 0x03)) },
                    onTestUsbRequest = { ep -> usbManager.performUsbRequest(deviceItem.rawDevice, ep, byteArrayOf(0x00, 0x01, 0x02, 0x03)) },
                    onInspectDescriptors = { usbManager.inspectConnectionDescriptors(deviceItem.rawDevice) },
                    onControlTransfer = { usbManager.performControlTransfer(deviceItem.rawDevice) },
                    onApplyConfigAndInterface = { usbManager.applyConfigurationAndInterface(deviceItem.rawDevice) },
                )
            }

            if (accessories.isNotEmpty()) {
                item {
                    Text(
                        text = "USB Accessories (${accessories.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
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
                                runCatching { input.close() }
                                runCatching { output.close() }
                            }
                            opened
                        },
                    )
                }
            }
        }

        item {
            LabLogConsole(title = "USB Host Activity Logs", logs = logs)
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
    modifier: Modifier = Modifier,
) {
    var actionStatus by remember { mutableStateOf<String?>(null) }

    LabSectionCard(
        title = "${accessoryItem.manufacturer} ${accessoryItem.model}",
        subtitle = accessoryItem.description,
        modifier = modifier,
        badge = {
            if (accessoryItem.hasPermission) {
                LabStatusBadge("Permission OK", LabTone.SUCCESS)
            } else {
                LabActionRow(listOf(LabAction("Authorize", onRequestPermission, Icons.Default.Lock, LabActionStyle.TONAL)))
            }
        },
    ) {
        val meta = buildList {
            accessoryItem.version?.let { add("Version" to it) }
            accessoryItem.uri?.let { add("URI" to it) }
            accessoryItem.serial?.let { add("Serial" to it) }
        }
        if (meta.isNotEmpty()) LabKeyValueList(items = meta, monospace = true)

        if (accessoryItem.hasPermission) {
            LabQuickActions(
                "Open FD" to { actionStatus = if (onOpenAccessory()) "Accessory FD opened" else "Failed to open FD" },
                "Open Streams" to { actionStatus = if (onOpenStreams()) "Accessory streams opened" else "Failed to open streams" },
                style = LabActionStyle.TONAL,
            )
        }

        actionStatus?.let { LabBanner(message = it, tone = LabTone.INFO) }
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
    LabSectionCard(
        title = deviceItem.productName ?: deviceItem.deviceName,
        subtitle = "VID: ${deviceItem.vidHex} | PID: ${deviceItem.pidHex}",
        badge = {
            if (deviceItem.hasPermission) {
                LabStatusBadge("Permission OK", LabTone.SUCCESS)
            } else {
                LabActionRow(listOf(LabAction("Authorize", onRequestPermission, Icons.Default.Lock, LabActionStyle.TONAL)))
            }
        },
    ) {
        val details = buildList {
            add("Class" to deviceItem.className)
            deviceItem.manufacturerName?.let { add("Manufacturer" to it) }
            deviceItem.serialNumber?.let { add("Serial" to it) }
            deviceItem.configurations.forEach { cfg ->
                add(
                    "Config #${cfg.id}" to "${cfg.name ?: "Default"} · ${cfg.maxPowerMa}mA · self=${cfg.isSelfPowered}, wake=${cfg.isRemoteWakeup}, ifaces=${cfg.interfaceCount}",
                )
            }
        }
        LabKeyValueList(items = details, monospace = true)

        if (deviceItem.hasPermission) {
            LabQuickActions(
                "FD/Raw" to onInspectDescriptors,
                "EP0 Ctrl" to onControlTransfer,
                "Set Cfg/Iface" to onApplyConfigAndInterface,
                style = LabActionStyle.OUTLINED,
            )
        }

        LabCollapsibleSection(
            title = "${deviceItem.interfaces.size} Interface(s) & Endpoints",
            initialExpanded = false,
        ) {
            deviceItem.interfaces.forEach { iface ->
                UsbInterfaceCard(
                    iface = iface,
                    hasPermission = deviceItem.hasPermission,
                    onTestTransfer = onTestTransfer,
                    onTestUsbRequest = onTestUsbRequest,
                )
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
    onTestUsbRequest: (Int) -> Unit = {},
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Interface #${iface.id}: ${iface.className}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Class 0x%02X / Subclass 0x%02X / Protocol 0x%02X".format(iface.interfaceClass, iface.interfaceSubclass, iface.interfaceProtocol),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            iface.endpoints.forEach { ep ->
                UsbEndpointItem(
                    endpoint = ep,
                    hasPermission = hasPermission,
                    onTestTransfer = { onTestTransfer(ep.address) },
                    onTestUsbRequest = { onTestUsbRequest(ep.address) },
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
    onTestUsbRequest: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                LabStatusBadge(
                    text = endpoint.direction.name,
                    tone = if (endpoint.direction == UsbEndpointDirection.IN) LabTone.INFO else LabTone.WARNING,
                )
                Text(
                    text = "${endpoint.kind.name} (Addr: 0x%02X)".format(endpoint.address),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                )
            }
            Text(
                text = "${endpoint.maxPacketSize} B · ${endpoint.interval} ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (endpoint.kind == UsbEndpointKind.BULK && hasPermission) {
            LabActionRow(
                listOf(
                    LabAction("Bulk", onTestTransfer, Icons.AutoMirrored.Filled.Send, LabActionStyle.TONAL),
                    LabAction("UsbReq", onTestUsbRequest, style = LabActionStyle.OUTLINED),
                ),
            )
        }
    }
}
