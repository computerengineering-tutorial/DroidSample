package com.example.droidsample.ui.location

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.location.GnssHardwareInfo
import com.example.droidsample.location.GnssState
import com.example.droidsample.location.GnssStatusManager
import com.example.droidsample.location.GnssTelemetryMonitor
import com.example.droidsample.location.GnssTelemetryState
import com.example.droidsample.location.SatelliteInfo
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Displays live GNSS engine status, hardware capabilities, raw telemetry streams,
 * constellation summaries, and tracked satellite details.
 */
@Composable
fun GnssSatellitesView(
    gnssStatusManager: GnssStatusManager,
    gnssTelemetryMonitor: GnssTelemetryMonitor,
    modifier: Modifier = Modifier,
) {
    val state by gnssStatusManager.gnssState.collectAsState()
    val telemetryState by gnssTelemetryMonitor.telemetryState.collectAsState()
    var hardwareInfo by remember { mutableStateOf(gnssStatusManager.getGnssHardwareInfo()) }

    DisposableEffect(Unit) {
        gnssStatusManager.registerCallback()
        onDispose {
            gnssStatusManager.unregisterCallback()
            gnssTelemetryMonitor.stopAll()
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            GnssOverviewHeader(
                state = state,
                onStart = { gnssStatusManager.registerCallback(); Unit },
                onStop = { gnssStatusManager.unregisterCallback() },
            )
        }
        item {
            GnssHardwareInfoCard(
                hardwareInfo = hardwareInfo,
                onRefresh = { hardwareInfo = gnssStatusManager.getGnssHardwareInfo() },
            )
        }
        item {
            GnssTelemetryMonitorCard(
                telemetryMonitor = gnssTelemetryMonitor,
                telemetryState = telemetryState,
            )
        }
        if (state.constellationCounts.isNotEmpty()) {
            item { ConstellationSummaryCard(state = state) }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tracked Satellites", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    LabStatusBadge("${state.satellites.size}", tone = LabTone.NEUTRAL)
                }
                LabStatusBadge("Used in Fix: ${state.totalUsedInFix}", tone = LabTone.PRIMARY)
            }
        }
        if (state.satellites.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.SatelliteAlt,
                    title = if (state.isGnssActive) "Searching for GNSS Satellites..." else "GNSS Callback Stopped",
                    subtitle = if (state.isGnssActive) "Move near a window or outdoors for stronger sky visibility." else "Tap Start above to resume tracking satellite constellations.",
                )
            }
        } else {
            items(state.satellites, key = { "${it.constellationType}-${it.svid}" }) { sat -> SatelliteCard(satellite = sat) }
        }
    }
}

/**
 * Displays the GNSS engine active status, start/stop toggle, and key satellite metrics.
 */
