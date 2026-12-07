package com.example.droidsample.ui.sensors

import android.hardware.HardwareBuffer
import android.hardware.Sensor
import android.hardware.SensorDirectChannel
import android.os.Build
import android.os.MemoryFile
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.droidsample.sensors.DynamicSensorEvent
import com.example.droidsample.sensors.SensorAdditionalInfoSample
import com.example.droidsample.sensors.SensorCategory
import com.example.droidsample.sensors.SensorInventoryManager
import com.example.droidsample.sensors.SensorMetadata
import com.example.droidsample.sensors.SensorReferenceConstants
import com.example.droidsample.sensors.SensorReportingMode
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale

/**
 * Displays a searchable, category-filterable list of hardware sensors on the device, dynamic
 * hot-plug sensor status, and a detail dialog for inspecting sensor metadata and direct channel support.
 */
@Composable
fun SensorCatalogView(
    sensors: List<SensorMetadata>,
    modifier: Modifier = Modifier,
    inventoryManager: SensorInventoryManager? = null,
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

    var additionalInfoActive by remember { mutableStateOf(false) }
    var additionalInfoSample by remember { mutableStateOf<SensorAdditionalInfoSample?>(null) }
    val referenceConstants = remember { SensorInventoryManager.getReferenceConstants() }

    LaunchedEffect(resolvedInventory, additionalInfoActive) {
        if (additionalInfoActive) {
            resolvedInventory.observeAdditionalInfo(Sensor.TYPE_ACCELEROMETER).collectLatest { sample ->
                additionalInfoSample = sample
            }
        }
    }

    LaunchedEffect(resolvedInventory, dynamicSupported) {
        if (dynamicSupported) {
            resolvedInventory.observeDynamicSensors().collectLatest { event ->
                lastDynamicEventText = when (event) {
                    is DynamicSensorEvent.Connected -> "Connected: ${event.sensor.name}"
                    is DynamicSensorEvent.Disconnected -> "Disconnected: ${event.sensor.name}"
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
            .padding(DroidSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.md),
    ) {
        LabTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = "Search sensors",
            placeholder = "Name, vendor, or type...",
            trailingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
        )

        LabChipSelector(
            options = SensorCategory.entries,
            selected = selectedCategory,
            onSelect = { selectedCategory = it },
            labelProvider = { it.displayName },
            scrollable = true,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Detected Sensors: ${filteredSensors.size} / ${sensors.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
            )
            LabStatusBadge(
                text = if (dynamicSupported) "Dynamic: ${dynamicSensors.size} active" else "Dynamic: Unsupported",
                tone = if (dynamicSupported) LabTone.INFO else LabTone.NEUTRAL,
            )
        }

        lastDynamicEventText?.let { eventMsg ->
            LabBanner(message = eventMsg, tone = LabTone.INFO)
        }

        AdditionalInfoAndConstantsSection(
            isObserving = additionalInfoActive,
            sample = additionalInfoSample,
            constants = referenceConstants,
            onToggleObserve = { additionalInfoActive = !additionalInfoActive },
        )

        if (filteredSensors.isEmpty()) {
            LabEmptyState(
                icon = Icons.Default.Search,
                title = "No matching sensors found",
                subtitle = "Try a different search query or category filter.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                contentPadding = PaddingValues(bottom = DroidSpacing.xl),
            ) {
                items(filteredSensors, key = { "${it.type}_${it.name}_${it.vendor}" }) { sensor ->
                    SensorItemCard(
                        sensor = sensor,
                        onClick = { selectedSensorForDetails = sensor },
                    )
                }
            }
        }
    }

    selectedSensorForDetails?.let { sensor ->
        SensorDetailDialog(
            sensor = sensor,
            inventoryManager = resolvedInventory,
            onDismiss = { selectedSensorForDetails = null },
        )
    }
}

/**
 * Collapsible diagnostics section displaying live [android.hardware.SensorAdditionalInfo] packets
 * from [android.hardware.SensorEventCallback.onSensorAdditionalInfo] and [SensorManager]
 * physical/axis reference constants.
 */
@Composable
private fun AdditionalInfoAndConstantsSection(
    isObserving: Boolean,
    sample: SensorAdditionalInfoSample?,
    constants: SensorReferenceConstants,
    onToggleObserve: () -> Unit,
) {
    LabCollapsibleSection(
        title = "Additional Info & Reference Constants",
        subtitle = "SensorEventCallback & SensorManager constants",
        initialExpanded = false,
        badge = {
            LabStatusBadge(
                text = if (isObserving) "Observing" else "Idle",
                tone = if (isObserving) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = if (isObserving) "Stop Additional Info" else "Observe Additional Info",
                    onClick = onToggleObserve,
                    style = if (isObserving) LabActionStyle.OUTLINED else LabActionStyle.FILLED,
                ),
            ),
        )

        val currentSample = sample ?: SensorAdditionalInfoSample()
        LabKeyValueList(
            items = listOf(
                "Sensor" to currentSample.sensorName.ifEmpty { "Awaiting frame..." },
                "Sensor Type" to "${currentSample.sensorType}",
                "Info Type" to "${currentSample.typeLabel} (${currentSample.type})",
                "Serial" to "${currentSample.serial}",
                "Float Values" to currentSample.floatValuesSummary,
                "Int Values" to currentSample.intValuesSummary,
                "Timestamp" to LabFormatters.formatTimestamp(currentSample.timestampMs),
            ),
            monospace = true,
        )

        LabKeyValueList(
            items = listOf(
                "AXIS_X / Y / Z" to "${constants.axisX} / ${constants.axisY} / ${constants.axisZ}",
                "AXIS_MINUS_X / Y / Z" to "${constants.axisMinusX} / ${constants.axisMinusY} / ${constants.axisMinusZ}",
                "GRAVITY_EARTH" to "${constants.gravityEarth} m/s²",
                "GRAVITY_MOON" to "${constants.gravityMoon} m/s²",
                "GRAVITY_MARS" to "${constants.gravityMars} m/s²",
                "LIGHT_SUNLIGHT_MAX" to "${constants.lightSunlightMax} lx",
                "LIGHT_OVERCAST" to "${constants.lightOvercast} lx",
                "PRESSURE_STD_ATM" to "${constants.pressureStandardAtmosphere} hPa",
            ),
            monospace = true,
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
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(DroidSpacing.cardCorner),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(DroidSpacing.md),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.droidColors.success),
                    )
                    Spacer(modifier = Modifier.width(DroidSpacing.sm))
                    Text(
                        text = sensor.typeName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(DroidSpacing.sm))
                LabStatusBadge(
                    text = sensor.category.displayName,
                    tone = LabTone.PRIMARY,
                )
            }

            Text(
                text = sensor.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = "Vendor: ${sensor.vendor}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = DroidSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Power: ${String.format(Locale.US, "%.2f", sensor.powerMa)} mA",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Max: ${String.format(Locale.US, "%.2f", sensor.maxRange)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = sensor.reportingMode.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = reportingModeColor(sensor.reportingMode),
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
    onDismiss: () -> Unit,
) {
    val isAvailable = remember(sensor.type, inventoryManager) {
        inventoryManager.isSensorAvailable(sensor.type)
    }
    val defaultSensor = remember(sensor.type, inventoryManager) {
        inventoryManager.getDefaultSensor(sensor.type)
    }
    val memoryFileDirectSupported = remember(sensor.type, inventoryManager) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            inventoryManager.isDirectChannelSupported(sensor.type, SensorDirectChannel.TYPE_MEMORY_FILE)
    }
    val hwBufferDirectSupported = remember(sensor.type, inventoryManager) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            inventoryManager.isDirectChannelSupported(sensor.type, SensorDirectChannel.TYPE_HARDWARE_BUFFER)
    }
    var directProbeStatus by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(DroidSpacing.sm))
                Text(text = sensor.typeName, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = DroidSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
            ) {
                LabKeyValueRow("Full Name", sensor.name, monospace = true, copyable = true)
                LabKeyValueRow("Vendor", sensor.vendor, monospace = true)
                LabKeyValueRow("Version", "${sensor.version}", monospace = true)
                LabKeyValueRow("Type ID", "${sensor.type}", monospace = true)
                LabKeyValueRow("String Type", sensor.stringType, monospace = true, copyable = true)
                LabKeyValueRow("Category", sensor.category.displayName, monospace = true)
                LabKeyValueRow("Reporting Mode", sensor.reportingMode.displayName, monospace = true)
                LabKeyValueRow("Power Consumption", "${sensor.powerMa} mA", monospace = true)
                LabKeyValueRow("Maximum Range", "${sensor.maxRange}", monospace = true)
                LabKeyValueRow("Resolution", "${sensor.resolution}", monospace = true)
                LabKeyValueRow("Min Delay", "${sensor.minDelayUs} µs", monospace = true)
                LabKeyValueRow("Max Delay", "${sensor.maxDelayUs} µs", monospace = true)
                LabBooleanRow("Wake-up Sensor", sensor.isWakeUpSensor, trueLabel = "Yes", falseLabel = "No")
                LabBooleanRow("Dynamic Sensor", sensor.isDynamicSensor, trueLabel = "Yes", falseLabel = "No")
                LabBooleanRow(
                    "Default Available",
                    isAvailable && defaultSensor != null,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabBooleanRow("Direct MemoryFile", sensor.supportsMemoryFileDirectChannel, falseLabel = "No")
                LabBooleanRow("Direct HwBuffer", sensor.supportsHardwareBufferDirectChannel, falseLabel = "No")
                LabKeyValueRow("FIFO Max Events", "${sensor.fifoMaxEventCount}", monospace = true)
                LabKeyValueRow("FIFO Reserved", "${sensor.fifoReservedEventCount}", monospace = true)
                LabKeyValueRow("Debug Summary", sensor.debugSummary, monospace = true, copyable = true)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    (memoryFileDirectSupported || hwBufferDirectSupported)
                ) {
                    LabActionRow(
                        actions = listOf(
                            LabAction(
                                label = "Probe Direct Channels",
                                style = LabActionStyle.OUTLINED,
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
                                                HardwareBuffer.USAGE_SENSOR_DIRECT_DATA,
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
                            ),
                        ),
                        modifier = Modifier.padding(top = DroidSpacing.xs),
                    )
                    directProbeStatus?.let { status ->
                        LabBanner(message = status, tone = LabTone.INFO)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

/**
 * Maps a [SensorReportingMode] to a semantic accent color for the catalog list card.
 */
@Composable
private fun reportingModeColor(mode: SensorReportingMode): Color {
    val droid = MaterialTheme.droidColors
    return when (mode) {
        SensorReportingMode.CONTINUOUS -> MaterialTheme.colorScheme.tertiary
        SensorReportingMode.ON_CHANGE -> droid.chartPalette[4]
        SensorReportingMode.ONE_SHOT -> droid.warning
        SensorReportingMode.SPECIAL_TRIGGER -> droid.chartPalette[3]
        SensorReportingMode.UNKNOWN -> MaterialTheme.colorScheme.outline
    }
}
