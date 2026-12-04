package com.example.droidsample.ui.sensors

import android.hardware.HardwareBuffer
import android.hardware.Sensor
import android.hardware.SensorDirectChannel
import android.os.Build
import android.os.MemoryFile
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.sensors.DynamicSensorEvent
import com.example.droidsample.sensors.SensorCategory
import com.example.droidsample.sensors.SensorInventoryManager
import com.example.droidsample.sensors.SensorMetadata
import com.example.droidsample.sensors.SensorReportingMode
import kotlinx.coroutines.flow.collectLatest

/**
 * Displays a searchable, category-filterable list of hardware sensors on the device, dynamic
 * hot-plug sensor status, and a detail dialog for inspecting sensor metadata and direct channel support.
 */
@Composable
fun SensorCatalogView(
    sensors: List<SensorMetadata>,
    modifier: Modifier = Modifier,
    inventoryManager: SensorInventoryManager? = null
) {
    val context = LocalContext.current
    val resolvedInventory = inventoryManager ?: remember(context) { SensorInventoryManager(context) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(SensorCategory.ALL) }
    var selectedSensorForDetails by remember { mutableStateOf<SensorMetadata?>(null) }

    val dynamicSupported = remember(resolvedInventory) {
        resolvedInventory.isDynamicSensorDiscoverySupported()
    }
    var dynamicSensors by remember(resolvedInventory) {
        mutableStateOf(resolvedInventory.getDynamicSensors(Sensor.TYPE_ALL))
    }
    var lastDynamicEventText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resolvedInventory, dynamicSupported) {
        if (dynamicSupported) {
            resolvedInventory.observeDynamicSensors().collectLatest { event ->
                when (event) {
                    is DynamicSensorEvent.Connected -> {
                        lastDynamicEventText = "Connected: ${event.sensor.name}"
                    }
                    is DynamicSensorEvent.Disconnected -> {
                        lastDynamicEventText = "Disconnected: ${event.sensor.name}"
                    }
                }
                dynamicSensors = resolvedInventory.getDynamicSensors(Sensor.TYPE_ALL)
            }
        }
    }

    val categorySensors = remember(sensors, selectedCategory, resolvedInventory) {
        if (selectedCategory == SensorCategory.ALL) {
            sensors
        } else {
            resolvedInventory.getSensorsByCategory(selectedCategory)
        }
    }

    val filteredSensors = remember(categorySensors, searchQuery) {
        categorySensors.filter { sensor ->
            searchQuery.isBlank() ||
                sensor.name.contains(searchQuery, ignoreCase = true) ||
                sensor.vendor.contains(searchQuery, ignoreCase = true) ||
                sensor.typeName.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search by name, vendor, or type...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Category Filter Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(SensorCategory.values()) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    label = { Text(category.displayName) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Total count badge & Dynamic sensor status
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Detected Sensors: ${filteredSensors.size} / ${sensors.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (dynamicSupported) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = if (dynamicSupported) {
                        "Dynamic: ${dynamicSensors.size} active"
                    } else {
                        "Dynamic: Unsupported"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        lastDynamicEventText?.let { eventMsg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = eventMsg,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // List of sensors
        if (filteredSensors.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No matching sensors found",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filteredSensors, key = { "${it.type}_${it.name}_${it.vendor}" }) { sensor ->
                    SensorItemCard(
                        sensor = sensor,
                        onClick = { selectedSensorForDetails = sensor }
                    )
                }
            }
        }
    }

    // Detail Dialog
    selectedSensorForDetails?.let { sensor ->
        SensorDetailDialog(
            sensor = sensor,
            inventoryManager = resolvedInventory,
            onDismiss = { selectedSensorForDetails = null }
        )
    }
}

/**
 * Card summarizing a single sensor's type, category, name, vendor, power usage, max range,
 * and reporting mode.
 */
@Composable
private fun SensorItemCard(
    sensor: SensorMetadata,
    onClick: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4CAF50))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = sensor.typeName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    Text(
                        text = sensor.category.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = sensor.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "Vendor: ${sensor.vendor}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Power: ${String.format("%.2f", sensor.powerMa)} mA",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Max: ${String.format("%.2f", sensor.maxRange)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = sensor.reportingMode.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = reportingModeColor(sensor.reportingMode)
                )
            }
        }
    }
}

/**
 * Modal dialog presenting detailed hardware metadata, default-sensor availability, and
 * direct-channel capabilities for a selected [SensorMetadata].
 */
