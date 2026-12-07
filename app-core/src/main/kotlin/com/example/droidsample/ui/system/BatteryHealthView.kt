package com.example.droidsample.ui.system

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.system.BatterySnapshot
import com.example.droidsample.system.PowerBatteryManager
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone

/**
 * Real-time hardware telemetry dashboard displaying an animated battery level gauge,
 * thermal state, voltage and current readings, power modes, and sticky intent decoder.
 */
@Composable
fun BatteryHealthView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val initialSnapshot = remember { PowerBatteryManager.getBatterySnapshot(context) }
    val batterySnapshot by PowerBatteryManager.observeBattery(context)
        .collectAsStateWithLifecycle(initialValue = initialSnapshot)

    val droid = MaterialTheme.droidColors
    val animatedProgress by animateFloatAsState(
        targetValue = batterySnapshot.percentage / 100f,
        animationSpec = tween(durationMillis = 600),
        label = "BatteryProgress",
    )
    val gaugeColor by animateColorAsState(
        targetValue = when {
            batterySnapshot.isCharging -> droid.success
            batterySnapshot.percentage <= 15 -> MaterialTheme.colorScheme.error
            batterySnapshot.percentage <= 30 -> droid.warning
            else -> MaterialTheme.colorScheme.primary
        },
        label = "GaugeColor",
    )

    LabScrollPage(modifier = modifier) {
        LabSectionCard(
            title = "Battery Telemetry",
            subtitle = batterySnapshot.pluggedSource,
            badge = {
                LabStatusBadge(
                    text = if (batterySnapshot.isCharging) "CHARGING" else "DISCHARGING",
                    tone = if (batterySnapshot.isCharging) LabTone.SUCCESS else LabTone.INFO,
                )
            },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(164.dp)) {
                    CircularProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.outlineVariant,
                        strokeWidth = 14.dp,
                    )
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = gaugeColor,
                        strokeWidth = 14.dp,
                        trackColor = ProgressIndicatorDefaults.circularIndeterminateTrackColor,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${batterySnapshot.percentage}%",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            if (batterySnapshot.isCharging) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = "Charging",
                                    tint = droid.success,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        Text(
                            text = batterySnapshot.pluggedSource,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            LabMetricGrid(
                metrics = listOf(
                    LabMetric("Health", batterySnapshot.health, tone = if (batterySnapshot.health == "Good") LabTone.SUCCESS else LabTone.WARNING),
                    LabMetric("Tech", batterySnapshot.technology, tone = LabTone.PRIMARY),
                    LabMetric("Present", if (batterySnapshot.present) "Yes" else "No", tone = if (batterySnapshot.present) LabTone.INFO else LabTone.ERROR),
                ),
                columns = 3,
            )
        }

        LabMetricCard(
            title = "Hardware Diagnostics",
            metrics = listOf(
                LabMetric("Temp", "${batterySnapshot.temperatureCelsius} °C", Icons.Default.Thermostat, if (batterySnapshot.temperatureCelsius > 40.0) LabTone.WARNING else LabTone.INFO),
                LabMetric("Voltage", "${batterySnapshot.voltageMv} mV", Icons.Default.Bolt, LabTone.PRIMARY),
                LabMetric("Instant", "${batterySnapshot.currentNowUa / 1000} mA", Icons.Default.Power, LabTone.NEUTRAL),
                LabMetric("Average", "${batterySnapshot.currentAverageUa / 1000} mA", Icons.Default.BatteryChargingFull, LabTone.NEUTRAL),
            ),
            columns = 2,
        )

        LabSectionCard(title = "System Power Modes") {
            LabBooleanList(
                "Power Save Mode (Battery Saver)" to batterySnapshot.isPowerSaveMode,
                "Device Idle Mode (Doze Active)" to batterySnapshot.isDeviceIdleMode,
                trueLabel = "ACTIVE",
                falseLabel = "OFF",
            )
        }

        BatteryIntentDecoderCard(batterySnapshot = batterySnapshot)
    }
}

/**
 * Interactive decoder card that parses the live sticky [Intent.ACTION_BATTERY_CHANGED]
 * broadcast and exposes [PowerBatteryManager] unit conversion helpers.
 */
@Composable
private fun BatteryIntentDecoderCard(batterySnapshot: BatterySnapshot) {
    val context = LocalContext.current
    var decodedSnapshot by remember { mutableStateOf<BatterySnapshot?>(null) }
    var selectedHealthCode by remember { mutableIntStateOf(BatteryManager.BATTERY_HEALTH_GOOD) }
    var selectedPluggedCode by remember { mutableIntStateOf(BatteryManager.BATTERY_PLUGGED_USB) }

    val computedPercentage = remember(batterySnapshot.level, batterySnapshot.scale) {
        PowerBatteryManager.calculatePercentage(batterySnapshot.level, batterySnapshot.scale)
    }
    val rawTempTenths = remember(batterySnapshot.temperatureCelsius) {
        (batterySnapshot.temperatureCelsius * 10).toInt()
    }
    val convertedTemp = remember(rawTempTenths) {
        PowerBatteryManager.convertTemperature(rawTempTenths)
    }
    val healthOptions = remember {
        listOf(
            BatteryManager.BATTERY_HEALTH_GOOD to "Good",
            BatteryManager.BATTERY_HEALTH_OVERHEAT to "Overheat",
            BatteryManager.BATTERY_HEALTH_DEAD to "Dead",
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE to "Over Voltage",
            BatteryManager.BATTERY_HEALTH_COLD to "Cold",
        )
    }
    val pluggedOptions = remember {
        listOf(
            0 to "Unplugged",
            BatteryManager.BATTERY_PLUGGED_AC to "AC",
            BatteryManager.BATTERY_PLUGGED_USB to "USB",
            BatteryManager.BATTERY_PLUGGED_WIRELESS to "Wireless",
        )
    }

    LabCollapsibleSection(title = "Sticky Intent & Raw Decoder", initialExpanded = true) {
        LabQuickActions(
            "Parse Sticky Intent" to {
                val stickyIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                decodedSnapshot = PowerBatteryManager.parseBatteryIntent(context, stickyIntent)
            },
            style = LabActionStyle.OUTLINED,
        )
        LabKeyValueList(
            "calculatePercentage(${batterySnapshot.level}, ${batterySnapshot.scale})" to "$computedPercentage%",
            "convertTemperature($rawTempTenths)" to "$convertedTemp °C",
            monospace = true,
        )
        decodedSnapshot?.let { parsed ->
            LabBanner(
                message = "Parsed Snapshot: ${parsed.percentage}% • ${parsed.pluggedSource} • ${parsed.health} • ${parsed.voltageMv} mV",
                tone = LabTone.INFO,
            )
        }
        Text(
            text = "Health Code Decoder: ${PowerBatteryManager.parseHealth(selectedHealthCode)}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
        LabChipSelector(
            options = healthOptions.map { it.first },
            selected = selectedHealthCode,
            onSelect = { selectedHealthCode = it },
            labelProvider = { code -> healthOptions.first { it.first == code }.second },
        )
        Text(
            text = "Plugged Code Decoder: ${PowerBatteryManager.parsePlugged(selectedPluggedCode)}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
        LabChipSelector(
            options = pluggedOptions.map { it.first },
            selected = selectedPluggedCode,
            onSelect = { selectedPluggedCode = it },
            labelProvider = { code -> pluggedOptions.first { it.first == code }.second },
        )
    }
}
