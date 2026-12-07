package com.example.droidsample.ui.camera

import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.camera.Camera2CharacteristicsInfo
import com.example.droidsample.camera.Camera2ControlSettings
import com.example.droidsample.camera.Camera2Manager
import com.example.droidsample.camera.Camera2State
import com.example.droidsample.camera.Camera2TorchStrengthManager
import com.example.droidsample.camera.CameraExifHelper
import com.example.droidsample.camera.CameraIntentsHelper
import com.example.droidsample.camera.CameraMediaStoreHelper
import com.example.droidsample.camera.ExifMetadata
import com.example.droidsample.camera.VideoRecordingState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabTone
import java.io.File

private val CAMERA2_WB_MODES = mapOf(
    "AUTO" to CaptureRequest.CONTROL_AWB_MODE_AUTO,
    "DAYLIGHT" to CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
    "CLOUDY" to CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
    "INCANDESCENT" to CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT,
    "FLUORESCENT" to CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT,
    "SHADE" to CaptureRequest.CONTROL_AWB_MODE_SHADE,
)

private val CAMERA2_SCENE_MODES = mapOf(
    "AUTO" to CaptureRequest.CONTROL_SCENE_MODE_DISABLED,
    "NIGHT" to CaptureRequest.CONTROL_SCENE_MODE_NIGHT,
    "ACTION" to CaptureRequest.CONTROL_SCENE_MODE_ACTION,
    "PORTRAIT" to CaptureRequest.CONTROL_SCENE_MODE_PORTRAIT,
    "LANDSCAPE" to CaptureRequest.CONTROL_SCENE_MODE_LANDSCAPE,
    "SUNSET" to CaptureRequest.CONTROL_SCENE_MODE_SUNSET,
)

private val CAMERA2_EFFECT_MODES = mapOf(
    "NONE" to CaptureRequest.CONTROL_EFFECT_MODE_OFF,
    "MONO" to CaptureRequest.CONTROL_EFFECT_MODE_MONO,
    "NEGATIVE" to CaptureRequest.CONTROL_EFFECT_MODE_NEGATIVE,
    "SEPIA" to CaptureRequest.CONTROL_EFFECT_MODE_SEPIA,
    "AQUA" to CaptureRequest.CONTROL_EFFECT_MODE_AQUA,
    "SOLARIZE" to CaptureRequest.CONTROL_EFFECT_MODE_SOLARIZE,
    "POSTERIZE" to CaptureRequest.CONTROL_EFFECT_MODE_POSTERIZE,
)

/**
 * Camera2 API viewfinder and pro capture UI supporting manual controls, face detection,
 * ISP pipeline toggles, variable torch strength, and video recording.
 */
