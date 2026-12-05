package com.example.droidsample.camerapro

/**
 * Immutable models and result wrappers for the Camera2 Pro & EGL14 capability module.
 */
sealed interface CameraProResult<out T> {
    data class Success<T>(val data: T) : CameraProResult<T>
    data class Unsupported(
        val reason: String,
        val requiredApiLevel: Int? = null
    ) : CameraProResult<Nothing>
    data class PermissionDenied(val missingPermission: String) : CameraProResult<Nothing>
    data class Error(val message: String, val cause: Throwable? = null) : CameraProResult<Nothing>
}

/**
 * Describes a supported Camera2 dynamic range profile (API 33+).
 */
data class HdrProfileInfo(
    val profileName: String,
    val profileId: Long,
    val is10Bit: Boolean,
    val supportedConcurrentProfiles: Set<Long>,
    val hasExtraLatency: Boolean = false
)

/**
 * Describes a supported Camera2 color space profile (API 34+).
 */
data class ColorSpaceProfileInfo(
    val colorSpaceName: String,
    val colorSpaceId: Int,
    val imageFormat: Int,
    val supportedDynamicRangeProfiles: Set<Long>
)

/** Source API from which a camera stream use case was discovered. */
enum class StreamUseCaseSource {
    RECOMMENDED_MAP,
    SCALER_AVAILABLE_STREAM_USE_CASES
}

/** Pixel dimensions for a supported stream size. */
data class SizeInfo(
    val width: Int,
    val height: Int
)

/**
 * Describes a stream use case discovered from RecommendedStreamConfigurationMap (API 29+)
 * or SCALER_AVAILABLE_STREAM_USE_CASES (API 33+).
 */
data class StreamUseCaseInfo(
    val useCaseName: String,
    val useCaseId: Long,
    val source: StreamUseCaseSource,
    val supportedFormats: List<Int> = emptyList(),
    val availableSizes: List<SizeInfo> = emptyList()
)

/**
 * Summarizes advanced ISP capabilities supported by a Camera2 device.
 */
data class IspCapabilityReport(
    val cameraId: String,
    val tonemapModes: List<Int>,
    val tonemapMaxCurvePoints: Int,
    val hotPixelModes: List<Int>,
    val shadingModes: List<Int>,
    val colorCorrectionModes: List<Int>,
    val faceDetectModes: List<Int>,
    val autoframingSupported: Boolean,
    val lowLightBoostSupported: Boolean
)

/**
 * Configuration parameters applied to a CaptureRequest.Builder for ISP tuning.
 */
data class IspPipelineConfig(
    val tonemapMode: Int? = null,
    val tonemapCurveRgb: Triple<FloatArray, FloatArray, FloatArray>? = null,
    val colorCorrectionMode: Int? = null,
    val hotPixelMode: Int? = null,
    val shadingMode: Int? = null,
    val faceDetectMode: Int? = null,
    val autoframingMode: Int? = null,
    val enableLowLightBoostAe: Boolean = false
)

/**
 * Snapshot of ISP-related metadata extracted from a TotalCaptureResult.
 */
data class IspTelemetrySnapshot(
    val frameNumber: Long,
    val sensorTimestampNs: Long,
    val tonemapMode: Int?,
    val colorCorrectionMode: Int?,
    val hotPixelMode: Int?,
    val shadingMode: Int?,
    val faceDetectMode: Int?,
    val detectedFaceCount: Int,
    val autoframingState: Int?,
    val lowLightBoostState: Int?,
    val exposureTimeNs: Long?,
    val isoSensitivity: Int?
)

/**
 * Metadata describing an initialized EGL14 context and surface.
 */
data class EglContextInfo(
    val eglVendor: String,
    val eglVersion: String,
    val eglExtensions: String,
    val glRenderer: String,
    val glVersion: String,
    val surfaceWidth: Int,
    val surfaceHeight: Int,
    val isPBuffer: Boolean,
    val isActive: Boolean
)

/**
 * Real-time frame timing metrics from EglOffscreenRenderer.
 */
data class EglFrameStats(
    val renderedFrames: Long = 0L,
    val lastPresentationTimeNs: Long = 0L,
    val estimatedFps: Double = 0.0
)
