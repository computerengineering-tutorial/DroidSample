package com.example.droidsample.ui.localnet

import android.Manifest
import android.net.wifi.ScanResult
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.GroupRemove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.example.droidsample.localnet.WifiBandAndPasspointLab
import com.example.droidsample.localnet.WifiDirectP2pManager
import com.example.droidsample.localnet.WifiP2pConnectionState
import com.example.droidsample.localnet.WifiP2pDeviceStatus
import com.example.droidsample.localnet.WifiP2pIpProvisioningMode
import com.example.droidsample.localnet.WifiP2pMessage
import com.example.droidsample.localnet.WifiP2pOperatingBand
import com.example.droidsample.localnet.WifiP2pPeer
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch
import java.io.File

/** Wi-Fi Direct (P2P) tab for peer discovery, group connection, and socket messaging. */
@Composable
internal fun WifiDirectTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context, scope) { WifiDirectP2pManager(context, scope) }

    DisposableEffect(manager) { onDispose { manager.close() } }

    val isSupported by manager.isP2pSupported.collectAsState()
    val isEnabled by manager.isP2pEnabled.collectAsState()
    val peers by manager.peers.collectAsState()
    val connectionState by manager.connectionState.collectAsState()
    val serviceEvents by manager.serviceEvents.collectAsState()
    val wfdSummary by manager.wfdSummary.collectAsState()
    val chatMessages = remember { mutableStateListOf<WifiP2pMessage>() }

    LaunchedEffect(manager) { manager.messages.collect { chatMessages.add(0, it) } }

    val requiredPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.NEARBY_WIFI_DEVICES else Manifest.permission.ACCESS_FINE_LOCATION
    }
    var hasPermission by remember { mutableStateOf(manager.hasRequiredPermission()) }
    val permissionState = rememberLabPermissionState(listOf(requiredPermission)) {
        hasPermission = it.values.all { g -> g } || manager.hasRequiredPermission()
    }

    var actionFeedback by remember { mutableStateOf<String?>(null) }
    var tcpServerRunning by remember { mutableStateOf(false) }
    var tcpPortInput by remember { mutableStateOf(WifiDirectP2pManager.DEFAULT_PORT.toString()) }
    var targetHostInput by remember { mutableStateOf("") }
    var targetMacInput by remember { mutableStateOf("02:00:00:00:00:00") }
    var selectedBand by remember { mutableStateOf(WifiP2pOperatingBand.AUTO) }
    var selectedIpMode by remember { mutableStateOf(WifiP2pIpProvisioningMode.IPV4_DHCP) }
    var bootstrappingPassphrase by remember { mutableStateOf("") }
    var persistentMode by remember { mutableStateOf(false) }
    var operatingFreqInput by remember { mutableStateOf("") }
    var wfdContentProtection by remember { mutableStateOf(false) }
    var wfdCoupledSrc by remember { mutableStateOf(false) }
    var wfdCoupledSink by remember { mutableStateOf(false) }
    var messageInput by remember { mutableStateOf("") }
    val bandAndPasspointLab = remember(context) { WifiBandAndPasspointLab(context) }
    var bandSupportSnapshot by remember { mutableStateOf(bandAndPasspointLab.probeWifiBandSupport()) }
    var ppsMoXmlInput by remember { mutableStateOf(WifiBandAndPasspointLab.SAMPLE_PPS_MO_XML) }
    var ppsMoResult by remember { mutableStateOf(bandAndPasspointLab.parsePasspointMoText(ppsMoXmlInput)) }

    LaunchedEffect(connectionState) {
        val ownerIp = (connectionState as? WifiP2pConnectionState.Connected)?.group?.groupOwnerAddress
        if (!ownerIp.isNullOrBlank() && targetHostInput.isBlank()) targetHostInput = ownerIp
    }

    /** Launches an asynchronous P2P operation and surfaces the outcome in [actionFeedback]. */
    fun <T> launchFeedback(
        failureLabel: String,
        onSuccess: (T) -> String,
        block: suspend () -> Result<T>,
    ) {
        scope.launch {
            actionFeedback = block().fold(
                onSuccess = onSuccess,
                onFailure = { it.message ?: failureLabel },
            )
        }
    }

    val (statusTitle, statusMsg, statusTone) = when (val state = connectionState) {
        WifiP2pConnectionState.Unavailable -> Triple("Wi-Fi Direct Unavailable", if (!isSupported) "Hardware feature android.hardware.wifi.direct not present" else "Wi-Fi P2P is disabled", LabTone.WARNING)
        WifiP2pConnectionState.Idle -> Triple("Wi-Fi Direct Ready", if (isEnabled) "P2P enabled — discover peers or form a group" else "Waiting for Wi-Fi P2P radio state", LabTone.NEUTRAL)
        WifiP2pConnectionState.Discovering -> Triple("Discovering Peers...", "Scanning for nearby Wi-Fi Direct devices", LabTone.PRIMARY)
        is WifiP2pConnectionState.Connecting -> Triple("Connecting...", "Target MAC: ${state.deviceAddress}", LabTone.PRIMARY)
        is WifiP2pConnectionState.Connected -> Triple(if (state.group.isGroupOwner) "Group Owner Active" else "Connected as Client", "GO IP: ${state.group.groupOwnerAddress ?: "pending"}", LabTone.SUCCESS)
        is WifiP2pConnectionState.Error -> Triple("P2P Error (${state.reasonCode ?: "ERR"})", state.message, LabTone.ERROR)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Wi-Fi Direct Overview",
                icon = Icons.Default.WifiTethering,
                columns = 3,
                metrics = listOf(
                    LabMetric("Radio", if (isEnabled) "ENABLED" else "DISABLED", tone = if (isEnabled) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Peers", "${peers.size}", tone = if (peers.isNotEmpty()) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Messages", "${chatMessages.size}", tone = if (chatMessages.isNotEmpty()) LabTone.PRIMARY else LabTone.NEUTRAL),
                ),
            )
        }

        item { LabBanner(message = statusMsg, title = statusTitle, tone = statusTone) }

        if (!hasPermission) {
            item {
                LabPermissionBanner(
                    state = permissionState,
                    title = "Wi-Fi Direct Permission Required",
                    description = "Grant ${requiredPermission.substringAfterLast('.')} to discover and connect P2P peers.",
                )
            }
        }

        item {
            LabSectionCard(title = "Group & Discovery Controls", icon = Icons.Default.WifiTethering) {
                LabActionRow(
                    listOf(
                        LabAction("Discover Peers", { launchFeedback("Discovery failed", { "Peer discovery started" }) { manager.discoverPeers() } }, Icons.Default.Search, enabled = isSupported),
                        LabAction("Create Group", { launchFeedback("Create group failed", { "Autonomous group created" }) { manager.createGroup() } }, Icons.Default.GroupAdd, LabActionStyle.TONAL, enabled = isSupported),
                        LabAction("Remove Group", { launchFeedback("Remove group failed", { tcpServerRunning = false; "Group removed" }) { manager.removeGroup() } }, Icons.Default.GroupRemove, LabActionStyle.OUTLINED, enabled = isSupported),
                    ),
                )
                LabQuickActions(
                    "Stop Discovery" to { launchFeedback("Stop discovery failed", { "Peer discovery stopped" }) { manager.stopPeerDiscovery() } },
                    "Cancel Connect" to { launchFeedback("Cancel connect failed", { "Connection cancelled" }) { manager.cancelConnect() } },
                    "Social Channels" to { launchFeedback("Social discovery failed", { "Social channel discovery started" }) { manager.discoverPeersOnSocialChannels() } },
                    "Freq 2437 MHz" to { launchFeedback("Freq discovery failed", { "2437 MHz discovery started" }) { manager.discoverPeersOnSpecificFrequency(2437) } },
                    "Start Discovery (Cfg)" to { launchFeedback("Start peer discovery failed", { "Configured peer discovery started" }) { manager.startPeerDiscovery() } },
                    "Start Listening" to { launchFeedback("Start listening failed", { "P2P listening started" }) { manager.startListening() } },
                    "Stop Listening" to { launchFeedback("Stop listening failed", { "P2P listening stopped" }) { manager.stopListening() } },
                    "Listen State" to { launchFeedback("Get listen state failed", { "Listen state: $it" }) { manager.getListenState() } },
                    style = LabActionStyle.OUTLINED,
                    enabled = isSupported,
                )
            }
        }

        actionFeedback?.let { feedback -> item { LabBanner(message = feedback, tone = LabTone.INFO) } }

        (connectionState as? WifiP2pConnectionState.Connected)?.group?.let { group ->
            item {
                val infoItems = buildList {
                    add("Group Formed" to if (group.isGroupFormed) "Yes" else "No")
                    add("Role" to if (group.isGroupOwner) "Group Owner" else "Client")
                    add("GO Address" to (group.groupOwnerAddress ?: "N/A"))
                    add("SSID" to (group.networkName ?: "N/A"))
                    add("Passphrase" to (group.passphrase ?: "N/A"))
                    add("Clients" to "${group.clients.size}")
                    group.frequencyMhz?.let { add("Frequency" to "$it MHz") }
                    group.groupOwnerBssid?.let { add("GO BSSID" to it) }
                    group.securityType?.let { add("Security Type" to it.toString()) }
                }
                LabInfoSection("Active Group Info", *infoItems.toTypedArray(), tone = LabTone.SUCCESS, monospace = true, copyable = true)
            }
        }

        if (peers.isEmpty()) {
            item { LabEmptyState(Icons.Default.WifiTethering, "No Peers Discovered", "Tap 'Discover Peers' with Wi-Fi enabled.") }
        } else {
            items(peers, key = { it.deviceAddress }) { peer ->
                WifiP2pPeerCard(
                    peer = peer,
                    onConnect = {
                        launchFeedback("Connect failed", { "Connection initiated to ${peer.deviceName.ifBlank { peer.deviceAddress }}" }) {
                            manager.connectToPeer(peer.deviceAddress)
                        }
                    },
                )
            }
        }

        item {
            LabSectionCard(title = "TCP Socket Server & Chat") {
                LabSwitchRow(
                    title = "Group Owner TCP Server",
                    subtitle = if (tcpServerRunning) "Listening on port $tcpPortInput" else "Stopped",
                    checked = tcpServerRunning,
                    onCheckedChange = { shouldRun ->
                        val port = tcpPortInput.toIntOrNull() ?: WifiDirectP2pManager.DEFAULT_PORT
                        if (shouldRun) {
                            manager.startGroupOwnerServer(port = port)
                            tcpServerRunning = true
                            actionFeedback = "TCP server listening on port $port"
                        } else {
                            manager.stopTcpServer()
                            tcpServerRunning = false
                            actionFeedback = "TCP server stopped"
                        }
                    },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(targetHostInput, { targetHostInput = it }, "Target Host IP", Modifier.weight(2f), placeholder = "192.168.49.1", monospace = true)
                    LabTextField(tcpPortInput, { tcpPortInput = it.filter(Char::isDigit) }, "Port", Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Number)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    LabTextField(messageInput, { messageInput = it }, "TCP Message", Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            val host = targetHostInput.trim()
                            val text = messageInput.trim()
                            val port = tcpPortInput.toIntOrNull() ?: WifiDirectP2pManager.DEFAULT_PORT
                            if (host.isNotEmpty() && text.isNotEmpty()) {
                                launchFeedback("Send failed", { messageInput = ""; "Sent message to $host:$port" }) {
                                    manager.sendTextMessage(host, text, port)
                                }
                            }
                        },
                        enabled = targetHostInput.isNotBlank() && messageInput.isNotBlank(),
                    ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Text") }
                    IconButton(
                        onClick = {
                            val host = targetHostInput.trim()
                            val port = tcpPortInput.toIntOrNull() ?: WifiDirectP2pManager.DEFAULT_PORT
                            if (host.isNotEmpty()) {
                                launchFeedback("File send failed", { "Streamed p2p_note.txt to $host:$port" }) {
                                    val payload = "DroidSample P2P note @ ${System.currentTimeMillis()}".encodeToByteArray()
                                    val tempFile = File(context.cacheDir, "p2p_note.txt").apply { writeBytes(payload) }
                                    manager.sendFile(hostAddress = host, file = tempFile, port = port)
                                }
                            }
                        },
                        enabled = targetHostInput.isNotBlank(),
                    ) { Icon(Icons.Default.AttachFile, contentDescription = "Send Sample File") }
                }
            }
        }

        if (chatMessages.isNotEmpty()) {
            item {
                LabLogConsole(
                    title = "Socket Message Log",
                    logs = chatMessages.map { msg ->
                        val sender = if (msg.isIncoming) "From ${msg.senderAddress}" else "Outgoing"
                        val body = if (msg.isFile) "File: ${msg.fileName ?: "unknown"} (${msg.byteCount} B) — ${msg.content}" else msg.content
                        "[${LabFormatters.formatTimestamp(msg.timestampMs)}] $sender: $body"
                    },
                )
            }
        }

        item {
            LabCollapsibleSection("Capabilities & State Diagnostics", initialExpanded = false) {
                LabBooleanList(
                    "Channel-Constrained Discovery" to manager.isChannelConstrainedDiscoverySupported(),
                    "Group Client Removal" to manager.isGroupClientRemovalSupported(),
                    "GO IPv6 Link-Local" to manager.isGroupOwnerIPv6LinkLocalAddressProvided(),
                    "PCC Mode" to manager.isPccModeSupported(),
                    "Vendor Elements" to manager.isSetVendorElementsSupported(),
                    "Wi-Fi Direct R2" to manager.isWiFiDirectR2Supported(),
                )
                LabKeyValueRow("Max Vendor IE Bytes", "${manager.getP2pMaxAllowedVendorElementsLengthBytes()}", monospace = true)
                LabQuickActions(
                    "Device Info" to { launchFeedback("Device info failed", { "Device: ${it?.deviceName ?: "none"}" }) { manager.requestDeviceInfo() } },
                    "Discovery State" to { launchFeedback("Discovery state failed", { "Discovery state: $it" }) { manager.requestDiscoveryState() } },
                    "Network Info" to {
                        @Suppress("DEPRECATION")
                        launchFeedback("NetworkInfo failed", { "NetworkInfo: ${it?.state}" }) { manager.requestNetworkInfo() }
                    },
                    "P2P State" to { launchFeedback("P2P state failed", { "P2P state: $it" }) { manager.requestP2pState() } },
                    "Request DIR" to { launchFeedback("Request DIR failed", { it }) { manager.requestDirInfo() } },
                    "Validate DIR" to { launchFeedback("Validate DIR failed", { "DIR valid: $it" }) { manager.validateDirInfo(targetMacInput.trim()) } },
                    "Register Listener" to { actionFeedback = manager.registerWifiP2pListener().fold(onSuccess = { "WifiP2pListener registered" }, onFailure = { it.message ?: "Register listener failed" }) },
                    "Unregister Listener" to { actionFeedback = manager.unregisterWifiP2pListener().fold(onSuccess = { "WifiP2pListener unregistered" }, onFailure = { it.message ?: "Unregister listener failed" }) },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabCollapsibleSection("Service Discovery (DNS-SD / UPnP / USD)", initialExpanded = false) {
                LabQuickActions(
                    "Add Local Svc" to { launchFeedback("Add local service failed", { "Local service added" }) { manager.addLocalService() } },
                    "Remove Local Svc" to { launchFeedback("Remove local service failed", { "Local service removed" }) { manager.removeLocalService() } },
                    "Clear Local Svcs" to { launchFeedback("Clear local services failed", { "Local services cleared" }) { manager.clearLocalServices() } },
                    "Add Svc Req" to { launchFeedback("Add service request failed", { "Service request added" }) { manager.addServiceRequest() } },
                    "Remove Svc Req" to { launchFeedback("Remove service request failed", { "Service request removed" }) { manager.removeServiceRequest() } },
                    "Clear Svc Reqs" to { launchFeedback("Clear service requests failed", { "Service requests cleared" }) { manager.clearServiceRequests() } },
                    "Discover Svcs" to { launchFeedback("Discover services failed", { "Service discovery started" }) { manager.discoverServices() } },
                    "Svc Resp Listener" to { actionFeedback = manager.setServiceResponseListener().fold(onSuccess = { "ServiceResponseListener set" }, onFailure = { it.message ?: "Set listener failed" }) },
                    "DNS-SD Listeners" to { actionFeedback = manager.setDnsSdResponseListeners().fold(onSuccess = { "DNS-SD listeners set" }, onFailure = { it.message ?: "Set DNS-SD failed" }) },
                    "UPnP Listener" to { actionFeedback = manager.setUpnpServiceResponseListener().fold(onSuccess = { "UPnP listener set" }, onFailure = { it.message ?: "Set UPnP failed" }) },
                    "USD Discover" to { launchFeedback("USD discovery failed", { "USD service discovery started" }) { manager.discoverUsdBasedServices() } },
                    "USD Advertise" to { launchFeedback("USD advertise failed", { "USD local service advertised" }) { manager.startUsdBasedLocalServiceAdvertisement() } },
                    "USD Svc Req" to { launchFeedback("USD service request failed", { "USD service request added" }) { manager.addUsdServiceRequest() } },
                    style = LabActionStyle.TONAL,
                )
            }
        }

        item {
            LabCollapsibleSection("Approver, Client, WFD & Vendor IEs", initialExpanded = false) {
                LabTextField(targetMacInput, { targetMacInput = it }, "Peer MAC Address", monospace = true)
                LabQuickActions(
                    "Remove Client" to { launchFeedback("Remove client failed", { "Client removed" }) { manager.removeClient(targetMacInput.trim()) } },
                    "Add Approver" to { actionFeedback = manager.addExternalApprover(targetMacInput.trim()).fold(onSuccess = { "External approver added" }, onFailure = { it.message ?: "Add approver failed" }) },
                    "Remove Approver" to { launchFeedback("Remove approver failed", { "External approver removed" }) { manager.removeExternalApprover(targetMacInput.trim()) } },
                    "Accept Conn Req" to { launchFeedback("Set conn result failed", { "Connection request result set" }) { manager.setConnectionRequestResult(targetMacInput.trim()) } },
                    "Enable WFD" to { launchFeedback("Set WFD failed", { "WFD info enabled" }) { manager.setWfdInfo(enabled = true, contentProtectionSupported = wfdContentProtection, coupledSinkAtSource = wfdCoupledSrc, coupledSinkAtSink = wfdCoupledSink) } },
                    "Disable WFD" to { launchFeedback("Disable WFD failed", { "WFD info disabled" }) { manager.setWfdInfo(enabled = false) } },
                    "Set Vendor IEs" to {
                        launchFeedback("Set vendor elements failed", { "Vendor elements updated" }) {
                            val elements = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                listOf(ScanResult.InformationElement(221, 0, byteArrayOf(0x00, 0x50, 0xF2.toByte(), 0x09)))
                            } else {
                                emptyList()
                            }
                            manager.setVendorElements(elements)
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                LabSwitchList(
                    Triple("WFD HDCP", wfdContentProtection) { wfdContentProtection = it },
                    Triple("Coupled Src", wfdCoupledSrc) { wfdCoupledSrc = it },
                    Triple("Coupled Sink", wfdCoupledSink) { wfdCoupledSink = it },
                )
                Text("P2P Config Builder & MAC Check (API 29–36)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Operating Band", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(WifiP2pOperatingBand.entries, selectedBand, { selectedBand = it }, { it.name.removePrefix("BAND_") })
                Text("IP Provisioning Mode (API 33+)", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(WifiP2pIpProvisioningMode.entries, selectedIpMode, { selectedIpMode = it }, { it.name })
                LabTextField(bootstrappingPassphrase, { bootstrappingPassphrase = it }, "Bootstrapping Passphrase (API 36+, Optional)")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    LabTextField(operatingFreqInput, { operatingFreqInput = it.filter(Char::isDigit) }, "Op Freq MHz (Opt)", Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Number)
                    FilterChip(selected = persistentMode, onClick = { persistentMode = !persistentMode }, label = { Text("Persistent") })
                }
                LabQuickActions(
                    "Connect w/ Config" to {
                        launchFeedback("Builder connect failed", { "Connecting with Builder config" }) {
                            manager.connectToPeerWithConfig(
                                deviceAddress = targetMacInput.trim(),
                                operatingBand = selectedBand,
                                ipProvisioningMode = selectedIpMode,
                                bootstrappingPassphrase = bootstrappingPassphrase.trim().takeIf { it.isNotEmpty() },
                                enablePersistentMode = persistentMode,
                                operatingFrequencyMhz = operatingFreqInput.toIntOrNull() ?: 0,
                            )
                        }
                    },
                    "Inspect Broadcast MAC" to {
                        val broadcastBytes = ByteArray(6) { 0xFF.toByte() }
                        actionFeedback = manager.inspectMacAddress(broadcastBytes).fold(onSuccess = { it }, onFailure = { it.message ?: "MAC inspect failed" })
                    },
                )
                wfdSummary?.let { wfd ->
                    val wfdRows = buildList {
                        add("WFD Enabled / R2" to "${wfd.isEnabled} / ${wfd.isR2Supported}")
                        add("WFD Info / R2 Info" to "0x${wfd.deviceInfo.toString(16)} / 0x${wfd.r2DeviceInfo.toString(16)}")
                        add("WFD Port / Max Mbps" to "${wfd.controlPort} / ${wfd.maxThroughput}")
                        add("WFD HDCP / Coupled" to "${wfd.isContentProtectionSupported} / src=${wfd.isCoupledSinkSupportedAtSource}, sink=${wfd.isCoupledSinkSupportedAtSink}")
                        if (wfd.decodedCapabilities.isNotBlank()) add("WFD Capabilities" to wfd.decodedCapabilities)
                    }
                    LabKeyValueList(items = wfdRows, monospace = true)
                }
            }
        }

        if (serviceEvents.isNotEmpty()) {
            item { LabLogConsole("P2P Service & Listener Log", serviceEvents) }
        }

        item {
            LabCollapsibleSection(
                title = "Wi-Fi Band Support & Passpoint MO (PpsMoParser)",
                icon = Icons.Default.WifiTethering,
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Refresh Band Capabilities", {
                            bandSupportSnapshot = bandAndPasspointLab.probeWifiBandSupport()
                        }, style = LabActionStyle.TONAL),
                    ),
                )
                if (bandSupportSnapshot.error != null) {
                    LabBanner(message = bandSupportSnapshot.error.orEmpty(), tone = LabTone.ERROR)
                }
                LabBooleanList(
                    "WifiManager Service" to bandSupportSnapshot.isWifiManagerAvailable,
                    "2.4 GHz Band" to bandSupportSnapshot.is24GHzSupported,
                    "5 GHz Band" to bandSupportSnapshot.is5GHzSupported,
                    "6 GHz Band (API 30+)" to bandSupportSnapshot.is6GHzSupported,
                    "60 GHz Band (API 31+)" to bandSupportSnapshot.is60GHzSupported,
                )
                LabTextField(
                    value = ppsMoXmlInput,
                    onValueChange = { ppsMoXmlInput = it },
                    label = "Passpoint PPS MO XML (PpsMoParser)",
                    singleLine = false,
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Parse PPS MO", {
                            ppsMoResult = bandAndPasspointLab.parsePasspointMoText(ppsMoXmlInput)
                        }),
                        LabAction("Reset Sample", {
                            ppsMoXmlInput = WifiBandAndPasspointLab.SAMPLE_PPS_MO_XML
                            ppsMoResult = bandAndPasspointLab.parsePasspointMoText(ppsMoXmlInput)
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
                if (ppsMoResult.error != null) {
                    LabBanner(message = ppsMoResult.error.orEmpty(), tone = LabTone.ERROR)
                }
                LabKeyValueList(
                    "API Supported (26+)" to ppsMoResult.isSupportedApi.toString(),
                    "Parsed Successfully" to ppsMoResult.parsedSuccessfully.toString(),
                    "HomeSP FQDN" to ppsMoResult.fqdn.ifBlank { "-" },
                    "Friendly Name" to ppsMoResult.friendlyName.ifBlank { "-" },
                    "Credential Realm" to ppsMoResult.realm.ifBlank { "-" },
                    "Unique ID" to ppsMoResult.uniqueId.ifBlank { "-" },
                    "OSU Provisioned" to ppsMoResult.isOsuProvisioned.toString(),
                    "Summary" to ppsMoResult.summary.ifBlank { "-" },
                    monospace = true,
                )
            }
        }
    }
}

