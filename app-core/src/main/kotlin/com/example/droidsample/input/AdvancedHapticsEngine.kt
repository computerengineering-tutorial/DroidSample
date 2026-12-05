package com.example.droidsample.input

import android.content.Context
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
 * with graceful fallback to legacy [Vibrator] on API 24-30.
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

    private val activeVibrator: Vibrator?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vibratorManager?.defaultVibrator
        } else {
            legacyVibrator
        }

    private val _capabilities = MutableStateFlow(queryCapabilities())

    /** Current hardware capability snapshot for the device's default vibrator. */
    val capabilities: StateFlow<VibratorCapabilityReport> = _capabilities.asStateFlow()

    /** Re-queries hardware capabilities and updates [capabilities]. */
    fun refreshCapabilities(): VibratorCapabilityReport {
        return queryCapabilities().also { _capabilities.value = it }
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

    /** Stops any ongoing vibration. */
    fun cancel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vibratorManager?.cancel()
        } else {
            activeVibrator?.cancel()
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

        return VibratorCapabilityReport(
            hasVibrator = hasVibrator,
            hasAmplitudeControl = hasAmplitudeControl,
            hasExternalControl = hasExternalControl,
            supportedPrimitives = supportedPrimitives,
            vibratorIds = vibratorIds,
            usesVibratorManager = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && vibratorManager != null,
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
}
