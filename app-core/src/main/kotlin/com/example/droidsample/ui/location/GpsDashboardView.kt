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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Displays the live GPS dashboard including mock-location alerts, coordinates, speed, and provider controls.
 */
@Composable
fun GpsDashboardView(
    locationManager: NativeLocationManager,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentLocation by locationManager.currentLocation.collectAsState()
    val isTracking by locationManager.isTracking.collectAsState()
    val activeProvider by locationManager.activeProvider.collectAsState()
    val providerStatuses by locationManager.providerStatuses.collectAsState()
    val lastFlushRequestCode by locationManager.lastFlushRequestCode.collectAsState()
    val isGlobalLocationEnabled by locationManager.isGlobalLocationEnabled.collectAsState()
    val isServiceRunning by LocationTrackerService.isServiceRunning.collectAsState()

    var showMph by remember { mutableStateOf(false) }
    var coordFormat by remember { mutableIntStateOf(Location.FORMAT_DEGREES) }
    var targetLatInput by remember { mutableStateOf("37.4220") }
    var targetLonInput by remember { mutableStateOf("-122.0841") }
    var radiusInput by remember { mutableStateOf("500") }
    var rawAuditSummary by remember { mutableStateOf<String?>(null) }
    var clockSnapshot by remember { mutableStateOf(locationManager.getSystemClockSnapshot()) }

    val mockEvaluation = remember(currentLocation) { MockLocationDetector.evaluateLocationData(currentLocation, context) }
    val mockSettingsEnabled = remember { MockLocationDetector.isMockSettingsEnabled(context) }
    val activeProviderProperties = remember(activeProvider) { locationManager.getProviderProperties(activeProvider) }
    val activeProviderStatus = providerStatuses[activeProvider]
    val bestProvider = remember(providerStatuses) { locationManager.getBestProvider() }

    LabScrollPage(modifier = modifier) {
        AnimatedVisibility(visible = mockEvaluation.isMock, enter = fadeIn(), exit = fadeOut()) {
            LabBanner(title = "Mock Location Detected", message = mockEvaluation.summary, tone = LabTone.ERROR, icon = Icons.Default.Warning)
        }

        LabSectionCard(
            title = "Location Provider Selection",
            subtitle = if (isGlobalLocationEnabled) "Device Location: Enabled" else "Device Location: Disabled",
            tone = if (isGlobalLocationEnabled) LabTone.SUCCESS else LabTone.ERROR,
            badge = { LabStatusBadge(if (isGlobalLocationEnabled) "GPS ON" else "OFF", tone = if (isGlobalLocationEnabled) LabTone.SUCCESS else LabTone.ERROR) },
            headerAction = {
                IconButton(onClick = { locationManager.refreshProviderStatuses() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Providers", modifier = Modifier.size(18.dp))
                }
            },
        ) {
            LabChipSelector(
                options = locationManager.getAvailableProviders(),
                selected = activeProvider,
                onSelect = { locationManager.setActiveProvider(it) },
                labelProvider = { provider ->
                    val hasProv = locationManager.hasProvider(provider)
                    val isEnabled = providerStatuses[provider]?.isEnabled ?: locationManager.isProviderEnabled(provider)
                    "$provider ${if (isEnabled && hasProv) "✓" else "✕"}"
                },
            )
            activeProviderProperties?.let { props -> ProviderPropertiesSummary(props = props, status = activeProviderStatus) }
            LabQuickActions(
                "Last Known" to {
                    val last = locationManager.getLastKnownLocation(provider = activeProvider)
                    val msg = if (last != null) "Last known (${last.provider}): ${String.format(Locale.US, "%.4f, %.4f", last.latitude, last.longitude)}" else "No last known fix for $activeProvider"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                (lastFlushRequestCode?.let { "Flush (Last: $it)" } ?: "Flush Batched") to {
                    val flushed = locationManager.requestFlush(provider = activeProvider, requestCode = 42)
                    Toast.makeText(context, if (flushed) "Flush requested (code 42)" else "Flush requires API 31+", Toast.LENGTH_SHORT).show()
                },
                "Force XTRA" to {
                    val sent = locationManager.sendExtraCommand(provider = activeProvider, command = "force_xtra_injection")
                    Toast.makeText(context, if (sent) "XTRA injection command sent" else "Extra command not supported", Toast.LENGTH_SHORT).show()
                },
                "Clear Aiding" to {
                    val sent = locationManager.sendExtraCommand(provider = activeProvider, command = "delete_aiding_data")
                    Toast.makeText(context, if (sent) "Aiding data cleared" else "Extra command not supported", Toast.LENGTH_SHORT).show()
                },
                style = LabActionStyle.OUTLINED,
            )
        }

        GeodeticPositionCard(currentLocation, coordFormat) { coordFormat = it }
        SpeedAndHeadingRow(currentLocation, showMph) { showMph = !showMph }

        LabInfoSection(
            "Altitude & Satellite Timing",
            "Altitude (WGS84)" to (currentLocation?.altitudeMeters?.let { String.format(Locale.US, "%.2f m", it) } ?: "--"),
            "Vertical Accuracy" to (currentLocation?.verticalAccuracyMeters?.let { String.format(Locale.US, "±%.1f m", it) } ?: "--"),
            "Elapsed Realtime" to (currentLocation?.elapsedRealtimeNanos?.let { "${it / 1_000_000_000L}s" } ?: "--"),
            "Fix Timestamp" to LabFormatters.formatTimestamp(currentLocation?.timeMillis ?: 0L),
            monospace = true,
        )

        LabCollapsibleSection(
            title = "SystemClock & Coordinate Tools",
            subtitle = "Best Provider: ${bestProvider ?: "None"}",
            initialExpanded = false,
        ) {
            LabKeyValueList(
                "Best Provider (Criteria)" to (bestProvider ?: "Unavailable"),
                "Elapsed Realtime (ms)" to "${clockSnapshot.elapsedRealtimeMs} ms",
                "Elapsed Realtime (ns)" to "${clockSnapshot.elapsedRealtimeNanos} ns",
                "GNSS Clock (API 29+)" to (clockSnapshot.gnssTimeClockMillis?.let { LabFormatters.formatTimestamp(it, withDate = true) } ?: "Unavailable"),
                "Network Clock (API 33+)" to (clockSnapshot.networkTimeClockMillis?.let { LabFormatters.formatTimestamp(it, withDate = true) } ?: "Unavailable"),
                "Formatted Lat" to locationManager.formatCoordinate(currentLocation?.latitude ?: 37.4220, coordFormat),
                "Formatted Lon" to locationManager.formatCoordinate(currentLocation?.longitude ?: -122.0841, coordFormat),
                monospace = true,
            )
            LabQuickActions(
                "Refresh Clocks" to { clockSnapshot = locationManager.getSystemClockSnapshot() },
                style = LabActionStyle.OUTLINED,
            )
        }

        AntiSpoofingDiagnosticsCard(mockEvaluation, mockSettingsEnabled, rawAuditSummary) {
            val rawLoc = Location(activeProvider).apply {
                latitude = currentLocation?.latitude ?: 37.4220
                longitude = currentLocation?.longitude ?: -122.0841
                accuracy = currentLocation?.horizontalAccuracyMeters ?: 5.0f
                speed = currentLocation?.speedMetersPerSecond ?: 0.0f
                time = System.currentTimeMillis()
            }
            val isMockFlag = MockLocationDetector.isLocationMock(rawLoc)
            val (suspAcc, suspSpd) = MockLocationDetector.hasSuspiciousTelemetry(rawLoc)
            val eval = MockLocationDetector.evaluateLocation(rawLoc, context)
            val mapped = locationManager.mapLocationToData(rawLoc)
            rawAuditSummary = "Audit [${mapped.provider}]: ${eval.summary} | isMock=$isMockFlag, suspAcc=$suspAcc, suspSpd=$suspSpd"
        }

        DistanceAndBearingCard(
            currentLocation = currentLocation,
            targetLatInput = targetLatInput,
            onTargetLatChange = { targetLatInput = it },
            targetLonInput = targetLonInput,
            onTargetLonChange = { targetLonInput = it },
            radiusInput = radiusInput,
            onRadiusChange = { radiusInput = it },
        )

        LabSectionCard(title = "Live Tracking & Background Service") {
            LabSwitchRow(
                title = "Continuous Background Tracking",
                subtitle = if (isServiceRunning) "Running in Foreground Service with notification" else "Idle (Foreground Service stopped)",
                checked = isServiceRunning,
                onCheckedChange = { start -> if (start) LocationTrackerService.start(context) else LocationTrackerService.stop(context) },
            )
            LabActionRow(
                listOf(
                    LabAction("Single Fix", icon = Icons.Default.Refresh, style = LabActionStyle.OUTLINED, onClick = {
                        locationManager.requestCurrentLocation { loc ->
                            Toast.makeText(context, if (loc != null) "Current location acquired!" else "Failed to get single fix.", Toast.LENGTH_SHORT).show()
                        }
                    }),
                    LabAction(
                        label = if (isTracking) "Stop Live" else "Start Live",
                        icon = if (isTracking) Icons.Default.Stop else Icons.Default.PlayArrow,
                        style = if (isTracking) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                        onClick = { if (isTracking) locationManager.stopLocationUpdates() else locationManager.startLocationUpdates() },
                    ),
                ),
            )
        }
    }
}

/**
 * Displays formatted geodetic coordinates, accuracy status, format selector, and copy action.
 */
@Composable
private fun GeodeticPositionCard(currentLocation: LocationData?, coordFormat: Int, onCoordFormatChange: (Int) -> Unit) {
    val context = LocalContext.current
    val accuracy = currentLocation?.horizontalAccuracyMeters
    val (accuracyTone, accuracyLabel) = when {
        accuracy == null -> LabTone.NEUTRAL to "No Fix"
        accuracy <= 5.0f -> LabTone.SUCCESS to "High (±${String.format(Locale.US, "%.1f", accuracy)}m)"
        accuracy <= 20.0f -> LabTone.WARNING to "Med (±${String.format(Locale.US, "%.1f", accuracy)}m)"
        else -> LabTone.ERROR to "Low (±${String.format(Locale.US, "%.1f", accuracy)}m)"
    }
    val formatLabels = remember { mapOf(Location.FORMAT_DEGREES to "DEC", Location.FORMAT_MINUTES to "DDM", Location.FORMAT_SECONDS to "DMS") }
    val formattedLat = currentLocation?.let { loc ->
        if (coordFormat == Location.FORMAT_DEGREES) String.format(Locale.US, "%.6f°", loc.latitude)
        else DistanceCalculator.formatCoordinate(loc.latitude, coordFormat) ?: String.format(Locale.US, "%.6f°", loc.latitude)
    } ?: "--"
    val formattedLon = currentLocation?.let { loc ->
        if (coordFormat == Location.FORMAT_DEGREES) String.format(Locale.US, "%.6f°", loc.longitude)
        else DistanceCalculator.formatCoordinate(loc.longitude, coordFormat) ?: String.format(Locale.US, "%.6f°", loc.longitude)
    } ?: "--"
    val dmsPair = currentLocation?.let { DistanceCalculator.formatLatLonDms(it.latitude, it.longitude) }

    LabSectionCard(
        title = "Geodetic Position",
        icon = Icons.Default.GpsFixed,
        badge = { LabStatusBadge(accuracyLabel, tone = accuracyTone) },
        headerAction = {
            IconButton(
                onClick = {
                    val loc = currentLocation
                    if (loc != null) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Coordinates", "${loc.latitude}, ${loc.longitude}"))
                        Toast.makeText(context, "Coordinates copied to clipboard", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = currentLocation != null,
                modifier = Modifier.size(32.dp),
            ) { Icon(Icons.Default.ContentCopy, contentDescription = "Copy Coordinates", modifier = Modifier.size(18.dp)) }
        },
    ) {
        LabChipSelector(
            options = listOf(Location.FORMAT_DEGREES, Location.FORMAT_MINUTES, Location.FORMAT_SECONDS),
            selected = coordFormat,
            onSelect = onCoordFormatChange,
            labelProvider = { formatLabels[it] ?: "DEC" },
        )
        LabKeyValueList(
            items = listOfNotNull("Latitude" to formattedLat, "Longitude" to formattedLon, dmsPair?.let { "DMS" to it }),
            monospace = true,
            copyable = true,
        )
    }
}

/**
 * Displays side-by-side speedometer and rotating compass heading cards.
 */
@Composable
private fun SpeedAndHeadingRow(currentLocation: LocationData?, showMph: Boolean, onToggleUnit: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(DroidSpacing.cardCorner),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(DroidSpacing.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(if (showMph) "MPH" else "KM/H", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                val speedValue = if (showMph) currentLocation?.speedMph?.let { String.format(Locale.US, "%.1f", it) } ?: "0.0"
                else currentLocation?.speedKmh?.let { String.format(Locale.US, "%.1f", it) } ?: "0.0"
                Text(speedValue, fontSize = 34.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                Text(
                    text = currentLocation?.speedAccuracyMps?.let { "±${String.format(Locale.US, "%.1f", it * 3.6f)} km/h" } ?: "Accuracy N/A",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onToggleUnit, contentPadding = ButtonDefaults.TextButtonContentPadding, modifier = Modifier.height(32.dp)) {
                    Text(if (showMph) "Switch to km/h" else "Switch to mph", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(DroidSpacing.cardCorner),
        ) {
            val bearing = currentLocation?.bearingDegrees ?: 0f
            val cardinal = DistanceCalculator.bearingToCardinal(bearing.toDouble())
            Column(modifier = Modifier.fillMaxWidth().padding(DroidSpacing.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("HEADING", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
                    CompassDial()
                    Icon(Icons.Default.Navigation, contentDescription = "Heading", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(32.dp).rotate(bearing))
                }
                Text("${String.format(Locale.US, "%.0f", bearing)}° $cardinal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text(
                    text = currentLocation?.bearingAccuracyDegrees?.let { "±${String.format(Locale.US, "%.0f", it)}°" } ?: "Bearing N/A",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Displays [ProviderPropertiesInfo] capabilities and [ProviderStatus] last-known fix summary.
 */
@Composable
private fun ProviderPropertiesSummary(props: ProviderPropertiesInfo, status: ProviderStatus?) {
    val accuracyLabel = when (props.accuracy) { 1 -> "Fine"; 2 -> "Coarse"; else -> "Level ${props.accuracy}" }
    val powerLabel = when (props.powerUsage) { 1 -> "Low"; 2 -> "Medium"; 3 -> "High"; else -> "Level ${props.powerUsage}" }
    val features = buildList {
        if (props.supportsAltitude) add("Alt"); if (props.supportsSpeed) add("Speed"); if (props.supportsBearing) add("Bearing")
        if (props.requiresSatellite) add("Sat"); if (props.requiresNetwork) add("Net"); if (props.requiresCell) add("Cell")
        if (props.hasMonetaryCost) add("Cost")
    }.joinToString(", ").ifEmpty { "Basic" }

    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(DroidSpacing.tileCorner), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(DroidSpacing.sm)) {
            LabKeyValueList(
                items = listOfNotNull(
                    "Properties (${props.provider})" to "Acc=$accuracyLabel • Pwr=$powerLabel",
                    "Capabilities" to features,
                    status?.lastKnownLocation?.let { last -> "Cached Fix" to String.format(Locale.US, "%.5f, %.5f", last.latitude, last.longitude) },
                ),
                monospace = true,
            )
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
    onRunAudit: () -> Unit,
) {
    LabCollapsibleSection(
        title = "Anti-Spoofing Diagnostics",
        subtitle = "${mockEvaluation.summary} (${String.format(Locale.US, "%.0f%%", mockEvaluation.confidenceScore * 100f)})",
        icon = Icons.Default.Security,
        initialExpanded = false,
        badge = { LabStatusBadge(if (mockEvaluation.isMock) "MOCK" else "GENUINE", tone = if (mockEvaluation.isMock) LabTone.ERROR else LabTone.SUCCESS) },
    ) {
        LabBooleanList(
            "Mock Flag" to mockEvaluation.hasMockFlag,
            "Mock Settings Active" to mockEvaluation.mockSettingsActive,
            "Mock Settings Enabled" to mockSettingsEnabled,
            "Suspicious Accuracy" to mockEvaluation.hasSuspiciousAccuracy,
            "Suspicious Speed" to mockEvaluation.hasSuspiciousSpeed,
            trueLabel = "Detected",
            falseLabel = "Clear",
        )
        rawAuditSummary?.let { summary -> LabCodeBlock(text = summary, title = "Raw Location Audit") }
        LabQuickActions("Audit Location" to onRunAudit, style = LabActionStyle.OUTLINED)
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
    onRadiusChange: (String) -> Unit,
) {
    LabCollapsibleSection(title = "Distance & Bearing Calculator", subtitle = "Great-circle distance and target radius check", initialExpanded = false) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabTextField(targetLatInput, onTargetLatChange, "Target Lat", modifier = Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
            LabTextField(targetLonInput, onTargetLonChange, "Target Lon", modifier = Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
            LabTextField(radiusInput, onRadiusChange, "Radius (m)", modifier = Modifier.weight(0.8f), keyboardType = KeyboardType.Number)
        }
        val tLat = targetLatInput.toDoubleOrNull()
        val tLon = targetLonInput.toDoubleOrNull()
        val radius = radiusInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 500.0
        val validTarget = tLat != null && tLon != null && DistanceCalculator.isValidCoordinate(tLat, tLon)

        if (currentLocation != null && validTarget) {
            val initialBrg = DistanceCalculator.initialBearing(currentLocation.latitude, currentLocation.longitude, tLat, tLon)
            val withinRadius = DistanceCalculator.isWithinRadius(tLat, tLon, currentLocation.latitude, currentLocation.longitude, radius)
            val originLoc = Location("current").apply { latitude = currentLocation.latitude; longitude = currentLocation.longitude }
            val destLoc = Location("target").apply { latitude = tLat; longitude = tLon }
            val (distMeters, androidBearing) = DistanceCalculator.distanceAndBearing(originLoc, destLoc)
            val cardinal = DistanceCalculator.bearingToCardinal(initialBrg)

            LabKeyValueList(
                "Distance" to String.format(Locale.US, "%.1f m", distMeters),
                "Initial Bearing" to "${String.format(Locale.US, "%.1f°", initialBrg)} ($cardinal)",
                "Android Bearing" to String.format(Locale.US, "%.1f°", androidBearing),
                monospace = true,
            )
            LabStatusBadge(if (withinRadius) "Within ${radius.toInt()}m radius" else "Outside ${radius.toInt()}m radius", tone = if (withinRadius) LabTone.SUCCESS else LabTone.NEUTRAL)
        } else {
            Text(
                text = if (!validTarget) "Enter valid target coordinates (-90..90, -180..180)." else "Waiting for current GPS fix...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Draws a circular compass dial with a north indicator tick.
 */
@Composable
private fun CompassDial() {
    val ringColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val northColor = MaterialTheme.colorScheme.error
    Canvas(modifier = Modifier.size(56.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2 - 2.dp.toPx()
        drawCircle(color = ringColor, radius = radius, center = center, style = Stroke(width = 2.dp.toPx()))
        drawLine(color = northColor, start = Offset(center.x, center.y - radius), end = Offset(center.x, center.y - radius + 6.dp.toPx()), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    }
}
