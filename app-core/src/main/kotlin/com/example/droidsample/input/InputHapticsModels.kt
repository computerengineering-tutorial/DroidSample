package com.example.droidsample.input

import android.os.Build
import android.os.VibrationEffect
import androidx.annotation.RequiresApi

/**
 * Haptic primitives supported by [VibrationEffect.Composition].
 */
enum class HapticPrimitive(
    /** Minimum Android API level required to use this primitive. */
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

    /** Converts this enum constant to the corresponding [VibrationEffect.Composition] primitive ID. */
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

    /** Converts this enum constant to the corresponding [VibrationEffect] predefined effect ID. */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun toPlatformEffectId(): Int = when (this) {
        CLICK -> VibrationEffect.EFFECT_CLICK
        DOUBLE_CLICK -> VibrationEffect.EFFECT_DOUBLE_CLICK
        TICK -> VibrationEffect.EFFECT_TICK
        HEAVY_CLICK -> VibrationEffect.EFFECT_HEAVY_CLICK
    }
}

/**
 * Envelope builder mode for Android 16 (API 36) [VibrationEffect] envelope haptics.
 */
enum class EnvelopeMode {
    /** Uses [VibrationEffect.BasicEnvelopeBuilder] with intensity and sharpness. */
    BASIC_ENVELOPE,

    /** Uses [VibrationEffect.WaveformEnvelopeBuilder] with amplitude and frequency in Hz. */
    WAVEFORM_ENVELOPE,
}

/**
 * A single control point in an Android 16 (API 36) haptic envelope.
 */
data class EnvelopeControlPoint(
    /** Normalized intensity (basic) or amplitude (waveform) in `[0.0, 1.0]`. */
    val intensityOrAmplitude: Float,
    /** Normalized sharpness `[0.0, 1.0]` for basic mode, or frequency in Hz for waveform mode. */
    val sharpnessOrFrequencyHz: Float,
    /** Segment duration in milliseconds. */
    val durationMs: Long,
)

/**
 * Configuration for constructing and playing an Android 16 (API 36) envelope haptic effect.
 */
data class EnvelopeHapticConfig(
    /** Envelope builder mode to use. */
    val mode: EnvelopeMode,
    /** Initial sharpness (basic mode) or initial frequency in Hz (waveform mode). */
    val initialValue: Float,
    /** Ordered list of envelope control points. */
    val controlPoints: List<EnvelopeControlPoint>,
    /** Whether to wrap the built envelope with [VibrationEffect.createRepeatingEffect]. */
    val repeatEffect: Boolean = false,
)

/**
 * Detailed hardware profile for the active [android.os.Vibrator] including API 34+ resonance
 * and API 36+ envelope/frequency capabilities.
 */
data class VibratorHardwareProfile(
    /** Platform vibrator identifier from `Vibrator.getId()`. */
    val vibratorId: Int,
    /** Resonant frequency in Hz (API 34+), or `null` if unavailable. */
    val resonantFrequencyHz: Float?,
    /** Q-factor of the actuator (API 34+), or `null` if unavailable. */
    val qFactor: Float?,
    /** Whether `Vibrator.areEnvelopeEffectsSupported()` returns true (API 36+). */
    val envelopeEffectsSupported: Boolean,
    /** Maximum number of control points allowed in an envelope (API 36+). */
    val maxEnvelopeSize: Int?,
    /** Maximum total envelope duration in milliseconds (API 36+). */
    val maxEnvelopeDurationMs: Long?,
    /** Minimum control point duration in milliseconds (API 36+). */
    val minControlPointDurationMs: Long?,
    /** Maximum control point duration in milliseconds (API 36+). */
    val maxControlPointDurationMs: Long?,
    /** Minimum supported vibration frequency in Hz (API 36+). */
    val minFrequencyHz: Float?,
    /** Maximum supported vibration frequency in Hz (API 36+). */
    val maxFrequencyHz: Float?,
    /** Maximum output acceleration in Gs (API 36+). */
    val maxOutputAccelerationGs: Float?,
    /** Per-primitive duration in milliseconds from `Vibrator.getPrimitiveDurations()`. */
    val primitiveDurationsMs: Map<HapticPrimitive, Int>,
    /** Support status label for each [HapticPredefinedEffect] from `Vibrator.areEffectsSupported()`. */
    val predefinedEffectSupport: Map<HapticPredefinedEffect, String>,
)

