package com.example.droidsample.ui.gnsspro

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.gnsspro.AltitudeConversionResult
import com.example.droidsample.gnsspro.GnssExtendedAnalyzer
import com.example.droidsample.gnsspro.GnssMeasurementDecoded
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.resolveLabToneColors
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Extended GnssPro tab displaying the full [android.location.GnssCapabilities] capability
 * matrix and a detailed [android.location.GnssMeasurement] signal/ADR/multipath/bias decoder card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GnssProExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val analyzer = remember { GnssExtendedAnalyzer(context) }
    val scope = rememberCoroutineScope()
    val capabilities by analyzer.capabilities.collectAsStateWithLifecycle()
    val measurements by analyzer.measurements.collectAsStateWithLifecycle()
    val isListening by analyzer.isListening.collectAsStateWithLifecycle()

    var latInput by rememberSaveable { mutableStateOf("37.4220") }
    var lonInput by rememberSaveable { mutableStateOf("-122.0841") }
    var haeInput by rememberSaveable { mutableStateOf("32.5") }
    var altitudeResult by remember { mutableStateOf<AltitudeConversionResult?>(null) }

    LaunchedEffect(analyzer) { analyzer.refreshCapabilities() }
    DisposableEffect(analyzer) { onDispose { analyzer.stopLiveMeasurements() } }

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = "Capabilities & Signal Decoder",
            icon = Icons.Default.Tune,
            metrics = listOf(
                LabMetric("Matrix", if (capabilities.isSupported) "Supported" else "API < 30", Icons.Default.Verified, if (capabilities.isSupported) LabTone.SUCCESS else LabTone.ERROR),
                LabMetric("Supported", "${capabilities.items.count { it.supported }}/${capabilities.items.size}", Icons.Default.Tune, LabTone.INFO),
                LabMetric("Stream", if (isListening) "Listening" else "Idle", Icons.Default.Sensors, if (isListening) LabTone.SUCCESS else LabTone.NEUTRAL),
                LabMetric("Frames", "${measurements.size}", Icons.Default.GraphicEq, LabTone.PRIMARY),
            ),
            headerAction = {
                LabQuickActions("Refresh" to { analyzer.refreshCapabilities(); onShowMessage("Refreshed GnssCapabilities matrix") }, style = LabActionStyle.OUTLINED)
            },
        )

        LabSectionCard(
            title = "GnssCapabilities Matrix (API 30+ / 34+)",
            icon = Icons.Default.Verified,
            badge = { LabStatusBadge(if (capabilities.isSupported) "SUPPORTED" else "UNSUPPORTED", if (capabilities.isSupported) LabTone.SUCCESS else LabTone.ERROR) },
        ) {
            if (!capabilities.isSupported) {
                LabBanner(message = "LocationManager.getGnssCapabilities() requires API 30+. Current API: ${Build.VERSION.SDK_INT}.", tone = LabTone.ERROR)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    capabilities.items.forEach { item ->
                        val colors = resolveLabToneColors(if (item.supported) LabTone.PRIMARY else LabTone.NEUTRAL)
                        AssistChip(
                            onClick = { onShowMessage("${item.name}: ${item.status} (API ${item.minApi}+)") },
                            label = { Text("${item.name}: ${item.status}", style = MaterialTheme.typography.labelSmall) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = colors.container, labelColor = colors.content),
                        )
                    }
                }
            }
        }

        LabSectionCard(
            title = "Orthometric MSL Altitude Converter (API 34+)",
            subtitle = "AltitudeConverter: WGS84 HAE -> EGM96/MSL orthometric height",
            icon = Icons.Default.Height,
            badge = {
                LabStatusBadge(
                    text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) "API 34+" else "API < 34",
                    tone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) LabTone.SUCCESS else LabTone.WARNING,
                )
            },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabTextField(latInput, { latInput = it }, "Lat (°)", modifier = Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Decimal)
                LabTextField(lonInput, { lonInput = it }, "Lon (°)", modifier = Modifier.weight(1f), monospace = true, keyboardType = KeyboardType.Decimal)
                LabTextField(haeInput, { haeInput = it }, "HAE (m)", modifier = Modifier.weight(0.9f), monospace = true, keyboardType = KeyboardType.Decimal)
            }
            LabActionRow(
                listOf(
                    LabAction(
                        label = "Convert HAE to MSL",
                        icon = Icons.Default.Height,
                        style = LabActionStyle.FILLED,
                        onClick = {
                            val lat = latInput.toDoubleOrNull()
                            val lon = lonInput.toDoubleOrNull()
                            val hae = haeInput.toDoubleOrNull()
                            if (lat == null || lon == null || hae == null) {
                                onShowMessage("Enter valid numeric latitude, longitude, and HAE altitude")
                            } else {
                                scope.launch {
                                    analyzer.convertToMslAltitude(lat, lon, hae)
                                        .onSuccess { res ->
                                            altitudeResult = res
                                            onShowMessage(res.sourceLabel)
                                        }
                                        .onFailure { onShowMessage("MSL conversion failed: ${it.message}") }
                                }
                            }
                        },
                    ),
                ),
            )
            altitudeResult?.let { res ->
                LabKeyValueList(
                    "Status / Source" to "${if (res.isSupported) "Supported" else "Unsupported"} · ${res.sourceLabel}",
                    "Coordinates" to String.format(Locale.US, "%.5f, %.5f", res.latitudeDeg, res.longitudeDeg),
                    "WGS84 HAE" to String.format(Locale.US, "%.2f m", res.haeAltitudeMeters),
                    "Orthometric MSL" to (res.mslAltitudeMeters?.let { String.format(Locale.US, "%.2f m", it) } ?: "Unavailable"),
                    "MSL Accuracy (1σ)" to (res.mslAltitudeAccuracyMeters?.let { String.format(Locale.US, "±%.2f m", it) } ?: "Unavailable"),
                    "Geoid Undulation (N)" to (res.geoidUndulationMeters?.let { String.format(Locale.US, "%.2f m", it) } ?: "Unavailable"),
                    "Cached Geoid Tiles" to if (res.usedCachedTiles) "Yes (Non-blocking)" else "No (IO / N/A)",
                    monospace = true,
                )
            }
        }

        LabSectionCard(title = "GnssMeasurement Signal & ADR Decoder", icon = Icons.Default.GraphicEq) {
            LabActionRow(
                listOf(
                    LabAction(
                        label = if (isListening) "Stop Live" else "Start Live",
                        icon = if (isListening) Icons.Default.Stop else Icons.Default.PlayArrow,
                        style = if (isListening) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                        onClick = {
                            if (isListening) {
                                analyzer.stopLiveMeasurements()
                                onShowMessage("Stopped live GNSS measurements")
                            } else {
                                analyzer.startLiveMeasurements()
                                    .onSuccess { onShowMessage("Listening for GnssMeasurementsEvent") }
                                    .onFailure { onShowMessage("GNSS listen failed: ${it.message}") }
                            }
                        },
                    ),
                    LabAction("Load Sample", { analyzer.loadSampleMeasurements(); onShowMessage("Loaded sample GnssMeasurement frames") }, Icons.Default.Refresh, LabActionStyle.TONAL),
                ),
            )

            if (measurements.isEmpty()) {
                LabEmptyState(Icons.Default.Sensors, "No GnssMeasurement Frames", "Tap 'Start Live' outdoors or 'Load Sample' to inspect signal/ADR/multipath/bias decoding.")
            } else {
                measurements.take(10).forEachIndexed { index, m -> MeasurementDecodedCard(m = m, initialExpanded = index == 0) }
            }
        }
    }
}

