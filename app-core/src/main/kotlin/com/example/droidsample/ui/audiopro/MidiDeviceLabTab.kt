package com.example.droidsample.ui.audiopro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.audiopro.MidiDeviceLab
import com.example.droidsample.audiopro.MidiDirection
import com.example.droidsample.audiopro.MidiEndpointInfo
import com.example.droidsample.audiopro.MidiLabState
import com.example.droidsample.audiopro.MidiPacketLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Preset MIDI note pairing a display [label] with its MIDI [noteNumber]. */
private data class MidiQuickNote(val label: String, val noteNumber: Int)

private val MIDI_QUICK_NOTES = listOf(
    MidiQuickNote("C4", 60),
    MidiQuickNote("D4", 62),
    MidiQuickNote("E4", 64),
    MidiQuickNote("F4", 65),
    MidiQuickNote("G4", 67),
    MidiQuickNote("A4", 69),
    MidiQuickNote("B4", 71),
    MidiQuickNote("C5", 72),
)

/** Tab for discovering MIDI endpoints, sending note/CC/hex packets, and inspecting packet logs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MidiDeviceLabTab(
    lab: MidiDeviceLab,
    midiState: MidiLabState,
    packetLogs: List<MidiPacketLog>,
    isDiscovering: Boolean,
    onToggleDiscovery: (Boolean) -> Unit,
    onActionFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var channel by remember { mutableIntStateOf(1) }
    var noteNumber by remember { mutableIntStateOf(60) }
    var velocity by remember { mutableIntStateOf(100) }
    var ccController by remember { mutableIntStateOf(1) }
    var ccValue by remember { mutableIntStateOf(64) }
    var pitchBend by remember { mutableIntStateOf(8192) }
    var rawHexInput by remember { mutableStateOf("90 3C 64") }
    var lastIncomingPacket by remember { mutableStateOf<MidiPacketLog?>(null) }

    LaunchedEffect(lab) {
        lab.incomingPackets.collect { packet ->
            lastIncomingPacket = packet
        }
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Discovery & Status Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Piano, contentDescription = null)
                        Column {
                            Text(
                                text = "Hot-Plug Discovery",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = when (midiState) {
                                    is MidiLabState.Unsupported -> "MIDI Unavailable"
                                    is MidiLabState.Error -> "Error"
                                    is MidiLabState.Ready -> {
                                        val devCount = midiState.devices.size
                                        "Found $devCount endpoint(s)"
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = isDiscovering,
                        enabled = midiState !is MidiLabState.Unsupported,
                        onCheckedChange = onToggleDiscovery,
                    )
                }

                OutlinedButton(
                    onClick = { lab.refreshDevices() },
                    enabled = midiState !is MidiLabState.Unsupported,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Enumerate MIDI Endpoints")
                }

                lastIncomingPacket?.let { incoming ->
                    Text(
                        text = "Last Incoming: ${incoming.summary} [${incoming.rawHex}]",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        when (midiState) {
            is MidiLabState.Unsupported -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Text(
                        text = midiState.reason,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            is MidiLabState.Error -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Text(
                        text = midiState.message,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            is MidiLabState.Ready -> {
                // Endpoints List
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
                            Text(
                                text = "MIDI Endpoints",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (midiState.activeDeviceId != null) {
                                Text(
                                    text = "InPort: ${if (midiState.isInputPortOpen) "Open" else "—"}  •  OutPort: ${if (midiState.isOutputPortOpen) "Open" else "—"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        if (midiState.devices.isEmpty()) {
                            Text(
                                text = "No MIDI devices detected. Connect a USB/Bluetooth MIDI controller or start a virtual MIDI synth.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            midiState.devices.forEachIndexed { idx, endpoint ->
                                if (idx > 0) HorizontalDivider()
                                EndpointRow(
                                    endpoint = endpoint,
                                    isActive = midiState.activeDeviceId == endpoint.deviceId,
                                    onOpen = { inPort, outPort ->
                                        lab.openDevice(
                                            deviceId = endpoint.deviceId,
                                            inputPortIndex = inPort,
                                            outputPortIndex = outPort,
                                        ).onFailure {
                                            onActionFeedback(it.message ?: "Failed to open MIDI device")
                                        }
                                    },
                                    onClose = { lab.closeActiveDevice() },
                                )
                            }
                        }
                    }
                }

                val canSend = midiState.isInputPortOpen

                // NoteOn / NoteOff Controls
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Note & Channel Messages",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )

                        Text("Channel: $channel", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = channel.toFloat(),
                            onValueChange = { channel = it.roundToInt().coerceIn(1, 16) },
                            valueRange = 1f..16f,
                            steps = 14,
                        )

                        Text("Note: #$noteNumber", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = noteNumber.toFloat(),
                            onValueChange = { noteNumber = it.roundToInt().coerceIn(0, 127) },
                            valueRange = 0f..127f,
                        )

                        Text("Velocity: $velocity", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = velocity.toFloat(),
                            onValueChange = { velocity = it.roundToInt().coerceIn(0, 127) },
                            valueRange = 0f..127f,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    lab.sendNoteOn(channel, noteNumber, velocity).onFailure {
                                        onActionFeedback(it.message ?: "Send NoteOn failed")
                                    }
                                },
                                enabled = canSend,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Send Note On")
                            }
                            OutlinedButton(
                                onClick = {
                                    lab.sendNoteOff(channel, noteNumber, 0).onFailure {
                                        onActionFeedback(it.message ?: "Send NoteOff failed")
                                    }
                                },
                                enabled = canSend,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Send Note Off")
                            }
                        }

                        Text(
                            text = "Quick Note Pad (Tap sends Note On)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MIDI_QUICK_NOTES.forEach { qn ->
                                OutlinedButton(
                                    onClick = {
                                        noteNumber = qn.noteNumber
                                        lab.sendNoteOn(channel, qn.noteNumber, velocity).onFailure {
                                            onActionFeedback(it.message ?: "Send NoteOn failed")
                                        }
                                    },
                                    enabled = canSend,
                                ) {
                                    Text(qn.label)
                                }
                            }
                        }
                    }
                }

                // Control Change & Pitch Bend
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Control Change & Pitch Bend",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )

                        Text("CC Number: #$ccController", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = ccController.toFloat(),
                            onValueChange = { ccController = it.roundToInt().coerceIn(0, 127) },
                            valueRange = 0f..127f,
                        )

                        Text("CC Value: $ccValue", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = ccValue.toFloat(),
                            onValueChange = { ccValue = it.roundToInt().coerceIn(0, 127) },
                            valueRange = 0f..127f,
                        )

                        Button(
                            onClick = {
                                lab.sendControlChange(channel, ccController, ccValue).onFailure {
                                    onActionFeedback(it.message ?: "Send CC failed")
                                }
                            },
                            enabled = canSend,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Send CC #$ccController = $ccValue")
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Text("Pitch Bend: $pitchBend (Center 8192)", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = pitchBend.toFloat(),
                            onValueChange = { pitchBend = it.roundToInt().coerceIn(0, 16383) },
                            valueRange = 0f..16383f,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    lab.sendPitchBend(channel, pitchBend).onFailure {
                                        onActionFeedback(it.message ?: "Send Pitch Bend failed")
                                    }
                                },
                                enabled = canSend,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Send Pitch Bend")
                            }
                            OutlinedButton(
                                onClick = {
                                    pitchBend = 8192
                                    lab.sendPitchBend(channel, 8192).onFailure {
                                        onActionFeedback(it.message ?: "Center Pitch Bend failed")
                                    }
                                },
                                enabled = canSend,
                            ) {
                                Text("Center")
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Text(
                            text = "Raw Hex Payload",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = rawHexInput,
                                onValueChange = { rawHexInput = it },
                                label = { Text("Hex Bytes (e.g. 90 3C 64)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    val bytes = parseHexBytes(rawHexInput)
                                    if (bytes == null) {
                                        onActionFeedback("Invalid hex bytes (use space-separated 2-digit hex)")
                                    } else {
                                        lab.sendRawBytes(bytes).onFailure {
                                            onActionFeedback(it.message ?: "Send Raw failed")
                                        }
                                    }
                                },
                                enabled = canSend,
                            ) {
                                Text("Send")
                            }
                        }
                    }
                }
            }
        }

        // Live MIDI Packet Log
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
                    Text(
                        text = "Live MIDI Packet Log (${packetLogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedButton(
                        onClick = { lab.clearLogs() },
                        enabled = packetLogs.isNotEmpty(),
                    ) {
                        Icon(Icons.Filled.Clear, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }

                if (packetLogs.isEmpty()) {
                    Text(
                        text = "No MIDI packets logged yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    packetLogs.take(40).forEachIndexed { idx, entry ->
                        if (idx > 0) HorizontalDivider()
                        PacketLogRow(entry = entry, timeFormat = timeFormat)
                    }
                }
            }
        }
    }
}

/** Row displaying a MIDI [endpoint] with input/output port selectors and open/close actions. */
@Composable
private fun EndpointRow(
    endpoint: MidiEndpointInfo,
    isActive: Boolean,
    onOpen: (inputPortIndex: Int, outputPortIndex: Int) -> Unit,
    onClose: () -> Unit,
) {
    var selectedInPort by remember(endpoint.deviceId) { mutableIntStateOf(0) }
    var selectedOutPort by remember(endpoint.deviceId) { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = endpoint.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val details = buildString {
                    append(endpoint.type.label)
                    if (endpoint.manufacturer.isNotBlank()) append(" • ${endpoint.manufacturer}")
                    append(" • In:${endpoint.inputPortCount} Out:${endpoint.outputPortCount}")
                    if (endpoint.isPrivate) append(" • Private")
                }
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isActive) {
                OutlinedButton(onClick = onClose) {
                    Text("Close")
                }
            } else {
                Button(onClick = { onOpen(selectedInPort, selectedOutPort) }) {
                    Text("Open")
                }
            }
        }

        if (!isActive && (endpoint.inputPortCount > 1 || endpoint.outputPortCount > 1)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (endpoint.inputPortCount > 1) {
                    AssistChip(
                        onClick = {
                            selectedInPort = (selectedInPort + 1) % endpoint.inputPortCount
                        },
                        label = { Text("In Port: $selectedInPort") },
                    )
                }
                if (endpoint.outputPortCount > 1) {
                    AssistChip(
                        onClick = {
                            selectedOutPort = (selectedOutPort + 1) % endpoint.outputPortCount
                        },
                        label = { Text("Out Port: $selectedOutPort") },
                    )
                }
            }
        }
    }
}

/** Row formatting a single incoming or outgoing [MidiPacketLog] entry with its timestamp. */
@Composable
private fun PacketLogRow(
    entry: MidiPacketLog,
    timeFormat: SimpleDateFormat,
) {
    val dirLabel = if (entry.direction == MidiDirection.INCOMING) "IN" else "OUT"
    val dirColor = if (entry.direction == MidiDirection.INCOMING) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "[$dirLabel] ${entry.summary}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = dirColor,
            )
            Text(
                text = timeFormat.format(Date(entry.timestampMs)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "${entry.deviceName} (port ${entry.portIndex}) • ${entry.rawHex}",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Parses whitespace-separated hex byte tokens into a [ByteArray], or returns null if invalid. */
private fun parseHexBytes(input: String): ByteArray? {
    val tokens = input.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    val bytes = ByteArray(tokens.size)
    for (i in tokens.indices) {
        val parsed = tokens[i].toIntOrNull(16) ?: return null
        if (parsed !in 0..255) return null
        bytes[i] = parsed.toByte()
    }
    return bytes
}
