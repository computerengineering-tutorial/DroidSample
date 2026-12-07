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

/**
 * Result of decoding a single tile from an encoded image via [android.graphics.BitmapRegionDecoder].
 *
 * @property sourceWidth Full width of the encoded source image in pixels.
 * @property sourceHeight Full height of the encoded source image in pixels.
 * @property tileRectSummary String representation of the decoded [android.graphics.Rect] bounds.
 * @property decodedWidth Width of the decoded tile bitmap in pixels.
 * @property decodedHeight Height of the decoded tile bitmap in pixels.
 * @property sampleSize Subsampling factor passed to [android.graphics.BitmapFactory.Options.inSampleSize].
 * @property isRecycledAfterDecode Whether [android.graphics.BitmapRegionDecoder.isRecycled] is `true` after `recycle()`.
 * @property tileBitmap Decoded [android.graphics.Bitmap] for the requested tile region.
 */
data class BitmapRegionTileResult(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val tileRectSummary: String,
    val decodedWidth: Int,
    val decodedHeight: Int,
    val sampleSize: Int,
    val isRecycledAfterDecode: Boolean,
    val tileBitmap: android.graphics.Bitmap,
)

/**
 * Result of rendering a Canvas probe exercising [android.graphics.ComposePathEffect],
 * [android.graphics.DashPathEffect], [android.graphics.CornerPathEffect], [android.graphics.BlurMaskFilter],
 * [android.graphics.BlendModeColorFilter], and [android.graphics.ComposeShader].
 *
 * @property pathEffectSummary Summary of the composed dash and corner path effects.
 * @property maskFilterSummary Summary of the [android.graphics.BlurMaskFilter] configuration.
 * @property colorFilterSummary Summary of the [android.graphics.BlendModeColorFilter] color and blend mode.
 * @property composeShaderSummary Summary of the [android.graphics.ComposeShader] gradient blend.
 * @property previewBitmap Rendered [android.graphics.Bitmap] preview showing the combined Canvas effects.
 */
data class CanvasFilterEffectProbe(
    val pathEffectSummary: String,
    val maskFilterSummary: String,
    val colorFilterSummary: String,
    val composeShaderSummary: String,
    val previewBitmap: android.graphics.Bitmap,
)

/**
 * Diagnostics report for [android.graphics.drawable.AdaptiveIconDrawable] and
 * [android.graphics.drawable.AnimatedVectorDrawable] inspection.
 *
 * @property adaptiveIconSummary Human-readable summary of the inspected adaptive icon drawable.
 * @property hasBackgroundLayer Whether [android.graphics.drawable.AdaptiveIconDrawable.getBackground] is non-null.
 * @property hasForegroundLayer Whether [android.graphics.drawable.AdaptiveIconDrawable.getForeground] is non-null.
 * @property hasMonochromeLayer Whether [android.graphics.drawable.AdaptiveIconDrawable.getMonochrome] (API 33+) is non-null.
 * @property monochromeApiSupported Whether the device supports `AdaptiveIconDrawable.getMonochrome()` (API 33+).
 * @property animatedVectorSummary Summary of the [android.graphics.drawable.AnimatedVectorDrawable] lifecycle probe.
 * @property avdRunningAfterStart Whether `isRunning()` returned `true` immediately after `start()`.
 * @property avdRunningAfterStop Whether `isRunning()` returned `false` after `stop()` and `reset()`.
 */
data class DrawableInspectorReport(
    val adaptiveIconSummary: String,
    val hasBackgroundLayer: Boolean,
    val hasForegroundLayer: Boolean,
    val hasMonochromeLayer: Boolean,
    val monochromeApiSupported: Boolean,
    val animatedVectorSummary: String,
    val avdRunningAfterStart: Boolean,
    val avdRunningAfterStop: Boolean,
)

/**
 * Result of constructing, configuring, and attaching an Ultra HDR [android.graphics.Gainmap]
 * to a [android.graphics.Bitmap] on Android 14+ (API 34+).
 *
 * @property hasGainmapOnBitmap Whether [android.graphics.Bitmap.hasGainmap] returned `true`.
 * @property gainmapDirection Configured [android.graphics.Gainmap.getGainmapDirection] constant.
 * @property displayRatioForFullHdr Minimum display ratio for full HDR rendering.
 * @property minDisplayRatioForHdrTransition Minimum display ratio where HDR transition begins.
 * @property ratioMinSummary Formatted RGB minimum gainmap ratio vector.
 * @property ratioMaxSummary Formatted RGB maximum gainmap ratio vector.
 * @property gammaSummary Formatted RGB gainmap gamma vector.
 * @property epsilonSdrSummary Formatted RGB SDR epsilon offset vector.
 * @property epsilonHdrSummary Formatted RGB HDR epsilon offset vector.
 * @property alternativePrimariesName Name of [android.graphics.Gainmap.getAlternativeImagePrimaries].
 * @property gainmapContentsSize Pixel dimensions of [android.graphics.Gainmap.getGainmapContents].
 * @property previewBitmap Base [android.graphics.Bitmap] with the attached Ultra HDR gainmap.
 */
