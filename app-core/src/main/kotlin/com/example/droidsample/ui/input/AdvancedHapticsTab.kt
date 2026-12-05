package com.example.droidsample.ui.input

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.droidsample.input.HapticCompositionStep
import com.example.droidsample.input.HapticPatternPreset
import com.example.droidsample.input.HapticPlaybackResult
import com.example.droidsample.input.HapticPredefinedEffect
import com.example.droidsample.input.HapticPresets
import com.example.droidsample.input.HapticPrimitive
import com.example.droidsample.input.VibratorCapabilityReport
import kotlin.math.roundToInt

/** Interactive haptics tab for inspecting vibrator capabilities and playing preset, predefined, one-shot, waveform, and composed effects. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdvancedHapticsTab(
    engine: AdvancedHapticsEngine,
    modifier: Modifier = Modifier,
) {
    val capabilities by engine.capabilities.collectAsStateWithLifecycle()
    var lastResult by remember { mutableStateOf<HapticPlaybackResult?>(null) }

    // One-shot controls
    var oneShotDurationMs by remember { mutableFloatStateOf(80f) }
    var oneShotAmplitude by remember { mutableFloatStateOf(180f) }
    var useDefaultAmplitude by remember { mutableStateOf(false) }

    // Predefined controls
    var predefinedFallback by remember { mutableStateOf(true) }

    // Waveform controls
    var waveformTimingsInput by remember { mutableStateOf("0, 50, 80, 120, 60, 160") }
    var waveformAmplitudesInput by remember { mutableStateOf("0, 200, 0, 255, 0, 120") }
    var waveformRepeatInput by remember { mutableStateOf("-1") }

    // Composition controls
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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            CapabilitiesCard(
                capabilities = capabilities,
                onRefresh = { engine.refreshCapabilities() },
                onStop = {
                    engine.cancel()
                    lastResult = HapticPlaybackResult.Played("Cancelled active vibration")
                },
            )
        }

        if (lastResult != null) {
            item {
                PlaybackResultBanner(result = lastResult!!)
            }
        }

        item {
            InputSectionHeader(
                title = "Curated Haptic Presets",
                subtitle = "Play predefined, one-shot, waveform, and composed presets",
            )
        }

        items(HapticPresets.all, key = { it.label }) { preset ->
            PresetRowCard(
                preset = preset,
                onPlay = { lastResult = engine.playPreset(preset) },
            )
        }

        item {
            PredefinedEffectsCard(
                fallbackToOneShot = predefinedFallback,
                onFallbackChange = { predefinedFallback = it },
                onPlayEffect = { effect ->
                    lastResult = engine.playPredefined(effect, fallbackToOneShot = predefinedFallback)
                },
            )
        }

        item {
            OneShotBuilderCard(
                durationMs = oneShotDurationMs,
                onDurationChange = { oneShotDurationMs = it },
                amplitude = oneShotAmplitude,
                onAmplitudeChange = { oneShotAmplitude = it },
                useDefaultAmplitude = useDefaultAmplitude,
                onUseDefaultAmplitudeChange = { useDefaultAmplitude = it },
                hasAmplitudeControl = capabilities.hasAmplitudeControl,
                onPlay = {
                    val amp = if (useDefaultAmplitude) {
                        HapticPatternPreset.OneShot.DEFAULT_AMPLITUDE
                    } else {
                        oneShotAmplitude.roundToInt()
                    }
                    lastResult = engine.playOneShot(
                        durationMs = oneShotDurationMs.roundToInt().toLong(),
                        amplitude = amp,
                    )
                },
            )
        }

        item {
            WaveformBuilderCard(
                timingsInput = waveformTimingsInput,
                onTimingsChange = { waveformTimingsInput = it },
                amplitudesInput = waveformAmplitudesInput,
                onAmplitudesChange = { waveformAmplitudesInput = it },
                repeatInput = waveformRepeatInput,
                onRepeatChange = { waveformRepeatInput = it },
                onPlay = {
                    val timings = parseLongCsv(waveformTimingsInput)
                    val amplitudes = parseIntCsv(waveformAmplitudesInput)
                    val repeatIndex = waveformRepeatInput.trim().toIntOrNull() ?: -99
                    lastResult = engine.playWaveform(
                        timingsMs = timings,
                        amplitudes = amplitudes,
                        repeatIndex = repeatIndex,
                    )
                },
                onStop = { engine.cancel() },
            )
        }

        item {
            CompositionBuilderCard(
                engine = engine,
                capabilities = capabilities,
                selectedPrimitive = selectedPrimitive,
                onSelectPrimitive = { selectedPrimitive = it },
                stepScale = stepScale,
                onStepScaleChange = { stepScale = it },
                stepDelayMs = stepDelayMs,
                onStepDelayChange = { stepDelayMs = it },
                steps = compositionSteps,
                fallbackToOneShot = compositionFallback,
                onFallbackChange = { compositionFallback = it },
                onAddStep = {
                    compositionSteps.add(
                        HapticCompositionStep(
                            primitive = selectedPrimitive,
                            scale = stepScale,
                            delayMs = stepDelayMs,
                        ),
                    )
                },
                onRemoveStep = { index ->
                    if (index in compositionSteps.indices) {
                        compositionSteps.removeAt(index)
                    }
                },
                onClearSteps = { compositionSteps.clear() },
                onPlay = {
                    lastResult = engine.playComposition(
                        steps = compositionSteps.toList(),
                        fallbackToOneShot = compositionFallback,
                    )
                },
            )
        }
    }
}

/** Card displaying hardware vibrator capabilities from [VibratorCapabilityReport] with refresh and stop actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapabilitiesCard(
    capabilities: VibratorCapabilityReport,
    onRefresh: () -> Unit,
    onStop: () -> Unit,
) {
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
                    text = "Vibrator Hardware Capabilities",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh capabilities")
                    }
                    IconButton(onClick = onStop) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stop vibration")
                    }
                }
            }

            if (!capabilities.hasVibrator) {
                Text(
                    text = "No vibrator hardware detected on this device/emulator. Playback actions will report Unavailable gracefully.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            InputKeyValueRow("Has Vibrator", if (capabilities.hasVibrator) "Yes" else "No")
            InputKeyValueRow(
                "Uses VibratorManager (API 31+)",
                if (capabilities.usesVibratorManager) "Yes" else "No (Legacy Vibrator)",
            )
            InputKeyValueRow(
                "Amplitude Control",
                if (capabilities.hasAmplitudeControl) "Supported" else "Not Supported",
            )
            InputKeyValueRow(
                "External Control",
                if (capabilities.hasExternalControl) "Supported" else "Not Supported",
            )
            InputKeyValueRow(
                "Vibrator IDs",
                if (capabilities.vibratorIds.isEmpty()) "Default" else capabilities.vibratorIds.joinToString(),
            )

            Text(
                text = "Supported Primitives (${capabilities.supportedPrimitives.size}/${HapticPrimitive.entries.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HapticPrimitive.entries.forEach { primitive ->
                    val supported = primitive in capabilities.supportedPrimitives
                    val apiOk = Build.VERSION.SDK_INT >= primitive.minApiLevel
                    InputStatusPill(
                        text = "${primitive.name} (API ${primitive.minApiLevel}+)",
                        active = supported && apiOk,
                    )
                }
            }
        }
    }
}

/** Banner displaying the outcome of a [HapticPlaybackResult]. */
@Composable
private fun PlaybackResultBanner(result: HapticPlaybackResult) {
    val (title, detail, containerColor, contentColor) = when (result) {
        is HapticPlaybackResult.Played -> Quad(
            "Played",
            result.method,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        is HapticPlaybackResult.Unavailable -> Quad(
            "Unavailable",
            result.reason,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        is HapticPlaybackResult.Failed -> Quad(
            "Failed",
            listOfNotNull(result.reason, result.throwable?.message).joinToString(" — "),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Last Playback: $title",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Card displaying a [HapticPatternPreset] summary and a trigger to play it. */
@Composable
private fun PresetRowCard(
    preset: HapticPatternPreset,
    onPlay: () -> Unit,
) {
    val summary = when (preset) {
        is HapticPatternPreset.OneShot ->
            "OneShot • ${preset.durationMs} ms • amp=${preset.amplitude}"
        is HapticPatternPreset.Waveform ->
            "Waveform • ${preset.timingsMs.size} segments • repeat=${preset.repeatIndex}"
        is HapticPatternPreset.Predefined ->
            "Predefined • ${preset.effect.name} (API 29+)"
        is HapticPatternPreset.Composed ->
            "Composition • ${preset.steps.joinToString(" → ") { it.primitive.name }}"
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onPlay) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Play")
            }
        }
    }
}

/** Card for triggering predefined system haptic effects with an optional one-shot fallback toggle. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PredefinedEffectsCard(
    fallbackToOneShot: Boolean,
    onFallbackChange: (Boolean) -> Unit,
    onPlayEffect: (HapticPredefinedEffect) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            InputSectionHeader(
                title = "Predefined System Effects (API 29+)",
                subtitle = "VibrationEffect.createPredefined",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Fallback to One-Shot on API < 29", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = fallbackToOneShot, onCheckedChange = onFallbackChange)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HapticPredefinedEffect.entries.forEach { effect ->
                    OutlinedButton(onClick = { onPlayEffect(effect) }) {
                        Text(effect.name)
                    }
                }
            }
        }
    }
}

/** Card for configuring duration and amplitude of a one-shot vibration effect and playing it. */
@Composable
private fun OneShotBuilderCard(
    durationMs: Float,
    onDurationChange: (Float) -> Unit,
    amplitude: Float,
    onAmplitudeChange: (Float) -> Unit,
    useDefaultAmplitude: Boolean,
    onUseDefaultAmplitudeChange: (Boolean) -> Unit,
    hasAmplitudeControl: Boolean,
    onPlay: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InputSectionHeader(
                title = "One-Shot Vibration Builder",
                subtitle = "VibrationEffect.createOneShot on API 26+",
            )
            Text(
                text = "Duration: ${durationMs.roundToInt()} ms",
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = durationMs,
                onValueChange = onDurationChange,
                valueRange = 10f..1000f,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Use DEFAULT_AMPLITUDE (-1)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = useDefaultAmplitude, onCheckedChange = onUseDefaultAmplitudeChange)
            }
            if (!useDefaultAmplitude) {
                Text(
                    text = if (hasAmplitudeControl) {
                        "Amplitude: ${amplitude.roundToInt()} / 255"
                    } else {
                        "Amplitude: ${amplitude.roundToInt()} (device lacks amplitude control, will normalize)"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = amplitude,
                    onValueChange = onAmplitudeChange,
                    valueRange = 1f..255f,
                )
            }
            Button(
                onClick = onPlay,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play One-Shot")
            }
        }
    }
}

