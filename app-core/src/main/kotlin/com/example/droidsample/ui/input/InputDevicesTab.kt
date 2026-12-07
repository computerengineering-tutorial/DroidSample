package com.example.droidsample.ui.input

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.input.ConnectedInputDeviceInfo
import com.example.droidsample.input.HostInputSystemSummary
import com.example.droidsample.input.InputDeviceControllerLab
import com.example.droidsample.input.InputEventSnapshot
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/** Filter categories for listing connected input devices. */
private enum class DeviceFilter(val label: String) {
    /** Show all connected input devices. */
    ALL("All"),

    /** Show game controllers and gamepads only. */
    GAMEPAD("Gamepads"),

    /** Show stylus-capable devices only. */
    STYLUS("Stylus"),

    /** Show external peripheral input devices only. */
    EXTERNAL("External"),
}

/** Tab for inspecting connected input devices, filtering by type, and capturing live [InputEventSnapshot]s. */
@Composable
internal fun InputDevicesTab(
    lab: InputDeviceControllerLab,
    modifier: Modifier = Modifier,
) {
    var useFlowStream by remember { mutableStateOf(false) }
    val stateFlowDevices by lab.devices.collectAsStateWithLifecycle()
    val hostSummary by lab.hostSummary.collectAsStateWithLifecycle()
    val observedDevices by remember(lab) { lab.observeDevices() }.collectAsStateWithLifecycle(initialValue = stateFlowDevices)
    val devices = if (useFlowStream) observedDevices else stateFlowDevices
    val latestEvent by lab.latestEvent.collectAsStateWithLifecycle()
    var selectedFilter by remember { mutableStateOf(DeviceFilter.ALL) }
    var inspectedDevice by remember { mutableStateOf<ConnectedInputDeviceInfo?>(null) }

    val filteredDevices = remember(devices, selectedFilter) {
        when (selectedFilter) {
            DeviceFilter.ALL -> devices
            DeviceFilter.GAMEPAD -> devices.filter { it.isGameController }
            DeviceFilter.STYLUS -> devices.filter { it.supportsStylus }
            DeviceFilter.EXTERNAL -> devices.filter { it.isExternal }
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Input Devices Overview",
                icon = Icons.Filled.Devices,
                metrics = listOf(
                    LabMetric("Total", devices.size.toString(), Icons.Filled.Devices, LabTone.PRIMARY),
                    LabMetric("Gamepads", devices.count { it.isGameController }.toString(), Icons.Filled.Gamepad, LabTone.SUCCESS),
                    LabMetric("Stylus", devices.count { it.supportsStylus }.toString(), Icons.Filled.Edit, LabTone.INFO),
                    LabMetric("External", devices.count { it.isExternal }.toString(), Icons.Filled.Usb, LabTone.NEUTRAL),
                ),
            )
        }

        item {
            HostInputSystemCard(
                summary = hostSummary,
                keyboardLayoutSpec = remember(lab) { lab.getKeyboardLayoutQuerySpec() },
            )
        }

        item {
            LiveEventCaptureCard(lab = lab, latestEvent = latestEvent, onClear = { lab.clearLatestEvent() })
        }

        item {
            LabSectionCard(
                title = "Connected Input Devices (${filteredDevices.size}/${devices.size})",
                subtitle = "Tap any device to inspect motion ranges & sources",
                headerAction = {
                    IconButton(onClick = { lab.refreshDevices() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh devices")
                    }
                },
            ) {
                LabSwitchRow("Use observeDevices() Flow", useFlowStream, { useFlowStream = it })
                LabChipSelector(DeviceFilter.entries, selectedFilter, { selectedFilter = it }, { it.label })
            }
        }

        if (filteredDevices.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Filled.DevicesOther,
                    title = "No Matching Input Devices",
                    subtitle = "No devices found for filter '${selectedFilter.label}'.",
                    actionLabel = "Refresh",
                    onAction = { lab.refreshDevices(); Unit },
                )
            }
        } else {
            items(filteredDevices, key = { it.id }) { device ->
                DeviceSummaryCard(
                    device = device,
                    onClick = { inspectedDevice = lab.getDeviceInfo(device.id) ?: device },
                )
            }
        }
    }

    inspectedDevice?.let { device ->
        DeviceDetailDialog(device = device, onDismiss = { inspectedDevice = null })
    }
}

