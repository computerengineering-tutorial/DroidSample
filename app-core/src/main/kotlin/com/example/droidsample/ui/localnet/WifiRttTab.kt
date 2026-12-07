package com.example.droidsample.ui.localnet

import android.Manifest
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.MaterialTheme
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
import com.example.droidsample.localnet.RttAccessPoint
import com.example.droidsample.localnet.RttMeasurement
import com.example.droidsample.localnet.WifiRttRangingManager
import com.example.droidsample.localnet.WifiRttSecurityMode
import com.example.droidsample.localnet.WifiRttState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch

/** Wi-Fi RTT (IEEE 802.11mc) tab gated for Android 9.0 (API 28) and higher. */
@Composable
internal fun WifiRttTab(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        Box(modifier.fillMaxSize().padding(DroidSpacing.lg), contentAlignment = Alignment.Center) {
            LabBanner(
                title = "Wi-Fi RTT Requires Android 9.0+ (API 28+)",
                message = "Current device is API ${Build.VERSION.SDK_INT}; IEEE 802.11mc RTT ranging was introduced in API 28.",
                tone = LabTone.WARNING,
            )
        }
        return
    }
    WifiRttTabApi28(modifier = modifier)
}

/** Wi-Fi RTT access point discovery and ranging UI for API 28+. */
@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun WifiRttTabApi28(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { WifiRttRangingManager(context) }

    DisposableEffect(manager) { onDispose { manager.close() } }

    val isSupported by manager.isSupported.collectAsState()
    val rttState by manager.rttState.collectAsState()
    val accessPoints by manager.rttCapableAccessPoints.collectAsState()
    val measurements by manager.measurements.collectAsState()
    val configDiagnostics by manager.configDiagnostics.collectAsState()

    val requiredPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.NEARBY_WIFI_DEVICES else Manifest.permission.ACCESS_FINE_LOCATION
    }
    var hasPermission by remember { mutableStateOf(manager.hasRequiredPermission()) }
    val permissionState = rememberLabPermissionState(listOf(requiredPermission)) {
        hasPermission = it.values.all { g -> g } || manager.hasRequiredPermission()
    }

    var actionFeedback by remember { mutableStateOf<String?>(null) }
    var selectedSecurityMode by remember { mutableStateOf(WifiRttSecurityMode.OPEN) }
    var enable80211azSecure by remember { mutableStateOf(false) }
    val defaultBurstSize = remember(manager) { manager.getDefaultBurstSize() }

    val (stateTitle, stateMsg, stateTone) = when (val state = rttState) {
        WifiRttState.Unsupported -> Triple("Wi-Fi RTT Unsupported", "Hardware feature android.hardware.wifi.rtt not present", LabTone.WARNING)
        WifiRttState.Unavailable -> Triple("Wi-Fi RTT Unavailable", "Enable Wi-Fi and Location services to use 802.11mc", LabTone.WARNING)
        WifiRttState.Idle -> Triple("Wi-Fi RTT Ready", "Scan for 802.11mc responders and start ranging", LabTone.NEUTRAL)
        WifiRttState.Ranging -> Triple("Ranging in Progress...", "Measuring round-trip time to nearby APs", LabTone.PRIMARY)
        is WifiRttState.Results -> Triple("Ranging Complete", "${state.measurements.size} responder measurement(s) received", LabTone.SUCCESS)
        is WifiRttState.Error -> Triple("RTT Error (${state.statusCode ?: "ERR"})", state.message, LabTone.ERROR)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Wi-Fi RTT Overview",
                icon = Icons.Default.Radar,
                columns = 3,
                metrics = listOf(
                    LabMetric("RTT APs", "${accessPoints.size}", tone = if (accessPoints.isNotEmpty()) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Results", "${measurements.size}", tone = if (measurements.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Burst", "$defaultBurstSize", tone = LabTone.PRIMARY),
                ),
            )
        }

        item { LabBanner(message = stateMsg, title = stateTitle, tone = stateTone) }

        if (!hasPermission) {
            item {
                LabPermissionBanner(
                    state = permissionState,
                    title = "Wi-Fi RTT Permission Required",
                    description = "Grant ${requiredPermission.substringAfterLast('.')} to scan and range 802.11mc responders.",
                )
            }
        }

        item {
            LabSectionCard(
                title = "802.11mc / 802.11az Controls",
                subtitle = "Default Burst: $defaultBurstSize",
                icon = Icons.Default.Radar,
            ) {
                Text("Security Mode (API 36+)", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(WifiRttSecurityMode.entries, selectedSecurityMode, { selectedSecurityMode = it }, { it.name })
                LabSwitchRow("802.11az NTB + PASN Secure Ranging (API 36+)", enable80211azSecure, { enable80211azSecure = it })
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Scan 802.11mc APs",
                            icon = Icons.Default.WifiFind,
                            style = LabActionStyle.TONAL,
                            onClick = {
                                actionFeedback = manager.scanRttCapableAccessPoints().fold(
                                    onSuccess = { "Found ${it.size} 802.11mc responder(s) in scan cache" },
                                    onFailure = { it.message ?: "Scan failed" },
                                )
                            },
                        ),
                        LabAction(
                            label = "Start Ranging",
                            icon = Icons.Default.Radar,
                            enabled = isSupported && rttState !is WifiRttState.Ranging,
                            onClick = {
                                scope.launch {
                                    actionFeedback = manager.startRanging(burstSize = defaultBurstSize, securityMode = selectedSecurityMode, enable80211azSecure = enable80211azSecure).fold(
                                        onSuccess = { "Ranging succeeded (${it.size} measurements)" },
                                        onFailure = { it.message ?: "Ranging failed" },
                                    )
                                }
                            },
                        ),
                    ),
                )
                LabQuickActions(
                    "RTT Characteristics" to {
                        actionFeedback = manager.readRttCharacteristics().fold(onSuccess = { it }, onFailure = { it.message ?: "Read characteristics failed" })
                    },
                    "Diag Result (API 35+)" to {
                        actionFeedback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                            manager.buildDiagnosticRangingResult("02:00:00:00:00:01").fold(
                                onSuccess = { m -> "Diag RangingResult: ${m.bssid} dist=${m.distanceMm}mm (802.11az=${m.is80211azNtb})" },
                                onFailure = { it.message ?: "Diag RangingResult failed" },
                            )
                        } else {
                            "Diagnostic RangingResult.Builder requires API 35+"
                        }
                    },
                    "Inspect RangingRequest" to {
                        actionFeedback = manager.buildCustomRangingRequestDiagnostics().fold(onSuccess = { it }, onFailure = { it.message ?: "Custom RangingRequest failed" })
                    },
                )
            }
        }

        actionFeedback?.let { feedback -> item { LabBanner(message = feedback, tone = LabTone.INFO) } }

        configDiagnostics?.let { diag ->
            item {
                LabCollapsibleSection("Responder / PASN Diagnostics", initialExpanded = true) {
                    LabCodeBlock(text = diag)
                }
            }
        }

        if (accessPoints.isEmpty()) {
            item { LabEmptyState(Icons.Default.WifiFind, "No 802.11mc Access Points", "Tap 'Scan 802.11mc APs' to check scan cache.") }
        } else {
            items(accessPoints, key = { it.bssid }) { ap -> RttAccessPointCard(ap) }
        }

        if (measurements.isEmpty()) {
            item { LabEmptyState(Icons.Default.Radar, "No Ranging Measurements", "Tap 'Start Ranging' when 802.11mc APs are in range.") }
        } else {
            items(measurements, key = { "${it.bssid}_${it.timestampMillis}" }) { m -> RttMeasurementCard(m) }
        }
    }
}

