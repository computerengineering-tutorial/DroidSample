package com.example.droidsample.ui.localnet

import android.Manifest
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.example.droidsample.localnet.RttAccessPoint
import com.example.droidsample.localnet.RttMeasurement
import com.example.droidsample.localnet.WifiRttRangingManager
import com.example.droidsample.localnet.WifiRttSecurityMode
import com.example.droidsample.localnet.WifiRttState
import kotlinx.coroutines.launch

/** Wi-Fi RTT (IEEE 802.11mc) tab gated for Android 9.0 (API 28) and higher. */
@Composable
internal fun WifiRttTab(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            StatusBannerCard(
                title = "Wi-Fi RTT Requires Android 9.0+",
                subtitle = "Current device is API ${Build.VERSION.SDK_INT}; IEEE 802.11mc RTT ranging was introduced in API 28.",
                badgeText = "API 28+",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
        return
    }

    WifiRttTabApi28(modifier = modifier)
}

/** Wi-Fi RTT access point discovery and ranging UI for API 28+. */
@OptIn(ExperimentalLayoutApi::class)
@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun WifiRttTabApi28(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { WifiRttRangingManager(context) }

    DisposableEffect(manager) {
        onDispose { manager.close() }
    }

    val isSupported by manager.isSupported.collectAsState()
    val rttState by manager.rttState.collectAsState()
    val accessPoints by manager.rttCapableAccessPoints.collectAsState()
    val measurements by manager.measurements.collectAsState()
    val configDiagnostics by manager.configDiagnostics.collectAsState()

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
    var selectedSecurityMode by remember { mutableStateOf(WifiRttSecurityMode.OPEN) }
    var enable80211azSecure by remember { mutableStateOf(false) }
    val defaultBurstSize = remember(manager) { manager.getDefaultBurstSize() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val (title, subtitle, badge) = when (val state = rttState) {
                WifiRttState.Unsupported -> Triple(
                    "Wi-Fi RTT Unsupported",
                    "Hardware feature android.hardware.wifi.rtt not present",
                    "UNSUPPORTED"
                )
                WifiRttState.Unavailable -> Triple(
                    "Wi-Fi RTT Unavailable",
                    "Enable Wi-Fi and Location services to use 802.11mc",
                    "UNAVAILABLE"
                )
                WifiRttState.Idle -> Triple(
                    "Wi-Fi RTT Ready",
                    "Scan for 802.11mc responders and start ranging",
                    "READY"
                )
                WifiRttState.Ranging -> Triple(
                    "Ranging in Progress...",
                    "Measuring round-trip time to nearby APs",
                    "RANGING"
                )
                is WifiRttState.Results -> Triple(
                    "Ranging Complete",
                    "${state.measurements.size} responder measurement(s) received",
                    "RESULTS"
                )
                is WifiRttState.Error -> Triple(
                    "RTT Error",
                    state.message,
                    state.statusCode?.let { "ERR $it" } ?: "ERROR"
                )
            }
            StatusBannerCard(
                title = title,
                subtitle = subtitle,
                badgeText = badge,
                containerColor = when (rttState) {
                    is WifiRttState.Results -> MaterialTheme.colorScheme.primaryContainer
                    is WifiRttState.Error -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = when (rttState) {
                    is WifiRttState.Results -> MaterialTheme.colorScheme.onPrimaryContainer
                    is WifiRttState.Error -> MaterialTheme.colorScheme.onErrorContainer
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
            SectionHeader("802.11mc / 802.11az Controls (Default Burst: $defaultBurstSize)")
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Security Mode (API 36+)",
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                WifiRttSecurityMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selectedSecurityMode == mode,
                        onClick = { selectedSecurityMode = mode },
                        label = { Text(mode.name) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "802.11az NTB + PASN Secure Ranging (API 36+)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = enable80211azSecure,
                    onCheckedChange = { enable80211azSecure = it }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        val res = manager.scanRttCapableAccessPoints()
                        actionFeedback = res.fold(
                            onSuccess = { found -> "Found ${found.size} 802.11mc responder(s) in scan cache" },
                            onFailure = { it.message ?: "Scan failed" }
                        )
                    }
                ) {
                    Icon(Icons.Default.WifiFind, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Scan 802.11mc APs")
                }

                Button(
                    onClick = {
                        scope.launch {
                            val res = manager.startRanging(
                                burstSize = defaultBurstSize,
                                securityMode = selectedSecurityMode,
                                enable80211azSecure = enable80211azSecure
                            )
                            actionFeedback = res.fold(
                                onSuccess = { list -> "Ranging succeeded (${list.size} measurements)" },
                                onFailure = { it.message ?: "Ranging failed" }
                            )
                        }
                    },
                    enabled = isSupported && rttState !is WifiRttState.Ranging
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Start Ranging")
                }

                FilledTonalButton(
                    onClick = {
                        actionFeedback = manager.readRttCharacteristics().fold(
                            onSuccess = { it },
                            onFailure = { it.message ?: "Read characteristics failed" }
                        )
                    }
                ) {
                    Text("RTT Characteristics")
                }

                FilledTonalButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                            actionFeedback = manager.buildDiagnosticRangingResult("02:00:00:00:00:01").fold(
                                onSuccess = { m ->
                                    "Diag RangingResult: ${m.bssid} dist=${m.distanceMm}mm (802.11az=${m.is80211azNtb})"
                                },
                                onFailure = { it.message ?: "Diag RangingResult failed" }
                            )
                        } else {
                            actionFeedback = "Diagnostic RangingResult.Builder requires API 35+"
                        }
                    }
                ) {
                    Text("Diag Result (API 35+)")
                }

                FilledTonalButton(
                    onClick = {
                        actionFeedback = manager.buildCustomRangingRequestDiagnostics().fold(
                            onSuccess = { it },
                            onFailure = { it.message ?: "Custom RangingRequest failed" }
                        )
                    }
                ) {
                    Text("Inspect RangingRequest")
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

        configDiagnostics?.let { diag ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Responder / PASN Diagnostics",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = diag,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            SectionHeader("RTT-Capable Access Points (${accessPoints.size})")
        }

        if (accessPoints.isEmpty()) {
            item {
                Text(
                    text = "No 802.11mc Access Points found yet. Tap 'Scan 802.11mc APs'.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(accessPoints, key = { it.bssid }) { ap ->
                RttAccessPointCard(ap)
            }
        }

        item {
            SectionHeader("Live Ranging Measurements (${measurements.size})")
        }

        if (measurements.isEmpty()) {
            item {
                Text(
                    text = "No ranging measurements yet. Tap 'Start Ranging' when 802.11mc APs are in range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(measurements, key = { "${it.bssid}_${it.timestampMillis}" }) { m ->
                RttMeasurementCard(m)
            }
        }
    }
}

/** Card displaying an RTT-capable [RttAccessPoint] with its SSID, RSSI, BSSID, and frequency. */
@Composable
private fun RttAccessPointCard(ap: RttAccessPoint) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = ap.ssid.ifBlank { "<Hidden SSID>" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${ap.rssi} dBm",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            KeyValueRow("BSSID", ap.bssid)
            KeyValueRow("Frequency", "${ap.frequencyMhz} MHz (width ${ap.channelWidth})")
            ap.scanDetails?.let { details ->
                KeyValueRow("Scan Details", details)
            }
        }
    }
}

/** Card displaying a Wi-Fi [RttMeasurement] distance result. */
@Composable
private fun RttMeasurementCard(m: RttMeasurement) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = m.ssid?.takeIf { it.isNotBlank() } ?: m.bssid,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${"%.2f".format(m.distanceMm / 1000f)} m",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            KeyValueRow("BSSID", m.bssid)
            KeyValueRow("Distance ± StdDev", "${m.distanceMm} mm ± ${m.stdDevMm} mm")
            KeyValueRow("RSSI", "${m.rssi} dBm")
            KeyValueRow("Frames (OK/Tried)", "${m.numSuccessfulMeasurements} / ${m.numAttemptedMeasurements}")
            KeyValueRow("Protocol", "802.11mc=${m.is80211mcMeasurement}, 802.11az=${m.is80211azNtb}")
            if (m.measurementFrequencyMhz != null || m.measurementBandwidth != null) {
                KeyValueRow(
                    "Channel",
                    "${m.measurementFrequencyMhz ?: 0} MHz (bw=${m.measurementBandwidth ?: 0})"
                )
            }
            if (m.is80211azNtb) {
                KeyValueRow(
                    "802.11az LTF (Init/Resp)",
                    "${m.initiatorTxLtfRepetitions ?: 0} / ${m.responderTxLtfRepetitions ?: 0}"
                )
                KeyValueRow(
                    "802.11az Streams (Tx/Rx)",
                    "${m.txSpatialStreams ?: 0} / ${m.rxSpatialStreams ?: 0}"
                )
                if (m.minTimeBetweenNtbMicros != null || m.maxTimeBetweenNtbMicros != null) {
                    KeyValueRow(
                        "NTB Interval (µs)",
                        "${m.minTimeBetweenNtbMicros ?: 0} – ${m.maxTimeBetweenNtbMicros ?: 0}"
                    )
                }
            }
            if (m.isRangingAuthenticated || m.isRangingFrameProtected || m.isSecureHeLtfEnabled || m.pasnComebackAfterMillis != null) {
                KeyValueRow(
                    "Secure Ranging",
                    "Auth=${m.isRangingAuthenticated}, Prot=${m.isRangingFrameProtected}, " +
                        "HE-LTF=${m.isSecureHeLtfEnabled} (v${m.secureHeLtfProtocolVersion ?: 0}), " +
                        "PASN=${m.pasnComebackAfterMillis ?: 0}ms/cookie=${m.hasPasnComebackCookie}"
                )
            }
            m.lciHex?.let { KeyValueRow("LCI Hex", it.take(32)) }
            m.lcrHex?.let { KeyValueRow("LCR Hex", it.take(32)) }
            m.responderLocationSummary?.let { loc ->
                KeyValueRow("Responder Location", loc)
            }
            m.responderLocationDetail?.let { detail ->
                KeyValueRow("Location Detail", detail)
            }
        }
    }
}