@Composable
fun Camera2View(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val droid = MaterialTheme.droidColors
    val manager = remember { Camera2Manager(context) }
    val cameraList by manager.cameraList.collectAsState()
    val state by manager.state.collectAsState()
    val rawSettings by manager.settings.collectAsState()
    val settings: Camera2ControlSettings = rawSettings
    val recordingState by manager.recordingState.collectAsState()
    val detectedFaces by manager.detectedFaces.collectAsState()

    var activeCameraId by remember { mutableStateOf("0") }
    var charsInfo by remember { mutableStateOf<Camera2CharacteristicsInfo?>(null) }
    var previewSurface by remember { mutableStateOf<Surface?>(null) }
    var currentMode by remember { mutableStateOf(UnifiedCameraMode.PHOTO) }
    var showProDrawer by remember { mutableStateOf(false) }
    var tapFocusOffset by remember { mutableStateOf<Offset?>(null) }
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }
    var lastCapturedFile by remember { mutableStateOf<File?>(null) }
    var recordAudio by remember { mutableStateOf(true) }
    var torchStrength by remember { mutableIntStateOf(1) }
    var showExifDialog by remember { mutableStateOf(false) }
    var inspectedExif by remember { mutableStateOf<ExifMetadata?>(null) }

    val activeChars = manager.getActiveCharacteristics()
    val maxTorch = activeChars?.let { Camera2TorchStrengthManager.getMaxTorchLevel(it) } ?: 1
    val torchStrengthSupported = activeChars?.let { Camera2TorchStrengthManager.isTorchStrengthSupported(it) } ?: false
    val defaultTorchLevel = activeChars?.let { Camera2TorchStrengthManager.getDefaultTorchLevel(it) } ?: 1
    val currentTorchLevel = remember(activeCameraId, torchStrength) {
        Camera2TorchStrengthManager.getTorchStrength(manager.getCameraManager(), activeCameraId)
    }
    var faceDetectionEnabled by remember { mutableStateOf(true) }
    val optimalVideoSize = remember(activeCameraId) { manager.getOptimalVideoSize(activeCameraId) }

    val uiFaceBoxes = remember(detectedFaces) {
        detectedFaces.map { f ->
            UiFaceBox(
                id = f.id,
                rect = f.bounds,
                score = f.score,
                leftEye = f.leftEye?.let { Offset(it.x.toFloat(), it.y.toFloat()) },
                rightEye = f.rightEye?.let { Offset(it.x.toFloat(), it.y.toFloat()) },
                mouth = f.mouth?.let { Offset(it.x.toFloat(), it.y.toFloat()) },
            )
        }
    }

    LaunchedEffect(cameraList) {
        if (cameraList.isNotEmpty() && activeCameraId !in cameraList) activeCameraId = cameraList.first()
    }
    LaunchedEffect(state) {
        when (val s = state) {
            is Camera2State.Configured -> { activeCameraId = s.cameraId; charsInfo = s.info }
            is Camera2State.Previewing -> activeCameraId = s.cameraId
            else -> {}
        }
    }
    LaunchedEffect(activeCameraId) {
        if (activeCameraId.isNotEmpty()) {
            charsInfo = manager.getCameraCharacteristicsInfo(activeCameraId)
            val currentStateId = when (val s = state) {
                is Camera2State.Opening -> s.cameraId
                is Camera2State.Configured -> s.cameraId
                is Camera2State.Previewing -> s.cameraId
                else -> null
            }
            if (currentStateId != activeCameraId) manager.openCamera(activeCameraId)
        }
    }
    DisposableEffect(Unit) { onDispose { manager.destroy() } }

    LaunchedEffect(recordingState) {
        if (recordingState is VideoRecordingState.Finalized) {
            val uri = (recordingState as VideoRecordingState.Finalized).outputUri
            val file = uri.path?.let(::File)
            lastCapturedUri = if (file != null && file.exists()) CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name) ?: uri else uri
            Toast.makeText(context, "Camera2 Video Saved: $lastCapturedUri", Toast.LENGTH_SHORT).show()
        } else if (recordingState is VideoRecordingState.Error) {
            Toast.makeText(context, (recordingState as VideoRecordingState.Error).message, Toast.LENGTH_LONG).show()
        }
    }

    UnifiedCameraScaffold(
        engineTitle = "Camera2 Pro (ID: $activeCameraId)",
        currentMode = currentMode,
        onModeChange = { newMode ->
            if (recordingState is VideoRecordingState.Recording) manager.stopVideoRecording()
            currentMode = newMode
            if (newMode == UnifiedCameraMode.PRO) showProDrawer = true
        },
        flashMode = when (settings.flashMode) {
            CaptureRequest.FLASH_MODE_TORCH -> "TORCH"
            CaptureRequest.FLASH_MODE_SINGLE -> "ON"
            else -> "OFF"
        },
        onCycleFlash = { manager.cycleFlashMode() },
        onFlipCamera = { manager.toggleCameraFacing() },
        recordingState = recordingState,
        onPauseResumeRecording = {
            if (recordingState is VideoRecordingState.Recording) manager.pauseVideoRecording()
            else if (recordingState is VideoRecordingState.Paused) manager.resumeVideoRecording()
        },
        zoomRatio = settings.zoomRatio,
        onZoomChange = { manager.setZoomRatio(it) },
        tapFocusOffset = tapFocusOffset,
        onTapToFocus = { offset -> tapFocusOffset = offset; manager.tapToFocus(offset.x / 1080f, offset.y / 1920f) },
        detectedFaces = uiFaceBoxes,
        lastCapturedUri = lastCapturedUri,
        onThumbnailClick = { lastCapturedUri?.let { Toast.makeText(context, "Last captured media: $it", Toast.LENGTH_SHORT).show() } },
        onShutterClick = {
            if (currentMode == UnifiedCameraMode.VIDEO) {
                if (recordingState is VideoRecordingState.Recording || recordingState is VideoRecordingState.Paused) {
                    manager.stopVideoRecording()
                } else {
                    val file = CameraIntentsHelper.createVideoFile(context)
                    manager.startVideoRecording(
                        outputFile = file,
                        recordAudio = recordAudio,
                        onStarted = { Toast.makeText(context, "Recording started...", Toast.LENGTH_SHORT).show() },
                        onFinalized = { lastCapturedUri = it },
                        onError = { Toast.makeText(context, "Video error: ${it.message}", Toast.LENGTH_LONG).show() },
                    )
                }
            } else {
                val file = CameraIntentsHelper.createImageFile(context)
                manager.capturePhotoToFile(
                    outputFile = file,
                    onSuccess = { savedFile ->
                        lastCapturedFile = savedFile
                        lastCapturedUri = CameraMediaStoreHelper.saveImageToPublicDcim(context, savedFile.readBytes(), savedFile.name) ?: Uri.fromFile(savedFile)
                        Toast.makeText(context, "Captured & Saved to DCIM: ${savedFile.name}", Toast.LENGTH_SHORT).show()
                    },
                    onError = { Toast.makeText(context, "Capture error: ${it.message}", Toast.LENGTH_SHORT).show() },
                )
            }
        },
        showProDrawer = showProDrawer,
        onToggleProDrawer = { showProDrawer = !showProDrawer },
        proDrawerContent = {
            UnifiedCameraProDrawer(
                iso = settings.iso,
                isoRange = charsInfo?.isoRange,
                onIsoChange = { newIso ->
                    manager.updateControls {
                        it.copy(aeMode = if (newIso == null) CaptureRequest.CONTROL_AE_MODE_ON else CaptureRequest.CONTROL_AE_MODE_OFF, iso = newIso)
                    }
                },
                exposureTimeNs = settings.exposureTimeNs,
                exposureTimeRangeNs = charsInfo?.exposureTimeRangeNs,
                onExposureTimeChange = { newExp ->
                    manager.updateControls {
                        it.copy(aeMode = if (newExp == null) CaptureRequest.CONTROL_AE_MODE_ON else CaptureRequest.CONTROL_AE_MODE_OFF, exposureTimeNs = newExp)
                    }
                },
                exposureComp = settings.exposureCompensation,
                exposureCompRange = -4..4,
                onExposureCompChange = { ev -> manager.updateControls { it.copy(exposureCompensation = ev) } },
                zoomRatio = settings.zoomRatio,
                maxZoomRatio = charsInfo?.maxZoomRatio ?: 8.0f,
                onZoomRatioChange = { manager.setZoomRatio(it) },
                focusDistance = settings.focusDistanceDiopters,
                onFocusDistanceChange = { d ->
                    manager.updateControls {
                        it.copy(
                            afMode = if (d == null) CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE else CaptureRequest.CONTROL_AF_MODE_OFF,
                            focusDistanceDiopters = d,
                        )
                    }
                },
                selectedWbMode = CAMERA2_WB_MODES.entries.firstOrNull { it.value == settings.awbMode }?.key ?: "AUTO",
                supportedWbModes = CAMERA2_WB_MODES.keys.toList(),
                onWbModeChange = { manager.setAwbMode(CAMERA2_WB_MODES[it] ?: CaptureRequest.CONTROL_AWB_MODE_AUTO) },
                selectedSceneMode = CAMERA2_SCENE_MODES.entries.firstOrNull { it.value == settings.sceneMode }?.key ?: "AUTO",
                supportedSceneModes = CAMERA2_SCENE_MODES.keys.toList(),
                onSceneModeChange = { manager.setSceneMode(CAMERA2_SCENE_MODES[it] ?: CaptureRequest.CONTROL_SCENE_MODE_DISABLED) },
                selectedColorEffect = CAMERA2_EFFECT_MODES.entries.firstOrNull { it.value == settings.colorEffect }?.key ?: "NONE",
                onColorEffectChange = { manager.setColorEffect(CAMERA2_EFFECT_MODES[it] ?: CaptureRequest.CONTROL_EFFECT_MODE_OFF) },
                isEisStabilizationEnabled = settings.isEisStabilizationEnabled,
                onToggleEisStabilization = { manager.setStabilization(it) },
                torchStrength = torchStrength,
                maxTorchStrength = maxTorch,
                onTorchStrengthChange = { level ->
                    torchStrength = level
                    Camera2TorchStrengthManager.setTorchStrength(manager.getCameraManager(), activeCameraId, level)
                },
                isRawCaptureEnabled = settings.isRawCaptureEnabled,
                onToggleRawCapture = { manager.setRawCaptureEnabled(it) },
                recordAudio = recordAudio,
                onRecordAudioChange = { recordAudio = it },
                onInspectExif = {
                    lastCapturedFile?.let { f -> inspectedExif = CameraExifHelper.readExif(f); showExifDialog = true }
                        ?: Toast.makeText(context, "Take a photo first to inspect EXIF", Toast.LENGTH_SHORT).show()
                },
                onClose = { showProDrawer = false },
            )
        },
        extraOverlayContent = {
            val topChips = listOf(
                Triple("Faces", faceDetectionEnabled) {
                    faceDetectionEnabled = !faceDetectionEnabled
                    manager.setFaceDetectionEnabled(faceDetectionEnabled)
                },
                Triple("PrevStab", settings.isPreviewStabilizationEnabled) {
                    manager.updateControls { it.copy(isPreviewStabilizationEnabled = !it.isPreviewStabilizationEnabled) }
                },
                Triple("Edge", settings.edgeMode == CameraMetadata.EDGE_MODE_HIGH_QUALITY) {
                    val next = if (settings.edgeMode == CameraMetadata.EDGE_MODE_HIGH_QUALITY) CameraMetadata.EDGE_MODE_FAST else CameraMetadata.EDGE_MODE_HIGH_QUALITY
                    manager.updateControls { it.copy(edgeMode = next) }
                },
                Triple("Distort", settings.distortionCorrectionMode == CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY) {
                    val next = if (settings.distortionCorrectionMode == CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY) CameraMetadata.DISTORTION_CORRECTION_MODE_OFF else CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY
                    manager.updateControls { it.copy(distortionCorrectionMode = next) }
                },
            )
            Column(Modifier.padding(top = 64.dp, start = DroidSpacing.md, end = DroidSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(color = droid.overlaySurface, shape = RoundedCornerShape(DroidSpacing.tileCorner)) {
                    Column(Modifier.padding(DroidSpacing.sm), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                        Text(
                            text = "Cam $activeCameraId | Torch: $currentTorchLevel/$maxTorch (def=$defaultTorchLevel, ctrl=$torchStrengthSupported) | Vid=${optimalVideoSize?.let { "${it.width}x${it.height}" } ?: "N/A"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = droid.onOverlaySurface,
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.xs)) {
                            topChips.forEach { (label, selected, onClick) -> FilterChip(selected, onClick, label = { Text(label) }) }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.xs)) {
                            FilterChip(
                                selected = settings.antibandingMode == CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO,
                                onClick = {
                                    manager.updateControls {
                                        it.copy(antibandingMode = if (it.antibandingMode == CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO) CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_OFF else CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO)
                                    }
                                },
                                label = { Text("AntiBand") },
                            )
                            OutlinedButton({ manager.refreshCameraList(); manager.setFlashMode(CaptureRequest.FLASH_MODE_OFF) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("Refresh", color = droid.onOverlaySurface)
                            }
                            OutlinedButton({ manager.takePicture() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("Quick Snap", color = droid.onOverlaySurface)
                            }
                        }
                    }
                }
                if (state is Camera2State.Error) LabBanner((state as Camera2State.Error).message, title = "Camera Error", tone = LabTone.ERROR)
                charsInfo?.let { ci ->
                    LabCollapsibleSection("Camera2 Characteristics (${ci.cameraId})", initialExpanded = false) {
                        LabBooleanRow("Flash Available", ci.isFlashAvailable, trueLabel = "Yes", falseLabel = "No")
                        LabKeyValueList(
                            "Hardware / Facing" to "${ci.hardwareLevel} / ${ci.lensFacing}",
                            "Active Array / Focus Cal" to "${ci.activeArraySize?.toShortString() ?: "N/A"} / ${ci.focusDistanceCalibration ?: "N/A"}",
                            "Min Zoom / Scene Modes" to "${ci.minZoomRatio}x / ${ci.supportedSceneModes.joinToString()}",
                            "AF / AE / AWB Modes" to "${ci.supportedAfModes.size} / ${ci.supportedAeModes.size} / ${ci.supportedAwbModes.size}",
                            "JPEG / YUV Sizes" to "${ci.supportedJpegSizes.size} / ${ci.supportedYuvSizes.size}",
                            monospace = true,
                        )
                    }
                }
            }
        },
        previewContent = {
            AndroidView(
                modifier = modifier.fillMaxSize(),
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            private fun optimalPreviewSize() = charsInfo?.supportedPreviewSizes?.firstOrNull { it.width in 1280..1920 }
                                ?: manager.getOptimalPreviewSize(activeCameraId)
                                ?: Size(1920, 1080)

                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                val size = optimalPreviewSize()
                                st.setDefaultBufferSize(size.width, size.height)
                                configureTransform(this@apply, width, height, size, charsInfo?.sensorOrientation ?: 90, manager.getDisplayRotation())
                                val surface = Surface(st)
                                previewSurface = surface
                                manager.startPreview(surface, size.width, size.height)
                            }

                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                                configureTransform(this@apply, width, height, optimalPreviewSize(), charsInfo?.sensorOrientation ?: 90, manager.getDisplayRotation())
                            }

                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                previewSurface?.release()
                                previewSurface = null
                                manager.closeCamera()
                                return true
                            }

                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                        }
                    }
                },
            )
        },
    )

    if (showExifDialog && inspectedExif != null) ExifInspectorDialog(inspectedExif!!) { showExifDialog = false }
}

/**
 * Configures the [TextureView] transformation matrix to match the preview size and display rotation.
 */
private fun configureTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    previewSize: Size,
    sensorOrientation: Int,
    displayRotation: Int,
) {
    if (viewWidth == 0 || viewHeight == 0) return
    val matrix = Matrix()
    val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
    val bufferRect = RectF(0f, 0f, previewSize.height.toFloat(), previewSize.width.toFloat())
    val centerX = viewRect.centerX()
    val centerY = viewRect.centerY()
    if (displayRotation == Surface.ROTATION_90 || displayRotation == Surface.ROTATION_270) {
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = maxOf(viewHeight.toFloat() / previewSize.height, viewWidth.toFloat() / previewSize.width)
        matrix.postScale(scale, scale, centerX, centerY)
        matrix.postRotate((90 * (displayRotation - 2)).toFloat(), centerX, centerY)
    } else if (displayRotation == Surface.ROTATION_180) {
        matrix.postRotate(180f, centerX, centerY)
    }
    textureView.setTransform(matrix)
}
