package com.example.droidsample.ui.gnsspro

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.gnsspro.GnssExtendedAnalyzer
import com.example.droidsample.gnsspro.GnssMeasurementDecoded
import java.util.Locale

/**
 * Extended GnssPro tab displaying the full [android.location.GnssCapabilities] capability
 * matrix and a detailed [android.location.GnssMeasurement] signal/ADR/multipath/bias decoder card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GnssProExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current.applicationContext
    val analyzer = remember { GnssExtendedAnalyzer(context) }

    val capabilities by analyzer.capabilities.collectAsStateWithLifecycle()
    val measurements by analyzer.measurements.collectAsStateWithLifecycle()
    val isListening by analyzer.isListening.collectAsStateWithLifecycle()

    LaunchedEffect(analyzer) {
        analyzer.refreshCapabilities()
    }

    DisposableEffect(analyzer) {
        onDispose {
            analyzer.stopLiveMeasurements()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = {
                analyzer.refreshCapabilities()
                onShowMessage("Refreshed GnssCapabilities matrix")
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Refresh GNSS Capabilities")
        }

        // GnssCapabilities Matrix Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GnssCapabilities Matrix (API 30+ / 34+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    GnssSupportBadge(supported = capabilities.isSupported)
                }

                if (!capabilities.isSupported) {
                    Text(
                        text = "LocationManager.getGnssCapabilities() requires API 30+. Current API: ${Build.VERSION.SDK_INT}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        capabilities.items.forEach { item ->
                            val containerColor = if (item.supported) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                            val labelColor = if (item.supported) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            AssistChip(
                                onClick = {
                                    onShowMessage("${item.name}: ${item.status} (API ${item.minApi}+)")
                                },
                                label = {
                                    Text(
                                        text = "${item.name}: ${item.status}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = containerColor,
                                    labelColor = labelColor
                                )
                            )
                        }
                    }
                }
            }
        }

        // GnssMeasurement Decoder Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "GnssMeasurement Signal & ADR Decoder",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isListening) "Stop Live" else "Start Live")
                    }

                    FilledTonalButton(
                        onClick = {
                            analyzer.loadSampleMeasurements()
                            onShowMessage("Loaded sample GnssMeasurement frames")
                        }
                    ) {
                        Text("Load Sample")
                    }
                }

                if (measurements.isEmpty()) {
                    Text(
                        text = "No GnssMeasurement frames yet. Tap 'Start Live' outdoors or 'Load Sample' to inspect signal/ADR/multipath/bias decoding.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    measurements.take(10).forEachIndexed { index, m ->
                        if (index > 0) HorizontalDivider()
                        MeasurementDecodedBlock(m)
                    }
                }
            }
        }
    }
}

/** Renders decoded fields and state flags for a single [GnssMeasurementDecoded]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MeasurementDecodedBlock(m: GnssMeasurementDecoded) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${m.constellationLabel} SVID ${m.svid}" +
                    if (m.isSimulated) " (Sample)" else "",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = String.format(Locale.US, "C/N0: %.1f dB-Hz", m.cn0DbHz),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }

        GnssMetricRow(
            "Baseband C/N0 (API 30+)",
            m.basebandCn0DbHz?.let { String.format(Locale.US, "%.1f dB-Hz", it) } ?: "Unavailable"
        )
        GnssMetricRow(
            "Carrier Frequency",
            m.carrierFrequencyHz?.let { String.format(Locale.US, "%.3f MHz", it / 1_000_000f) }
                ?: "Unavailable"
        )
        GnssMetricRow(
            "Pseudorange Rate",
            String.format(Locale.US, "%.2f m/s", m.pseudorangeRateMps)
        )
        GnssMetricRow(
            "Accumulated Delta Range",
            String.format(Locale.US, "%.3f m", m.accumulatedDeltaRangeMeters)
        )
        GnssMetricRow("ADR State", m.accumulatedDeltaRangeStateLabel)
        GnssMetricRow("Multipath Indicator", m.multipathLabel)
        GnssMetricRow(
            "SNR in dB",
            m.snrInDb?.let { String.format(Locale.US, "%.2f dB", it) } ?: "Unavailable"
        )
        GnssMetricRow(
            "Full Inter-Signal Bias (API 30+)",
            m.fullInterSignalBiasNanos?.let { String.format(Locale.US, "%.3f ns", it) }
                ?: "Unavailable"
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            m.stateLabels.forEach { flag ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = flag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/** Displays a key-value row for a GNSS measurement metric. */
@Composable
private fun GnssMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Badge indicating whether a GNSS feature is supported on the device. */
@Composable
private fun GnssSupportBadge(supported: Boolean) {
    Surface(
        color = if (supported) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = if (supported) "SUPPORTED" else "UNSUPPORTED",
            style = MaterialTheme.typography.labelSmall,
            color = if (supported) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            },
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
