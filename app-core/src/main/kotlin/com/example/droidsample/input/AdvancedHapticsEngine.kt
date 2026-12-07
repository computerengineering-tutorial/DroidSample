package com.example.droidsample.input

import android.content.Context
import android.hardware.lights.Light
import android.hardware.lights.LightState
import android.hardware.lights.LightsManager
import android.hardware.lights.LightsRequest
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Diagnostics and playback engine for Android haptics using [VibratorManager] (API 31+)
 * with graceful fallback to legacy [Vibrator] on API 24-30, plus API 36 envelope haptics
 * and [LightsManager] (API 31+) hardware light control.
 */
class AdvancedHapticsEngine(context: Context) {

    private val appContext: Context = context.applicationContext

    private val vibratorManager: VibratorManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        } else {
            null
        }

    @Suppress("DEPRECATION")
    private val legacyVibrator: Vibrator? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } else {
            null
        }

    private val lightsManager: LightsManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(LightsManager::class.java)
        } else {
            null
        }

    private var activeLightsSession: LightsManager.LightsSession? = null

    private val activeVibrator: Vibrator?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vibratorManager?.defaultVibrator
        } else {
            legacyVibrator
        }

    private val _capabilities = MutableStateFlow(queryCapabilities())

    /** Current hardware capability snapshot for the device's default vibrator. */
    val capabilities: StateFlow<VibratorCapabilityReport> = _capabilities.asStateFlow()

    private val _lights = MutableStateFlow(queryLights())

    /** Snapshot of hardware lights exposed by [LightsManager] (API 31+). */
    val lights: StateFlow<List<LightsDeviceSummary>> = _lights.asStateFlow()

    /** Re-queries hardware capabilities and updates [capabilities]. */
    fun refreshCapabilities(): VibratorCapabilityReport {
        return queryCapabilities().also { _capabilities.value = it }
    }

    /** Re-queries [LightsManager] lights and updates [lights]. */
    fun refreshLights(): List<LightsDeviceSummary> {
        return queryLights().also { _lights.value = it }
    }

    /**
     * Returns `true` if all requested [primitives] are supported by the current OS and vibrator hardware.
     */
    fun areAllPrimitivesSupported(vararg primitives: HapticPrimitive): Boolean {
        if (primitives.isEmpty()) return true
        val vibrator = activeVibrator ?: return false
        if (!vibrator.hasVibrator()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false

        val eligiblePrimitives = primitives.filter { Build.VERSION.SDK_INT >= it.minApiLevel }
        if (eligiblePrimitives.size != primitives.size) return false

        val platformIds = eligiblePrimitives.map { it.toPlatformPrimitiveId() }.toIntArray()
        return vibrator.areAllPrimitivesSupported(*platformIds)
    }

    /**
     * Checks whether all [effects] are supported by the active vibrator (API 30+).
     */
    fun areAllPredefinedEffectsSupported(vararg effects: HapticPredefinedEffect): Boolean {
        if (effects.isEmpty()) return true
        val vibrator = activeVibrator ?: return false
        if (!vibrator.hasVibrator()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val ids = effects.map { it.toPlatformEffectId() }.toIntArray()
        return vibrator.areAllEffectsSupported(*ids) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
    }

    /**
     * Plays any [HapticPatternPreset] using the most capable API available for the device.
     */
    fun playPreset(preset: HapticPatternPreset): HapticPlaybackResult {
        return when (preset) {
            is HapticPatternPreset.OneShot -> playOneShot(preset.durationMs, preset.amplitude)
            is HapticPatternPreset.Waveform -> playWaveform(
                timingsMs = preset.timingsMs,
                amplitudes = preset.amplitudes,
                repeatIndex = preset.repeatIndex,
            )
            is HapticPatternPreset.Predefined -> playPredefined(preset.effect)
            is HapticPatternPreset.Composed -> playComposition(preset.steps)
        }
    }

    /**
     * Plays an Android 16 (API 36 / Baklava) envelope haptic effect configured by [config].
     * Uses [VibrationEffect.BasicEnvelopeBuilder] or [VibrationEffect.WaveformEnvelopeBuilder],
     * and optionally wraps with [VibrationEffect.createRepeatingEffect].
     */
    fun playEnvelope(config: EnvelopeHapticConfig): HapticPlaybackResult {
        if (config.controlPoints.isEmpty()) {
            return HapticPlaybackResult.Failed("Envelope requires at least one control point")
        }
        val vibrator = activeVibrator
            ?: return HapticPlaybackResult.Unavailable("Vibrator service unavailable")
        if (!vibrator.hasVibrator()) {
            return HapticPlaybackResult.Unavailable("Device has no vibrator hardware")
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return HapticPlaybackResult.Unavailable("Envelope haptics require Android 16 (API 36)+")
        }
        if (!vibrator.areEnvelopeEffectsSupported()) {
            return HapticPlaybackResult.Unavailable("Vibrator does not support envelope effects")
        }

        return runCatching {
            val baseEffect = buildEnvelopeEffect(config)
            val finalEffect = if (config.repeatEffect) {
                if (config.mode == EnvelopeMode.BASIC_ENVELOPE) {
                    VibrationEffect.createRepeatingEffect(baseEffect)
                } else {
                    VibrationEffect.createRepeatingEffect(baseEffect, baseEffect)
                }
            } else {
                baseEffect
            }
            dispatchVibrationEffect(
                effect = finalEffect,
                methodLabel = "VibrationEffect.${config.mode.name}${if (config.repeatEffect) " + Repeating" else ""}",
            )
        }.getOrElse { error ->
            HapticPlaybackResult.Failed("Failed to play envelope effect", error)
        }
    }

    /**
     * Plays [preset] across all available vibrators in parallel using
     * [CombinedVibration.startParallel] (API 31+).
     */
    fun playParallelMultiVibrator(preset: HapticPatternPreset): HapticPlaybackResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return playPreset(preset)
        }
        val manager = vibratorManager
            ?: return HapticPlaybackResult.Unavailable("VibratorManager unavailable")
        val ids = manager.vibratorIds
        if (ids.isEmpty()) {
            return HapticPlaybackResult.Unavailable("No vibrators reported by VibratorManager")
        }
        val effect = buildEffectFromPreset(preset)
            ?: return HapticPlaybackResult.Unavailable("Preset requires a higher API level")

        return runCatching {
            val parallel = CombinedVibration.startParallel()
            ids.forEach { id ->
                val vib = manager.getVibrator(id)
                if (vib.hasVibrator()) {
                    parallel.addVibrator(id, effect)
                }
            }
            manager.vibrate(parallel.combine())
            HapticPlaybackResult.Played("CombinedVibration.startParallel (${ids.size} vibrators)")
        }.getOrElse { error ->
            HapticPlaybackResult.Failed("Failed parallel multi-vibrator playback", error)
        }
    }

    /**
     * Applies [colorArgb] and [playerId] to a hardware [Light] via [LightsManager.openSession] (API 31+).
     */
    fun applyLightColor(
        lightId: Int,
        colorArgb: Int,
        playerId: Int = 0,
    ): HapticPlaybackResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return HapticPlaybackResult.Unavailable("LightsManager requires Android 12 (API 31)+")
        }
        val manager = lightsManager
            ?: return HapticPlaybackResult.Unavailable("LightsManager service unavailable")
        val light = manager.lights.firstOrNull { it.id == lightId }
            ?: return HapticPlaybackResult.Unavailable("Light #$lightId not found")

        return runCatching {
            val session = activeLightsSession ?: manager.openSession().also { activeLightsSession = it }
            val state = LightState.Builder()
                .setColor(colorArgb)
                .setPlayerId(playerId)
                .build()
            val request = LightsRequest.Builder()
                .addLight(light, state)
                .build()
            session.requestLights(request)
            refreshLights()
            HapticPlaybackResult.Played("LightsSession.requestLights(#$lightId)")
        }.getOrElse { error ->
            HapticPlaybackResult.Failed("Failed to update light #$lightId", error)
        }
    }

    /**
     * Clears a hardware [Light] request via [LightsRequest.Builder.clearLight] and closes any active session.
     */
    fun clearLight(lightId: Int): HapticPlaybackResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return HapticPlaybackResult.Unavailable("LightsManager requires Android 12 (API 31)+")
        }
        val manager = lightsManager
            ?: return HapticPlaybackResult.Unavailable("LightsManager service unavailable")
        val light = manager.lights.firstOrNull { it.id == lightId }
            ?: return HapticPlaybackResult.Unavailable("Light #$lightId not found")

        return runCatching {
            val session = activeLightsSession ?: manager.openSession().also { activeLightsSession = it }
            val request = LightsRequest.Builder()
                .clearLight(light)
                .build()
            session.requestLights(request)
            refreshLights()
            HapticPlaybackResult.Played("LightsRequest.Builder.clearLight(#$lightId)")
        }.getOrElse { error ->
            HapticPlaybackResult.Failed("Failed to clear light #$lightId", error)
        }
    }

    /**
     * Plays a single vibration pulse. Uses [VibrationEffect.createOneShot] on API 26+.
     */
    fun playOneShot(
        durationMs: Long,
        amplitude: Int = HapticPatternPreset.OneShot.DEFAULT_AMPLITUDE,
    ): HapticPlaybackResult {
        if (durationMs <= 0L) {
            return HapticPlaybackResult.Failed("Duration must be greater than 0 ms")
        }
        val vibrator = activeVibrator
            ?: return HapticPlaybackResult.Unavailable("Vibrator service unavailable")
        if (!vibrator.hasVibrator()) {
            return HapticPlaybackResult.Unavailable("Device has no vibrator hardware")
        }

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmplitude = normalizeAmplitude(amplitude, vibrator)
                val effect = VibrationEffect.createOneShot(durationMs, safeAmplitude)
                dispatchVibrationEffect(effect, "VibrationEffect.createOneShot")
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
                HapticPlaybackResult.Played("Legacy Vibrator.vibrate(long)")
            }
        }.getOrElse { error ->
            HapticPlaybackResult.Failed("Failed to play one-shot vibration", error)
        }
    }

    /**
     * Plays a custom timing/amplitude waveform. Uses [VibrationEffect.createWaveform] on API 26+.
     */
    fun playWaveform(
        timingsMs: List<Long>,
        amplitudes: List<Int>,
        repeatIndex: Int = -1,
    ): HapticPlaybackResult {
        if (timingsMs.isEmpty()) {
            return HapticPlaybackResult.Failed("Waveform timings cannot be empty")
        }
        if (amplitudes.isNotEmpty() && amplitudes.size != timingsMs.size) {
            return HapticPlaybackResult.Failed("Amplitudes size must match timings size")
        }
        if (repeatIndex < -1 || repeatIndex >= timingsMs.size) {
            return HapticPlaybackResult.Failed("Invalid repeat index: $repeatIndex")
        }

        val vibrator = activeVibrator
            ?: return HapticPlaybackResult.Unavailable("Vibrator service unavailable")
        if (!vibrator.hasVibrator()) {
            return HapticPlaybackResult.Unavailable("Device has no vibrator hardware")
        }

        return runCatching {
            val timingsArray = timingsMs.toLongArray()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (amplitudes.isNotEmpty() && vibrator.hasAmplitudeControl()) {
                    val ampsArray = amplitudes.map { it.coerceIn(0, 255) }.toIntArray()
                    VibrationEffect.createWaveform(timingsArray, ampsArray, repeatIndex)
                } else {
                    VibrationEffect.createWaveform(timingsArray, repeatIndex)
                }
                dispatchVibrationEffect(effect, "VibrationEffect.createWaveform")
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timingsArray, repeatIndex)
                HapticPlaybackResult.Played("Legacy Vibrator.vibrate(long[], int)")
            }
        }.getOrElse { error ->
            HapticPlaybackResult.Failed("Failed to play waveform vibration", error)
        }
    }

    /**
     * Plays a predefined system haptic effect (API 29+).
     */
    fun playPredefined(
        effect: HapticPredefinedEffect,
        fallbackToOneShot: Boolean = false,
    ): HapticPlaybackResult {
        val vibrator = activeVibrator
            ?: return HapticPlaybackResult.Unavailable("Vibrator service unavailable")
        if (!vibrator.hasVibrator()) {
            return HapticPlaybackResult.Unavailable("Device has no vibrator hardware")
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return if (fallbackToOneShot) {
                playOneShot(durationMs = 25L)
            } else {
                HapticPlaybackResult.Unavailable("Predefined effects require Android 10 (API 29)+")
            }
        }

        return runCatching {
            val vibrationEffect = VibrationEffect.createPredefined(effect.toPlatformEffectId())
            dispatchVibrationEffect(vibrationEffect, "VibrationEffect.createPredefined(${effect.name})")
        }.getOrElse { error ->
            HapticPlaybackResult.Failed("Failed to play predefined effect ${effect.name}", error)
        }
    }

    /**
     * Plays a [VibrationEffect.Composition] built from [steps] (API 30+).
     */
    fun playComposition(
        steps: List<HapticCompositionStep>,
        fallbackToOneShot: Boolean = false,
    ): HapticPlaybackResult {
        if (steps.isEmpty()) {
            return HapticPlaybackResult.Failed("Composition steps cannot be empty")
        }
        val vibrator = activeVibrator
            ?: return HapticPlaybackResult.Unavailable("Vibrator service unavailable")
        if (!vibrator.hasVibrator()) {
            return HapticPlaybackResult.Unavailable("Device has no vibrator hardware")
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return if (fallbackToOneShot) {
                playOneShot(durationMs = 35L)
            } else {
                HapticPlaybackResult.Unavailable("Haptic compositions require Android 11 (API 30)+")
            }
        }

        val requiredPrimitives = steps.map { it.primitive }.distinct().toTypedArray()
        if (!areAllPrimitivesSupported(*requiredPrimitives)) {
            return if (fallbackToOneShot) {
                playOneShot(durationMs = 35L)
            } else {
                HapticPlaybackResult.Unavailable(
                    "One or more primitives are not supported by this device: ${
                        requiredPrimitives.joinToString { it.name }
                    }"
                )
            }
        }

        return runCatching {
            val composition = VibrationEffect.startComposition()
            steps.forEach { step ->
                composition.addPrimitive(
                    step.primitive.toPlatformPrimitiveId(),
                    step.scale.coerceIn(0.0f, 1.0f),
                    step.delayMs.coerceAtLeast(0),
                )
            }
            dispatchVibrationEffect(composition.compose(), "VibrationEffect.Composition")
        }.getOrElse { error ->
            HapticPlaybackResult.Failed("Failed to play haptic composition", error)
        }
    }

    /** Stops any ongoing vibration and closes any active [LightsManager.LightsSession]. */
    fun cancel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vibratorManager?.cancel()
            activeLightsSession?.close()
            activeLightsSession = null
        } else {
            activeVibrator?.cancel()
        }
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun buildEnvelopeEffect(config: EnvelopeHapticConfig): VibrationEffect {
        return when (config.mode) {
            EnvelopeMode.BASIC_ENVELOPE -> {
                val builder = VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(config.initialValue.coerceIn(0f, 1f))
                config.controlPoints.forEach { cp ->
                    builder.addControlPoint(
                        cp.intensityOrAmplitude.coerceIn(0f, 1f),
                        cp.sharpnessOrFrequencyHz.coerceIn(0f, 1f),
                        cp.durationMs.coerceAtLeast(1L),
                    )
                }
                builder.build()
            }
            EnvelopeMode.WAVEFORM_ENVELOPE -> {
                val builder = VibrationEffect.WaveformEnvelopeBuilder()
                    .setInitialFrequencyHz(config.initialValue.coerceAtLeast(1f))
                config.controlPoints.forEach { cp ->
                    builder.addControlPoint(
                        cp.intensityOrAmplitude.coerceIn(0f, 1f),
                        cp.sharpnessOrFrequencyHz.coerceAtLeast(1f),
                        cp.durationMs.coerceAtLeast(1L),
                    )
                }
                builder.build()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildEffectFromPreset(preset: HapticPatternPreset): VibrationEffect? {
        val vibrator = activeVibrator ?: return null
        return when (preset) {
            is HapticPatternPreset.OneShot -> {
                val amp = normalizeAmplitude(preset.amplitude, vibrator)
                VibrationEffect.createOneShot(preset.durationMs.coerceAtLeast(1L), amp)
            }
            is HapticPatternPreset.Waveform -> {
                val timings = preset.timingsMs.toLongArray()
                if (preset.amplitudes.isNotEmpty() && vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, preset.amplitudes.toIntArray(), preset.repeatIndex)
                } else {
                    VibrationEffect.createWaveform(timings, preset.repeatIndex)
                }
            }
            is HapticPatternPreset.Predefined -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    VibrationEffect.createPredefined(preset.effect.toPlatformEffectId())
                } else null
            }
            is HapticPatternPreset.Composed -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val comp = VibrationEffect.startComposition()
                    preset.steps.forEach { step ->
                        if (Build.VERSION.SDK_INT >= step.primitive.minApiLevel) {
                            comp.addPrimitive(
                                step.primitive.toPlatformPrimitiveId(),
                                step.scale.coerceIn(0f, 1f),
                                step.delayMs.coerceAtLeast(0),
                            )
                        }
                    }
                    comp.compose()
                } else null
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun dispatchVibrationEffect(
        effect: VibrationEffect,
        methodLabel: String,
    ): HapticPlaybackResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = vibratorManager
                ?: return HapticPlaybackResult.Unavailable("VibratorManager unavailable")
            manager.vibrate(CombinedVibration.createParallel(effect))
            return HapticPlaybackResult.Played("VibratorManager + $methodLabel")
        }
        val vibrator = activeVibrator
            ?: return HapticPlaybackResult.Unavailable("Vibrator unavailable")
        vibrator.vibrate(effect)
        return HapticPlaybackResult.Played("Vibrator + $methodLabel")
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun normalizeAmplitude(amplitude: Int, vibrator: Vibrator): Int {
        if (amplitude == HapticPatternPreset.OneShot.DEFAULT_AMPLITUDE) {
            return VibrationEffect.DEFAULT_AMPLITUDE
        }
        return if (vibrator.hasAmplitudeControl()) {
            amplitude.coerceIn(1, 255)
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }
    }

    private fun queryCapabilities(): VibratorCapabilityReport {
        val vibrator = activeVibrator
        val hasVibrator = vibrator?.hasVibrator() == true
        val hasAmplitudeControl = if (hasVibrator && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.hasAmplitudeControl()
        } else {
            false
        }
        val hasExternalControl = false
        val vibratorIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vibratorManager?.vibratorIds?.toList() ?: emptyList()
        } else {
            emptyList()
        }
        val supportedPrimitives = querySupportedPrimitives(vibrator, hasVibrator)
        val hardwareProfile = queryHardwareProfile(vibrator, hasVibrator)

        return VibratorCapabilityReport(
            hasVibrator = hasVibrator,
            hasAmplitudeControl = hasAmplitudeControl,
            hasExternalControl = hasExternalControl,
            supportedPrimitives = supportedPrimitives,
            vibratorIds = vibratorIds,
            usesVibratorManager = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && vibratorManager != null,
            hardwareProfile = hardwareProfile,
        )
    }

    private fun queryHardwareProfile(
        vibrator: Vibrator?,
        hasVibrator: Boolean,
    ): VibratorHardwareProfile? {
        if (vibrator == null || !hasVibrator) return null

        val vibratorId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) vibrator.id else -1
        val resonantFreq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            vibrator.resonantFrequency.takeIf { !it.isNaN() }
        } else null
        val qFactor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            vibrator.qFactor.takeIf { !it.isNaN() }
        } else null

        val envelopeSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            vibrator.areEnvelopeEffectsSupported()
        } else false

        val envelopeInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && envelopeSupported) {
            runCatching { vibrator.envelopeEffectInfo }.getOrNull()
        } else null

        val freqProfile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            runCatching { vibrator.frequencyProfile }.getOrNull()
        } else null

        if (freqProfile != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val midHz = (freqProfile.minFrequencyHz + freqProfile.maxFrequencyHz) / 2f
            freqProfile.getOutputAccelerationGs(midHz)
            freqProfile.getFrequencyRange(0.5f)
            freqProfile.frequenciesOutputAcceleration
        }

        val primitiveDurations = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val eligible = HapticPrimitive.entries.filter { Build.VERSION.SDK_INT >= it.minApiLevel }
            val durations = vibrator.getPrimitiveDurations(*eligible.map { it.toPlatformPrimitiveId() }.toIntArray())
            eligible.mapIndexed { index, primitive ->
                primitive to (durations.getOrNull(index) ?: 0)
            }.toMap()
        } else emptyMap()

        val effectSupport = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val allEffects = HapticPredefinedEffect.entries
            val results = vibrator.areEffectsSupported(*allEffects.map { it.toPlatformEffectId() }.toIntArray())
            allEffects.mapIndexed { index, eff ->
                val label = when (results.getOrNull(index)) {
                    Vibrator.VIBRATION_EFFECT_SUPPORT_YES -> "YES"
                    Vibrator.VIBRATION_EFFECT_SUPPORT_NO -> "NO"
                    else -> "UNKNOWN"
                }
                eff to label
            }.toMap()
        } else emptyMap()

        return VibratorHardwareProfile(
            vibratorId = vibratorId,
            resonantFrequencyHz = resonantFreq,
            qFactor = qFactor,
            envelopeEffectsSupported = envelopeSupported,
            maxEnvelopeSize = envelopeInfo?.maxSize,
            maxEnvelopeDurationMs = envelopeInfo?.maxDurationMillis,
            minControlPointDurationMs = envelopeInfo?.minControlPointDurationMillis,
            maxControlPointDurationMs = envelopeInfo?.maxControlPointDurationMillis,
            minFrequencyHz = freqProfile?.minFrequencyHz,
            maxFrequencyHz = freqProfile?.maxFrequencyHz,
            maxOutputAccelerationGs = freqProfile?.maxOutputAccelerationGs,
            primitiveDurationsMs = primitiveDurations,
            predefinedEffectSupport = effectSupport,
        )
    }

    private fun querySupportedPrimitives(
        vibrator: Vibrator?,
        hasVibrator: Boolean,
    ): List<HapticPrimitive> {
        if (!hasVibrator || vibrator == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return emptyList()
        }
        val eligible = HapticPrimitive.entries.filter { Build.VERSION.SDK_INT >= it.minApiLevel }
        if (eligible.isEmpty()) return emptyList()

        val ids = eligible.map { it.toPlatformPrimitiveId() }.toIntArray()
        val supportResults = vibrator.arePrimitivesSupported(*ids)
        return eligible.filterIndexed { index, _ ->
            supportResults.getOrNull(index) == true
        }
    }

    private fun queryLights(): List<LightsDeviceSummary> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
        val manager = lightsManager ?: return emptyList()
        return manager.lights.map { light ->
            val state = runCatching { manager.getLightState(light) }.getOrNull()
            val typeLabel = when (light.type) {
                Light.LIGHT_TYPE_INPUT -> "INPUT"
                Light.LIGHT_TYPE_KEYBOARD_BACKLIGHT -> "KEYBOARD_BACKLIGHT"
                Light.LIGHT_TYPE_MICROPHONE -> "MICROPHONE"
                Light.LIGHT_TYPE_PLAYER_ID -> "PLAYER_ID"
                else -> "TYPE_${light.type}"
            }
            LightsDeviceSummary(
                id = light.id,
                name = light.name,
                ordinal = light.ordinal,
                typeLabel = typeLabel,
                hasBrightnessControl = light.hasBrightnessControl(),
                hasRgbControl = light.hasRgbControl(),
                currentColor = state?.color ?: 0,
                currentPlayerId = state?.playerId ?: 0,
            )
        }
    }
}
