package com.example.droidsample.ui.gnsspro

import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.gnsspro.GnssAgcSnapshot
import com.example.droidsample.gnsspro.GnssClockSnapshot
import com.example.droidsample.gnsspro.GnssConstellation
import com.example.droidsample.gnsspro.GnssRawMeasurementAnalyzer
import com.example.droidsample.gnsspro.GnssStreamState
import com.example.droidsample.gnsspro.NavigationMessageSnapshot
import com.example.droidsample.gnsspro.RawGnssSatelliteMeasurement
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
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
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    val measurementState by analyzer.measurementState.collectAsStateWithLifecycle()
    val navigationState by analyzer.navigationState.collectAsStateWithLifecycle()
    val lastFlushCompletedCode by analyzer.lastFlushCompletedCode.collectAsStateWithLifecycle()

    var isMeasuring by rememberSaveable { mutableStateOf(false) }
    var isObservingNav by rememberSaveable { mutableStateOf(false) }
    var isObservingLocation by rememberSaveable { mutableStateOf(false) }
    var selectedConstellation by rememberSaveable { mutableStateOf<GnssConstellation?>(null) }

    val availableProviders = remember {
        buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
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
        if (!hasFineLocationPermission) { isMeasuring = false; return@LaunchedEffect }
        analyzer.observeRawMeasurements().catch { isMeasuring = false }.collect {}
    }

    LaunchedEffect(isObservingNav, hasFineLocationPermission) {
        if (!isObservingNav) return@LaunchedEffect
        if (!hasFineLocationPermission) { isObservingNav = false; return@LaunchedEffect }
        analyzer.observeNavigationMessages().catch { isObservingNav = false }.collect { snapshot ->
            navMessages.add(0, snapshot)
            if (navMessages.size > MAX_NAV_MESSAGES) navMessages.removeAt(navMessages.lastIndex)
        }
    }

    LaunchedEffect(isObservingLocation, selectedProvider, updateIntervalMs, hasAnyLocationPermission) {
        if (!isObservingLocation) return@LaunchedEffect
        if (!hasAnyLocationPermission) { isObservingLocation = false; return@LaunchedEffect }
        locationError = null
        analyzer.observeLocationUpdates(provider = selectedProvider, minTimeMs = updateIntervalMs.roundToLong())
            .catch { error -> locationError = error.message ?: "Location updates failed"; isObservingLocation = false }
            .collect { location -> latestLocation = location; continuousUpdateCount++ }
    }

    val activeBatch = (measurementState as? GnssStreamState.Active)?.data
    val filteredMeasurements = remember(activeBatch, selectedConstellation) {
        val list = activeBatch?.measurements.orEmpty()
        if (selectedConstellation == null) list else list.filter { it.constellation == selectedConstellation }
    }

    LabTabPage(modifier = modifier) {
        if (!hasFineLocationPermission) {
            item {
                LabBanner(
                    title = "Fine Location Permission Required",
                    message = "Raw GNSS measurements, navigation messages, and GPS fixes require ACCESS_FINE_LOCATION.",
                    tone = LabTone.WARNING,
                    actionLabel = "Grant",
                    onAction = onRequestPermission,
                )
            }
        }

        item {
            LabMetricCard(
                title = "GNSS Telemetry Overview",
                icon = Icons.Default.SatelliteAlt,
                metrics = listOf(
                    LabMetric("Provider", selectedProvider.uppercase(Locale.US), Icons.Default.MyLocation, LabTone.PRIMARY),
                    LabMetric("Fixes", "$continuousUpdateCount", Icons.Default.CheckCircle, if (latestLocation != null) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Satellites", "${activeBatch?.measurements?.size ?: 0}", Icons.Default.Sensors, if (activeBatch != null) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Nav Msgs", "${navMessages.size}", Icons.Default.Terminal, LabTone.NEUTRAL),
                ),
            )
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
                            val result = analyzer.getCurrentLocationFix(provider = selectedProvider, cancellationSignal = signal)
                            isFetchingSingleFix = false
                            activeCancellationSignal = null
                            result.onSuccess { latestLocation = it }.onFailure { locationError = it.message ?: "Fix failed" }
                        }
                    }
                },
                onCancelSingleFix = { activeCancellationSignal?.cancel(); singleFixJob?.cancel(); isFetchingSingleFix = false; activeCancellationSignal = null },
                isObservingLocation = isObservingLocation,
                onToggleContinuous = { enabled -> if (enabled && !hasAnyLocationPermission) onRequestPermission() else isObservingLocation = enabled },
                updateIntervalMs = updateIntervalMs,
                onIntervalChange = { updateIntervalMs = it },
                continuousUpdateCount = continuousUpdateCount,
                latestLocation = latestLocation,
                locationError = locationError,
                lastFlushCompletedCode = lastFlushCompletedCode,
                onRequestFlush = {
                    analyzer.requestLocationFlush(provider = selectedProvider, requestCode = 101)
                        .onFailure { locationError = it.message ?: "Flush failed" }
                },
            )
        }

        item {
            LabSectionCard(title = "Raw GNSS Measurements", icon = Icons.Default.Sensors, badge = { GnssStreamStateBadge(measurementState) }) {
                LabQuickActions(
                    (if (isMeasuring) "Stop Raw Measurements" else "Start Raw Measurements") to {
                        if (!isMeasuring && !hasFineLocationPermission) onRequestPermission() else isMeasuring = !isMeasuring
                    },
                    style = if (isMeasuring) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                )
            }
        }

        if (activeBatch != null) {
            item {
                LabInfoSection(
                    "Measurement Batch Metadata",
                    "Batch Timestamp" to LabFormatters.formatTimestamp(activeBatch.timestampMs),
                    "Full Tracking (API 33+)" to when (activeBatch.isFullTracking) {
                        true -> "Enabled"
                        false -> "Duty-Cycled"
                        null -> "Unavailable"
                    },
                    "AGC Channels (API 33+)" to "${activeBatch.automaticGainControls.size}",
                    monospace = true,
                )
            }
            if (activeBatch.automaticGainControls.isNotEmpty()) {
                item {
                    LabCollapsibleSection(
                        title = "Automatic Gain Controls (${activeBatch.automaticGainControls.size})",
                        icon = Icons.Default.GraphicEq,
                        initialExpanded = false,
                    ) {
                        activeBatch.automaticGainControls.forEach { agc ->
                            GnssAgcRow(agc = agc)
                        }
                    }
                }
            }
            item { GnssClockCard(clock = activeBatch.clock) }
            item {
                val constellations = remember(activeBatch.measurements) { activeBatch.measurements.map { it.constellation }.distinct() }
                LabSectionCard(title = "Tracked Satellites (${activeBatch.measurements.size})", icon = Icons.Default.SatelliteAlt) {
                    LabChipSelector(
                        options = listOf<GnssConstellation?>(null) + constellations,
                        selected = selectedConstellation,
                        onSelect = { selectedConstellation = if (selectedConstellation == it && it != null) null else it },
                        labelProvider = { c -> if (c == null) "All (${activeBatch.measurements.size})" else "${c.name} (${activeBatch.measurements.count { it.constellation == c }})" },
                        scrollable = true,
                    )
                }
            }
            items(items = filteredMeasurements, key = { "${it.constellation}_${it.svid}_${it.carrierFrequencyHz ?: 0.0}" }) { m ->
                SatelliteMeasurementCard(measurement = m)
            }
        }

        item { FrequencyBandClassifierCard(analyzer = analyzer) }

        item {
            LabSectionCard(title = "Navigation Messages (${navMessages.size})", icon = Icons.Default.Terminal, badge = { GnssStreamStateBadge(navigationState) }) {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (isObservingNav) "Stop Nav Messages" else "Start Nav Messages",
                            onClick = { if (!isObservingNav && !hasFineLocationPermission) onRequestPermission() else isObservingNav = !isObservingNav },
                            icon = if (isObservingNav) Icons.Default.Stop else Icons.Default.PlayArrow,
                            style = if (isObservingNav) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                        ),
                        LabAction("Clear", { navMessages.clear() }, Icons.Default.DeleteOutline, LabActionStyle.OUTLINED, enabled = navMessages.isNotEmpty()),
                    ),
                )
            }
        }

        if (navMessages.isNotEmpty()) {
            items(items = navMessages, key = { "${it.svid}_${it.type}_${it.messageId}_${it.submessageId}_${it.hashCode()}" }) { msg ->
                LabInfoSection(
                    "SVID ${msg.svid} · ${msg.typeLabel}",
                    "Message / Submessage" to "${msg.messageId} / ${msg.submessageId}",
                    "Type / Status" to "${msg.type} / ${msg.status}",
                    "Payload Size" to "${msg.dataLengthBytes} bytes",
                    monospace = true,
                )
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
    locationError: String?,
    lastFlushCompletedCode: Int?,
    onRequestFlush: () -> Unit,
) {
    LabSectionCard(title = "Location Fix & Updates", icon = Icons.Default.MyLocation) {
        LabChipSelector(options = providers, selected = selectedProvider, onSelect = onSelectProvider, labelProvider = { it.uppercase(Locale.US) }, scrollable = true)
        LabActionRow(
            buildList {
                add(LabAction(if (isFetchingSingleFix) "Acquiring Fix..." else "Get Current Fix", onGetCurrentFix, Icons.Default.MyLocation, LabActionStyle.FILLED, enabled = !isFetchingSingleFix))
                if (isFetchingSingleFix) add(LabAction("Cancel", onCancelSingleFix, Icons.Default.Close, LabActionStyle.OUTLINED))
                add(
                    LabAction(
                        label = lastFlushCompletedCode?.let { "Flush (Done: $it)" } ?: "Flush Batched",
                        onClick = onRequestFlush,
                        style = LabActionStyle.OUTLINED,
                    ),
                )
            },
        )
        if (isFetchingSingleFix) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        LabSwitchRow("Continuous Updates ($continuousUpdateCount)", isObservingLocation, onToggleContinuous, subtitle = "Interval: ${updateIntervalMs.roundToLong()} ms")
        LabLabeledSlider("Update Interval", updateIntervalMs, onIntervalChange, "${updateIntervalMs.roundToLong()} ms", valueRange = 500f..5000f, steps = 8)
        locationError?.let { LabBanner(message = it, tone = LabTone.ERROR) }
        latestLocation?.let { loc ->
            LabKeyValueList(
                "Lat / Lon" to String.format(Locale.US, "%.6f, %.6f", loc.latitude, loc.longitude),
                "Altitude / Accuracy" to String.format(Locale.US, "%.1f m / ±%.1f m", loc.altitude, loc.accuracy),
                "Speed / Bearing" to String.format(Locale.US, "%.2f m/s / %.1f°", loc.speed, loc.bearing),
                "Provider / Time" to "${loc.provider ?: "--"} · ${LabFormatters.formatTimestamp(loc.time)}",
                monospace = true,
            )
        }
    }
}

/**
 * Renders a single [GnssAgcSnapshot] row with constellation, carrier frequency, and gain level.
 */
@Composable
private fun GnssAgcRow(agc: GnssAgcSnapshot) {
    LabKeyValueRow(
        label = "${agc.constellation.name} · ${String.format(Locale.US, "%.3f MHz", agc.carrierFrequencyHz / 1_000_000.0)}",
        value = String.format(Locale.US, "%.2f dB", agc.levelDb),
        monospace = true,
    )
}

/**
 * Collapsible card displaying snapshot details from the GNSS hardware [clock].
 */
@Composable
private fun GnssClockCard(clock: GnssClockSnapshot) {
    LabCollapsibleSection(title = "GNSS Clock Snapshot", icon = Icons.Default.Schedule, initialExpanded = true) {
        LabKeyValueList(
            "Time (ns)" to clock.timeNanos.toString(),
            "Time Uncertainty (ns)" to (clock.timeUncertaintyNanos?.let { String.format(Locale.US, "%.2f", it) } ?: "--"),
            "Full Bias (ns)" to (clock.fullBiasNanos?.toString() ?: "--"),
            "Bias ± Unc (ns)" to "${clock.biasNanos?.let { String.format(Locale.US, "%.2f", it) } ?: "--"} ± ${clock.biasUncertaintyNanos?.let { String.format(Locale.US, "%.2f", it) } ?: "--"}",
            "Drift ± Unc (ns/s)" to "${clock.driftNanosPerSecond?.let { String.format(Locale.US, "%.3f", it) } ?: "--"} ± ${clock.driftUncertaintyNanosPerSecond?.let { String.format(Locale.US, "%.3f", it) } ?: "--"}",
            "Clock Discontinuities" to clock.hardwareClockDiscontinuityCount.toString(),
            "Leap Second" to (clock.leapSecond?.toString() ?: "--"),
            "Elapsed Realtime (ns)" to (clock.elapsedRealtimeNanos?.toString() ?: "--"),
            "Elapsed Unc (ns)" to (clock.elapsedRealtimeUncertaintyNanos?.let { String.format(Locale.US, "%.2f", it) } ?: "--"),
            "ISB Ref Constellation" to (clock.referenceConstellationTypeForIsb?.toString() ?: "--"),
            "ISB Ref Code Type" to (clock.referenceCodeTypeForIsb ?: "--"),
            "ISB Ref Freq (MHz)" to (clock.referenceCarrierFrequencyHzForIsb?.let { String.format(Locale.US, "%.3f", it / 1_000_000.0) } ?: "--"),
            monospace = true,
        )
    }
}

/**
 * Card displaying signal strength and telemetry details for a single satellite [measurement].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SatelliteMeasurementCard(measurement: RawGnssSatelliteMeasurement) {
    val cn0Progress = (measurement.cn0DbHz / 55.0).coerceIn(0.0, 1.0).toFloat()
    LabSectionCard("${measurement.constellation.name} · SVID ${measurement.svid}", badge = { LabStatusBadge(measurement.frequencyBand.name, LabTone.PRIMARY) }) {
        LabKeyValueRow("C/N0", String.format(Locale.US, "%.1f dB-Hz", measurement.cn0DbHz), monospace = true)
        LinearProgressIndicator(progress = { cn0Progress }, modifier = Modifier.fillMaxWidth().height(6.dp))
        LabKeyValueList(
            "Carrier Frequency" to (measurement.carrierFrequencyHz?.let { String.format(Locale.US, "%.3f MHz", it / 1_000_000.0) } ?: "Not reported"),
            "Pseudorange Rate" to String.format(Locale.US, "%.2f ± %.2f m/s", measurement.pseudorangeRateMetersPerSecond, measurement.pseudorangeRateUncertaintyMetersPerSecond),
            "Accum. Delta Range" to String.format(Locale.US, "%.3f m", measurement.accumulatedDeltaRangeMeters),
            "Received SV Time (ns)" to measurement.receivedSvTimeNanos.toString(),
            "Tracking State / ADR" to "${measurement.state} / ${measurement.accumulatedDeltaRangeState}",
            monospace = true,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            measurement.accumulatedDeltaRangeStatuses.forEach { status -> LabStatusBadge(text = status.name, tone = LabTone.INFO) }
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
    val band = analyzer.classifyFrequencyBand(carrierFrequencyHz = parsedHz, constellation = selectedConstellation)

    LabSectionCard(title = "Frequency Band Classifier", icon = Icons.Default.GraphicEq) {
        LabTextField(freqMhzInput, { freqMhzInput = it }, "Carrier Frequency (MHz)", monospace = true, keyboardType = KeyboardType.Decimal)
        LabChipSelector(
            options = listOf(GnssConstellation.GPS, GnssConstellation.GALILEO, GnssConstellation.BEIDOU, GnssConstellation.GLONASS),
            selected = selectedConstellation,
            onSelect = { selectedConstellation = it },
            labelProvider = { it.name },
            scrollable = true,
        )
        LabKeyValueRow("Classified Band", band.name, monospace = true, tone = LabTone.PRIMARY)
    }
}
