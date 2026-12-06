package com.example.droidsample.ui.network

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.network.BidirectionalStreamProbeResult
import com.example.droidsample.network.DnsRecordType
import com.example.droidsample.network.DnsResolverResult
import com.example.droidsample.network.HttpDnsDiagnosticsLab
import com.example.droidsample.network.HttpEngineProbeResult
import com.example.droidsample.network.LocalSocketProbeResult
import com.example.droidsample.network.NetworkBoundProbeResult

/**
 * Interactive tab exercising `android.net.http.HttpEngine` (QUIC/HTTP3, ConnectionMigrationOptions,
 * DnsOptions, UrlRequest/HeaderBlock), `android.net.DnsResolver` (A, AAAA, TXT),
 * `ProxyInfo`, `CaptivePortal`, and `Network.bindSocket` via [HttpDnsDiagnosticsLab].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HttpDnsSslTab(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lab = remember(context) { HttpDnsDiagnosticsLab(context) }

    DisposableEffect(lab) {
        onDispose { lab.release() }
    }

    var enableQuic by remember { mutableStateOf(true) }
    var enableHttp2 by remember { mutableStateOf(true) }
    var enableBrotli by remember { mutableStateOf(true) }
    var quicHostInput by remember { mutableStateOf("www.google.com") }
    var probeUrlInput by remember { mutableStateOf("https://www.google.com/generate_204") }

    val httpSupported = remember(lab) { lab.isHttpEngineSupported() }
    var engineConfig by remember {
        mutableStateOf(
            lab.buildAndInspectHttpEngine(
                enableQuic = enableQuic,
                enableHttp2 = enableHttp2,
                enableBrotli = enableBrotli,
                allowedQuicHost = quicHostInput
            )
        )
    }
    var probeRunning by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<HttpEngineProbeResult?>(null) }
    var uploadBodyInput by remember { mutableStateOf("") }
    var streamRunning by remember { mutableStateOf(false) }
    var streamResult by remember { mutableStateOf<BidirectionalStreamProbeResult?>(null) }
    var cancelNote by remember { mutableStateOf<String?>(null) }
    var selectedPriorityIndex by remember { mutableStateOf(3) }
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
        mutableStateOf(
            lab.runProxyCaptiveAndBindDiagnostics(
                proxyHost = proxyHostInput,
                proxyPort = proxyPortInput.toIntOrNull() ?: 8080,
                pacUrl = pacUrlInput,
                bindTargetHost = bindHostInput
            )
        )
    }
    var netProbeRunning by remember { mutableStateOf(false) }
    var netProbeResult by remember { mutableStateOf<NetworkBoundProbeResult?>(null) }

    var ipLiteralInput by remember { mutableStateOf("2001:4860:4860::8888") }
    var inetDiag by remember { mutableStateOf(lab.inspectInetAddress("2001:4860:4860::8888")) }
    var gatewayInput by remember { mutableStateOf("192.168.1.1") }
    var dnsIpInput by remember { mutableStateOf("1.1.1.1") }
    var blockingSecInput by remember { mutableStateOf("300") }
    var ipBlockingDiag by remember {
        mutableStateOf(lab.inspectIpConfigurationAndBlockingOption())
    }
    var trustDiag by remember { mutableStateOf(lab.inspectTrustManagerExtensions()) }
    var urlStreamFactorySummary by remember { mutableStateOf<String?>(null) }
    var httpCacheSummary by remember { mutableStateOf<String?>(null) }

    var localSocketNameInput by remember { mutableStateOf("droidsample.unix.probe") }
    var localSocketPayloadInput by remember { mutableStateOf("PING-LOCAL-SOCKET") }
    var localSocketRunning by remember { mutableStateOf(false) }
    var localSocketResult by remember { mutableStateOf<LocalSocketProbeResult?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // 1. HttpEngine (QUIC / HTTP2 / ConnectionMigration / DnsOptions / UrlRequest)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Http,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "HttpEngine & QUIC/HTTP3 Stack",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    HttpDiagRow("HttpEngine Supported", httpSupported.toString())

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = enableQuic,
                            onClick = { enableQuic = !enableQuic },
                            label = { Text("QUIC") }
                        )
                        FilterChip(
                            selected = enableHttp2,
                            onClick = { enableHttp2 = !enableHttp2 },
                            label = { Text("HTTP/2") }
                        )
                        FilterChip(
                            selected = enableBrotli,
                            onClick = { enableBrotli = !enableBrotli },
                            label = { Text("Brotli") }
                        )
                    }

                    OutlinedTextField(
                        value = quicHostInput,
                        onValueChange = { quicHostInput = it },
                        label = { Text("Allowed QUIC Host Hint") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = probeUrlInput,
                        onValueChange = { probeUrlInput = it },
                        label = { Text("UrlRequest Probe URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = uploadBodyInput,
                        onValueChange = { uploadBodyInput = it },
                        label = { Text("Optional POST UploadDataProvider Body") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("IDLE", "LOWEST", "LOW", "MEDIUM", "HIGHEST").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = selectedPriorityIndex == idx,
                                onClick = { selectedPriorityIndex = idx },
                                label = { Text(label) }
                            )
                        }
                        FilterChip(
                            selected = directExecutorAllowed,
                            onClick = { directExecutorAllowed = !directExecutorAllowed },
                            label = { Text("DirectExec") }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                engineConfig = lab.buildAndInspectHttpEngine(
                                    enableQuic = enableQuic,
                                    enableHttp2 = enableHttp2,
                                    enableBrotli = enableBrotli,
                                    allowedQuicHost = quicHostInput
                                )
                            }
                        ) {
                            Text("Build HttpEngine")
                        }
                        Button(
                            enabled = !probeRunning,
                            onClick = {
                                probeRunning = true
                                cancelNote = null
                                lab.runHttpEngineProbe(
                                    url = probeUrlInput,
                                    uploadPayload = uploadBodyInput.takeIf { it.isNotBlank() },
                                    priorityIndex = selectedPriorityIndex,
                                    directExecutorAllowed = directExecutorAllowed
                                ) { res ->
                                    probeResult = res
                                    probeRunning = false
                                }
                            }
                        ) {
                            Text("Run UrlRequest Probe")
                        }
                        OutlinedButton(
                            enabled = probeRunning,
                            onClick = {
                                val canceled = lab.cancelActiveUrlRequest()
                                cancelNote = if (canceled) "Cancel requested" else "No active request"
                            }
                        ) {
                            Text("Cancel Request")
                        }
                        OutlinedButton(
                            enabled = !streamRunning,
                            onClick = {
                                streamRunning = true
                                lab.runBidirectionalStreamProbe(
                                    url = probeUrlInput,
                                    priorityIndex = selectedPriorityIndex,
                                    writePayload = uploadBodyInput.takeIf { it.isNotBlank() }
                                ) { res ->
                                    streamResult = res
                                    streamRunning = false
                                }
                            }
                        ) {
                            Text("Run BidirectionalStream")
                        }
                        OutlinedButton(
                            onClick = { urlStreamFactorySummary = lab.inspectHttpEngineUrlStreamHandlerFactory() }
                        ) {
                            Text("URLStreamFactory")
                        }
                        OutlinedButton(
                            onClick = { httpCacheSummary = lab.installOrInspectHttpResponseCache() }
                        ) {
                            Text("HttpResponseCache")
                        }
                    }

                    urlStreamFactorySummary?.let {
                        HttpDiagRow("URLStreamHandlerFactory", it)
                    }
                    httpCacheSummary?.let {
                        HttpDiagRow("HttpResponseCache", it)
                    }

                    cancelNote?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall)
                    }

                    if (probeRunning || streamRunning) {
                        CircularProgressIndicator()
                    }

                    HorizontalDivider()

                    if (engineConfig.error != null) {
                        Text(
                            text = engineConfig.error ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        HttpDiagRow("Engine Version", engineConfig.engineVersion)
                        HttpDiagRow("Migration", engineConfig.migrationPolicySummary)
                        HttpDiagRow("DnsOptions", engineConfig.dnsOptionsSummary)
                        HttpDiagRow("QuicOptions", engineConfig.quicOptionsSummary)
                    }

                    probeResult?.let { res ->
                        HorizontalDivider()
                        if (res.error != null) {
                            Text(
                                text = "Probe Error: ${res.error}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            HttpDiagRow("HTTP Status", "${res.statusCode} ${res.statusText}")
                            HttpDiagRow("Method / Priority", "${res.httpMethod} / ${res.priority}")
                            HttpDiagRow("Protocol", res.negotiatedProtocol)
                            HttpDiagRow("Bytes / Cached", "${res.receivedByteCount}B / ${res.wasCached} (cacheOff=${res.cacheDisabled})")
                            HttpDiagRow("Req Status / Done", "${res.requestStatusCode} / ${res.requestDone}")
                            HttpDiagRow("TrafficStats Tag/Uid", "${res.trafficStatsTag ?: "-"} / ${res.trafficStatsUid ?: "-"} (direct=${res.directExecutorAllowed})")
                            if (res.uploadBytesSent > 0L) {
                                HttpDiagRow("Uploaded Bytes", "${res.uploadBytesSent}B")
                            }
                            HttpDiagRow("HeaderBlock Keys", res.responseHeaders.keys.take(6).joinToString())
                        }
                    }

                    streamResult?.let { sRes ->
                        HorizontalDivider()
                        if (sRes.error != null) {
                            Text(
                                text = "BidirectionalStream Error: ${sRes.error}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            HttpDiagRow("Stream Status", "${sRes.statusCode} (${sRes.negotiatedProtocol})")
                            HttpDiagRow("Stream Method / Priority", "${sRes.httpMethod} / ${sRes.priority}")
                            HttpDiagRow("Stream Bytes / Done", "${sRes.receivedByteCount}B / ${sRes.streamDone}")
                            HttpDiagRow("TrafficStats Tag/Uid", "${sRes.trafficStatsTag ?: "-"} / ${sRes.trafficStatsUid ?: "-"}")
                            HttpDiagRow("DelayHeaders / Write", "${sRes.delayRequestHeadersUntilFirstFlush} / ${sRes.writeInvoked}")
                            HttpDiagRow("Trailers Count", sRes.trailersCount.toString())
                        }
                    }
                }
            }
        }

        // 2. Async DnsResolver (A / AAAA / TXT)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Dns,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Async DnsResolver (A / AAAA / TXT)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = dnsDomainInput,
                        onValueChange = { dnsDomainInput = it },
                        label = { Text("Domain Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DnsRecordType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedDnsType == type,
                                onClick = { selectedDnsType = type },
                                label = { Text(type.label) }
                            )
                        }
                    }

                    Button(
                        enabled = !dnsRunning,
                        onClick = {
                            dnsRunning = true
                            lab.queryDnsAsync(dnsDomainInput, selectedDnsType) { res ->
                                dnsResult = res
                                dnsRunning = false
                            }
                        }
                    ) {
                        Text("Query DnsResolver")
                    }

                    if (dnsRunning) {
                        CircularProgressIndicator()
                    }

                    dnsResult?.let { res ->
                        HorizontalDivider()
                        if (res.error != null) {
                            Text(
                                text = res.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            HttpDiagRow("Query", "${res.domain} (${res.recordType.name})")
                            HttpDiagRow("Latency / RCODE", "${res.latencyMs}ms / ${res.rcode}")
                            Text(
                                text = res.answers.joinToString("\n").ifBlank { "No records" },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // 3. ProxyInfo, CaptivePortal & Network.bindSocket
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.VpnKey,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ProxyInfo, CaptivePortal & bindSocket",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = proxyHostInput,
                        onValueChange = { proxyHostInput = it },
                        label = { Text("Direct Proxy Host") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = proxyPortInput,
                        onValueChange = { proxyPortInput = it },
                        label = { Text("Direct Proxy Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pacUrlInput,
                        onValueChange = { pacUrlInput = it },
                        label = { Text("PAC URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bindHostInput,
                        onValueChange = { bindHostInput = it },
                        label = { Text("Network.bindSocket Target Host") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                proxySocketDiag = lab.runProxyCaptiveAndBindDiagnostics(
                                    proxyHost = proxyHostInput,
                                    proxyPort = proxyPortInput.toIntOrNull() ?: 8080,
                                    pacUrl = pacUrlInput,
                                    bindTargetHost = bindHostInput
                                )
                            }
                        ) {
                            Text("Run Proxy & Socket Diagnostics")
                        }
                        OutlinedButton(
                            enabled = !netProbeRunning,
                            onClick = {
                                netProbeRunning = true
                                lab.runNetworkBoundProbe(dnsDomainInput) { res ->
                                    netProbeResult = res
                                    netProbeRunning = false
                                }
                            }
                        ) {
                            Text("Network.openConnection Probe")
                        }
                    }

                    HorizontalDivider()
                    HttpDiagRow("Direct Proxy", proxySocketDiag.directProxySummary)
                    HttpDiagRow("PAC Proxy", proxySocketDiag.pacProxySummary)
                    HttpDiagRow("System Proxy", proxySocketDiag.systemDefaultProxySummary)
                    HttpDiagRow("Captive Portal", proxySocketDiag.hasCaptivePortalCapability.toString())
                    HttpDiagRow("LinkProperties", proxySocketDiag.linkPropertiesSummary)
                    HttpDiagRow("bindSocket(${proxySocketDiag.bindSocketTarget})", proxySocketDiag.bindSocketSucceeded.toString())
                    Text(
                        text = proxySocketDiag.bindSocketDetail,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                    netProbeResult?.let { nRes ->
                        HorizontalDivider()
                        if (nRes.error != null) {
                            Text(
                                text = "Network Probe Error: ${nRes.error}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            HttpDiagRow("getAllByName", nRes.resolvedAddresses.joinToString())
                            HttpDiagRow("SocketFactory", nRes.socketFactoryName)
                            HttpDiagRow("openConnection HTTP", nRes.httpResponseCode.toString())
                        }
                    }
                }
            }
        }

        // 4. InetAddresses, IpConfiguration, BlockingOption & X509TrustManagerExtensions
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "InetAddresses, IpConfig & TrustManager",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = ipLiteralInput,
                        onValueChange = { ipLiteralInput = it },
                        label = { Text("IPv4/IPv6 Literal (InetAddresses)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gatewayInput,
                        onValueChange = { gatewayInput = it },
                        label = { Text("Static Gateway IP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dnsIpInput,
                        onValueChange = { dnsIpInput = it },
                        label = { Text("Static DNS IP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = blockingSecInput,
                        onValueChange = { blockingSecInput = it },
                        label = { Text("BlockingOption Seconds (API 35+)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("IDLE", "LOWEST", "LOW", "MEDIUM", "HIGHEST").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = selectedPriorityIndex == idx,
                                onClick = { selectedPriorityIndex = idx },
                                label = { Text(label) }
                            )
                        }
                        FilterChip(
                            selected = directExecutorAllowed,
                            onClick = { directExecutorAllowed = !directExecutorAllowed },
                            label = { Text("DirectExec") }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { inetDiag = lab.inspectInetAddress(ipLiteralInput) }) {
                            Text("Parse InetAddress")
                        }
                        OutlinedButton(
                            onClick = {
                                ipBlockingDiag = lab.inspectIpConfigurationAndBlockingOption(
                                    gatewayHost = gatewayInput,
                                    dnsHost = dnsIpInput,
                                    blockingSeconds = blockingSecInput.toIntOrNull() ?: 300
                                )
                            }
                        ) {
                            Text("Inspect IpConfig & Blocking")
                        }
                        OutlinedButton(onClick = { trustDiag = lab.inspectTrustManagerExtensions() }) {
                            Text("Check TrustManagerExt")
                        }
                    }

                    HorizontalDivider()
                    HttpDiagRow("InetAddresses Numeric", "${inetDiag.isNumericAddress} (${inetDiag.bitWidth}-bit)")
                    if (inetDiag.canonicalHostAddress.isNotEmpty()) {
                        HttpDiagRow("Canonical IP", inetDiag.canonicalHostAddress)
                    }
                    HttpDiagRow("IpConfiguration", ipBlockingDiag.ipConfigSummary)
                    HttpDiagRow("BlockingOption", ipBlockingDiag.blockingOptionSummary)
                    HttpDiagRow("TrustManagerExt", trustDiag.detail)
                    HttpDiagRow("Same Trust Config", trustDiag.sameTrustConfigForSubdomain.toString())
                    if (trustDiag.checkServerTrustedSummary.isNotEmpty()) {
                        HttpDiagRow("checkServerTrusted", trustDiag.checkServerTrustedSummary)
                    }
                }
            }
        }

        // 5. LocalSocket & LocalServerSocket UNIX-Domain Loopback Probe
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Dns,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "LocalSocket & LocalServerSocket Probe",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = localSocketNameInput,
                        onValueChange = { localSocketNameInput = it },
                        label = { Text("Abstract Socket Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = localSocketPayloadInput,
                        onValueChange = { localSocketPayloadInput = it },
                        label = { Text("Loopback Echo Payload") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = !localSocketRunning,
                        onClick = {
                            localSocketRunning = true
                            lab.runLocalSocketLoopbackProbe(
                                socketName = localSocketNameInput,
                                payload = localSocketPayloadInput
                            ) { res ->
                                localSocketResult = res
                                localSocketRunning = false
                            }
                        }
                    ) {
                        Text("Run LocalSocket Loopback")
                    }

                    if (localSocketRunning) {
                        CircularProgressIndicator()
                    }

                    localSocketResult?.let { ls ->
                        HorizontalDivider()
                        if (ls.error != null) {
                            Text(
                                text = "LocalSocket Error: ${ls.error}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            HttpDiagRow("Namespace", ls.namespace)
                            HttpDiagRow("Server Addr", ls.serverAddress)
                            HttpDiagRow("Client Remote", ls.clientRemoteAddress)
                            HttpDiagRow("Bound/Conn/Closed", "${ls.isBound} / ${ls.isConnected} / ${ls.isClosedAfterCleanup}")
                            HttpDiagRow("Buffers (Snd/Rcv)", "${ls.sendBufferSize}B / ${ls.receiveBufferSize}B (to=${ls.soTimeoutMs}ms)")
                            HttpDiagRow("Peer Credentials", ls.peerCredentialsSummary)
                            HttpDiagRow("Echo Match / Latency", "${ls.roundTripMatched} (${ls.latencyMs}ms)")
                            HttpDiagRow("Echo Payload", ls.receivedEcho)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

/**
 * Displays a two-column monospace key-value row for HTTP/DNS/network diagnostics.
 */
@Composable
private fun HttpDiagRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.6f)
        )
    }
}
