package com.example.droidsample.ui.input

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.input.AdvancedHapticsEngine
import com.example.droidsample.input.EnvelopeControlPoint
import com.example.droidsample.input.EnvelopeHapticConfig
import com.example.droidsample.input.EnvelopeMode
import com.example.droidsample.input.HapticCompositionStep
import com.example.droidsample.input.HapticPatternPreset
import com.example.droidsample.input.HapticPlaybackResult
import com.example.droidsample.input.HapticPredefinedEffect
import com.example.droidsample.input.HapticPresets
import com.example.droidsample.input.HapticPrimitive
import com.example.droidsample.input.LightsDeviceSummary
import com.example.droidsample.input.VibratorHardwareProfile
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

/**
 * Interactive haptics tab for inspecting vibrator capabilities and playing preset,
 * predefined, one-shot, waveform, and composed effects.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdvancedHapticsTab(
    engine: AdvancedHapticsEngine,
    modifier: Modifier = Modifier,
) {
    val capabilities by engine.capabilities.collectAsStateWithLifecycle()
    val lights by engine.lights.collectAsStateWithLifecycle()
    var lastResult by remember { mutableStateOf<HapticPlaybackResult?>(null) }
    var envelopeMode by remember { mutableStateOf(EnvelopeMode.BASIC_ENVELOPE) }
    var envelopeInitialValue by remember { mutableFloatStateOf(0.4f) }
    var envelopeIntensity by remember { mutableFloatStateOf(0.85f) }
    var envelopeSharpnessOrHz by remember { mutableFloatStateOf(0.75f) }
    var envelopeDurationMs by remember { mutableFloatStateOf(180f) }
    var envelopeRepeat by remember { mutableStateOf(false) }
    var oneShotDurationMs by remember { mutableFloatStateOf(80f) }
    var oneShotAmplitude by remember { mutableFloatStateOf(180f) }
    var useDefaultAmplitude by remember { mutableStateOf(false) }
    var predefinedFallback by remember { mutableStateOf(true) }
    var waveformTimingsInput by remember { mutableStateOf("0, 50, 80, 120, 60, 160") }
    var waveformAmplitudesInput by remember { mutableStateOf("0, 200, 0, 255, 0, 120") }
    var waveformRepeatInput by remember { mutableStateOf("-1") }
    var selectedPrimitive by remember { mutableStateOf(HapticPrimitive.CLICK) }
    var stepScale by remember { mutableFloatStateOf(0.85f) }
    var stepDelayMs by remember { mutableIntStateOf(20) }
    var compositionFallback by remember { mutableStateOf(true) }
    val compositionSteps = remember {
        mutableStateListOf(
            HapticCompositionStep(HapticPrimitive.QUICK_RISE, scale = 0.7f, delayMs = 0),
            HapticCompositionStep(HapticPrimitive.CLICK, scale = 1.0f, delayMs = 25),
        )
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Vibrator Hardware Capabilities",
                icon = Icons.Filled.Vibration,
                headerAction = {
                    Row {
                        IconButton(onClick = { engine.refreshCapabilities() }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh capabilities") }
                        IconButton(onClick = { engine.cancel(); lastResult = HapticPlaybackResult.Played("Cancelled active vibration") }) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop vibration")
                        }
                    }
                },
                metrics = listOf(
                    LabMetric("Vibrator", if (capabilities.hasVibrator) "Present" else "None", Icons.Filled.Vibration, if (capabilities.hasVibrator) LabTone.SUCCESS else LabTone.ERROR),
                    LabMetric("Amplitude", if (capabilities.hasAmplitudeControl) "Supported" else "Fixed", Icons.Filled.Tune, if (capabilities.hasAmplitudeControl) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Manager", if (capabilities.usesVibratorManager) "API 31+" else "Legacy", Icons.Filled.Memory, if (capabilities.usesVibratorManager) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Primitives", "${capabilities.supportedPrimitives.size}/${HapticPrimitive.entries.size}", Icons.Filled.AutoAwesome, if (capabilities.supportedPrimitives.isNotEmpty()) LabTone.PRIMARY else LabTone.NEUTRAL),
                ),
            )
        }

        if (!capabilities.hasVibrator) {
            item {
                LabBanner(
                    message = "No vibrator hardware detected on this device/emulator. Playback actions will report Unavailable.",
                    title = "Vibrator Unavailable",
                    tone = LabTone.ERROR,
                )
            }
        }

        lastResult?.let { result ->
            item { PlaybackResultBanner(result = result) }
        }

        item {
            LabCollapsibleSection(
                title = "Capabilities & Supported Primitives",
                subtitle = "${capabilities.supportedPrimitives.size}/${HapticPrimitive.entries.size} primitives supported",
                icon = Icons.Filled.Memory,
            ) {
                LabBooleanList(
                    "Has Vibrator" to capabilities.hasVibrator,
                    "VibratorManager (API 31+)" to capabilities.usesVibratorManager,
                    "Amplitude Control" to capabilities.hasAmplitudeControl,
                    "External Control" to capabilities.hasExternalControl,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueRow("Vibrator IDs", if (capabilities.vibratorIds.isEmpty()) "Default" else capabilities.vibratorIds.joinToString(), monospace = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HapticPrimitive.entries.forEach { primitive ->
                        val active = primitive in capabilities.supportedPrimitives && Build.VERSION.SDK_INT >= primitive.minApiLevel
                        LabStatusBadge("${primitive.name} (${primitive.minApiLevel}+)", tone = if (active) LabTone.SUCCESS else LabTone.NEUTRAL)
                    }
                }
                capabilities.hardwareProfile?.let { profile ->
                    HorizontalDivider()
                    VibratorHardwareProfileSection(profile = profile)
                }
            }
        }

        item {
            LabSectionCard(title = "Curated Haptic Presets", subtitle = "Predefined, one-shot, waveform, and composed presets", icon = Icons.Filled.PlayArrow) {
                HapticPresets.all.forEachIndexed { index, preset ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    PresetRow(preset = preset, onPlay = { lastResult = engine.playPreset(preset) })
                }
            }
        }

        item {
            LabSectionCard(
                title = "Envelope Haptics (API 36 / Baklava)",
                subtitle = "BasicEnvelopeBuilder & WaveformEnvelopeBuilder",
                icon = Icons.Filled.Tune,
                badge = { LabStatusBadge(if (capabilities.hardwareProfile?.envelopeEffectsSupported == true) "Supported" else "API 36+", tone = if (capabilities.hardwareProfile?.envelopeEffectsSupported == true) LabTone.SUCCESS else LabTone.INFO) },
            ) {
                LabChipSelector(
                    options = EnvelopeMode.entries,
                    selected = envelopeMode,
                    onSelect = {
                        envelopeMode = it
                        if (it == EnvelopeMode.WAVEFORM_ENVELOPE && envelopeSharpnessOrHz <= 1.0f) {
                            envelopeInitialValue = 120f
                            envelopeSharpnessOrHz = 180f
                        } else if (it == EnvelopeMode.BASIC_ENVELOPE && envelopeSharpnessOrHz > 1.0f) {
                            envelopeInitialValue = 0.4f
                            envelopeSharpnessOrHz = 0.75f
                        }
                    },
                    labelProvider = { it.name },
                )
                if (envelopeMode == EnvelopeMode.BASIC_ENVELOPE) {
                    LabLabeledSlider("Initial Sharpness", envelopeInitialValue.coerceIn(0f, 1f), { envelopeInitialValue = it }, "%.2f".format(envelopeInitialValue.coerceIn(0f, 1f)), valueRange = 0f..1f)
                    LabLabeledSlider("Target Intensity", envelopeIntensity, { envelopeIntensity = it }, "%.2f".format(envelopeIntensity), valueRange = 0f..1f)
                    LabLabeledSlider("Target Sharpness", envelopeSharpnessOrHz.coerceIn(0f, 1f), { envelopeSharpnessOrHz = it }, "%.2f".format(envelopeSharpnessOrHz.coerceIn(0f, 1f)), valueRange = 0f..1f)
                } else {
                    LabLabeledSlider("Initial Freq (Hz)", envelopeInitialValue.coerceIn(40f, 300f), { envelopeInitialValue = it }, "${envelopeInitialValue.roundToInt()} Hz", valueRange = 40f..300f)
                    LabLabeledSlider("Target Amplitude", envelopeIntensity, { envelopeIntensity = it }, "%.2f".format(envelopeIntensity), valueRange = 0f..1f)
                    LabLabeledSlider("Target Freq (Hz)", envelopeSharpnessOrHz.coerceIn(40f, 300f), { envelopeSharpnessOrHz = it }, "${envelopeSharpnessOrHz.roundToInt()} Hz", valueRange = 40f..300f)
                }
                LabLabeledSlider("Segment Duration", envelopeDurationMs, { envelopeDurationMs = it }, "${envelopeDurationMs.roundToInt()} ms", valueRange = 20f..800f)
                LabSwitchRow("Wrap with createRepeatingEffect()", envelopeRepeat, { envelopeRepeat = it })
                LabActionRow(
                    listOf(
                        LabAction("Play Envelope", {
                            val dur = envelopeDurationMs.roundToInt().toLong()
                            val config = EnvelopeHapticConfig(
                                mode = envelopeMode,
                                initialValue = envelopeInitialValue,
                                controlPoints = listOf(
                                    EnvelopeControlPoint(envelopeIntensity, envelopeSharpnessOrHz, dur),
                                    EnvelopeControlPoint(0f, envelopeSharpnessOrHz, dur / 2L),
                                ),
                                repeatEffect = envelopeRepeat,
                            )
                            lastResult = engine.playEnvelope(config)
                        }, Icons.Filled.PlayArrow),
                        LabAction("Parallel Multi-Vib", {
                            lastResult = engine.playParallelMultiVibrator(HapticPresets.crispClick)
                        }, Icons.Filled.Vibration, LabActionStyle.TONAL),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "Predefined System Effects (API 29+)", subtitle = "VibrationEffect.createPredefined") {
                val allSupported = remember(capabilities) {
                    engine.areAllPredefinedEffectsSupported(*HapticPredefinedEffect.entries.toTypedArray())
                }
                LabStatusBadge(
                    text = if (allSupported) "All Predefined Effects Supported" else "Partial / Unknown Support",
                    tone = if (allSupported) LabTone.SUCCESS else LabTone.NEUTRAL,
                )
                LabSwitchRow("Fallback to One-Shot on API < 29", predefinedFallback, { predefinedFallback = it })
                LabActionRow(
                    HapticPredefinedEffect.entries.map { effect ->
                        LabAction(effect.name, { lastResult = engine.playPredefined(effect, fallbackToOneShot = predefinedFallback) }, style = LabActionStyle.OUTLINED)
                    },
                )
            }
        }

        item {
            LabSectionCard(title = "One-Shot Vibration Builder", subtitle = "VibrationEffect.createOneShot on API 26+") {
                LabLabeledSlider("Duration", oneShotDurationMs, { oneShotDurationMs = it }, "${oneShotDurationMs.roundToInt()} ms", valueRange = 10f..1000f)
                LabSwitchRow("Use DEFAULT_AMPLITUDE (-1)", useDefaultAmplitude, { useDefaultAmplitude = it })
                if (!useDefaultAmplitude) {
                    val ampLabel = if (capabilities.hasAmplitudeControl) "Amplitude" else "Amplitude (normalized)"
                    LabLabeledSlider(ampLabel, oneShotAmplitude, { oneShotAmplitude = it }, "${oneShotAmplitude.roundToInt()} / 255", valueRange = 1f..255f)
                }
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val amp = if (useDefaultAmplitude) HapticPatternPreset.OneShot.DEFAULT_AMPLITUDE else oneShotAmplitude.roundToInt()
                        lastResult = engine.playOneShot(durationMs = oneShotDurationMs.roundToInt().toLong(), amplitude = amp)
                    },
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play One-Shot")
                }
            }
        }

        item {
            LabCollapsibleSection(title = "Waveform Builder", subtitle = "Comma-separated timings (ms) and amplitudes (0-255)", initialExpanded = true) {
                LabTextField(waveformTimingsInput, { waveformTimingsInput = it }, "Timings (ms)", monospace = true)
                LabTextField(waveformAmplitudesInput, { waveformAmplitudesInput = it }, "Amplitudes (0..255, or empty)", monospace = true)
                LabTextField(waveformRepeatInput, { waveformRepeatInput = it }, "Repeat Index (-1 for no repeat)", keyboardType = KeyboardType.Number, monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Play Waveform", {
                            lastResult = engine.playWaveform(
                                timingsMs = parseLongCsv(waveformTimingsInput),
                                amplitudes = parseIntCsv(waveformAmplitudesInput),
                                repeatIndex = waveformRepeatInput.trim().toIntOrNull() ?: -99,
                            )
                        }, Icons.Filled.PlayArrow),
                        LabAction("Stop", { engine.cancel() }, Icons.Filled.Stop, LabActionStyle.DESTRUCTIVE),
                    ),
                )
            }
        }

        item {
            val allRequiredSupported = remember(compositionSteps.toList(), capabilities) {
                compositionSteps.isEmpty() || engine.areAllPrimitivesSupported(*compositionSteps.map { it.primitive }.distinct().toTypedArray())
            }
            LabCollapsibleSection(title = "Composition Builder (API 30+)", subtitle = "VibrationEffect.startComposition() • ${compositionSteps.size} steps", initialExpanded = true) {
                LabChipSelector(HapticPrimitive.entries, selectedPrimitive, { selectedPrimitive = it }, { if (engine.areAllPrimitivesSupported(it)) it.name else "${it.name}*" })
                LabLabeledSlider("Scale", stepScale, { stepScale = it }, "%.2f".format(stepScale), valueRange = 0f..1f)
                LabLabeledSlider("Delay", stepDelayMs.toFloat(), { stepDelayMs = it.roundToInt() }, "$stepDelayMs ms", valueRange = 0f..500f)
                LabActionRow(
                    listOf(
                        LabAction("Add ${selectedPrimitive.name}", { compositionSteps.add(HapticCompositionStep(selectedPrimitive, stepScale, stepDelayMs)); Unit }, Icons.Filled.Add, LabActionStyle.OUTLINED),
                        LabAction("Clear", { compositionSteps.clear() }, style = LabActionStyle.TEXT, enabled = compositionSteps.isNotEmpty()),
                    ),
                )
                if (compositionSteps.isNotEmpty()) {
                    HorizontalDivider()
                    compositionSteps.forEachIndexed { index, step ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}. ${step.primitive.name} (scale=${"%.2f".format(step.scale)}, delay=${step.delayMs}ms)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = { if (index in compositionSteps.indices) compositionSteps.removeAt(index) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove step")
                            }
                        }
                    }
                }
                LabStatusBadge(
                    text = if (allRequiredSupported) "All composition primitives supported" else "Some primitives unsupported (*)",
                    tone = if (allRequiredSupported) LabTone.SUCCESS else LabTone.WARNING,
                )
                LabSwitchRow("Fallback to One-Shot if unsupported", compositionFallback, { compositionFallback = it })
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { lastResult = engine.playComposition(steps = compositionSteps.toList(), fallbackToOneShot = compositionFallback) },
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play Composition (${compositionSteps.size} steps)")
                }
            }
        }

        item {
            LightsManagerCard(
                lights = lights,
                onRefresh = { engine.refreshLights() },
                onApplyColor = { id, color, player -> lastResult = engine.applyLightColor(id, color, player) },
                onClearLight = { id -> lastResult = engine.clearLight(id) },
            )
        }
    }
}

/** Renders [VibratorHardwareProfile] resonance, frequency, envelope limits, and primitive durations. */
@Composable
private fun VibratorHardwareProfileSection(profile: VibratorHardwareProfile) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Actuator & Envelope Profile", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        LabKeyValueList(
            "Vibrator ID" to profile.vibratorId.toString(),
            "Resonant Freq (API 34+)" to (profile.resonantFrequencyHz?.let { "${"%.1f".format(it)} Hz" } ?: "N/A"),
            "Q-Factor (API 34+)" to (profile.qFactor?.let { "%.2f".format(it) } ?: "N/A"),
            "Envelope Effects (API 36+)" to if (profile.envelopeEffectsSupported) "Supported" else "No",
            "Max Envelope Size" to (profile.maxEnvelopeSize?.toString() ?: "N/A"),
            "Max Envelope Duration" to (profile.maxEnvelopeDurationMs?.let { "$it ms" } ?: "N/A"),
            "Control Point Duration" to if (profile.minControlPointDurationMs != null && profile.maxControlPointDurationMs != null) {
                "${profile.minControlPointDurationMs}..${profile.maxControlPointDurationMs} ms"
            } else "N/A",
            "Frequency Range (API 36+)" to if (profile.minFrequencyHz != null && profile.maxFrequencyHz != null) {
                "${"%.0f".format(profile.minFrequencyHz)}..${"%.0f".format(profile.maxFrequencyHz)} Hz"
            } else "N/A",
            "Max Output Accel (API 36+)" to (profile.maxOutputAccelerationGs?.let { "${"%.2f".format(it)} G" } ?: "N/A"),
            monospace = true,
        )
        if (profile.primitiveDurationsMs.isNotEmpty()) {
            LabKeyValueRow(
                label = "Primitive Durations",
                value = profile.primitiveDurationsMs.entries.joinToString { (p, d) -> "${p.name}=${d}ms" },
                monospace = true,
            )
        }
        if (profile.predefinedEffectSupport.isNotEmpty()) {
            LabKeyValueRow(
                label = "Predefined Support",
                value = profile.predefinedEffectSupport.entries.joinToString { (e, s) -> "${e.name}=$s" },
                monospace = true,
            )
        }
    }
}

