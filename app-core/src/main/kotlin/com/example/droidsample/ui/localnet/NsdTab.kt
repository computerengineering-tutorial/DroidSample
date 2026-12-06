package com.example.droidsample.ui.localnet

import android.net.nsd.NsdServiceInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.example.droidsample.localnet.NsdDiscoveryManager
import com.example.droidsample.localnet.NsdDiscoveryState
import com.example.droidsample.localnet.NsdServiceRecord
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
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

/** Network Service Discovery (NSD) tab for registering and discovering local network services. */
@Composable
internal fun NsdTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { NsdDiscoveryManager(context) }

    DisposableEffect(manager) { onDispose { manager.close() } }

    val discoveryState by manager.discoveryState.collectAsState()
    val discoveredServices by manager.discoveredServices.collectAsState()
    val nsdEnabled by manager.nsdEnabled.collectAsState()

    var regServiceName by remember { mutableStateOf("DroidSampleService") }
    var regServiceType by remember { mutableStateOf("_http._tcp.") }
    var regPort by remember { mutableStateOf("8080") }
    var txtKey by remember { mutableStateOf("app") }
    var txtValue by remember { mutableStateOf("droidsample") }
    var skipProbing by remember { mutableStateOf(false) }
    var discoverType by remember { mutableStateOf("_http._tcp.") }
    var discoverSubtype by remember { mutableStateOf("") }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    val (stateTitle, stateMessage, stateTone) = when (val state = discoveryState) {
        NsdDiscoveryState.Idle -> Triple("NSD / mDNS Idle", "Register a local service or discover services on the LAN", LabTone.NEUTRAL)
        is NsdDiscoveryState.Discovering -> Triple("Discovering mDNS Services", "Browsing type: ${state.serviceType}", LabTone.PRIMARY)
        is NsdDiscoveryState.Registered -> Triple("Service Registered", "${state.serviceName} (${state.serviceType}) on port ${state.port}", LabTone.SUCCESS)
        is NsdDiscoveryState.Error -> Triple("NSD Error (${state.errorCode ?: "ERR"})", state.message, LabTone.ERROR)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "NSD / mDNS Overview",
                icon = Icons.Default.Dns,
                columns = 3,
                metrics = listOf(
                    LabMetric("State", discoveryState::class.simpleName ?: "Idle", tone = stateTone),
                    LabMetric("Discovered", "${discoveredServices.size}", tone = if (discoveredServices.isNotEmpty()) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Daemon", if (nsdEnabled) "ON" else "OFF", tone = if (nsdEnabled) LabTone.SUCCESS else LabTone.NEUTRAL),
                ),
            )
        }

        item { LabBanner(message = stateMessage, title = stateTitle, tone = stateTone) }

        item {
            LabSectionCard(title = "Register Local Service", icon = Icons.Default.AddCircleOutline) {
                LabTextField(regServiceName, { regServiceName = it }, "Service Name")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(regServiceType, { regServiceType = it }, "Service Type", Modifier.weight(2f), monospace = true)
                    LabTextField(regPort, { regPort = it.filter(Char::isDigit) }, "Port", Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Number)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(txtKey, { txtKey = it }, "TXT Key", Modifier.weight(1f))
                    LabTextField(txtValue, { txtValue = it }, "TXT Value", Modifier.weight(1f))
                }
                LabSwitchRow("Skip Probing (AdvertisingRequest API 35+)", skipProbing, { skipProbing = it })
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Register",
                            icon = Icons.Default.AddCircleOutline,
                            enabled = regServiceName.isNotBlank() && regServiceType.isNotBlank(),
                            onClick = {
                                val port = regPort.toIntOrNull()?.coerceIn(1, 65535) ?: 8080
                                val attrs = if (txtKey.isNotBlank()) mapOf(txtKey.trim() to txtValue.trim()) else emptyMap()
                                scope.launch {
                                    actionFeedback = manager.registerService(regServiceName.trim(), regServiceType.trim(), port, attrs, skipProbing).fold(
                                        onSuccess = { rec -> "Registered '${rec.name}' on port ${rec.port}" },
                                        onFailure = { it.message ?: "Registration failed" },
                                    )
                                }
                            },
                        ),
                        LabAction("Unregister", { manager.unregisterService(); actionFeedback = "Unregistered service" }, style = LabActionStyle.OUTLINED),
                        LabAction(
                            label = "Remove TXT Key",
                            style = LabActionStyle.OUTLINED,
                            enabled = txtKey.isNotBlank(),
                            onClick = {
                                val info = NsdServiceInfo().apply {
                                    serviceName = regServiceName.trim()
                                    serviceType = regServiceType.trim()
                                    if (txtKey.isNotBlank()) setAttribute(txtKey.trim(), txtValue.trim())
                                }
                                val updated = manager.removeServiceAttribute(info, txtKey.trim())
                                actionFeedback = "Removed TXT '${txtKey.trim()}' (remaining=${updated.txtAttributes.size}, daemon=$nsdEnabled)"
                            },
                        ),
                        LabAction(
                            label = "Stop Resolve",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                actionFeedback = manager.stopActiveResolution().fold(
                                    onSuccess = { "Stopped active resolution" },
                                    onFailure = { it.message ?: "Stop resolve failed" },
                                )
                            },
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "Discover & Resolve Services", icon = Icons.Default.Search) {
                LabTextField(discoverType, { discoverType = it }, "Service Type to Discover", placeholder = "_http._tcp.", monospace = true)
                LabTextField(discoverSubtype, { discoverSubtype = it }, "Subtype Filter (DiscoveryRequest API 35+, Optional)", placeholder = "_printer", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Discover",
                            icon = Icons.Default.Search,
                            enabled = discoverType.isNotBlank(),
                            onClick = {
                                actionFeedback = manager.discoverServices(discoverType.trim(), discoverSubtype.trim().takeIf { it.isNotEmpty() }).fold(
                                    onSuccess = { "Started discovery for ${discoverType.trim()}" },
                                    onFailure = { it.message ?: "Discovery failed" },
                                )
                            },
                        ),
                        LabAction("Stop", { manager.stopDiscovery(); actionFeedback = "Stopped mDNS discovery" }, Icons.Default.Stop, LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        actionFeedback?.let { feedback -> item { LabBanner(message = feedback, tone = LabTone.INFO) } }

        if (discoveredServices.isEmpty()) {
            item { LabEmptyState(Icons.Default.Dns, "No Discovered Services", "No mDNS services discovered yet.") }
        } else {
            items(discoveredServices, key = { "${it.name}_${it.type}" }) { record ->
                NsdServiceCard(
                    record = record,
                    onResolve = {
                        val info = NsdServiceInfo().apply { serviceName = record.name; serviceType = record.type }
                        scope.launch {
                            actionFeedback = manager.resolveService(info).fold(
                                onSuccess = { resolved -> "Resolved ${resolved.name} -> ${resolved.host ?: "unknown"}:${resolved.port}" },
                                onFailure = { it.message ?: "Resolve failed" },
                            )
                        }
                    },
                )
            }
        }
    }
}

