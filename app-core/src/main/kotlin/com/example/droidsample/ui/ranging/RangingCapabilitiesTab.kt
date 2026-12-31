package com.example.droidsample.ui.ranging

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.ranging.CsCapabilityInfo
import com.example.droidsample.ranging.RangingLabManager
import com.example.droidsample.ranging.RangingTech
import com.example.droidsample.ranging.RttCapabilityInfo
import com.example.droidsample.ranging.TechAvailability
import com.example.droidsample.ranging.UwbCapabilityInfo
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone

/**
 * Displays Android 16 `RangingCapabilities` availability for `UWB`, `BLE_CS`, `BLE_RSSI`,
 * and `WIFI_NAN_RTT`, plus hardware-specific capability details and a refresh trigger.
 */
@Composable
fun RangingCapabilitiesTab(
    manager: RangingLabManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot by manager.capabilitiesState.collectAsState()

    LaunchedEffect(manager) { manager.refreshCapabilities() }

    val enabledCount = RangingTech.entries.count { snapshot.availability[it] == TechAvailability.ENABLED }

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = if (snapshot.isApi36Supported) "RangingManager (API 36+)" else "Compatibility Mode (API < 36)",
            subtitle = snapshot.statusMessage,
            icon = Icons.Default.Sensors,
            columns = 3,
            badge = {
                LabStatusBadge(
                    text = if (snapshot.isApi36Supported) "API 36+" else "Legacy",
                    tone = if (snapshot.isApi36Supported) LabTone.SUCCESS else LabTone.WARNING,
                )
            },
            metrics = listOf(
                LabMetric("Enabled Techs", "$enabledCount / ${RangingTech.entries.size}", Icons.Default.Radar, if (enabledCount > 0) LabTone.SUCCESS else LabTone.NEUTRAL),
                LabMetric("UWB", (snapshot.availability[RangingTech.UWB] ?: TechAvailability.UNKNOWN).label, tone = availabilityTone(snapshot.availability[RangingTech.UWB] ?: TechAvailability.UNKNOWN)),
                LabMetric("BLE CS", (snapshot.availability[RangingTech.BLE_CS] ?: TechAvailability.UNKNOWN).label, tone = availabilityTone(snapshot.availability[RangingTech.BLE_CS] ?: TechAvailability.UNKNOWN)),
            ),
        )

        LabActionRow(
            buildList {
                add(
                    LabAction("Refresh Capabilities", {
                        manager.refreshCapabilities()
                        onShowMessage("Refreshed ranging capabilities")
                    }, Icons.Default.Refresh),
                )
                if (snapshot.isApi36Supported) {
                    add(
                        LabAction("Unregister", {
                            manager.unregisterCapabilities()
                            onShowMessage("Unregistered capabilities callback")
                        }, style = LabActionStyle.OUTLINED),
                    )
                }
            },
        )

        LabSectionCard(title = "Technology Availability", icon = Icons.Default.Radar) {
            RangingTech.entries.forEachIndexed { index, tech ->
                val state = snapshot.availability[tech] ?: TechAvailability.UNKNOWN
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(tech.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(tech.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LabStatusBadge(text = state.label, tone = availabilityTone(state))
                }
                if (index < RangingTech.entries.lastIndex) HorizontalDivider()
            }
            HorizontalDivider()
            LabKeyValueRow(
                label = "Last Updated",
                value = LabFormatters.formatTimestamp(snapshot.lastUpdatedMillis),
                monospace = true,
            )
        }

        UwbDetailsCard(uwb = snapshot.uwb)

        val cs: CsCapabilityInfo? = snapshot.cs
        val rtt: RttCapabilityInfo? = snapshot.rtt
        LabSectionCard(
            title = "BLE CS & Wi-Fi NAN RTT Capabilities",
            icon = Icons.Default.Settings,
        ) {
            LabKeyValueRow(
                label = "BleCsRangingCapabilities",
                value = if (cs != null) {
                    "Security levels: ${cs.supportedSecurityLevels.ifEmpty { setOf("None") }.joinToString(", ")}"
                } else {
                    "Unavailable"
                },
                monospace = true,
            )
            if (rtt != null) {
                LabBooleanRow(
                    label = "RTT Periodic HW Feature",
                    enabled = rtt.hasPeriodicRangingHardwareFeature,
                    trueLabel = "Supported",
                    falseLabel = "Not Supported",
                )
            } else {
                LabKeyValueRow(
                    label = "RttRangingCapabilities",
                    value = "Unavailable",
                )
            }
        }
    }
}

/**
 * Displays detailed `UwbRangingCapabilities` fields including channels, config IDs, and feature flags.
 */
@Composable
private fun UwbDetailsCard(uwb: UwbCapabilityInfo?) {
    LabSectionCard(title = "UwbRangingCapabilities", icon = Icons.Default.Sensors) {
        if (uwb == null) {
            LabBanner("No UWB capability details reported.", tone = LabTone.NEUTRAL)
        } else {
            val detailRows = buildList {
                add("Supported Channels" to uwb.supportedChannels.ifEmpty { listOf("None") }.joinToString(", "))
                if (uwb.supportedConfigIds.isNotEmpty()) add("Config IDs" to uwb.supportedConfigIds.joinToString(", "))
                if (uwb.supportedPreambleIndexes.isNotEmpty()) add("Preamble Indexes" to uwb.supportedPreambleIndexes.joinToString(", "))
                if (uwb.supportedSlotDurations.isNotEmpty()) add("Slot Durations (ms)" to uwb.supportedSlotDurations.joinToString(", "))
                add("Notification Configs" to uwb.supportedNotificationConfigurations.ifEmpty { listOf("None") }.joinToString(", "))
                add("Update Rates" to uwb.supportedRangingUpdateRates.ifEmpty { listOf("None") }.joinToString(", "))
                uwb.minimumRangingIntervalMs?.let { add("Min Ranging Interval" to "$it ms") }
            }
            LabKeyValueList(items = detailRows, monospace = true)
            HorizontalDivider()
            LabBooleanList(
                "Distance" to uwb.isDistanceSupported,
                "Azimuth AoA" to uwb.isAzimuthSupported,
                "Elevation AoA" to uwb.isElevationSupported,
                "Interval Reconfigure" to uwb.isRangingIntervalReconfigureSupported,
                "Background Ranging" to uwb.isBackgroundRangingSupported,
                trueLabel = "Yes",
                falseLabel = "No",
            )
        }
    }
}

/**
 * Maps a [TechAvailability] status to a semantic [LabTone].
 */
private fun availabilityTone(state: TechAvailability): LabTone = when (state) {
    TechAvailability.ENABLED -> LabTone.SUCCESS
    TechAvailability.NOT_SUPPORTED, TechAvailability.UNKNOWN -> LabTone.NEUTRAL
    TechAvailability.DISABLED_USER,
    TechAvailability.DISABLED_REGULATORY,
    TechAvailability.DISABLED_USER_RESTRICTIONS -> LabTone.ERROR
}