/** Card inspecting [android.hardware.lights.LightsManager] hardware lights (API 31+). */
@Composable
private fun LightsManagerCard(
    lights: List<LightsDeviceSummary>,
    onRefresh: () -> Unit,
    onApplyColor: (Int, Int, Int) -> Unit,
    onClearLight: (Int) -> Unit,
) {
    LabCollapsibleSection(
        title = "Hardware Lights (LightsManager API 31+)",
        subtitle = "${lights.size} lights detected",
        icon = Icons.Filled.Lightbulb,
        badge = {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh lights")
            }
        },
    ) {
        if (lights.isEmpty()) {
            Text(
                text = "No hardware lights reported by LightsManager on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            lights.forEachIndexed { index, light ->
                if (index > 0) HorizontalDivider()
                LabKeyValueList(
                    "Light #${light.id} (${light.name})" to "type=${light.typeLabel} ord=${light.ordinal}",
                    "Capabilities" to "brightness=${light.hasBrightnessControl} rgb=${light.hasRgbControl}",
                    "State" to "color=0x${light.currentColor.toString(16)} player=${light.currentPlayerId}",
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Set Cyan", { onApplyColor(light.id, 0xFF00BCD4.toInt(), 1) }, style = LabActionStyle.TONAL),
                        LabAction("Clear", { onClearLight(light.id) }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }
    }
}

/** Semantic banner displaying the outcome of a [HapticPlaybackResult]. */
@Composable
private fun PlaybackResultBanner(result: HapticPlaybackResult) {
    val (title, detail, tone) = when (result) {
        is HapticPlaybackResult.Played -> Triple("Played", result.method, LabTone.SUCCESS)
        is HapticPlaybackResult.Unavailable -> Triple("Unavailable", result.reason, LabTone.WARNING)
        is HapticPlaybackResult.Failed -> Triple("Failed", listOfNotNull(result.reason, result.throwable?.message).joinToString(" — "), LabTone.ERROR)
    }
    LabBanner(message = detail, title = "Last Playback: $title", tone = tone)
}

/** Compact row displaying a [HapticPatternPreset] summary and play button. */
@Composable
private fun PresetRow(preset: HapticPatternPreset, onPlay: () -> Unit) {
    val summary = when (preset) {
        is HapticPatternPreset.OneShot -> "OneShot • ${preset.durationMs} ms • amp=${preset.amplitude}"
        is HapticPatternPreset.Waveform -> "Waveform • ${preset.timingsMs.size} segments • repeat=${preset.repeatIndex}"
        is HapticPatternPreset.Predefined -> "Predefined • ${preset.effect.name} (API 29+)"
        is HapticPatternPreset.Composed -> "Composition • ${preset.steps.joinToString(" → ") { it.primitive.name }}"
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(preset.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        FilledTonalButton(onClick = onPlay) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Play")
        }
    }
}

/** Parses a comma-separated string into a list of [Long] values, ignoring non-numeric entries. */
private fun parseLongCsv(input: String): List<Long> = input.split(',').mapNotNull { it.trim().toLongOrNull() }

/** Parses a comma-separated string into a list of [Int] values, ignoring non-numeric entries. */
private fun parseIntCsv(input: String): List<Int> = input.split(',').mapNotNull { it.trim().toIntOrNull() }
