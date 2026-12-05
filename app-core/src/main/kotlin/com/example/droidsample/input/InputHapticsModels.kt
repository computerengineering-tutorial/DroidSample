package com.example.droidsample.input

import android.os.Build
import android.os.VibrationEffect
import androidx.annotation.RequiresApi

/**
 * Haptic primitives supported by [VibrationEffect.Composition].
 */
enum class HapticPrimitive(
    val minApiLevel: Int,
) {
    CLICK(Build.VERSION_CODES.R),
    TICK(Build.VERSION_CODES.R),
    QUICK_RISE(Build.VERSION_CODES.R),
    SLOW_RISE(Build.VERSION_CODES.R),
    QUICK_FALL(Build.VERSION_CODES.R),
    THUD(Build.VERSION_CODES.S),
    SPIN(Build.VERSION_CODES.S),
    LOW_TICK(Build.VERSION_CODES.S);

    @RequiresApi(Build.VERSION_CODES.R)
    fun toPlatformPrimitiveId(): Int = when (this) {
        CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
        TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
        QUICK_RISE -> VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        SLOW_RISE -> VibrationEffect.Composition.PRIMITIVE_SLOW_RISE
        QUICK_FALL -> VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
        THUD -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_THUD
        } else {
            VibrationEffect.Composition.PRIMITIVE_CLICK
        }
        SPIN -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_SPIN
        } else {
            VibrationEffect.Composition.PRIMITIVE_TICK
        }
        LOW_TICK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        } else {
            VibrationEffect.Composition.PRIMITIVE_TICK
        }
    }
}

/**
 * Predefined haptic effects supported by [VibrationEffect.createPredefined] on API 29+.
 */
enum class HapticPredefinedEffect {
    CLICK,
    DOUBLE_CLICK,
    TICK,
    HEAVY_CLICK;

    @RequiresApi(Build.VERSION_CODES.Q)
    fun toPlatformEffectId(): Int = when (this) {
        CLICK -> VibrationEffect.EFFECT_CLICK
        DOUBLE_CLICK -> VibrationEffect.EFFECT_DOUBLE_CLICK
        TICK -> VibrationEffect.EFFECT_TICK
        HEAVY_CLICK -> VibrationEffect.EFFECT_HEAVY_CLICK
    }
}

/**
 * Capability report for the device's vibrator hardware and supported primitives.
 */
data class VibratorCapabilityReport(
    val hasVibrator: Boolean,
    val hasAmplitudeControl: Boolean,
    val hasExternalControl: Boolean,
    val supportedPrimitives: List<HapticPrimitive>,
    val vibratorIds: List<Int>,
    val usesVibratorManager: Boolean = false,
)

/**
 * A single step in a [VibrationEffect.Composition] sequence.
 */
data class HapticCompositionStep(
    val primitive: HapticPrimitive,
    val scale: Float = 1.0f,
    val delayMs: Int = 0,
)

/**
 * Immutable description of a haptic pattern that can be played by [AdvancedHapticsEngine].
 */
sealed interface HapticPatternPreset {
    val label: String

    data class OneShot(
        override val label: String,
        val durationMs: Long,
        val amplitude: Int = DEFAULT_AMPLITUDE,
    ) : HapticPatternPreset {
        companion object {
            const val DEFAULT_AMPLITUDE: Int = -1
        }
    }

    data class Waveform(
        override val label: String,
        val timingsMs: List<Long>,
        val amplitudes: List<Int>,
        val repeatIndex: Int = -1,
    ) : HapticPatternPreset

    data class Predefined(
        override val label: String,
        val effect: HapticPredefinedEffect,
    ) : HapticPatternPreset

    data class Composed(
        override val label: String,
        val steps: List<HapticCompositionStep>,
    ) : HapticPatternPreset
}

/**
 * Curated haptic presets for diagnostics and interactive testing.
 */
object HapticPresets {
    val crispClick = HapticPatternPreset.Predefined(
        label = "Crisp Click",
        effect = HapticPredefinedEffect.CLICK,
    )

    val doubleTap = HapticPatternPreset.Predefined(
        label = "Double Tap",
        effect = HapticPredefinedEffect.DOUBLE_CLICK,
    )

    val heavyImpact = HapticPatternPreset.Predefined(
        label = "Heavy Impact",
        effect = HapticPredefinedEffect.HEAVY_CLICK,
    )

    val shortPulse = HapticPatternPreset.OneShot(
        label = "Short Pulse (45ms)",
        durationMs = 45L,
        amplitude = 180,
    )

    val heartbeatWaveform = HapticPatternPreset.Waveform(
        label = "Heartbeat Waveform",
        timingsMs = listOf(0L, 60L, 90L, 120L),
        amplitudes = listOf(0, 220, 0, 140),
        repeatIndex = -1,
    )

