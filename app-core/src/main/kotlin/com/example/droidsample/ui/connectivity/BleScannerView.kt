package com.example.droidsample.ui.connectivity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.connectivity.BleDiscoveredDevice
import com.example.droidsample.connectivity.BleParsedScanRecord
import com.example.droidsample.connectivity.BleScanMode
import com.example.droidsample.connectivity.BleScanRecordParser
import com.example.droidsample.connectivity.BleScannerManager
import java.util.UUID

/** Displays the BLE scanner UI with name/MAC filtering, scan mode selection, and discovered peripheral cards. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BleScannerView(
    scannerManager: BleScannerManager,
    onConnectDevice: (BleDiscoveredDevice) -> Unit,
    modifier: Modifier = Modifier
) {
    val isScanning by scannerManager.isScanning.collectAsState()
    val scanResults by scannerManager.scanResults.collectAsState()
    val errorMessage by scannerManager.errorMessage.collectAsState()
    val activeFilterSummary by scannerManager.activeFilterSummary.collectAsState()
    val activeSettingsSummary by scannerManager.activeSettingsSummary.collectAsState()

    var nameFilter by remember { mutableStateOf("") }
    var uuid16FilterHex by remember { mutableStateOf("") }
    var showRecordParser by remember { mutableStateOf(false) }
    var rawPayloadHex by remember { mutableStateOf("02 01 06 03 03 E0 FF 09 09 44 72 6F 69 64 42 4C 45") }
    var parsedPreview by remember { mutableStateOf<BleParsedScanRecord?>(null) }
    var selectedMode by remember { mutableStateOf(BleScanMode.BALANCED) }
    var showModeDropdown by remember { mutableStateOf(false) }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = nameFilter,
                onValueChange = { nameFilter = it },
                label = { Text("Search name/MAC") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))

            Box {
                OutlinedButton(onClick = { showModeDropdown = true }) {
                    Text(selectedMode.name)
                }
                DropdownMenu(
                    expanded = showModeDropdown,
                    onDismissRequest = { showModeDropdown = false }
                ) {
                    BleScanMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.name) },
                            onClick = {
                                selectedMode = mode
                                showModeDropdown = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Scan Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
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
                            useAllSupportedPhy = allPhyEnabled
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isScanning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    imageVector = if (isScanning) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isScanning) "Stop Scan" else "Start Scan")
            }

            if (isScanning) {
                OutlinedButton(
                    onClick = { scannerManager.flushPendingScanResults() },
                ) {
                    Text("Flush")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showRecordParser = !showRecordParser }) {
                    Icon(imageVector = Icons.Default.Code, contentDescription = "Toggle scan record parser")
                }
                Text(
                    text = "${filteredList.size} Found",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = autoBatchEnabled,
                onClick = { autoBatchEnabled = !autoBatchEnabled },
                label = { Text("Auto-Batch (API 34+)") }
            )
            FilterChip(
                selected = allPhyEnabled,
                onClick = { allPhyEnabled = !allPhyEnabled },
                label = { Text("All PHYs (API 26+)") }
            )
        }

        AnimatedVisibility(visible = showRecordParser) {
            BleScanRecordToolsCard(
                uuid16Hex = uuid16FilterHex,
                onUuid16HexChange = { uuid16FilterHex = it },
                resolvedUuid = resolvedServiceFilter,
                rawPayloadHex = rawPayloadHex,
                onRawPayloadHexChange = { rawPayloadHex = it },
                parsedPreview = parsedPreview,
                onParseClick = {
                    val bytes = rawPayloadHex
                        .trim()
                        .split(Regex("\\s+"))
                        .filter { it.isNotEmpty() }
                        .mapNotNull { it.toIntOrNull(16)?.toByte() }
                        .toByteArray()
                    parsedPreview = BleScanRecordParser.parseFromBytes(bytes)
                },
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (isScanning) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (activeSettingsSummary != null || activeFilterSummary != null) {
            Spacer(modifier = Modifier.height(6.dp))
            activeSettingsSummary?.let {
                Text(
                    text = "ScanSettings: $it",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            activeFilterSummary?.let {
                Text(
                    text = "ScanFilter: $it",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        errorMessage?.let { error ->
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Device List
        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.BluetoothSearching,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (isScanning) "Searching for BLE peripherals..." else "Tap Start Scan to detect devices",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredList, key = { it.address }) { item ->
                    BleDeviceCard(
                        deviceItem = item,
                        onConnectClick = { onConnectDevice(item) }
                    )
                }
            }
        }
    }
}

/** Renders a card for a discovered BLE device showing its name, MAC address, RSSI meter, advertisement details, and a GATT connect button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BleDeviceCard(
    deviceItem: BleDiscoveredDevice,
    onConnectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deviceItem.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = deviceItem.address,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                RssiSignalMeter(rssi = deviceItem.rssi)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Extra advertisement details
            val record: BleParsedScanRecord = deviceItem.parsedRecord
            if (record.advertiseFlags >= 0) {
                Text(
                    text = "Adv Flags: 0x%02X".format(record.advertiseFlags),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            record.txPowerLevel?.let { txPower ->
                Text(
                    text = "Tx Power: $txPower dBm",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            if (deviceItem.scanResultSummary.isNotBlank()) {
                Text(
                    text = deviceItem.scanResultSummary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (record.serviceUuids.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Services (${record.serviceUuids.size}):",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    record.serviceUuids.take(4).forEach { uuid ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = uuid.toString().take(8) + "...",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            if (record.serviceSolicitationUuids.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Solicitation UUIDs: ${record.serviceSolicitationUuids.joinToString { it.toString().take(8) }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            if (record.manufacturerSpecificData.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                record.manufacturerSpecificData.forEach { (companyId, bytes) ->
                    val hex = bytes.take(8).joinToString("") { "%02X".format(it) }
                    Text(
                        text = "Company 0x%04X: [%s]".format(companyId, hex),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onConnectClick,
                modifier = Modifier.align(Alignment.End),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding
            ) {
                Text("Connect GATT")
            }
        }
    }
}

/** Displays a color-coded signal strength bar and quality label for the given [rssi] value in dBm. */
@Composable
fun RssiSignalMeter(rssi: Int, modifier: Modifier = Modifier) {
    val (color, label) = when {
        rssi >= -60 -> Color(0xFF2E7D32) to "Strong"
        rssi >= -75 -> Color(0xFFF57F17) to "Fair"
        rssi >= -90 -> Color(0xFFE65100) to "Weak"
        else -> Color(0xFFC62828) to "Very Weak"
    }

    val progress = ((rssi + 100).coerceIn(0, 70) / 70f)

    Column(
        modifier = modifier.width(72.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = "$rssi dBm",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.LightGray.copy(alpha = 0.4f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progress)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
        Text(
            text = label,
            fontSize = 9.sp,
            color = color
        )
    }
}

/** Displays interactive tools for 16-bit UUID expansion and raw BLE advertisement byte parsing via [BleScanRecordParser]. */
@Composable
fun BleScanRecordToolsCard(
    uuid16Hex: String,
    onUuid16HexChange: (String) -> Unit,
    resolvedUuid: UUID?,
    rawPayloadHex: String,
    onRawPayloadHexChange: (String) -> Unit,
    parsedPreview: BleParsedScanRecord?,
    onParseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Scan Filter & Advertisement Parser",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = uuid16Hex,
                onValueChange = onUuid16HexChange,
                label = { Text("16-bit Service UUID Filter (hex, e.g. FFE0)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            resolvedUuid?.let { uuid ->
                Text(
                    text = "Expanded 128-bit UUID: $uuid",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = rawPayloadHex,
                onValueChange = onRawPayloadHexChange,
                label = { Text("Raw Advertisement Hex Bytes") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(onClick = onParseClick) {
                    Text("Parse Scan Record")
                }
            }

            parsedPreview?.let { parsed ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Name: ${parsed.deviceName ?: "(none)"} | Flags: ${parsed.advertiseFlags} | TxPower: ${parsed.txPowerLevel ?: "N/A"}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Services (${parsed.serviceUuids.size}): ${parsed.serviceUuids.joinToString { it.toString().take(8) }}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Manufacturer entries: ${parsed.manufacturerSpecificData.size} | Service data entries: ${parsed.serviceData.size}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
