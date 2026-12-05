package com.example.droidsample.ui.localnet

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.GroupRemove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.droidsample.localnet.WifiDirectP2pManager
import com.example.droidsample.localnet.WifiP2pConnectionState
import com.example.droidsample.localnet.WifiP2pDeviceStatus
import com.example.droidsample.localnet.WifiP2pMessage
import com.example.droidsample.localnet.WifiP2pPeer
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.text.DateFormat
import java.util.Date

/** Wi-Fi Direct (P2P) tab for peer discovery, group connection, and socket messaging. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WifiDirectTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context, scope) { WifiDirectP2pManager(context, scope) }

    DisposableEffect(manager) {
        onDispose { manager.close() }
    }

    val isSupported by manager.isP2pSupported.collectAsState()
    val isEnabled by manager.isP2pEnabled.collectAsState()
    val peers by manager.peers.collectAsState()
    val connectionState by manager.connectionState.collectAsState()
    val chatMessages = remember { mutableStateListOf<WifiP2pMessage>() }

    LaunchedEffect(manager) {
        manager.messages.collect { msg ->
            chatMessages.add(0, msg)
        }
    }

    var hasPermission by remember { mutableStateOf(manager.hasRequiredPermission()) }
    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.NEARBY_WIFI_DEVICES
    } else {
        Manifest.permission.ACCESS_FINE_LOCATION
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || manager.hasRequiredPermission()
    }

    var actionFeedback by remember { mutableStateOf<String?>(null) }
    var tcpServerRunning by remember { mutableStateOf(false) }
    var tcpPortInput by remember { mutableStateOf(WifiDirectP2pManager.DEFAULT_PORT.toString()) }
    var targetHostInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }

    LaunchedEffect(connectionState) {
        val connected = connectionState as? WifiP2pConnectionState.Connected
        val ownerIp = connected?.group?.groupOwnerAddress
        if (!ownerIp.isNullOrBlank() && targetHostInput.isBlank()) {
            targetHostInput = ownerIp
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val (title, subtitle, badge) = when (val state = connectionState) {
                WifiP2pConnectionState.Unavailable -> Triple(
                    "Wi-Fi Direct Unavailable",
                    if (!isSupported) "Hardware feature android.hardware.wifi.direct not present" else "Wi-Fi P2P is disabled",
                    "UNAVAILABLE"
                )
                WifiP2pConnectionState.Idle -> Triple(
                    "Wi-Fi Direct Ready",
                    if (isEnabled) "P2P enabled — discover peers or form a group" else "Waiting for Wi-Fi P2P radio state",
                    if (isEnabled) "ENABLED" else "DISABLED"
                )
                WifiP2pConnectionState.Discovering -> Triple(
                    "Discovering Peers...",
                    "Scanning for nearby Wi-Fi Direct devices",
                    "SCANNING"
                )
                is WifiP2pConnectionState.Connecting -> Triple(
                    "Connecting...",
                    "Target MAC: ${state.deviceAddress}",
                    "CONNECTING"
                )
                is WifiP2pConnectionState.Connected -> Triple(
                    if (state.group.isGroupOwner) "Group Owner Active" else "Connected as Client",
                    "GO IP: ${state.group.groupOwnerAddress ?: "pending"}",
                    "CONNECTED"
                )
                is WifiP2pConnectionState.Error -> Triple(
                    "P2P Error",
                    state.message,
                    state.reasonCode?.let { "ERR $it" } ?: "ERROR"
                )
            }
            StatusBannerCard(
                title = title,
                subtitle = subtitle,
                badgeText = badge,
                containerColor = when (connectionState) {
                    is WifiP2pConnectionState.Connected -> MaterialTheme.colorScheme.primaryContainer
                    is WifiP2pConnectionState.Error -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = when (connectionState) {
                    is WifiP2pConnectionState.Connected -> MaterialTheme.colorScheme.onPrimaryContainer
                    is WifiP2pConnectionState.Error -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }

        if (!hasPermission) {
            item {
                PermissionBanner(
                    permissionLabel = requiredPermission.substringAfterLast('.'),
                    onRequestPermission = { permissionLauncher.launch(requiredPermission) }
                )
            }
        }

        item {
            SectionHeader("Group & Discovery Controls")
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            val res = manager.discoverPeers()
                            actionFeedback = res.fold(
                                onSuccess = { "Peer discovery started" },
                                onFailure = { it.message ?: "Discovery failed" }
                            )
                        }
                    },
                    enabled = isSupported
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Discover Peers")
                }

                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            val res = manager.createGroup()
                            actionFeedback = res.fold(
                                onSuccess = { "Autonomous group created" },
                                onFailure = { it.message ?: "Create group failed" }
                            )
                        }
                    },
                    enabled = isSupported
                ) {
                    Icon(Icons.Default.GroupAdd, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Create Group")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val res = manager.removeGroup()
                            tcpServerRunning = false
                            actionFeedback = res.fold(
                                onSuccess = { "Group removed" },
                                onFailure = { it.message ?: "Remove group failed" }
                            )
                        }
                    },
                    enabled = isSupported
                ) {
                    Icon(Icons.Default.GroupRemove, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Remove Group")
                }
            }
        }

        actionFeedback?.let { feedback ->
            item {
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        val connectedGroup = (connectionState as? WifiP2pConnectionState.Connected)?.group
        if (connectedGroup != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Active Group Info",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        KeyValueRow("Role", if (connectedGroup.isGroupOwner) "Group Owner" else "Client")
                        KeyValueRow("GO Address", connectedGroup.groupOwnerAddress ?: "N/A")
                        KeyValueRow("SSID", connectedGroup.networkName ?: "N/A")
                        KeyValueRow("Passphrase", connectedGroup.passphrase ?: "N/A")
                        KeyValueRow("Clients", "${connectedGroup.clients.size}")
                    }
                }
            }
        }

        item {
            SectionHeader("Discovered Peers (${peers.size})")
        }

        if (peers.isEmpty()) {
            item {
                Text(
                    text = "No peers discovered yet. Tap 'Discover Peers' with Wi-Fi enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(peers, key = { it.deviceAddress }) { peer ->
                WifiP2pPeerCard(
                    peer = peer,
                    onConnect = {
                        scope.launch {
                            val res = manager.connectToPeer(peer.deviceAddress)
                            actionFeedback = res.fold(
                                onSuccess = { "Connection initiated to ${peer.deviceName.ifBlank { peer.deviceAddress }}" },
                                onFailure = { it.message ?: "Connect failed" }
                            )
                        }
                    }
                )
            }
        }

        item {
            SectionHeader("TCP Socket Server & Chat")
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Group Owner TCP Server",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (tcpServerRunning) "Listening on port $tcpPortInput" else "Stopped",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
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
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = targetHostInput,
                            onValueChange = { targetHostInput = it },
                            label = { Text("Target Host IP") },
                            placeholder = { Text("192.168.49.1") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = tcpPortInput,
                            onValueChange = { tcpPortInput = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = messageInput,
                            onValueChange = { messageInput = it },
                            label = { Text("TCP Message") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val host = targetHostInput.trim()
                                val text = messageInput.trim()
                                val port = tcpPortInput.toIntOrNull() ?: WifiDirectP2pManager.DEFAULT_PORT
                                if (host.isNotEmpty() && text.isNotEmpty()) {
                                    scope.launch {
                                        val res = manager.sendTextMessage(host, text, port)
                                        actionFeedback = res.fold(
                                            onSuccess = {
                                                messageInput = ""
                                                "Sent message to $host:$port"
                                            },
                                            onFailure = { it.message ?: "Send failed" }
                                        )
                                    }
                                }
                            },
                            enabled = targetHostInput.isNotBlank() && messageInput.isNotBlank()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Text")
                        }
                        IconButton(
                            onClick = {
                                val host = targetHostInput.trim()
                                val port = tcpPortInput.toIntOrNull() ?: WifiDirectP2pManager.DEFAULT_PORT
                                if (host.isNotEmpty()) {
                                    scope.launch {
                                        val payload = "DroidSample P2P note @ ${System.currentTimeMillis()}".encodeToByteArray()
                                        val tempFile = java.io.File(context.cacheDir, "p2p_note.txt").apply {
                                            writeBytes(payload)
                                        }
                                        val res = manager.sendFile(
                                            hostAddress = host,
                                            file = tempFile,
                                            port = port
                                        )
                                        actionFeedback = res.fold(
                                            onSuccess = { "Streamed p2p_note.txt to $host:$port" },
                                            onFailure = { it.message ?: "File send failed" }
                                        )
                                    }
                                }
                            },
                            enabled = targetHostInput.isNotBlank()
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Send Sample File")
                        }
                    }
                }
            }
        }

        if (chatMessages.isNotEmpty()) {
            item {
                SectionHeader("Socket Message Log (${chatMessages.size})")
            }
            items(chatMessages) { msg ->
                WifiP2pMessageCard(msg)
            }
        }
    }
}

/** Card displaying a discovered [WifiP2pPeer] and a connect action. */
@Composable
private fun WifiP2pPeerCard(
    peer: WifiP2pPeer,
    onConnect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.deviceName.ifBlank { "Unnamed Peer" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${peer.deviceAddress} • ${peer.status.name}" +
                        if (peer.isGroupOwner) " • GO" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                peer.primaryDeviceType?.let { type ->
                    Text(
                        text = "Type: $type",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onConnect,
                enabled = peer.status != WifiP2pDeviceStatus.CONNECTED
            ) {
                Text(if (peer.status == WifiP2pDeviceStatus.CONNECTED) "Connected" else "Connect")
            }
        }
    }
}

/** Chat bubble surface displaying an incoming or outgoing [WifiP2pMessage] with its timestamp. */
@Composable
private fun WifiP2pMessageCard(msg: WifiP2pMessage) {
    val timeText = remember(msg.timestampMs) {
        DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(msg.timestampMs))
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (msg.isIncoming) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        }
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (msg.isIncoming) "From ${msg.senderAddress}" else "Outgoing",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (msg.isFile) {
                    "File: ${msg.fileName ?: "unknown"} (${msg.byteCount} B) — ${msg.content}"
                } else {
                    msg.content
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
