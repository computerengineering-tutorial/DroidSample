package com.example.droidsample.ui.camera

import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.camera.*
import java.io.File

/**
 * Camera2 API viewfinder and pro capture UI supporting manual controls, face detection, and video recording.
 */
@Composable
fun Camera2View(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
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
                mouth = f.mouth?.let { Offset(it.x.toFloat(), it.y.toFloat()) }
            )
        }
    }

    LaunchedEffect(cameraList) {
        if (cameraList.isNotEmpty() && activeCameraId !in cameraList) {
            activeCameraId = cameraList.first()
        }
    }

    LaunchedEffect(state) {
        when (val s = state) {
            is Camera2State.Configured -> {
                activeCameraId = s.cameraId
                charsInfo = s.info
            }
            is Camera2State.Previewing -> {
                activeCameraId = s.cameraId
            }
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
            if (currentStateId != activeCameraId) {
                manager.openCamera(activeCameraId)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            manager.destroy()
        }
    }

    LaunchedEffect(recordingState) {
        if (recordingState is VideoRecordingState.Finalized) {
            val uri = (recordingState as VideoRecordingState.Finalized).outputUri
            val localPath = uri.path
            val file = if (localPath != null) File(localPath) else null
            if (file != null && file.exists()) {
                val pubUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name)
                lastCapturedUri = pubUri ?: uri
            } else {
                lastCapturedUri = uri
            }
            Toast.makeText(context, "Camera2 Video Saved: $lastCapturedUri", Toast.LENGTH_SHORT).show()
        } else if (recordingState is VideoRecordingState.Error) {
            Toast.makeText(context, (recordingState as VideoRecordingState.Error).message, Toast.LENGTH_LONG).show()
        }
    }

    UnifiedCameraScaffold(
        engineTitle = "Camera2 Pro (ID: $activeCameraId)",
        currentMode = currentMode,
        onModeChange = { newMode ->
            if (recordingState is VideoRecordingState.Recording) {
                manager.stopVideoRecording()
            }
            currentMode = newMode
            if (newMode == UnifiedCameraMode.PRO) {
                showProDrawer = true
            }
        },
        flashMode = when (settings.flashMode) {
            CaptureRequest.FLASH_MODE_TORCH -> "TORCH"
            CaptureRequest.FLASH_MODE_SINGLE -> "ON"
            else -> "OFF"
        },
        onCycleFlash = {
            manager.cycleFlashMode()
        },
        onFlipCamera = {
            manager.toggleCameraFacing()
        },
        recordingState = recordingState,
        onPauseResumeRecording = {
            if (recordingState is VideoRecordingState.Recording) {
                manager.pauseVideoRecording()
            } else if (recordingState is VideoRecordingState.Paused) {
                manager.resumeVideoRecording()
            }
        },
        zoomRatio = settings.zoomRatio,
        onZoomChange = { newZoom ->
            manager.setZoomRatio(newZoom)
        },
        tapFocusOffset = tapFocusOffset,
        onTapToFocus = { offset ->
            tapFocusOffset = offset
            // Normalize tap coordinates
            manager.tapToFocus(offset.x / 1080f, offset.y / 1920f)
        },
        detectedFaces = uiFaceBoxes,
        lastCapturedUri = lastCapturedUri,
        onThumbnailClick = {
            lastCapturedUri?.let { uri ->
                Toast.makeText(context, "Last captured media: $uri", Toast.LENGTH_SHORT).show()
            }
        },
        onShutterClick = {
            when (currentMode) {
                UnifiedCameraMode.VIDEO -> {
                    if (recordingState is VideoRecordingState.Recording || recordingState is VideoRecordingState.Paused) {
                        manager.stopVideoRecording()
                    } else {
                        val file = CameraIntentsHelper.createVideoFile(context)
                        manager.startVideoRecording(
                            outputFile = file,
                            recordAudio = recordAudio,
                            onStarted = { Toast.makeText(context, "Recording started...", Toast.LENGTH_SHORT).show() },
                            onFinalized = { uri -> lastCapturedUri = uri },
                            onError = { Toast.makeText(context, "Video error: ${it.message}", Toast.LENGTH_LONG).show() }
                        )
                    }
                }
                else -> {
                    val file = CameraIntentsHelper.createImageFile(context)
                    manager.capturePhotoToFile(
                        outputFile = file,
                        onSuccess = { savedFile ->
                            lastCapturedFile = savedFile
                            val pubUri = CameraMediaStoreHelper.saveImageToPublicDcim(context, savedFile.readBytes(), savedFile.name)
                            lastCapturedUri = pubUri ?: Uri.fromFile(savedFile)
                            Toast.makeText(context, "Captured & Saved to DCIM: ${savedFile.name}", Toast.LENGTH_SHORT).show()
                        },
                        onError = { Toast.makeText(context, "Capture error: ${it.message}", Toast.LENGTH_SHORT).show() }
                    )
                }
            }
        },
        showProDrawer = showProDrawer,
        onToggleProDrawer = { showProDrawer = !showProDrawer },
        proDrawerContent = {
            UnifiedCameraProDrawer(
                iso = settings.iso,
                isoRange = charsInfo?.isoRange,
                onIsoChange = { newIso ->
                    if (newIso == null) {
                        manager.updateControls { it.copy(aeMode = CaptureRequest.CONTROL_AE_MODE_ON, iso = null) }
                    } else {
                        manager.updateControls { it.copy(aeMode = CaptureRequest.CONTROL_AE_MODE_OFF, iso = newIso) }
                    }
                },
                exposureTimeNs = settings.exposureTimeNs,
                exposureTimeRangeNs = charsInfo?.exposureTimeRangeNs,
                onExposureTimeChange = { newExp ->
                    if (newExp == null) {
                        manager.updateControls { it.copy(aeMode = CaptureRequest.CONTROL_AE_MODE_ON, exposureTimeNs = null) }
                    } else {
                        manager.updateControls { it.copy(aeMode = CaptureRequest.CONTROL_AE_MODE_OFF, exposureTimeNs = newExp) }
                    }
                },
                exposureComp = settings.exposureCompensation,
                exposureCompRange = -4..4,
                onExposureCompChange = { newEv ->
                    manager.updateControls { it.copy(exposureCompensation = newEv) }
                },
                zoomRatio = settings.zoomRatio,
                maxZoomRatio = charsInfo?.maxZoomRatio ?: 8.0f,
                onZoomRatioChange = { newZoom ->
                    manager.setZoomRatio(newZoom)
                },
                focusDistance = settings.focusDistanceDiopters,
                onFocusDistanceChange = { newDiopters ->
                    if (newDiopters == null) {
                        manager.updateControls {
                            it.copy(
                                afMode = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                                focusDistanceDiopters = null
                            )
                        }
                    } else {
                        manager.updateControls {
                            it.copy(
                                afMode = CaptureRequest.CONTROL_AF_MODE_OFF,
                                focusDistanceDiopters = newDiopters
                            )
                        }
                    }
                },
                selectedWbMode = when (settings.awbMode) {
                    CaptureRequest.CONTROL_AWB_MODE_AUTO -> "AUTO"
                    CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT -> "DAYLIGHT"
                    CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "CLOUDY"
                    CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT -> "INCANDESCENT"
                    CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT -> "FLUORESCENT"
                    CaptureRequest.CONTROL_AWB_MODE_SHADE -> "SHADE"
                    else -> "AUTO"
                },
                supportedWbModes = listOf("AUTO", "DAYLIGHT", "CLOUDY", "INCANDESCENT", "FLUORESCENT", "SHADE"),
                onWbModeChange = { modeStr ->
                    val awb = when (modeStr) {
                        "DAYLIGHT" -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
                        "CLOUDY" -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                        "INCANDESCENT" -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
                        "FLUORESCENT" -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
                        "SHADE" -> CaptureRequest.CONTROL_AWB_MODE_SHADE
                        else -> CaptureRequest.CONTROL_AWB_MODE_AUTO
                    }
                    manager.setAwbMode(awb)
                },
                selectedSceneMode = when (settings.sceneMode) {
                    CaptureRequest.CONTROL_SCENE_MODE_NIGHT -> "NIGHT"
                    CaptureRequest.CONTROL_SCENE_MODE_ACTION -> "ACTION"
                    CaptureRequest.CONTROL_SCENE_MODE_PORTRAIT -> "PORTRAIT"
                    CaptureRequest.CONTROL_SCENE_MODE_LANDSCAPE -> "LANDSCAPE"
                    CaptureRequest.CONTROL_SCENE_MODE_SUNSET -> "SUNSET"
                    else -> "AUTO"
                },
                supportedSceneModes = listOf("AUTO", "NIGHT", "ACTION", "PORTRAIT", "LANDSCAPE", "SUNSET"),
                onSceneModeChange = { sceneStr ->
                    val scene = when (sceneStr) {
                        "NIGHT" -> CaptureRequest.CONTROL_SCENE_MODE_NIGHT
                        "ACTION" -> CaptureRequest.CONTROL_SCENE_MODE_ACTION
                        "PORTRAIT" -> CaptureRequest.CONTROL_SCENE_MODE_PORTRAIT
                        "LANDSCAPE" -> CaptureRequest.CONTROL_SCENE_MODE_LANDSCAPE
                        "SUNSET" -> CaptureRequest.CONTROL_SCENE_MODE_SUNSET
                        else -> CaptureRequest.CONTROL_SCENE_MODE_DISABLED
                    }
                    manager.setSceneMode(scene)
                },
                selectedColorEffect = when (settings.colorEffect) {
                    CaptureRequest.CONTROL_EFFECT_MODE_MONO -> "MONO"
                    CaptureRequest.CONTROL_EFFECT_MODE_NEGATIVE -> "NEGATIVE"
                    CaptureRequest.CONTROL_EFFECT_MODE_SEPIA -> "SEPIA"
                    CaptureRequest.CONTROL_EFFECT_MODE_AQUA -> "AQUA"
                    CaptureRequest.CONTROL_EFFECT_MODE_SOLARIZE -> "SOLARIZE"
                    CaptureRequest.CONTROL_EFFECT_MODE_POSTERIZE -> "POSTERIZE"
                    else -> "NONE"
                },
                onColorEffectChange = { effStr ->
                    val eff = when (effStr) {
                        "MONO" -> CaptureRequest.CONTROL_EFFECT_MODE_MONO
                        "NEGATIVE" -> CaptureRequest.CONTROL_EFFECT_MODE_NEGATIVE
                        "SEPIA" -> CaptureRequest.CONTROL_EFFECT_MODE_SEPIA
                        "AQUA" -> CaptureRequest.CONTROL_EFFECT_MODE_AQUA
                        "SOLARIZE" -> CaptureRequest.CONTROL_EFFECT_MODE_SOLARIZE
                        "POSTERIZE" -> CaptureRequest.CONTROL_EFFECT_MODE_POSTERIZE
                        else -> CaptureRequest.CONTROL_EFFECT_MODE_OFF
                    }
                    manager.setColorEffect(eff)
                },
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
                    lastCapturedFile?.let { f ->
                        inspectedExif = CameraExifHelper.readExif(f)
                        showExifDialog = true
                    } ?: run {
                        Toast.makeText(context, "Take a photo first to inspect EXIF", Toast.LENGTH_SHORT).show()
                    }
                },
                onClose = { showProDrawer = false }
            )
        },
        extraOverlayContent = {
            Column(
                modifier = Modifier.padding(top = 64.dp, start = 12.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Cam $activeCameraId | Torch: $currentTorchLevel/$maxTorch (def=$defaultTorchLevel, ctrl=$torchStrengthSupported) | Vid=${optimalVideoSize?.let { "${it.width}x${it.height}" } ?: "N/A"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = faceDetectionEnabled,
                                onClick = {
                                    faceDetectionEnabled = !faceDetectionEnabled
                                    manager.setFaceDetectionEnabled(faceDetectionEnabled)
                                },
                                label = { Text("Faces") }
                            )
                            FilterChip(
                                selected = settings.isPreviewStabilizationEnabled,
                                onClick = {
                                    manager.updateControls {
                                        it.copy(isPreviewStabilizationEnabled = !it.isPreviewStabilizationEnabled)
                                    }
                                },
                                label = { Text("PrevStab") }
                            )
                            FilterChip(
                                selected = settings.edgeMode == android.hardware.camera2.CameraMetadata.EDGE_MODE_HIGH_QUALITY,
                                onClick = {
                                    val next = if (settings.edgeMode == android.hardware.camera2.CameraMetadata.EDGE_MODE_HIGH_QUALITY) {
                                        android.hardware.camera2.CameraMetadata.EDGE_MODE_FAST
                                    } else {
                                        android.hardware.camera2.CameraMetadata.EDGE_MODE_HIGH_QUALITY
                                    }
                                    manager.updateControls { it.copy(edgeMode = next) }
                                },
                                label = { Text("Edge") }
                            )
                            FilterChip(
                                selected = settings.distortionCorrectionMode == android.hardware.camera2.CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY,
                                onClick = {
                                    val next = if (settings.distortionCorrectionMode == android.hardware.camera2.CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY) {
                                        android.hardware.camera2.CameraMetadata.DISTORTION_CORRECTION_MODE_OFF
                                    } else {
                                        android.hardware.camera2.CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY
                                    }
                                    manager.updateControls { it.copy(distortionCorrectionMode = next) }
                                },
                                label = { Text("Distort") }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = settings.antibandingMode == CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO,
                                onClick = {
                                    manager.updateControls {
                                        it.copy(
                                            antibandingMode = if (it.antibandingMode == CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO) {
                                                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_OFF
                                            } else {
                                                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
                                            }
                                        )
                                    }
                                },
                                label = { Text("AntiBand") }
                            )
                            OutlinedButton(
                                onClick = {
                                    manager.refreshCameraList()
                                    manager.setFlashMode(CaptureRequest.FLASH_MODE_OFF)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("Refresh") }
                            OutlinedButton(
                                onClick = { manager.takePicture() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("Quick Snap") }
                        }
                    }
                }

                if (state is Camera2State.Error) {
                    Surface(
                        modifier = Modifier.wrapContentSize(),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text("Camera Error", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text((state as Camera2State.Error).message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
        },
        previewContent = {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                val optimalSize = charsInfo?.supportedPreviewSizes?.firstOrNull { it.width in 1280..1920 }
                                    ?: manager.getOptimalPreviewSize(activeCameraId)
                                    ?: Size(1920, 1080)
                                st.setDefaultBufferSize(optimalSize.width, optimalSize.height)
                                configureTransform(this@apply, width, height, optimalSize, charsInfo?.sensorOrientation ?: 90, manager.getDisplayRotation())
                                val surface = Surface(st)
                                previewSurface = surface
                                manager.startPreview(surface, optimalSize.width, optimalSize.height)
                            }

                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                                val optimalSize = charsInfo?.supportedPreviewSizes?.firstOrNull { it.width in 1280..1920 }
                                    ?: manager.getOptimalPreviewSize(activeCameraId)
                                    ?: Size(1920, 1080)
                                configureTransform(this@apply, width, height, optimalSize, charsInfo?.sensorOrientation ?: 90, manager.getDisplayRotation())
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
                }
            )
        }
    )

    if (showExifDialog && inspectedExif != null) {
        ExifInspectorDialog(
            metadata = inspectedExif!!,
            onDismiss = { showExifDialog = false }
        )
    }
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
    displayRotation: Int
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
        val scale = maxOf(
            viewHeight.toFloat() / previewSize.height,
            viewWidth.toFloat() / previewSize.width
        )
        matrix.postScale(scale, scale, centerX, centerY)
        matrix.postRotate((90 * (displayRotation - 2)).toFloat(), centerX, centerY)
    } else if (displayRotation == Surface.ROTATION_180) {
        matrix.postRotate(180f, centerX, centerY)
    }
    textureView.setTransform(matrix)
}