@Composable
private fun GnssOverviewHeader(state: GnssState, onStart: () -> Unit, onStop: () -> Unit) {
    LabMetricCard(
        title = if (state.isGnssActive) "GNSS Engine Active" else "GNSS Engine Idle",
        icon = Icons.Default.SatelliteAlt,
        badge = { LabStatusBadge(if (state.isGnssActive) "LIVE" else "IDLE", tone = if (state.isGnssActive) LabTone.SUCCESS else LabTone.NEUTRAL) },
        headerAction = {
            Button(
                onClick = { if (state.isGnssActive) onStop() else onStart() },
                colors = ButtonDefaults.buttonColors(containerColor = if (state.isGnssActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
            ) {
                Icon(if (state.isGnssActive) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (state.isGnssActive) "Stop" else "Start")
            }
        },
        metrics = listOf(
            LabMetric("IN VIEW", "${state.totalInView}", tone = LabTone.INFO),
            LabMetric("USED IN FIX", "${state.totalUsedInFix}", tone = LabTone.SUCCESS),
            LabMetric("AVG C/N0", if (state.averageCn0 > 0) String.format(Locale.US, "%.1f dB-Hz", state.averageCn0) else "--", tone = LabTone.PRIMARY),
            LabMetric("TTFF", state.timeToFirstFixMillis?.let { "${it / 1000.0}s" } ?: "--", tone = LabTone.NEUTRAL),
        ),
        columns = 2,
    )
}

/**
 * Displays a flow grid summarizing used vs. total satellites per GNSS constellation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConstellationSummaryCard(state: GnssState) {
    LabSectionCard(title = "Constellation Breakdown") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            state.constellationCounts.forEach { (name, total) ->
                val used = state.constellationUsedCounts[name] ?: 0
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(DroidSpacing.badgeCorner)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Text("$used / $total", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/**
 * Displays signal strength, constellation badge, and metadata for a single tracked satellite.
 */
@Composable
private fun SatelliteCard(satellite: SatelliteInfo) {
    val cn0Color = getCn0Color(satellite.cn0DbHz)
    val badgeColor = getConstellationColor(satellite.constellationName)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (satellite.usedInFix) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
    ) {
        Column(modifier = Modifier.padding(DroidSpacing.md), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = badgeColor, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "${satellite.constellationName} #${satellite.svid}",
                            color = MaterialTheme.colorScheme.surface,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (satellite.usedInFix) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Used in Fix", tint = MaterialTheme.droidColors.success, modifier = Modifier.size(16.dp))
                    }
                }
                Text(String.format(Locale.US, "%.1f dB-Hz", satellite.cn0DbHz), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = cn0Color)
            }
            LinearProgressIndicator(
                progress = { (satellite.cn0DbHz / 50f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = cn0Color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("El: ${String.format(Locale.US, "%.0f°", satellite.elevationDegrees)}  Az: ${String.format(Locale.US, "%.0f°", satellite.azimuthDegrees)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (satellite.hasEphemeris) MetaTag("EPH")
                    if (satellite.hasAlmanac) MetaTag("ALM")
                    if (satellite.hasCarrierFrequency) {
                        val freqHz = satellite.carrierFrequencyHz
                        val mhz = satellite.carrierFrequencyMhz
                        MetaTag(
                            if (mhz != null && freqHz != null) {
                                String.format(Locale.US, "%.1f MHz (%.0f Hz)", mhz, freqHz)
                            } else {
                                "CF"
                            },
                        )
                    }
                    if (satellite.hasBasebandCn0) {
                        val bb = satellite.basebandCn0DbHz
                        MetaTag(bb?.let { String.format(Locale.US, "BB %.1f dB-Hz", it) } ?: "BB C/N0")
                    }
                }
            }
        }
    }
}

/**
 * Renders a compact badge tag for satellite metadata such as carrier frequency.
 */
@Composable
private fun MetaTag(text: String) {
    Surface(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), shape = RoundedCornerShape(4.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
    }
}

/**
 * Displays GNSS receiver hardware metadata and capability flags from [GnssHardwareInfo].
 */
@Composable
private fun GnssHardwareInfoCard(hardwareInfo: GnssHardwareInfo, onRefresh: () -> Unit) {
    LabCollapsibleSection(
        title = "GNSS Hardware & Capabilities",
        subtitle = hardwareInfo.hardwareModelName ?: "Unknown Model",
        icon = Icons.Default.Memory,
        initialExpanded = false,
        badge = {
            IconButton(onClick = onRefresh, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Hardware Info", modifier = Modifier.size(16.dp))
            }
        },
    ) {
        LabKeyValueList(
            "Model" to (hardwareInfo.hardwareModelName ?: "Unknown"),
            "Hardware Year" to (hardwareInfo.yearOfHardware?.toString() ?: "N/A"),
            "Antennas" to "${hardwareInfo.antennaCount}",
        )
        LabBooleanList(
            "Measurements" to hardwareInfo.hasMeasurements,
            "Nav Messages" to hardwareInfo.hasNavigationMessages,
            "Antenna Info" to hardwareInfo.hasAntennaInfo,
            "Blocklist" to hardwareInfo.hasSatelliteBlocklist,
            "Geofencing" to hardwareInfo.hasGeofencing,
            "Single-Shot Fix" to hardwareInfo.hasSingleShotFix,
            "Scheduling" to hardwareInfo.hasScheduling,
        )
    }
}

