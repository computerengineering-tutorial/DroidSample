package com.example.droidsample.ui.audiopro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.audiopro.AdsrEnvelope
import com.example.droidsample.audiopro.PcmSynthGenerator
import com.example.droidsample.audiopro.SynthState
import com.example.droidsample.audiopro.SynthWaveform
import kotlin.math.roundToInt

/** Preset musical note pairing a [label] with its frequency in hertz ([freqHz]). */
private data class QuickNote(val label: String, val freqHz: Float)

private val QUICK_NOTES = listOf(
    QuickNote("C4", 261.63f),
    QuickNote("D4", 293.66f),
    QuickNote("E4", 329.63f),
    QuickNote("G4", 392.00f),
    QuickNote("A4", 440.00f),
    QuickNote("C5", 523.25f),
)

/** Tab for controlling [PcmSynthGenerator] waveforms, frequencies, notes, and live audio telemetry. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PcmSynthTab(
    synth: PcmSynthGenerator,
    synthState: SynthState,
    onActionFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Live Telemetry Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = if (synthState.isPlaying) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = if (synthState.isPlaying) "Synthesizer Active" else "Synthesizer Idle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "Session ID: ${synthState.audioSessionId}  •  Sample Rate: ${synthState.sampleRateHz} Hz",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Waveform: ${synthState.waveform.label}  •  ${synthState.frequencyHz.roundToInt()} Hz  •  Amp ${(synthState.amplitude * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                synthState.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    synth.startTone().onFailure {
                        onActionFeedback(it.message ?: "Failed to start tone")
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play Tone")
            }

            OutlinedButton(
                onClick = { synth.noteOff() },
                modifier = Modifier.weight(1f),
            ) {
                Text("Note Off")
            }

            OutlinedButton(
                onClick = { synth.stop() },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Icon(Icons.Filled.Stop, contentDescription = "Stop")
            }
        }

        OutlinedButton(
            onClick = {
                synth.prepare()
                    .onSuccess { sessionId ->
                        onActionFeedback("AudioTrack prepared (sessionId=$sessionId)")
                    }
                    .onFailure {
                        onActionFeedback(it.message ?: "Failed to prepare AudioTrack")
                    }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Prepare AudioTrack Session (for DSP Attachment)")
        }

        // Waveform Selector
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Waveform",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SynthWaveform.entries.forEach { waveform ->
                        FilterChip(
                            selected = synthState.waveform == waveform,
                            onClick = { synth.setWaveform(waveform) },
                            label = { Text(waveform.label) },
                        )
                    }
                }
            }
        }

        // Oscillator Controls (Frequency & Amplitude)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Oscillator",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                Text(
                    text = "Frequency: ${synthState.frequencyHz.roundToInt()} Hz",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = synthState.frequencyHz.coerceIn(20f, 4000f),
                    onValueChange = { synth.setFrequency(it) },
                    valueRange = 20f..4000f,
                )

                Text(
                    text = "Quick Note Triggers (NoteOn)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QUICK_NOTES.forEach { note ->
                        OutlinedButton(
                            onClick = {
                                synth.noteOn(note.freqHz).onFailure {
                                    onActionFeedback(it.message ?: "NoteOn failed")
                                }
                            },
                        ) {
                            Text(note.label)
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "Amplitude: ${(synthState.amplitude * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = synthState.amplitude,
                    onValueChange = { synth.setAmplitude(it) },
                    valueRange = 0f..1f,
                )
            }
        }

        // ADSR Envelope Controls
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val env: AdsrEnvelope = synthState.envelope
                Text(
                    text = "ADSR Envelope",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                Text("Attack: ${env.attackMs.roundToInt()} ms", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = env.attackMs.coerceIn(1f, 500f),
                    onValueChange = { synth.setEnvelope(env.copy(attackMs = it)) },
                    valueRange = 1f..500f,
                )

                Text("Decay: ${env.decayMs.roundToInt()} ms", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = env.decayMs.coerceIn(1f, 500f),
                    onValueChange = { synth.setEnvelope(env.copy(decayMs = it)) },
                    valueRange = 1f..500f,
                )

                Text("Sustain: ${(env.sustainLevel * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = env.sustainLevel.coerceIn(0f, 1f),
                    onValueChange = { synth.setEnvelope(env.copy(sustainLevel = it)) },
                    valueRange = 0f..1f,
                )

                Text("Release: ${env.releaseMs.roundToInt()} ms", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = env.releaseMs.coerceIn(1f, 1000f),
                    onValueChange = { synth.setEnvelope(env.copy(releaseMs = it)) },
                    valueRange = 1f..1000f,
                )
            }
        }
    }
}
