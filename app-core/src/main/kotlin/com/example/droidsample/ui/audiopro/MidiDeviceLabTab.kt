package com.example.droidsample.ui.audiopro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.audiopro.MidiDeviceLab
import com.example.droidsample.audiopro.MidiDirection
import com.example.droidsample.audiopro.MidiEndpointInfo
import com.example.droidsample.audiopro.MidiLabState
import com.example.droidsample.audiopro.MidiPacketLog
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

/** Preset MIDI note pairing a display [label] with its MIDI [noteNumber]. */
private data class MidiQuickNote(val label: String, val noteNumber: Int)

private val MIDI_QUICK_NOTES = listOf(
    MidiQuickNote("C4", 60), MidiQuickNote("D4", 62), MidiQuickNote("E4", 64), MidiQuickNote("F4", 65),
    MidiQuickNote("G4", 67), MidiQuickNote("A4", 69), MidiQuickNote("B4", 71), MidiQuickNote("C5", 72),
)

/** Tab for discovering MIDI endpoints, sending note/CC/hex packets, and inspecting packet logs. */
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

    LaunchedEffect(lab) { lab.incomingPackets.collect { lastIncomingPacket = it } }

    val statusText = when (midiState) {
        is MidiLabState.Unsupported -> "MIDI Unavailable"
        is MidiLabState.Error -> "Error"
        is MidiLabState.Ready -> "Found ${midiState.devices.size} endpoint(s)"
    }

    val formattedLogs = remember(packetLogs) {
        packetLogs.take(40).map { entry ->
            val dir = if (entry.direction == MidiDirection.INCOMING) "IN" else "OUT"
            "[$dir] ${LabFormatters.formatTimestamp(entry.timestampMs)} | ch=${entry.channel} ${entry.messageType.label} (${entry.data1},${entry.data2}) | ${entry.summary} | ${entry.deviceName} (port ${entry.portIndex}) • ${entry.rawHex}"
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Hot-Plug Discovery",
                subtitle = statusText,
                icon = Icons.Filled.Piano,
                badge = { LabStatusBadge(if (isDiscovering) "Scanning" else "Idle", if (isDiscovering) LabTone.SUCCESS else LabTone.NEUTRAL) },
            ) {
                LabSwitchRow("Auto-Discovery Callback", isDiscovering, onToggleDiscovery, enabled = midiState !is MidiLabState.Unsupported)
                LabActionRow(
                    listOf(
                        LabAction("Enumerate MIDI Endpoints", { lab.refreshDevices(); Unit }, Icons.Filled.Refresh, LabActionStyle.OUTLINED, midiState !is MidiLabState.Unsupported),
                    ),
                )
                lastIncomingPacket?.let {
                    LabBanner(title = "Last Incoming", message = "${it.summary} [${it.rawHex}]", tone = LabTone.INFO)
                }
            }
        }

        when (midiState) {
            is MidiLabState.Unsupported -> item { LabBanner(title = "MIDI Unsupported", message = midiState.reason, tone = LabTone.ERROR) }
            is MidiLabState.Error -> item { LabBanner(title = "MIDI Error", message = midiState.message, tone = LabTone.ERROR) }
            is MidiLabState.Ready -> {
                item {
                    val activeBadge: (@Composable () -> Unit)? = if (midiState.activeDeviceId != null) {
                        {
                            LabStatusBadge(
                                "In:${if (midiState.isInputPortOpen) "Open" else "—"} Out:${if (midiState.isOutputPortOpen) "Open" else "—"}",
                                LabTone.PRIMARY,
                            )
                        }
                    } else null
                    LabSectionCard("MIDI Endpoints", badge = activeBadge) {
                        if (midiState.devices.isEmpty()) {
                            LabEmptyState(Icons.Filled.Piano, "No MIDI Devices Detected", "Connect a USB/Bluetooth MIDI controller or start a virtual MIDI synth.")
                        } else {
                            midiState.devices.forEachIndexed { idx, endpoint ->
                                if (idx > 0) HorizontalDivider()
                                EndpointRow(
                                    endpoint = endpoint,
                                    isActive = midiState.activeDeviceId == endpoint.deviceId,
                                    onOpen = { inPort, outPort ->
                                        lab.openDevice(deviceId = endpoint.deviceId, inputPortIndex = inPort, outputPortIndex = outPort)
                                            .onFailure { onActionFeedback(it.message ?: "Failed to open MIDI device") }
                                    },
                                    onClose = { lab.closeActiveDevice() },
                                )
                            }
                        }
                    }
                }

                val canSend = midiState.isInputPortOpen

                item {
                    LabSectionCard("Note & Channel Messages", icon = Icons.Filled.MusicNote) {
                        LabLabeledSlider("Channel", channel.toFloat(), { channel = it.roundToInt().coerceIn(1, 16) }, "$channel", valueRange = 1f..16f, steps = 14)
                        LabLabeledSlider("Note", noteNumber.toFloat(), { noteNumber = it.roundToInt().coerceIn(0, 127) }, "#$noteNumber", valueRange = 0f..127f)
                        LabLabeledSlider("Velocity", velocity.toFloat(), { velocity = it.roundToInt().coerceIn(0, 127) }, "$velocity", valueRange = 0f..127f)
                        LabActionRow(
                            listOf(
                                LabAction("Send Note On", { lab.sendNoteOn(channel, noteNumber, velocity).onFailure { onActionFeedback(it.message ?: "Send NoteOn failed") } }, style = LabActionStyle.FILLED, enabled = canSend),
                                LabAction("Send Note Off", { lab.sendNoteOff(channel, noteNumber, 0).onFailure { onActionFeedback(it.message ?: "Send NoteOff failed") } }, style = LabActionStyle.OUTLINED, enabled = canSend),
                            ),
                        )
                        Text("Quick Note Pad (Tap sends Note On)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LabQuickActions(
                            *MIDI_QUICK_NOTES.map { qn ->
                                qn.label to {
                                    noteNumber = qn.noteNumber
                                    lab.sendNoteOn(channel, qn.noteNumber, velocity).onFailure { onActionFeedback(it.message ?: "Send NoteOn failed") }
                                    Unit
                                }
                            }.toTypedArray(),
                            style = LabActionStyle.OUTLINED,
                            enabled = canSend,
                        )
                    }
                }

                item {
                    LabSectionCard("Control Change & Pitch Bend", icon = Icons.Filled.Tune) {
                        LabLabeledSlider("CC Number", ccController.toFloat(), { ccController = it.roundToInt().coerceIn(0, 127) }, "#$ccController", valueRange = 0f..127f)
                        LabLabeledSlider("CC Value", ccValue.toFloat(), { ccValue = it.roundToInt().coerceIn(0, 127) }, "$ccValue", valueRange = 0f..127f)
                        LabActionRow(
                            listOf(
                                LabAction("Send CC #$ccController = $ccValue", {
                                    lab.sendControlChange(channel, ccController, ccValue).onFailure { onActionFeedback(it.message ?: "Send CC failed") }
                                }, style = LabActionStyle.FILLED, enabled = canSend),
                            ),
                        )
                        HorizontalDivider()
                        LabLabeledSlider("Pitch Bend (Center 8192)", pitchBend.toFloat(), { pitchBend = it.roundToInt().coerceIn(0, 16383) }, "$pitchBend", valueRange = 0f..16383f)
                        LabActionRow(
                            listOf(
                                LabAction("Send Pitch Bend", { lab.sendPitchBend(channel, pitchBend).onFailure { onActionFeedback(it.message ?: "Send Pitch Bend failed") } }, style = LabActionStyle.FILLED, enabled = canSend),
                                LabAction("Center", { pitchBend = 8192; lab.sendPitchBend(channel, 8192).onFailure { onActionFeedback(it.message ?: "Center Pitch Bend failed") } }, style = LabActionStyle.OUTLINED, enabled = canSend),
                            ),
                        )
                        HorizontalDivider()
                        LabTextField(rawHexInput, { rawHexInput = it }, "Raw Hex Bytes (e.g. 90 3C 64)", monospace = true)
                        LabActionRow(
                            listOf(
                                LabAction("Send Raw Hex", {
                                    val bytes = parseHexBytes(rawHexInput)
                                    if (bytes == null) {
                                        onActionFeedback("Invalid hex bytes (use space-separated 2-digit hex)")
                                    } else {
                                        lab.sendRawBytes(bytes).onFailure { onActionFeedback(it.message ?: "Send Raw failed") }
                                    }
                                }, Icons.AutoMirrored.Filled.Send, LabActionStyle.TONAL, canSend),
                            ),
                        )
                    }
                }
            }
        }

        item {
            LabLogConsole("Live MIDI Packet Log", formattedLogs, onClear = { lab.clearLogs() }, emptyMessage = "No MIDI packets logged yet.")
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

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = DroidSpacing.xs), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(endpoint.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                val details = buildString {
                    append(endpoint.type.label)
                    if (endpoint.manufacturer.isNotBlank()) append(" • ${endpoint.manufacturer}")
                    if (endpoint.product.isNotBlank()) append(" (${endpoint.product})")
                    append(" • In:${endpoint.inputPortCount} Out:${endpoint.outputPortCount}")
                    if (endpoint.isPrivate) append(" • Private")
                }
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LabActionRow(
                listOf(
                    if (isActive) LabAction("Close", onClose, style = LabActionStyle.OUTLINED)
                    else LabAction("Open", { onOpen(selectedInPort, selectedOutPort) }, style = LabActionStyle.FILLED),
                ),
                modifier = Modifier.padding(start = DroidSpacing.sm),
            )
        }
        if (!isActive && (endpoint.inputPortCount > 1 || endpoint.outputPortCount > 1)) {
            Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                if (endpoint.inputPortCount > 1) {
                    AssistChip(onClick = { selectedInPort = (selectedInPort + 1) % endpoint.inputPortCount }, label = { Text("In Port: $selectedInPort") })
                }
                if (endpoint.outputPortCount > 1) {
                    AssistChip(onClick = { selectedOutPort = (selectedOutPort + 1) % endpoint.outputPortCount }, label = { Text("Out Port: $selectedOutPort") })
                }
            }
        }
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