/**
 * Snapshot of a hardware light exposed by [android.hardware.lights.LightsManager] (API 31+).
 */
data class LightsDeviceSummary(
    /** Unique light identifier. */
    val id: Int,
    /** Human-readable light name. */
    val name: String,
    /** Ordinal index among lights of the same type. */
    val ordinal: Int,
    /** Decoded light type label (`INPUT`, `KEYBOARD_BACKLIGHT`, `MICROPHONE`, `PLAYER_ID`, etc.). */
    val typeLabel: String,
    /** Whether brightness control is supported. */
    val hasBrightnessControl: Boolean,
    /** Whether RGB color control is supported. */
    val hasRgbControl: Boolean,
    /** Current ARGB color reported by `LightState.getColor()`. */
    val currentColor: Int,
    /** Current player ID reported by `LightState.getPlayerId()`. */
    val currentPlayerId: Int,
)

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
    /** Extended actuator, resonance, and envelope hardware profile. */
    val hardwareProfile: VibratorHardwareProfile? = null,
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
    /** Controller number assigned by the framework. */
    val controllerNumber: Int = 0,
    /** Decoded keyboard type (`NONE`, `NON_ALPHABETIC`, `ALPHABETIC`). */
    val keyboardTypeLabel: String = "NONE",
    /** Battery state label on API 31+. */
    val batteryStatusLabel: String = "N/A",
    /** Whether this device exposes a [android.hardware.lights.LightsManager] with lights. */
    val hasLightsManager: Boolean = false,
    /** Whether this device exposes a [android.os.VibratorManager] with vibrators. */
    val hasVibratorManager: Boolean = false,
    /** Whether this device exposes a [android.hardware.SensorManager] with sensors. */
    val hasSensorManager: Boolean = false,
    /** Summary of key availability from `InputDevice.hasKeys()` and key location mapping. */
    val hasKeysSummary: String = "",
    /** View behavior summary from `InputManager.getInputDeviceViewBehavior()` (API 34+). */
    val viewBehaviorSummary: String = "N/A",
) {
    val isGameController: Boolean
        get() = InputSourceType.GAMEPAD in sourcesDecoded || InputSourceType.JOYSTICK in sourcesDecoded

    val supportsStylus: Boolean
        get() = InputSourceType.STYLUS in sourcesDecoded || InputSourceType.BLUETOOTH_STYLUS in sourcesDecoded
}

/**
 * Host-level [android.hardware.input.InputManager] policy and USI diagnostics snapshot.
 */
data class HostInputSystemSummary(
    /** Maximum obscuring opacity for touch events (API 31+). */
    val maximumObscuringOpacityForTouch: Float?,
    /** Whether stylus pointer icon is enabled (API 34+). */
    val isStylusPointerIconEnabled: Boolean?,
    /** Host USI (Universal Stylus Initiative) version string (API 34+). */
    val hostUsiVersionSummary: String,
    /** All device IDs reported by `InputDevice.getDeviceIds()`. */
    val deviceIds: List<Int>,
)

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
        /** Decoded `MotionEvent.getClassification()` label (API 29+). */
        val classificationName: String = "NONE",
        /** Number of historical batched samples in this event. */
        val historySize: Int = 0,
        /** Summary of the latest historical sample if `historySize > 0`. */
        val historicalSummary: String = "",
        /** Raw screen X coordinate. */
        val rawX: Float = 0f,
        /** Raw screen Y coordinate. */
        val rawY: Float = 0f,
        /** Modifier meta state bitmask. */
        val metaState: Int = 0,
        /** Event flags bitmask. */
        val flags: Int = 0,
        /** Edge flags bitmask. */
        val edgeFlags: Int = 0,
        /** Down time in milliseconds. */
        val downTimeMs: Long = 0L,
        /** Event timestamp in nanoseconds. */
        val eventTimeNanos: Long = 0L,
        /** Touch major axis length. */
        val touchMajor: Float = 0f,
        /** Touch minor axis length. */
        val touchMinor: Float = 0f,
        /** Tool major axis length. */
        val toolMajor: Float = 0f,
        /** Tool minor axis length. */
        val toolMinor: Float = 0f,
        /** X coordinate precision. */
        val xPrecision: Float = 1f,
        /** Y coordinate precision. */
        val yPrecision: Float = 1f,
        /** Action button that changed state. */
        val actionButton: Int = 0,
        /** Whether `InputManager.verifyInputEvent()` verified this event (API 30+). */
        val verifiedInputEvent: Boolean = false,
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
 * Single recognition prediction from [android.gesture.GestureLibrary.recognize].
 */
