package com.example.droidsample.ui.connectivity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.connectivity.BleDiscoveredDevice
import com.example.droidsample.connectivity.BleParsedScanRecord
import com.example.droidsample.connectivity.BleScanMode
import com.example.droidsample.connectivity.BleScanRecordParser
import com.example.droidsample.connectivity.BleScannerManager
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabDropdownSelector
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabMultiChipSelector
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import java.util.UUID

/** Displays the BLE scanner UI with name/MAC filtering, scan mode selection, and discovered peripheral cards. */
@Composable
fun BleScannerView(
    scannerManager: BleScannerManager,
    onConnectDevice: (BleDiscoveredDevice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isScanning by scannerManager.isScanning.collectAsState()
    val scanResults by scannerManager.scanResults.collectAsState()
    val errorMessage by scannerManager.errorMessage.collectAsState()
    val activeFilterSummary by scannerManager.activeFilterSummary.collectAsState()
    val activeSettingsSummary by scannerManager.activeSettingsSummary.collectAsState()

    var nameFilter by remember { mutableStateOf("") }
    var uuid16FilterHex by remember { mutableStateOf("") }
    var rawPayloadHex by remember { mutableStateOf("02 01 06 03 03 E0 FF 09 09 44 72 6F 69 64 42 4C 45") }
    var parsedPreview by remember { mutableStateOf<BleParsedScanRecord?>(null) }
    var selectedMode by remember { mutableStateOf(BleScanMode.BALANCED) }
    var autoBatchEnabled by remember { mutableStateOf(false) }
    var allPhyEnabled by remember { mutableStateOf(false) }

    val resolvedServiceFilter: UUID? = remember(uuid16FilterHex) {
        val cleaned = uuid16FilterHex.trim().removePrefix("0x").removePrefix("0X")
        cleaned.toIntOrNull(16)?.let { BleScanRecordParser.from16BitUuid(it) }
    }

    val filteredList = remember(scanResults, nameFilter) {
        if (nameFilter.isBlank()) scanResults.sortedByDescending { it.rssi }
        else scanResults.filter {
            it.name.contains(nameFilter, ignoreCase = true) ||
                it.address.contains(nameFilter, ignoreCase = true)
        }.sortedByDescending { it.rssi }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "BLE Scanner Overview",
                icon = Icons.AutoMirrored.Filled.BluetoothSearching,
                columns = 3,
                metrics = listOf(
                    LabMetric("State", if (isScanning) "SCANNING" else "IDLE", tone = if (isScanning) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Found", "${filteredList.size}", tone = if (filteredList.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Mode", selectedMode.name, tone = LabTone.PRIMARY),
                ),
            )
        }

        item {
            LabSectionCard(title = "Scan Controls & Filters") {
                LabTextField(nameFilter, { nameFilter = it }, "Search name/MAC")
                LabDropdownSelector("Scan Mode", BleScanMode.entries, selectedMode, { selectedMode = it }, { it.name })

                val scanFlagOptions = listOf("Auto-Batch (API 34+)", "All PHYs (API 26+)")
                val selectedFlags = buildSet {
                    if (autoBatchEnabled) add(scanFlagOptions[0])
                    if (allPhyEnabled) add(scanFlagOptions[1])
                }
                LabMultiChipSelector(
                    options = scanFlagOptions,
                    selected = selectedFlags,
                    onToggle = { option ->
                        if (option == scanFlagOptions[0]) autoBatchEnabled = !autoBatchEnabled
                        else allPhyEnabled = !allPhyEnabled
                    },
                    labelProvider = { it },
                )

                val scanActions = buildList {
                    add(
                        LabAction(
                            label = if (isScanning) "Stop Scan" else "Start Scan",
                            onClick = {
                                if (isScanning) {
                                    scannerManager.stopScan()
                                } else {
                                    scannerManager.clearResults()
                                    scannerManager.startScan(
                                        mode = selectedMode,
                                        serviceUuidFilter = resolvedServiceFilter,
                                        nameFilter = nameFilter.takeIf { it.isNotBlank() },
                                        autoBatch = autoBatchEnabled,
                                        useAllSupportedPhy = allPhyEnabled,
                                    )
                                }
                            },
                            icon = if (isScanning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            style = if (isScanning) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                        ),
                    )
                    if (isScanning) {
                        add(LabAction("Flush", { scannerManager.flushPendingScanResults() }, style = LabActionStyle.OUTLINED))
                    }
                }
                LabActionRow(scanActions)

                if (isScanning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

                val diagRows = buildList {
                    activeSettingsSummary?.let { add("ScanSettings" to it) }
                    activeFilterSummary?.let { add("ScanFilter" to it) }
                }
                if (diagRows.isNotEmpty()) LabKeyValueList(items = diagRows, monospace = true)
            }
        }

        item {
            LabCollapsibleSection(
                title = "Scan Filter & Advertisement Parser",
                icon = Icons.Default.Code,
                initialExpanded = false,
            ) {
                LabTextField(uuid16FilterHex, { uuid16FilterHex = it }, "16-bit Service UUID Filter (hex, e.g. FFE0)", monospace = true)
                resolvedServiceFilter?.let { LabKeyValueRow("Expanded 128-bit UUID", it.toString(), monospace = true) }
                LabTextField(rawPayloadHex, { rawPayloadHex = it }, "Raw Advertisement Hex Bytes", singleLine = false, monospace = true)
                LabQuickActions(
                    "Parse Scan Record" to {
                        val bytes = rawPayloadHex.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                            .mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
                        parsedPreview = BleScanRecordParser.parseFromBytes(bytes)
                    },
                    style = LabActionStyle.OUTLINED,
                )
                parsedPreview?.let { parsed ->
                    LabCodeBlock(
                        title = "Parsed Scan Record",
                        text = buildString {
                            appendLine("Name: ${parsed.deviceName ?: "(none)"} | Flags: ${parsed.advertiseFlags} | TxPower: ${parsed.txPowerLevel ?: "N/A"}")
                            appendLine("Services (${parsed.serviceUuids.size}): ${parsed.serviceUuids.joinToString { it.toString().take(8) }}")
                            append("Manufacturer entries: ${parsed.manufacturerSpecificData.size} | Service data entries: ${parsed.serviceData.size}")
                        },
                    )
                }
            }
        }

        errorMessage?.let { error ->
            item { LabBanner(message = error, tone = LabTone.ERROR) }
        }

        if (filteredList.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.AutoMirrored.Filled.BluetoothSearching,
                    title = if (isScanning) "Searching for BLE peripherals..." else "No BLE devices detected",
                    subtitle = "Tap Start Scan to discover nearby BLE advertisers.",
                )
            }
        } else {
            items(filteredList, key = { it.address }) { item ->
                BleDeviceCard(deviceItem = item, onConnectClick = { onConnectDevice(item) })
            }
        }
    }
}

