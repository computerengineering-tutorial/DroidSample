package com.example.droidsample.ui.connectivity

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.connectivity.BluetoothAdapterCapabilities
import com.example.droidsample.connectivity.BluetoothAdapterStatus
import com.example.droidsample.connectivity.BluetoothClassicManager
import com.example.droidsample.connectivity.BluetoothDeviceKind
import com.example.droidsample.connectivity.BluetoothScanMode
import com.example.droidsample.connectivity.ClassicDeviceInfo
import com.example.droidsample.connectivity.DeviceBondStatus
import com.example.droidsample.connectivity.HeadsetProfileSnapshot
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

/** Displays the Classic Bluetooth management view with adapter status, discovery controls, and paired/discovered device lists. */
@Composable
fun BluetoothClassicView(
    classicManager: BluetoothClassicManager,
    modifier: Modifier = Modifier,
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
    var localNameInput by remember(localName) { mutableStateOf(localName.orEmpty()) }
    var serverSocketFeedback by remember { mutableStateOf<String?>(null) }
    var leLookupAddress by remember { mutableStateOf("00:11:22:33:44:55") }
    val scope = rememberCoroutineScope()

    val isAdapterOn = adapterStatus == BluetoothAdapterStatus.ON

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Classic Bluetooth",
                subtitle = "Status: ${adapterStatus.name} · Scan: ${formatScanModeLabel(scanMode)}",
                icon = if (isAdapterOn) Icons.Default.BluetoothConnected else Icons.Default.BluetoothDisabled,
                tone = if (isAdapterOn) LabTone.PRIMARY else LabTone.ERROR,
                headerAction = {
                    IconButton(onClick = {
                        classicManager.refreshPairedDevices()
                        classicManager.refreshAdapterCapabilities()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
            ) {
                LabMetricGrid(
                    columns = 2,
                    metrics = listOf(
                        LabMetric("Paired", "${pairedDevices.size}", tone = LabTone.PRIMARY),
                        LabMetric("Discovered", "${discoveredDevices.size}", tone = LabTone.INFO),
                    ),
                )

                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (isDiscovering) "Cancel Discovery" else "Start Discovery",
                            onClick = { if (isDiscovering) classicManager.cancelDiscovery() else classicManager.startDiscovery() },
                            icon = if (isDiscovering) Icons.Default.Stop else Icons.Default.Search,
                            style = if (isDiscovering) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                            enabled = isAdapterOn,
                        ),
                    ),
                )

                if (isDiscovering) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        lastError?.let { item { LabBanner(message = it, tone = LabTone.ERROR) } }
        lastPairingEvent?.let { item { LabBanner(message = it, tone = LabTone.INFO) } }

        item {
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
            )
        }

        item {
            Text(
                text = "Paired Devices (${pairedDevices.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        if (pairedDevices.isEmpty()) {
            item {
                Text("No bonded Bluetooth devices found.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
            }
        } else {
            items(pairedDevices, key = { "paired_${it.address}" }) { device ->
                ClassicDeviceCard(device = device, onDetailsClick = { selectedDeviceForDetails = device }, onPairClick = null)
            }
        }

        item {
            Text(
                text = "Discovered Devices (${discoveredDevices.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        if (discoveredDevices.isEmpty()) {
            item {
                Text(
                    text = if (isDiscovering) "Scanning for nearby Bluetooth devices..." else "Start discovery to find nearby devices.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        } else {
            items(discoveredDevices, key = { "discovered_${it.address}" }) { device ->
                ClassicDeviceCard(
                    device = device,
                    onDetailsClick = { selectedDeviceForDetails = device },
                    onPairClick = {
                        val raw = device.rawDevice
                        if (raw != null) classicManager.pairDevice(raw) else classicManager.pairDeviceByAddress(device.address)
                    },
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "Server Sockets & Remote LE Lookup",
                icon = Icons.Default.SettingsInputAntenna,
                initialExpanded = false,
            ) {
                val socketActions = buildList {
                    add(LabAction("RFCOMM Listen", {
                        val srv = classicManager.listenRfcommServer("DroidSampleSPP", UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"))
                        serverSocketFeedback = if (srv != null) {
                            runCatching { srv.close() }
                            "RFCOMM server socket opened & closed"
                        } else "RFCOMM server failed"
                    }, style = LabActionStyle.OUTLINED, enabled = isAdapterOn))
                    add(LabAction("L2CAP Listen", {
                        val srv = classicManager.listenL2capServer(secure = true)
                        serverSocketFeedback = if (srv != null) {
                            val psm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) srv.psm else -1
                            runCatching { srv.close() }
                            "L2CAP secure server PSM=$psm"
                        } else "L2CAP secure listen failed"
                    }, style = LabActionStyle.OUTLINED, enabled = isAdapterOn))
                    add(LabAction("L2CAP Insecure", {
                        val srv = classicManager.listenL2capServer(secure = false)
                        serverSocketFeedback = if (srv != null) {
                            val psm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) srv.psm else -1
                            runCatching { srv.close() }
                            "L2CAP insecure server PSM=$psm"
                        } else "L2CAP insecure listen failed"
                    }, style = LabActionStyle.OUTLINED, enabled = isAdapterOn))
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                        add(LabAction("Settings Listen", {
                            scope.launch(Dispatchers.IO) {
                                val srv = classicManager.listenUsingSocketSettings(useL2cap = true)
                                serverSocketFeedback = if (srv != null) {
                                    classicManager.acceptServerSocketOnce(srv, timeoutMs = 150)
                                } else "listenUsingSocketSettings failed"
                            }
                        }, style = LabActionStyle.OUTLINED, enabled = isAdapterOn))
                    }
                }
                LabActionRow(socketActions)

                LabTextField(leLookupAddress, { leLookupAddress = it }, "LE Address (API 33+)", monospace = true)
                LabQuickActions(
                    "Resolve Remote LE Device" to {
                        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BluetoothDevice.ADDRESS_TYPE_RANDOM else 0
                        val leDev = classicManager.getRemoteLeDevice(leLookupAddress, type)
                        serverSocketFeedback = if (leDev != null) {
                            "Resolved LE device ${leDev.address} (${classicManager.decodeAddressType(type)})"
                        } else "getRemoteLeDevice failed"
                    },
                    style = LabActionStyle.OUTLINED,
                )
                serverSocketFeedback?.let { LabBanner(message = it, tone = LabTone.INFO) }
            }
        }
    }

    selectedDeviceForDetails?.let { device ->
        ClassicDeviceDetailsDialog(
            device = device,
            classicManager = classicManager,
            onDismiss = { selectedDeviceForDetails = null },
        )
    }
}

/**
 * Renders a card for a Classic Bluetooth device showing its name, address, class, bond state,
 * optional RSSI, and pair/info actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassicDeviceCard(
    device: ClassicDeviceInfo,
    onDetailsClick: () -> Unit,
    onPairClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val bondTone = when (device.bondState) {
        DeviceBondStatus.BONDED -> LabTone.SUCCESS
        DeviceBondStatus.BONDING -> LabTone.WARNING
        DeviceBondStatus.NONE -> LabTone.NEUTRAL
    }

    LabSectionCard(
        title = device.name,
        subtitle = device.address,
        modifier = modifier,
        headerAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onPairClick != null && device.bondState == DeviceBondStatus.NONE) {
                    LabActionRow(listOf(LabAction("Pair", onPairClick, Icons.Default.Link, LabActionStyle.TONAL)))
                }
                IconButton(onClick = onDetailsClick) {
                    Icon(Icons.Default.Info, contentDescription = "Device info")
                }
            }
        },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LabStatusBadge(device.majorClass, LabTone.INFO)
            LabStatusBadge(formatDeviceKindLabel(device.deviceKind), LabTone.PRIMARY)
            LabStatusBadge(device.bondState.name, bondTone)
            device.rssi?.let { LabStatusBadge("$it dBm", LabTone.NEUTRAL) }
        }
    }
}

/** Shows a modal dialog with technical details and socket/alias/SDP actions for the selected Classic Bluetooth [device]. */
@Composable
fun ClassicDeviceDetailsDialog(
    device: ClassicDeviceInfo,
    classicManager: BluetoothClassicManager,
    onDismiss: () -> Unit,
) {
    var aliasInput by remember(device.address) { mutableStateOf(device.alias.orEmpty()) }
    var psmInput by remember { mutableStateOf("4097") }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Device Technical Specs") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val specRows = buildList {
                    add("Name" to device.name)
                    device.alias?.let { add("Alias" to it) }
                    add("MAC Address" to device.address)
                    add("Bond State" to device.bondState.name)
                    add("Device Kind" to formatDeviceKindLabel(device.deviceKind))
                    add("Major Class" to device.majorClass)
                    add("Class Details" to device.classSummary)
                    device.rssi?.let { add("Signal RSSI" to "$it dBm") }
                    if (device.uuids.isNotEmpty()) add("SDP UUIDs" to "${device.uuids.size} cached")
                    device.rawDevice?.let { add("Identity Address" to classicManager.getIdentityAddressSummary(it)) }
                }
                LabKeyValueList(items = specRows, monospace = true)

                val rawDevice = device.rawDevice
                if (rawDevice != null) {
                    LabTextField(aliasInput, { aliasInput = it }, "Device Alias")

                    val deviceActions = buildList {
                        add(LabAction("Set Alias", {
                            val ok = classicManager.setDeviceAlias(rawDevice, aliasInput.ifBlank { null })
                            actionFeedback = if (ok) "Alias updated" else "Alias update failed"
                        }, style = LabActionStyle.OUTLINED))
                        add(LabAction("Fetch UUIDs", {
                            val ok = classicManager.fetchDeviceUuids(rawDevice)
                            actionFeedback = if (ok) "SDP UUID query started" else "SDP query failed"
                        }, style = LabActionStyle.OUTLINED))
                        if (device.bondState == DeviceBondStatus.NONE) {
                            add(LabAction("Pair", {
                                val ok = classicManager.pairDevice(rawDevice)
                                actionFeedback = if (ok) "Pairing started" else "Pairing failed"
                            }, style = LabActionStyle.TONAL))
                        }
                        add(LabAction("RFCOMM Socket", {
                            val sppUuid = device.uuids.firstOrNull()?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                                ?: UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                            val socket = classicManager.openRfcommSocket(rawDevice, sppUuid, secure = true)
                            actionFeedback = if (socket != null) {
                                val snap = classicManager.inspectSocket(socket)
                                runCatching { socket.close() }
                                "Socket ${snap.connectionTypeLabel} (${snap.remoteAddress ?: "unknown"}): rx=${snap.maxReceivePacketSize} tx=${snap.maxTransmitPacketSize} conn=${snap.isConnected}"
                            } else "RFCOMM socket failed"
                        }, style = LabActionStyle.OUTLINED))
                        add(LabAction("SocketSettings (36+)", {
                            val sppUuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                            val socket = classicManager.createSocketUsingSettings(rawDevice, useL2cap = false, serviceUuid = sppUuid)
                            actionFeedback = if (socket != null) {
                                classicManager.connectAndExchangeSocket(socket, "PING".toByteArray())
                                    .getOrElse { "SocketSettings connect failed: ${it.message}" }
                            } else "createUsingSocketSettings unavailable/failed"
                        }, style = LabActionStyle.OUTLINED))
                        add(LabAction("Confirm Pair", {
                            actionFeedback = "setPairingConfirmation(true) -> ${classicManager.confirmPairing(rawDevice, true)}"
                        }, style = LabActionStyle.OUTLINED))
                        add(LabAction("Set PIN", {
                            actionFeedback = "setPin(0000) -> ${classicManager.submitPairingPin(rawDevice, "0000")}"
                        }, style = LabActionStyle.OUTLINED))
                    }
                    LabActionRow(deviceActions)

                    LabTextField(psmInput, { psmInput = it }, "L2CAP PSM", monospace = true)
                    LabQuickActions(
                        "Open L2CAP" to {
                            val psm = psmInput.toIntOrNull() ?: 4097
                            val socket = classicManager.openL2capChannel(rawDevice, psm, secure = true)
                            actionFeedback = if (socket != null) {
                                val snap = classicManager.inspectSocket(socket)
                                runCatching { socket.close() }
                                "Socket ${snap.connectionTypeLabel} (${snap.remoteAddress ?: "unknown"}, PSM $psm): rx=${snap.maxReceivePacketSize} tx=${snap.maxTransmitPacketSize}"
                            } else "L2CAP channel failed"
                        },
                        style = LabActionStyle.OUTLINED,
                    )
                }

                actionFeedback?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

/** Displays collapsible local Bluetooth adapter capabilities, local name editing, scan mode, and profile connection states. */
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
    modifier: Modifier = Modifier,
) {
    LabCollapsibleSection(
        title = "Adapter Capabilities & Profiles",
        subtitle = "Scan: ${formatScanModeLabel(capabilities.scanMode)} · Profiles: ${formatProfileState(headsetState)}/${formatProfileState(a2dpState)}/${formatProfileState(gattState)}",
        initialExpanded = false,
        modifier = modifier,
    ) {
        LabTextField(localNameInput, onLocalNameInputChange, "Local Adapter Name")
        LabActionRow(
            listOf(
                LabAction("Rename", onSetLocalName, style = LabActionStyle.TONAL, enabled = localNameInput.isNotBlank()),
                LabAction("Refresh", onRefreshCapabilities, Icons.Default.Refresh, LabActionStyle.OUTLINED),
            ),
        )

        LabBooleanList(
            "Adapter Available" to capabilities.isAvailable,
            "LE 2M PHY" to capabilities.isLe2MPhySupported,
            "LE Coded PHY" to capabilities.isLeCodedPhySupported,
            "Extended Adv" to capabilities.isLeExtendedAdvertisingSupported,
            "LE Audio" to capabilities.isLeAudioSupported,
        )

        val hfpSummary = if (headsetProfile.isProxyConnected) {
            "${headsetProfile.connectedDeviceCount} dev · ${headsetProfile.activeDeviceName ?: "None"} · ${headsetProfile.audioStateLabel}"
        } else "Unbound"

        LabKeyValueList(
            "Scan Mode" to formatScanModeLabel(capabilities.scanMode),
            "Discoverable Timeout" to "${capabilities.discoverableTimeoutSeconds} s",
            "Max Adv Bytes" to "${capabilities.leMaximumAdvertisingDataLength} B",
            "Max Audio Devices" to "${capabilities.maxConnectedAudioDevices}",
            "Profiles (HFP/A2DP/GATT)" to "${formatProfileState(headsetState)}/${formatProfileState(a2dpState)}/${formatProfileState(gattState)}",
            "HFP Proxy" to hfpSummary,
            monospace = true,
        )

        if (headsetProfile.isProxyConnected && headsetProfile.connectedDeviceCount > 0) {
            LabKeyValueList("HFP Features" to "NR=${headsetProfile.isNoiseReductionSupported} · VR=${headsetProfile.isVoiceRecognitionSupported}", monospace = true)
            LabQuickActions(
                "Refresh HFP" to onRefreshHeadset,
                "Start VR" to onStartVoiceRecognition,
                "Stop VR" to onStopVoiceRecognition,
                "HFP AT" to onSendHeadsetVendorCommand,
                style = LabActionStyle.OUTLINED,
            )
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
