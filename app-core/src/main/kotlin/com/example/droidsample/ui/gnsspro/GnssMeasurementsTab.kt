package com.example.droidsample.ui.gnsspro

import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.gnsspro.GnssClockSnapshot
import com.example.droidsample.gnsspro.GnssConstellation
import com.example.droidsample.gnsspro.GnssRawMeasurementAnalyzer
import com.example.droidsample.gnsspro.GnssStreamState
import com.example.droidsample.gnsspro.NavigationMessageSnapshot
import com.example.droidsample.gnsspro.RawGnssMeasurementBatch
import com.example.droidsample.gnsspro.RawGnssSatelliteMeasurement
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private const val MAX_NAV_MESSAGES = 50

/**
 * Tab for observing raw GNSS measurements, navigation messages, frequency bands, and location fixes.
 */
@Composable
internal fun GnssMeasurementsTab(
    analyzer: GnssRawMeasurementAnalyzer,
    hasFineLocationPermission: Boolean,
    hasAnyLocationPermission: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()

    val measurementState by analyzer.measurementState.collectAsStateWithLifecycle()
    val navigationState by analyzer.navigationState.collectAsStateWithLifecycle()

    var isMeasuring by rememberSaveable { mutableStateOf(false) }
    var isObservingNav by rememberSaveable { mutableStateOf(false) }
    var isObservingLocation by rememberSaveable { mutableStateOf(false) }
    var selectedConstellation by rememberSaveable { mutableStateOf<GnssConstellation?>(null) }

    val availableProviders = remember {
        buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
        }
    }
    var selectedProvider by rememberSaveable { mutableStateOf(LocationManager.GPS_PROVIDER) }
    var updateIntervalMs by rememberSaveable { mutableFloatStateOf(1000f) }

    var isFetchingSingleFix by remember { mutableStateOf(false) }
    var activeCancellationSignal by remember { mutableStateOf<CancellationSignal?>(null) }
    var singleFixJob by remember { mutableStateOf<Job?>(null) }
    var latestLocation by remember { mutableStateOf<Location?>(null) }
    var locationError by remember { mutableStateOf<String?>(null) }
    var continuousUpdateCount by remember { mutableIntStateOf(0) }

    val navMessages = remember { mutableStateListOf<NavigationMessageSnapshot>() }

    LaunchedEffect(isMeasuring, hasFineLocationPermission) {
        if (!isMeasuring) return@LaunchedEffect
        if (!hasFineLocationPermission) {
            isMeasuring = false
            return@LaunchedEffect
        }
        analyzer.observeRawMeasurements()
            .catch { isMeasuring = false }
            .collect { /* StateFlow measurementState is updated by analyzer */ }
    }

    LaunchedEffect(isObservingNav, hasFineLocationPermission) {
        if (!isObservingNav) return@LaunchedEffect
        if (!hasFineLocationPermission) {
            isObservingNav = false
            return@LaunchedEffect
        }
        analyzer.observeNavigationMessages()
            .catch { isObservingNav = false }
            .collect { snapshot ->
                navMessages.add(0, snapshot)
                if (navMessages.size > MAX_NAV_MESSAGES) {
                    navMessages.removeAt(navMessages.lastIndex)
                }
            }
    }

    LaunchedEffect(isObservingLocation, selectedProvider, updateIntervalMs, hasAnyLocationPermission) {
        if (!isObservingLocation) return@LaunchedEffect
        if (!hasAnyLocationPermission) {
            isObservingLocation = false
            return@LaunchedEffect
        }
        locationError = null
        analyzer.observeLocationUpdates(
            provider = selectedProvider,
            minTimeMs = updateIntervalMs.roundToLong()
        )
            .catch { error ->
                locationError = error.message ?: "Location updates failed"
                isObservingLocation = false
            }
            .collect { location ->
                latestLocation = location
                continuousUpdateCount++
            }
    }

    val activeBatch = (measurementState as? GnssStreamState.Active)?.data
    val filteredMeasurements = remember(activeBatch, selectedConstellation) {
        val list = activeBatch?.measurements.orEmpty()
        if (selectedConstellation == null) list
        else list.filter { it.constellation == selectedConstellation }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasFineLocationPermission) {
            item {
                LocationPermissionCard(
                    title = "Fine Location Permission Required",
                    description = "Raw GNSS measurements, navigation messages, and GPS fixes require ACCESS_FINE_LOCATION.",
                    onRequestPermission = onRequestPermission
                )
            }
        }

        item {
            LocationFixSectionCard(
                providers = availableProviders,
                selectedProvider = selectedProvider,
                onSelectProvider = { selectedProvider = it },
                isFetchingSingleFix = isFetchingSingleFix,
                onGetCurrentFix = {
                    if (!hasAnyLocationPermission) {
                        onRequestPermission()
                    } else {
                        singleFixJob?.cancel()
                        val signal = CancellationSignal()
                        activeCancellationSignal = signal
                        isFetchingSingleFix = true
                        locationError = null
                        singleFixJob = coroutineScope.launch {
                            val result = analyzer.getCurrentLocationFix(
                                provider = selectedProvider,
                                cancellationSignal = signal
                            )
                            isFetchingSingleFix = false
                            activeCancellationSignal = null
                            result
                                .onSuccess { latestLocation = it }
                                .onFailure { locationError = it.message ?: "Fix failed" }
                        }
                    }
                },
                onCancelSingleFix = {
                    activeCancellationSignal?.cancel()
                    singleFixJob?.cancel()
                    isFetchingSingleFix = false
                    activeCancellationSignal = null
                },
                isObservingLocation = isObservingLocation,
                onToggleContinuous = { enabled ->
                    if (enabled && !hasAnyLocationPermission) {
                        onRequestPermission()
                    } else {
                        isObservingLocation = enabled
                    }
                },
                updateIntervalMs = updateIntervalMs,
                onIntervalChange = { updateIntervalMs = it },
                continuousUpdateCount = continuousUpdateCount,
                latestLocation = latestLocation,
                locationError = locationError
            )
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            RawMeasurementsControlCard(
                measurementState = measurementState,
                isMeasuring = isMeasuring,
                onToggleMeasuring = {
                    if (!isMeasuring && !hasFineLocationPermission) {
                        onRequestPermission()
                    } else {
                        isMeasuring = !isMeasuring
                    }
                }
            )
        }

        if (activeBatch != null) {
            item {
                GnssClockCard(clock = activeBatch.clock)
            }

            item {
                MeasurementFilterRow(
                    measurements = activeBatch.measurements,
                    selectedConstellation = selectedConstellation,
                    onSelectConstellation = { selectedConstellation = it }
                )
            }

            items(
                items = filteredMeasurements,
                key = { "${it.constellation}_${it.svid}_${it.carrierFrequencyHz ?: 0.0}" }
            ) { measurement ->
                SatelliteMeasurementCard(measurement = measurement)
            }
        }

        item {
            FrequencyBandClassifierCard(analyzer = analyzer)
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            NavigationMessagesControlCard(
                navigationState = navigationState,
                isObservingNav = isObservingNav,
                messageCount = navMessages.size,
                onToggleObserving = {
                    if (!isObservingNav && !hasFineLocationPermission) {
                        onRequestPermission()
                    } else {
                        isObservingNav = !isObservingNav
                    }
                },
                onClear = { navMessages.clear() }
            )
        }

        if (navMessages.isNotEmpty()) {
            items(
                items = navMessages,
                key = { "${it.svid}_${it.type}_${it.messageId}_${it.submessageId}_${it.hashCode()}" }
            ) { msg ->
                NavigationMessageCard(snapshot = msg)
            }
        }
    }
}