@Composable
private fun SensorDetailDialog(
    sensor: SensorMetadata,
    inventoryManager: SensorInventoryManager,
    onDismiss: () -> Unit
) {
    val isAvailable = remember(sensor.type, inventoryManager) {
        inventoryManager.isSensorAvailable(sensor.type)
    }
    val defaultSensor = remember(sensor.type, inventoryManager) {
        inventoryManager.getDefaultSensor(sensor.type)
    }
    val memoryFileDirectSupported = remember(sensor.type, inventoryManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            inventoryManager.isDirectChannelSupported(sensor.type, SensorDirectChannel.TYPE_MEMORY_FILE)
        } else {
            false
        }
    }
    val hwBufferDirectSupported = remember(sensor.type, inventoryManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            inventoryManager.isDirectChannelSupported(sensor.type, SensorDirectChannel.TYPE_HARDWARE_BUFFER)
        } else {
            false
        }
    }
    var directProbeStatus by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = sensor.typeName, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DetailRow("Full Name", sensor.name)
                DetailRow("Vendor", sensor.vendor)
                DetailRow("Version", "${sensor.version}")
                DetailRow("Type ID", "${sensor.type}")
                DetailRow("String Type", sensor.stringType)
                DetailRow("Category", sensor.category.displayName)
                DetailRow("Reporting Mode", sensor.reportingMode.displayName)
                DetailRow("Power Consumption", "${sensor.powerMa} mA")
                DetailRow("Maximum Range", "${sensor.maxRange}")
                DetailRow("Resolution", "${sensor.resolution}")
                DetailRow("Min Delay", "${sensor.minDelayUs} µs")
                DetailRow("Max Delay", "${sensor.maxDelayUs} µs")
                DetailRow("Wake-up Sensor", if (sensor.isWakeUpSensor) "Yes" else "No")
                DetailRow("Dynamic Sensor", if (sensor.isDynamicSensor) "Yes" else "No")
                DetailRow("Default Available", if (isAvailable && defaultSensor != null) "Yes" else "No")
                DetailRow("Direct MemoryFile", if (memoryFileDirectSupported) "Supported" else "No")
                DetailRow("Direct HwBuffer", if (hwBufferDirectSupported) "Supported" else "No")
                DetailRow("FIFO Max Events", "${sensor.fifoMaxEventCount}")
                DetailRow("FIFO Reserved", "${sensor.fifoReservedEventCount}")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    (memoryFileDirectSupported || hwBufferDirectSupported)
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            val memResult = if (memoryFileDirectSupported) {
                                try {
                                    val mf = MemoryFile("sensor_direct_probe", 1024)
                                    val ch = inventoryManager.createMemoryFileDirectChannel(mf)
                                    val ok = ch != null
                                    ch?.close()
                                    mf.close()
                                    if (ok) "MemFile: OK" else "MemFile: Failed"
                                } catch (_: Exception) {
                                    "MemFile: Error"
                                }
                            } else {
                                "MemFile: N/A"
                            }

                            val hwResult = if (hwBufferDirectSupported) {
                                try {
                                    val hb = HardwareBuffer.create(
                                        64,
                                        1,
                                        HardwareBuffer.BLOB,
                                        1,
                                        HardwareBuffer.USAGE_SENSOR_DIRECT_DATA
                                    )
                                    val ch = inventoryManager.createHardwareBufferDirectChannel(hb)
                                    val ok = ch != null
                                    ch?.close()
                                    hb.close()
                                    if (ok) "HwBuf: OK" else "HwBuf: Failed"
                                } catch (_: Exception) {
                                    "HwBuf: Error"
                                }
                            } else {
                                "HwBuf: N/A"
                            }
                            directProbeStatus = "$memResult | $hwResult"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Probe Direct Channels")
                    }
                    directProbeStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

/**
 * Maps a [SensorReportingMode] to a semantic accent color for the catalog list card.
 */
@Composable
private fun reportingModeColor(mode: SensorReportingMode): Color {
    return when (mode) {
        SensorReportingMode.CONTINUOUS -> MaterialTheme.colorScheme.tertiary
        SensorReportingMode.ON_CHANGE -> Color(0xFF00897B)
        SensorReportingMode.ONE_SHOT -> Color(0xFFFB8C00)
        SensorReportingMode.SPECIAL_TRIGGER -> Color(0xFF8E24AA)
        SensorReportingMode.UNKNOWN -> MaterialTheme.colorScheme.outline
    }
}

/**
 * Renders a single key-value row inside [SensorDetailDialog].
 */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