/** Card displaying a discovered [WifiP2pPeer] and a connect action. */
@Composable
private fun WifiP2pPeerCard(
    peer: WifiP2pPeer,
    onConnect: () -> Unit,
) {
    val statusText = "${peer.status.name}${if (peer.isGroupOwner) " • GO" else ""}"
    val isConnected = peer.status == WifiP2pDeviceStatus.CONNECTED
    val rows = buildList {
        peer.primaryDeviceType?.let { type -> add("Type" to "$type${peer.secondaryDeviceType?.let { " / $it" } ?: ""}") }
        peer.ipAddress?.let { add("IP" to it) }
        peer.wpsSummary?.let { add("WPS" to it) }
        peer.bootstrappingSummary?.let { add("R2 Bootstrapping" to it) }
        peer.wfdSummary?.let { add("WFD" to it) }
    }
    LabSectionCard(
        title = peer.deviceName.ifBlank { "Unnamed Peer" },
        subtitle = peer.deviceAddress,
        tone = if (isConnected) LabTone.SUCCESS else LabTone.NEUTRAL,
        badge = { LabStatusBadge(statusText, tone = if (isConnected) LabTone.SUCCESS else LabTone.PRIMARY) },
    ) {
        if (rows.isNotEmpty()) LabKeyValueList(items = rows, monospace = true)
        LabActionRow(
            listOf(
                LabAction(
                    label = if (isConnected) "Connected" else "Connect",
                    onClick = onConnect,
                    style = LabActionStyle.TONAL,
                    enabled = !isConnected,
                ),
            ),
        )
    }
}
