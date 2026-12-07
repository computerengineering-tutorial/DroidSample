package com.example.droidsample.ui.location

import android.Manifest
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.location.GeocodingHelper
import com.example.droidsample.location.GeofenceManager
import com.example.droidsample.location.GnssStatusManager
import com.example.droidsample.location.GnssTelemetryMonitor
import com.example.droidsample.location.NativeLocationManager
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.rememberLabPermissionState

/**
 * Main location feature screen hosting runtime permission handling and tabs for GPS,
 * GNSS satellites, forward/reverse geocoding, and proximity-alert geofencing.
 */
@Composable
fun LocationScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locationManager = remember { NativeLocationManager(context) }
    val gnssStatusManager = remember { GnssStatusManager(context) }
    val gnssTelemetryMonitor = remember { GnssTelemetryMonitor(context) }
    val geocodingHelper = remember { GeocodingHelper(context) }
    val geofenceManager = remember { GeofenceManager(context) }

    val permissions = remember {
        listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }
    val permissionState = rememberLabPermissionState(permissions = permissions) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            locationManager.startLocationUpdates()
            gnssStatusManager.registerCallback()
        }
    }

    LaunchedEffect(Unit) {
        if (permissionState.missingPermissions.size < permissions.size) {
            locationManager.startLocationUpdates()
        }
    }

    DisposableEffect(Unit) {
        locationManager.registerProviderChangeReceiver()
        onDispose {
            locationManager.stopLocationUpdates()
            locationManager.unregisterProviderChangeReceiver()
            gnssStatusManager.unregisterCallback()
            gnssTelemetryMonitor.stopAll()
            geofenceManager.cleanup()
        }
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = remember {
        listOf(
            LabTab("GPS", Icons.Default.GpsFixed),
            LabTab("GNSS", Icons.Default.SatelliteAlt),
            LabTab("Geocode", Icons.Default.Map),
            LabTab("Fencing", Icons.Default.NearMe),
        )
    }

    DroidLabScaffold(
        title = "Location & GNSS",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Location Permissions Required",
                description = "Access to ACCESS_FINE_LOCATION and ACCESS_COARSE_LOCATION is needed to track GNSS satellites, speedometer telemetry, and geofencing proximity alerts.",
            )
        },
    ) {
        when (selectedTabIndex) {
            0 -> GpsDashboardView(locationManager = locationManager)
            1 -> GnssSatellitesView(
                gnssStatusManager = gnssStatusManager,
                gnssTelemetryMonitor = gnssTelemetryMonitor,
            )
            2 -> GeocodingView(
                geocodingHelper = geocodingHelper,
                locationManager = locationManager,
            )
            3 -> GeofencingView(
                geofenceManager = geofenceManager,
                locationManager = locationManager,
            )
        }
    }
}