/** Card that captures and displays the latest [InputEventSnapshot] from [InputDeviceControllerLab]. */
@Composable
private fun LiveEventCaptureCard(
    lab: InputDeviceControllerLab,
    latestEvent: InputEventSnapshot?,
    onClear: () -> Unit,
) {
    LabSectionCard(
        title = "Live Motion & Key Capture Pad",
        subtitle = "Touch, draw with stylus, or press gamepad/keyboard keys below",
        headerAction = {
            IconButton(onClick = onClear, enabled = latestEvent != null) {
                Icon(Icons.Filled.Clear, contentDescription = "Clear event")
            }
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(140.dp),
            shape = RoundedCornerShape(DroidSpacing.tileCorner),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        object : View(context) {
                            init {
                                isFocusable = true
                                isFocusableInTouchMode = true
                            }
                            override fun onTouchEvent(event: MotionEvent): Boolean {
                                requestFocus()
                                lab.recordMotionEvent(event)
                                return true
                            }
                            override fun onGenericMotionEvent(event: MotionEvent): Boolean {
                                lab.recordMotionEvent(event)
                                return true
                            }
                            override fun onHoverEvent(event: MotionEvent): Boolean {
                                lab.recordMotionEvent(event)
                                return true
                            }
                            override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
                                lab.recordKeyEvent(event)
                                return true
                            }
                            override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
                                lab.recordKeyEvent(event)
                                return true
                            }
                        }
                    },
                )
                Text(
                    text = "Interactive Surface\n(Tap to focus for Key/Gamepad events)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        when (latestEvent) {
            null -> Text("No input events recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            is InputEventSnapshot.Motion -> {
                HorizontalDivider()
                LabStatusBadge("MotionEvent • ${latestEvent.actionName}", tone = LabTone.INFO)
                LabKeyValueRow(
                    label = "Event Timestamp",
                    value = LabFormatters.formatTimestamp(latestEvent.timestampMs),
                    monospace = true,
                )
                LabKeyValueList(
                    "Device" to "${latestEvent.deviceName} (#${latestEvent.deviceId})",
                    "Tool Type" to "${latestEvent.toolTypeName} (${latestEvent.toolType})",
                    "Classification (API 29+)" to latestEvent.classificationName,
                    "Pointers" to latestEvent.pointerCount.toString(),
                    "Position (X, Y)" to "${"%.1f".format(latestEvent.x)}, ${"%.1f".format(latestEvent.y)}",
                    "Raw (X, Y)" to "${"%.1f".format(latestEvent.rawX)}, ${"%.1f".format(latestEvent.rawY)}",
                    "Pressure / Size" to "${"%.2f".format(latestEvent.pressure)} / ${"%.2f".format(latestEvent.size)}",
                    "Touch Major / Minor" to "${"%.1f".format(latestEvent.touchMajor)} / ${"%.1f".format(latestEvent.touchMinor)}",
                    "Tool Major / Minor" to "${"%.1f".format(latestEvent.toolMajor)} / ${"%.1f".format(latestEvent.toolMinor)}",
                    "Precision (X, Y)" to "${"%.2f".format(latestEvent.xPrecision)} / ${"%.2f".format(latestEvent.yPrecision)}",
                    "Tilt / Orientation" to "${"%.2f".format(latestEvent.tiltRadians)} rad / ${"%.2f".format(latestEvent.orientationRadians)} rad",
                    "Buttons / ActionBtn" to "0x${latestEvent.buttonState.toString(16)} / ${latestEvent.actionButton}",
                    "Meta / Flags / Edge" to "0x${latestEvent.metaState.toString(16)} / 0x${latestEvent.flags.toString(16)} / 0x${latestEvent.edgeFlags.toString(16)}",
                    "Down / Event Nanos" to "${latestEvent.downTimeMs} ms / ${latestEvent.eventTimeNanos} ns",
                    "History (${latestEvent.historySize})" to latestEvent.historicalSummary,
                    "Verified (API 30+)" to if (latestEvent.verifiedInputEvent) "Yes" else "No",
                    monospace = true,
                )
                if (latestEvent.axisValues.isNotEmpty()) {
                    Text(
                        text = "Axes: " + latestEvent.axisValues.entries.joinToString { (k, v) -> "$k=${"%.2f".format(v)}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            is InputEventSnapshot.Key -> {
                HorizontalDivider()
                LabStatusBadge("KeyEvent • ${latestEvent.actionName}", tone = LabTone.PRIMARY)
                LabKeyValueRow(
                    label = "Event Timestamp",
                    value = LabFormatters.formatTimestamp(latestEvent.timestampMs),
                    monospace = true,
                )
                LabKeyValueList(
                    "Device" to "${latestEvent.deviceName} (#${latestEvent.deviceId})",
                    "KeyCode" to "${latestEvent.keyCodeName} (${latestEvent.keyCode})",
                    "Scan Code" to latestEvent.scanCode.toString(),
                    "Repeat Count" to latestEvent.repeatCount.toString(),
                    "Gamepad Button" to if (latestEvent.isGamepadButton) "Yes" else "No",
                    monospace = true,
                )
            }
        }
    }
}

/** Clickable summary card displaying key properties of a [ConnectedInputDeviceInfo]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceSummaryCard(device: ConnectedInputDeviceInfo, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(DroidSpacing.cardCorner),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(DroidSpacing.lg), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(device.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                LabStatusBadge("ID ${device.id}", tone = LabTone.NEUTRAL)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (device.isGameController) LabStatusBadge("Game Controller", tone = LabTone.SUCCESS)
                if (device.supportsStylus) LabStatusBadge("Stylus", tone = LabTone.INFO)
                LabStatusBadge(if (device.isExternal) "External" else "Built-in", tone = if (device.isExternal) LabTone.PRIMARY else LabTone.NEUTRAL)
                if (device.isVirtual) LabStatusBadge("Virtual", tone = LabTone.NEUTRAL)
                device.sourcesDecoded.forEach { LabStatusBadge(it.name, tone = LabTone.NEUTRAL) }
            }
            Text(
                text = "VID: 0x${device.vendorId.toString(16)} • PID: 0x${device.productId.toString(16)} • ${device.motionRanges.size} motion axes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Dialog showing detailed metadata and motion axis ranges for a [ConnectedInputDeviceInfo]. */
@Composable
private fun DeviceDetailDialog(device: ConnectedInputDeviceInfo, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(device.name) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LabKeyValueList(
                    "ID" to device.id.toString(),
                    "Vendor ID" to "0x${device.vendorId.toString(16)}",
                    "Product ID" to "0x${device.productId.toString(16)}",
                    "Controller #" to device.controllerNumber.toString(),
                    "Keyboard Type" to device.keyboardTypeLabel,
                    "Battery (API 31+)" to device.batteryStatusLabel,
                    "View Behavior (API 34+)" to device.viewBehaviorSummary,
                    "Keys Probe" to device.hasKeysSummary,
                    monospace = true,
                )
                LabBooleanList(
                    "External" to device.isExternal,
                    "Virtual" to device.isVirtual,
                    "Microphone" to device.hasMicrophone,
                    "Game Controller" to device.isGameController,
                    "Supports Stylus" to device.supportsStylus,
                    "LightsManager (API 31+)" to device.hasLightsManager,
                    "VibratorManager (API 31+)" to device.hasVibratorManager,
                    "SensorManager (API 31+)" to device.hasSensorManager,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                if (device.descriptor.isNotBlank()) {
                    Text("Descriptor: ${device.descriptor}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Motion Ranges (${device.motionRanges.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                if (device.motionRanges.isEmpty()) {
                    Text("No motion axes reported.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    device.motionRanges.forEach { axis ->
                        Text(
                            text = "${axis.axisName}: [${axis.min}..${axis.max}] range=${axis.range} flat=${axis.flat} fuzz=${axis.fuzz} res=${axis.resolution}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Collapsible card showing [HostInputSystemSummary] policy and USI diagnostics. */
@Composable
private fun HostInputSystemCard(
    summary: HostInputSystemSummary,
    keyboardLayoutSpec: Pair<String, String>,
) {
    LabCollapsibleSection(
        title = "Host InputManager Policy & USI",
        subtitle = "USI: ${summary.hostUsiVersionSummary} • ${summary.deviceIds.size} device IDs",
        icon = Icons.Filled.Devices,
    ) {
        LabKeyValueList(
            "Host USI Version (API 34+)" to summary.hostUsiVersionSummary,
            "Max Obscuring Opacity (API 31+)" to (summary.maximumObscuringOpacityForTouch?.let { "%.2f".format(it) } ?: "N/A"),
            "Stylus Pointer Icon (API 34+)" to (summary.isStylusPointerIconEnabled?.toString() ?: "N/A"),
            "InputDevice.getDeviceIds()" to summary.deviceIds.joinToString(),
            "Layout Query Action" to keyboardLayoutSpec.first,
            "Layout Metadata Key" to keyboardLayoutSpec.second,
            monospace = true,
        )
    }
}