/**
 * Collapsible diagnostic block displaying decoded fields and state flags for a single [GnssMeasurementDecoded].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MeasurementDecodedCard(m: GnssMeasurementDecoded, initialExpanded: Boolean) {
    LabCollapsibleSection(
        title = "${m.constellationLabel} SVID ${m.svid}${if (m.isSimulated) " (Sample)" else ""}",
        initialExpanded = initialExpanded,
        badge = { LabStatusBadge(String.format(Locale.US, "C/N0: %.1f dB-Hz", m.cn0DbHz), LabTone.PRIMARY) },
    ) {
        LabKeyValueList(
            "Baseband C/N0 (API 30+)" to (m.basebandCn0DbHz?.let { String.format(Locale.US, "%.1f dB-Hz", it) } ?: "Unavailable"),
            "Carrier Frequency" to (m.carrierFrequencyHz?.let { String.format(Locale.US, "%.3f MHz", it / 1_000_000f) } ?: "Unavailable"),
            "Code Type (API 29+)" to (m.codeType ?: "Unavailable"),
            "Pseudorange Rate" to String.format(Locale.US, "%.2f m/s", m.pseudorangeRateMps),
            "Accumulated Delta Range" to String.format(Locale.US, "%.3f ± %.3f m", m.accumulatedDeltaRangeMeters, m.accumulatedDeltaRangeUncertaintyMeters),
            "ADR State" to m.accumulatedDeltaRangeStateLabel,
            "Multipath Indicator" to m.multipathLabel,
            "SNR in dB" to (m.snrInDb?.let { String.format(Locale.US, "%.2f dB", it) } ?: "Unavailable"),
            "AGC Level" to (m.automaticGainControlLevelDb?.let { String.format(Locale.US, "%.2f dB", it) } ?: "Unavailable"),
            "Carrier Cycles" to (m.carrierCycles?.toString() ?: "Unavailable"),
            "Carrier Phase ± Unc" to "${m.carrierPhase?.let { String.format(Locale.US, "%.4f", it) } ?: "--"} ± ${m.carrierPhaseUncertainty?.let { String.format(Locale.US, "%.4f", it) } ?: "--"}",
            "SV Time Unc / Offset" to "${m.receivedSvTimeUncertaintyNanos} ns / ${String.format(Locale.US, "%.2f ns", m.timeOffsetNanos)}",
            "Full ISB ± Unc (API 30+)" to "${m.fullInterSignalBiasNanos?.let { String.format(Locale.US, "%.3f", it) } ?: "--"} ± ${m.fullInterSignalBiasUncertaintyNanos?.let { String.format(Locale.US, "%.3f ns", it) } ?: "--"}",
            "Sat ISB ± Unc (API 30+)" to "${m.satelliteInterSignalBiasNanos?.let { String.format(Locale.US, "%.3f", it) } ?: "--"} ± ${m.satelliteInterSignalBiasUncertaintyNanos?.let { String.format(Locale.US, "%.3f ns", it) } ?: "--"}",
            monospace = true,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            m.stateLabels.forEach { flag -> LabStatusBadge(text = flag, tone = LabTone.INFO) }
        }
    }
}
