package com.example.droidsample.ui.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.droidsample.network.DnsBenchmarkResult
import com.example.droidsample.network.HttpProbeResult
import com.example.droidsample.network.LatencySeriesSummary
import com.example.droidsample.network.NetworkDiagnosticsHelper
import com.example.droidsample.network.SocketPingResult
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Diagnostics and latency benchmarking view (DNS resolution, TCP socket reachability, and HTTP probe).
 */
@Composable
fun PingBenchmarkView(modifier: Modifier = Modifier) {
    val coroutineScope = rememberCoroutineScope()
    var targetHost by remember { mutableStateOf("dns.google") }
    var targetPort by remember { mutableStateOf("443") }

    var isRunningDns by remember { mutableStateOf(false) }
    var dnsResult by remember { mutableStateOf<DnsBenchmarkResult?>(null) }

    var isRunningTcp by remember { mutableStateOf(false) }
    var tcpResult by remember { mutableStateOf<SocketPingResult?>(null) }
    var seriesResult by remember { mutableStateOf<LatencySeriesSummary?>(null) }

    var isRunningHttp by remember { mutableStateOf(false) }
    var httpResult by remember { mutableStateOf<HttpProbeResult?>(null) }

    LabScrollPage(modifier = modifier) {
        LabSectionCard(title = "Benchmark Target Endpoint", icon = Icons.Default.Dns) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                LabTextField(value = targetHost, onValueChange = { targetHost = it }, label = "Hostname / IP", monospace = true, modifier = Modifier.weight(2f))
                LabTextField(value = targetPort, onValueChange = { targetPort = it }, label = "Port", monospace = true, modifier = Modifier.weight(1f))
            }
            LabQuickActions(
                "Google DNS" to { targetHost = "dns.google"; targetPort = "443" },
                "Cloudflare" to { targetHost = "one.one.one.one"; targetPort = "443" },
                "Captive Portal" to { targetHost = "connectivitycheck.gstatic.com"; targetPort = "80" },
                style = LabActionStyle.OUTLINED,
            )
        }

        LabSectionCard(
            title = "DNS Resolution Benchmark",
            icon = Icons.Default.Dns,
            headerAction = {
                ProgressActionButton(
                    label = "Resolve",
                    running = isRunningDns,
                    enabled = !isRunningDns && targetHost.isNotBlank(),
                    onClick = {
                        coroutineScope.launch {
                            isRunningDns = true
                            dnsResult = NetworkDiagnosticsHelper.benchmarkDns(targetHost)
                            isRunningDns = false
                        }
                    },
                )
            },
        ) {
            dnsResult?.let { res ->
                LabBanner(
                    title = res.hostname,
                    message = if (res.isSuccessful) "Resolved ${res.resolvedIps.size} record(s) in ${res.durationMs} ms" else "Error: ${res.errorMessage ?: "Resolution Failed"}",
                    tone = if (res.isSuccessful) LabTone.SUCCESS else LabTone.ERROR,
                )
                if (res.resolvedIps.isNotEmpty()) {
                    LabCodeBlock(text = res.resolvedIps.joinToString("\n"), title = "Resolved Addresses")
                }
            }
        }

        LabSectionCard(
            title = "TCP Ping Latency Series",
            icon = Icons.Default.Speed,
            headerAction = {
                ProgressActionButton(
                    label = "Ping (x5)",
                    running = isRunningTcp,
                    enabled = !isRunningTcp && targetHost.isNotBlank(),
                    onClick = {
                        coroutineScope.launch {
                            isRunningTcp = true
                            val port = targetPort.toIntOrNull() ?: 443
                            tcpResult = NetworkDiagnosticsHelper.benchmarkTcpSocket(targetHost, port)
                            seriesResult = NetworkDiagnosticsHelper.runPingSeries(targetHost, port, count = 5)
                            isRunningTcp = false
                        }
                    },
                )
            },
        ) {
            seriesResult?.let { series ->
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Min", "${series.minMs} ms", tone = LabTone.SUCCESS),
                        LabMetric("Avg", String.format(Locale.US, "%.1f ms", series.avgMs), tone = LabTone.INFO),
                        LabMetric("Max", "${series.maxMs} ms", tone = LabTone.WARNING),
                        LabMetric("Loss", "${series.lossPercent.toInt()}%", tone = if (series.lossPercent > 0f) LabTone.ERROR else LabTone.SUCCESS),
                    ),
                    columns = 4,
                )
                LabKeyValueList(
                    "Target Series" to "${series.host} (${series.successful}/${series.attempts} ok)",
                    "Single Socket Probe" to (tcpResult?.let { "${it.host}:${it.port} -> " + if (it.isReachable) "${it.latencyMs} ms" else (it.errorMessage ?: "Unreachable") } ?: "N/A"),
                    "RTT Samples" to series.samples.joinToString(", ") { if (it >= 0) "${it}ms" else "timeout" },
                    monospace = true,
                )
            }
        }

        LabSectionCard(
            title = "Captive Portal HTTP Probe",
            icon = Icons.Default.VpnLock,
            headerAction = {
                ProgressActionButton(
                    label = "Probe",
                    running = isRunningHttp,
                    enabled = !isRunningHttp,
                    onClick = {
                        coroutineScope.launch {
                            isRunningHttp = true
                            httpResult = NetworkDiagnosticsHelper.probeHttpConnectivity()
                            isRunningHttp = false
                        }
                    },
                )
            },
        ) {
            httpResult?.let { probe ->
                val ok = probe.isSuccess && !probe.isCaptivePortal
                LabBanner(
                    title = probe.message,
                    message = "Status: HTTP ${probe.statusCode} • Round-Trip: ${probe.latencyMs} ms",
                    tone = if (ok) LabTone.SUCCESS else LabTone.ERROR,
                )
                LabKeyValueList("Probe URL" to probe.url, monospace = true, copyable = true)
            }
        }
    }
}

/**
 * Compact action button displaying a [CircularProgressIndicator] while [running] is true.
 */
@Composable
private fun ProgressActionButton(
    label: String,
    running: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(onClick = onClick, enabled = enabled) {
        if (running) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
        } else {
            Text(label)
        }
    }
}
