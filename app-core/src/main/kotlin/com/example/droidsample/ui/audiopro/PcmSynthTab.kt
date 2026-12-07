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
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

/** Preset musical note pairing a [label] with its frequency in hertz ([freqHz]). */
private data class QuickNote(val label: String, val freqHz: Float)

/** ADSR slider descriptor pairing label, current value, range, unit suffix, and update callback. */
private data class AdsrSliderSpec(
    val label: String,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val valueText: String,
    val onChange: (Float) -> Unit,
)

private val QUICK_NOTES = listOf(
    QuickNote("C4", 261.63f), QuickNote("D4", 293.66f), QuickNote("E4", 329.63f),
    QuickNote("G4", 392.00f), QuickNote("A4", 440.00f), QuickNote("C5", 523.25f),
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
            val tone = if (synthState.isPlaying) LabTone.SUCCESS else LabTone.NEUTRAL
            LabSectionCard(
                title = if (synthState.isPlaying) "Synthesizer Active" else "Synthesizer Idle",
                subtitle = "Session ${synthState.audioSessionId} • ${synthState.sampleRateHz} Hz",
                icon = Icons.Filled.GraphicEq,
                tone = tone,
                badge = { LabStatusBadge(if (synthState.isPlaying) "PLAYING" else "IDLE", tone) },
            ) {
                LabMetricGrid(
                    columns = 2,
                    metrics = listOf(
                        LabMetric("Waveform", synthState.waveform.label, tone = LabTone.PRIMARY),
                        LabMetric("Frequency", "${synthState.frequencyHz.roundToInt()} Hz", tone = LabTone.INFO),
                        LabMetric("Amplitude", "${(synthState.amplitude * 100).roundToInt()}%"),
                        LabMetric("Session ID", synthState.audioSessionId.toString()),
                    ),
                )
                synthState.errorMessage?.let { LabBanner(message = it, tone = LabTone.ERROR) }
                LabActionRow(
                    listOf(
                        LabAction("Play Tone", {
                            synth.startTone().onFailure { onActionFeedback(it.message ?: "Failed to start tone") }
                        }, Icons.Filled.PlayArrow, LabActionStyle.FILLED),
                        LabAction("Note Off", { synth.noteOff() }, style = LabActionStyle.OUTLINED),
                        LabAction("Stop", { synth.stop() }, Icons.Filled.Stop, LabActionStyle.DESTRUCTIVE),
                        LabAction("Prepare DSP Session", {
                            synth.prepare()
                                .onSuccess { onActionFeedback("AudioTrack prepared (sessionId=$it)") }
                                .onFailure { onActionFeedback(it.message ?: "Failed to prepare AudioTrack") }
                        }, style = LabActionStyle.TONAL),
                    ),
                )
            }
        }

        item {
            LabSectionCard("Waveform", icon = Icons.Filled.GraphicEq) {
                LabChipSelector(SynthWaveform.entries, synthState.waveform, { synth.setWaveform(it) }, { it.label })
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
                LabQuickActions(
                    *QUICK_NOTES.map { note ->
                        note.label to {
                            synth.noteOn(note.freqHz).onFailure { onActionFeedback(it.message ?: "NoteOn failed") }
                            Unit
                        }
                    }.toTypedArray(),
                    style = LabActionStyle.OUTLINED,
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
            val specs = listOf(
                AdsrSliderSpec("Attack", env.attackMs, 1f..500f, "${env.attackMs.roundToInt()} ms") {
                    synth.setEnvelope(env.copy(attackMs = it))
                },
                AdsrSliderSpec("Decay", env.decayMs, 1f..500f, "${env.decayMs.roundToInt()} ms") {
                    synth.setEnvelope(env.copy(decayMs = it))
                },
                AdsrSliderSpec("Sustain", env.sustainLevel, 0f..1f, "${(env.sustainLevel * 100).roundToInt()}%") {
                    synth.setEnvelope(env.copy(sustainLevel = it))
                },
                AdsrSliderSpec("Release", env.releaseMs, 1f..1000f, "${env.releaseMs.roundToInt()} ms") {
                    synth.setEnvelope(env.copy(releaseMs = it))
                },
            )
            LabSectionCard("ADSR Envelope", icon = Icons.Filled.Tune) {
                specs.forEach { spec ->
                    LabLabeledSlider(spec.label, spec.value.coerceIn(spec.range), spec.onChange, spec.valueText, valueRange = spec.range)
                }
            }
        }
    }
}