/** Card for building and playing or stopping custom waveform vibration patterns from CSV timings, amplitudes, and repeat index. */
@Composable
private fun WaveformBuilderCard(
    timingsInput: String,
    onTimingsChange: (String) -> Unit,
    amplitudesInput: String,
    onAmplitudesChange: (String) -> Unit,
    repeatInput: String,
    onRepeatChange: (String) -> Unit,
    onPlay: () -> Unit,
    onStop: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            InputSectionHeader(
                title = "Waveform Builder",
                subtitle = "Comma-separated timings (ms) and amplitudes (0-255)",
            )
            OutlinedTextField(
                value = timingsInput,
                onValueChange = onTimingsChange,
                label = { Text("Timings (ms)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = amplitudesInput,
                onValueChange = onAmplitudesChange,
                label = { Text("Amplitudes (0..255, or empty)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = repeatInput,
                onValueChange = onRepeatChange,
                label = { Text("Repeat Index (-1 for no repeat)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onPlay,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play Waveform")
                }
                OutlinedButton(
                    onClick = onStop,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Stop")
                }
            }
        }
    }
}

/** Card for assembling and playing primitive haptic composition steps with configurable scale, delay, and fallback. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompositionBuilderCard(
    engine: AdvancedHapticsEngine,
    capabilities: VibratorCapabilityReport,
    selectedPrimitive: HapticPrimitive,
    onSelectPrimitive: (HapticPrimitive) -> Unit,
    stepScale: Float,
    onStepScaleChange: (Float) -> Unit,
    stepDelayMs: Int,
    onStepDelayChange: (Int) -> Unit,
    steps: List<HapticCompositionStep>,
    fallbackToOneShot: Boolean,
    onFallbackChange: (Boolean) -> Unit,
    onAddStep: () -> Unit,
    onRemoveStep: (Int) -> Unit,
    onClearSteps: () -> Unit,
    onPlay: () -> Unit,
) {
    val allRequiredSupported = remember(steps.toList(), capabilities) {
        if (steps.isEmpty()) {
            true
        } else {
            val distinct = steps.map { it.primitive }.distinct().toTypedArray()
            engine.areAllPrimitivesSupported(*distinct)
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            InputSectionHeader(
                title = "Composition Builder (API 30+)",
                subtitle = "VibrationEffect.startComposition() with HapticPrimitive steps",
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HapticPrimitive.entries.forEach { primitive ->
                    val supported = engine.areAllPrimitivesSupported(primitive)
                    FilterChip(
                        selected = selectedPrimitive == primitive,
                        onClick = { onSelectPrimitive(primitive) },
                        label = {
                            Text(
                                text = if (supported) primitive.name else "${primitive.name}*",
                            )
                        },
                    )
                }
            }

            Text(
                text = "Scale: ${"%.2f".format(stepScale)} • Delay: $stepDelayMs ms",
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = stepScale,
                onValueChange = onStepScaleChange,
                valueRange = 0.0f..1.0f,
            )
            Slider(
                value = stepDelayMs.toFloat(),
                onValueChange = { onStepDelayChange(it.roundToInt()) },
                valueRange = 0f..500f,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onAddStep,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Add ${selectedPrimitive.name}")
                }
                TextButton(
                    onClick = onClearSteps,
                    enabled = steps.isNotEmpty(),
                ) {
                    Text("Clear")
                }
            }

            if (steps.isNotEmpty()) {
                HorizontalDivider()
                steps.forEachIndexed { index, step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${index + 1}. ${step.primitive.name} (scale=${"%.2f".format(step.scale)}, delay=${step.delayMs}ms)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { onRemoveStep(index) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove step")
                        }
                    }
                }
            }

            InputStatusPill(
                text = if (allRequiredSupported) {
                    "All composition primitives supported"
                } else {
                    "Some primitives unsupported on this device (*)"
                },
                active = allRequiredSupported,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Fallback to One-Shot if unsupported", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = fallbackToOneShot, onCheckedChange = onFallbackChange)
            }

            Button(
                onClick = onPlay,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play Composition (${steps.size} steps)")
            }
        }
    }
}

/** Parses a comma-separated string into a list of [Long] values, ignoring non-numeric entries. */
private fun parseLongCsv(input: String): List<Long> =
    input.split(',')
        .mapNotNull { it.trim().toLongOrNull() }

/** Parses a comma-separated string into a list of [Int] values, ignoring non-numeric entries. */
private fun parseIntCsv(input: String): List<Int> =
    input.split(',')
        .mapNotNull { it.trim().toIntOrNull() }

/** Simple four-element tuple used to group banner UI state values. */
private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
