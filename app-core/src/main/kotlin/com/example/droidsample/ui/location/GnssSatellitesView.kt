package com.example.droidsample.ui.location

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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

/**
 * Displays live GNSS engine status, hardware capabilities, raw telemetry streams,
 * constellation summaries, and tracked satellite details.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GnssSatellitesView(
    gnssStatusManager: GnssStatusManager,
    gnssTelemetryMonitor: GnssTelemetryMonitor,
    modifier: Modifier = Modifier
) {
    val state by gnssStatusManager.gnssState.collectAsState()
    val telemetryState: GnssTelemetryState by gnssTelemetryMonitor.telemetryState.collectAsState()
    var hardwareInfo by remember { mutableStateOf<GnssHardwareInfo>(gnssStatusManager.getGnssHardwareInfo()) }

    var measurementsActive by remember { mutableStateOf(false) }
    var navigationActive by remember { mutableStateOf(false) }
    var nmeaActive by remember { mutableStateOf(false) }
    var antennaActive by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        gnssStatusManager.registerCallback()
        onDispose {
            gnssStatusManager.unregisterCallback()
            gnssTelemetryMonitor.stopAll()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Status & Overview Card
        item {
            GnssOverviewHeader(
                state = state,
                onStart = { gnssStatusManager.registerCallback() },
                onStop = { gnssStatusManager.unregisterCallback() }
            )
        }

        // Hardware Info & Capabilities Card
        item {
            GnssHardwareInfoCard(
                hardwareInfo = hardwareInfo,
                onRefresh = { hardwareInfo = gnssStatusManager.getGnssHardwareInfo() }
            )
        }

        // Raw Telemetry Monitor Card
        item {
            GnssTelemetryMonitorCard(
                telemetryState = telemetryState,
                measurementsActive = measurementsActive,
                navigationActive = navigationActive,
                nmeaActive = nmeaActive,
                antennaActive = antennaActive,
                onToggleMeasurements = {
                    if (measurementsActive) {
                        gnssTelemetryMonitor.stopMeasurements()
                        measurementsActive = false
                    } else {
                        measurementsActive = gnssTelemetryMonitor.startMeasurements()
                    }
                },
                onToggleNavigation = {
                    if (navigationActive) {
                        gnssTelemetryMonitor.stopNavigationMessages()
                        navigationActive = false
                    } else {
                        navigationActive = gnssTelemetryMonitor.startNavigationMessages()
                    }
                },
                onToggleNmea = {
                    if (nmeaActive) {
                        gnssTelemetryMonitor.stopNmeaUpdates()
                        nmeaActive = false
                    } else {
                        nmeaActive = gnssTelemetryMonitor.startNmeaUpdates()
                    }
                },
                onToggleAntenna = {
                    if (antennaActive) {
                        gnssTelemetryMonitor.stopAntennaInfoUpdates()
                        antennaActive = false
                    } else {
                        antennaActive = gnssTelemetryMonitor.startAntennaInfoUpdates()
                    }
                },
                onStopAll = {
                    gnssTelemetryMonitor.stopAll()
                    measurementsActive = false
                    navigationActive = false
                    nmeaActive = false
                    antennaActive = false
                }
            )
        }

        // Constellation Summary FlowRow
        item {
            ConstellationSummaryCard(state = state)
        }

        // Satellites List Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tracked Satellites (${state.satellites.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Used in Fix: ${state.totalUsedInFix}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (state.satellites.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.SatelliteAlt,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (state.isGnssActive) "Searching for GNSS satellites..." else "GNSS Callback Stopped",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        } else {
            items(state.satellites, key = { "${it.constellationType}-${it.svid}" }) { sat ->
                SatelliteCard(satellite = sat)
            }
        }
    }
}

/**
 * Displays the GNSS engine active status, start/stop toggle, and key satellite metrics.
 */
@Composable
private fun GnssOverviewHeader(
    state: GnssState,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (state.isGnssActive) Color(0xFF2E7D32) else Color.Gray)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.isGnssActive) "GNSS Engine Active" else "GNSS Engine Idle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = { if (state.isGnssActive) onStop() else onStart() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isGnssActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        if (state.isGnssActive) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (state.isGnssActive) "Stop" else "Start")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricPill(
                    label = "IN VIEW",
                    value = "${state.totalInView}"
                )
                MetricPill(
                    label = "USED IN FIX",
                    value = "${state.totalUsedInFix}"
                )
                MetricPill(
                    label = "AVG C/N0",
                    value = if (state.averageCn0 > 0) String.format("%.1f dB-Hz", state.averageCn0) else "--"
                )
                MetricPill(
                    label = "TTFF",
                    value = state.timeToFirstFixMillis?.let { "${it / 1000.0}s" } ?: "--"
                )
            }
        }
    }
}

/**
 * Renders a centered label and monospace value metric column.
 */
