package com.example.droidsample.ui.network

import android.net.TrafficStats
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.droidsample.network.L2capHeaderCompressionOption
import com.example.droidsample.network.L2capRoleOption
import com.example.droidsample.network.L2capSpecifierSnapshot
import com.example.droidsample.network.NetworkExtendedLab
import com.example.droidsample.network.NetworkRequestPreviewResult
import kotlinx.coroutines.delay

/**
 * Extended Network Lab tab covering process network binding, background data & multipath
 * preferences, live TrafficStats with UID & thread tag controls, Wi-Fi 7 MLO details,
 * and VpnManager / ConnectivityDiagnosticsManager inspection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lab = remember(context) { NetworkExtendedLab(context) }

    var bindingSnapshot by remember { mutableStateOf(lab.getConnectivityBindingSnapshot()) }
    var linkDetailsSnapshot by remember { mutableStateOf(lab.getLinkPropertiesDetails()) }
    var trafficSnapshot by remember { mutableStateOf(lab.getTrafficStatsSnapshot()) }
    var wifiMloSnapshot by remember { mutableStateOf(lab.getWifiMloSnapshot()) }
    val diagnosticsEvents = remember { mutableStateListOf<String>() }
    var vpnDiagSnapshot by remember { mutableStateOf(lab.getVpnAndDiagnosticsSnapshot()) }
    var isDiagRegistered by remember { mutableStateOf(false) }

    var reqRequireValidated by remember { mutableStateOf(true) }
    var reqRequireNotMetered by remember { mutableStateOf(false) }
    var reqRemoveNotRestricted by remember { mutableStateOf(false) }
    var reqIncludeOtherUid by remember { mutableStateOf(false) }
    var reqUseEthSpecifier by remember { mutableStateOf(false) }
    var networkRequestPreview by remember {
        mutableStateOf<NetworkRequestPreviewResult?>(lab.buildNetworkRequestPreview())
    }

    var l2capPsmInput by remember { mutableStateOf("4097") }
    var l2capMacInput by remember { mutableStateOf("02:00:00:00:01:02") }
    var l2capRole by remember { mutableStateOf(L2capRoleOption.CLIENT) }
    var l2capCompression by remember { mutableStateOf(L2capHeaderCompressionOption.NONE) }
    var l2capSnapshot by remember {
        mutableStateOf<L2capSpecifierSnapshot?>(lab.inspectL2capNetworkSpecifier())
    }

    var threadTagInput by remember { mutableStateOf("0x1001") }
    var threadUidInput by remember { mutableStateOf(trafficSnapshot.uid.toString()) }
    var socketTagDiagnosticsResult by remember { mutableStateOf<String?>(null) }

    // Periodic live TrafficStats refresh
    LaunchedEffect(Unit) {
        while (true) {
            trafficSnapshot = lab.getTrafficStatsSnapshot()
            delay(1500L)
        }
    }

    DisposableEffect(lab) {
        onDispose {
            lab.unregisterDiagnosticsCallback()
        }
    }

    val refreshAll = {
        bindingSnapshot = lab.getConnectivityBindingSnapshot()
        linkDetailsSnapshot = lab.getLinkPropertiesDetails()
        trafficSnapshot = lab.getTrafficStatsSnapshot()
        wifiMloSnapshot = lab.getWifiMloSnapshot()
        vpnDiagSnapshot = lab.getVpnAndDiagnosticsSnapshot(diagnosticsEvents.toList())
        onShowMessage("Extended network metrics refreshed")
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // 1. Process Network Binding & Background Data Status
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lan,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Process Binding & Background Policy",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = refreshAll) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Network Lab")
                        }
                    }

                    if (bindingSnapshot.error != null) {
                        Text(
                            text = "Error: ${bindingSnapshot.error}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    NetworkKeyValueRow("Active Network", bindingSnapshot.activeNetworkSummary)
                    NetworkKeyValueRow("Bound Process Network", bindingSnapshot.boundNetworkSummary)
                    NetworkKeyValueRow("isDefaultNetworkActive()", bindingSnapshot.isDefaultNetworkActive.toString())
                    NetworkKeyValueRow("Restrict Background", bindingSnapshot.restrictBackgroundLabel)
                    NetworkKeyValueRow("Interface", bindingSnapshot.interfaceName ?: "None")
                    NetworkKeyValueRow(
                        "Bandwidth (Down/Up)",
                        "${bindingSnapshot.linkDownstreamKbps ?: "-"} / ${bindingSnapshot.linkUpstreamKbps ?: "-"} kbps"
                    )
                    if (bindingSnapshot.dnsServers.isNotEmpty()) {
                        NetworkKeyValueRow("DNS Servers", bindingSnapshot.dnsServers.joinToString())
                    }
                    NetworkKeyValueRow("Background Data Setting", bindingSnapshot.backgroundDataSetting.toString())
                    NetworkKeyValueRow("Network Preference", bindingSnapshot.networkPreference.toString())
                    NetworkKeyValueRow("Connection Owner UID", bindingSnapshot.connectionOwnerUidProbe ?: "-")

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Connectivity ACTION_* Catalog:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        lab.getConnectivityActionCatalog().forEach { (name, action) ->
                            AssistChip(
                                onClick = { onShowMessage("$name = $action") },
                                label = { Text(name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Multipath Preference:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        bindingSnapshot.multipathLabels.forEach { flag ->
                            AssistChip(onClick = {}, label = { Text(flag, style = MaterialTheme.typography.labelSmall) })
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                lab.setProcessNetworkBinding(bindToActive = true)
                                    .onSuccess { ok ->
                                        bindingSnapshot = lab.getConnectivityBindingSnapshot()
                                        onShowMessage("bindProcessToNetwork(active) -> $ok")
                                    }
                                    .onFailure { onShowMessage("Bind failed: ${it.message}") }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Bind Active")
                        }
                        OutlinedButton(
                            onClick = {
                                lab.setProcessNetworkBinding(bindToActive = false)
                                    .onSuccess { ok ->
                                        bindingSnapshot = lab.getConnectivityBindingSnapshot()
                                        onShowMessage("bindProcessToNetwork(null) -> $ok")
                                    }
                                    .onFailure { onShowMessage("Unbind failed: ${it.message}") }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Binding")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val res = lab.tryCreateSocketKeepaliveProbe(ContextCompat.getMainExecutor(context))
                                onShowMessage(res)
                            }
                        ) {
                            Text("Probe Keepalive")
                        }
                        OutlinedButton(
                            onClick = {
                                val res = lab.startSocketKeepalive(
                                    intervalSeconds = 20,
                                    executor = ContextCompat.getMainExecutor(context),
                                    onEvent = { onShowMessage(it) }
                                )
                                onShowMessage(res)
                            }
                        ) {
                            Text("Start Keepalive")
                        }
                        OutlinedButton(
                            onClick = { onShowMessage(lab.stopSocketKeepalive()) }
                        ) {
                            Text("Stop Keepalive")
                        }
                        OutlinedButton(
                            onClick = {
                                onShowMessage(
                                    lab.requestAndReleaseNetworkSample(
                                        usePendingIntent = true,
                                        onEvent = { onShowMessage(it) }
                                    )
                                )
                            }
                        ) {
                            Text("Request+Release Net")
                        }
                        OutlinedButton(
                            onClick = {
                                onShowMessage(
                                    lab.toggleBestMatchingNetworkCallback(
                                        register = true,
                                        onEvent = { onShowMessage(it) }
                                    )
                                )
                            }
                        ) {
                            Text("BestMatching CB")
                        }
                        OutlinedButton(
                            onClick = {
                                onShowMessage(lab.reportNetworkFeedback(reportBad = false, hasConnectivity = true))
                            }
                        ) {
                            Text("Report Conn+BW")
                        }
                        OutlinedButton(
                            onClick = {
                                onShowMessage(lab.reportNetworkFeedback(reportBad = true, hasConnectivity = false))
                            }
                        ) {
                            Text("Report Bad Net")
                        }
                        OutlinedButton(
                            onClick = { onShowMessage(lab.setProcessDefaultNetworkLegacy(bindToActive = true)) }
                        ) {
                            Text("Legacy DefaultNet")
                        }
                        OutlinedButton(
                            onClick = { onShowMessage(lab.handleCaptivePortalAction(dismiss = true)) }
                        ) {
                            Text("Captive Dismiss")
                        }
                        OutlinedButton(
                            onClick = { onShowMessage(lab.handleCaptivePortalAction(dismiss = false)) }
                        ) {
                            Text("Captive Ignore")
                        }
                        OutlinedButton(
                            onClick = { onShowMessage(lab.inspectEthernetNetworkSpecifier("eth0")) }
                        ) {
                            Text("Ethernet Specifier")
                        }
                    }
                }
            }
        }

        // 2. Live TrafficStats (Total / Mobile / UID / ThreadTag)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DataUsage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Live TrafficStats (UID ${trafficSnapshot.uid})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    NetworkKeyValueRow("Total RX / TX", "${formatTrafficBytes(trafficSnapshot.totalRxBytes)} / ${formatTrafficBytes(trafficSnapshot.totalTxBytes)}")
                    NetworkKeyValueRow("Mobile RX / TX", "${formatTrafficBytes(trafficSnapshot.mobileRxBytes)} / ${formatTrafficBytes(trafficSnapshot.mobileTxBytes)}")
                    NetworkKeyValueRow(
                        "Interface (${trafficSnapshot.ifaceName ?: "wlan0"}) Bytes",
                        "${formatTrafficBytes(trafficSnapshot.ifaceRxBytes)} / ${formatTrafficBytes(trafficSnapshot.ifaceTxBytes)}"
                    )
                    NetworkKeyValueRow(
                        "Interface (${trafficSnapshot.ifaceName ?: "wlan0"}) Pkts",
                        "${formatTrafficCount(trafficSnapshot.ifaceRxPackets)} / ${formatTrafficCount(trafficSnapshot.ifaceTxPackets)}"
                    )
                    NetworkKeyValueRow("UID RX / TX Bytes", "${formatTrafficBytes(trafficSnapshot.uidRxBytes)} / ${formatTrafficBytes(trafficSnapshot.uidTxBytes)}")
                    NetworkKeyValueRow("UID RX / TX Packets", "${formatTrafficCount(trafficSnapshot.uidRxPackets)} / ${formatTrafficCount(trafficSnapshot.uidTxPackets)}")
                    NetworkKeyValueRow("UID TCP RX / TX Bytes", "${formatTrafficBytes(trafficSnapshot.uidTcpRxBytes)} / ${formatTrafficBytes(trafficSnapshot.uidTcpTxBytes)}")
                    NetworkKeyValueRow("UID TCP RX / TX Segs", "${formatTrafficCount(trafficSnapshot.uidTcpRxSegments)} / ${formatTrafficCount(trafficSnapshot.uidTcpTxSegments)}")
                    NetworkKeyValueRow("UID UDP RX / TX Bytes", "${formatTrafficBytes(trafficSnapshot.uidUdpRxBytes)} / ${formatTrafficBytes(trafficSnapshot.uidUdpTxBytes)}")
                    NetworkKeyValueRow("UID UDP RX / TX Pkts", "${formatTrafficCount(trafficSnapshot.uidUdpRxPackets)} / ${formatTrafficCount(trafficSnapshot.uidUdpTxPackets)}")
                    NetworkKeyValueRow(
                        "Current ThreadStatsTag",
                        "0x${trafficSnapshot.threadStatsTag.toUInt().toString(16)} (${trafficSnapshot.threadStatsTag})"
                    )
                    NetworkKeyValueRow(
                        "Current ThreadStatsUid",
                        if (trafficSnapshot.threadStatsUid >= 0) trafficSnapshot.threadStatsUid.toString() else "Unset (${trafficSnapshot.threadStatsUid})"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = threadTagInput,
                            onValueChange = { threadTagInput = it },
                            label = { Text("Thread Tag (int / 0xhex)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val parsed = parseTagInput(threadTagInput)
                                if (parsed != null) {
                                    val prev = lab.getAndSetThreadStatsTag(parsed)
                                    trafficSnapshot = lab.getTrafficStatsSnapshot()
                                    onShowMessage("Tag swapped: prev=0x${prev.toUInt().toString(16)}, new=0x${parsed.toUInt().toString(16)}")
                                } else {
                                    onShowMessage("Invalid integer or hex tag")
                                }
                            }
                        ) {
                            Text("Get&Set")
                        }
                        OutlinedButton(
                            onClick = {
                                lab.clearThreadStatsTag()
                                trafficSnapshot = lab.getTrafficStatsSnapshot()
                                onShowMessage("ThreadStatsTag cleared")
                            }
                        ) {
                            Text("Clear")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = threadUidInput,
                            onValueChange = { threadUidInput = it },
                            label = { Text("Thread UID (API 28+)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val parsed = threadUidInput.trim().toIntOrNull()
                                if (parsed != null) {
                                    val applied = lab.setThreadStatsUid(parsed)
                                    trafficSnapshot = lab.getTrafficStatsSnapshot()
                                    onShowMessage("ThreadStatsUid set to $applied")
                                } else {
                                    onShowMessage("Invalid UID integer")
                                }
                            }
                        ) {
                            Text("Set UID")
                        }
                        OutlinedButton(
                            onClick = {
                                lab.clearThreadStatsUid()
                                trafficSnapshot = lab.getTrafficStatsSnapshot()
                                onShowMessage("ThreadStatsUid cleared")
                            }
                        ) {
                            Text("Clear")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val parsed = parseTagInput(threadTagInput)
                                lab.incrementOperationCount(1, parsed)
                                onShowMessage("incrementOperationCount(1) recorded")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Inc Op Count")
                        }
                        Button(
                            onClick = {
                                socketTagDiagnosticsResult = lab.runSocketTaggingDiagnostics()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Tag Socket/FD")
                        }
                    }
                    socketTagDiagnosticsResult?.let { diag ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = diag,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. Wi-Fi 7 MLO & Link Speed Inspector
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Wi-Fi 7 MLO & Link Speed Inspector",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (!wifiMloSnapshot.isAvailable) {
                        Text(
                            text = wifiMloSnapshot.note ?: "Wi-Fi details unavailable.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        NetworkKeyValueRow("Wi-Fi Standard", wifiMloSnapshot.wifiStandardLabel)
                        NetworkKeyValueRow("Security Type", wifiMloSnapshot.currentSecurityTypeLabel)
                        NetworkKeyValueRow(
                            "Max Supported TX / RX",
                            "${wifiMloSnapshot.maxSupportedTxMbps ?: "-"} / ${wifiMloSnapshot.maxSupportedRxMbps ?: "-"} Mbps"
                        )
                        NetworkKeyValueRow(
                            "AP MLD MAC (Wi-Fi 7)",
                            wifiMloSnapshot.apMldMacAddress ?: "N/A"
                        )
                        NetworkKeyValueRow(
                            "AP MLO Link ID / Assoc",
                            "${wifiMloSnapshot.apMloLinkId ?: "-"} / ${wifiMloSnapshot.associatedMloLinksCount}"
                        )
                        NetworkKeyValueRow(
                            "Units (Freq / Speed)",
                            "${wifiMloSnapshot.frequencyUnits} / ${wifiMloSnapshot.linkSpeedUnits}"
                        )
                        NetworkKeyValueRow(
                            "Redactions / IEs",
                            "${wifiMloSnapshot.applicableRedactions ?: "-"} / ${wifiMloSnapshot.informationElementsCount}"
                        )
                        NetworkKeyValueRow(
                            "Passpoint FQDN / Name",
                            "${wifiMloSnapshot.passpointFqdn ?: "-"} / ${wifiMloSnapshot.passpointProviderFriendlyName ?: "-"}"
                        )
                        NetworkKeyValueRow(
                            "Passpoint ID / SubId",
                            "${wifiMloSnapshot.passpointUniqueId ?: "-"} / ${wifiMloSnapshot.subscriptionId ?: "-"}"
                        )
                        NetworkKeyValueRow(
                            "Supplicant / Restricted",
                            "${wifiMloSnapshot.supplicantStateLabel ?: "-"} / ${wifiMloSnapshot.isRestricted ?: "-"}"
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onShowMessage(lab.buildSampleWifiInfo()) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Build & Copy Sample WifiInfo (API 31+)")
                        }

                        wifiMloSnapshot.note?.let { note ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Affiliated MLO Links (${wifiMloSnapshot.affiliatedMloLinks.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (wifiMloSnapshot.affiliatedMloLinks.isEmpty()) {
                            Text(
                                text = "No affiliated MLO links reported on current connection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            wifiMloSnapshot.affiliatedMloLinks.forEach { link ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = "Link #${link.linkId} • ${link.state} • Band ${link.band} • Ch ${link.channel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "AP: ${link.apMacAddress ?: "N/A"} • STA: ${link.staMacAddress ?: "N/A"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. VPN & ConnectivityDiagnostics Status
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "VPN & ConnectivityDiagnostics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    vpnDiagSnapshot.error?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    NetworkKeyValueRow("VpnManager Supported", vpnDiagSnapshot.vpnManagerSupported.toString())
                    NetworkKeyValueRow(
                        "Provisioned VPN Profile",
                        if (vpnDiagSnapshot.hasProvisionedVpnProfile) {
                            "Type ${vpnDiagSnapshot.vpnProfileType} (Session: ${vpnDiagSnapshot.vpnSessionId ?: "N/A"})"
                        } else {
                            "None provisioned"
                        }
                    )
                    NetworkKeyValueRow(
                        "Always-On / Lockdown",
                        "${vpnDiagSnapshot.isAlwaysOn} / ${vpnDiagSnapshot.isLockdownEnabled}"
                    )
                    vpnDiagSnapshot.vpnActionEventConstant?.let { action ->
                        NetworkKeyValueRow("VPN Event Action", action)
                    }
                    NetworkKeyValueRow("ConnectivityDiagnostics", vpnDiagSnapshot.diagnosticsSupported.toString())

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val executor = ContextCompat.getMainExecutor(context)
                                lab.registerDiagnosticsCallback(executor) { event ->
                                    diagnosticsEvents.add(0, event)
                                    if (diagnosticsEvents.size > 10) {
                                        diagnosticsEvents.removeAt(diagnosticsEvents.lastIndex)
                                    }
                                }.onSuccess {
                                    isDiagRegistered = true
                                    onShowMessage("ConnectivityDiagnosticsCallback registered")
                                }.onFailure {
                                    onShowMessage("Registration failed: ${it.message}")
                                }
                            },
                            enabled = !isDiagRegistered && vpnDiagSnapshot.diagnosticsSupported,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Register Diag")
                        }
                        OutlinedButton(
                            onClick = {
                                lab.unregisterDiagnosticsCallback()
                                isDiagRegistered = false
                                onShowMessage("ConnectivityDiagnosticsCallback unregistered")
                            },
                            enabled = isDiagRegistered,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Unregister")
                        }
                    }

                    if (diagnosticsEvents.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Recent Diagnostics Events:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        diagnosticsEvents.forEach { ev ->
                            Text(
                                text = "• $ev",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 5. LinkProperties, LinkAddress Details & NetworkRequest.Builder
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lan,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "LinkProperties, LinkAddress & NetworkRequest",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { linkDetailsSnapshot = lab.getLinkPropertiesDetails() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh LinkProperties")
                        }
                    }

                    linkDetailsSnapshot.error?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    NetworkKeyValueRow("Interface / Domains", "${linkDetailsSnapshot.interfaceName ?: "-"} / ${linkDetailsSnapshot.domains ?: "None"}")
                    NetworkKeyValueRow("MTU / WakeOnLAN", "${linkDetailsSnapshot.mtu ?: "-"} / ${linkDetailsSnapshot.isWakeOnLanSupported ?: "-"}")
                    NetworkKeyValueRow(
                        "IPv4 / Global IPv6",
                        "${linkDetailsSnapshot.hasIpv4Address} / ${linkDetailsSnapshot.hasGlobalIpv6Address}"
                    )
                    NetworkKeyValueRow(
                        "Default Route (v4/v6)",
                        "${linkDetailsSnapshot.hasIpv4DefaultRoute} / ${linkDetailsSnapshot.hasIpv6DefaultRoute}"
                    )
                    NetworkKeyValueRow(
                        "Stacked Route Ifaces",
                        linkDetailsSnapshot.stackedLinksInterfaces.joinToString().ifBlank { "None" }
                    )

                    if (linkDetailsSnapshot.linkAddresses.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "LinkAddresses (${linkDetailsSnapshot.linkAddresses.size}):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        linkDetailsSnapshot.linkAddresses.forEach { la ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = "${la.address}/${la.prefixLength} • v4=${la.isIpv4} v6=${la.isIpv6} • globalPref=${la.isGlobalPreferred}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "scope=${la.scopeLabel} (${la.scope}) • flags=${la.flagsLabels.joinToString()} (${la.flags})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }

                    if (linkDetailsSnapshot.routes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Routes (${linkDetailsSnapshot.routes.size}):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        linkDetailsSnapshot.routes.take(6).forEach { rt ->
                            Text(
                                text = "• ${rt.destination} via ${rt.gateway ?: "direct"} (${rt.interfaceName ?: "?"}) [${rt.typeLabel}, def=${rt.isDefaultRoute}, gw=${rt.hasGateway}]",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        text = "NetworkRequest.Builder Options",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = reqRequireValidated,
                            onClick = { reqRequireValidated = !reqRequireValidated },
                            label = { Text("VALIDATED") }
                        )
                        FilterChip(
                            selected = reqRequireNotMetered,
                            onClick = { reqRequireNotMetered = !reqRequireNotMetered },
                            label = { Text("NOT_METERED") }
                        )
                        FilterChip(
                            selected = reqRemoveNotRestricted,
                            onClick = { reqRemoveNotRestricted = !reqRemoveNotRestricted },
                            label = { Text("rm NOT_RESTRICTED") }
                        )
                        FilterChip(
                            selected = reqIncludeOtherUid,
                            onClick = { reqIncludeOtherUid = !reqIncludeOtherUid },
                            label = { Text("OtherUidNets") }
                        )
                        FilterChip(
                            selected = reqUseEthSpecifier,
                            onClick = { reqUseEthSpecifier = !reqUseEthSpecifier },
                            label = { Text("EthSpecifier") }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            networkRequestPreview = lab.buildNetworkRequestPreview(
                                requireValidated = reqRequireValidated,
                                requireNotMetered = reqRequireNotMetered,
                                removeNotRestricted = reqRemoveNotRestricted,
                                includeOtherUidNetworks = reqIncludeOtherUid,
                                useEthernetSpecifier = reqUseEthSpecifier
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Build NetworkRequest Preview")
                    }
                    networkRequestPreview?.let { reqRes ->
                        Spacer(modifier = Modifier.height(6.dp))
                        if (reqRes.error != null) {
                            Text(
                                text = reqRes.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            NetworkKeyValueRow("Added Caps", reqRes.addedCapabilities.joinToString())
                            NetworkKeyValueRow("Removed Caps", reqRes.removedCapabilities.joinToString().ifBlank { "None" })
                            NetworkKeyValueRow("Other UID Nets (API 31+)", reqRes.includeOtherUidNetworks.toString())
                            NetworkKeyValueRow("Specifier", reqRes.specifierSummary)
                            NetworkKeyValueRow("Active Signal (dBm)", reqRes.activeSignalStrengthDbm?.toString() ?: "Unspecified")
                            Text(
                                text = reqRes.summary,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        text = "L2capNetworkSpecifier (API 36 / BAKLAVA+)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = l2capPsmInput,
                            onValueChange = { l2capPsmInput = it },
                            label = { Text("PSM") },
                            singleLine = true,
                            modifier = Modifier.weight(0.35f)
                        )
                        OutlinedTextField(
                            value = l2capMacInput,
                            onValueChange = { l2capMacInput = it },
                            label = { Text("Remote MAC") },
                            singleLine = true,
                            modifier = Modifier.weight(0.65f)
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        L2capRoleOption.entries.forEach { opt ->
                            FilterChip(
                                selected = l2capRole == opt,
                                onClick = { l2capRole = opt },
                                label = { Text(opt.label) }
                            )
                        }
                        L2capHeaderCompressionOption.entries.forEach { comp ->
                            FilterChip(
                                selected = l2capCompression == comp,
                                onClick = { l2capCompression = comp },
                                label = { Text("Hdr:${comp.label}") }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            l2capSnapshot = lab.inspectL2capNetworkSpecifier(
                                psm = l2capPsmInput.trim().toIntOrNull() ?: 0x1001,
                                remoteMac = l2capMacInput,
                                role = l2capRole,
                                headerCompression = l2capCompression
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Inspect L2capNetworkSpecifier")
                    }
                    l2capSnapshot?.let { l2 ->
                        if (l2.error != null) {
                            Text(
                                text = l2.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            NetworkKeyValueRow("Role / PSM", "${l2.roleLabel} / ${l2.psm}")
                            NetworkKeyValueRow("Header Compression", l2.headerCompressionLabel)
                            NetworkKeyValueRow("Remote MAC / Matches", "${l2.remoteAddress} / ${l2.canBeSatisfiedBySame}")
                            NetworkKeyValueRow("Redacted", l2.redactedSummary)
                            Text(
                                text = l2.networkRequestSummary,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

/**
 * Displays a two-column monospace key-value diagnostic row.
 */
