package com.example.droidsample.ui.audiopro

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.droidsample.audiopro.AdsrEnvelope
import com.example.droidsample.audiopro.PcmSynthGenerator
import com.example.droidsample.audiopro.SynthState
import com.example.droidsample.audiopro.SynthWaveform
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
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
@Composable
internal fun PcmSynthTab(
    synth: PcmSynthGenerator,
    synthState: SynthState,
    onActionFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = if (synthState.isPlaying) "Synthesizer Active" else "Synthesizer Idle",
                subtitle = "Session ${synthState.audioSessionId} • ${synthState.sampleRateHz} Hz",
                icon = Icons.Filled.GraphicEq,
                tone = if (synthState.isPlaying) LabTone.SUCCESS else LabTone.NEUTRAL,
                badge = {
                    LabStatusBadge(
                        text = if (synthState.isPlaying) "PLAYING" else "IDLE",
                        tone = if (synthState.isPlaying) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabMetricGrid(
                    columns = 2,
                    metrics = listOf(
                        LabMetric(
                            label = "Waveform",
                            value = synthState.waveform.label,
                            tone = LabTone.PRIMARY,
                        ),
                        LabMetric(
                            label = "Frequency",
                            value = "${synthState.frequencyHz.roundToInt()} Hz",
                            tone = LabTone.INFO,
                        ),
                        LabMetric(
                            label = "Amplitude",
                            value = "${(synthState.amplitude * 100).roundToInt()}%",
                        ),
                        LabMetric(
                            label = "Session ID",
                            value = synthState.audioSessionId.toString(),
                        ),
                    ),
                )

                synthState.errorMessage?.let { err ->
                    LabBanner(message = err, tone = LabTone.ERROR)
                }

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Play Tone",
                            icon = Icons.Filled.PlayArrow,
                            style = LabActionStyle.FILLED,
                            onClick = {
                                synth.startTone().onFailure {
                                    onActionFeedback(it.message ?: "Failed to start tone")
                                }
                            },
                        ),
                        LabAction(
                            label = "Note Off",
                            style = LabActionStyle.OUTLINED,
                            onClick = { synth.noteOff() },
                        ),
                        LabAction(
                            label = "Stop",
                            icon = Icons.Filled.Stop,
                            style = LabActionStyle.DESTRUCTIVE,
                            onClick = { synth.stop() },
                        ),
                        LabAction(
                            label = "Prepare DSP Session",
                            style = LabActionStyle.TONAL,
                            onClick = {
                                synth.prepare()
                                    .onSuccess { sessionId ->
                                        onActionFeedback("AudioTrack prepared (sessionId=$sessionId)")
                                    }
                                    .onFailure {
                                        onActionFeedback(it.message ?: "Failed to prepare AudioTrack")
                                    }
                            },
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "Waveform",
                icon = Icons.Filled.GraphicEq,
            ) {
                LabChipSelector(
                    options = SynthWaveform.entries,
                    selected = synthState.waveform,
                    onSelect = { synth.setWaveform(it) },
                    labelProvider = { it.label },
                )
            }
        }

        item {
            LabSectionCard(
                title = "Oscillator",
                subtitle = "Frequency, amplitude, and quick NoteOn triggers",
                icon = Icons.Filled.MusicNote,
            ) {
                LabLabeledSlider(
                    label = "Frequency",
                    value = synthState.frequencyHz.coerceIn(20f, 4000f),
                    onValueChange = { synth.setFrequency(it) },
                    valueText = "${synthState.frequencyHz.roundToInt()} Hz",
                    valueRange = 20f..4000f,
                )

                LabActionRow(
                    actions = QUICK_NOTES.map { note ->
                        LabAction(
                            label = note.label,
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                synth.noteOn(note.freqHz).onFailure {
                                    onActionFeedback(it.message ?: "NoteOn failed")
                                }
                            },
                        )
                    },
                )

                LabLabeledSlider(
                    label = "Amplitude",
                    value = synthState.amplitude,
                    onValueChange = { synth.setAmplitude(it) },
                    valueText = "${(synthState.amplitude * 100).roundToInt()}%",
                    valueRange = 0f..1f,
                )
            }
        }

        item {
            val env: AdsrEnvelope = synthState.envelope
            LabSectionCard(
                title = "ADSR Envelope",
                icon = Icons.Filled.Tune,
            ) {
                LabLabeledSlider(
                    label = "Attack",
                    value = env.attackMs.coerceIn(1f, 500f),
                    onValueChange = { synth.setEnvelope(env.copy(attackMs = it)) },
                    valueText = "${env.attackMs.roundToInt()} ms",
                    valueRange = 1f..500f,
                )
                LabLabeledSlider(
                    label = "Decay",
                    value = env.decayMs.coerceIn(1f, 500f),
                    onValueChange = { synth.setEnvelope(env.copy(decayMs = it)) },
                    valueText = "${env.decayMs.roundToInt()} ms",
                    valueRange = 1f..500f,
                )
                LabLabeledSlider(
                    label = "Sustain",
                    value = env.sustainLevel.coerceIn(0f, 1f),
                    onValueChange = { synth.setEnvelope(env.copy(sustainLevel = it)) },
                    valueText = "${(env.sustainLevel * 100).roundToInt()}%",
                    valueRange = 0f..1f,
                )
                LabLabeledSlider(
                    label = "Release",
                    value = env.releaseMs.coerceIn(1f, 1000f),
                    onValueChange = { synth.setEnvelope(env.copy(releaseMs = it)) },
                    valueText = "${env.releaseMs.roundToInt()} ms",
                    valueRange = 1f..1000f,
                )
            }
        }
    }
}
