package com.example.droidsample.ui.gnsspro

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.resolveLabToneColors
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
    val capabilities by analyzer.capabilities.collectAsStateWithLifecycle()
    val measurements by analyzer.measurements.collectAsStateWithLifecycle()
    val isListening by analyzer.isListening.collectAsStateWithLifecycle()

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
            "Pseudorange Rate" to String.format(Locale.US, "%.2f m/s", m.pseudorangeRateMps),
            "Accumulated Delta Range" to String.format(Locale.US, "%.3f m", m.accumulatedDeltaRangeMeters),
            "ADR State" to m.accumulatedDeltaRangeStateLabel,
            "Multipath Indicator" to m.multipathLabel,
            "SNR in dB" to (m.snrInDb?.let { String.format(Locale.US, "%.2f dB", it) } ?: "Unavailable"),
            "Full Inter-Signal Bias (API 30+)" to (m.fullInterSignalBiasNanos?.let { String.format(Locale.US, "%.3f ns", it) } ?: "Unavailable"),
            monospace = true,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            m.stateLabels.forEach { flag -> LabStatusBadge(text = flag, tone = LabTone.INFO) }
        }
    }
}
