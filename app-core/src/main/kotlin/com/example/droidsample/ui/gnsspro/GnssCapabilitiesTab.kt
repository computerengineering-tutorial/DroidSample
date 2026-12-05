package com.example.droidsample.ui.gnsspro

import android.os.Build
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.gnsspro.AntennaSummary
import com.example.droidsample.gnsspro.GnssCapabilitiesInspector
import com.example.droidsample.gnsspro.GnssConstellation
import com.example.droidsample.gnsspro.GnssHardwareCapabilities
import com.example.droidsample.gnsspro.GnssSignalTypeSummary
import java.util.Locale

/**
 * Tab displaying GNSS hardware capabilities, supported signal types, and antenna metadata.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GnssCapabilitiesTab(
    inspector: GnssCapabilitiesInspector,
    modifier: Modifier = Modifier
) {
    var capabilitiesResult by remember { mutableStateOf<Result<GnssHardwareCapabilities>?>(null) }
    var antennaResult by remember { mutableStateOf<Result<List<AntennaSummary>>?>(null) }
    var selectedConstellation by remember { mutableStateOf<GnssConstellation?>(null) }

    fun refreshAll() {
        capabilitiesResult = inspector.inspectCapabilities()
        antennaResult = inspector.inspectAntennaInfos()
    }

    LaunchedEffect(inspector) {
        refreshAll()
    }

    val capabilities = capabilitiesResult?.getOrNull()
    val filteredSignalTypes = remember(capabilities, selectedConstellation) {
        val all = capabilities?.supportedSignalTypes.orEmpty()
        if (selectedConstellation == null) all else all.filter { it.constellation == selectedConstellation }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { capabilitiesResult = inspector.inspectCapabilities() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Inspect Capabilities")
                }
                OutlinedButton(
                    onClick = { antennaResult = inspector.inspectAntennaInfos() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.SettingsInputAntenna,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Inspect Antennas")
                }
            }
        }

        capabilitiesResult?.exceptionOrNull()?.let { error ->
            item {
                ErrorCard(
                    title = "Capability Inspection Failed",
                    message = error.message ?: "Unknown error",
                    onRetry = { capabilitiesResult = inspector.inspectCapabilities() }
                )
            }
        }

        if (capabilities != null) {
            item {
                HardwareOverviewCard(capabilities = capabilities)
            }

            item {
                CapabilityFlagsCard(capabilities = capabilities)
            }

            item {
                SignalTypesHeaderCard(
                    signalTypes = capabilities.supportedSignalTypes,
                    selectedConstellation = selectedConstellation,
                    onSelectConstellation = { selectedConstellation = it }
                )
            }

            if (filteredSignalTypes.isNotEmpty()) {
                items(
                    items = filteredSignalTypes,
                    key = { "${it.constellation}_${it.carrierFrequencyHz}_${it.codeType}" }
                ) { signal ->
                    SignalTypeRowCard(signal = signal)
                }
            }
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = "GNSS Antenna Calibration (API 30+)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        antennaResult?.exceptionOrNull()?.let { error ->
            item {
                ErrorCard(
                    title = "Antenna Inspection Failed",
                    message = error.message ?: "Unknown error",
                    onRetry = { antennaResult = inspector.inspectAntennaInfos() }
                )
            }
        }

        val antennas = antennaResult?.getOrNull()
        if (antennas != null) {
            if (antennas.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                                    "Antenna calibration requires Android 11 (API 30+)."
                                } else {
                                    "No GNSS antenna calibration entries reported by this device."
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Current API level: ${Build.VERSION.SDK_INT}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(
                    items = antennas,
                    key = { "${it.carrierFrequencyMHz}_${it.phaseCenterOffsetXMm}_${it.phaseCenterOffsetZMm}" }
                ) { antenna ->
                    AntennaSummaryCard(antenna = antenna)
                }
            }
        }
    }
}

/**
 * Card summarizing GNSS hardware availability, model name, hardware year, and Android API level.
 */
@Composable
private fun HardwareOverviewCard(capabilities: GnssHardwareCapabilities) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "GNSS Hardware Metadata",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            KeyValueRow(
                label = "GNSS Available",
                value = if (capabilities.isAvailable) "Yes" else "No"
            )
            KeyValueRow(
                label = "Hardware Model",
                value = capabilities.hardwareModelName ?: "Not reported"
            )
            KeyValueRow(
                label = "Hardware Year",
                value = capabilities.hardwareYear?.toString() ?: "Not reported"
            )
            KeyValueRow(
                label = "Android API Level",
                value = Build.VERSION.SDK_INT.toString()
            )
        }
    }
}

