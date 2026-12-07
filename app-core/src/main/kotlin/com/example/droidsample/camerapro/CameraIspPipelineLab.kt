package com.example.droidsample.camerapro

import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.TonemapCurve
import android.media.ImageReader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Inspects and applies advanced Camera2 ISP pipeline keys on [CaptureRequest.Builder]
 * and extracts per-frame telemetry from [TotalCaptureResult].
 */
class CameraIspPipelineLab(
    private val cameraManager: CameraManager
) {
    private val _capabilityReport = MutableStateFlow<IspCapabilityReport?>(null)
    val capabilityReport: StateFlow<IspCapabilityReport?> = _capabilityReport.asStateFlow()

    private val _latestTelemetry = MutableStateFlow<IspTelemetrySnapshot?>(null)
    val latestTelemetry: StateFlow<IspTelemetrySnapshot?> = _latestTelemetry.asStateFlow()

    /**
     * Inspects ISP-related [CameraCharacteristics] for [cameraId].
     */
    fun inspectCapabilities(cameraId: String): CameraProResult<IspCapabilityReport> {
        return try {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)

            val tonemapModes = characteristics
                .get(CameraCharacteristics.TONEMAP_AVAILABLE_TONE_MAP_MODES)
                ?.toList()
                .orEmpty()

            val tonemapMaxCurvePoints = characteristics
                .get(CameraCharacteristics.TONEMAP_MAX_CURVE_POINTS)
                ?: 0

            val hotPixelModes = characteristics
                .get(CameraCharacteristics.HOT_PIXEL_AVAILABLE_HOT_PIXEL_MODES)
                ?.toList()
                .orEmpty()

            val shadingModes = characteristics
                .get(CameraCharacteristics.SHADING_AVAILABLE_MODES)
                ?.toList()
                .orEmpty()

            val capabilities = characteristics
                .get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                ?.toSet()
                .orEmpty()

            val colorCorrectionModes = buildList {
                add(CameraMetadata.COLOR_CORRECTION_MODE_FAST)
                add(CameraMetadata.COLOR_CORRECTION_MODE_HIGH_QUALITY)
                if (CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING in capabilities) {
                    add(CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
                }
            }

            val faceDetectModes = characteristics
                .get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)
                ?.toList()
                .orEmpty()

            val autoframingSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                isAutoframingSupportedApi34(characteristics)
            } else {
                false
            }

            val lowLightBoostSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                isLowLightBoostSupportedApi35(characteristics)
            } else {
                false
            }

            val report = IspCapabilityReport(
                cameraId = cameraId,
                tonemapModes = tonemapModes,
                tonemapMaxCurvePoints = tonemapMaxCurvePoints,
                hotPixelModes = hotPixelModes,
                shadingModes = shadingModes,
                colorCorrectionModes = colorCorrectionModes,
                faceDetectModes = faceDetectModes,
                autoframingSupported = autoframingSupported,
                lowLightBoostSupported = lowLightBoostSupported
            )

            _capabilityReport.value = report
            CameraProResult.Success(report)
        } catch (e: SecurityException) {
            CameraProResult.PermissionDenied("android.permission.CAMERA")
        } catch (e: Exception) {
            CameraProResult.Error("Failed to inspect ISP capabilities for $cameraId", e)
        }
    }

    /**
     * Applies [config] ISP keys to [builder], guarding API 34+ and API 35+ keys safely.
     */
    fun applyIspConfig(
        builder: CaptureRequest.Builder,
        config: IspPipelineConfig
    ): CameraProResult<Unit> {
        return try {
            config.tonemapMode?.let { mode ->
                builder.set(CaptureRequest.TONEMAP_MODE, mode)
            }
            config.tonemapCurveRgb?.let { (red, green, blue) ->
                builder.set(CaptureRequest.TONEMAP_MODE, CameraMetadata.TONEMAP_MODE_CONTRAST_CURVE)
                builder.set(CaptureRequest.TONEMAP_CURVE, TonemapCurve(red, green, blue))
            }
            config.colorCorrectionMode?.let { mode ->
                builder.set(CaptureRequest.COLOR_CORRECTION_MODE, mode)
            }
            config.hotPixelMode?.let { mode ->
                builder.set(CaptureRequest.HOT_PIXEL_MODE, mode)
            }
            config.shadingMode?.let { mode ->
                builder.set(CaptureRequest.SHADING_MODE, mode)
            }
            config.faceDetectMode?.let { mode ->
                builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, mode)
            }

            if (config.autoframingMode != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ) {
                applyAutoframingApi34(builder, config.autoframingMode)
            }

            if (config.enableLowLightBoostAe &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
            ) {
                applyLowLightBoostApi35(builder)
            }

            CameraProResult.Success(Unit)
        } catch (e: IllegalArgumentException) {
            CameraProResult.Error("Unsupported CaptureRequest ISP key or value", e)
        } catch (e: Exception) {
            CameraProResult.Error("Failed to apply ISP configuration", e)
        }
    }

    /**
     * Extracts ISP telemetry from [result] and updates [latestTelemetry].
     */
    fun extractTelemetry(result: TotalCaptureResult): IspTelemetrySnapshot {
        val autoframingState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            getAutoframingStateApi34(result)
        } else {
            null
        }

        val lowLightBoostState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            getLowLightBoostStateApi35(result)
        } else {
            null
        }

        val snapshot = IspTelemetrySnapshot(
            frameNumber = result.frameNumber,
            sensorTimestampNs = result.get(CaptureResult.SENSOR_TIMESTAMP) ?: 0L,
            tonemapMode = result.get(CaptureResult.TONEMAP_MODE),
            colorCorrectionMode = result.get(CaptureResult.COLOR_CORRECTION_MODE),
            hotPixelMode = result.get(CaptureResult.HOT_PIXEL_MODE),
            shadingMode = result.get(CaptureResult.SHADING_MODE),
            faceDetectMode = result.get(CaptureResult.STATISTICS_FACE_DETECT_MODE),
            detectedFaceCount = result.get(CaptureResult.STATISTICS_FACES)?.size ?: 0,
            autoframingState = autoframingState,
            lowLightBoostState = lowLightBoostState,
            exposureTimeNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
            isoSensitivity = result.get(CaptureResult.SENSOR_SENSITIVITY)
        )

        _latestTelemetry.value = snapshot
        return snapshot
    }

    /**
     * Builds and inspects a [TonemapCurve] from RGB gamma curve arrays using [TonemapCurve.getPointCount],
     * [TonemapCurve.getPoint], [TonemapCurve.copyColorCurve], and channel/level constants.
     */
    fun inspectTonemapCurve(
        red: FloatArray,
        green: FloatArray,
        blue: FloatArray
    ): TonemapCurveSummary {
        val curve = TonemapCurve(red, green, blue)
        val redCount = curve.getPointCount(TonemapCurve.CHANNEL_RED)
        val greenCount = curve.getPointCount(TonemapCurve.CHANNEL_GREEN)
        val blueCount = curve.getPointCount(TonemapCurve.CHANNEL_BLUE)

        val firstPt = curve.getPoint(TonemapCurve.CHANNEL_RED, 0)
        val midPt = curve.getPoint(TonemapCurve.CHANNEL_RED, (redCount / 2).coerceAtLeast(0))
        val lastPt = curve.getPoint(TonemapCurve.CHANNEL_RED, (redCount - 1).coerceAtLeast(0))

        val copied = FloatArray(redCount * TonemapCurve.POINT_SIZE)
        curve.copyColorCurve(TonemapCurve.CHANNEL_RED, copied, 0)

        fun fmtPt(x: Float, y: Float): String {
            val clampedX = x.coerceIn(TonemapCurve.LEVEL_BLACK, TonemapCurve.LEVEL_WHITE)
            val clampedY = y.coerceIn(TonemapCurve.LEVEL_BLACK, TonemapCurve.LEVEL_WHITE)
            return "(${"%.2f".format(clampedX)}, ${"%.2f".format(clampedY)})"
        }

        return TonemapCurveSummary(
            redPointCount = redCount,
            greenPointCount = greenCount,
            bluePointCount = blueCount,
            redFirstPoint = fmtPt(firstPt.x, firstPt.y),
            redMidPoint = fmtPt(midPt.x, midPt.y),
            redLastPoint = fmtPt(lastPt.x, lastPt.y),
            copiedRedArraySize = copied.size
        )
    }

    /**
     * Creates temporary [SurfaceTexture] and [ImageReader] instances to inspect DataSpace (API 33+),
     * hardware buffer format/usage (API 28+), buffer discarding, and release state.
     */
    fun inspectSurfaceAndImageReader(
        width: Int = 640,
        height: Int = 480,
        format: Int = ImageFormat.YUV_420_888
    ): SurfaceAndReaderDiagnostics {
        val reader = ImageReader.newInstance(width, height, format, 2)
        var acquiredStatus = "No frame queued (null)"
        try {
            val img = reader.acquireNextImage()
            if (img != null) {
                acquiredStatus = "Acquired ${img.width}x${img.height}"
                img.close()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                reader.discardFreeBuffers()
            }
        } catch (e: Exception) {
            acquiredStatus = "acquireNextImage: ${e.javaClass.simpleName}"
        }

        val readerFormat = reader.imageFormat
        val readerMaxImages = reader.maxImages
        val hwFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            reader.hardwareBufferFormat
        } else null
        val usage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            reader.usage
        } else null
        val readerDataSpace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { reader.dataSpace }.getOrNull()
        } else null
        reader.close()

        val st = SurfaceTexture(0)
        runCatching { st.attachToGLContext(0) }
        runCatching { st.releaseTexImage() }
        runCatching { st.detachFromGLContext() }
        val stDataSpace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { st.dataSpace }.getOrNull()
        } else readerDataSpace
        st.release()

        return SurfaceAndReaderDiagnostics(
            surfaceTextureReleased = st.isReleased,
            surfaceTextureDataSpace = stDataSpace,
            imageReaderFormat = readerFormat,
            imageReaderMaxImages = readerMaxImages,
            imageReaderHardwareFormat = hwFormat,
            imageReaderUsage = usage,
            acquiredImageStatus = acquiredStatus
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun isAutoframingSupportedApi34(characteristics: CameraCharacteristics): Boolean {
        return characteristics.get(CameraCharacteristics.CONTROL_AUTOFRAMING_AVAILABLE) == true
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun isLowLightBoostSupportedApi35(characteristics: CameraCharacteristics): Boolean {
        val aeModes = characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)
            ?: return false
        return aeModes.contains(
            CameraMetadata.CONTROL_AE_MODE_ON_LOW_LIGHT_BOOST_BRIGHTNESS_PRIORITY
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun applyAutoframingApi34(builder: CaptureRequest.Builder, mode: Int) {
        builder.set(CaptureRequest.CONTROL_AUTOFRAMING, mode)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun applyLowLightBoostApi35(builder: CaptureRequest.Builder) {
        builder.set(
            CaptureRequest.CONTROL_AE_MODE,
            CameraMetadata.CONTROL_AE_MODE_ON_LOW_LIGHT_BOOST_BRIGHTNESS_PRIORITY
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun getAutoframingStateApi34(result: TotalCaptureResult): Int? {
        return result.get(CaptureResult.CONTROL_AUTOFRAMING_STATE)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun getLowLightBoostStateApi35(result: TotalCaptureResult): Int? {
        return result.get(CaptureResult.CONTROL_LOW_LIGHT_BOOST_STATE)
    }
}
