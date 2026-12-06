package com.example.droidsample.ui.localnet

import android.Manifest
import android.net.wifi.aware.WifiAwareManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import com.example.droidsample.localnet.WifiAwareDiscoveredService
import com.example.droidsample.localnet.WifiAwareInstantBand
import com.example.droidsample.localnet.WifiAwareMessage
import com.example.droidsample.localnet.WifiAwareNanManager
import com.example.droidsample.localnet.WifiAwareSessionState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Wi-Fi Aware (NAN) tab gated for Android 8.0 (API 26) and higher. */
@Composable
internal fun WifiAwareTab(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            StatusBannerCard(
                title = "Wi-Fi Aware Requires Android 8.0+",
                subtitle = "Current device is API ${Build.VERSION.SDK_INT}; Neighbor Awareness Networking (NAN) was introduced in API 26.",
                badgeText = "API 26+",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
        return
    }

    WifiAwareTabApi26(modifier = modifier)
}

/** Wi-Fi Aware (NAN) publishing, subscription, and data-path UI for API 26+. */
@OptIn(ExperimentalLayoutApi::class)
@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun WifiAwareTabApi26(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { WifiAwareNanManager(context) }

    DisposableEffect(manager) {
        onDispose { manager.close() }
    }

    val isSupported by manager.isSupported.collectAsState()
    val isAvailable by manager.isAvailable.collectAsState()
    val sessionState by manager.sessionState.collectAsState()
    val discoveredServices by manager.discoveredServices.collectAsState()
    val characteristicsSummary by manager.characteristicsSummary.collectAsState()
    val availableResources by manager.availableResources.collectAsState()
    val pairedDevices by manager.pairedDevices.collectAsState()
    val nanEvents by manager.nanEvents.collectAsState()
    val identitySummary by manager.identitySummary.collectAsState()
    val configSummary by manager.configSummary.collectAsState()
    val managerStatusSummary by manager.managerStatusSummary.collectAsState()
    val nanMessages = remember { mutableStateListOf<WifiAwareMessage>() }

    LaunchedEffect(manager) {
        manager.messages.collect { msg ->
            nanMessages.add(0, msg)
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

    var serviceNameInput by remember { mutableStateOf("droidsample_nan") }
    var serviceInfoInput by remember { mutableStateOf("hello-nan") }
    var instantBand by remember { mutableStateOf(WifiAwareInstantBand.UNSPECIFIED) }
    var enablePairing by remember { mutableStateOf(false) }
    var selectedPeerIdInput by remember { mutableStateOf("") }
    var messageTextInput by remember { mutableStateOf("") }
    var dataPathPassphrase by remember { mutableStateOf("") }
    var dataPathPort by remember { mutableStateOf("8990") }
    var dataPathChannelFreq by remember { mutableStateOf("") }
    var useSecurityConfig by remember { mutableStateOf(true) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    val isAttached = sessionState is WifiAwareSessionState.Attached

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val (title, subtitle, badge) = when (val state = sessionState) {
                WifiAwareSessionState.Unavailable -> Triple(
                    "Wi-Fi Aware Unavailable",
                    if (!isSupported) "Hardware feature android.hardware.wifi.aware not present" else "Wi-Fi Aware currently unavailable",
                    "UNAVAILABLE"
                )
                WifiAwareSessionState.Idle -> Triple(
                    "Wi-Fi Aware Idle",
                    if (isAvailable) "Hardware available — tap Attach to start NAN session" else "Waiting for availability",
                    if (isAvailable) "AVAILABLE" else "OFFLINE"
                )
                WifiAwareSessionState.Attaching -> Triple(
                    "Attaching to NAN...",
                    "Requesting WifiAwareSession",
                    "ATTACHING"
                )
                WifiAwareSessionState.Attached -> Triple(
                    "Wi-Fi Aware Attached",
                    "Ready to publish, subscribe, and exchange L2 messages",
                    "ATTACHED"
                )
                is WifiAwareSessionState.Error -> Triple(
                    "Wi-Fi Aware Error",
                    state.message,
                    state.code?.let { "ERR $it" } ?: "ERROR"
                )
            }
            StatusBannerCard(
                title = title,
                subtitle = subtitle,
                badgeText = badge,
                containerColor = when (sessionState) {
                    WifiAwareSessionState.Attached -> MaterialTheme.colorScheme.primaryContainer
                    is WifiAwareSessionState.Error -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = when (sessionState) {
                    WifiAwareSessionState.Attached -> MaterialTheme.colorScheme.onPrimaryContainer
                    is WifiAwareSessionState.Error -> MaterialTheme.colorScheme.onErrorContainer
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
            SectionHeader("Session & Discovery")
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = serviceNameInput,
                        onValueChange = { serviceNameInput = it },
                        label = { Text("NAN Service Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = serviceInfoInput,
                        onValueChange = { serviceInfoInput = it },
                        label = { Text("Service-Specific Info (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Instant Comm Band (API 33+)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WifiAwareInstantBand.entries.forEach { band ->
                            FilterChip(
                                selected = instantBand == band,
                                onClick = { instantBand = band },
                                label = { Text(band.name.removePrefix("BAND_")) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Enable NAN Pairing Config (API 34+)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = enablePairing,
                            onCheckedChange = { enablePairing = it }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val res = manager.attach()
                                    actionFeedback = res.fold(
                                        onSuccess = { "Attached to Wi-Fi Aware session" },
                                        onFailure = { it.message ?: "Attach failed" }
                                    )
                                }
                            },
                            enabled = isSupported && isAvailable && !isAttached
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isAttached) "Attached" else "Attach")
                        }

                        FilledTonalButton(
                            onClick = {
                                val name = serviceNameInput.trim()
                                val info = serviceInfoInput.trim().takeIf { it.isNotEmpty() }?.encodeToByteArray()
                                scope.launch {
                                    val res = manager.publishService(
                                        serviceName = name,
                                        serviceSpecificInfo = info,
                                        instantCommBand = instantBand,
                                        enablePairing = enablePairing
                                    )
                                    actionFeedback = res.fold(
                                        onSuccess = { "Publishing '$name'" },
                                        onFailure = { it.message ?: "Publish failed" }
                                    )
                                }
                            },
                            enabled = isAttached && serviceNameInput.isNotBlank()
                        ) {
                            Icon(Icons.Default.Publish, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Publish")
                        }

                        OutlinedButton(
                            onClick = {
                                val name = serviceNameInput.trim()
                                scope.launch {
                                    val res = manager.subscribeService(
                                        serviceName = name,
                                        instantCommBand = instantBand,
                                        enablePairing = enablePairing
                                    )
                                    actionFeedback = res.fold(
                                        onSuccess = { "Subscribed to '$name'" },
                                        onFailure = { it.message ?: "Subscribe failed" }
                                    )
                                }
                            },
                            enabled = isAttached && serviceNameInput.isNotBlank()
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Subscribe")
                        }
                    }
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

        item {
            SectionHeader("Discovered NAN Services (${discoveredServices.size})")
        }

        if (discoveredServices.isEmpty()) {
            item {
                Text(
                    text = "No NAN services discovered yet. Attach and Subscribe to discover peers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(discoveredServices, key = { "${it.serviceName}_${it.peerId}" }) { service ->
                WifiAwareServiceCard(
                    service = service,
                    onSelectPeer = { selectedPeerIdInput = service.peerId.toString() },
                    onBuildDataPath = {
                        val port = dataPathPort.toIntOrNull()
                        val pass = dataPathPassphrase.trim().takeIf { it.isNotEmpty() }
                        val freq = dataPathChannelFreq.toIntOrNull()
                        val res = manager.createDataPathSpecifier(
                            peerId = service.peerId,
                            passphrase = pass,
                            port = port,
                            channelFrequencyMhz = freq,
                            useSecurityConfig = useSecurityConfig
                        )
                        actionFeedback = res.fold(
                            onSuccess = { spec -> "Data-path NetworkSpecifier ready: ${spec.javaClass.simpleName}" },
                            onFailure = { it.message ?: "Specifier creation failed" }
                        )
                    },
                    onBootstrap = {
                        actionFeedback = manager.initiateBootstrappingRequest(service.peerId).fold(
                            onSuccess = { "Bootstrapping requested for peer #${service.peerId}" },
                            onFailure = { it.message ?: "Bootstrapping failed" }
                        )
                    },
                    onInitiatePairing = {
                        actionFeedback = manager.initiatePairingRequest(
                            peerId = service.peerId,
                            peerDeviceAlias = "peer-${service.peerId}"
                        ).fold(
                            onSuccess = { "Pairing requested for peer #${service.peerId}" },
                            onFailure = { it.message ?: "Pairing request failed" }
                        )
                    },
                    onAcceptPairing = {
                        actionFeedback = manager.acceptPairingRequest(
                            pairingId = 1,
                            peerId = service.peerId,
                            peerDeviceAlias = "peer-${service.peerId}"
                        ).fold(
                            onSuccess = { "Accepted pairing for peer #${service.peerId}" },
                            onFailure = { it.message ?: "Accept pairing failed" }
                        )
                    },
                    onRejectPairing = {
                        actionFeedback = manager.rejectPairingRequest(
                            pairingId = 1,
                            peerId = service.peerId
                        ).fold(
                            onSuccess = { "Rejected pairing for peer #${service.peerId}" },
                            onFailure = { it.message ?: "Reject pairing failed" }
                        )
                    }
                )
            }
        }

        item {
            SectionHeader("L2 Messaging & Data-Path")
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = selectedPeerIdInput,
                            onValueChange = { selectedPeerIdInput = it.filter { c -> c.isDigit() || c == '-' } },
                            label = { Text("Peer ID") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dataPathPort,
                            onValueChange = { dataPathPort = it.filter(Char::isDigit) },
                            label = { Text("Data Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = dataPathPassphrase,
                        onValueChange = { dataPathPassphrase = it },
                        label = { Text("Data-Path Passphrase (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dataPathChannelFreq,
                        onValueChange = { dataPathChannelFreq = it.filter(Char::isDigit) },
                        label = { Text("Data-Path Channel MHz (API 33+, Optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Use DataPathSecurityConfig (API 33+)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = useSecurityConfig,
                            onCheckedChange = { useSecurityConfig = it }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = messageTextInput,
                            onValueChange = { messageTextInput = it },
                            label = { Text("NAN L2 Message") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val peerId = selectedPeerIdInput.toIntOrNull()
                                val text = messageTextInput.trim()
                                if (peerId != null && text.isNotEmpty()) {
                                    scope.launch {
                                        val res = manager.sendMessage(peerId, text)
                                        actionFeedback = res.fold(
                                            onSuccess = {
                                                messageTextInput = ""
                                                "Sent L2 message to peer $peerId"
                                            },
                                            onFailure = { it.message ?: "L2 send failed" }
                                        )
                                    }
                                }
                            },
                            enabled = isAttached && selectedPeerIdInput.toIntOrNull() != null && messageTextInput.isNotBlank()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send NAN Message")
                        }
                    }
                }
            }
        }

        if (nanMessages.isNotEmpty()) {
            item {
                SectionHeader("NAN L2 Message Log (${nanMessages.size})")
            }
            items(nanMessages) { msg ->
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
                                text = if (msg.isIncoming) "From Peer ${msg.peerId}" else "To Peer ${msg.peerId}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(text = timeText, style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(text = msg.payloadText, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        item {
            SectionHeader("Capabilities, Resources & Pairing (API 28–35)")
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val res = manager.refreshCapabilitiesAndResources()
                                actionFeedback = res.fold(
                                    onSuccess = { "Refreshed NAN characteristics & resources" },
                                    onFailure = { it.message ?: "Refresh failed" }
                                )
                            },
                            enabled = isSupported
                        ) {
                            Text("Inspect Characteristics & Resources")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = manager.refreshPairedDevices()
                                    actionFeedback = res.fold(
                                        onSuccess = { list -> "Found ${list.size} paired NAN device(s)" },
                                        onFailure = { it.message ?: "Paired devices query failed" }
                                    )
                                }
                            },
                            enabled = isSupported
                        ) {
                            Text("Paired Devices (API 34+)")
                        }
                        if (pairedDevices.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    actionFeedback = manager.removePairedDevice(pairedDevices.first()).fold(
                                        onSuccess = { "Removed paired device" },
                                        onFailure = { it.message ?: "Remove paired failed" }
                                    )
                                },
                                enabled = isSupported
                            ) {
                                Text("Remove First Paired")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                actionFeedback = manager.resetPairedDevices().fold(
                                    onSuccess = { "Reset all paired NAN devices" },
                                    onFailure = { it.message ?: "Reset paired failed" }
                                )
                            },
                            enabled = isSupported
                        ) {
                            Text("Reset Paired")
                        }
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val initLabel = manager.describeDataPathRole(
                                        WifiAwareManager.WIFI_AWARE_DATA_PATH_ROLE_INITIATOR
                                    )
                                    val respLabel = manager.describeDataPathRole(
                                        WifiAwareManager.WIFI_AWARE_DATA_PATH_ROLE_RESPONDER
                                    )
                                    actionFeedback = "Data-path roles: $initLabel / $respLabel"
                                } else {
                                    actionFeedback = "Data-path roles require API 26+"
                                }
                            }
                        ) {
                            Text("Data-Path Roles")
                        }
                        OutlinedButton(
                            onClick = {
                                actionFeedback = manager.updateActivePublish(
                                    serviceName = serviceNameInput.trim(),
                                    ttlSec = 60
                                ).fold(
                                    onSuccess = { "Updated publish session" },
                                    onFailure = { it.message ?: "Update publish failed" }
                                )
                            },
                            enabled = isSupported
                        ) {
                            Text("Update Pub")
                        }
                        OutlinedButton(
                            onClick = {
                                actionFeedback = manager.updateActiveSubscribe(
                                    serviceName = serviceNameInput.trim(),
                                    ttlSec = 60
                                ).fold(
                                    onSuccess = { "Updated subscribe session" },
                                    onFailure = { it.message ?: "Update subscribe failed" }
                                )
                            },
                            enabled = isSupported
                        ) {
                            Text("Update Sub")
                        }
                    }

                    characteristicsSummary?.let { c ->
                        KeyValueRow("Max Service Name / SSI", "${c.maxServiceNameLength} / ${c.maxServiceSpecificInfoLength} B")
                        KeyValueRow("Max Match Filter", "${c.maxMatchFilterLength} B")
                        KeyValueRow("Sessions (Pub / Sub)", "${c.supportedPublishSessions} / ${c.supportedSubscribeSessions}")
                        KeyValueRow("Data Interfaces / Paths", "${c.supportedDataInterfaces} / ${c.supportedDataPaths}")
                        KeyValueRow("Cipher Suites", "0x${c.supportedCipherSuites.toString(16)}")
                        KeyValueRow("Pairing / Instant / Susp", "${c.isPairingSupported} / ${c.isInstantCommunicationModeSupported} / ${c.isSuspensionSupported}")
                    }

                    availableResources?.let { r ->
                        KeyValueRow("Available Data Paths", r.availableDataPaths.toString())
                        KeyValueRow("Available Pub / Sub", "${r.availablePublishSessions} / ${r.availableSubscribeSessions}")
                    }

                    if (pairedDevices.isNotEmpty()) {
                        KeyValueRow("Paired Aliases", pairedDevices.joinToString(", "))
                    }
                    identitySummary?.let { id ->
                        KeyValueRow("NAN Identity", id)
                    }
                    managerStatusSummary?.let { status ->
                        KeyValueRow("Manager Status", status)
                    }
                    configSummary?.let { cfg ->
                        KeyValueRow("Last Config", cfg)
                    }
                }
            }
        }

        if (nanEvents.isNotEmpty()) {
            item {
                SectionHeader("NAN Pairing & Lifecycle Events (${nanEvents.size})")
            }
            items(nanEvents) { event ->
                Text(
                    text = "• $event",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Card presenting a discovered Wi-Fi Aware service with peer selection, pairing, and data-path actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiAwareServiceCard(
    service: WifiAwareDiscoveredService,
    onSelectPeer: () -> Unit,
    onBuildDataPath: () -> Unit,
    onBootstrap: () -> Unit,
    onInitiatePairing: () -> Unit,
    onAcceptPairing: () -> Unit,
    onRejectPairing: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = service.serviceName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Peer #${service.peerId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            service.serviceSpecificInfoText?.takeIf { it.isNotBlank() }?.let { info ->
                KeyValueRow("Service Info", info)
            }
            service.distanceMm?.let { dist ->
                KeyValueRow("Range", "$dist mm (${"%.2f".format(dist / 1000f)} m)")
            }
            service.peerCipherSuite?.takeIf { it != 0 }?.let { cipher ->
                KeyValueRow("Cipher Suite", "0x${cipher.toString(16)}")
            }
            service.scidHex?.let { scid ->
                KeyValueRow("SCID", scid)
            }
            service.pairedAlias?.let { alias ->
                KeyValueRow("Paired Alias", alias)
            }
            service.pairingSummary?.let { pairing ->
                KeyValueRow("Pairing Config", pairing)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(onClick = onSelectPeer) {
                    Text("Select Peer")
                }
                OutlinedButton(onClick = onBuildDataPath) {
                    Text("Data-Path Specifier")
                }
                OutlinedButton(onClick = onBootstrap) {
                    Text("Bootstrap")
                }
                OutlinedButton(onClick = onInitiatePairing) {
                    Text("Pair")
                }
                OutlinedButton(onClick = onAcceptPairing) {
                    Text("Accept Pair")
                }
                OutlinedButton(onClick = onRejectPairing) {
                    Text("Reject Pair")
                }
            }
        }
    }
}
