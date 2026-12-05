package com.example.droidsample.ui.localnet

import android.net.nsd.NsdServiceInfo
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.example.droidsample.localnet.NsdDiscoveryManager
import com.example.droidsample.localnet.NsdDiscoveryState
import com.example.droidsample.localnet.NsdServiceRecord
import kotlinx.coroutines.launch

/** Network Service Discovery (NSD) tab for registering and discovering local network services. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NsdTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { NsdDiscoveryManager(context) }

    DisposableEffect(manager) {
        onDispose { manager.close() }
    }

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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val (title, subtitle, badge) = when (val state = discoveryState) {
                NsdDiscoveryState.Idle -> Triple(
                    "NSD / mDNS Idle",
                    "Register a local service or discover services on the LAN",
                    "IDLE"
                )
                is NsdDiscoveryState.Discovering -> Triple(
                    "Discovering mDNS Services",
                    "Browsing type: ${state.serviceType}",
                    "DISCOVERING"
                )
                is NsdDiscoveryState.Registered -> Triple(
                    "Service Registered",
                    "${state.serviceName} (${state.serviceType}) on port ${state.port}",
                    "REGISTERED"
                )
                is NsdDiscoveryState.Error -> Triple(
                    "NSD Error",
                    state.message,
                    state.errorCode?.let { "ERR $it" } ?: "ERROR"
                )
            }
            StatusBannerCard(
                title = title,
                subtitle = subtitle,
                badgeText = badge,
                containerColor = when (discoveryState) {
                    is NsdDiscoveryState.Registered,
                    is NsdDiscoveryState.Discovering -> MaterialTheme.colorScheme.primaryContainer
                    is NsdDiscoveryState.Error -> MaterialTheme.colorScheme.errorContainer
                    NsdDiscoveryState.Idle -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = when (discoveryState) {
                    is NsdDiscoveryState.Registered,
                    is NsdDiscoveryState.Discovering -> MaterialTheme.colorScheme.onPrimaryContainer
                    is NsdDiscoveryState.Error -> MaterialTheme.colorScheme.onErrorContainer
                    NsdDiscoveryState.Idle -> MaterialTheme.colorScheme.onSurface
                }
            )
        }

        item {
            SectionHeader("Register Local Service")
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = regServiceName,
                        onValueChange = { regServiceName = it },
                        label = { Text("Service Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = regServiceType,
                            onValueChange = { regServiceType = it },
                            label = { Text("Service Type") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = regPort,
                            onValueChange = { regPort = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = txtKey,
                            onValueChange = { txtKey = it },
                            label = { Text("TXT Key") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = txtValue,
                            onValueChange = { txtValue = it },
                            label = { Text("TXT Value") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Skip Probing (AdvertisingRequest API 35+)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = skipProbing,
                            onCheckedChange = { skipProbing = it }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val port = regPort.toIntOrNull()?.coerceIn(1, 65535) ?: 8080
                                val attrs = if (txtKey.isNotBlank()) {
                                    mapOf(txtKey.trim() to txtValue.trim())
                                } else {
                                    emptyMap()
                                }
                                scope.launch {
                                    val res = manager.registerService(
                                        serviceName = regServiceName.trim(),
                                        serviceType = regServiceType.trim(),
                                        port = port,
                                        txtAttributes = attrs,
                                        skipProbing = skipProbing
                                    )
                                    actionFeedback = res.fold(
                                        onSuccess = { rec -> "Registered '${rec.name}' on port ${rec.port}" },
                                        onFailure = { it.message ?: "Registration failed" }
                                    )
                                }
                            },
                            enabled = regServiceName.isNotBlank() && regServiceType.isNotBlank()
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Register")
                        }

                        OutlinedButton(
                            onClick = {
                                manager.unregisterService()
                                actionFeedback = "Unregistered service"
                            }
                        ) {
                            Text("Unregister")
                        }

                        OutlinedButton(
                            onClick = {
                                val info = NsdServiceInfo().apply {
                                    serviceName = regServiceName.trim()
                                    serviceType = regServiceType.trim()
                                    if (txtKey.isNotBlank()) {
                                        setAttribute(txtKey.trim(), txtValue.trim())
                                    }
                                }
                                val updated = manager.removeServiceAttribute(info, txtKey.trim())
                                actionFeedback = "Removed TXT '${txtKey.trim()}' (remaining=${updated.txtAttributes.size}, daemon=$nsdEnabled)"
                            },
                            enabled = txtKey.isNotBlank()
                        ) {
                            Text("Remove TXT Key")
                        }

                        OutlinedButton(
                            onClick = {
                                actionFeedback = manager.stopActiveResolution().fold(
                                    onSuccess = { "Stopped active resolution" },
                                    onFailure = { it.message ?: "Stop resolve failed" }
                                )
                            }
                        ) {
                            Text("Stop Resolve")
                        }
                    }
                }
            }
        }

        item {
            SectionHeader("Discover & Resolve Services")
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = discoverType,
                        onValueChange = { discoverType = it },
                        label = { Text("Service Type to Discover") },
                        placeholder = { Text("_http._tcp.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = discoverSubtype,
                        onValueChange = { discoverSubtype = it },
                        label = { Text("Subtype Filter (DiscoveryRequest API 35+, Optional)") },
                        placeholder = { Text("_printer") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val res = manager.discoverServices(
                                    serviceType = discoverType.trim(),
                                    subtype = discoverSubtype.trim().takeIf { it.isNotEmpty() }
                                )
                                actionFeedback = res.fold(
                                    onSuccess = { "Started discovery for ${discoverType.trim()}" },
                                    onFailure = { it.message ?: "Discovery failed" }
                                )
                            },
                            enabled = discoverType.isNotBlank()
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Discover")
                        }

                        OutlinedButton(
                            onClick = {
                                manager.stopDiscovery()
                                actionFeedback = "Stopped mDNS discovery"
                            }
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Stop")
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
            SectionHeader("Discovered Services (${discoveredServices.size})")
        }

        if (discoveredServices.isEmpty()) {
            item {
                Text(
                    text = "No mDNS services discovered yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(discoveredServices, key = { "${it.name}_${it.type}" }) { record ->
                NsdServiceCard(
                    record = record,
                    onResolve = {
                        val info = NsdServiceInfo().apply {
                            serviceName = record.name
                            serviceType = record.type
                        }
                        scope.launch {
                            val res = manager.resolveService(info)
                            actionFeedback = res.fold(
                                onSuccess = { resolved ->
                                    "Resolved ${resolved.name} -> ${resolved.host ?: "unknown"}:${resolved.port}"
                                },
                                onFailure = { it.message ?: "Resolve failed" }
                            )
                        }
                    }
                )
            }
        }
    }
}

/** Card displaying a discovered [NsdServiceRecord] with an action to resolve its host and port. */
@Composable
private fun NsdServiceCard(
    record: NsdServiceRecord,
    onResolve: () -> Unit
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.name.ifBlank { "Unnamed Service" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = record.type,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (record.isResolved) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = if (record.isResolved) "RESOLVED" else "UNRESOLVED",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (record.isResolved) {
                KeyValueRow("Endpoint", "${record.host ?: "N/A"}:${record.port}")
                record.hostname?.let { KeyValueRow("Hostname", it) }
                if (record.hostAddresses.size > 1) {
                    KeyValueRow("Addresses", record.hostAddresses.joinToString(", "))
                }
                record.networkName?.let { KeyValueRow("Network", it) }
            }
            if (record.subtypes.isNotEmpty()) {
                KeyValueRow("Subtypes", record.subtypes.joinToString(", "))
            }
            if (record.txtAttributes.isNotEmpty()) {
                KeyValueRow(
                    "TXT",
                    record.txtAttributes.entries.joinToString(", ") { "${it.key}=${it.value}" }
                )
            }

            FilledTonalButton(onClick = onResolve) {
                Text(if (record.isResolved) "Re-Resolve" else "Resolve")
            }
        }
    }
}