/**
 * Renders a card for a discovered BLE device showing its name, MAC address, RSSI meter,
 * advertisement details, and a GATT connect button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BleDeviceCard(
    deviceItem: BleDiscoveredDevice,
    onConnectClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val record = deviceItem.parsedRecord
    LabSectionCard(
        title = deviceItem.name,
        subtitle = deviceItem.address,
        badge = { RssiSignalMeter(rssi = deviceItem.rssi) },
        modifier = modifier,
    ) {
        val advRows = buildList {
            if (record.advertiseFlags >= 0) add("Adv Flags" to "0x%02X".format(record.advertiseFlags))
            record.txPowerLevel?.let { add("Tx Power" to "$it dBm") }
            if (deviceItem.scanResultSummary.isNotBlank()) add("Result" to deviceItem.scanResultSummary)
            if (record.serviceSolicitationUuids.isNotEmpty()) {
                add("Solicitation UUIDs" to record.serviceSolicitationUuids.joinToString { it.toString().take(8) })
            }
            record.manufacturerSpecificData.forEach { (companyId, bytes) ->
                val hex = bytes.take(8).joinToString("") { "%02X".format(it) }
                add("Company 0x%04X".format(companyId) to "[$hex]")
            }
        }
        if (advRows.isNotEmpty()) LabKeyValueList(items = advRows, monospace = true)

        if (record.serviceUuids.isNotEmpty()) {
            Text("Services (${record.serviceUuids.size}):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                record.serviceUuids.take(4).forEach { uuid ->
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = uuid.toString().take(8) + "...",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        Button(onClick = onConnectClick, modifier = Modifier.align(Alignment.End)) {
            Text("Connect GATT")
        }
    }
}

/** Displays a theme-aware signal strength bar and quality label for the given [rssi] value in dBm. */
@Composable
fun RssiSignalMeter(rssi: Int, modifier: Modifier = Modifier) {
    val droid = MaterialTheme.droidColors
    val (color, label) = when {
        rssi >= -60 -> droid.success to "Strong"
        rssi >= -75 -> droid.warning to "Fair"
        rssi >= -90 -> MaterialTheme.colorScheme.tertiary to "Weak"
        else -> MaterialTheme.colorScheme.error to "Very Weak"
    }
    val progress = ((rssi + 100).coerceIn(0, 70) / 70f)

    Column(modifier = modifier.width(72.dp), horizontalAlignment = Alignment.End) {
        Text("$rssi dBm", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color)
        Box(
            modifier = Modifier
                .padding(vertical = 2.dp)
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progress)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color),
            )
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}
