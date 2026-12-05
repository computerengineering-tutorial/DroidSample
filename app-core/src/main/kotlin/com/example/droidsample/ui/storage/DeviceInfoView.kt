package com.example.droidsample.ui.storage

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.storage.BatteryInfo
import com.example.droidsample.storage.BuildInfo
import com.example.droidsample.storage.CpuInfo
import com.example.droidsample.storage.DeviceInfoProvider
import com.example.droidsample.storage.DisplayInfo
import com.example.droidsample.storage.RamInfo
import com.example.droidsample.storage.StorageCapacityInfo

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

    val refreshAll = {
        specSheet = provider.getDeviceSpecSheet()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Refresh Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = buildInfo.model,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${buildInfo.manufacturer} • Android ${buildInfo.androidRelease} (API ${buildInfo.sdkInt})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = refreshAll) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                }
            }
        }

        // Memory (RAM) Card
        item {
            RamMetricCard(ramInfo = ramInfo)
        }

        // Storage Partition Card
        item {
            StorageMetricCard(storageInfo = storageInfo)
        }

        // Display Specs Card
        item {
            DisplaySpecsCard(displayInfo = displayInfo)
        }

        // CPU & SoC Specs Card
        item {
            CpuSpecsCard(cpuInfo = cpuInfo, buildInfo = buildInfo)
        }

        // Battery Status Card
        item {
            BatteryStatusCard(batteryInfo = batteryInfo)
        }

        // Build & OS Card
        item {
            BuildOsCard(buildInfo = buildInfo)
        }
    }
}

/**
 * Displays system RAM usage and low-memory threshold metrics from [RamInfo].
 */
@Composable
private fun RamMetricCard(ramInfo: RamInfo) {
    HardwareMetricCard(
        icon = Icons.Default.Memory,
        title = "RAM / System Memory",
        status = if (ramInfo.isLowMemory) "LOW MEMORY" else "HEALTHY",
        isWarning = ramInfo.isLowMemory
    ) {
        val totalStr = DeviceInfoProvider.formatBytesToGb(ramInfo.totalMemBytes)
        val usedStr = DeviceInfoProvider.formatBytesToGb(ramInfo.usedMemBytes)
        val availStr = DeviceInfoProvider.formatBytesToGb(ramInfo.availableMemBytes)
        val availMbStr = DeviceInfoProvider.formatBytesToMb(ramInfo.availableMemBytes)
        val thresholdMbStr = DeviceInfoProvider.formatBytesToMb(ramInfo.thresholdBytes)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Used: $usedStr", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text("Free: $availStr", style = MaterialTheme.typography.bodySmall)
            Text("Total: $totalStr", style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (ramInfo.usedPercentage / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${String.format("%.1f", ramInfo.usedPercentage)}% used • Free: $availMbStr • Low-mem threshold: $thresholdMbStr",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Displays primary internal storage capacity metrics from [StorageCapacityInfo].
 */
@Composable
private fun StorageMetricCard(storageInfo: StorageCapacityInfo) {
    HardwareMetricCard(
        icon = Icons.Default.Storage,
        title = "Primary Storage (/data)",
        status = "${String.format("%.1f", storageInfo.usedPercentage)}% Used",
        isWarning = storageInfo.freePercentage < 10.0
    ) {
        val totalStr = DeviceInfoProvider.formatBytesToGb(storageInfo.totalBytes)
        val usedStr = DeviceInfoProvider.formatBytesToGb(storageInfo.usedBytes)
        val freeStr = DeviceInfoProvider.formatBytesToGb(storageInfo.availableBytes)
        val usedMbStr = DeviceInfoProvider.formatBytesToMb(storageInfo.usedBytes)
        val freeMbStr = DeviceInfoProvider.formatBytesToMb(storageInfo.availableBytes)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Used: $usedStr", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text("Free: $freeStr", style = MaterialTheme.typography.bodySmall)
            Text("Total: $totalStr", style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (storageInfo.usedPercentage / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Used: $usedMbStr • Free: $freeMbStr",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Displays screen resolution, density, refresh rate, and HDR capabilities from [DisplayInfo].
 */
@Composable
private fun DisplaySpecsCard(displayInfo: DisplayInfo) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Display & Refresh Rate", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            SpecRow(label = "Resolution", value = "${displayInfo.widthPx} x ${displayInfo.heightPx} px")
            SpecRow(label = "Screen Density", value = "${displayInfo.densityDpi} DPI (${displayInfo.densityScale}x)")
            SpecRow(label = "Refresh Rate", value = "${String.format("%.1f", displayInfo.refreshRateHz)} Hz")
            val hdrText = if (displayInfo.isHdrSupported) {
                "Supported (${displayInfo.hdrCapabilities.joinToString()})"
            } else {
                "SDR Only"
            }
            SpecRow(label = "HDR Modes", value = hdrText)
        }
    }
}

/**
 * Displays processor core count, architecture, ABIs, and board hardware from [CpuInfo] and [BuildInfo].
 */
@Composable
private fun CpuSpecsCard(cpuInfo: CpuInfo, buildInfo: BuildInfo) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DeveloperBoard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Processor & Architecture", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            SpecRow(label = "Cores Available", value = "${cpuInfo.coreCount} Cores")
            SpecRow(label = "CPU Architecture", value = cpuInfo.architecture)
            SpecRow(label = "Supported ABIs", value = cpuInfo.supportedAbis.joinToString())
            SpecRow(label = "Board / Hardware", value = "${buildInfo.board} / ${buildInfo.hardware}")
        }
    }
}

/**
 * Displays battery charge percentage, charging state, health, temperature, and voltage from [BatteryInfo].
 */
@Composable
private fun BatteryStatusCard(batteryInfo: BatteryInfo) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Battery Diagnostics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            SpecRow(label = "Charge Level", value = "${batteryInfo.percentage}%")
            SpecRow(label = "State", value = if (batteryInfo.isCharging) "Charging (${batteryInfo.chargingSource})" else "Discharging")
            SpecRow(label = "Health", value = batteryInfo.health)
            SpecRow(label = "Temperature", value = "${batteryInfo.temperatureCelsius} °C")
            SpecRow(label = "Voltage", value = "${batteryInfo.voltageMv} mV")
        }
    }
}

/**
 * Displays OS release, API level, security patch, and build fingerprint from [BuildInfo].
 */
@Composable
private fun BuildOsCard(buildInfo: BuildInfo) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Android, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("OS & Build Fingerprint", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            SpecRow(label = "Manufacturer", value = buildInfo.manufacturer)
            SpecRow(label = "Brand / Product", value = "${buildInfo.brand} / ${buildInfo.product}")
            SpecRow(label = "Android Release", value = buildInfo.androidRelease)
            SpecRow(label = "API Level", value = buildInfo.sdkInt.toString())
            SpecRow(label = "Security Patch", value = buildInfo.securityPatch)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Fingerprint:\n${buildInfo.fingerprint}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Displays an elevated card with an [icon], [title], [status] chip (highlighted on [isWarning]),
 * and custom [content] for a hardware metric section.
 */
@Composable
private fun HardwareMetricCard(
    icon: ImageVector,
    title: String,
    status: String,
    isWarning: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                AssistChip(
                    onClick = {},
                    label = { Text(status) },
                    colors = if (isWarning) {
                        AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    } else {
                        AssistChipDefaults.assistChipColors()
                    }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

/**
 * Displays a single key-value specification row with a [label] and [value].
 */
@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
