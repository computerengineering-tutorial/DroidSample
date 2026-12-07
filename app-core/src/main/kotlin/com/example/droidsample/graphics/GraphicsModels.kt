package com.example.droidsample.graphics

/**
 * Typed uniform value for AGSL [android.graphics.RuntimeShader] parameters.
 */
sealed interface AgslUniformValue {
    /**
     * Single scalar float uniform (`uniform float`).
     */
    data class FloatValue(val value: Float) : AgslUniformValue

    /**
     * Two-component float vector uniform (`uniform float2`).
     */
    data class Vec2Value(val x: Float, val y: Float) : AgslUniformValue

    /**
     * Packed ARGB color uniform (`layout(color) uniform half4`).
     */
    data class ColorValue(val colorInt: Int) : AgslUniformValue

    /**
     * Single scalar integer uniform (`uniform int`).
     */
    data class IntValue(val value: Int) : AgslUniformValue
}

/**
 * Immutable definition of an AGSL shader preset.
 *
 * @property id Stable unique identifier for the preset.
 * @property title Human-readable display title.
 * @property description Concise explanation of the visual effect and uniforms.
 * @property agslSource Valid AGSL shader program source.
 * @property requiresChildShader Whether the shader expects a bound input [android.graphics.Shader].
 * @property childShaderUniformName Name of the `uniform shader` parameter when [requiresChildShader] is true.
 * @property defaultUniforms Default uniform values applied when instantiating the shader.
 */
data class AgslShaderPreset(
    val id: String,
    val title: String,
    val description: String,
    val agslSource: String,
    val requiresChildShader: Boolean = false,
    val childShaderUniformName: String? = null,
    val defaultUniforms: Map<String, AgslUniformValue> = emptyMap(),
)

/**
 * Color filter presets supported by [RenderEffectFactory].
 */
enum class ColorFilterPreset {
    GRAYSCALE,
    SEPIA,
    HIGH_CONTRAST,
}

/**
 * Real-time frame pacing and jank diagnostics emitted by [FramePacingMonitor].
 *
 * @property currentFps Instantaneous/windowed frames per second.
 * @property avgFrameTimeMs Rolling average frame interval in milliseconds.
 * @property jankFramesCount Total number of frames exceeding the jank threshold.
 * @property totalFrames Total number of measured frames since start/reset.
 * @property targetFps Target display refresh rate in Hz.
 * @property vsyncPeriodNs Expected display vsync interval in nanoseconds.
 * @property isMonitoring Whether Choreographer frame callbacks are currently active.
 * @property adpfSessionActive Whether an ADPF [android.os.PerformanceHintManager.Session] is active.
 */
data class FramePacingMetrics(
    val currentFps: Float = 0f,
    val avgFrameTimeMs: Float = 0f,
    val jankFramesCount: Long = 0L,
    val totalFrames: Long = 0L,
    val targetFps: Float = 60f,
    val vsyncPeriodNs: Long = 16_666_667L,
    val isMonitoring: Boolean = false,
    val adpfSessionActive: Boolean = false,
)

/**
 * Single capability probe result for a [android.hardware.HardwareBuffer] format and usage combination.
 */
data class HardwareBufferSupportEntry(
    val formatName: String,
    val formatCode: Int,
    val usageName: String,
    val usageFlags: Long,
    val width: Int,
    val height: Int,
    val isSupported: Boolean,
)

/**
 * Result of probing [android.hardware.HardwareBuffer.isSupported] capabilities.
 */
sealed interface HardwareBufferProbeResult {
    /**
     * Device API level is below Android 10 (API 29), where `HardwareBuffer.isSupported` is unavailable.
     */
    data object UnsupportedApiLevel : HardwareBufferProbeResult

    /**
     * Device supports `HardwareBuffer.isSupported` probing.
     */
    data class Supported(val entries: List<HardwareBufferSupportEntry>) : HardwareBufferProbeResult
}

/**
 * Result of inspecting [android.graphics.ColorMatrix] and [android.graphics.ColorMatrixColorFilter].
 */
data class ColorMatrixDiagnostics(
    val presetName: String,
    val arrayPreview: String,
    val scaleSummary: String,
    val rotatedSummary: String,
    val concatSummary: String,
    val yuvSample: String,
    val filterRoundTripOk: Boolean,
)

/**
 * Result of allocating and closing a [android.hardware.HardwareBuffer] on API 26+.
 */
data class HardwareBufferAllocationReport(
    val width: Int,
    val height: Int,
    val format: Int,
    val layers: Int,
    val usage: Long,
    val isClosedAfterClose: Boolean,
    val createdSuccessfully: Boolean,
)

/**
 * Diagnostics snapshot for ADPF [android.os.PerformanceHintManager.Session] and Choreographer VSync callbacks.
 */
data class AdpfSessionDiagnostics(
    val preferredUpdateRateNanos: Long,
    val sessionActive: Boolean,
    val powerEfficiencyApplied: Boolean,
    val threadsUpdated: Boolean,
    val vsyncCallbackCount: Int,
)
