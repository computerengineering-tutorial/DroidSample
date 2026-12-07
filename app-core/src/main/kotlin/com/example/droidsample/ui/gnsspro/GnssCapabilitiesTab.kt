package com.example.droidsample.ui.gnsspro

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.MaterialTheme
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
import com.example.droidsample.gnsspro.AntennaSummary
import com.example.droidsample.gnsspro.GnssCapabilitiesInspector
import com.example.droidsample.gnsspro.GnssConstellation
import com.example.droidsample.gnsspro.GnssHardwareCapabilities
import com.example.droidsample.gnsspro.GnssSignalTypeSummary
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Tab displaying GNSS hardware capabilities, supported signal types, and antenna calibration metadata.
 */
@Composable
internal fun GnssCapabilitiesTab(
    inspector: GnssCapabilitiesInspector,
    modifier: Modifier = Modifier,
) {
    var capabilitiesResult by remember { mutableStateOf<Result<GnssHardwareCapabilities>?>(null) }
    var antennaResult by remember { mutableStateOf<Result<List<AntennaSummary>>?>(null) }
    var selectedConstellation by remember { mutableStateOf<GnssConstellation?>(null) }

    LaunchedEffect(inspector) {
        capabilitiesResult = inspector.inspectCapabilities()
        antennaResult = inspector.inspectAntennaInfos()
    }

    val capabilities = capabilitiesResult?.getOrNull()
    val antennas = antennaResult?.getOrNull()
    val filteredSignalTypes = remember(capabilities, selectedConstellation) {
        val all = capabilities?.supportedSignalTypes.orEmpty()
        if (selectedConstellation == null) all else all.filter { it.constellation == selectedConstellation }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(title = "Inspection Controls", icon = Icons.Default.SatelliteAlt) {
                LabActionRow(
                    listOf(
                        LabAction("Inspect Capabilities", { capabilitiesResult = inspector.inspectCapabilities() }, Icons.Default.Refresh, LabActionStyle.FILLED),
                        LabAction("Inspect Antennas", { antennaResult = inspector.inspectAntennaInfos() }, Icons.Default.SettingsInputAntenna, LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        capabilitiesResult?.exceptionOrNull()?.let { error ->
            item {
                LabBanner(
                    title = "Capability Inspection Failed",
                    message = error.message ?: "Unknown error",
                    tone = LabTone.ERROR,
                    actionLabel = "Retry",
                    onAction = { capabilitiesResult = inspector.inspectCapabilities() },
                )
            }
        }

        if (capabilities != null) {
            item {
                LabMetricCard(
                    title = "GNSS Hardware Overview",
                    icon = Icons.Default.Memory,
                    metrics = listOf(
                        LabMetric("GNSS Hardware", if (capabilities.isAvailable) "Available" else "Unavailable", Icons.Default.SatelliteAlt, if (capabilities.isAvailable) LabTone.SUCCESS else LabTone.ERROR),
                        LabMetric("Signal Types", "${capabilities.supportedSignalTypes.size}", Icons.Default.SignalCellularAlt, LabTone.INFO),
                        LabMetric("Antennas", "${antennas?.size ?: 0}", Icons.Default.SettingsInputAntenna, LabTone.PRIMARY),
                        LabMetric("Android API", "${Build.VERSION.SDK_INT}", Icons.Default.Memory, LabTone.NEUTRAL),
                    ),
                )
            }

            item {
                LabInfoSection(
                    "GNSS Hardware Metadata",
                    "GNSS Available" to if (capabilities.isAvailable) "Yes" else "No",
                    "Hardware Model" to (capabilities.hardwareModelName ?: "Not reported"),
                    "Hardware Year" to (capabilities.hardwareYear?.toString() ?: "Not reported"),
                    "Android API Level" to Build.VERSION.SDK_INT.toString(),
                    icon = Icons.Default.Memory,
                    monospace = true,
                )
            }

            item {
                LabSectionCard(title = "Hardware Capabilities", icon = Icons.Default.Verified) {
                    LabBooleanList(
                        "Raw Measurements" to capabilities.hasMeasurements,
                        "Navigation Messages" to capabilities.hasNavigationMessages,
                        "Antenna Info" to capabilities.hasAntennaInfo,
                        "Power Total (API 34+)" to capabilities.hasPowerTotal,
                        "Single-Shot Fix (API 34+)" to capabilities.hasSingleShotFix,
                        "Geofencing (API 34+)" to capabilities.hasGeofencing,
                        "Low Power Mode (API 34+)" to capabilities.hasLowPowerMode,
                    )
                }
            }

            item {
                SignalTypesCard(
                    signalTypes = capabilities.supportedSignalTypes,
                    filteredSignals = filteredSignalTypes,
                    selectedConstellation = selectedConstellation,
                    onSelectConstellation = { selectedConstellation = it },
                )
            }
        }

        antennaResult?.exceptionOrNull()?.let { error ->
            item {
                LabBanner(
                    title = "Antenna Inspection Failed",
                    message = error.message ?: "Unknown error",
                    tone = LabTone.ERROR,
                    actionLabel = "Retry",
                    onAction = { antennaResult = inspector.inspectAntennaInfos() },
                )
            }
        }

        if (antennas != null) {
            if (antennas.isEmpty()) {
                item {
                    LabEmptyState(
                        icon = Icons.Default.SettingsInputAntenna,
                        title = "GNSS Antenna Calibration (API 30+)",
                        subtitle = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                            "Antenna calibration requires Android 11 (API 30+). Current API level: ${Build.VERSION.SDK_INT}."
                        } else {
                            "No GNSS antenna calibration entries reported by this device (API ${Build.VERSION.SDK_INT})."
                        },
                    )
                }
            } else {
                items(
                    items = antennas,
                    key = { "${it.carrierFrequencyMHz}_${it.phaseCenterOffsetXMm}_${it.phaseCenterOffsetZMm}" },
                ) { antenna -> AntennaSummaryCard(antenna = antenna) }
            }
        }
    }
}

/**
 * Collapsible section filtering and displaying supported GNSS [signalTypes] by constellation.
 */
@Composable
private fun SignalTypesCard(
    signalTypes: List<GnssSignalTypeSummary>,
    filteredSignals: List<GnssSignalTypeSummary>,
    selectedConstellation: GnssConstellation?,
    onSelectConstellation: (GnssConstellation?) -> Unit,
) {
    val availableConstellations = remember(signalTypes) { signalTypes.map { it.constellation }.distinct() }
    LabCollapsibleSection(
        title = "Supported Signal Types (${signalTypes.size})",
        icon = Icons.Default.GraphicEq,
        initialExpanded = true,
        badge = { LabStatusBadge("${filteredSignals.size}", tone = LabTone.INFO) },
    ) {
        if (signalTypes.isEmpty()) {
            Text(
                text = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    "Detailed GnssSignalType enumeration requires Android 14 (API 34+)."
                } else {
                    "No supported GNSS signal types reported."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LabChipSelector(
                options = listOf<GnssConstellation?>(null) + availableConstellations,
                selected = selectedConstellation,
                onSelect = { onSelectConstellation(if (selectedConstellation == it && it != null) null else it) },
                labelProvider = { c ->
                    if (c == null) "All (${signalTypes.size})" else "${c.name} (${signalTypes.count { it.constellation == c }})"
                },
                scrollable = true,
            )
            filteredSignals.forEach { signal ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${signal.constellation.name} · ${signal.codeType}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    LabStatusBadge(
                        text = String.format(Locale.US, "%.3f MHz", signal.carrierFrequencyHz / 1_000_000.0),
                        tone = LabTone.PRIMARY,
                    )
                }
            }
        }
    }
}

/**
 * Card displaying carrier frequency, phase center offset, and PCV/gain details for a GNSS [antenna].
 */
@Composable
private fun AntennaSummaryCard(antenna: AntennaSummary) {
    val rows = buildList {
        add("Phase Center Offset X" to String.format(Locale.US, "%.3f ± %.3f mm", antenna.phaseCenterOffsetXMm, antenna.phaseCenterOffsetXUncertaintyMm))
        add("Phase Center Offset Y" to String.format(Locale.US, "%.3f ± %.3f mm", antenna.phaseCenterOffsetYMm, antenna.phaseCenterOffsetYUncertaintyMm))
        add("Phase Center Offset Z" to String.format(Locale.US, "%.3f ± %.3f mm", antenna.phaseCenterOffsetZMm, antenna.phaseCenterOffsetZUncertaintyMm))
        add("PCV Corrections" to if (antenna.hasPhaseCenterVariationCorrections) "Available" else "None")
        if (antenna.hasPhaseCenterVariationCorrections) {
            add("PCV Δθ / Δφ" to String.format(Locale.US, "%.1f° / %.1f°", antenna.phaseCenterVariationDeltaThetaDeg ?: 0.0, antenna.phaseCenterVariationDeltaPhiDeg ?: 0.0))
            add("PCV Grid Size" to "${antenna.phaseCenterVariationGridRows ?: 0} × ${antenna.phaseCenterVariationGridCols ?: 0}")
            antenna.phaseCenterVariationMeanCorrectionMm?.let { add("PCV Mean Correction" to String.format(Locale.US, "%.4f mm", it)) }
        }
        add("Signal Gain Corrections" to if (antenna.hasSignalGainCorrections) "Available" else "None")
        if (antenna.hasSignalGainCorrections) {
            add("Gain Δθ / Δφ" to String.format(Locale.US, "%.1f° / %.1f°", antenna.signalGainDeltaThetaDeg ?: 0.0, antenna.signalGainDeltaPhiDeg ?: 0.0))
            add("Gain Grid Size" to "${antenna.signalGainGridRows ?: 0} × ${antenna.signalGainGridCols ?: 0}")
            antenna.signalGainMeanDb?.let { add("Gain Mean" to String.format(Locale.US, "%.4f dB", it)) }
        }
    }
    LabSectionCard(
        title = String.format(Locale.US, "Carrier: %.3f MHz", antenna.carrierFrequencyMHz),
        icon = Icons.Default.SettingsInputAntenna,
    ) {
        LabKeyValueList(items = rows, monospace = true)
    }
}