data class GesturePredictionResult(
    /** Gesture template name stored in the library. */
    val name: String,
    /** Recognition confidence score. */
    val score: Double,
)

/**
 * Summary of the private [android.gesture.GestureLibrary] and last recognized gesture.
 */
data class GestureLibrarySummary(
    /** Total number of named gesture entries stored. */
    val totalEntries: Int,
    /** Names of all stored gesture entries. */
    val entryNames: List<String>,
    /** Top predictions from the last recognition attempt. */
    val lastRecognized: List<GesturePredictionResult>,
    /** Number of strokes in the last drawn gesture. */
    val lastStrokeCount: Int,
    /** Total stroke length in pixels of the last drawn gesture. */
    val lastLengthPx: Float,
    /** Bounding box summary of the last drawn gesture. */
    val lastBoundsSummary: String,
)

/**
 * Summary of an installed or enabled [android.view.inputmethod.InputMethodInfo].
 */
data class ImeEntrySummary(
    /** Unique IME identifier. */
    val id: String,
    /** IME package name. */
    val packageName: String,
    /** IME service class name. */
    val serviceName: String,
    /** Settings activity class name, if any. */
    val settingsActivity: String?,
    /** Number of input method subtypes. */
    val subtypeCount: Int,
    /** Whether this IME supports stylus handwriting (API 33+). */
    val supportsStylusHandwriting: Boolean,
    /** Whether this IME supports connectionless stylus handwriting (API 35+). */
    val supportsConnectionlessStylusHandwriting: Boolean,
    /** Whether this IME is currently enabled. */
    val isEnabled: Boolean,
)

/**
 * Diagnostics snapshot for [android.view.inputmethod.InputMethodManager] and stylus handwriting.
 */
data class ImeStylusReport(
    /** Whether the IME is currently accepting text. */
    val isAcceptingText: Boolean,
    /** Whether the IME is currently active. */
    val isActive: Boolean,
    /** Whether stylus handwriting is available on this device/IME (API 34+). */
    val isStylusHandwritingAvailable: Boolean,
    /** Whether connectionless stylus handwriting is available (API 35+). */
    val isConnectionlessStylusHandwritingAvailable: Boolean,
    /** Currently enabled IMEs. */
    val enabledImes: List<ImeEntrySummary>,
    /** All installed IMEs. */
    val installedImes: List<ImeEntrySummary>,
    /** Summary of [android.view.inputmethod.CursorAnchorInfo] inspection. */
    val cursorAnchorSummary: String,
    /** Summary of [android.view.inputmethod.HandwritingGesture] capabilities (API 34+). */
    val handwritingGestureNotes: String,
)

/**
 * Summary of an enabled or installed [android.accessibilityservice.AccessibilityServiceInfo].
 */
data class AccessibilityServiceSummary(
    val id: String,
    val packageName: String,
    val label: String,
    val feedbackTypes: List<String>,
    val capabilities: List<String>,
    /** Service description string. */
    val description: String = "",
    /** Short intro text loaded via `loadIntro()` (API 33+). */
    val intro: String = "",
    /** Short summary text loaded via `loadSummary()` (API 26+). */
    val summary: String = "",
    /** Decoded service flags via `AccessibilityServiceInfo.flagToString()`. */
    val flagsDecoded: List<String> = emptyList(),
    /** Interactive UI timeout in milliseconds (API 29+). */
    val interactiveUiTimeoutMs: Int = 0,
    /** Non-interactive UI timeout in milliseconds (API 29+). */
    val nonInteractiveUiTimeoutMs: Int = 0,
    /** Motion event sources bitmask (API 34+). */
    val motionEventSources: Int = 0,
    /** Settings activity name, if declared. */
    val settingsActivityName: String = "",
    /** Quick Settings tile service name, if declared (API 31+). */
    val tileServiceName: String = "",
    /** Whether this service is marked as an accessibility tool (API 31+). */
    val isAccessibilityTool: Boolean = false,
    /** Whether this service can retrieve window content. */
    val canRetrieveWindowContent: Boolean = false,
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
    /** All installed accessibility services on the device. */
    val installedServices: List<AccessibilityServiceSummary> = emptyList(),
    /** Whether the system accessibility button is supported (API 27+). */
    val isAccessibilityButtonSupported: Boolean = false,
    /** High contrast text state reported by `AccessibilityManager.isHighContrastTextEnabled()` (API 36+). */
    val isHighContrastPlatformEnabled: Boolean = false,
    /** Whether the current request is from an accessibility tool (API 34+). */
    val isRequestFromAccessibilityTool: Boolean = false,
    /** Accessibility focus outline color ARGB (API 33+). */
    val focusColor: Int = 0,
    /** Accessibility focus outline stroke width in pixels (API 33+). */
    val focusStrokeWidth: Int = 0,
)