@Composable
private fun NetworkKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.55f)
        )
    }
}

/**
 * Formats a byte count into a human-readable B/KB/MB/GB string, or `"Unsupported"` if negative.
 */
private fun formatTrafficBytes(bytes: Long): String {
    if (bytes == TrafficStats.UNSUPPORTED.toLong() || bytes < 0L) return "Unsupported"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${"%.1f".format(bytes / 1024.0)} KB"
        bytes < 1024L * 1024L * 1024L -> "${"%.2f".format(bytes / (1024.0 * 1024.0))} MB"
        else -> "${"%.2f".format(bytes / (1024.0 * 1024.0 * 1024.0))} GB"
    }
}

/**
 * Formats a packet or socket count, returning `"Unsupported"` when [TrafficStats.UNSUPPORTED].
 */
private fun formatTrafficCount(count: Long): String {
    return if (count == TrafficStats.UNSUPPORTED.toLong() || count < 0L) "Unsupported" else count.toString()
}

/**
 * Parses a decimal or `0x`-prefixed hexadecimal traffic tag string into an [Int], or `null` if invalid.
 */
private fun parseTagInput(raw: String): Int? {
    val trimmed = raw.trim()
    return if (trimmed.startsWith("0x", ignoreCase = true)) {
        trimmed.substring(2).toUIntOrNull(16)?.toInt()
    } else {
        trimmed.toIntOrNull()
    }
}