@Composable
private fun MetricPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Displays a flow grid summarizing used vs. total satellites per GNSS constellation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConstellationSummaryCard(state: GnssState) {
    if (state.constellationCounts.isEmpty()) return

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Constellation Breakdown",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.constellationCounts.forEach { (name, total) ->
                    val used = state.constellationUsedCounts[name] ?: 0
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$used / $total",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (satellite.usedInFix) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // SVID badge
                    Surface(
                        color = getConstellationColor(satellite.constellationName),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${satellite.constellationName} #${satellite.svid}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (satellite.usedInFix) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Used in Fix",
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // C/N0 value
                Text(
                    text = String.format("%.1f dB-Hz", satellite.cn0DbHz),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = getCn0Color(satellite.cn0DbHz)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // C/N0 visual strength bar (normalized 0 to 50 dB-Hz)
            val normalizedProgress = (satellite.cn0DbHz / 50f).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { normalizedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = getCn0Color(satellite.cn0DbHz),
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Angles & Metadata
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "El: ${String.format("%.0f°", satellite.elevationDegrees)}  Az: ${String.format("%.0f°", satellite.azimuthDegrees)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (satellite.hasEphemeris) {
                        MetaTag("EPH")
                    }
                    if (satellite.hasAlmanac) {
                        MetaTag("ALM")
                    }
                    satellite.carrierFrequencyMhz?.let { freq ->
                        MetaTag(String.format("%.1f MHz", freq))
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
    Surface(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

/**
 * Displays GNSS receiver hardware metadata and capability flags from [GnssHardwareInfo].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GnssHardwareInfoCard(
    hardwareInfo: GnssHardwareInfo,
    onRefresh: () -> Unit
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "GNSS Hardware & Capabilities",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Hardware Info", modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Model: ${hardwareInfo.hardwareModelName ?: "Unknown"}  •  Year: ${hardwareInfo.yearOfHardware ?: "N/A"}  •  Antennas: ${hardwareInfo.antennaCount}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CapabilityBadge("Measurements", hardwareInfo.hasMeasurements)
                CapabilityBadge("Nav Messages", hardwareInfo.hasNavigationMessages)
                CapabilityBadge("Antenna Info", hardwareInfo.hasAntennaInfo)
                CapabilityBadge("Blocklist", hardwareInfo.hasSatelliteBlocklist)
                CapabilityBadge("Geofencing", hardwareInfo.hasGeofencing)
                CapabilityBadge("Single-Shot Fix", hardwareInfo.hasSingleShotFix)
                CapabilityBadge("Scheduling", hardwareInfo.hasScheduling)
            }
        }
    }
}

/**
 * Renders a compact capability chip indicating whether a GNSS feature is supported.
 */
@Composable
private fun CapabilityBadge(label: String, supported: Boolean) {
    val bgColor = if (supported) Color(0xFF2E7D32).copy(alpha = 0.14f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.10f)
    val textColor = if (supported) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = "${if (supported) "✓" else "✕"} $label",
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

/**
 * Displays controls and live state for raw GNSS telemetry streams via [GnssTelemetryMonitor].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GnssTelemetryMonitorCard(
    telemetryState: GnssTelemetryState,
    measurementsActive: Boolean,
    navigationActive: Boolean,
    nmeaActive: Boolean,
    antennaActive: Boolean,
    onToggleMeasurements: () -> Unit,
    onToggleNavigation: () -> Unit,
    onToggleNmea: () -> Unit,
    onToggleAntenna: () -> Unit,
    onStopAll: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Sensors,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Raw GNSS Telemetry Monitor",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (measurementsActive || navigationActive || nmeaActive || antennaActive) {
                    OutlinedButton(
                        onClick = onStopAll,
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("Stop All", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = measurementsActive,
                    onClick = onToggleMeasurements,
                    label = { Text("Measurements", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = navigationActive,
                    onClick = onToggleNavigation,
                    label = { Text("Nav Msgs", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = nmeaActive,
                    onClick = onToggleNmea,
                    label = { Text("NMEA", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = antennaActive,
                    onClick = onToggleAntenna,
                    label = { Text("Antenna", style = MaterialTheme.typography.labelSmall) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Measurements: ${telemetryState.measurementCount} (Status: ${telemetryState.measurementsStatus ?: "--"}, Clock: ${telemetryState.lastMeasurementTimestampNanos ?: "--"})",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Nav Msg Type: ${telemetryState.lastNavigationMessageType ?: "--"} (Status: ${telemetryState.navigationStatus ?: "--"})  •  Antennas: ${telemetryState.antennaInfoCount}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "NMEA (${telemetryState.lastNmeaTimestampMillis ?: "--"}): ${telemetryState.lastNmeaSentence?.trim() ?: "--"}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2
                )
            }
        }
    }
}

/**
 * Returns a status color representing GNSS carrier-to-noise density (C/N0) signal strength.
 */
private fun getCn0Color(cn0: Float): Color {
    return when {
        cn0 >= 35f -> Color(0xFF2E7D32) // Strong green
        cn0 >= 25f -> Color(0xFFF57F17) // Moderate amber
        else -> Color(0xFFC62828)       // Weak red
    }
}

/**
 * Returns the badge color associated with the given GNSS constellation name.
 */
private fun getConstellationColor(name: String): Color {
    return when (name) {
        "GPS" -> Color(0xFF1565C0)
        "GLONASS" -> Color(0xFFC2185B)
        "Galileo" -> Color(0xFF00796B)
        "BeiDou" -> Color(0xFF7B1FA2)
        "QZSS" -> Color(0xFFE65100)
        "SBAS" -> Color(0xFF455A64)
        else -> Color(0xFF424242)
    }
}
