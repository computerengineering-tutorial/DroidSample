package com.example.droidsample.ui.localnet

import android.Manifest
import android.net.wifi.aware.WifiAwareManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.text.input.KeyboardType
import com.example.droidsample.localnet.WifiAwareChannelSummary
import com.example.droidsample.localnet.WifiAwareDiscoveredService
import com.example.droidsample.localnet.WifiAwareInstantBand
import com.example.droidsample.localnet.WifiAwareMessage
import com.example.droidsample.localnet.WifiAwareNanManager
import com.example.droidsample.localnet.WifiAwareSessionState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch

/** Wi-Fi Aware (NAN) tab gated for Android 8.0 (API 26) and higher. */
@Composable
internal fun WifiAwareTab(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        Box(modifier.fillMaxSize().padding(DroidSpacing.lg), contentAlignment = Alignment.Center) {
            LabBanner(
                title = "Wi-Fi Aware Requires Android 8.0+ (API 26+)",
                message = "Current device is API ${Build.VERSION.SDK_INT}; Neighbor Awareness Networking (NAN) was introduced in API 26.",
                tone = LabTone.WARNING,
            )
        }
        return
    }
    WifiAwareTabApi26(modifier = modifier)
}

/** Wi-Fi Aware (NAN) publishing, subscription, and data-path UI for API 26+. */
@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun WifiAwareTabApi26(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { WifiAwareNanManager(context) }

    DisposableEffect(manager) { onDispose { manager.close() } }

    val isSupported by manager.isSupported.collectAsState()
    val isAvailable by manager.isAvailable.collectAsState()
    val sessionState by manager.sessionState.collectAsState()
    val discoveredServices by manager.discoveredServices.collectAsState()
    val characteristicsSummary by manager.characteristicsSummary.collectAsState()
    val availableResources by manager.availableResources.collectAsState()
    val pairedDevices by manager.pairedDevices.collectAsState()
    val nanEvents by manager.nanEvents.collectAsState()
    val networkInfoSummary by manager.networkInfoSummary.collectAsState()
    val identitySummary by manager.identitySummary.collectAsState()
    val configSummary by manager.configSummary.collectAsState()
    val managerStatusSummary by manager.managerStatusSummary.collectAsState()
    val nanMessages = remember { mutableStateListOf<WifiAwareMessage>() }

    LaunchedEffect(manager) { manager.messages.collect { nanMessages.add(0, it) } }

    val requiredPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.NEARBY_WIFI_DEVICES else Manifest.permission.ACCESS_FINE_LOCATION
    }
    var hasPermission by remember { mutableStateOf(manager.hasRequiredPermission()) }
    val permissionState = rememberLabPermissionState(listOf(requiredPermission)) {
        hasPermission = it.values.all { g -> g } || manager.hasRequiredPermission()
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
    val (statusTitle, statusMsg, statusTone) = when (val state = sessionState) {
        WifiAwareSessionState.Unavailable -> Triple("Wi-Fi Aware Unavailable", if (!isSupported) "Hardware feature android.hardware.wifi.aware not present" else "Wi-Fi Aware currently unavailable", LabTone.WARNING)
        WifiAwareSessionState.Idle -> Triple("Wi-Fi Aware Idle", if (isAvailable) "Hardware available — tap Attach to start NAN session" else "Waiting for availability", LabTone.NEUTRAL)
        WifiAwareSessionState.Attaching -> Triple("Attaching to NAN...", "Requesting WifiAwareSession", LabTone.PRIMARY)
        WifiAwareSessionState.Attached -> Triple("Wi-Fi Aware Attached", "Ready to publish, subscribe, and exchange L2 messages", LabTone.SUCCESS)
        is WifiAwareSessionState.Error -> Triple("Wi-Fi Aware Error (${state.code ?: "ERR"})", state.message, LabTone.ERROR)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Wi-Fi Aware Overview",
                icon = Icons.Default.Share,
                columns = 3,
                metrics = listOf(
                    LabMetric("Peers", "${discoveredServices.size}", tone = if (discoveredServices.isNotEmpty()) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Messages", "${nanMessages.size}", tone = if (nanMessages.isNotEmpty()) LabTone.PRIMARY else LabTone.NEUTRAL),
                    LabMetric("Paired", "${pairedDevices.size}", tone = if (pairedDevices.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL),
                ),
            )
        }

        item { LabBanner(message = statusMsg, title = statusTitle, tone = statusTone) }

        if (!hasPermission) {
            item {
                LabPermissionBanner(
                    state = permissionState,
                    title = "Wi-Fi Aware Permission Required",
                    description = "Grant ${requiredPermission.substringAfterLast('.')} for NAN discovery and ranging.",
                )
            }
        }

        item {
            LabSectionCard(title = "Session & Discovery", icon = Icons.Default.Share) {
                LabTextField(serviceNameInput, { serviceNameInput = it }, "NAN Service Name", monospace = true)
                LabTextField(serviceInfoInput, { serviceInfoInput = it }, "Service-Specific Info (Optional)")
                Text("Instant Comm Band (API 33+)", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(WifiAwareInstantBand.entries, instantBand, { instantBand = it }, { it.name.removePrefix("BAND_") })
                LabSwitchRow("Enable NAN Pairing Config (API 34+)", enablePairing, { enablePairing = it })
                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (isAttached) "Attached" else "Attach",
                            icon = Icons.Default.Link,
                            enabled = isSupported && isAvailable && !isAttached,
                            onClick = {
                                scope.launch {
                                    actionFeedback = manager.attach().fold(onSuccess = { "Attached to Wi-Fi Aware session" }, onFailure = { it.message ?: "Attach failed" })
                                }
                            },
                        ),
                        LabAction(
                            label = "Publish",
                            icon = Icons.Default.Publish,
                            style = LabActionStyle.TONAL,
                            enabled = isAttached && serviceNameInput.isNotBlank(),
                            onClick = {
                                val name = serviceNameInput.trim()
                                val info = serviceInfoInput.trim().takeIf { it.isNotEmpty() }?.encodeToByteArray()
                                scope.launch {
                                    actionFeedback = manager.publishService(name, info, instantBand, enablePairing).fold(
                                        onSuccess = { "Publishing '$name'" },
                                        onFailure = { it.message ?: "Publish failed" },
                                    )
                                }
                            },
                        ),
                        LabAction(
                            label = "Subscribe",
                            icon = Icons.Default.Search,
                            style = LabActionStyle.OUTLINED,
                            enabled = isAttached && serviceNameInput.isNotBlank(),
                            onClick = {
                                val name = serviceNameInput.trim()
                                scope.launch {
                                    actionFeedback = manager.subscribeService(name, instantBand, enablePairing).fold(
                                        onSuccess = { "Subscribed to '$name'" },
                                        onFailure = { it.message ?: "Subscribe failed" },
                                    )
                                }
                            },
                        ),
                    ),
                )
            }
        }

        actionFeedback?.let { feedback -> item { LabBanner(message = feedback, tone = LabTone.INFO) } }

        if (discoveredServices.isEmpty()) {
            item { LabEmptyState(Icons.Default.Search, "No NAN Services Discovered", "Attach and Subscribe to discover peers.") }
        } else {
            items(discoveredServices, key = { "${it.serviceName}_${it.peerId}" }) { service ->
                WifiAwareServiceCard(
                    service = service,
                    onSelectPeer = { selectedPeerIdInput = service.peerId.toString() },
                    onBuildDataPath = {
                        actionFeedback = manager.createDataPathSpecifier(
                            peerId = service.peerId,
                            passphrase = dataPathPassphrase.trim().takeIf { it.isNotEmpty() },
                            port = dataPathPort.toIntOrNull(),
                            channelFrequencyMhz = dataPathChannelFreq.toIntOrNull(),
                            useSecurityConfig = useSecurityConfig,
                        ).fold(
                            onSuccess = { spec -> "Data-path NetworkSpecifier ready: ${spec.javaClass.simpleName}" },
                            onFailure = { it.message ?: "Specifier creation failed" },
                        )
                    },
                    onBootstrap = {
                        actionFeedback = manager.initiateBootstrappingRequest(service.peerId).fold(
                            onSuccess = { "Bootstrapping requested for peer #${service.peerId}" },
                            onFailure = { it.message ?: "Bootstrapping failed" },
                        )
                    },
                    onInitiatePairing = {
                        actionFeedback = manager.initiatePairingRequest(service.peerId, "peer-${service.peerId}").fold(
                            onSuccess = { "Pairing requested for peer #${service.peerId}" },
                            onFailure = { it.message ?: "Pairing request failed" },
                        )
                    },
                    onAcceptPairing = {
                        actionFeedback = manager.acceptPairingRequest(1, service.peerId, "peer-${service.peerId}").fold(
                            onSuccess = { "Accepted pairing for peer #${service.peerId}" },
                            onFailure = { it.message ?: "Accept pairing failed" },
                        )
                    },
                    onRejectPairing = {
                        actionFeedback = manager.rejectPairingRequest(1, service.peerId).fold(
                            onSuccess = { "Rejected pairing for peer #${service.peerId}" },
                            onFailure = { it.message ?: "Reject pairing failed" },
                        )
                    },
                )
            }
        }

        item {
            LabSectionCard(title = "L2 Messaging & Data-Path") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(selectedPeerIdInput, { selectedPeerIdInput = it.filter { c -> c.isDigit() || c == '-' } }, "Peer ID", Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Number)
                    LabTextField(dataPathPort, { dataPathPort = it.filter(Char::isDigit) }, "Data Port", Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Number)
                }
                LabTextField(dataPathPassphrase, { dataPathPassphrase = it }, "Data-Path Passphrase (Optional)")
                LabTextField(dataPathChannelFreq, { dataPathChannelFreq = it.filter(Char::isDigit) }, "Data-Path Channel MHz (API 33+, Optional)", monospace = true, keyboardType = KeyboardType.Number)
                LabSwitchRow("Use DataPathSecurityConfig (API 33+)", useSecurityConfig, { useSecurityConfig = it })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    LabTextField(messageTextInput, { messageTextInput = it }, "NAN L2 Message", Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            val peerId = selectedPeerIdInput.toIntOrNull()
                            val text = messageTextInput.trim()
                            if (peerId != null && text.isNotEmpty()) {
                                scope.launch {
                                    actionFeedback = manager.sendMessage(peerId, text).fold(
                                        onSuccess = { messageTextInput = ""; "Sent L2 message to peer $peerId" },
                                        onFailure = { it.message ?: "L2 send failed" },
                                    )
                                }
                            }
                        },
                        enabled = isAttached && selectedPeerIdInput.toIntOrNull() != null && messageTextInput.isNotBlank(),
                    ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send NAN Message") }
                }
                networkInfoSummary?.let { netInfo ->
                    val channelRows = netInfo.channels.mapIndexed { idx, ch: WifiAwareChannelSummary ->
                        "Channel #${idx + 1}" to "${ch.frequencyMhz} MHz • bw=${ch.bandwidth} • streams=${ch.spatialStreamCount}"
                    }
                    LabKeyValueList(
                        items = buildList {
                            add("Peer IPv6" to (netInfo.peerIpv6Address ?: "N/A"))
                            add("Data Port" to netInfo.port.toString())
                            add("Transport Protocol" to netInfo.transportProtocol.toString())
                            addAll(channelRows)
                        },
                        monospace = true,
                        copyable = true,
                    )
                }
            }
        }

        if (nanMessages.isNotEmpty()) {
            item {
                LabLogConsole(
                    title = "NAN L2 Message Log",
                    logs = nanMessages.map { msg ->
                        "[${LabFormatters.formatTimestamp(msg.timestampMs)}] ${if (msg.isIncoming) "From" else "To"} Peer ${msg.peerId}: ${msg.payloadText}"
                    },
                )
            }
        }

        item {
            LabCollapsibleSection("Capabilities, Resources & Pairing (API 28–35)", initialExpanded = false) {
                val capActions = buildList {
                    add("Inspect Characteristics & Resources" to {
                        actionFeedback = manager.refreshCapabilitiesAndResources().fold(onSuccess = { "Refreshed NAN characteristics & resources" }, onFailure = { it.message ?: "Refresh failed" })
                    })
                    add("Paired Devices (API 34+)" to {
                        scope.launch {
                            actionFeedback = manager.refreshPairedDevices().fold(onSuccess = { "Found ${it.size} paired NAN device(s)" }, onFailure = { it.message ?: "Paired devices query failed" })
                        }
                        Unit
                    })
                    if (pairedDevices.isNotEmpty()) {
                        add("Remove First Paired" to {
                            actionFeedback = manager.removePairedDevice(pairedDevices.first()).fold(onSuccess = { "Removed paired device" }, onFailure = { it.message ?: "Remove paired failed" })
                        })
                    }
                    add("Reset Paired" to {
                        actionFeedback = manager.resetPairedDevices().fold(onSuccess = { "Reset all paired NAN devices" }, onFailure = { it.message ?: "Reset paired failed" })
                    })
                    add("Data-Path Roles" to {
                        val initLabel = manager.describeDataPathRole(WifiAwareManager.WIFI_AWARE_DATA_PATH_ROLE_INITIATOR)
                        val respLabel = manager.describeDataPathRole(WifiAwareManager.WIFI_AWARE_DATA_PATH_ROLE_RESPONDER)
                        actionFeedback = "Data-path roles: $initLabel / $respLabel"
                    })
                    add("Update Pub" to {
                        actionFeedback = manager.updateActivePublish(serviceNameInput.trim(), ttlSec = 60).fold(onSuccess = { "Updated publish session" }, onFailure = { it.message ?: "Update publish failed" })
                    })
                    add("Update Sub" to {
                        actionFeedback = manager.updateActiveSubscribe(serviceNameInput.trim(), ttlSec = 60).fold(onSuccess = { "Updated subscribe session" }, onFailure = { it.message ?: "Update subscribe failed" })
                    })
                }
                LabActionRow(capActions.map { (label, onClick) -> LabAction(label, onClick, style = LabActionStyle.OUTLINED, enabled = isSupported || label == "Data-Path Roles") })

                val diagRows = buildList {
                    characteristicsSummary?.let { c ->
                        add("Max Service Name / SSI" to "${c.maxServiceNameLength} / ${c.maxServiceSpecificInfoLength} B")
                        add("Max Match Filter" to "${c.maxMatchFilterLength} B")
                        add("Sessions (Pub / Sub)" to "${c.supportedPublishSessions} / ${c.supportedSubscribeSessions}")
                        add("Data Interfaces / Paths" to "${c.supportedDataInterfaces} / ${c.supportedDataPaths}")
                        add("Cipher Suites" to "0x${c.supportedCipherSuites.toString(16)}")
                        add("Pairing / Instant / Susp" to "${c.isPairingSupported} / ${c.isInstantCommunicationModeSupported} / ${c.isSuspensionSupported}")
                    }
                    availableResources?.let { r ->
                        add("Available Data Paths" to r.availableDataPaths.toString())
                        add("Available Pub / Sub" to "${r.availablePublishSessions} / ${r.availableSubscribeSessions}")
                    }
                    if (pairedDevices.isNotEmpty()) add("Paired Aliases" to pairedDevices.joinToString(", "))
                    identitySummary?.let { add("NAN Identity" to it) }
                    managerStatusSummary?.let { add("Manager Status" to it) }
                    configSummary?.let { add("Last Config" to it) }
                }
                if (diagRows.isNotEmpty()) LabKeyValueList(items = diagRows, monospace = true)
            }
        }

        if (nanEvents.isNotEmpty()) {
            item { LabLogConsole("NAN Pairing & Lifecycle Events", nanEvents) }
        }
    }
}