/** Card displaying a discovered [NsdServiceRecord] with an action to resolve its host and port. */
@Composable
private fun NsdServiceCard(
    record: NsdServiceRecord,
    onResolve: () -> Unit,
) {
    LabSectionCard(
        title = record.name.ifBlank { "Unnamed Service" },
        subtitle = record.type,
        tone = if (record.isResolved) LabTone.SUCCESS else LabTone.NEUTRAL,
        badge = { LabStatusBadge(if (record.isResolved) "RESOLVED" else "UNRESOLVED", tone = if (record.isResolved) LabTone.SUCCESS else LabTone.NEUTRAL) },
    ) {
        val rows = buildList {
            if (record.isResolved) {
                add("Endpoint" to "${record.host ?: "N/A"}:${record.port}")
                record.hostname?.let { add("Hostname" to it) }
                if (record.hostAddresses.size > 1) add("Addresses" to record.hostAddresses.joinToString(", "))
                record.networkName?.let { add("Network" to it) }
            }
            if (record.subtypes.isNotEmpty()) add("Subtypes" to record.subtypes.joinToString(", "))
            if (record.txtAttributes.isNotEmpty()) add("TXT" to record.txtAttributes.entries.joinToString(", ") { "${it.key}=${it.value}" })
        }
        if (rows.isNotEmpty()) LabKeyValueList(items = rows, monospace = true)
        LabQuickActions((if (record.isResolved) "Re-Resolve" else "Resolve") to onResolve)
    }
}
