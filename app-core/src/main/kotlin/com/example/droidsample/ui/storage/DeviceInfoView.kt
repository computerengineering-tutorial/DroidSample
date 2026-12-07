package com.example.droidsample.ui.storage

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.storage.DeviceInfoProvider
import com.example.droidsample.ui.common.LabCodeBlock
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
 * Displays device hardware, RAM, storage, battery, and build specifications with a refresh action.
 */
@Composable
fun DeviceInfoView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val provider = remember { DeviceInfoProvider(context) }
    var specSheet by remember { mutableStateOf(provider.getDeviceSpecSheet()) }
    val buildInfo = specSheet.buildInfo
    val cpuInfo = specSheet.cpuInfo
    val ramInfo = specSheet.ramInfo
    val storageInfo = specSheet.storageInfo
    val displayInfo = specSheet.displayInfo
    val batteryInfo = specSheet.batteryInfo

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = buildInfo.model,
                subtitle = "${buildInfo.manufacturer} • Android ${buildInfo.androidRelease} (API ${buildInfo.sdkInt})",
                icon = Icons.Default.PhoneAndroid,
                metrics = listOf(
                    LabMetric("RAM Used", "${String.format(Locale.US, "%.1f", ramInfo.usedPercentage)}%", Icons.Default.Memory, if (ramInfo.isLowMemory) LabTone.ERROR else LabTone.SUCCESS),
                    LabMetric("Storage Used", "${String.format(Locale.US, "%.1f", storageInfo.usedPercentage)}%", Icons.Default.Storage, if (storageInfo.freePercentage < 10.0) LabTone.WARNING else LabTone.INFO),
                    LabMetric("Battery", "${batteryInfo.percentage}%", Icons.Default.BatteryChargingFull, if (batteryInfo.isCharging) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("CPU Cores", "${cpuInfo.coreCount}", Icons.Default.DeveloperBoard, LabTone.PRIMARY),
                ),
                headerAction = {
                    IconButton(onClick = { specSheet = provider.getDeviceSpecSheet() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        }

        item {
            LabSectionCard(
                title = "RAM / System Memory",
                icon = Icons.Default.Memory,
                badge = { LabStatusBadge(if (ramInfo.isLowMemory) "LOW MEMORY" else "HEALTHY", if (ramInfo.isLowMemory) LabTone.ERROR else LabTone.SUCCESS) },
            ) {
                LabKeyValueList(
                    "Used / Free / Total" to "${DeviceInfoProvider.formatBytesToGb(ramInfo.usedMemBytes)} / ${DeviceInfoProvider.formatBytesToGb(ramInfo.availableMemBytes)} / ${DeviceInfoProvider.formatBytesToGb(ramInfo.totalMemBytes)}",
                    "Low-Mem Threshold" to DeviceInfoProvider.formatBytesToMb(ramInfo.thresholdBytes),
                )
                LinearProgressIndicator(
                    progress = { (ramInfo.usedPercentage / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "${String.format(Locale.US, "%.1f", ramInfo.usedPercentage)}% used • Free: ${DeviceInfoProvider.formatBytesToMb(ramInfo.availableMemBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            LabSectionCard(
                title = "Primary Storage (/data)",
                icon = Icons.Default.Storage,
                badge = { LabStatusBadge("${String.format(Locale.US, "%.1f", storageInfo.usedPercentage)}% Used", if (storageInfo.freePercentage < 10.0) LabTone.ERROR else LabTone.INFO) },
            ) {
                LabKeyValueList(
                    "Used / Free / Total" to "${DeviceInfoProvider.formatBytesToGb(storageInfo.usedBytes)} / ${DeviceInfoProvider.formatBytesToGb(storageInfo.availableBytes)} / ${DeviceInfoProvider.formatBytesToGb(storageInfo.totalBytes)}",
                    "Detail (MB)" to "Used ${DeviceInfoProvider.formatBytesToMb(storageInfo.usedBytes)} • Free ${DeviceInfoProvider.formatBytesToMb(storageInfo.availableBytes)}",
                )
                LinearProgressIndicator(
                    progress = { (storageInfo.usedPercentage / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item {
            val hdrText = if (displayInfo.isHdrSupported) "Supported (${displayInfo.hdrCapabilities.joinToString()})" else "SDR Only"
            LabInfoSection(
                "Display & Refresh Rate",
                "Resolution" to "${displayInfo.widthPx} x ${displayInfo.heightPx} px",
                "Screen Density" to "${displayInfo.densityDpi} DPI (${displayInfo.densityScale}x)",
                "Refresh Rate" to "${String.format(Locale.US, "%.1f", displayInfo.refreshRateHz)} Hz",
                "HDR Modes" to hdrText,
                icon = Icons.Default.Smartphone,
            )
        }

        item {
            LabInfoSection(
                "Processor & Architecture",
                "Cores Available" to "${cpuInfo.coreCount} Cores",
                "CPU Architecture" to cpuInfo.architecture,
                "Supported ABIs" to cpuInfo.supportedAbis.joinToString(),
                "Board / Hardware" to "${buildInfo.board} / ${buildInfo.hardware}",
                icon = Icons.Default.DeveloperBoard,
            )
        }

        item {
            LabInfoSection(
                "Battery Diagnostics",
                "Charge Level" to "${batteryInfo.percentage}%",
                "State" to if (batteryInfo.isCharging) "Charging (${batteryInfo.chargingSource})" else "Discharging",
                "Health" to batteryInfo.health,
                "Temperature" to "${batteryInfo.temperatureCelsius} °C",
                "Voltage" to "${batteryInfo.voltageMv} mV",
                icon = Icons.Default.BatteryChargingFull,
            )
        }

        item {
            LabSectionCard(title = "OS & Build Fingerprint", icon = Icons.Default.Android) {
                LabKeyValueList(
                    "Manufacturer" to buildInfo.manufacturer,
                    "Brand / Product" to "${buildInfo.brand} / ${buildInfo.product}",
                    "Android Release" to buildInfo.androidRelease,
                    "API Level" to buildInfo.sdkInt.toString(),
                    "Security Patch" to buildInfo.securityPatch,
                )
                LabCodeBlock(text = buildInfo.fingerprint, title = "Fingerprint")
            }
        }
    }
}