/**
 * Card displaying boolean GNSS hardware capability flags reported by [capabilities].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapabilityFlagsCard(capabilities: GnssHardwareCapabilities) {
    val flags = listOf(
        "Raw Measurements" to capabilities.hasMeasurements,
        "Navigation Messages" to capabilities.hasNavigationMessages,
        "Antenna Info" to capabilities.hasAntennaInfo,
        "Power Total (API 34+)" to capabilities.hasPowerTotal,
        "Single-Shot Fix (API 34+)" to capabilities.hasSingleShotFix,
        "Geofencing (API 34+)" to capabilities.hasGeofencing,
        "Low Power Mode (API 34+)" to capabilities.hasLowPowerMode
    )

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Hardware Capabilities",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                flags.forEach { (label, supported) ->
                    AssistChip(
                        onClick = {},
                        label = { Text(label) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (supported) Icons.Default.Check else Icons.Default.Close,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (supported) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            labelColor = if (supported) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    )
                }
            }
        }
    }
}

/**
 * Header card with constellation filter controls for supported GNSS [signalTypes].
 */
@Composable
private fun SignalTypesHeaderCard(
    signalTypes: List<GnssSignalTypeSummary>,
    selectedConstellation: GnssConstellation?,
    onSelectConstellation: (GnssConstellation?) -> Unit
) {
    val availableConstellations = remember(signalTypes) {
        signalTypes.map { it.constellation }.distinct()
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Supported Signal Types (${signalTypes.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (signalTypes.isEmpty()) {
                Text(
                    text = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        "Detailed GnssSignalType enumeration requires Android 14 (API 34+)."
                    } else {
                        "No supported GNSS signal types reported."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedConstellation == null,
                        onClick = { onSelectConstellation(null) },
                        label = { Text("All (${signalTypes.size})") }
                    )
                    availableConstellations.forEach { constellation ->
                        val count = signalTypes.count { it.constellation == constellation }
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
    }
}

/**
 * Card displaying a single GNSS [signal] constellation, code type, and carrier frequency in MHz.
 */
@Composable
private fun SignalTypeRowCard(signal: GnssSignalTypeSummary) {
    val mhz = signal.carrierFrequencyHz / 1_000_000.0
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = signal.constellation.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Code: ${signal.codeType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = String.format(Locale.US, "%.3f MHz", mhz),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Card displaying carrier frequency and phase center offset details for a GNSS [antenna].
 */
@Composable
private fun AntennaSummaryCard(antenna: AntennaSummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = String.format(Locale.US, "Carrier: %.3f MHz", antenna.carrierFrequencyMHz),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            KeyValueRow(
                label = "Phase Center Offset X",
                value = String.format(
                    Locale.US,
                    "%.3f ± %.3f mm",
                    antenna.phaseCenterOffsetXMm,
                    antenna.phaseCenterOffsetXUncertaintyMm
                )
            )
            KeyValueRow(
                label = "Phase Center Offset Y",
                value = String.format(
                    Locale.US,
                    "%.3f ± %.3f mm",
                    antenna.phaseCenterOffsetYMm,
                    antenna.phaseCenterOffsetYUncertaintyMm
                )
            )
            KeyValueRow(
                label = "Phase Center Offset Z",
                value = String.format(
                    Locale.US,
                    "%.3f ± %.3f mm",
                    antenna.phaseCenterOffsetZMm,
                    antenna.phaseCenterOffsetZUncertaintyMm
                )
            )
            KeyValueRow(
                label = "PCV Corrections",
                value = if (antenna.hasPhaseCenterVariationCorrections) "Available" else "None"
            )
            if (antenna.hasPhaseCenterVariationCorrections) {
                KeyValueRow(
                    label = "PCV Δθ / Δφ",
                    value = String.format(
                        Locale.US,
                        "%.1f° / %.1f°",
                        antenna.phaseCenterVariationDeltaThetaDeg ?: 0.0,
                        antenna.phaseCenterVariationDeltaPhiDeg ?: 0.0
                    )
                )
                antenna.phaseCenterVariationMeanCorrectionMm?.let { mean ->
                    KeyValueRow(
                        label = "PCV Mean Correction",
                        value = String.format(Locale.US, "%.4f mm", mean)
                    )
                }
            }
            KeyValueRow(
                label = "Signal Gain Corrections",
                value = if (antenna.hasSignalGainCorrections) "Available" else "None"
            )
        }
    }
}

/**
 * Error card displaying a failure [title], [message], and retry action.
 */
@Composable
private fun ErrorCard(
    title: String,
    message: String,
    onRetry: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Button(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}