data class GainmapInspectionResult(
    val hasGainmapOnBitmap: Boolean,
    val gainmapDirection: Int,
    val displayRatioForFullHdr: Float,
    val minDisplayRatioForHdrTransition: Float,
    val ratioMinSummary: String,
    val ratioMaxSummary: String,
    val gammaSummary: String,
    val epsilonSdrSummary: String,
    val epsilonHdrSummary: String,
    val alternativePrimariesName: String,
    val gainmapContentsSize: String,
    val previewBitmap: android.graphics.Bitmap,
)

/**
 * Result of rendering a [android.graphics.RenderNode] into a [android.hardware.HardwareBuffer]
 * via [android.graphics.HardwareBufferRenderer] on Android 14+ (API 34+).
 *
 * @property bufferWidth Width of the target [android.hardware.HardwareBuffer] in pixels.
 * @property bufferHeight Height of the target [android.hardware.HardwareBuffer] in pixels.
 * @property renderStatus Status code returned by [android.graphics.HardwareBufferRenderer.RenderResult.getStatus].
 * @property renderSucceeded Whether `renderStatus` equals [android.graphics.HardwareBufferRenderer.RenderResult.SUCCESS].
 * @property fenceValid Whether the [android.hardware.SyncFence] returned by the render request was valid.
 * @property isClosedBeforeClose Whether `HardwareBufferRenderer.isClosed()` was `false` before `close()`.
 * @property isClosedAfterClose Whether `HardwareBufferRenderer.isClosed()` was `true` after `close()`.
 * @property lightGeometrySummary Summary of the configured light source geometry parameters.
 * @property lightAlphaSummary Summary of the configured ambient/spot light source alpha values.
 */
data class HardwareBufferRenderResult(
    val bufferWidth: Int,
    val bufferHeight: Int,
    val renderStatus: Int,
    val renderSucceeded: Boolean,
    val fenceValid: Boolean,
    val isClosedBeforeClose: Boolean,
    val isClosedAfterClose: Boolean,
    val lightGeometrySummary: String,
    val lightAlphaSummary: String,
)

/**
 * Result of decoding a synthetic image via [android.graphics.ImageDecoder] on Android 9+ (API 28+).
 *
 * @property sourceMimeType MIME type reported by [android.graphics.ImageDecoder.ImageInfo.getMimeType].
 * @property sourceSizeSummary Original encoded dimensions from [android.graphics.ImageDecoder.ImageInfo.getSize].
 * @property colorSpaceName Name of [android.graphics.ImageDecoder.ImageInfo.getColorSpace].
 * @property isAnimated Whether [android.graphics.ImageDecoder.ImageInfo.isAnimated] is `true`.
 * @property allocatorId Allocator constant configured via [android.graphics.ImageDecoder.setAllocator].
 * @property decodedSizeSummary Target dimensions of the decoded [android.graphics.Bitmap].
 * @property decodedBitmap Decoded [android.graphics.Bitmap] produced by `ImageDecoder.decodeBitmap`.
 */
data class ImageDecoderInspectionResult(
    val sourceMimeType: String,
    val sourceSizeSummary: String,
    val colorSpaceName: String,
    val isAnimated: Boolean,
    val allocatorId: Int,
    val decodedSizeSummary: String,
    val decodedBitmap: android.graphics.Bitmap,
)

/**
 * Result of configuring and destroying an [android.graphics.HardwareRenderer] on Android 10+ (API 29+).
 *
 * @property isOpaque Value returned by [android.graphics.HardwareRenderer.isOpaque] after `setOpaque(true)`.
 * @property syncStatus Status code returned by [android.graphics.HardwareRenderer.FrameRenderRequest.syncAndDraw].
 * @property syncStatusLabel Human-readable label for `syncStatus`.
 * @property lightGeometrySummary Summary of the configured light source geometry parameters.
 * @property destroyedCleanly Whether [android.graphics.HardwareRenderer.destroy] completed without throwing.
 */
data class HardwareRendererInspectionResult(
    val isOpaque: Boolean,
    val syncStatus: Int,
    val syncStatusLabel: String,
    val lightGeometrySummary: String,
    val destroyedCleanly: Boolean,
)
