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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import com.example.droidsample.input.InputDeviceControllerLab
import com.example.droidsample.input.InputEventSnapshot

/** Filter categories for listing connected input devices. */
private enum class DeviceFilter(val label: String) {
    ALL("All"),
    GAMEPAD("Gamepads"),
    STYLUS("Stylus"),
    EXTERNAL("External"),
}

/** Tab for inspecting connected input devices, filtering by type, and capturing live [InputEventSnapshot]s. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InputDevicesTab(
    lab: InputDeviceControllerLab,
    modifier: Modifier = Modifier,
) {
    var useFlowStream by remember { mutableStateOf(false) }
    val stateFlowDevices by lab.devices.collectAsStateWithLifecycle()
    val observedDevices by remember(lab) { lab.observeDevices() }
        .collectAsStateWithLifecycle(initialValue = stateFlowDevices)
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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            LiveEventCaptureCard(
                lab = lab,
                latestEvent = latestEvent,
                onClear = { lab.clearLatestEvent() },
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connected Input Devices (${filteredDevices.size}/${devices.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Tap any device to inspect motion ranges & sources",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { lab.refreshDevices() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh devices")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Use observeDevices() Flow",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Switch(
                            checked = useFlowStream,
                            onCheckedChange = { useFlowStream = it },
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DeviceFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                            )
                        }
                    }
                }
            }
        }

        if (filteredDevices.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No matching input devices found for filter '${selectedFilter.label}'.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(filteredDevices, key = { it.id }) { device ->
                DeviceSummaryCard(
                    device = device,
                    onClick = {
                        inspectedDevice = lab.getDeviceInfo(device.id) ?: device
                    },
                )
            }
        }
    }

    inspectedDevice?.let { device ->
        DeviceDetailDialog(
            device = device,
            onDismiss = { inspectedDevice = null },
        )
    }
}

/** Card that captures and displays the latest [InputEventSnapshot] from [InputDeviceControllerLab]. */
@Composable
private fun LiveEventCaptureCard(
    lab: InputDeviceControllerLab,
    latestEvent: InputEventSnapshot?,
    onClear: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InputSectionHeader(
                    title = "Live Motion & Key Capture Pad",
                    subtitle = "Touch, draw with stylus, or press gamepad/keyboard keys below",
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onClear,
                    enabled = latestEvent != null,
                ) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear event")
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                ),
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
                null -> {
                    Text(
                        text = "No input events recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is InputEventSnapshot.Motion -> {
                    HorizontalDivider()
                    Text(
                        text = "MotionEvent • ${latestEvent.actionName}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    InputKeyValueRow("Device", "${latestEvent.deviceName} (#${latestEvent.deviceId})")
                    InputKeyValueRow("Tool Type", "${latestEvent.toolTypeName} (${latestEvent.toolType})")
                    InputKeyValueRow("Pointers", latestEvent.pointerCount.toString())
                    InputKeyValueRow(
                        "Position (X, Y)",
                        "${"%.1f".format(latestEvent.x)}, ${"%.1f".format(latestEvent.y)}",
                    )
                    InputKeyValueRow(
                        "Pressure / Size",
                        "${"%.2f".format(latestEvent.pressure)} / ${"%.2f".format(latestEvent.size)}",
                    )
                    InputKeyValueRow(
                        "Tilt / Orientation",
                        "${"%.2f".format(latestEvent.tiltRadians)} rad / ${"%.2f".format(latestEvent.orientationRadians)} rad",
                    )
                    InputKeyValueRow("Button State", "0x${latestEvent.buttonState.toString(16)}")
                    if (latestEvent.axisValues.isNotEmpty()) {
                        Text(
                            text = "Axes: " + latestEvent.axisValues.entries.joinToString { (k, v) ->
                                "$k=${"%.2f".format(v)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is InputEventSnapshot.Key -> {
                    HorizontalDivider()
                    Text(
                        text = "KeyEvent • ${latestEvent.actionName}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    InputKeyValueRow("Device", "${latestEvent.deviceName} (#${latestEvent.deviceId})")
                    InputKeyValueRow("KeyCode", "${latestEvent.keyCodeName} (${latestEvent.keyCode})")
                    InputKeyValueRow("Scan Code", latestEvent.scanCode.toString())
                    InputKeyValueRow("Repeat Count", latestEvent.repeatCount.toString())
                    InputKeyValueRow(
                        "Gamepad Button",
                        if (latestEvent.isGamepadButton) "Yes" else "No",
                    )
                }
            }
        }
    }
}

/** Clickable summary card displaying key properties of a [ConnectedInputDeviceInfo]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceSummaryCard(
    device: ConnectedInputDeviceInfo,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "ID ${device.id}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (device.isGameController) {
                    InputStatusPill("Game Controller", active = true)
                }
                if (device.supportsStylus) {
                    InputStatusPill("Stylus", active = true)
                }
                InputStatusPill(
                    text = if (device.isExternal) "External" else "Built-in",
                    active = device.isExternal,
                )
                if (device.isVirtual) {
                    InputStatusPill("Virtual", active = false)
                }
                device.sourcesDecoded.forEach { source ->
                    InputStatusPill(source.name, active = false)
                }
            }

            Text(
                text = "VID: 0x${device.vendorId.toString(16)} • PID: 0x${device.productId.toString(16)} • ${device.motionRanges.size} motion axes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Dialog showing detailed metadata for a selected [ConnectedInputDeviceInfo]. */
@Composable
private fun DeviceDetailDialog(
    device: ConnectedInputDeviceInfo,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(device.name) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                InputKeyValueRow("ID", device.id.toString())
                InputKeyValueRow("Vendor ID", "0x${device.vendorId.toString(16)}")
                InputKeyValueRow("Product ID", "0x${device.productId.toString(16)}")
                InputKeyValueRow("External", if (device.isExternal) "Yes" else "No")
                InputKeyValueRow("Virtual", if (device.isVirtual) "Yes" else "No")
                InputKeyValueRow("Microphone", if (device.hasMicrophone) "Yes" else "No")
                InputKeyValueRow("Game Controller", if (device.isGameController) "Yes" else "No")
                InputKeyValueRow("Supports Stylus", if (device.supportsStylus) "Yes" else "No")

                if (device.descriptor.isNotBlank()) {
                    Text(
                        text = "Descriptor: ${device.descriptor}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Motion Ranges (${device.motionRanges.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (device.motionRanges.isEmpty()) {
                    Text(
                        text = "No motion axes reported.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
