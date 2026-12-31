package com.example.droidsample.ui.network

import android.net.TrafficStats
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import com.example.droidsample.network.L2capHeaderCompressionOption
import com.example.droidsample.network.L2capRoleOption
import com.example.droidsample.network.L2capSpecifierSnapshot
import com.example.droidsample.network.NetworkExtendedLab
import com.example.droidsample.network.NetworkRequestPreviewResult
import com.example.droidsample.network.PosixOsDiagnosticsLab
import com.example.droidsample.network.PosixOsSnapshot
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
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
    modifier: Modifier = Modifier,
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
    var networkRequestPreview by remember { mutableStateOf<NetworkRequestPreviewResult?>(lab.buildNetworkRequestPreview()) }

    var l2capPsmInput by remember { mutableStateOf("4097") }
    var l2capMacInput by remember { mutableStateOf("02:00:00:00:01:02") }
    var l2capRole by remember { mutableStateOf(L2capRoleOption.CLIENT) }
    var l2capCompression by remember { mutableStateOf(L2capHeaderCompressionOption.NONE) }
    var l2capSnapshot by remember { mutableStateOf<L2capSpecifierSnapshot?>(lab.inspectL2capNetworkSpecifier()) }

    var threadTagInput by remember { mutableStateOf("0x1001") }
    var threadUidInput by remember { mutableStateOf(trafficSnapshot.uid.toString()) }
    var socketTagDiagnosticsResult by remember { mutableStateOf<String?>(null) }

    val posixLab = remember(context) { PosixOsDiagnosticsLab(context) }
    var posixPathInput by remember { mutableStateOf(context.filesDir.absolutePath) }
    var posixSnapshot by remember { mutableStateOf(posixLab.runPosixDiagnostics(posixPathInput)) }

    LaunchedEffect(Unit) {
        while (true) {
            trafficSnapshot = lab.getTrafficStatsSnapshot()
            delay(1500L)
        }
    }

    DisposableEffect(lab) { onDispose { lab.unregisterDiagnosticsCallback() } }

    val refreshAll = {
        bindingSnapshot = lab.getConnectivityBindingSnapshot()
        linkDetailsSnapshot = lab.getLinkPropertiesDetails()
        trafficSnapshot = lab.getTrafficStatsSnapshot()
        wifiMloSnapshot = lab.getWifiMloSnapshot()
        vpnDiagSnapshot = lab.getVpnAndDiagnosticsSnapshot(diagnosticsEvents.toList())
        onShowMessage("Extended network metrics refreshed")
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Extended Network Lab",
                metrics = listOf(
                    LabMetric("UID ${trafficSnapshot.uid}", "${formatTrafficBytes(trafficSnapshot.uidRxBytes)} / ${formatTrafficBytes(trafficSnapshot.uidTxBytes)}", Icons.Default.DataUsage, LabTone.PRIMARY),
                    LabMetric("Active Iface", bindingSnapshot.interfaceName ?: "None", Icons.Default.Lan, LabTone.INFO),
                    LabMetric("Wi-Fi Std", wifiMloSnapshot.wifiStandardLabel, Icons.Default.Wifi, LabTone.SUCCESS),
                    LabMetric("Diagnostics", if (vpnDiagSnapshot.diagnosticsSupported) "Ready" else "N/A", Icons.Default.Shield, LabTone.NEUTRAL),
                ),
                columns = 2,
                headerAction = {
                    IconButton(onClick = refreshAll) { Icon(Icons.Default.Refresh, contentDescription = "Refresh Network Lab") }
                },
            )
        }

        item {
            LabSectionCard(title = "Process Binding & Background Policy", icon = Icons.Default.Lan) {
                bindingSnapshot.error?.let { LabBanner(message = "Error: $it", tone = LabTone.ERROR) }
                val bindingRows = buildList {
                    add("Active Network" to bindingSnapshot.activeNetworkSummary)
                    add("Bound Process Network" to "${bindingSnapshot.boundNetworkSummary} (bound=${bindingSnapshot.isBoundToProcess})")
                    add("isDefaultNetworkActive()" to bindingSnapshot.isDefaultNetworkActive.toString())
                    add("Restrict Background" to bindingSnapshot.restrictBackgroundLabel)
                    add("Multipath Pref Code" to bindingSnapshot.multipathPreference.toString())
                    add("Interface" to (bindingSnapshot.interfaceName ?: "None"))
                    add("Bandwidth (Down/Up)" to "${bindingSnapshot.linkDownstreamKbps ?: "-"} / ${bindingSnapshot.linkUpstreamKbps ?: "-"} kbps")
                    if (bindingSnapshot.dnsServers.isNotEmpty()) add("DNS Servers" to bindingSnapshot.dnsServers.joinToString())
                    add("Background Data Setting" to bindingSnapshot.backgroundDataSetting.toString())
                    add("Network Preference" to bindingSnapshot.networkPreference.toString())
                    add("Connection Owner UID" to (bindingSnapshot.connectionOwnerUidProbe ?: "-"))
                }
                LabKeyValueList(items = bindingRows, monospace = true)

                Text("Connectivity ACTION_* Catalog:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    lab.getConnectivityActionCatalog().forEach { (name, action) ->
                        AssistChip(onClick = { onShowMessage("$name = $action") }, label = { Text(name, style = MaterialTheme.typography.labelSmall) })
                    }
                }

                if (bindingSnapshot.multipathLabels.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                        bindingSnapshot.multipathLabels.forEach { LabStatusBadge(it, tone = LabTone.INFO) }
                    }
                }

                val exec = ContextCompat.getMainExecutor(context)
                LabActionRow(
                    listOf(
                        LabAction("Bind Active", {
                            lab.setProcessNetworkBinding(bindToActive = true)
                                .onSuccess { ok -> bindingSnapshot = lab.getConnectivityBindingSnapshot(); onShowMessage("bindProcessToNetwork(active) -> $ok") }
                                .onFailure { onShowMessage("Bind failed: ${it.message}") }
                        }),
                        LabAction("Clear Binding", {
                            lab.setProcessNetworkBinding(bindToActive = false)
                                .onSuccess { ok -> bindingSnapshot = lab.getConnectivityBindingSnapshot(); onShowMessage("bindProcessToNetwork(null) -> $ok") }
                                .onFailure { onShowMessage("Unbind failed: ${it.message}") }
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
                LabQuickActions(
                    "Probe Keepalive" to { onShowMessage(lab.tryCreateSocketKeepaliveProbe(exec)) },
                    "Start Keepalive" to { onShowMessage(lab.startSocketKeepalive(20, exec) { onShowMessage(it) }) },
                    "Stop Keepalive" to { onShowMessage(lab.stopSocketKeepalive()) },
                    "Request+Release Net" to { onShowMessage(lab.requestAndReleaseNetworkSample(usePendingIntent = true) { onShowMessage(it) }) },
                    "BestMatching CB" to { onShowMessage(lab.toggleBestMatchingNetworkCallback(register = true) { onShowMessage(it) }) },
                    "Report Conn+BW" to { onShowMessage(lab.reportNetworkFeedback(reportBad = false, hasConnectivity = true)) },
                    "Report Bad Net" to { onShowMessage(lab.reportNetworkFeedback(reportBad = true, hasConnectivity = false)) },
                    "Legacy DefaultNet" to { onShowMessage(lab.setProcessDefaultNetworkLegacy(bindToActive = true)) },
                    "Captive Dismiss" to { onShowMessage(lab.handleCaptivePortalAction(dismiss = true)) },
                    "Captive Ignore" to { onShowMessage(lab.handleCaptivePortalAction(dismiss = false)) },
                    "Ethernet Specifier" to { onShowMessage(lab.inspectEthernetNetworkSpecifier("eth0")) },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabCollapsibleSection(title = "Live TrafficStats (UID ${trafficSnapshot.uid})", icon = Icons.Default.DataUsage, initialExpanded = true) {
                val iface = trafficSnapshot.ifaceName ?: "wlan0"
                LabKeyValueList(
                    "Total RX / TX" to "${formatTrafficBytes(trafficSnapshot.totalRxBytes)} / ${formatTrafficBytes(trafficSnapshot.totalTxBytes)}",
                    "Mobile RX / TX" to "${formatTrafficBytes(trafficSnapshot.mobileRxBytes)} / ${formatTrafficBytes(trafficSnapshot.mobileTxBytes)}",
                    "Interface ($iface) Bytes" to "${formatTrafficBytes(trafficSnapshot.ifaceRxBytes)} / ${formatTrafficBytes(trafficSnapshot.ifaceTxBytes)}",
                    "Interface ($iface) Pkts" to "${formatTrafficCount(trafficSnapshot.ifaceRxPackets)} / ${formatTrafficCount(trafficSnapshot.ifaceTxPackets)}",
                    "UID RX / TX Bytes" to "${formatTrafficBytes(trafficSnapshot.uidRxBytes)} / ${formatTrafficBytes(trafficSnapshot.uidTxBytes)}",
                    "UID RX / TX Packets" to "${formatTrafficCount(trafficSnapshot.uidRxPackets)} / ${formatTrafficCount(trafficSnapshot.uidTxPackets)}",
                    "UID TCP RX / TX Bytes" to "${formatTrafficBytes(trafficSnapshot.uidTcpRxBytes)} / ${formatTrafficBytes(trafficSnapshot.uidTcpTxBytes)}",
                    "UID TCP RX / TX Segs" to "${formatTrafficCount(trafficSnapshot.uidTcpRxSegments)} / ${formatTrafficCount(trafficSnapshot.uidTcpTxSegments)}",
                    "UID UDP RX / TX Bytes" to "${formatTrafficBytes(trafficSnapshot.uidUdpRxBytes)} / ${formatTrafficBytes(trafficSnapshot.uidUdpTxBytes)}",
                    "UID UDP RX / TX Pkts" to "${formatTrafficCount(trafficSnapshot.uidUdpRxPackets)} / ${formatTrafficCount(trafficSnapshot.uidUdpTxPackets)}",
                    "Current ThreadStatsTag" to "0x${trafficSnapshot.threadStatsTag.toUInt().toString(16)} (${trafficSnapshot.threadStatsTag})",
                    "Current ThreadStatsUid" to if (trafficSnapshot.threadStatsUid >= 0) trafficSnapshot.threadStatsUid.toString() else "Unset (${trafficSnapshot.threadStatsUid})",
                    monospace = true,
                )
                HorizontalDivider()
                LabTextField(value = threadTagInput, onValueChange = { threadTagInput = it }, label = "Thread Tag (int / 0xhex)", monospace = true)
                LabQuickActions(
                    "Get&Set Tag" to {
                        val parsed = parseTagInput(threadTagInput)
                        if (parsed != null) {
                            val prev = lab.getAndSetThreadStatsTag(parsed)
                            trafficSnapshot = lab.getTrafficStatsSnapshot()
                            onShowMessage("Tag swapped: prev=0x${prev.toUInt().toString(16)}, new=0x${parsed.toUInt().toString(16)}")
                        } else {
                            onShowMessage("Invalid integer or hex tag")
                        }
                    },
                    "Clear Tag" to { lab.clearThreadStatsTag(); trafficSnapshot = lab.getTrafficStatsSnapshot(); onShowMessage("ThreadStatsTag cleared") },
                    "Inc Op Count" to { lab.incrementOperationCount(1, parseTagInput(threadTagInput)); onShowMessage("incrementOperationCount(1) recorded") },
                    "Tag Socket/FD" to { socketTagDiagnosticsResult = lab.runSocketTaggingDiagnostics() },
                    style = LabActionStyle.TONAL,
                )
                LabTextField(value = threadUidInput, onValueChange = { threadUidInput = it }, label = "Thread UID (API 28+)", monospace = true)
                LabQuickActions(
                    "Set UID" to {
                        val parsed = threadUidInput.trim().toIntOrNull()
                        if (parsed != null) {
                            val applied = lab.setThreadStatsUid(parsed)
                            trafficSnapshot = lab.getTrafficStatsSnapshot()
                            onShowMessage("ThreadStatsUid set to $applied")
                        } else {
                            onShowMessage("Invalid UID integer")
                        }
                    },
                    "Clear UID" to { lab.clearThreadStatsUid(); trafficSnapshot = lab.getTrafficStatsSnapshot(); onShowMessage("ThreadStatsUid cleared") },
                    style = LabActionStyle.OUTLINED,
                )
                socketTagDiagnosticsResult?.let { LabCodeBlock(text = it, title = "Socket Tagging Diagnostics") }
            }
        }

        item {
            LabCollapsibleSection(title = "Wi-Fi 7 MLO & Link Speed Inspector", icon = Icons.Default.Wifi) {
                if (!wifiMloSnapshot.isAvailable) {
                    LabBanner(message = wifiMloSnapshot.note ?: "Wi-Fi details unavailable.", tone = LabTone.WARNING)
                } else {
                    LabKeyValueList(
                        "Wi-Fi Standard" to wifiMloSnapshot.wifiStandardLabel,
                        "Security Type" to wifiMloSnapshot.currentSecurityTypeLabel,
                        "Max Supported TX / RX" to "${wifiMloSnapshot.maxSupportedTxMbps ?: "-"} / ${wifiMloSnapshot.maxSupportedRxMbps ?: "-"} Mbps",
                        "AP MLD MAC (Wi-Fi 7)" to (wifiMloSnapshot.apMldMacAddress ?: "N/A"),
                        "AP MLO Link ID / Assoc" to "${wifiMloSnapshot.apMloLinkId ?: "-"} / ${wifiMloSnapshot.associatedMloLinksCount}",
                        "Units (Freq / Speed)" to "${wifiMloSnapshot.frequencyUnits} / ${wifiMloSnapshot.linkSpeedUnits}",
                        "Redactions / IEs" to "${wifiMloSnapshot.applicableRedactions ?: "-"} / ${wifiMloSnapshot.informationElementsCount}",
                        "Passpoint FQDN / Name" to "${wifiMloSnapshot.passpointFqdn ?: "-"} / ${wifiMloSnapshot.passpointProviderFriendlyName ?: "-"}",
                        "Passpoint ID / SubId" to "${wifiMloSnapshot.passpointUniqueId ?: "-"} / ${wifiMloSnapshot.subscriptionId ?: "-"}",
                        "Supplicant / Restricted" to "${wifiMloSnapshot.supplicantStateLabel ?: "-"} / ${wifiMloSnapshot.isRestricted ?: "-"}",
                        monospace = true,
                    )
                    OutlinedButton(onClick = { onShowMessage(lab.buildSampleWifiInfo()) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Build & Copy Sample WifiInfo (API 31+)")
                    }
                    wifiMloSnapshot.note?.let { LabBanner(message = it, tone = LabTone.INFO) }
                    if (wifiMloSnapshot.affiliatedMloLinks.isEmpty()) {
                        LabBanner(message = "No affiliated MLO links reported on current connection.", tone = LabTone.NEUTRAL)
                    } else {
                        val linksText = wifiMloSnapshot.affiliatedMloLinks.joinToString("\n") { link ->
                            "Link #${link.linkId} • ${link.state} • Band ${link.band} • Ch ${link.channel} • AP=${link.apMacAddress ?: "N/A"} STA=${link.staMacAddress ?: "N/A"}"
                        }
                        LabCodeBlock(text = linksText, title = "Affiliated MLO Links (${wifiMloSnapshot.affiliatedMloLinks.size})")
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(title = "VPN & ConnectivityDiagnostics", icon = Icons.Default.Shield) {
                vpnDiagSnapshot.error?.let { LabBanner(message = it, tone = LabTone.ERROR) }
                val vpnRows = buildList {
                    add("VpnManager Supported" to vpnDiagSnapshot.vpnManagerSupported.toString())
                    add(
                        "Provisioned VPN Profile" to if (vpnDiagSnapshot.hasProvisionedVpnProfile) {
                            "Type ${vpnDiagSnapshot.vpnProfileType} (Session: ${vpnDiagSnapshot.vpnSessionId ?: "N/A"})"
                        } else {
                            "None provisioned"
                        },
                    )
                    add("Always-On / Lockdown" to "${vpnDiagSnapshot.isAlwaysOn} / ${vpnDiagSnapshot.isLockdownEnabled}")
                    vpnDiagSnapshot.vpnActionEventConstant?.let { add("VPN Event Action" to it) }
                    add("ConnectivityDiagnostics" to vpnDiagSnapshot.diagnosticsSupported.toString())
                    add("Snapshot Events" to "${vpnDiagSnapshot.diagnosticsEvents.size}")
                }
                LabKeyValueList(items = vpnRows, monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Register Diag", {
                            val executor = ContextCompat.getMainExecutor(context)
                            lab.registerDiagnosticsCallback(executor) { event ->
                                diagnosticsEvents.add(0, event)
                                if (diagnosticsEvents.size > 10) diagnosticsEvents.removeAt(diagnosticsEvents.lastIndex)
                            }.onSuccess {
                                isDiagRegistered = true; onShowMessage("ConnectivityDiagnosticsCallback registered")
                            }.onFailure {
                                onShowMessage("Registration failed: ${it.message}")
                            }
                        }, enabled = !isDiagRegistered && vpnDiagSnapshot.diagnosticsSupported),
                        LabAction("Unregister", {
                            lab.unregisterDiagnosticsCallback()
                            isDiagRegistered = false
                            onShowMessage("ConnectivityDiagnosticsCallback unregistered")
                        }, style = LabActionStyle.OUTLINED, enabled = isDiagRegistered),
                    ),
                )
                if (diagnosticsEvents.isNotEmpty()) {
                    LabLogConsole(title = "Recent Diagnostics Events", logs = diagnosticsEvents, onClear = { diagnosticsEvents.clear() })
                }
            }
        }

        item {
            LabCollapsibleSection(title = "LinkProperties, LinkAddress & NetworkRequest", icon = Icons.Default.Lan) {
                LabActionRow(listOf(LabAction("Refresh LinkProperties", { linkDetailsSnapshot = lab.getLinkPropertiesDetails() }, Icons.Default.Refresh, LabActionStyle.OUTLINED)))
                linkDetailsSnapshot.error?.let { LabBanner(message = it, tone = LabTone.ERROR) }
                LabKeyValueList(
                    "Interface / Domains" to "${linkDetailsSnapshot.interfaceName ?: "-"} / ${linkDetailsSnapshot.domains ?: "None"}",
                    "MTU / WakeOnLAN" to "${linkDetailsSnapshot.mtu ?: "-"} / ${linkDetailsSnapshot.isWakeOnLanSupported ?: "-"}",
                    "IPv4 / Global IPv6" to "${linkDetailsSnapshot.hasIpv4Address} / ${linkDetailsSnapshot.hasGlobalIpv6Address}",
                    "Default Route (v4/v6)" to "${linkDetailsSnapshot.hasIpv4DefaultRoute} / ${linkDetailsSnapshot.hasIpv6DefaultRoute}",
                    "Stacked Route Ifaces" to linkDetailsSnapshot.stackedLinksInterfaces.joinToString().ifBlank { "None" },
                    monospace = true,
                )
                if (linkDetailsSnapshot.linkAddresses.isNotEmpty()) {
                    val laText = linkDetailsSnapshot.linkAddresses.joinToString("\n") { la ->
                        "${la.address}/${la.prefixLength} [v4=${la.isIpv4}, v6=${la.isIpv6}, globalPref=${la.isGlobalPreferred}] scope=${la.scopeLabel}(${la.scope}) flags=${la.flagsLabels.joinToString()}(${la.flags})"
                    }
                    LabCodeBlock(text = laText, title = "LinkAddresses (${linkDetailsSnapshot.linkAddresses.size})")
                }
                if (linkDetailsSnapshot.routes.isNotEmpty()) {
                    val rtText = linkDetailsSnapshot.routes.take(6).joinToString("\n") { rt ->
                        "${rt.destination} via ${rt.gateway ?: "direct"} (${rt.interfaceName ?: "?"}) [${rt.typeLabel}, def=${rt.isDefaultRoute}, gw=${rt.hasGateway}]"
                    }
                    LabCodeBlock(text = rtText, title = "Routes (${linkDetailsSnapshot.routes.size})")
                }

                HorizontalDivider()
                Text("NetworkRequest.Builder Options", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    listOf(
                        Triple("VALIDATED", reqRequireValidated) { reqRequireValidated = !reqRequireValidated },
                        Triple("NOT_METERED", reqRequireNotMetered) { reqRequireNotMetered = !reqRequireNotMetered },
                        Triple("rm NOT_RESTRICTED", reqRemoveNotRestricted) { reqRemoveNotRestricted = !reqRemoveNotRestricted },
                        Triple("OtherUidNets", reqIncludeOtherUid) { reqIncludeOtherUid = !reqIncludeOtherUid },
                        Triple("EthSpecifier", reqUseEthSpecifier) { reqUseEthSpecifier = !reqUseEthSpecifier },
                    ).forEach { (label, checked, onClick) ->
                        FilterChip(selected = checked, onClick = onClick, label = { Text(label) })
                    }
                }
                Button(
                    onClick = {
                        networkRequestPreview = lab.buildNetworkRequestPreview(reqRequireValidated, reqRequireNotMetered, reqRemoveNotRestricted, reqIncludeOtherUid, reqUseEthSpecifier)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Build NetworkRequest Preview") }
                networkRequestPreview?.let { reqRes ->
                    if (reqRes.error != null) {
                        LabBanner(message = reqRes.error, tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList(
                            "Added Caps" to reqRes.addedCapabilities.joinToString(),
                            "Removed Caps" to reqRes.removedCapabilities.joinToString().ifBlank { "None" },
                            "Other UID Nets (API 31+)" to reqRes.includeOtherUidNetworks.toString(),
                            "Specifier" to reqRes.specifierSummary,
                            "Active Signal (dBm)" to (reqRes.activeSignalStrengthDbm?.toString() ?: "Unspecified"),
                            monospace = true,
                        )
                        LabCodeBlock(text = reqRes.summary, title = "NetworkRequest Summary")
                    }
                }

                HorizontalDivider()
                Text("L2capNetworkSpecifier (API 36 / BAKLAVA+)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(value = l2capPsmInput, onValueChange = { l2capPsmInput = it }, label = "PSM", monospace = true, modifier = Modifier.weight(0.35f))
                    LabTextField(value = l2capMacInput, onValueChange = { l2capMacInput = it }, label = "Remote MAC", monospace = true, modifier = Modifier.weight(0.65f))
                }
                LabChipSelector(L2capRoleOption.entries, l2capRole, { l2capRole = it }, { it.label })
                LabChipSelector(L2capHeaderCompressionOption.entries, l2capCompression, { l2capCompression = it }, { "Hdr:${it.label}" })
                OutlinedButton(
                    onClick = {
                        l2capSnapshot = lab.inspectL2capNetworkSpecifier(
                            psm = l2capPsmInput.trim().toIntOrNull() ?: 0x1001,
                            remoteMac = l2capMacInput,
                            role = l2capRole,
                            headerCompression = l2capCompression,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Inspect L2capNetworkSpecifier") }
                l2capSnapshot?.let { l2 ->
                    if (l2.error != null) {
                        LabBanner(message = l2.error, tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList(
                            "API Supported" to l2.isSupportedApi.toString(),
                            "Role / PSM" to "${l2.roleLabel} / ${l2.psm}",
                            "Header Compression" to l2.headerCompressionLabel,
                            "Remote MAC / Matches" to "${l2.remoteAddress} / ${l2.canBeSatisfiedBySame}",
                            "Redacted" to l2.redactedSummary,
                            monospace = true,
                        )
                        LabCodeBlock(text = l2.networkRequestSummary, title = "L2CAP Request Summary")
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(title = "POSIX Syscalls (android.system.Os)", icon = Icons.Default.Tune) {
                LabTextField(value = posixPathInput, onValueChange = { posixPathInput = it }, label = "Target Path for Os.stat()", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Run Os.* Syscall Probe", {
                            posixSnapshot = posixLab.runPosixDiagnostics(posixPathInput)
                        }),
                    ),
                )
                if (posixSnapshot.error != null) {
                    LabBanner(message = posixSnapshot.error.orEmpty(), tone = LabTone.ERROR)
                }
                LabKeyValueList(
                    "UID / PID" to "${posixSnapshot.uid} / ${posixSnapshot.pid}",
                    "uname sysname / nodename" to "${posixSnapshot.sysname} / ${posixSnapshot.nodename}",
                    "uname release / machine" to "${posixSnapshot.release} / ${posixSnapshot.machine}",
                    "uname version" to posixSnapshot.version,
                    "stat Target Path" to posixSnapshot.statTargetPath,
                    "stat Size / Mode" to "${posixSnapshot.statSizeBytes}B / ${posixSnapshot.statModeOctal}",
                    "stat Inode / UID:GID" to "${posixSnapshot.statInode} / ${posixSnapshot.statUidGid}",
                    "pipe / poll" to posixSnapshot.pipeLoopbackResult,
                    "poll revents" to "0x${posixSnapshot.pollRevents.toString(16)}",
                    monospace = true,
                )
            }
        }
    }
}

/** Formats a byte count into a human-readable B/KB/MB/GB string, or `"Unsupported"` if negative. */
private fun formatTrafficBytes(bytes: Long): String {
    if (bytes == TrafficStats.UNSUPPORTED.toLong() || bytes < 0L) return "Unsupported"
    return LabFormatters.formatBytes(bytes)
}

/** Formats a packet or socket count, returning `"Unsupported"` when [TrafficStats.UNSUPPORTED]. */
private fun formatTrafficCount(count: Long): String =
    if (count == TrafficStats.UNSUPPORTED.toLong() || count < 0L) "Unsupported" else count.toString()

/** Parses a decimal or `0x`-prefixed hexadecimal traffic tag string into an [Int], or `null` if invalid. */
private fun parseTagInput(raw: String): Int? {
    val trimmed = raw.trim()
    return if (trimmed.startsWith("0x", ignoreCase = true)) {
        trimmed.substring(2).toUIntOrNull(16)?.toInt()
    } else {
        LabFormatters.parseFlexibleInt(trimmed)
    }
}
