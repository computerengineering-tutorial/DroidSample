package com.example.droidsample.ui.sensors

import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.sensors.DirectChannelBackingType
import com.example.droidsample.sensors.DirectChannelLab
import com.example.droidsample.sensors.DirectChannelRateLevel
import com.example.droidsample.sensors.DynamicSensorEvent
import com.example.droidsample.sensors.HardwareBufferProbeInfo
import com.example.droidsample.sensors.SensorInventoryManager
import com.example.droidsample.sensors.SensorMetadata
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabDropdownSelector
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.collectLatest

/**
 * Interactive [android.hardware.SensorDirectChannel] laboratory for configuring shared-memory
 * ([android.os.MemoryFile] / [android.hardware.HardwareBuffer]) direct sensor channels,
 * inspecting ring-buffer headers, probing HardwareBuffer format support, and monitoring
 * hot-pluggable [DynamicSensorEvent] callbacks.
 */
@Composable
fun DirectChannelTab(
    inventoryManager: SensorInventoryManager,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lab = remember(context) { DirectChannelLab(context) }
    val state by lab.state.collectAsState()

    var selectedBacking by remember { mutableStateOf(DirectChannelBackingType.MEMORY_FILE) }
    var selectedRate by remember { mutableStateOf(DirectChannelRateLevel.NORMAL) }

    val compatibleSensors = remember(selectedBacking, lab) {
        lab.getCompatibleSensors(selectedBacking)
    }
    var selectedSensor by remember(compatibleSensors) {
        mutableStateOf<SensorMetadata?>(compatibleSensors.firstOrNull())
    }

    val isDynamicSupported = remember(inventoryManager) {
        inventoryManager.isDynamicSensorDiscoverySupported()
    }
    var connectedDynamicCount by remember {
        mutableStateOf(inventoryManager.getDynamicSensors().size)
    }
    var dynamicLogs by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(isDynamicSupported) {
        if (isDynamicSupported) {
            inventoryManager.observeDynamicSensors().collectLatest { event ->
                connectedDynamicCount = inventoryManager.getDynamicSensors().size
                val entry = when (event) {
                    is DynamicSensorEvent.Connected ->
                        "Connected: ${event.sensor.name} (${event.sensor.typeName})"
                    is DynamicSensorEvent.Disconnected ->
                        "Disconnected: ${event.sensor.name} (${event.sensor.typeName})"
                }
                dynamicLogs = (listOf(entry) + dynamicLogs).take(30)
            }
        }
    }

    DisposableEffect(lab) {
        onDispose { lab.stopAndClose() }
    }

    LabTabPage(modifier = modifier) {
        if (!state.isApiSupported) {
            item {
                LabBanner(
                    title = "API 26+ Required",
                    message = "SensorDirectChannel and HardwareBuffer require Android 8.0 (API 26); current device is API ${Build.VERSION.SDK_INT}.",
                    tone = LabTone.WARNING,
                )
            }
        }

        item {
            LabSectionCard(
                title = "Direct Channel Configuration",
                subtitle = "Zero-JNI shared-memory sensor streaming (API 26+)",
                icon = Icons.Default.Cable,
                badge = {
                    LabStatusBadge(
                        text = if (state.isChannelOpen) "OPEN" else "CLOSED",
                        tone = if (state.isChannelOpen) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabChipSelector(
                    options = DirectChannelBackingType.entries,
                    selected = selectedBacking,
                    onSelect = { selectedBacking = it },
                    labelProvider = { it.displayName },
                )

                if (compatibleSensors.isEmpty()) {
                    LabEmptyState(
                        icon = Icons.Default.Sensors,
                        title = "No Compatible Sensors",
                        subtitle = "No sensors on this device report support for ${selectedBacking.displayName} direct channels.",
                    )
                } else {
                    val activeSensor = selectedSensor ?: compatibleSensors.first()
                    LabDropdownSelector(
                        label = "Compatible Sensor (${compatibleSensors.size})",
                        options = compatibleSensors,
                        selected = activeSensor,
                        onSelect = { selectedSensor = it },
                        labelProvider = { "${it.name} (${it.typeName})" },
                    )
                }

                LabChipSelector(
                    options = DirectChannelRateLevel.entries,
                    selected = selectedRate,
                    onSelect = { selectedRate = it },
                    labelProvider = { it.displayName },
                    scrollable = true,
                )

                val sensorType = selectedSensor?.type
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Start & Configure",
                            style = LabActionStyle.FILLED,
                            enabled = state.isApiSupported && sensorType != null,
                            onClick = {
                                sensorType?.let {
                                    lab.startAndConfigure(it, selectedBacking, selectedRate)
                                }
                            },
                        ),
                        LabAction(
                            label = "Reconfigure Rate",
                            style = LabActionStyle.TONAL,
                            enabled = state.isChannelOpen && sensorType != null,
                            onClick = {
                                sensorType?.let { lab.reconfigureRate(it, selectedRate) }
                            },
                        ),
                        LabAction(
                            label = "Read MemFile",
                            style = LabActionStyle.OUTLINED,
                            enabled = state.memoryFileInfo != null,
                            onClick = { lab.readMemoryFileSample() },
                        ),
                        LabAction(
                            label = "Stop & Close",
                            style = LabActionStyle.DESTRUCTIVE,
                            enabled = state.isChannelOpen,
                            onClick = { lab.stopAndClose() },
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "Channel Telemetry",
                icon = Icons.Default.Speed,
                tone = LabTone.INFO,
            ) {
                LabBooleanRow(
                    label = "API 26+ Direct Channel",
                    enabled = state.isApiSupported,
                    trueLabel = "Supported",
                    falseLabel = "Unsupported",
                )
                LabBooleanRow(
                    label = "Channel Open",
                    enabled = state.isChannelOpen,
                    trueLabel = "Open",
                    falseLabel = "Closed",
                )
                LabKeyValueRow("Active Sensor", state.activeSensorName, monospace = true)
                LabKeyValueRow("Backing Transport", state.backingType.displayName, monospace = true)
                LabKeyValueRow("Configured Rate", state.rateLevel.displayName, monospace = true)
                LabKeyValueRow("Report Token", "${state.reportToken}", monospace = true)
            }
        }

        state.memoryFileInfo?.let { mfInfo ->
            item {
                LabSectionCard(
                    title = "MemoryFile Ring Buffer",
                    icon = Icons.Default.Memory,
                    tone = LabTone.PRIMARY,
                ) {
                    LabKeyValueRow(
                        label = "Allocated Size",
                        value = LabFormatters.formatBytes(mfInfo.lengthBytes.toLong()),
                        monospace = true,
                    )
                    LabBooleanRow(
                        label = "Purging Allowed",
                        enabled = mfInfo.isPurgingAllowed,
                        trueLabel = "Yes",
                        falseLabel = "Locked",
                    )
                    LabKeyValueRow(
                        label = "Non-Zero Header Bytes",
                        value = "${mfInfo.nonZeroByteCount} / 64",
                        monospace = true,
                    )
                    LabCodeBlock(
                        title = "First 64 Bytes (Hex)",
                        text = mfInfo.headerPreviewHex,
                    )
                }
            }
        }

        state.hardwareBufferInfo?.let { hbInfo ->
            item {
                HardwareBufferProbeCard(hbInfo = hbInfo)
            }
        }

        item {
            LabCollapsibleSection(
                title = "HardwareBuffer Format Probe",
                subtitle = "Query HardwareBuffer.isSupported() across common formats",
                initialExpanded = false,
            ) {
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Probe Formats",
                            style = LabActionStyle.TONAL,
                            enabled = state.isApiSupported,
                            onClick = { lab.probeHardwareBufferFormats() },
                        ),
                    ),
                )
                if (state.formatSupportMatrix.isNotEmpty()) {
                    state.formatSupportMatrix.forEach { (label, supported) ->
                        LabBooleanRow(label = label, enabled = supported)
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "Dynamic Sensor Callback (API 24+)",
                subtitle = "Connected dynamic sensors: $connectedDynamicCount",
                initialExpanded = false,
            ) {
                LabBooleanRow(
                    label = "Dynamic Discovery",
                    enabled = isDynamicSupported,
                    trueLabel = "Supported",
                    falseLabel = "Unsupported",
                )
                LabKeyValueRow("Connected Count", "$connectedDynamicCount", monospace = true)
                LabLogConsole(
                    title = "Hot-Plug Events",
                    logs = dynamicLogs,
                    onClear = { dynamicLogs = emptyList() },
                    emptyMessage = "No dynamic sensor connect/disconnect events observed.",
                )
            }
        }

        item {
            LabLogConsole(
                title = "Direct Channel Console",
                logs = state.logs,
                onClear = { lab.clearLogs() },
                emptyMessage = "Select a compatible sensor and tap Start & Configure.",
            )
        }
    }
}

/**
 * Displays [HardwareBufferProbeInfo] dimensions, format, usage bitmask, and closed state.
 */
@Composable
private fun HardwareBufferProbeCard(hbInfo: HardwareBufferProbeInfo) {
    LabSectionCard(
        title = "HardwareBuffer Metadata",
        icon = Icons.Default.Memory,
        tone = LabTone.INFO,
    ) {
        LabKeyValueRow(label = "Format", value = hbInfo.formatName, monospace = true)
        LabBooleanRow(label = "Supported", enabled = hbInfo.isSupported, trueLabel = "Yes", falseLabel = "No")
        LabKeyValueRow(
            label = "Dimensions",
            value = "${hbInfo.width} x ${hbInfo.height} (layers=${hbInfo.layers})",
            monospace = true,
        )
        LabKeyValueRow(
            label = "Usage Flags",
            value = "0x${hbInfo.usageFlags.toString(16)}",
            monospace = true,
        )
        LabBooleanRow(label = "Closed", enabled = hbInfo.isClosed, trueLabel = "Closed", falseLabel = "Open")
    }
}
