package com.example.droidsample.ui.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.network.BidirectionalStreamProbeResult
import com.example.droidsample.network.DnsRecordType
import com.example.droidsample.network.DnsResolverResult
import com.example.droidsample.network.HttpDnsDiagnosticsLab
import com.example.droidsample.network.HttpEngineProbeResult
import com.example.droidsample.network.LocalSocketProbeResult
import com.example.droidsample.network.NetworkBoundProbeResult
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab exercising `android.net.http.HttpEngine` (QUIC/HTTP3, ConnectionMigrationOptions,
 * DnsOptions, UrlRequest/HeaderBlock), `android.net.DnsResolver` (A, AAAA, TXT),
 * `ProxyInfo`, `CaptivePortal`, and `Network.bindSocket` via [HttpDnsDiagnosticsLab].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HttpDnsSslTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lab = remember(context) { HttpDnsDiagnosticsLab(context) }

    DisposableEffect(lab) { onDispose { lab.release() } }

    var enableQuic by remember { mutableStateOf(true) }
    var enableHttp2 by remember { mutableStateOf(true) }
    var enableBrotli by remember { mutableStateOf(true) }
    var quicHostInput by remember { mutableStateOf("www.google.com") }
    var probeUrlInput by remember { mutableStateOf("https://www.google.com/generate_204") }

    val httpSupported = remember(lab) { lab.isHttpEngineSupported() }
    var engineConfig by remember {
        mutableStateOf(lab.buildAndInspectHttpEngine(enableQuic, enableHttp2, enableBrotli, quicHostInput))
    }
    var probeRunning by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<HttpEngineProbeResult?>(null) }
    var uploadBodyInput by remember { mutableStateOf("") }
    var streamRunning by remember { mutableStateOf(false) }
    var streamResult by remember { mutableStateOf<BidirectionalStreamProbeResult?>(null) }
    var cancelNote by remember { mutableStateOf<String?>(null) }
    var selectedPriorityIndex by remember { mutableIntStateOf(3) }
    var directExecutorAllowed by remember { mutableStateOf(false) }

    var dnsDomainInput by remember { mutableStateOf("example.com") }
    var selectedDnsType by remember { mutableStateOf(DnsRecordType.A) }
    var dnsRunning by remember { mutableStateOf(false) }
    var dnsResult by remember { mutableStateOf<DnsResolverResult?>(null) }

    var proxyHostInput by remember { mutableStateOf("proxy.droidsample.local") }
    var proxyPortInput by remember { mutableStateOf("8080") }
    var pacUrlInput by remember { mutableStateOf("https://pac.droidsample.local/proxy.pac") }
    var bindHostInput by remember { mutableStateOf("1.1.1.1") }
    var proxySocketDiag by remember {
        mutableStateOf(lab.runProxyCaptiveAndBindDiagnostics(proxyHostInput, proxyPortInput.toIntOrNull() ?: 8080, pacUrlInput, bindHostInput))
    }
    var netProbeRunning by remember { mutableStateOf(false) }
    var netProbeResult by remember { mutableStateOf<NetworkBoundProbeResult?>(null) }

    var ipLiteralInput by remember { mutableStateOf("2001:4860:4860::8888") }
    var inetDiag by remember { mutableStateOf(lab.inspectInetAddress("2001:4860:4860::8888")) }
    var gatewayInput by remember { mutableStateOf("192.168.1.1") }
    var dnsIpInput by remember { mutableStateOf("1.1.1.1") }
    var blockingSecInput by remember { mutableStateOf("300") }
    var ipBlockingDiag by remember { mutableStateOf(lab.inspectIpConfigurationAndBlockingOption()) }
    var trustDiag by remember { mutableStateOf(lab.inspectTrustManagerExtensions()) }
    var urlStreamFactorySummary by remember { mutableStateOf<String?>(null) }
    var httpCacheSummary by remember { mutableStateOf<String?>(null) }

    var localSocketNameInput by remember { mutableStateOf("droidsample.unix.probe") }
    var localSocketPayloadInput by remember { mutableStateOf("PING-LOCAL-SOCKET") }
    var localSocketRunning by remember { mutableStateOf(false) }
    var localSocketResult by remember { mutableStateOf<LocalSocketProbeResult?>(null) }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "HTTP, DNS & Socket Stack",
                metrics = listOf(
                    LabMetric("HttpEngine", if (httpSupported) "Supported" else "Unavailable", Icons.Default.Http, if (httpSupported) LabTone.SUCCESS else LabTone.WARNING),
                    LabMetric("Engine Version", engineConfig.engineVersion.ifBlank { "System" }, Icons.Default.Security, LabTone.INFO),
                ),
                columns = 2,
            )
        }

        item {
            LabSectionCard(
                title = "HttpEngine & QUIC/HTTP3 Stack",
                icon = Icons.Default.Http,
                badge = { LabStatusBadge(if (httpSupported) "Supported" else "Legacy", tone = if (httpSupported) LabTone.SUCCESS else LabTone.NEUTRAL) },
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    listOf(
                        Triple("QUIC", enableQuic) { enableQuic = !enableQuic },
                        Triple("HTTP/2", enableHttp2) { enableHttp2 = !enableHttp2 },
                        Triple("Brotli", enableBrotli) { enableBrotli = !enableBrotli },
                    ).forEach { (label, checked, onClick) ->
                        FilterChip(selected = checked, onClick = onClick, label = { Text(label) })
                    }
                }
                LabTextField(value = quicHostInput, onValueChange = { quicHostInput = it }, label = "Allowed QUIC Host Hint", monospace = true)
                LabTextField(value = probeUrlInput, onValueChange = { probeUrlInput = it }, label = "UrlRequest Probe URL", monospace = true)
                LabTextField(value = uploadBodyInput, onValueChange = { uploadBodyInput = it }, label = "Optional POST UploadDataProvider Body", monospace = true)
                PriorityAndExecutorChips(
                    selectedPriorityIndex = selectedPriorityIndex,
                    onSelectPriority = { selectedPriorityIndex = it },
                    directExecutorAllowed = directExecutorAllowed,
                    onToggleDirectExecutor = { directExecutorAllowed = !directExecutorAllowed },
                )
                LabActionRow(
                    listOf(
                        LabAction("Build HttpEngine", {
                            engineConfig = lab.buildAndInspectHttpEngine(enableQuic, enableHttp2, enableBrotli, quicHostInput)
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Run UrlRequest Probe", {
                            probeRunning = true
                            cancelNote = null
                            lab.runHttpEngineProbe(probeUrlInput, uploadBodyInput.takeIf { it.isNotBlank() }, selectedPriorityIndex, directExecutorAllowed = directExecutorAllowed) {
                                probeResult = it; probeRunning = false
                            }
                        }, enabled = !probeRunning),
                        LabAction("Cancel Request", {
                            cancelNote = if (lab.cancelActiveUrlRequest()) "Cancel requested" else "No active request"
                        }, style = LabActionStyle.OUTLINED, enabled = probeRunning),
                        LabAction("Run BidirectionalStream", {
                            streamRunning = true
                            lab.runBidirectionalStreamProbe(probeUrlInput, selectedPriorityIndex, uploadBodyInput.takeIf { it.isNotBlank() }) {
                                streamResult = it; streamRunning = false
                            }
                        }, style = LabActionStyle.OUTLINED, enabled = !streamRunning),
                        LabAction("URLStreamFactory", { urlStreamFactorySummary = lab.inspectHttpEngineUrlStreamHandlerFactory() }, style = LabActionStyle.OUTLINED),
                        LabAction("HttpResponseCache", { httpCacheSummary = lab.installOrInspectHttpResponseCache() }, style = LabActionStyle.OUTLINED),
                    ),
                )
                cancelNote?.let { LabBanner(message = it, tone = LabTone.INFO) }
                if (probeRunning || streamRunning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

                if (engineConfig.error != null) {
                    LabBanner(message = engineConfig.error.orEmpty(), tone = LabTone.ERROR)
                } else {
                    val engineRows = buildList {
                        add("API Supported / Ext" to "${engineConfig.isSupportedApi} (ext=${engineConfig.sdkExtensionVersion})")
                        add("Engine Version" to engineConfig.engineVersion)
                        add("Protocols (QUIC/H2/Brotli)" to "${engineConfig.quicEnabled} / ${engineConfig.http2Enabled} / ${engineConfig.brotliEnabled}")
                        add("Migration" to engineConfig.migrationPolicySummary)
                        add("DnsOptions" to engineConfig.dnsOptionsSummary)
                        add("QuicOptions" to engineConfig.quicOptionsSummary)
                        urlStreamFactorySummary?.let { add("URLStreamHandlerFactory" to it) }
                        httpCacheSummary?.let { add("HttpResponseCache" to it) }
                    }
                    LabKeyValueList(items = engineRows, monospace = true)
                }

                probeResult?.let { res ->
                    HorizontalDivider()
                    if (res.error != null) {
                        LabBanner(message = "Probe Error: ${res.error}", tone = LabTone.ERROR)
                    } else {
                        val rows = buildList {
                            add("HTTP Status" to "${res.statusCode} ${res.statusText}")
                            add("Method / Priority" to "${res.httpMethod} / ${res.priority}")
                            add("Protocol" to res.negotiatedProtocol)
                            add("Bytes / Cached" to "${res.receivedByteCount}B / ${res.wasCached} (cacheOff=${res.cacheDisabled})")
                            add("Req Status / Done" to "${res.requestStatusCode} / ${res.requestDone}")
                            add("TrafficStats Tag/Uid" to "${res.trafficStatsTag ?: "-"} / ${res.trafficStatsUid ?: "-"} (direct=${res.directExecutorAllowed})")
                            if (res.uploadBytesSent > 0L) add("Uploaded Bytes" to "${res.uploadBytesSent}B")
                            add("HeaderBlock Keys" to res.responseHeaders.keys.take(6).joinToString())
                        }
                        LabKeyValueList(items = rows, monospace = true)
                    }
                }

                streamResult?.let { sRes ->
                    HorizontalDivider()
                    if (sRes.error != null) {
                        LabBanner(message = "BidirectionalStream Error: ${sRes.error}", tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList(
                            "Stream Status" to "${sRes.statusCode} (${sRes.negotiatedProtocol})",
                            "Stream Method / Priority" to "${sRes.httpMethod} / ${sRes.priority}",
                            "Stream Bytes / Done" to "${sRes.receivedByteCount}B / ${sRes.streamDone}",
                            "TrafficStats Tag/Uid" to "${sRes.trafficStatsTag ?: "-"} / ${sRes.trafficStatsUid ?: "-"}",
                            "DelayHeaders / Write" to "${sRes.delayRequestHeadersUntilFirstFlush} / ${sRes.writeInvoked}",
                            "Trailers Count" to sRes.trailersCount.toString(),
                            monospace = true,
                        )
                    }
                }
            }
        }

        item {
            LabSectionCard(title = "Async DnsResolver (A / AAAA / TXT)", icon = Icons.Default.Dns) {
                LabTextField(value = dnsDomainInput, onValueChange = { dnsDomainInput = it }, label = "Domain Name", monospace = true)
                LabChipSelector(
                    options = DnsRecordType.entries,
                    selected = selectedDnsType,
                    onSelect = { selectedDnsType = it },
                    labelProvider = { it.label },
                )
                Button(
                    enabled = !dnsRunning,
                    onClick = {
                        dnsRunning = true
                        lab.queryDnsAsync(dnsDomainInput, selectedDnsType) { res -> dnsResult = res; dnsRunning = false }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Query DnsResolver") }
                if (dnsRunning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                dnsResult?.let { res ->
                    if (res.error != null) {
                        LabBanner(message = res.error, tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList("Query" to "${res.domain} (${res.recordType.name})", "Latency / RCODE" to "${res.latencyMs}ms / ${res.rcode}", monospace = true)
                        LabCodeBlock(text = res.answers.joinToString("\n").ifBlank { "No records" }, title = "DNS Answers")
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(title = "ProxyInfo, CaptivePortal & bindSocket", icon = Icons.Default.VpnKey) {
                LabTextField(value = proxyHostInput, onValueChange = { proxyHostInput = it }, label = "Direct Proxy Host", monospace = true)
                LabTextField(value = proxyPortInput, onValueChange = { proxyPortInput = it }, label = "Direct Proxy Port", monospace = true)
                LabTextField(value = pacUrlInput, onValueChange = { pacUrlInput = it }, label = "PAC URL", monospace = true)
                LabTextField(value = bindHostInput, onValueChange = { bindHostInput = it }, label = "Network.bindSocket Target Host", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Run Proxy & Socket Diagnostics", {
                            proxySocketDiag = lab.runProxyCaptiveAndBindDiagnostics(proxyHostInput, proxyPortInput.toIntOrNull() ?: 8080, pacUrlInput, bindHostInput)
                        }),
                        LabAction("Network.openConnection Probe", {
                            netProbeRunning = true
                            lab.runNetworkBoundProbe(dnsDomainInput) { res -> netProbeResult = res; netProbeRunning = false }
                        }, style = LabActionStyle.OUTLINED, enabled = !netProbeRunning),
                    ),
                )
                LabKeyValueList(
                    "Direct Proxy" to proxySocketDiag.directProxySummary,
                    "PAC Proxy" to proxySocketDiag.pacProxySummary,
                    "System Proxy" to proxySocketDiag.systemDefaultProxySummary,
                    "Captive Portal" to proxySocketDiag.hasCaptivePortalCapability.toString(),
                    "Captive Portal Note" to proxySocketDiag.captivePortalApiNote,
                    "LinkProperties" to proxySocketDiag.linkPropertiesSummary,
                    "bindSocket(${proxySocketDiag.bindSocketTarget})" to proxySocketDiag.bindSocketSucceeded.toString(),
                    monospace = true,
                )
                LabCodeBlock(text = proxySocketDiag.bindSocketDetail, title = "bindSocket Detail")
                netProbeResult?.let { nRes ->
                    if (nRes.error != null) {
                        LabBanner(message = "Network Probe Error: ${nRes.error}", tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList(
                            "getAllByName" to nRes.resolvedAddresses.joinToString(),
                            "SocketFactory" to nRes.socketFactoryName,
                            "openConnection HTTP" to nRes.httpResponseCode.toString(),
                            monospace = true,
                        )
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(title = "InetAddresses, IpConfig & TrustManager", icon = Icons.Default.Security) {
                LabTextField(value = ipLiteralInput, onValueChange = { ipLiteralInput = it }, label = "IPv4/IPv6 Literal (InetAddresses)", monospace = true)
                LabTextField(value = gatewayInput, onValueChange = { gatewayInput = it }, label = "Static Gateway IP", monospace = true)
                LabTextField(value = dnsIpInput, onValueChange = { dnsIpInput = it }, label = "Static DNS IP", monospace = true)
                LabTextField(value = blockingSecInput, onValueChange = { blockingSecInput = it }, label = "BlockingOption Seconds (API 35+)", monospace = true)
                PriorityAndExecutorChips(
                    selectedPriorityIndex = selectedPriorityIndex,
                    onSelectPriority = { selectedPriorityIndex = it },
                    directExecutorAllowed = directExecutorAllowed,
                    onToggleDirectExecutor = { directExecutorAllowed = !directExecutorAllowed },
                )
                LabActionRow(
                    listOf(
                        LabAction("Parse InetAddress", { inetDiag = lab.inspectInetAddress(ipLiteralInput) }),
                        LabAction("Inspect IpConfig & Blocking", {
                            ipBlockingDiag = lab.inspectIpConfigurationAndBlockingOption(gatewayInput, dnsIpInput, blockingSecInput.toIntOrNull() ?: 300)
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Check TrustManagerExt", { trustDiag = lab.inspectTrustManagerExtensions() }, style = LabActionStyle.OUTLINED),
                    ),
                )
                val rows = buildList {
                    add("InetAddress Input" to "${inetDiag.input} (API=${inetDiag.isSupportedApi})")
                    add("InetAddresses Numeric" to "${inetDiag.isNumericAddress} (${inetDiag.bitWidth}-bit)")
                    add("InetAddress Flags" to "loopback=${inetDiag.isLoopback}, siteLocal=${inetDiag.isSiteLocal}, linkLocal=${inetDiag.isLinkLocal}")
                    if (inetDiag.canonicalHostAddress.isNotEmpty()) add("Canonical IP" to inetDiag.canonicalHostAddress)
                    add("IpConfiguration" to "${ipBlockingDiag.ipConfigSummary} (supported=${ipBlockingDiag.ipConfigSupported})")
                    add("BlockingOption" to "${ipBlockingDiag.blockingOptionSummary} (supported=${ipBlockingDiag.blockingOptionSupported})")
                    add("TrustManager Found" to "${trustDiag.trustManagerFound} (accepted=${trustDiag.acceptedIssuersCount}, userAdded=${trustDiag.userAddedIssuersCount})")
                    add("TrustManagerExt" to trustDiag.detail)
                    add("Same Trust Config" to trustDiag.sameTrustConfigForSubdomain.toString())
                    if (trustDiag.checkServerTrustedSummary.isNotEmpty()) add("checkServerTrusted" to trustDiag.checkServerTrustedSummary)
                }
                LabKeyValueList(items = rows, monospace = true)
            }
        }

        item {
            LabCollapsibleSection(title = "LocalSocket & LocalServerSocket Probe", icon = Icons.Default.Dns) {
                LabTextField(value = localSocketNameInput, onValueChange = { localSocketNameInput = it }, label = "Abstract Socket Name", monospace = true)
                LabTextField(value = localSocketPayloadInput, onValueChange = { localSocketPayloadInput = it }, label = "Loopback Echo Payload", monospace = true)
                Button(
                    enabled = !localSocketRunning,
                    onClick = {
                        localSocketRunning = true
                        lab.runLocalSocketLoopbackProbe(localSocketNameInput, localSocketPayloadInput) {
                            localSocketResult = it; localSocketRunning = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Run LocalSocket Loopback") }
                if (localSocketRunning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                localSocketResult?.let { ls ->
                    if (ls.error != null) {
                        LabBanner(message = "LocalSocket Error: ${ls.error}", tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList(
                            "Socket / Namespace" to "${ls.socketName} (${ls.namespace})",
                            "Server Addr" to ls.serverAddress,
                            "Client Local / Remote" to "${ls.clientLocalAddress} -> ${ls.clientRemoteAddress}",
                            "Bound/Conn/Closed" to "${ls.isBound} / ${ls.isConnected} / ${ls.isClosedAfterCleanup}",
                            "Buffers (Snd/Rcv)" to "${ls.sendBufferSize}B / ${ls.receiveBufferSize}B (to=${ls.soTimeoutMs}ms)",
                            "Peer Credentials" to ls.peerCredentialsSummary,
                            "Echo Match / Latency" to "${ls.roundTripMatched} (${ls.latencyMs}ms)",
                            "Sent / Echo Payload" to "${ls.sentMessage} -> ${ls.receivedEcho}",
                            monospace = true,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared chip strip for selecting HTTP request priority (`IDLE`..`HIGHEST`) and toggling `DirectExec`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PriorityAndExecutorChips(
    selectedPriorityIndex: Int,
    onSelectPriority: (Int) -> Unit,
    directExecutorAllowed: Boolean,
    onToggleDirectExecutor: () -> Unit,
) {
    val priorities = listOf("IDLE", "LOWEST", "LOW", "MEDIUM", "HIGHEST")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
    ) {
        priorities.forEachIndexed { idx, label ->
            FilterChip(selected = selectedPriorityIndex == idx, onClick = { onSelectPriority(idx) }, label = { Text(label) })
        }
        FilterChip(selected = directExecutorAllowed, onClick = onToggleDirectExecutor, label = { Text("DirectExec") })
    }
}
