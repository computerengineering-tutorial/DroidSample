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
import androidx.compose.material.icons.filled.Send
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

    val statusText = when (midiState) {
        is MidiLabState.Unsupported -> "MIDI Unavailable"
        is MidiLabState.Error -> "Error"
        is MidiLabState.Ready -> "Found ${midiState.devices.size} endpoint(s)"
    }

    val formattedLogs = remember(packetLogs) {
        packetLogs.take(40).map { entry ->
            val dirLabel = if (entry.direction == MidiDirection.INCOMING) "IN" else "OUT"
            val ts = LabFormatters.formatTimestamp(entry.timestampMs)
            "[$dirLabel] $ts | ${entry.summary} | ${entry.deviceName} (port ${entry.portIndex}) • ${entry.rawHex}"
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Hot-Plug Discovery",
                subtitle = statusText,
                icon = Icons.Filled.Piano,
                badge = {
                    LabStatusBadge(
                        text = if (isDiscovering) "Scanning" else "Idle",
                        tone = if (isDiscovering) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabSwitchRow(
                    title = "Auto-Discovery Callback",
                    checked = isDiscovering,
                    enabled = midiState !is MidiLabState.Unsupported,
                    onCheckedChange = onToggleDiscovery,
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Enumerate MIDI Endpoints",
                            icon = Icons.Filled.Refresh,
                            style = LabActionStyle.OUTLINED,
                            enabled = midiState !is MidiLabState.Unsupported,
                            onClick = { lab.refreshDevices() },
                        ),
                    ),
                )

                lastIncomingPacket?.let { incoming ->
                    LabBanner(
                        title = "Last Incoming",
                        message = "${incoming.summary} [${incoming.rawHex}]",
                        tone = LabTone.INFO,
                    )
                }
            }
        }

        when (midiState) {
            is MidiLabState.Unsupported -> {
                item {
                    LabBanner(
                        title = "MIDI Unsupported",
                        message = midiState.reason,
                        tone = LabTone.ERROR,
                    )
                }
            }

            is MidiLabState.Error -> {
                item {
                    LabBanner(
                        title = "MIDI Error",
                        message = midiState.message,
                        tone = LabTone.ERROR,
                    )
                }
            }

            is MidiLabState.Ready -> {
                item {
                    LabSectionCard(
                        title = "MIDI Endpoints",
                        badge = if (midiState.activeDeviceId != null) {
                            {
                                LabStatusBadge(
                                    text = "In:${if (midiState.isInputPortOpen) "Open" else "—"} Out:${if (midiState.isOutputPortOpen) "Open" else "—"}",
                                    tone = LabTone.PRIMARY,
                                )
                            }
                        } else {
                            null
                        },
                    ) {
                        if (midiState.devices.isEmpty()) {
                            LabEmptyState(
                                icon = Icons.Filled.Piano,
                                title = "No MIDI Devices Detected",
                                subtitle = "Connect a USB/Bluetooth MIDI controller or start a virtual MIDI synth.",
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

                item {
                    LabSectionCard(
                        title = "Note & Channel Messages",
                        icon = Icons.Filled.MusicNote,
                    ) {
                        LabLabeledSlider(
                            label = "Channel",
                            value = channel.toFloat(),
                            onValueChange = { channel = it.roundToInt().coerceIn(1, 16) },
                            valueText = "$channel",
                            valueRange = 1f..16f,
                            steps = 14,
                        )
                        LabLabeledSlider(
                            label = "Note",
                            value = noteNumber.toFloat(),
                            onValueChange = { noteNumber = it.roundToInt().coerceIn(0, 127) },
                            valueText = "#$noteNumber",
                            valueRange = 0f..127f,
                        )
                        LabLabeledSlider(
                            label = "Velocity",
                            value = velocity.toFloat(),
                            onValueChange = { velocity = it.roundToInt().coerceIn(0, 127) },
                            valueText = "$velocity",
                            valueRange = 0f..127f,
                        )

                        LabActionRow(
                            actions = listOf(
                                LabAction(
                                    label = "Send Note On",
                                    style = LabActionStyle.FILLED,
                                    enabled = canSend,
                                    onClick = {
                                        lab.sendNoteOn(channel, noteNumber, velocity).onFailure {
                                            onActionFeedback(it.message ?: "Send NoteOn failed")
                                        }
                                    },
                                ),
                                LabAction(
                                    label = "Send Note Off",
                                    style = LabActionStyle.OUTLINED,
                                    enabled = canSend,
                                    onClick = {
                                        lab.sendNoteOff(channel, noteNumber, 0).onFailure {
                                            onActionFeedback(it.message ?: "Send NoteOff failed")
                                        }
                                    },
                                ),
                            ),
                        )

                        Text(
                            text = "Quick Note Pad (Tap sends Note On)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LabActionRow(
                            actions = MIDI_QUICK_NOTES.map { qn ->
                                LabAction(
                                    label = qn.label,
                                    style = LabActionStyle.OUTLINED,
                                    enabled = canSend,
                                    onClick = {
                                        noteNumber = qn.noteNumber
                                        lab.sendNoteOn(channel, qn.noteNumber, velocity).onFailure {
                                            onActionFeedback(it.message ?: "Send NoteOn failed")
                                        }
                                    },
                                )
                            },
                        )
                    }
                }

                item {
                    LabSectionCard(
                        title = "Control Change & Pitch Bend",
                        icon = Icons.Filled.Tune,
                    ) {
                        LabLabeledSlider(
                            label = "CC Number",
                            value = ccController.toFloat(),
                            onValueChange = { ccController = it.roundToInt().coerceIn(0, 127) },
                            valueText = "#$ccController",
                            valueRange = 0f..127f,
                        )
                        LabLabeledSlider(
                            label = "CC Value",
                            value = ccValue.toFloat(),
                            onValueChange = { ccValue = it.roundToInt().coerceIn(0, 127) },
                            valueText = "$ccValue",
                            valueRange = 0f..127f,
                        )

                        LabActionRow(
                            actions = listOf(
                                LabAction(
                                    label = "Send CC #$ccController = $ccValue",
                                    style = LabActionStyle.FILLED,
                                    enabled = canSend,
                                    onClick = {
                                        lab.sendControlChange(channel, ccController, ccValue).onFailure {
                                            onActionFeedback(it.message ?: "Send CC failed")
                                        }
                                    },
                                ),
                            ),
                        )

                        HorizontalDivider()

                        LabLabeledSlider(
                            label = "Pitch Bend (Center 8192)",
                            value = pitchBend.toFloat(),
                            onValueChange = { pitchBend = it.roundToInt().coerceIn(0, 16383) },
                            valueText = "$pitchBend",
                            valueRange = 0f..16383f,
                        )

                        LabActionRow(
                            actions = listOf(
                                LabAction(
                                    label = "Send Pitch Bend",
                                    style = LabActionStyle.FILLED,
                                    enabled = canSend,
                                    onClick = {
                                        lab.sendPitchBend(channel, pitchBend).onFailure {
                                            onActionFeedback(it.message ?: "Send Pitch Bend failed")
                                        }
                                    },
                                ),
                                LabAction(
                                    label = "Center",
                                    style = LabActionStyle.OUTLINED,
                                    enabled = canSend,
                                    onClick = {
                                        pitchBend = 8192
                                        lab.sendPitchBend(channel, 8192).onFailure {
                                            onActionFeedback(it.message ?: "Center Pitch Bend failed")
                                        }
                                    },
                                ),
                            ),
                        )

                        HorizontalDivider()

                        LabTextField(
                            value = rawHexInput,
                            onValueChange = { rawHexInput = it },
                            label = "Raw Hex Bytes (e.g. 90 3C 64)",
                            monospace = true,
                        )
                        LabActionRow(
                            actions = listOf(
                                LabAction(
                                    label = "Send Raw Hex",
                                    icon = Icons.Filled.Send,
                                    style = LabActionStyle.TONAL,
                                    enabled = canSend,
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
                                ),
                            ),
                        )
                    }
                }
            }
        }

        item {
            LabLogConsole(
                title = "Live MIDI Packet Log",
                logs = formattedLogs,
                onClear = { lab.clearLogs() },
                emptyMessage = "No MIDI packets logged yet.",
            )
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
            .padding(vertical = DroidSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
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
            LabActionRow(
                actions = listOf(
                    if (isActive) {
                        LabAction(label = "Close", style = LabActionStyle.OUTLINED, onClick = onClose)
                    } else {
                        LabAction(
                            label = "Open",
                            style = LabActionStyle.FILLED,
                            onClick = { onOpen(selectedInPort, selectedOutPort) },
                        )
                    },
                ),
                modifier = Modifier.padding(start = DroidSpacing.sm),
            )
        }

        if (!isActive && (endpoint.inputPortCount > 1 || endpoint.outputPortCount > 1)) {
            Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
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