/** Card displaying an RTT-capable [RttAccessPoint] with its SSID, RSSI, BSSID, and frequency. */
@Composable
private fun RttAccessPointCard(ap: RttAccessPoint) {
    val rows = buildList {
        add("BSSID" to ap.bssid)
        add("Frequency" to "${ap.frequencyMhz} MHz (width ${ap.channelWidth})")
        ap.scanDetails?.let { add("Scan Details" to it) }
    }
    LabSectionCard(
        title = ap.ssid.ifBlank { "<Hidden SSID>" },
        badge = { LabStatusBadge("${ap.rssi} dBm", tone = LabTone.PRIMARY) },
    ) {
        LabKeyValueList(items = rows, monospace = true)
    }
}

/** Card displaying a Wi-Fi [RttMeasurement] distance result. */
@Composable
private fun RttMeasurementCard(m: RttMeasurement) {
    val rows = buildList {
        add("BSSID" to m.bssid)
        add("Distance ± StdDev" to "${m.distanceMm} mm ± ${m.stdDevMm} mm")
        add("RSSI" to "${m.rssi} dBm")
        add("Frames (OK/Tried)" to "${m.numSuccessfulMeasurements} / ${m.numAttemptedMeasurements}")
        add("Protocol" to "802.11mc=${m.is80211mcMeasurement}, 802.11az=${m.is80211azNtb}")
        if (m.measurementFrequencyMhz != null || m.measurementBandwidth != null) {
            add("Channel" to "${m.measurementFrequencyMhz ?: 0} MHz (bw=${m.measurementBandwidth ?: 0})")
        }
        if (m.is80211azNtb) {
            add("802.11az LTF (Init/Resp)" to "${m.initiatorTxLtfRepetitions ?: 0} / ${m.responderTxLtfRepetitions ?: 0}")
            add("802.11az Streams (Tx/Rx)" to "${m.txSpatialStreams ?: 0} / ${m.rxSpatialStreams ?: 0}")
            if (m.minTimeBetweenNtbMicros != null || m.maxTimeBetweenNtbMicros != null) {
                add("NTB Interval (µs)" to "${m.minTimeBetweenNtbMicros ?: 0} – ${m.maxTimeBetweenNtbMicros ?: 0}")
            }
        }
        if (m.isRangingAuthenticated || m.isRangingFrameProtected || m.isSecureHeLtfEnabled || m.pasnComebackAfterMillis != null) {
            add(
                "Secure Ranging" to "Auth=${m.isRangingAuthenticated}, Prot=${m.isRangingFrameProtected}, " +
                    "HE-LTF=${m.isSecureHeLtfEnabled} (v${m.secureHeLtfProtocolVersion ?: 0}), " +
                    "PASN=${m.pasnComebackAfterMillis ?: 0}ms/cookie=${m.hasPasnComebackCookie}",
            )
        }
        m.lciHex?.let { add("LCI Hex" to it.take(32)) }
        m.lcrHex?.let { add("LCR Hex" to it.take(32)) }
        m.responderLocationSummary?.let { add("Responder Location" to it) }
        m.responderLocationDetail?.let { add("Location Detail" to it) }
    }
    LabSectionCard(
        title = m.ssid?.takeIf { it.isNotBlank() } ?: m.bssid,
        tone = LabTone.SUCCESS,
        badge = { LabStatusBadge("${"%.2f".format(m.distanceMm / 1000f)} m", tone = LabTone.SUCCESS) },
    ) {
        LabKeyValueList(items = rows, monospace = true)
    }
}