/**
 * Card providing provider selection, single-shot fix requests, and continuous location tracking controls.
 */
@Composable
private fun LocationFixSectionCard(
    providers: List<String>,
    selectedProvider: String,
    onSelectProvider: (String) -> Unit,
    isFetchingSingleFix: Boolean,
    onGetCurrentFix: () -> Unit,
    onCancelSingleFix: () -> Unit,
    isObservingLocation: Boolean,
    onToggleContinuous: (Boolean) -> Unit,
    updateIntervalMs: Float,
    onIntervalChange: (Float) -> Unit,
    continuousUpdateCount: Int,
    latestLocation: Location?,
    locationError: String?
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Location Fix & Updates",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                providers.forEach { provider ->
                    FilterChip(
                        selected = selectedProvider == provider,
                        onClick = { onSelectProvider(provider) },
                        label = { Text(provider.uppercase(Locale.US)) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onGetCurrentFix,
                    enabled = !isFetchingSingleFix,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isFetchingSingleFix) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isFetchingSingleFix) "Acquiring Fix..." else "Get Current Fix")
                }

                if (isFetchingSingleFix) {
                    OutlinedButton(onClick = onCancelSingleFix) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Continuous Updates ($continuousUpdateCount)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Interval: ${updateIntervalMs.roundToLong()} ms",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isObservingLocation,
                    onCheckedChange = onToggleContinuous
                )
            }

            Slider(
                value = updateIntervalMs,
                onValueChange = onIntervalChange,
                valueRange = 500f..5000f,
                steps = 8
            )

            locationError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            latestLocation?.let { loc ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        KeyValueRow(
                            "Lat / Lon",
                            String.format(Locale.US, "%.6f, %.6f", loc.latitude, loc.longitude)
                        )
                        KeyValueRow(
                            "Altitude / Accuracy",
                            String.format(
                                Locale.US,
                                "%.1f m / ±%.1f m",
                                loc.altitude,
                                loc.accuracy
                            )
                        )
                        KeyValueRow(
                            "Speed / Bearing",
                            String.format(
                                Locale.US,
                                "%.2f m/s / %.1f°",
                                loc.speed,
                                loc.bearing
                            )
                        )
                        KeyValueRow(
                            "Provider / Time",
                            "${loc.provider ?: "--"} · ${DateFormat.getTimeInstance().format(Date(loc.time))}"
                        )
                    }
                }
            }
        }
    }
}

