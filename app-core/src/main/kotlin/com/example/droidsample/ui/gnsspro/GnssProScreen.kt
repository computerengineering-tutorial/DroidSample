package com.example.droidsample.ui.gnsspro

import android.Manifest
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.gnsspro.GnssCapabilitiesInspector
import com.example.droidsample.gnsspro.GnssRawMeasurementAnalyzer
import com.example.droidsample.gnsspro.GnssStreamState
import com.example.droidsample.gnsspro.NmeaStreamParser
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch

/**
 * Navigation tabs within the GNSS Pro screen.
 */
private enum class GnssProTab(val title: String, val icon: ImageVector) {
    /** GNSS hardware capabilities, supported signal types, and antenna calibration. */
    CAPABILITIES("Capabilities & Antenna", Icons.Default.SettingsInputAntenna),

    /** Live NMEA 0183 sentence streaming and checksum tester. */
    NMEA("NMEA Live Stream", Icons.Default.GraphicEq),

    /** Raw GNSS measurements, clock snapshots, navigation messages, and location fixes. */
    MEASUREMENTS("Raw Measurements & Fixes", Icons.Default.SatelliteAlt),

    /** Extended GnssCapabilities matrix and GnssMeasurement ADR/multipath/bias decoder. */
    EXTENDED_MATRIX("Capabilities Matrix", Icons.Default.Tune),
}

/**
 * Top-level Material 3 screen for GNSS Pro hardware inspection, NMEA streaming,
 * raw GNSS measurements, navigation messages, and location fixes.
 */
@Composable
fun GnssProScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
    val capabilitiesInspector = remember(appContext) { GnssCapabilitiesInspector(appContext) }
    val nmeaParser = remember(appContext) { NmeaStreamParser(appContext) }
    val rawAnalyzer = remember(appContext) { GnssRawMeasurementAnalyzer(appContext) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }

    val permissionState = rememberLabPermissionState(
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
    )
    val hasFineLocation = Manifest.permission.ACCESS_FINE_LOCATION !in permissionState.missingPermissions
    val hasCoarseLocation = Manifest.permission.ACCESS_COARSE_LOCATION !in permissionState.missingPermissions
    val requestLocationPermissions: () -> Unit = { permissionState.launchRequest() }

    DroidLabScaffold(
        title = "GNSS Pro",
        subtitle = "Capabilities, NMEA 0183 & Raw Measurements",
        onBack = onBack,
        modifier = modifier,
        tabs = GnssProTab.entries.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Location Permission Required",
                description = "NMEA streaming, raw GNSS measurements, and location fixes require fine/coarse location access.",
            )
        },
    ) {
        when (GnssProTab.entries[selectedTabIndex]) {
            GnssProTab.CAPABILITIES -> GnssCapabilitiesTab(
                inspector = capabilitiesInspector,
                modifier = Modifier.fillMaxSize(),
            )
            GnssProTab.NMEA -> NmeaStreamTab(
                parser = nmeaParser,
                hasFineLocationPermission = hasFineLocation,
                onRequestPermission = requestLocationPermissions,
                modifier = Modifier.fillMaxSize(),
            )
            GnssProTab.MEASUREMENTS -> GnssMeasurementsTab(
                analyzer = rawAnalyzer,
                hasFineLocationPermission = hasFineLocation,
                hasAnyLocationPermission = hasFineLocation || hasCoarseLocation,
                onRequestPermission = requestLocationPermissions,
                modifier = Modifier.fillMaxSize(),
            )
            GnssProTab.EXTENDED_MATRIX -> GnssProExtendedTab(
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Status badge reflecting the current [GnssStreamState] via [LabStatusBadge].
 */
@Composable
internal fun <T> GnssStreamStateBadge(
    state: GnssStreamState<T>,
    modifier: Modifier = Modifier,
) {
    val (label, tone) = when (state) {
        is GnssStreamState.Idle -> "Idle" to LabTone.NEUTRAL
        is GnssStreamState.Listening -> "Listening" to LabTone.INFO
        is GnssStreamState.Active -> "Active" to LabTone.SUCCESS
        is GnssStreamState.PermissionDenied -> "Permission Denied" to LabTone.ERROR
        is GnssStreamState.HardwareUnsupported -> "Hardware Unsupported" to LabTone.ERROR
        is GnssStreamState.Error -> "Error: ${state.message}" to LabTone.ERROR
    }
    LabStatusBadge(text = label, tone = tone, modifier = modifier)
}
