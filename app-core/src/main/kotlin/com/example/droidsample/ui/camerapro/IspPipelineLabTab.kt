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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.CameraIspPipelineLab
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.IspCapabilityReport
import com.example.droidsample.camerapro.IspPipelineConfig
import kotlin.math.pow

/** Tab UI for inspecting ISP capabilities and running live captures via [CameraIspPipelineLab]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IspPipelineLabTab(
    cameraId: String?,
    cameraManager: CameraManager,
    ispLab: CameraIspPipelineLab,
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val capabilityReport by ispLab.capabilityReport.collectAsStateWithLifecycle()
    val latestTelemetry by ispLab.latestTelemetry.collectAsStateWithLifecycle()

    var inspectResult by remember { mutableStateOf<CameraProResult<IspCapabilityReport>?>(null) }
    var liveCaptureResult by remember { mutableStateOf<CameraProResult<Unit>?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    var selectedTonemapMode by remember { mutableStateOf<Int?>(CameraMetadata.TONEMAP_MODE_FAST) }
    var useCustomCurve by remember { mutableStateOf(false) }
    var redGamma by remember { mutableFloatStateOf(1.0f) }
    var greenGamma by remember { mutableFloatStateOf(1.0f) }
    var blueGamma by remember { mutableFloatStateOf(1.0f) }

    var selectedColorCorrectionMode by remember {
        mutableStateOf<Int?>(CameraMetadata.COLOR_CORRECTION_MODE_FAST)
    }
    var selectedHotPixelMode by remember {
        mutableStateOf<Int?>(CameraMetadata.HOT_PIXEL_MODE_FAST)
    }
    var selectedShadingMode by remember {
        mutableStateOf<Int?>(CameraMetadata.SHADING_MODE_FAST)
    }
    var selectedFaceDetectMode by remember {
        mutableStateOf<Int?>(CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF)
    }
    var autoframingEnabled by remember { mutableStateOf(false) }
    var lowLightBoostEnabled by remember { mutableStateOf(false) }

    val activeConfig = remember(
        selectedTonemapMode,
        useCustomCurve,
        redGamma,
        greenGamma,
        blueGamma,
        selectedColorCorrectionMode,
        selectedHotPixelMode,
        selectedShadingMode,
        selectedFaceDetectMode,
        autoframingEnabled,
        lowLightBoostEnabled
    ) {
        val curve = if (useCustomCurve) {
            Triple(
                buildGammaCurve(redGamma),
                buildGammaCurve(greenGamma),
                buildGammaCurve(blueGamma)
            )
        } else {
            null
        }
        val autoframingMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (autoframingEnabled) {
                CameraMetadata.CONTROL_AUTOFRAMING_ON
            } else {
                CameraMetadata.CONTROL_AUTOFRAMING_OFF
            }
        } else {
            null
        }
        IspPipelineConfig(
            tonemapMode = if (useCustomCurve) null else selectedTonemapMode,
            tonemapCurveRgb = curve,
            colorCorrectionMode = selectedColorCorrectionMode,
            hotPixelMode = selectedHotPixelMode,
            shadingMode = selectedShadingMode,
            faceDetectMode = selectedFaceDetectMode,
            autoframingMode = autoframingMode,
            enableLowLightBoostAe = lowLightBoostEnabled
        )
    }

    val cameraThread = remember {
        HandlerThread("IspLabCameraThread").apply { start() }
    }
    val cameraHandler = remember(cameraThread) { Handler(cameraThread.looper) }

    DisposableEffect(cameraThread) {
        onDispose {
            cameraThread.quitSafely()
        }
    }

    val tonemapOptions = remember(capabilityReport) {
        capabilityReport?.tonemapModes?.takeIf { it.isNotEmpty() } ?: listOf(
            CameraMetadata.TONEMAP_MODE_FAST,
            CameraMetadata.TONEMAP_MODE_HIGH_QUALITY,
            CameraMetadata.TONEMAP_MODE_CONTRAST_CURVE
        )
    }
    val colorCorrectionOptions = remember(capabilityReport) {
        capabilityReport?.colorCorrectionModes?.takeIf { it.isNotEmpty() } ?: listOf(
            CameraMetadata.COLOR_CORRECTION_MODE_FAST,
            CameraMetadata.COLOR_CORRECTION_MODE_HIGH_QUALITY
        )
    }
    val hotPixelOptions = remember(capabilityReport) {
        capabilityReport?.hotPixelModes?.takeIf { it.isNotEmpty() } ?: listOf(
            CameraMetadata.HOT_PIXEL_MODE_OFF,
            CameraMetadata.HOT_PIXEL_MODE_FAST,
            CameraMetadata.HOT_PIXEL_MODE_HIGH_QUALITY
        )
    }
    val shadingOptions = remember(capabilityReport) {
        capabilityReport?.shadingModes?.takeIf { it.isNotEmpty() } ?: listOf(
            CameraMetadata.SHADING_MODE_OFF,
            CameraMetadata.SHADING_MODE_FAST,
            CameraMetadata.SHADING_MODE_HIGH_QUALITY
        )
    }
    val faceDetectOptions = remember(capabilityReport) {
        capabilityReport?.faceDetectModes?.takeIf { it.isNotEmpty() } ?: listOf(
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF,
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "ISP Capabilities Inspection",
                subtitle = "Inspect tonemap, hot pixel, shading, color correction, face detect, autoframing (API 34+), & low-light boost (API 35+)"
            ) {
                Button(
                    onClick = {
                        if (cameraId != null) {
                            inspectResult = ispLab.inspectCapabilities(cameraId)
                        }
                    },
                    enabled = cameraId != null
                ) {
                    Text("Inspect ISP Capabilities")
                }

                CameraProResultBanner(
                    result = inspectResult,
                    successSummary = { report ->
                        "Camera ${report.cameraId}: ${report.tonemapModes.size} tonemap, ${report.hotPixelModes.size} hot-pixel, ${report.shadingModes.size} shading modes"
                    },
                    onRequestPermission = onRequestCameraPermission
                )

                capabilityReport?.let { report ->
                    KeyValueRow("Camera ID", report.cameraId)
                    KeyValueRow("Tonemap Max Curve Pts", report.tonemapMaxCurvePoints.toString())
                    KeyValueRow(
                        "Tonemap Modes",
                        report.tonemapModes.joinToString(", ") { tonemapModeLabel(it) }
                    )
                    KeyValueRow(
                        "Hot Pixel Modes",
                        report.hotPixelModes.joinToString(", ") { hotPixelModeLabel(it) }
                    )
                    KeyValueRow(
                        "Shading Modes",
                        report.shadingModes.joinToString(", ") { shadingModeLabel(it) }
                    )
                    KeyValueRow(
                        "Color Correction",
                        report.colorCorrectionModes.joinToString(", ") { colorCorrectionModeLabel(it) }
                    )
                    KeyValueRow(
                        "Face Detect Modes",
                        report.faceDetectModes.joinToString(", ") { faceDetectModeLabel(it) }
                    )
                    KeyValueRow("Autoframing (API 34+)", report.autoframingSupported.toString())
                    KeyValueRow("Low-Light Boost (API 35+)", report.lowLightBoostSupported.toString())
                }
            }
        }

        item {
            SectionCard(
                title = "ISP Pipeline Configurator",
                subtitle = "Configure IspPipelineConfig keys applied to CaptureRequest.Builder"
            ) {
                Text("Tonemap Mode", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tonemapOptions.forEach { mode ->
                        FilterChip(
                            selected = !useCustomCurve && selectedTonemapMode == mode,
                            onClick = {
                                useCustomCurve = false
                                selectedTonemapMode = mode
                            },
                            label = { Text(tonemapModeLabel(mode)) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Custom RGB Tonemap Curve", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = useCustomCurve,
                        onCheckedChange = { useCustomCurve = it }
                    )
                }

                if (useCustomCurve) {
                    Text(
                        text = "Red Gamma: ${"%.2f".format(redGamma)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = redGamma,
                        onValueChange = { redGamma = it },
                        valueRange = 0.5f..2.2f
                    )
                    Text(
                        text = "Green Gamma: ${"%.2f".format(greenGamma)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = greenGamma,
                        onValueChange = { greenGamma = it },
                        valueRange = 0.5f..2.2f
                    )
                    Text(
                        text = "Blue Gamma: ${"%.2f".format(blueGamma)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = blueGamma,
                        onValueChange = { blueGamma = it },
                        valueRange = 0.5f..2.2f
                    )
                }

                Text("Color Correction Mode", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    colorCorrectionOptions.forEach { mode ->
                        FilterChip(
                            selected = selectedColorCorrectionMode == mode,
                            onClick = { selectedColorCorrectionMode = mode },
                            label = { Text(colorCorrectionModeLabel(mode)) }
                        )
                    }
                }

                Text("Hot Pixel Mode", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    hotPixelOptions.forEach { mode ->
                        FilterChip(
                            selected = selectedHotPixelMode == mode,
                            onClick = { selectedHotPixelMode = mode },
                            label = { Text(hotPixelModeLabel(mode)) }
                        )
                    }
                }

                Text("Shading Mode", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    shadingOptions.forEach { mode ->
                        FilterChip(
                            selected = selectedShadingMode == mode,
                            onClick = { selectedShadingMode = mode },
                            label = { Text(shadingModeLabel(mode)) }
                        )
                    }
                }

                Text("Face Detect Mode", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    faceDetectOptions.forEach { mode ->
                        FilterChip(
                            selected = selectedFaceDetectMode == mode,
                            onClick = { selectedFaceDetectMode = mode },
                            label = { Text(faceDetectModeLabel(mode)) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Autoframing (API 34+)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = autoframingEnabled,
                        onCheckedChange = { autoframingEnabled = it },
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Low-Light Boost AE (API 35+)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = lowLightBoostEnabled,
                        onCheckedChange = { lowLightBoostEnabled = it },
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
                    )
                }

                Button(
                    onClick = {
                        if (cameraId != null && !isCapturing) {
                            isCapturing = true
                            runLiveIspCapture(
                                context = context,
                                cameraManager = cameraManager,
                                cameraId = cameraId,
                                handler = cameraHandler,
                                ispLab = ispLab,
                                config = activeConfig,
                                onComplete = { result ->
                                    liveCaptureResult = result
                                    isCapturing = false
                                }
                            )
                        }
                    },
                    enabled = cameraId != null && !isCapturing
                ) {
                    Text(
                        if (isCapturing) {
                            "Capturing ISP Telemetry..."
                        } else {
                            "Apply & Capture Live Telemetry"
                        }
                    )
                }

                CameraProResultBanner(
                    result = liveCaptureResult,
                    successSummary = { "ISP config applied and TotalCaptureResult telemetry extracted" },
                    onRequestPermission = onRequestCameraPermission
                )
            }
        }

        item {
            SectionCard(
                title = "Live ISP Telemetry Snapshot",
                subtitle = "Extracted from TotalCaptureResult via extractTelemetry()"
            ) {
                val snap = latestTelemetry
                if (snap == null) {
                    Text(
                        text = "No capture telemetry recorded yet. Tap 'Apply & Capture Live Telemetry' above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    KeyValueRow("Frame Number", snap.frameNumber.toString())
                    KeyValueRow("Sensor Timestamp (ns)", snap.sensorTimestampNs.toString())
                    KeyValueRow("Tonemap Mode", tonemapModeLabel(snap.tonemapMode))
                    KeyValueRow("Color Correction", colorCorrectionModeLabel(snap.colorCorrectionMode))
                    KeyValueRow("Hot Pixel Mode", hotPixelModeLabel(snap.hotPixelMode))
                    KeyValueRow("Shading Mode", shadingModeLabel(snap.shadingMode))
                    KeyValueRow("Face Detect Mode", faceDetectModeLabel(snap.faceDetectMode))
                    KeyValueRow("Detected Faces", snap.detectedFaceCount.toString())
                    KeyValueRow("Autoframing State", snap.autoframingState?.toString() ?: "N/A")
                    KeyValueRow("Low-Light Boost State", snap.lowLightBoostState?.toString() ?: "N/A")
                    KeyValueRow("Exposure Time (ns)", snap.exposureTimeNs?.toString() ?: "N/A")
                    KeyValueRow("ISO Sensitivity", snap.isoSensitivity?.toString() ?: "N/A")
                }
            }
        }
    }
}

/** Builds a 3-point tonemap gamma curve array from the given [gamma] exponent. */
private fun buildGammaCurve(gamma: Float): FloatArray {
    val mid = 0.5f.pow(1f / gamma.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
    return floatArrayOf(
        0.0f, 0.0f,
        0.5f, mid,
        1.0f, 1.0f
    )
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
    onComplete: (CameraProResult<Unit>) -> Unit
) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        != PackageManager.PERMISSION_GRANTED
    ) {
        onComplete(CameraProResult.PermissionDenied(Manifest.permission.CAMERA))
        return
    }

    val imageReader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2)
    imageReader.setOnImageAvailableListener({ reader ->
        reader.acquireLatestImage()?.close()
    }, handler)

    var openedDevice: CameraDevice? = null
    fun cleanup() {
        runCatching { openedDevice?.close() }
        runCatching { imageReader.close() }
    }

    try {
        cameraManager.openCamera(
            cameraId,
            object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    openedDevice = camera
                    val surface = imageReader.surface
                    val sessionStateCallback = object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            try {
                                val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                                builder.addTarget(surface)
                                val applyResult = ispLab.applyIspConfig(builder, config)
                                if (applyResult !is CameraProResult.Success) {
                                    cleanup()
                                    onComplete(applyResult)
                                    return
                                }
                                session.capture(
                                    builder.build(),
                                    object : CameraCaptureSession.CaptureCallback() {
                                        override fun onCaptureCompleted(
                                            session: CameraCaptureSession,
                                            request: CaptureRequest,
                                            result: TotalCaptureResult
                                        ) {
                                            ispLab.extractTelemetry(result)
                                            cleanup()
                                            onComplete(CameraProResult.Success(Unit))
                                        }

                                        override fun onCaptureFailed(
                                            session: CameraCaptureSession,
                                            request: CaptureRequest,
                                            failure: CaptureFailure
                                        ) {
                                            cleanup()
                                            onComplete(
                                                CameraProResult.Error(
                                                    "Capture failed (reason=${failure.reason})"
                                                )
                                            )
                                        }
                                    },
                                    handler
                                )
                            } catch (e: Exception) {
                                cleanup()
                                onComplete(CameraProResult.Error("Failed during ISP capture", e))
                            }
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            cleanup()
                            onComplete(CameraProResult.Error("CameraCaptureSession configuration failed"))
                        }
                    }

                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            val sessionConfig = SessionConfiguration(
                                SessionConfiguration.SESSION_REGULAR,
                                listOf(OutputConfiguration(surface)),
                                { runnable -> handler.post(runnable) },
                                sessionStateCallback
                            )
                            camera.createCaptureSession(sessionConfig)
                        } else {
                            @Suppress("DEPRECATION")
                            camera.createCaptureSession(listOf(surface), sessionStateCallback, handler)
                        }
                    } catch (e: Exception) {
                        cleanup()
                        onComplete(CameraProResult.Error("Failed to create capture session", e))
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    cleanup()
                    onComplete(CameraProResult.Error("Camera $cameraId disconnected"))
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    cleanup()
                    onComplete(CameraProResult.Error("Camera $cameraId error code: $error"))
                }
            },
            handler
        )
    } catch (e: SecurityException) {
        cleanup()
        onComplete(CameraProResult.PermissionDenied(Manifest.permission.CAMERA))
    } catch (e: Exception) {
        cleanup()
        onComplete(CameraProResult.Error("Failed to open camera $cameraId", e))
    }
}
