package com.example.droidsample.ui.telephony

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephony.CellScanResult
import com.example.droidsample.telephony.CellTowerData
import com.example.droidsample.telephony.CellType
import com.example.droidsample.telephony.CellularDataState
import com.example.droidsample.telephony.CellularServiceState
import com.example.droidsample.telephony.CellularSignalInfo
import com.example.droidsample.telephony.NetworkGeneration
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Displays real-time cellular signal strength, radio connection parameters, and a scannable list of visible cell towers.
 */
@Composable
fun CellularSignalView(
    signalInfo: CellularSignalInfo,
    scanResult: CellScanResult,
    isScanning: Boolean,
    onScanTowers: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LabTabPage(modifier = modifier) {
        item { SignalStrengthHeaderCard(signalInfo) }
        item { CellularParametersCard(signalInfo) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CellTower, contentDescription = "Cell Towers", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Visible Cell Towers (${scanResult.towers.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Button(onClick = onScanTowers, enabled = !isScanning) {
                    if (isScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Scan", modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan")
                }
            }
        }

        if (!scanResult.hasLocationPermission) {
            item {
                LabBanner(
                    title = "Fine Location Required for Towers",
                    message = "Android strictly requires ACCESS_FINE_LOCATION to inspect physical cell tower identities (PCI, TAC, CI) to prevent physical geolocation leakage.",
                    tone = LabTone.ERROR,
                    actionLabel = "Grant Location",
                    onAction = onRequestLocationPermission,
                )
            }
        } else if (!scanResult.isLocationEnabled) {
            item {
                LabBanner(
                    message = "Device Location services are disabled. Please turn on Location in Settings to query cell towers.",
                    tone = LabTone.WARNING,
                )
            }
        } else if (scanResult.towers.isEmpty() && !isScanning) {
            item {
                LabEmptyState(
                    icon = Icons.Default.NetworkCell,
                    title = "No Nearby Cell Towers Returned",
                    subtitle = "Tap 'Scan' to trigger a radio tower update, or verify device cellular signal.",
                )
            }
        }

        if (!scanResult.errorMessage.isNullOrBlank()) {
            item {
                LabBanner(
                    title = "Cell Scan Warning",
                    message = scanResult.errorMessage,
                    tone = LabTone.WARNING,
                )
            }
        }

        items(scanResult.towers) { tower -> CellTowerCard(tower) }
    }
}

/**
 * Card displaying the operator name, network type, generation badge, and a signal level progress bar.
 */
@Composable
private fun SignalStrengthHeaderCard(signalInfo: CellularSignalInfo) {
    LabSectionCard(
        title = signalInfo.operatorName,
        subtitle = signalInfo.networkType,
        icon = Icons.Default.SignalCellularAlt,
        badge = { LabStatusBadge(signalInfo.networkGeneration.displayName, tone = generationTone(signalInfo.networkGeneration)) },
    ) {
        LabMetricGrid(
            metrics = listOf(
                LabMetric("Level", "${signalInfo.level}/4 (${signalInfo.signalPercent}%)", tone = signalTone(signalInfo.level)),
                LabMetric("Strength", signalInfo.dbmFormatted, tone = LabTone.PRIMARY),
            ),
        )
        LinearProgressIndicator(
            progress = { signalInfo.level / 4f },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = signalColor(signalInfo.level),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

/**
 * Card showing cellular service/data states, roaming status, operator PLMN, and ASU signal level.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CellularParametersCard(signalInfo: CellularSignalInfo) {
    LabSectionCard(title = "Cellular Radio & Connection") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LabStatusBadge(
                "Service: ${signalInfo.serviceState.label}",
                tone = if (signalInfo.serviceState == CellularServiceState.IN_SERVICE) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
            LabStatusBadge(
                "Mobile Data: ${signalInfo.dataState.label}",
                tone = if (signalInfo.dataState == CellularDataState.CONNECTED) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
            if (signalInfo.isRoaming) LabStatusBadge("Roaming: Active", tone = LabTone.WARNING)
            LabStatusBadge(
                if (signalInfo.isMetered) "Metered" else "Unmetered",
                tone = if (signalInfo.isMetered) LabTone.WARNING else LabTone.SUCCESS,
            )
        }
        HorizontalDivider()
        LabKeyValueList(
            "Operator PLMN (MCC+MNC)" to signalInfo.operatorNumeric.ifEmpty { "N/A" },
            "Signal ASU Level" to "${signalInfo.asuLevel}",
            monospace = true,
        )
    }
}

/**
 * Card presenting a single cell tower's registration status, RSRP, identifiers (PCI, TAC/LAC, CI/NCI), and radio metrics.
 */
@Composable
private fun CellTowerCard(tower: CellTowerData) {
    LabSectionCard(
        title = tower.displayTitle,
        subtitle = if (tower.isRegistered) "Registered Serving Cell" else "Neighbor Cell",
        tone = if (tower.isRegistered) LabTone.SUCCESS else LabTone.INFO,
        badge = {
            LabStatusBadge(tower.cellType.name, tone = cellTypeTone(tower.cellType))
            LabStatusBadge(tower.rsrpFormatted, tone = signalTone(tower.signalLevel))
        },
    ) {
        LabKeyValueList(
            *buildList {
                add("PLMN (MCC-MNC)" to (tower.mccMncString ?: "N/A"))
                add("PCI (Physical ID)" to tower.pciFormatted)
                add("TAC / LAC" to tower.tacFormatted)
                add("Cell ID (CI/NCI)" to tower.ciFormatted)
                add("Channel (EARFCN)" to (tower.earfcnOrArfcn?.toString() ?: "N/A"))
                add("RSRP (Raw dBm)" to (tower.rsrpDbm?.let { "$it dBm" } ?: "N/A"))
                if (tower.rsrqDb != null) add("RSRQ" to tower.rsrqFormatted)
                if (tower.rssnrDb != null) add("RSSNR (SINR)" to tower.rssnrFormatted)
                if (tower.bandwidthKhz != null) add("Bandwidth" to "${tower.bandwidthKhz / 1000} MHz")
                add("Observed At" to LabFormatters.formatTimestamp(tower.timestampMillis))
            }.toTypedArray(),
            monospace = true,
        )
    }
}

/**
 * Maps a [CellType] radio technology to a semantic [LabTone].
 */
private fun cellTypeTone(cellType: CellType): LabTone = when (cellType) {
    CellType.NR -> LabTone.PRIMARY
    CellType.LTE -> LabTone.INFO
    CellType.WCDMA, CellType.TDSCDMA -> LabTone.WARNING
    CellType.GSM, CellType.CDMA, CellType.UNKNOWN -> LabTone.NEUTRAL
}

/**
 * Maps a [NetworkGeneration] badge to a semantic [LabTone].
 */
private fun generationTone(gen: NetworkGeneration): LabTone = when (gen) {
    NetworkGeneration.GEN_5G -> LabTone.PRIMARY
    NetworkGeneration.GEN_4G -> LabTone.INFO
    NetworkGeneration.GEN_3G -> LabTone.WARNING
    NetworkGeneration.GEN_2G, NetworkGeneration.UNKNOWN -> LabTone.NEUTRAL
}

/**
 * Maps a 0–4 cellular signal [level] to a semantic [LabTone].
 */
private fun signalTone(level: Int): LabTone = when (level) {
    4, 3 -> LabTone.SUCCESS
    2 -> LabTone.WARNING
    1, 0 -> LabTone.ERROR
    else -> LabTone.NEUTRAL
}

/**
 * Maps a 0–4 cellular signal [level] to a theme-aware indicator [Color].
 */
@Composable
private fun signalColor(level: Int): Color {
    val droid = MaterialTheme.droidColors
    return when (level) {
        4, 3 -> droid.success
        2 -> droid.warning
        else -> MaterialTheme.colorScheme.error
    }
}
