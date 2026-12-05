package com.example.droidsample.ui.gnsspro

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.droidsample.gnsspro.GnssCapabilitiesInspector
import com.example.droidsample.gnsspro.GnssRawMeasurementAnalyzer
import com.example.droidsample.gnsspro.GnssStreamState
import com.example.droidsample.gnsspro.NmeaStreamParser

/**
 * Navigation tabs within the GNSS Pro screen.
 */
private enum class GnssProTab(val title: String) {
    CAPABILITIES("Capabilities & Antenna"),
    NMEA("NMEA Live Stream"),
    MEASUREMENTS("Raw Measurements & Fixes"),
    EXTENDED_MATRIX("Capabilities Matrix")
}

/**
 * Top-level Material 3 screen for GNSS Pro hardware inspection, NMEA streaming,
 * raw GNSS measurements, navigation messages, and location fixes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GnssProScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }

    val capabilitiesInspector = remember(appContext) { GnssCapabilitiesInspector(appContext) }
    val nmeaParser = remember(appContext) { NmeaStreamParser(appContext) }
    val rawAnalyzer = remember(appContext) { GnssRawMeasurementAnalyzer(appContext) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var hasFineLocation by remember {
        mutableStateOf(hasPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION))
    }
    var hasCoarseLocation by remember {
        mutableStateOf(hasPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasFineLocation = results[Manifest.permission.ACCESS_FINE_LOCATION]
            ?: hasPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
        hasCoarseLocation = results[Manifest.permission.ACCESS_COARSE_LOCATION]
            ?: hasPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    val requestLocationPermissions: () -> Unit = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "GNSS Pro",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp
            ) {
                GnssProTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            when (GnssProTab.entries[selectedTabIndex]) {
                GnssProTab.CAPABILITIES -> GnssCapabilitiesTab(
                    inspector = capabilitiesInspector,
                    modifier = Modifier.fillMaxSize()
                )
                GnssProTab.NMEA -> NmeaStreamTab(
                    parser = nmeaParser,
                    hasFineLocationPermission = hasFineLocation,
                    onRequestPermission = requestLocationPermissions,
                    modifier = Modifier.fillMaxSize()
                )
                GnssProTab.MEASUREMENTS -> GnssMeasurementsTab(
                    analyzer = rawAnalyzer,
                    hasFineLocationPermission = hasFineLocation,
                    hasAnyLocationPermission = hasFineLocation || hasCoarseLocation,
                    onRequestPermission = requestLocationPermissions,
                    modifier = Modifier.fillMaxSize()
                )
                GnssProTab.EXTENDED_MATRIX -> GnssProExtendedTab(
                    onShowMessage = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * Prompt card explaining missing location permission with a button to request access.
 */
@Composable
internal fun LocationPermissionCard(
    title: String,
    description: String,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Button(onClick = onRequestPermission) {
                Text("Grant Location Permission")
            }
        }
    }
}

/**
 * Status badge reflecting the current [GnssStreamState] with a styled icon and label.
 */
@Composable
internal fun <T> GnssStreamStateBadge(
    state: GnssStreamState<T>,
    modifier: Modifier = Modifier
) {
    val (label, containerColor, contentColor, icon) = when (state) {
        is GnssStreamState.Idle -> Quad(
            "Idle",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.Info
        )
        is GnssStreamState.Listening -> Quad(
            "Listening",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Default.Sensors
        )
        is GnssStreamState.Active -> Quad(
            "Active",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Default.CheckCircle
        )
        is GnssStreamState.PermissionDenied -> Quad(
            "Permission Denied",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.Lock
        )
        is GnssStreamState.HardwareUnsupported -> Quad(
            "Hardware Unsupported",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.Warning
        )
        is GnssStreamState.Error -> Quad(
            "Error: ${state.message}",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.Error
        )
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Two-column row displaying a [label] on the left and its corresponding [value] on the right.
 */
@Composable
internal fun KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Tuple holding four typed values for internal UI state destructuring.
 */
private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

/**
 * Returns `true` if the given Android [permission] is currently granted to [context].
 */
private fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