/** Card presenting a discovered Wi-Fi Aware service with peer selection, pairing, and data-path actions. */
@Composable
private fun WifiAwareServiceCard(
    service: WifiAwareDiscoveredService,
    onSelectPeer: () -> Unit,
    onBuildDataPath: () -> Unit,
    onBootstrap: () -> Unit,
    onInitiatePairing: () -> Unit,
    onAcceptPairing: () -> Unit,
    onRejectPairing: () -> Unit,
) {
    val rows = buildList {
        service.serviceSpecificInfoText?.takeIf { it.isNotBlank() }?.let { add("Service Info" to it) }
        service.distanceMm?.let { add("Range" to "$it mm (${"%.2f".format(it / 1000f)} m)") }
        service.peerCipherSuite?.takeIf { it != 0 }?.let { add("Cipher Suite" to "0x${it.toString(16)}") }
        service.scidHex?.let { add("SCID" to it) }
        service.pairedAlias?.let { add("Paired Alias" to it) }
        service.pairingSummary?.let { add("Pairing Config" to it) }
    }
    LabSectionCard(
        title = service.serviceName,
        badge = { LabStatusBadge("Peer #${service.peerId}", tone = LabTone.PRIMARY) },
    ) {
        if (rows.isNotEmpty()) LabKeyValueList(items = rows, monospace = true)
        LabQuickActions(
            "Select Peer" to onSelectPeer,
            "Data-Path Specifier" to onBuildDataPath,
            "Bootstrap" to onBootstrap,
            "Pair" to onInitiatePairing,
            "Accept Pair" to onAcceptPairing,
            "Reject Pair" to onRejectPairing,
        )
    }
}