/**
 * Snapshot of active [android.view.inputmethod.InputMethodManager] subtypes and
 * [android.inputmethodservice.InputMethodService] / [android.inputmethodservice.ExtractEditText] metadata.
 */
data class ImeSubtypeInspection(
    /** Current IME identifier from `getCurrentInputMethodInfo()` (API 34+) or fallback. */
    val currentImeId: String,
    /** Locale/language tag of `getCurrentInputMethodSubtype()`. */
    val currentSubtypeLocale: String,
    /** Mode string of `getCurrentInputMethodSubtype()` (e.g. `keyboard`, `voice`). */
    val currentSubtypeMode: String,
    /** Locale/language tag of `getLastInputMethodSubtype()`. */
    val lastSubtypeLocale: String,
    /** Formatted list of enabled subtypes from `getEnabledInputMethodSubtypeList()`. */
    val enabledSubtypes: List<String>,
    /** Capability and lifecycle metadata summary for `InputMethodService` and `ExtractEditText`. */
    val inputMethodServiceSummary: String,
)

/**
 * Diagnostic sample built with [android.view.inputmethod.EditorBoundsInfo.Builder] (API 33+)
 * and [android.view.inputmethod.DeleteRangeGesture.Builder] (API 34+).
 */
data class EditorBoundsDeleteRangeSample(
    /** Formatted `EditorBoundsInfo.getEditorBounds()` rectangle. */
    val editorBounds: String,
    /** Formatted `EditorBoundsInfo.getHandwritingBounds()` rectangle. */
    val handwritingBounds: String,
    /** Formatted `DeleteRangeGesture` diagnostic string. */
    val deleteRangeSummary: String,
    /** Whether `EditorBoundsInfo` (API 33+) is supported on this device. */
    val supported: Boolean,
)

/**
 * Snapshot of an [android.view.accessibility.AccessibilityNodeInfo] tree, actions, and extra data.
 */
data class AccessibilityNodeInspection(
    /** Class name of the inspected root node. */
    val rootClassName: String,
    /** Direct child count of the root node. */
    val childCount: Int,
    /** Number of [android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction] items. */
    val actionCount: Int,
    /** Sample action labels/IDs exposed on the root node. */
    val sampleActions: List<String>,
    /** Available extra data keys reported by `getAvailableExtraData()`. */
    val availableExtraData: List<String>,
    /** Whether `isAccessibilityDataSensitive()` (API 34+) is true on the root node. */
    val isDataSensitive: Boolean,
    /** Number of nodes matched by `findAccessibilityNodeInfosByViewId()`. */
    val viewIdMatchCount: Int,
    /** Whether `findFocus(FOCUS_INPUT)` returned a non-null node. */
    val hasInputFocusNode: Boolean,
    /** Whether `findFocus(FOCUS_ACCESSIBILITY)` returned a non-null node. */
    val hasAccessibilityFocusNode: Boolean,
    /** Indented summary of the inspected node subtree. */
    val treeSummary: String,
)

/**
 * Diagnostic summary of a sample [android.accessibilityservice.GestureDescription] and
 * [android.accessibilityservice.GestureDescription.StrokeDescription].
 */
data class GestureDescriptionSample(
    /** Number of strokes in the built [android.accessibilityservice.GestureDescription]. */
    val strokeCount: Int,
    /** Platform maximum stroke count from `GestureDescription.getMaxStrokeCount()`. */
    val maxStrokeCount: Int,
    /** Platform maximum gesture duration in milliseconds from `GestureDescription.getMaxGestureDuration()`. */
    val maxGestureDurationMs: Long,
    /** Duration of the primary stroke in milliseconds. */
    val strokeDurationMs: Long,
    /** Whether the primary stroke is marked `willContinue()`. */
    val willContinue: Boolean,
    /** Target display ID from `GestureDescription.getDisplayId()` (API 30+). */
    val displayId: Int,
    /** Human-readable summary of the built gesture description and strokes. */
    val summary: String,
)