    val riseAndThudComposition = HapticPatternPreset.Composed(
        label = "Rise & Thud",
        steps = listOf(
            HapticCompositionStep(HapticPrimitive.QUICK_RISE, scale = 0.7f, delayMs = 0),
            HapticCompositionStep(HapticPrimitive.THUD, scale = 1.0f, delayMs = 30),
        ),
    )

    val spinTickComposition = HapticPatternPreset.Composed(
        label = "Spin & Tick",
        steps = listOf(
            HapticCompositionStep(HapticPrimitive.SPIN, scale = 0.8f, delayMs = 0),
            HapticCompositionStep(HapticPrimitive.LOW_TICK, scale = 0.6f, delayMs = 40),
            HapticCompositionStep(HapticPrimitive.TICK, scale = 0.9f, delayMs = 40),
        ),
    )

    val all: List<HapticPatternPreset> = listOf(
        crispClick,
        doubleTap,
        heavyImpact,
        shortPulse,
        heartbeatWaveform,
        riseAndThudComposition,
        spinTickComposition,
    )
}

/**
 * Outcome of attempting to trigger a haptic effect.
 */
sealed interface HapticPlaybackResult {
    data class Played(val method: String) : HapticPlaybackResult
    data class Unavailable(val reason: String) : HapticPlaybackResult
    data class Failed(val reason: String, val throwable: Throwable? = null) : HapticPlaybackResult
}

/**
 * Decoded input source flags from [android.view.InputDevice.getSources].
 */
enum class InputSourceType {
    GAMEPAD,
    JOYSTICK,
    STYLUS,
    BLUETOOTH_STYLUS,
    KEYBOARD,
    DPAD,
    MOUSE,
    TOUCHSCREEN,
    TOUCHPAD,
    TRACKBALL,
    ROTARY_ENCODER,
}

/**
 * Metadata for a single [android.view.InputDevice.MotionRange] axis.
 */
data class MotionAxisInfo(
    val axis: Int,
    val axisName: String,
    val source: Int,
    val min: Float,
    val max: Float,
    val flat: Float,
    val fuzz: Float,
    val range: Float,
    val resolution: Float,
)

/**
 * Snapshot of a connected physical or virtual input device.
 */
data class ConnectedInputDeviceInfo(
    val id: Int,
    val name: String,
    val descriptor: String,
    val vendorId: Int,
    val productId: Int,
    val sourcesDecoded: List<InputSourceType>,
    val motionRanges: List<MotionAxisInfo>,
    val hasMicrophone: Boolean,
    val isVirtual: Boolean,
    val isExternal: Boolean = false,
) {
    val isGameController: Boolean
        get() = InputSourceType.GAMEPAD in sourcesDecoded || InputSourceType.JOYSTICK in sourcesDecoded

    val supportsStylus: Boolean
        get() = InputSourceType.STYLUS in sourcesDecoded || InputSourceType.BLUETOOTH_STYLUS in sourcesDecoded
}

/**
 * Parsed snapshot of a live [android.view.MotionEvent] or [android.view.KeyEvent].
 */
sealed interface InputEventSnapshot {
    val deviceId: Int
    val deviceName: String
    val timestampMs: Long

    data class Motion(
        override val deviceId: Int,
        override val deviceName: String,
        override val timestampMs: Long,
        val actionMasked: Int,
        val actionName: String,
        val source: Int,
        val pointerCount: Int,
        val x: Float,
        val y: Float,
        val pressure: Float,
        val size: Float,
        val toolType: Int,
        val toolTypeName: String,
        val tiltRadians: Float,
        val orientationRadians: Float,
        val buttonState: Int,
        val axisValues: Map<String, Float>,
    ) : InputEventSnapshot

    data class Key(
        override val deviceId: Int,
        override val deviceName: String,
        override val timestampMs: Long,
        val action: Int,
        val actionName: String,
        val keyCode: Int,
        val keyCodeName: String,
        val scanCode: Int,
        val repeatCount: Int,
        val isGamepadButton: Boolean,
    ) : InputEventSnapshot
}

/**
 * Summary of an enabled [android.accessibilityservice.AccessibilityServiceInfo].
 */
data class AccessibilityServiceSummary(
    val id: String,
    val packageName: String,
    val label: String,
    val feedbackTypes: List<String>,
    val capabilities: List<String>,
)

/**
 * Snapshot of the device's accessibility configuration and animation/text settings.
 */
data class AccessibilityEnvironmentSnapshot(
    val isEnabled: Boolean,
    val isTouchExplorationEnabled: Boolean,
    val enabledServices: List<AccessibilityServiceSummary>,
    val fontScale: Float,
    val animatorDurationScale: Float,
    val transitionAnimationScale: Float,
    val windowAnimationScale: Float,
    val highContrastTextEnabled: Boolean,
    val isAudioDescriptionRequested: Boolean = false,
    val capturedAtMs: Long = System.currentTimeMillis(),
)