/**
 * Displays controls and live state for raw GNSS telemetry streams via [GnssTelemetryMonitor].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GnssTelemetryMonitorCard(
    telemetryMonitor: GnssTelemetryMonitor,
    telemetryState: GnssTelemetryState,
) {
    var measurementsActive by remember { mutableStateOf(false) }
    var navigationActive by remember { mutableStateOf(false) }
    var nmeaActive by remember { mutableStateOf(false) }
    var antennaActive by remember { mutableStateOf(false) }
    val anyActive = measurementsActive || navigationActive || nmeaActive || antennaActive

    val streams = listOf(
        Triple("Measurements", measurementsActive) {
            measurementsActive = if (measurementsActive) { telemetryMonitor.stopMeasurements(); false } else telemetryMonitor.startMeasurements()
        },
        Triple("Nav Msgs", navigationActive) {
            navigationActive = if (navigationActive) { telemetryMonitor.stopNavigationMessages(); false } else telemetryMonitor.startNavigationMessages()
        },
        Triple("NMEA", nmeaActive) {
            nmeaActive = if (nmeaActive) { telemetryMonitor.stopNmeaUpdates(); false } else telemetryMonitor.startNmeaUpdates()
        },
        Triple("Antenna", antennaActive) {
            antennaActive = if (antennaActive) { telemetryMonitor.stopAntennaInfoUpdates(); false } else telemetryMonitor.startAntennaInfoUpdates()
        },
    )

    LabCollapsibleSection(
        title = "Raw GNSS Telemetry Monitor",
        subtitle = if (anyActive) "Streaming active raw callbacks" else "Measurements, Nav Messages, NMEA & Antenna",
        icon = Icons.Default.Sensors,
        initialExpanded = false,
        badge = { LabStatusBadge(if (anyActive) "ON" else "OFF", tone = if (anyActive) LabTone.SUCCESS else LabTone.NEUTRAL) },
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            FlowRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                streams.forEach { (label, selected, onClick) ->
                    FilterChip(selected = selected, onClick = onClick, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                }
            }
            if (anyActive) {
                OutlinedButton(
                    onClick = {
                        telemetryMonitor.stopAll()
                        measurementsActive = false; navigationActive = false; nmeaActive = false; antennaActive = false
                    },
                    modifier = Modifier.height(30.dp),
                ) { Text("Stop All", style = MaterialTheme.typography.labelSmall) }
            }
        }
        LabKeyValueList(
            "Measurements" to "${telemetryState.measurementCount} (Status: ${telemetryState.measurementsStatus ?: "--"})",
            "Last Clock (ns)" to "${telemetryState.lastMeasurementTimestampNanos ?: "--"}",
            "Nav Msg Type" to "${telemetryState.lastNavigationMessageType ?: "--"} (Status: ${telemetryState.navigationStatus ?: "--"})",
            "Antenna Count" to "${telemetryState.antennaInfoCount}",
            "NMEA (${telemetryState.lastNmeaTimestampMillis ?: "--"})" to (telemetryState.lastNmeaSentence?.trim() ?: "--"),
            monospace = true,
        )
    }
}

/**
 * Returns a theme-aware status color representing GNSS carrier-to-noise density (C/N0) signal strength.
 */
@Composable
private fun getCn0Color(cn0: Float): Color = when {
    cn0 >= 35f -> MaterialTheme.droidColors.success
    cn0 >= 25f -> MaterialTheme.droidColors.warning
    else -> MaterialTheme.colorScheme.error
}

/**
 * Returns the theme-aware badge color associated with the given GNSS constellation name.
 */
@Composable
private fun getConstellationColor(name: String): Color {
    val palette = MaterialTheme.droidColors.chartPalette
    return when (name) {
        "GPS" -> palette.getOrElse(0) { MaterialTheme.colorScheme.primary }
        "GLONASS" -> palette.getOrElse(5) { MaterialTheme.colorScheme.error }
        "Galileo" -> palette.getOrElse(4) { MaterialTheme.colorScheme.tertiary }
        "BeiDou" -> palette.getOrElse(3) { MaterialTheme.colorScheme.secondary }
        "QZSS" -> palette.getOrElse(2) { MaterialTheme.droidColors.warning }
        "SBAS" -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
