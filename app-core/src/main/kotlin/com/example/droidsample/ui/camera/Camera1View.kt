@file:Suppress("DEPRECATION")

package com.example.droidsample.ui.camera

import android.graphics.SurfaceTexture
import android.hardware.Camera
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.camera.*
import java.io.File

/**
 * Legacy Camera1 API viewfinder and capture UI with face detection, live histogram, and pro controls.
 */
@Composable
fun Camera1View(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val manager = remember { Camera1Manager(context) }
    val state by manager.state.collectAsState()
    val paramsInfo by manager.parametersInfo.collectAsState()
    val recordingState by manager.recordingState.collectAsState()

    var activeCameraId by remember { mutableIntStateOf(0) }
    var selectedFlash by remember { mutableStateOf(Camera.Parameters.FLASH_MODE_AUTO) }
    var zoomValue by remember { mutableFloatStateOf(1.0f) }
    var surfaceHolder by remember { mutableStateOf<SurfaceHolder?>(null) }
    var tapFocusOffset by remember { mutableStateOf<Offset?>(null) }
    var currentMode by remember { mutableStateOf(UnifiedCameraMode.PHOTO) }
    var showProDrawer by remember { mutableStateOf(false) }
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }
    var lastCapturedFile by remember { mutableStateOf<java.io.File?>(null) }

    // Pro settings state
    var selectedWb by remember { mutableStateOf("auto") }
    var selectedScene by remember { mutableStateOf("auto") }
    var selectedColorEffect by remember { mutableStateOf("NONE") }
    var exposureComp by remember { mutableIntStateOf(0) }
    var recordAudio by remember { mutableStateOf(true) }

    var detectedFaces by remember { mutableStateOf<List<UiFaceBox>>(emptyList()) }
    var liveHistogram by remember { mutableStateOf<FloatArray?>(null) }

    var showExifDialog by remember { mutableStateOf(false) }
    var inspectedExif by remember { mutableStateOf<ExifMetadata?>(null) }

    var aeLocked by remember { mutableStateOf(false) }
    var awbLocked by remember { mutableStateOf(false) }
    var shutterDisabled by remember { mutableStateOf(false) }
    var faceDetectActive by remember { mutableStateOf(true) }
    var useTexturePreview by remember { mutableStateOf(false) }
    val availableDevices: List<Camera1DeviceInfo> = remember { manager.getAvailableCameras() }
    val activeDeviceInfo: Camera1DeviceInfo? = availableDevices.firstOrNull { it.id == activeCameraId }
    val canDisableShutter = remember(activeCameraId) {
        Camera1LegacyFeaturesHelper.canDisableShutterSound(activeCameraId)
    }

    DisposableEffect(Unit) {
        manager.openCamera(activeCameraId)
        onDispose {
            manager.destroy()
        }
    }

    LaunchedEffect(state) {
        when (val s = state) {
            is Camera1State.Opened -> activeCameraId = s.cameraId
            is Camera1State.Previewing -> activeCameraId = s.cameraId
            else -> {}
        }
    }

    LaunchedEffect(activeCameraId, state is Camera1State.Previewing) {
        if (state is Camera1State.Previewing) {
            if (faceDetectActive) {
                manager.enableFaceDetection { faces ->
                    detectedFaces = faces.map { face ->
                        val left = ((face.rect.left + 1000) / 2000f * 1080f).toInt()
                        val top = ((face.rect.top + 1000) / 2000f * 1920f).toInt()
                        val right = ((face.rect.right + 1000) / 2000f * 1080f).toInt()
                        val bottom = ((face.rect.bottom + 1000) / 2000f * 1920f).toInt()
                        UiFaceBox(
                            id = face.id,
                            rect = android.graphics.Rect(left, top, right, bottom),
                            score = face.score,
                            leftEye = face.leftEye?.let { Offset((it.x + 1000) / 2000f * 1080f, (it.y + 1000) / 2000f * 1920f) },
                            rightEye = face.rightEye?.let { Offset((it.x + 1000) / 2000f * 1080f, (it.y + 1000) / 2000f * 1920f) },
                            mouth = face.mouth?.let { Offset((it.x + 1000) / 2000f * 1080f, (it.y + 1000) / 2000f * 1920f) }
                        )
                    }
                }
            }
            manager.setupLiveHistogram { hist ->
                liveHistogram = hist
            }
        }
    }

    LaunchedEffect(recordingState) {
        if (recordingState is VideoRecordingState.Finalized) {
            val uri = (recordingState as VideoRecordingState.Finalized).outputUri
            val path = uri.path
            val file = if (path != null) java.io.File(path) else null
            if (file != null && file.exists()) {
                val pubUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name)
                lastCapturedUri = pubUri ?: uri
            } else {
                lastCapturedUri = uri
            }
            Toast.makeText(context, "Camera1 Video Saved: $lastCapturedUri", Toast.LENGTH_SHORT).show()
        } else if (recordingState is VideoRecordingState.Error) {
            Toast.makeText(context, (recordingState as VideoRecordingState.Error).message, Toast.LENGTH_LONG).show()
        }
    }

    UnifiedCameraScaffold(
        engineTitle = "Camera1 (ID: $activeCameraId)",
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
        flashMode = selectedFlash,
        onCycleFlash = {
            selectedFlash = manager.cycleFlashMode()
            manager.setFlashMode(selectedFlash)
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
        zoomRatio = zoomValue,
        onZoomChange = { newZoom ->
            zoomValue = newZoom
            manager.setZoomRatio(newZoom)
        },
        tapFocusOffset = tapFocusOffset,
        onTapToFocus = { offset ->
            tapFocusOffset = offset
            // Normalize tap coordinates
            manager.tapToFocus(offset.x / 1080f, offset.y / 1920f) { success ->
                if (!success) tapFocusOffset = null
            }
        },
        detectedFaces = detectedFaces,
        histogramData = liveHistogram,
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
                            onFinalized = { uri ->
                                val pubUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name)
                                lastCapturedUri = pubUri ?: uri
                            },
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
                            Toast.makeText(context, "Captured: ${savedFile.name}", Toast.LENGTH_SHORT).show()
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
                iso = null,
                isoRange = null,
                onIsoChange = {},
                exposureTimeNs = null,
                exposureTimeRangeNs = null,
                onExposureTimeChange = {},
                exposureComp = exposureComp,
                exposureCompRange = paramsInfo.minExposureCompensation..paramsInfo.maxExposureCompensation,
                onExposureCompChange = {
                    exposureComp = it
                    manager.setExposureCompensation(it)
                },
                zoomRatio = zoomValue,
                maxZoomRatio = if (paramsInfo.maxZoom > 0) 8.0f else 1.0f,
                onZoomRatioChange = {
                    zoomValue = it
                    manager.setZoomRatio(it)
                },
                focusDistance = null,
                onFocusDistanceChange = {},
                selectedWbMode = selectedWb,
                supportedWbModes = paramsInfo.supportedWhiteBalance,
                onWbModeChange = {
                    selectedWb = it
                    manager.setWhiteBalance(it)
                },
                selectedSceneMode = selectedScene,
                supportedSceneModes = paramsInfo.supportedSceneModes,
                onSceneModeChange = {
                    selectedScene = it
                    manager.setSceneMode(it)
                },
                selectedColorEffect = selectedColorEffect,
                onColorEffectChange = { eff ->
                    selectedColorEffect = eff
                    val legacyEff = when (eff.uppercase()) {
                        "MONO" -> Camera.Parameters.EFFECT_MONO
                        "NEGATIVE" -> Camera.Parameters.EFFECT_NEGATIVE
                        "SEPIA" -> Camera.Parameters.EFFECT_SEPIA
                        "AQUA" -> Camera.Parameters.EFFECT_AQUA
                        "SOLARIZE" -> Camera.Parameters.EFFECT_SOLARIZE
                        "POSTERIZE" -> Camera.Parameters.EFFECT_POSTERIZE
                        else -> Camera.Parameters.EFFECT_NONE
                    }
                    manager.setColorEffect(legacyEff)
                },
                recordAudio = recordAudio,
                onRecordAudioChange = { recordAudio = it },
                onInspectExif = {
                    lastCapturedFile?.let { f ->
                        inspectedExif = CameraExifHelper.readExif(f)
                        showExifDialog = true
                    } ?: run {
                        Toast.makeText(context, "Capture a photo first to view EXIF", Toast.LENGTH_SHORT).show()
                    }
                },
                onClose = { showProDrawer = false }
            )
        },
        extraOverlayContent = {
            val stateLabel = when (val s = state) {
                is Camera1State.Uninitialized -> "Uninitialized"
                is Camera1State.Opened -> "Opened (${s.cameraId})"
                is Camera1State.Previewing -> "Previewing (${s.selectedPreviewSize.width}x${s.selectedPreviewSize.height})"
                is Camera1State.Capturing -> "Capturing"
                is Camera1State.Error -> "Error: ${s.message}"
            }
            val displayRot = remember(activeCameraId) { manager.calculateCameraDisplayOrientation(activeCameraId) }
            val picRot = remember(activeCameraId) { manager.calculatePictureOrientation(activeCameraId) }
            val currentInfo: Camera1ParametersInfo = paramsInfo

            Surface(
                modifier = Modifier
                    .padding(top = 64.dp, start = 12.dp, end = 12.dp)
                    .wrapContentSize(),
                color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "$stateLabel | Facing=${activeDeviceInfo?.facing ?: 0} | Disp=${displayRot}° Pic=${picRot}° | MaxZoom=${currentInfo.maxZoom}",
                        style = MaterialTheme.typography.labelSmall,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = aeLocked,
                            onClick = {
                                val next = !aeLocked
                                manager.getCameraInstance()?.let { cam ->
                                    if (Camera1LegacyFeaturesHelper.setAeLock(cam, next)) aeLocked = next
                                }
                            },
                            label = { Text("AE Lock") }
                        )
                        FilterChip(
                            selected = awbLocked,
                            onClick = {
                                val next = !awbLocked
                                manager.getCameraInstance()?.let { cam ->
                                    if (Camera1LegacyFeaturesHelper.setAwbLock(cam, next)) awbLocked = next
                                }
                            },
                            label = { Text("AWB Lock") }
                        )
                        FilterChip(
                            selected = faceDetectActive,
                            onClick = {
                                if (faceDetectActive) {
                                    manager.stopFaceDetection()
                                    manager.getCameraInstance()?.let { Camera1LegacyFeaturesHelper.stopLegacyFaceDetection(it) }
                                    detectedFaces = emptyList()
                                    faceDetectActive = false
                                } else {
                                    manager.enableFaceDetection { faces ->
                                        detectedFaces = faces.map { f ->
                                            UiFaceBox(id = f.id, rect = f.rect, score = f.score)
                                        }
                                    }
                                    faceDetectActive = true
                                }
                            },
                            label = { Text("Faces") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                manager.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO)
                                manager.triggerAutoFocus { ok ->
                                    Toast.makeText(context, "AF: $ok", Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text("AF") }
                        OutlinedButton(
                            onClick = { manager.cancelAutoFocus() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text("Cancel AF") }
                        OutlinedButton(
                            onClick = {
                                manager.getCameraInstance()?.let { cam ->
                                    Camera1LegacyFeaturesHelper.setAntiBanding(cam, Camera1LegacyFeaturesHelper.ANTIBANDING_AUTO)
                                    if (canDisableShutter) {
                                        val next = !shutterDisabled
                                        if (Camera1LegacyFeaturesHelper.disableShutterSound(cam, next)) {
                                            shutterDisabled = next
                                        }
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text(if (shutterDisabled) "Unmute" else "Mute") }
                        OutlinedButton(
                            onClick = {
                                manager.setZoom(0)
                                manager.takePicture(
                                    onShutter = {},
                                    onPictureTaken = { bytes ->
                                        Toast.makeText(context, "Camera1 takePicture: ${bytes.size}B", Toast.LENGTH_SHORT).show()
                                    },
                                    onError = { e ->
                                        Toast.makeText(context, "takePicture err: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text("Snap") }
                        FilterChip(
                            selected = useTexturePreview,
                            onClick = { useTexturePreview = !useTexturePreview },
                            label = { Text(if (useTexturePreview) "TextureView" else "SurfaceView") }
                        )
                    }
                }
            }
        },
        previewContent = {
            if (useTexturePreview) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                    manager.startPreviewWithTexture(st)
                                }

                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}

                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    manager.stopPreview()
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                            }
                        }
                    }
                )
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) {
                                    surfaceHolder = holder
                                    manager.startPreviewWithHolder(holder)
                                }

                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                    surfaceHolder = holder
                                }

                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    surfaceHolder = null
                                    manager.stopPreview()
                                }
                            })
                        }
                    }
                )
            }
        }
    )

    if (showExifDialog && inspectedExif != null) {
        ExifInspectorDialog(
            metadata = inspectedExif!!,
            onDismiss = { showExifDialog = false }
        )
    }
}