/**
 * Card displaying raw GNSS measurement stream status and a start/stop toggle button.
 */
@Composable
private fun RawMeasurementsControlCard(
    measurementState: GnssStreamState<RawGnssMeasurementBatch>,
    isMeasuring: Boolean,
    onToggleMeasuring: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Raw GNSS Measurements",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                GnssStreamStateBadge(state = measurementState)
            }

            Button(
                onClick = onToggleMeasuring,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (isMeasuring) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isMeasuring) "Stop Raw Measurements" else "Start Raw Measurements")
            }
        }
    }
}

/**
 * Card displaying snapshot details from the GNSS hardware [clock].
 */
@Composable
private fun GnssClockCard(clock: GnssClockSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "GNSS Clock Snapshot",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            KeyValueRow("Time (ns)", clock.timeNanos.toString())
            KeyValueRow("Full Bias (ns)", clock.fullBiasNanos?.toString() ?: "--")
            KeyValueRow(
                "Bias ± Unc (ns)",
                "${clock.biasNanos?.let { String.format(Locale.US, "%.2f", it) } ?: "--"} ± " +
                    "${clock.biasUncertaintyNanos?.let { String.format(Locale.US, "%.2f", it) } ?: "--"}"
            )
            KeyValueRow(
                "Drift ± Unc (ns/s)",
                "${clock.driftNanosPerSecond?.let { String.format(Locale.US, "%.3f", it) } ?: "--"} ± " +
                    "${clock.driftUncertaintyNanosPerSecond?.let { String.format(Locale.US, "%.3f", it) } ?: "--"}"
            )
            KeyValueRow(
                "Clock Discontinuities",
                clock.hardwareClockDiscontinuityCount.toString()
            )
        }
    }
}

/**
 * Horizontal chip row for filtering satellite [measurements] by constellation.
 */
@Composable
private fun MeasurementFilterRow(
    measurements: List<RawGnssSatelliteMeasurement>,
    selectedConstellation: GnssConstellation?,
    onSelectConstellation: (GnssConstellation?) -> Unit
) {
    val constellations = remember(measurements) {
        measurements.map { it.constellation }.distinct()
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Tracked Satellites (${measurements.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedConstellation == null,
                onClick = { onSelectConstellation(null) },
                label = { Text("All (${measurements.size})") }
            )
            constellations.forEach { constellation ->
                val count = measurements.count { it.constellation == constellation }
                FilterChip(
                    selected = selectedConstellation == constellation,
                    onClick = {
                        onSelectConstellation(
                            if (selectedConstellation == constellation) null else constellation
                        )
                    },
                    label = { Text("${constellation.name} ($count)") }
                )
            }
        }
    }
}

