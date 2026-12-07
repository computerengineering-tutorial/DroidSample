package com.example.droidsample.ui.location

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.location.DistanceCalculator
import com.example.droidsample.location.GeofenceEvent
import com.example.droidsample.location.GeofenceItem
import com.example.droidsample.location.GeofenceManager
import com.example.droidsample.location.GeofenceTransition
import com.example.droidsample.location.NativeLocationManager
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Displays proximity-alert geofence creation controls, active geofences, and transition events.
 */
@Composable
fun GeofencingView(
    geofenceManager: GeofenceManager,
    locationManager: NativeLocationManager,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val geofences by geofenceManager.geofences.collectAsState()
    val events by geofenceManager.events.collectAsState()
    val currentLocation by locationManager.currentLocation.collectAsState()

    var fenceName by remember { mutableStateOf("") }
    var latInput by remember { mutableStateOf("") }
    var lonInput by remember { mutableStateOf("") }
    var radiusInput by remember { mutableStateOf("100") }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Native Proximity Alert Geofencing",
                subtitle = "Powered by LocationManager.addProximityAlert() with real-time distance countdown.",
                icon = Icons.Default.NearMe,
                metrics = listOf(
                    LabMetric("Active Fences", "${geofences.size}", Icons.Default.LocationOn, LabTone.PRIMARY),
                    LabMetric("Transitions", "${events.size}", Icons.Default.History, LabTone.INFO),
                ),
            )
        }
        item {
            LabSectionCard(title = "Create New Proximity Alert", icon = Icons.Default.Add) {
                LabTextField(fenceName, { fenceName = it }, "Geofence Name", placeholder = "e.g. Office HQ or Home")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTextField(latInput, { latInput = it }, "Latitude", modifier = Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                    LabTextField(lonInput, { lonInput = it }, "Longitude", modifier = Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                }
                LabTextField(radiusInput, { radiusInput = it }, "Radius (meters)", keyboardType = KeyboardType.Number)
                LabActionRow(
                    listOf(
                        LabAction("Use Current Fix", icon = Icons.Default.MyLocation, style = LabActionStyle.OUTLINED, onClick = {
                            val loc = currentLocation
                            if (loc != null) {
                                latInput = String.format(Locale.US, "%.6f", loc.latitude)
                                lonInput = String.format(Locale.US, "%.6f", loc.longitude)
                            } else Toast.makeText(context, "No location fix available", Toast.LENGTH_SHORT).show()
                        }),
                        LabAction("Add Fence", icon = Icons.Default.Add, onClick = {
                            val lat = latInput.toDoubleOrNull()
                            val lon = lonInput.toDoubleOrNull()
                            val radius = radiusInput.toFloatOrNull()
                            if (fenceName.isNotBlank() && lat != null && lon != null &&
                                DistanceCalculator.isValidCoordinate(lat, lon) && radius != null && radius > 0f
                            ) {
                                val created = geofenceManager.addGeofence(name = fenceName, latitude = lat, longitude = lon, radiusMeters = radius)
                                if (created != null) { Toast.makeText(context, "Geofence registered!", Toast.LENGTH_SHORT).show(); fenceName = "" }
                                else Toast.makeText(context, "Failed to register geofence", Toast.LENGTH_SHORT).show()
                            } else Toast.makeText(context, "Fill in all valid parameters", Toast.LENGTH_SHORT).show()
                        }),
                    ),
                )
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Active Fences", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    LabStatusBadge("${geofences.size}", tone = LabTone.NEUTRAL)
                }
                if (geofences.isNotEmpty()) {
                    OutlinedButton(onClick = { geofenceManager.clearAllGeofences() }, modifier = Modifier.height(32.dp)) {
                        Text("Clear All", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (geofences.isEmpty()) {
            item { LabEmptyState(Icons.Default.LocationOn, "No Active Geofences", "Set up a proximity alert above to monitor distance and transitions.") }
        } else {
            items(geofences, key = { it.id }) { fence ->
                ActiveGeofenceCard(
                    fence = fence,
                    geofenceManager = geofenceManager,
                    currentLat = currentLocation?.latitude,
                    currentLon = currentLocation?.longitude,
                    onRemove = { geofenceManager.removeGeofence(fence.id); Unit },
                    onSimulateEnter = { geofenceManager.simulateTrigger(fence.id, true) },
                    onSimulateExit = { geofenceManager.simulateTrigger(fence.id, false) },
                )
            }
        }
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Transition Events History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                LabStatusBadge("${events.size}", tone = LabTone.NEUTRAL)
            }
        }
        if (events.isEmpty()) {
            item { LabEmptyState(Icons.Default.History, "No Transitions Recorded", "Trigger or simulate an ENTER / EXIT transition to inspect event logs.") }
        } else {
            items(events, key = { it.id }) { event -> GeofenceEventCard(event = event) }
        }
    }
}

/**
 * Displays an active geofence card with live distance status, deletion, and enter/exit simulation actions.
 */
@Composable
private fun ActiveGeofenceCard(
    fence: GeofenceItem,
    geofenceManager: GeofenceManager,
    currentLat: Double?,
    currentLon: Double?,
    onRemove: () -> Unit,
    onSimulateEnter: () -> Unit,
    onSimulateExit: () -> Unit,
) {
    val distanceMeters = remember(currentLat, currentLon, fence) {
        if (currentLat != null && currentLon != null) geofenceManager.calculateDistance(currentLat, currentLon, fence).toDouble() else null
    }
    val isInside = remember(currentLat, currentLon, fence) {
        if (currentLat != null && currentLon != null) geofenceManager.isInsideGeofence(currentLat, currentLon, fence) else false
    }
    val distanceText = when {
        distanceMeters == null -> "Waiting for GPS..."
        distanceMeters >= 1000.0 -> String.format(Locale.US, "%.2f km", distanceMeters / 1000.0)
        else -> String.format(Locale.US, "%.0f m", distanceMeters)
    }

    LabSectionCard(
        title = fence.name,
        subtitle = "Center: ${String.format(Locale.US, "%.5f", fence.latitude)}, ${String.format(Locale.US, "%.5f", fence.longitude)} | ${fence.radiusMeters.toInt()}m",
        icon = Icons.Default.LocationOn,
        tone = if (isInside) LabTone.SUCCESS else LabTone.PRIMARY,
        badge = { LabStatusBadge(if (isInside) "INSIDE RADIUS" else "OUTSIDE", tone = if (isInside) LabTone.SUCCESS else LabTone.NEUTRAL) },
        headerAction = {
            IconButton(onClick = onRemove) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error) }
        },
    ) {
        LabKeyValueRow("Distance", distanceText, monospace = true, tone = if (isInside) LabTone.SUCCESS else null)
        LabKeyValueRow("Created", LabFormatters.formatTimestamp(fence.createdAtMillis), monospace = true)
        LabKeyValueRow(
            "Expires",
            if (fence.expirationMillis > 0L) LabFormatters.formatTimestamp(fence.expirationMillis) else "Never",
            monospace = true,
        )
        LabQuickActions("Simulate ENTER" to onSimulateEnter, "Simulate EXIT" to onSimulateExit, style = LabActionStyle.OUTLINED)
    }
}

/**
 * Displays a single geofence enter or exit transition event row with timestamp.
 */
@Composable
private fun GeofenceEventCard(event: GeofenceEvent) {
    val isEnter = event.transition == GeofenceTransition.ENTER
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DroidSpacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabStatusBadge(if (isEnter) "ENTER" else "EXIT", tone = if (isEnter) LabTone.SUCCESS else LabTone.ERROR)
                    Text(event.geofenceName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = "ID: ${event.geofenceId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Text(
                text = LabFormatters.formatTimestamp(event.timestampMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
