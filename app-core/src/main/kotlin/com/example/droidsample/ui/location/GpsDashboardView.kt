package com.example.droidsample.ui.location

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.location.Location
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.location.DistanceCalculator
import com.example.droidsample.location.LocationData
import com.example.droidsample.location.LocationTrackerService
import com.example.droidsample.location.MockEvaluationResult
import com.example.droidsample.location.MockLocationDetector
import com.example.droidsample.location.NativeLocationManager
import com.example.droidsample.location.ProviderPropertiesInfo
import com.example.droidsample.location.ProviderStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Displays the live GPS dashboard including mock-location alerts, coordinates, speed, and provider controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GpsDashboardView(
    locationManager: NativeLocationManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentLocation by locationManager.currentLocation.collectAsState()
    val isTracking by locationManager.isTracking.collectAsState()
    val activeProvider by locationManager.activeProvider.collectAsState()
    val providerStatuses: Map<String, ProviderStatus> by locationManager.providerStatuses.collectAsState()
    val lastFlushRequestCode by locationManager.lastFlushRequestCode.collectAsState()
    val isGlobalLocationEnabled by locationManager.isGlobalLocationEnabled.collectAsState()
    val isServiceRunning by LocationTrackerService.isServiceRunning.collectAsState()

    var showMph by remember { mutableStateOf(false) }
    var coordFormat by remember { mutableStateOf(Location.FORMAT_DEGREES) }
    var targetLatInput by remember { mutableStateOf("37.4220") }
    var targetLonInput by remember { mutableStateOf("-122.0841") }
    var radiusInput by remember { mutableStateOf("500") }
    var rawAuditSummary by remember { mutableStateOf<String?>(null) }

    val mockEvaluation: MockEvaluationResult = remember(currentLocation) {
        MockLocationDetector.evaluateLocationData(currentLocation, context)
    }
    val mockSettingsEnabled = remember { MockLocationDetector.isMockSettingsEnabled(context) }
    val activeProviderProperties: ProviderPropertiesInfo? = remember(activeProvider) {
        locationManager.getProviderProperties(activeProvider)
    }
    val activeProviderStatus: ProviderStatus? = providerStatuses[activeProvider]

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Mock Location Warning Banner
        AnimatedVisibility(
            visible = mockEvaluation.isMock,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Mock Alert",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Mock Location Detected",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = mockEvaluation.summary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        // Provider Selector Chips & Hardware Properties
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Location Provider Selection",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isGlobalLocationEnabled) "Device Location: Enabled" else "Device Location: Disabled",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isGlobalLocationEnabled) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                        )
                    }
                    IconButton(
                        onClick = { locationManager.refreshProviderStatuses() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Providers", modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    locationManager.getAvailableProviders().forEach { provider ->
                        val hasProv = locationManager.hasProvider(provider)
                        val isEnabled = providerStatuses[provider]?.isEnabled ?: locationManager.isProviderEnabled(provider)
                        val isSelected = activeProvider == provider

                        FilterChip(
                            selected = isSelected,
                            onClick = { locationManager.setActiveProvider(provider) },
                            label = {
                                Text(
                                    text = "$provider ${if (isEnabled && hasProv) "✓" else "✕"}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        )
                    }
                }

                activeProviderProperties?.let { props ->
                    Spacer(modifier = Modifier.height(8.dp))
                    ProviderPropertiesSummary(props = props, status = activeProviderStatus)
                }

                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val last = locationManager.getLastKnownLocation(activeProvider)
                            val msg = if (last != null) {
                                "Last known (${last.provider}): ${String.format(Locale.US, "%.4f, %.4f", last.latitude, last.longitude)}"
                            } else {
                                "No last known fix for $activeProvider"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Last Known", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            val flushed = locationManager.requestFlush(activeProvider, requestCode = 42)
                            val msg = if (flushed) "Flush requested (code 42)" else "Flush requires API 31+"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = lastFlushRequestCode?.let { "Flush (Last: $it)" } ?: "Flush Batched",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val sent = locationManager.sendExtraCommand(activeProvider, "force_xtra_injection")
                            Toast.makeText(
                                context,
                                if (sent) "XTRA injection command sent" else "Extra command not supported",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Force XTRA", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            val sent = locationManager.sendExtraCommand(activeProvider, "delete_aiding_data")
                            Toast.makeText(
                                context,
                                if (sent) "Aiding data cleared" else "Extra command not supported",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Clear Aiding", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Main Coordinates Card
        OutlinedCard(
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
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Geodetic Position",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Accuracy Pill
                    val accuracy = currentLocation?.horizontalAccuracyMeters
                    val (accuracyColor, accuracyLabel) = when {
                        accuracy == null -> Pair(Color.Gray, "No Fix")
                        accuracy <= 5.0f -> Pair(Color(0xFF2E7D32), "High (±${String.format("%.1f", accuracy)}m)")
                        accuracy <= 20.0f -> Pair(Color(0xFFF57F17), "Med (±${String.format("%.1f", accuracy)}m)")
                        else -> Pair(Color(0xFFC62828), "Low (±${String.format("%.1f", accuracy)}m)")
                    }

                    Surface(
                        color = accuracyColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = accuracyLabel,
                            color = accuracyColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Coordinate Format Toggle (DEC / DDM / DMS)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = coordFormat == Location.FORMAT_DEGREES,
                        onClick = { coordFormat = Location.FORMAT_DEGREES },
                        label = { Text("DEC", style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = coordFormat == Location.FORMAT_MINUTES,
                        onClick = { coordFormat = Location.FORMAT_MINUTES },
                        label = { Text("DDM", style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = coordFormat == Location.FORMAT_SECONDS,
                        onClick = { coordFormat = Location.FORMAT_SECONDS },
                        label = { Text("DMS", style = MaterialTheme.typography.labelSmall) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                val formattedLat = currentLocation?.let { loc ->
                    if (coordFormat == Location.FORMAT_DEGREES) {
                        String.format(Locale.US, "%.6f°", loc.latitude)
                    } else {
                        DistanceCalculator.formatCoordinate(loc.latitude, coordFormat)
                            ?: String.format(Locale.US, "%.6f°", loc.latitude)
                    }
                } ?: "--"

                val formattedLon = currentLocation?.let { loc ->
                    if (coordFormat == Location.FORMAT_DEGREES) {
                        String.format(Locale.US, "%.6f°", loc.longitude)
                    } else {
                        DistanceCalculator.formatCoordinate(loc.longitude, coordFormat)
                            ?: String.format(Locale.US, "%.6f°", loc.longitude)
                    }
                } ?: "--"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CoordinateValueDisplay(
                        label = "LATITUDE",
                        value = formattedLat
                    )
                    CoordinateValueDisplay(
                        label = "LONGITUDE",
                        value = formattedLon
                    )
                }

                currentLocation?.let { loc ->
                    DistanceCalculator.formatLatLonDms(loc.latitude, loc.longitude)?.let { dmsPair ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "DMS: $dmsPair",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = {
                            currentLocation?.let {
                                val text = "${it.latitude}, ${it.longitude}"
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Coordinates", text))
                                Toast.makeText(context, "Coordinates copied to clipboard", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = currentLocation != null
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Coordinates")
                    }
                }
            }
        }

        // Speed & Heading Gauges Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Speedometer Card
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (showMph) "MPH" else "KM/H",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val speedValue = if (showMph) {
                        currentLocation?.speedMph?.let { String.format("%.1f", it) } ?: "0.0"
                    } else {
                        currentLocation?.speedKmh?.let { String.format("%.1f", it) } ?: "0.0"
                    }

                    Text(
                        text = speedValue,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val speedAcc = currentLocation?.speedAccuracyMps
                    Text(
                        text = if (speedAcc != null) "±${String.format("%.1f", speedAcc * 3.6f)} km/h" else "Accuracy N/A",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { showMph = !showMph },
                        contentPadding = ButtonDefaults.TextButtonContentPadding,
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(if (showMph) "Switch to km/h" else "Switch to mph", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Compass / Bearing Card
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val bearing = currentLocation?.bearingDegrees ?: 0f
                    val cardinal = DistanceCalculator.bearingToCardinal(bearing.toDouble())

                    Text(
                        text = "HEADING",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(56.dp)
                    ) {
                        CompassDial()
                        Icon(
                            imageVector = Icons.Default.Navigation,
                            contentDescription = "Heading",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .size(32.dp)
                                .rotate(bearing)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${String.format("%.0f", bearing)}° $cardinal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    val bearingAcc = currentLocation?.bearingAccuracyDegrees
                    Text(
                        text = if (bearingAcc != null) "±${String.format("%.0f", bearingAcc)}°" else "Bearing N/A",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        // Altitude & Timing Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Altitude & Satellite Timing",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Altitude (WGS84)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        Text(
                            text = currentLocation?.altitudeMeters?.let { String.format("%.2f m", it) } ?: "--",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        currentLocation?.verticalAccuracyMeters?.let {
                            Text("Vert Acc: ±${String.format("%.1f", it)}m", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("Elapsed Realtime", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        Text(
                            text = currentLocation?.elapsedRealtimeNanos?.let { "${it / 1_000_000_000L}s" } ?: "--",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val timestamp = currentLocation?.timeMillis ?: 0L
                        if (timestamp > 0) {
                            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
                            Text("Time: $timeStr", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Anti-Spoofing & Raw Location Audit Card
        AntiSpoofingDiagnosticsCard(
            mockEvaluation = mockEvaluation,
            mockSettingsEnabled = mockSettingsEnabled,
            rawAuditSummary = rawAuditSummary,
            onRunAudit = {
                val rawLoc = Location(activeProvider).apply {
                    latitude = currentLocation?.latitude ?: 37.4220
                    longitude = currentLocation?.longitude ?: -122.0841
                    accuracy = currentLocation?.horizontalAccuracyMeters ?: 5.0f
                    speed = currentLocation?.speedMetersPerSecond ?: 0.0f
                    time = System.currentTimeMillis()
                }
                val isMockFlag = MockLocationDetector.isLocationMock(rawLoc)
                val (suspAcc, suspSpd) = MockLocationDetector.hasSuspiciousTelemetry(rawLoc)
                val eval: MockEvaluationResult = MockLocationDetector.evaluateLocation(rawLoc, context)
                val mapped: LocationData = locationManager.mapLocationToData(rawLoc)
                rawAuditSummary = "Audit [${mapped.provider}]: ${eval.summary} | isMock=$isMockFlag, suspAcc=$suspAcc, suspSpd=$suspSpd"
            }
        )

        // Distance & Bearing Calculator Card
        DistanceAndBearingCard(
            currentLocation = currentLocation,
            targetLatInput = targetLatInput,
            onTargetLatChange = { targetLatInput = it },
            targetLonInput = targetLonInput,
            onTargetLonChange = { targetLonInput = it },
            radiusInput = radiusInput,
            onRadiusChange = { radiusInput = it }
        )

        // Foreground Service Background Tracking Switch
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Continuous Background Tracking",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isServiceRunning) "Running in Foreground Service with notification" else "Idle (Foreground Service stopped)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = { start ->
                        if (start) {
                            LocationTrackerService.start(context)
                        } else {
                            LocationTrackerService.stop(context)
                        }
                    }
                )
            }
        }

        // Action Buttons: Single Fix & Continuous Tracking Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = {
                    locationManager.requestCurrentLocation { loc ->
                        if (loc != null) {
                            Toast.makeText(context, "Current location acquired!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Failed to get single fix.", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Single Fix")
            }

            Button(
                onClick = {
                    if (isTracking) {
                        locationManager.stopLocationUpdates()
                    } else {
                        locationManager.startLocationUpdates()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isTracking) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    if (isTracking) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isTracking) "Stop Live" else "Start Live")
            }
        }
    }
}

/**
 * Displays [ProviderPropertiesInfo] capabilities and [ProviderStatus] last-known fix summary.
 */
@Composable
private fun ProviderPropertiesSummary(
    props: ProviderPropertiesInfo,
    status: ProviderStatus?
) {
    val accuracyLabel = when (props.accuracy) {
        1 -> "Fine"
        2 -> "Coarse"
        else -> "Level ${props.accuracy}"
    }
    val powerLabel = when (props.powerUsage) {
        1 -> "Low"
        2 -> "Medium"
        3 -> "High"
        else -> "Level ${props.powerUsage}"
    }
    val features = buildList {
        if (props.supportsAltitude) add("Alt")
        if (props.supportsSpeed) add("Speed")
        if (props.supportsBearing) add("Bearing")
        if (props.requiresSatellite) add("Sat")
        if (props.requiresNetwork) add("Net")
        if (props.requiresCell) add("Cell")
        if (props.hasMonetaryCost) add("Cost")
    }.joinToString(", ").ifEmpty { "Basic" }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Properties (${props.provider}): Accuracy=$accuracyLabel • Power=$powerLabel",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Capabilities: $features",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            status?.lastKnownLocation?.let { last ->
                Text(
                    text = "Cached Fix: ${String.format(Locale.US, "%.5f, %.5f", last.latitude, last.longitude)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Displays [MockEvaluationResult] anti-spoofing diagnostics and runs a raw Android [Location] audit.
 */
@Composable
private fun AntiSpoofingDiagnosticsCard(
    mockEvaluation: MockEvaluationResult,
    mockSettingsEnabled: Boolean,
    rawAuditSummary: String?,
    onRunAudit: () -> Unit
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = if (mockEvaluation.isMock) MaterialTheme.colorScheme.error else Color(0xFF2E7D32),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Anti-Spoofing Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onRunAudit,
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Audit Location", style = MaterialTheme.typography.labelSmall)
                }
            }

            Text(
                text = "${mockEvaluation.summary} (Confidence: ${String.format(Locale.US, "%.0f%%", mockEvaluation.confidenceScore * 100f)})",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "Flags: mockFlag=${mockEvaluation.hasMockFlag}, settings=$mockSettingsEnabled, suspAcc=${mockEvaluation.hasSuspiciousAccuracy}, suspSpd=${mockEvaluation.hasSuspiciousSpeed}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                fontFamily = FontFamily.Monospace
            )
            rawAuditSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

/**
 * Computes great-circle distance, initial bearing, [DistanceCalculator.distanceAndBearing],
 * and [DistanceCalculator.isWithinRadius] from the current fix to target coordinates.
 */
@Composable
private fun DistanceAndBearingCard(
    currentLocation: LocationData?,
    targetLatInput: String,
    onTargetLatChange: (String) -> Unit,
    targetLonInput: String,
    onTargetLonChange: (String) -> Unit,
    radiusInput: String,
    onRadiusChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Distance & Bearing Calculator",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = targetLatInput,
                    onValueChange = onTargetLatChange,
                    label = { Text("Target Lat") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = targetLonInput,
                    onValueChange = onTargetLonChange,
                    label = { Text("Target Lon") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = radiusInput,
                    onValueChange = onRadiusChange,
                    label = { Text("Radius (m)") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
            }

            val tLat = targetLatInput.toDoubleOrNull()
            val tLon = targetLonInput.toDoubleOrNull()
            val radius = radiusInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 500.0
            val validTarget = tLat != null && tLon != null && DistanceCalculator.isValidCoordinate(tLat, tLon)

            if (currentLocation != null && validTarget && tLat != null && tLon != null) {
                val initialBrg = DistanceCalculator.initialBearing(
                    currentLocation.latitude,
                    currentLocation.longitude,
                    tLat,
                    tLon
                )
                val withinRadius = DistanceCalculator.isWithinRadius(
                    tLat,
                    tLon,
                    currentLocation.latitude,
                    currentLocation.longitude,
                    radius
                )
                val originLoc = Location("current").apply {
                    latitude = currentLocation.latitude
                    longitude = currentLocation.longitude
                }
                val destLoc = Location("target").apply {
                    latitude = tLat
                    longitude = tLon
                }
                val (distMeters, androidBearing) = DistanceCalculator.distanceAndBearing(originLoc, destLoc)
                val cardinal = DistanceCalculator.bearingToCardinal(initialBrg)

                Text(
                    text = "Distance: ${String.format(Locale.US, "%.1f m", distMeters)}  •  Initial Bearing: ${String.format(Locale.US, "%.1f°", initialBrg)} ($cardinal)  •  Android Bearing: ${String.format(Locale.US, "%.1f°", androidBearing)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = if (withinRadius) "Within ${radius.toInt()}m radius" else "Outside ${radius.toInt()}m radius",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (withinRadius) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline
                )
            } else {
                Text(
                    text = if (!validTarget) "Enter valid target coordinates (-90..90, -180..180)." else "Waiting for current GPS fix...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

/**
 * Renders a labeled coordinate value in monospace typography.
 */
@Composable
private fun CoordinateValueDisplay(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Draws a circular compass dial with a north indicator tick.
 */
@Composable
private fun CompassDial() {
    Canvas(modifier = Modifier.size(56.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2 - 2.dp.toPx()

        drawCircle(
            color = Color.LightGray.copy(alpha = 0.3f),
            radius = radius,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )

        // North tick
        drawLine(
            color = Color.Red,
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y - radius + 6.dp.toPx()),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}
