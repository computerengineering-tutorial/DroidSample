package com.example.droidsample.ui.camerapro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.CameraIspPipelineLab
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.IspCameraParamsDiagnostics
import com.example.droidsample.camerapro.IspCapabilityReport
import com.example.droidsample.camerapro.IspPipelineConfig
import com.example.droidsample.camerapro.SurfaceAndReaderDiagnostics
import com.example.droidsample.camerapro.TonemapCurveSummary
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import kotlin.math.pow

/** Descriptor for an integer Camera2 ISP mode chip selector row. */
private data class IspModeSelectorSpec(
    val title: String,
    val options: List<Int?>,
    val selected: Int?,
    val onSelect: (Int?) -> Unit,
    val labelProvider: (Int?) -> String,
)

/** Tab UI for inspecting ISP capabilities and running live captures via [CameraIspPipelineLab]. */
@Composable
internal fun IspPipelineLabTab(
    cameraId: String?,
    cameraManager: CameraManager,
    ispLab: CameraIspPipelineLab,
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val capabilityReport by ispLab.capabilityReport.collectAsStateWithLifecycle()
    val latestTelemetry by ispLab.latestTelemetry.collectAsStateWithLifecycle()

    var inspectResult by remember { mutableStateOf<CameraProResult<IspCapabilityReport>?>(null) }
    var liveCaptureResult by remember { mutableStateOf<CameraProResult<Unit>?>(null) }
    var tonemapSummary by remember { mutableStateOf<TonemapCurveSummary?>(null) }
    var surfaceReaderDiag by remember { mutableStateOf<SurfaceAndReaderDiagnostics?>(null) }
    var cameraParamsDiag by remember { mutableStateOf<IspCameraParamsDiagnostics?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    var selectedTonemapMode by remember { mutableStateOf<Int?>(CameraMetadata.TONEMAP_MODE_FAST) }
    var useCustomCurve by remember { mutableStateOf(false) }
    var redGamma by remember { mutableFloatStateOf(1.0f) }
    var greenGamma by remember { mutableFloatStateOf(1.0f) }
    var blueGamma by remember { mutableFloatStateOf(1.0f) }
    var selectedColorCorrectionMode by remember { mutableStateOf<Int?>(CameraMetadata.COLOR_CORRECTION_MODE_FAST) }
    var selectedHotPixelMode by remember { mutableStateOf<Int?>(CameraMetadata.HOT_PIXEL_MODE_FAST) }
    var selectedShadingMode by remember { mutableStateOf<Int?>(CameraMetadata.SHADING_MODE_FAST) }
    var selectedFaceDetectMode by remember { mutableStateOf<Int?>(CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF) }
    var autoframingEnabled by remember { mutableStateOf(false) }
    var lowLightBoostEnabled by remember { mutableStateOf(false) }

    val activeConfig = remember(
        selectedTonemapMode, useCustomCurve, redGamma, greenGamma, blueGamma,
        selectedColorCorrectionMode, selectedHotPixelMode, selectedShadingMode,
        selectedFaceDetectMode, autoframingEnabled, lowLightBoostEnabled,
    ) {
        IspPipelineConfig(
            tonemapMode = if (useCustomCurve) null else selectedTonemapMode,
            tonemapCurveRgb = if (useCustomCurve) Triple(buildGammaCurve(redGamma), buildGammaCurve(greenGamma), buildGammaCurve(blueGamma)) else null,
            colorCorrectionMode = selectedColorCorrectionMode,
            hotPixelMode = selectedHotPixelMode,
            shadingMode = selectedShadingMode,
            faceDetectMode = selectedFaceDetectMode,
            autoframingMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                if (autoframingEnabled) CameraMetadata.CONTROL_AUTOFRAMING_ON else CameraMetadata.CONTROL_AUTOFRAMING_OFF
            } else null,
            enableLowLightBoostAe = lowLightBoostEnabled,
        )
    }

    val cameraThread = remember { HandlerThread("IspLabCameraThread").apply { start() } }
    val cameraHandler = remember(cameraThread) { Handler(cameraThread.looper) }
    DisposableEffect(cameraThread) { onDispose { cameraThread.quitSafely() } }

    val tonemapOptions = remember(capabilityReport) { capabilityReport?.tonemapModes?.takeIf { it.isNotEmpty() } ?: listOf(CameraMetadata.TONEMAP_MODE_FAST, CameraMetadata.TONEMAP_MODE_HIGH_QUALITY, CameraMetadata.TONEMAP_MODE_CONTRAST_CURVE) }
    val colorCorrectionOptions = remember(capabilityReport) { capabilityReport?.colorCorrectionModes?.takeIf { it.isNotEmpty() } ?: listOf(CameraMetadata.COLOR_CORRECTION_MODE_FAST, CameraMetadata.COLOR_CORRECTION_MODE_HIGH_QUALITY) }
    val hotPixelOptions = remember(capabilityReport) { capabilityReport?.hotPixelModes?.takeIf { it.isNotEmpty() } ?: listOf(CameraMetadata.HOT_PIXEL_MODE_OFF, CameraMetadata.HOT_PIXEL_MODE_FAST, CameraMetadata.HOT_PIXEL_MODE_HIGH_QUALITY) }
    val shadingOptions = remember(capabilityReport) { capabilityReport?.shadingModes?.takeIf { it.isNotEmpty() } ?: listOf(CameraMetadata.SHADING_MODE_OFF, CameraMetadata.SHADING_MODE_FAST, CameraMetadata.SHADING_MODE_HIGH_QUALITY) }
    val faceDetectOptions = remember(capabilityReport) { capabilityReport?.faceDetectModes?.takeIf { it.isNotEmpty() } ?: listOf(CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF, CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE) }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard("ISP Capabilities Inspection", subtitle = "Inspect tonemap, hot pixel, shading, color correction, face detect, autoframing (API 34+), & low-light boost (API 35+)") {
                LabQuickActions("Inspect ISP Capabilities" to { cameraId?.let { inspectResult = ispLab.inspectCapabilities(it) } }, style = LabActionStyle.FILLED, enabled = cameraId != null)
                CameraProResultBanner(inspectResult, { r -> "Camera ${r.cameraId}: ${r.tonemapModes.size} tonemap, ${r.hotPixelModes.size} hot-pixel, ${r.shadingModes.size} shading modes" }, onRequestPermission = onRequestCameraPermission)
                capabilityReport?.let { r ->
                    LabKeyValueList(
                        "Camera ID" to r.cameraId,
                        "Tonemap Max Curve Pts" to r.tonemapMaxCurvePoints.toString(),
                        "Tonemap Modes" to r.tonemapModes.joinToString(", ", transform = ::tonemapModeLabel),
                        "Hot Pixel Modes" to r.hotPixelModes.joinToString(", ", transform = ::hotPixelModeLabel),
                        "Shading Modes" to r.shadingModes.joinToString(", ", transform = ::shadingModeLabel),
                        "Color Correction" to r.colorCorrectionModes.joinToString(", ", transform = ::colorCorrectionModeLabel),
                        "Face Detect Modes" to r.faceDetectModes.joinToString(", ", transform = ::faceDetectModeLabel),
                        monospace = true,
                    )
                    LabBooleanList("Autoframing (API 34+)" to r.autoframingSupported, "Low-Light Boost (API 35+)" to r.lowLightBoostSupported)
                }
            }
        }

        item {
            LabSectionCard("ISP Pipeline Configurator", subtitle = "Configure IspPipelineConfig keys applied to CaptureRequest.Builder") {
                Text("Tonemap Mode", style = MaterialTheme.typography.labelLarge)
                LabChipSelector<Int?>(tonemapOptions, if (useCustomCurve) null else selectedTonemapMode, { useCustomCurve = false; selectedTonemapMode = it }, ::tonemapModeLabel)
                LabSwitchRow("Custom RGB Tonemap Curve", useCustomCurve, { useCustomCurve = it })
                if (useCustomCurve) {
                    listOf(Triple("Red Gamma", redGamma) { v: Float -> redGamma = v }, Triple("Green Gamma", greenGamma) { v: Float -> greenGamma = v }, Triple("Blue Gamma", blueGamma) { v: Float -> blueGamma = v })
                        .forEach { (label, gamma, onChange) -> LabLabeledSlider(label, gamma, onChange, "%.2f".format(gamma), valueRange = 0.5f..2.2f) }
                }

                listOf(
                    IspModeSelectorSpec("Color Correction Mode", colorCorrectionOptions, selectedColorCorrectionMode, { selectedColorCorrectionMode = it }, ::colorCorrectionModeLabel),
                    IspModeSelectorSpec("Hot Pixel Mode", hotPixelOptions, selectedHotPixelMode, { selectedHotPixelMode = it }, ::hotPixelModeLabel),
                    IspModeSelectorSpec("Shading Mode", shadingOptions, selectedShadingMode, { selectedShadingMode = it }, ::shadingModeLabel),
                    IspModeSelectorSpec("Face Detect Mode", faceDetectOptions, selectedFaceDetectMode, { selectedFaceDetectMode = it }, ::faceDetectModeLabel),
                ).forEach { spec ->
                    Text(spec.title, style = MaterialTheme.typography.labelLarge)
                    LabChipSelector<Int?>(spec.options, spec.selected, spec.onSelect, spec.labelProvider)
                }

                LabSwitchRow("Autoframing (API 34+)", autoframingEnabled, { autoframingEnabled = it }, enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                LabSwitchRow("Low-Light Boost AE (API 35+)", lowLightBoostEnabled, { lowLightBoostEnabled = it }, enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM)

                LabQuickActions(
                    (if (isCapturing) "Capturing ISP Telemetry..." else "Apply & Capture Live Telemetry") to {
                        if (cameraId != null && !isCapturing) {
                            isCapturing = true
                            runLiveIspCapture(context, cameraManager, cameraId, cameraHandler, ispLab, activeConfig) { liveCaptureResult = it; isCapturing = false }
                        }
                    },
                    style = LabActionStyle.FILLED,
                    enabled = cameraId != null && !isCapturing,
                )
                CameraProResultBanner(liveCaptureResult, { "ISP config applied and TotalCaptureResult telemetry extracted" }, onRequestPermission = onRequestCameraPermission)
            }
        }

        item {
            LabSectionCard("Live ISP Telemetry Snapshot", subtitle = "Extracted from TotalCaptureResult via extractTelemetry()") {
                val snap = latestTelemetry
                if (snap == null) {
                    Text("No capture telemetry recorded yet. Tap 'Apply & Capture Live Telemetry' above.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LabKeyValueList(
                        "Frame Number" to snap.frameNumber.toString(),
                        "Sensor Timestamp (ns)" to snap.sensorTimestampNs.toString(),
                        "Tonemap Mode" to tonemapModeLabel(snap.tonemapMode),
                        "Color Correction" to colorCorrectionModeLabel(snap.colorCorrectionMode),
                        "Hot Pixel Mode" to hotPixelModeLabel(snap.hotPixelMode),
                        "Shading Mode" to shadingModeLabel(snap.shadingMode),
                        "Face Detect Mode" to faceDetectModeLabel(snap.faceDetectMode),
                        "Detected Faces" to snap.detectedFaceCount.toString(),
                        "Autoframing State" to (snap.autoframingState?.toString() ?: "N/A"),
                        "Low-Light Boost State" to (snap.lowLightBoostState?.toString() ?: "N/A"),
                        "Exposure Time (ns)" to (snap.exposureTimeNs?.toString() ?: "N/A"),
                        "ISO Sensitivity" to (snap.isoSensitivity?.toString() ?: "N/A"),
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabCollapsibleSection("TonemapCurve & Surface/ImageReader Inspector", subtitle = "Inspect TonemapCurve points/copyColorCurve and SurfaceTexture/ImageReader DataSpace & usage", initialExpanded = false) {
                LabQuickActions(
                    "Inspect TonemapCurve" to {
                        tonemapSummary = ispLab.inspectTonemapCurve(
                            buildGammaCurve(redGamma),
                            buildGammaCurve(greenGamma),
                            buildGammaCurve(blueGamma),
                        )
                    },
                    "Inspect Surface & ImageReader" to {
                        surfaceReaderDiag = ispLab.inspectSurfaceAndImageReader()
                    },
                    "Inspect Camera2 Params" to {
                        cameraParamsDiag = ispLab.inspectCameraParams(cameraId ?: "0")
                    },
                    style = LabActionStyle.TONAL,
                )
                tonemapSummary?.let { tc ->
                    LabKeyValueList(
                        "Point Counts (R/G/B)" to "${tc.redPointCount} / ${tc.greenPointCount} / ${tc.bluePointCount}",
                        "Red First Point" to tc.redFirstPoint,
                        "Red Mid Point" to tc.redMidPoint,
                        "Red Last Point" to tc.redLastPoint,
                        "Copied Red Array Size" to tc.copiedRedArraySize.toString(),
                        monospace = true,
                    )
                }
                surfaceReaderDiag?.let { sr ->
                    LabBooleanList("SurfaceTexture Released" to sr.surfaceTextureReleased, trueLabel = "Released", falseLabel = "Active")
                    LabKeyValueList(
                        "SurfaceTexture DataSpace" to (sr.surfaceTextureDataSpace?.toString() ?: "N/A"),
                        "ImageReader Format" to sr.imageReaderFormat.toString(),
                        "ImageReader Max Images" to sr.imageReaderMaxImages.toString(),
                        "ImageReader HW Format" to (sr.imageReaderHardwareFormat?.let { "0x${Integer.toHexString(it)}" } ?: "N/A"),
                        "ImageReader Usage" to (sr.imageReaderUsage?.let { "0x${java.lang.Long.toHexString(it)}" } ?: "N/A"),
                        "Acquired Image Status" to sr.acquiredImageStatus,
                        monospace = true,
                    )
                }
                cameraParamsDiag?.let { cp ->
                    LabBooleanList("InputConfig Multi-Resolution" to cp.inputConfigIsMultiResolution, trueLabel = "Yes", falseLabel = "No")
                    LabKeyValueList(
                        "DeviceState Orient (Normal / Folded)" to "${cp.deviceStateOrientationNormal ?: "N/A"} / ${cp.deviceStateOrientationFolded ?: "N/A"}",
                        "LensIntrinsics TS (ns)" to (cp.lensIntrinsicsTimestampNs?.toString() ?: "N/A"),
                        "LensIntrinsics Values" to cp.lensIntrinsicsValues,
                        "BlackLevel Offsets (count=${cp.blackLevelCopyCount})" to cp.blackLevelPatternOffsets,
                        "ColorSpaceTransform (0,0=${cp.colorSpaceTransformElement00})" to cp.colorSpaceTransformSummary,
                        "InputConfiguration" to cp.inputConfigSummary,
                        "MultiRes InputConfig" to cp.multiResInputSummary,
                        monospace = true,
                    )
                }
            }
        }
    }
}

/** Builds a 3-point tonemap gamma curve array from the given [gamma] exponent. */
private fun buildGammaCurve(gamma: Float): FloatArray {
    val mid = 0.5f.pow(1f / gamma.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
    return floatArrayOf(0.0f, 0.0f, 0.5f, mid, 1.0f, 1.0f)
}

/** Checks camera permission and executes a live ISP capture with the given [config]. */
@SuppressLint("MissingPermission")
private fun runLiveIspCapture(
    context: Context,
    cameraManager: CameraManager,
    cameraId: String,
    handler: Handler,
    ispLab: CameraIspPipelineLab,
    config: IspPipelineConfig,
    onComplete: (CameraProResult<Unit>) -> Unit,
) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
        onComplete(CameraProResult.PermissionDenied(Manifest.permission.CAMERA)); return
    }
    val imageReader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2).apply {
        setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, handler)
    }
    var openedDevice: CameraDevice? = null
    fun cleanup() { runCatching { openedDevice?.close() }; runCatching { imageReader.close() } }
    fun fail(res: CameraProResult<Unit>) { cleanup(); onComplete(res) }

    try {
        cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                openedDevice = camera
                val surface = imageReader.surface
                val sessionCb = object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        try {
                            val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }
                            val applyResult = ispLab.applyIspConfig(builder, config)
                            if (applyResult !is CameraProResult.Success) { fail(applyResult); return }
                            session.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                                    ispLab.extractTelemetry(result); fail(CameraProResult.Success(Unit))
                                }
                                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) =
                                    fail(CameraProResult.Error("Capture failed (reason=${failure.reason})"))
                            }, handler)
                        } catch (e: Exception) { fail(CameraProResult.Error("Failed during ISP capture", e)) }
                    }
                    override fun onConfigureFailed(session: CameraCaptureSession) = fail(CameraProResult.Error("CameraCaptureSession configuration failed"))
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        camera.createCaptureSession(SessionConfiguration(SessionConfiguration.SESSION_REGULAR, listOf(OutputConfiguration(surface)), { handler.post(it) }, sessionCb))
                    } else {
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(listOf(surface), sessionCb, handler)
                    }
                } catch (e: Exception) { fail(CameraProResult.Error("Failed to create capture session", e)) }
            }
            override fun onDisconnected(camera: CameraDevice) = fail(CameraProResult.Error("Camera $cameraId disconnected"))
            override fun onError(camera: CameraDevice, error: Int) = fail(CameraProResult.Error("Camera $cameraId error code: $error"))
        }, handler)
    } catch (e: SecurityException) {
        fail(CameraProResult.PermissionDenied(Manifest.permission.CAMERA))
    } catch (e: Exception) {
        fail(CameraProResult.Error("Failed to open camera $cameraId", e))
    }
}