/**
 * Card displaying signal strength and telemetry details for a single satellite [measurement].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SatelliteMeasurementCard(measurement: RawGnssSatelliteMeasurement) {
    val cn0Progress = (measurement.cn0DbHz / 55.0).coerceIn(0.0, 1.0).toFloat()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${measurement.constellation.name} · SVID ${measurement.svid}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                AssistChip(
                    onClick = {},
                    label = { Text(measurement.frequencyBand.name) }
                )
            }

            KeyValueRow(
                label = "C/N0",
                value = String.format(Locale.US, "%.1f dB-Hz", measurement.cn0DbHz)
            )
            LinearProgressIndicator(
                progress = { cn0Progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            )

            KeyValueRow(
                label = "Carrier Frequency",
                value = measurement.carrierFrequencyHz?.let { hz ->
                    String.format(Locale.US, "%.3f MHz", hz / 1_000_000.0)
                } ?: "Not reported"
            )
            KeyValueRow(
                label = "Pseudorange Rate",
                value = String.format(
                    Locale.US,
                    "%.2f ± %.2f m/s",
                    measurement.pseudorangeRateMetersPerSecond,
                    measurement.pseudorangeRateUncertaintyMetersPerSecond
                )
            )
            KeyValueRow(
                label = "Accum. Delta Range",
                value = String.format(Locale.US, "%.3f m", measurement.accumulatedDeltaRangeMeters)
            )
            KeyValueRow(
                label = "Received SV Time (ns)",
                value = measurement.receivedSvTimeNanos.toString()
            )
            KeyValueRow(
                label = "Tracking State / ADR",
                value = "${measurement.state} / ${measurement.accumulatedDeltaRangeState}"
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                measurement.accumulatedDeltaRangeStatuses.forEach { status ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = status.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive card for classifying a carrier frequency in MHz and constellation into a GNSS band.
 */
@Composable
private fun FrequencyBandClassifierCard(analyzer: GnssRawMeasurementAnalyzer) {
    var freqMhzInput by rememberSaveable { mutableStateOf("1575.42") }
    var selectedConstellation by rememberSaveable { mutableStateOf(GnssConstellation.GPS) }

    val parsedHz = freqMhzInput.toDoubleOrNull()?.times(1_000_000.0)
    val band = analyzer.classifyFrequencyBand(parsedHz, selectedConstellation)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Frequency Band Classifier",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedTextField(
                value = freqMhzInput,
                onValueChange = { freqMhzInput = it },
                label = { Text("Carrier Frequency (MHz)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    GnssConstellation.GPS,
                    GnssConstellation.GALILEO,
                    GnssConstellation.BEIDOU,
                    GnssConstellation.GLONASS
                ).forEach { constellation ->
                    FilterChip(
                        selected = selectedConstellation == constellation,
                        onClick = { selectedConstellation = constellation },
                        label = { Text(constellation.name) }
                    )
                }
            }
            KeyValueRow("Classified Band", band.name)
        }
    }
}

/**
 * Card showing navigation message stream status with start/stop and clear actions.
 */
@Composable
private fun NavigationMessagesControlCard(
    navigationState: GnssStreamState<NavigationMessageSnapshot>,
    isObservingNav: Boolean,
    messageCount: Int,
    onToggleObserving: () -> Unit,
    onClear: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Navigation Messages ($messageCount)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                GnssStreamStateBadge(state = navigationState)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggleObserving,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isObservingNav) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isObservingNav) "Stop Nav Messages" else "Start Nav Messages")
                }

                IconButton(
                    onClick = onClear,
                    enabled = messageCount > 0
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Clear navigation messages"
                    )
                }
            }
        }
    }
}

/**
 * Card rendering a received GNSS navigation message [snapshot].
 */
@Composable
private fun NavigationMessageCard(snapshot: NavigationMessageSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "SVID ${snapshot.svid} · ${snapshot.typeLabel}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            KeyValueRow("Message / Submessage", "${snapshot.messageId} / ${snapshot.submessageId}")
            KeyValueRow("Type / Status", "${snapshot.type} / ${snapshot.status}")
            KeyValueRow("Payload Size", "${snapshot.dataLengthBytes} bytes")
        }
    }
}
