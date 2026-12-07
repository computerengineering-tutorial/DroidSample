@file:Suppress("DEPRECATION")

package com.example.droidsample.ui.camera

import android.graphics.SurfaceTexture
import android.hardware.Camera
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.camera.Camera1DeviceInfo
import com.example.droidsample.camera.Camera1LegacyFeaturesHelper
import com.example.droidsample.camera.Camera1Manager
import com.example.droidsample.camera.Camera1ParametersInfo
import com.example.droidsample.camera.Camera1State
import com.example.droidsample.camera.CameraExifHelper
import com.example.droidsample.camera.CameraIntentsHelper
import com.example.droidsample.camera.CameraMediaStoreHelper
import com.example.droidsample.camera.ExifMetadata
import com.example.droidsample.camera.VideoRecordingState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import java.io.File

private val CAMERA1_EFFECT_MODES = mapOf(
    "MONO" to Camera.Parameters.EFFECT_MONO,
    "NEGATIVE" to Camera.Parameters.EFFECT_NEGATIVE,
    "SEPIA" to Camera.Parameters.EFFECT_SEPIA,
    "AQUA" to Camera.Parameters.EFFECT_AQUA,
    "SOLARIZE" to Camera.Parameters.EFFECT_SOLARIZE,
    "POSTERIZE" to Camera.Parameters.EFFECT_POSTERIZE,
)

/**
 * Legacy Camera1 API viewfinder and capture UI with face detection, live histogram,
 * AE/AWB locks, SurfaceView/TextureView switching, and pro controls.
 */
@Composable
fun Camera1View(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val droid = MaterialTheme.droidColors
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
    var lastCapturedFile by remember { mutableStateOf<File?>(null) }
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
    val canDisableShutter = remember(activeCameraId) { Camera1LegacyFeaturesHelper.canDisableShutterSound(activeCameraId) }

    DisposableEffect(Unit) {
        manager.openCamera(activeCameraId)
        onDispose { manager.destroy() }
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
                    detectedFaces = faces.map { f ->
                        fun mapX(v: Int) = (v + 1000) / 2000f * 1080f
                        fun mapY(v: Int) = (v + 1000) / 2000f * 1920f
                        UiFaceBox(
                            id = f.id,
                            rect = android.graphics.Rect(mapX(f.rect.left).toInt(), mapY(f.rect.top).toInt(), mapX(f.rect.right).toInt(), mapY(f.rect.bottom).toInt()),
                            score = f.score,
                            leftEye = f.leftEye?.let { Offset(mapX(it.x), mapY(it.y)) },
                            rightEye = f.rightEye?.let { Offset(mapX(it.x), mapY(it.y)) },
                            mouth = f.mouth?.let { Offset(mapX(it.x), mapY(it.y)) },
                        )
                    }
                }
            }
            manager.setupLiveHistogram { liveHistogram = it }
        }
    }

    LaunchedEffect(recordingState) {
        if (recordingState is VideoRecordingState.Finalized) {
            val uri = (recordingState as VideoRecordingState.Finalized).outputUri
            val file = uri.path?.let(::File)
            lastCapturedUri = if (file != null && file.exists()) CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name) ?: uri else uri
            Toast.makeText(context, "Camera1 Video Saved: $lastCapturedUri", Toast.LENGTH_SHORT).show()
        } else if (recordingState is VideoRecordingState.Error) {
            Toast.makeText(context, (recordingState as VideoRecordingState.Error).message, Toast.LENGTH_LONG).show()
        }
    }

    UnifiedCameraScaffold(
        engineTitle = "Camera1 (ID: $activeCameraId)",
        currentMode = currentMode,
        onModeChange = { newMode ->
            if (recordingState is VideoRecordingState.Recording) manager.stopVideoRecording()
            currentMode = newMode
            if (newMode == UnifiedCameraMode.PRO) showProDrawer = true
        },
        flashMode = selectedFlash,
        onCycleFlash = {
            selectedFlash = manager.cycleFlashMode()
            manager.setFlashMode(selectedFlash)
        },
        onFlipCamera = { manager.toggleCameraFacing() },
        recordingState = recordingState,
        onPauseResumeRecording = {
            if (recordingState is VideoRecordingState.Recording) manager.pauseVideoRecording()
            else if (recordingState is VideoRecordingState.Paused) manager.resumeVideoRecording()
        },
        zoomRatio = zoomValue,
        onZoomChange = { zoomValue = it; manager.setZoomRatio(it) },
        tapFocusOffset = tapFocusOffset,
        onTapToFocus = { offset ->
            tapFocusOffset = offset
            manager.tapToFocus(offset.x / 1080f, offset.y / 1920f) { ok -> if (!ok) tapFocusOffset = null }
        },
        detectedFaces = detectedFaces,
        histogramData = liveHistogram,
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
                        onFinalized = { uri -> lastCapturedUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name) ?: uri },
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
                        Toast.makeText(context, "Captured: ${savedFile.name}", Toast.LENGTH_SHORT).show()
                    },
                    onError = { Toast.makeText(context, "Capture error: ${it.message}", Toast.LENGTH_SHORT).show() },
                )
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
                onExposureCompChange = { exposureComp = it; manager.setExposureCompensation(it) },
                zoomRatio = zoomValue,
                maxZoomRatio = if (paramsInfo.maxZoom > 0) 8.0f else 1.0f,
                onZoomRatioChange = { zoomValue = it; manager.setZoomRatio(it) },
                focusDistance = null,
                onFocusDistanceChange = {},
                selectedWbMode = selectedWb,
                supportedWbModes = paramsInfo.supportedWhiteBalance,
                onWbModeChange = { selectedWb = it; manager.setWhiteBalance(it) },
                selectedSceneMode = selectedScene,
                supportedSceneModes = paramsInfo.supportedSceneModes,
                onSceneModeChange = { selectedScene = it; manager.setSceneMode(it) },
                selectedColorEffect = selectedColorEffect,
                onColorEffectChange = { eff ->
                    selectedColorEffect = eff
                    manager.setColorEffect(CAMERA1_EFFECT_MODES[eff.uppercase()] ?: Camera.Parameters.EFFECT_NONE)
                },
                recordAudio = recordAudio,
                onRecordAudioChange = { recordAudio = it },
                onInspectExif = {
                    lastCapturedFile?.let { f -> inspectedExif = CameraExifHelper.readExif(f); showExifDialog = true }
                        ?: Toast.makeText(context, "Capture a photo first to view EXIF", Toast.LENGTH_SHORT).show()
                },
                onClose = { showProDrawer = false },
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
            val lockChips = listOf(
                Triple("AE Lock", aeLocked) {
                    val next = !aeLocked
                    manager.getCameraInstance()?.let { cam -> if (Camera1LegacyFeaturesHelper.setAeLock(cam, next)) aeLocked = next }
                    Unit
                },
                Triple("AWB Lock", awbLocked) {
                    val next = !awbLocked
                    manager.getCameraInstance()?.let { cam -> if (Camera1LegacyFeaturesHelper.setAwbLock(cam, next)) awbLocked = next }
                    Unit
                },
                Triple("Faces", faceDetectActive) {
                    if (faceDetectActive) {
                        manager.stopFaceDetection()
                        manager.getCameraInstance()?.let { Camera1LegacyFeaturesHelper.stopLegacyFaceDetection(it) }
                        detectedFaces = emptyList()
                        faceDetectActive = false
                    } else {
                        manager.enableFaceDetection { faces -> detectedFaces = faces.map { f -> UiFaceBox(f.id, f.rect, f.score) } }
                        faceDetectActive = true
                    }
                },
            )
            val quickButtons = listOf(
                "AF" to {
                    manager.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO)
                    manager.triggerAutoFocus { ok -> Toast.makeText(context, "AF: $ok", Toast.LENGTH_SHORT).show() }
                },
                "Cancel AF" to { manager.cancelAutoFocus() },
                (if (shutterDisabled) "Unmute" else "Mute") to {
                    manager.getCameraInstance()?.let { cam ->
                        Camera1LegacyFeaturesHelper.setAntiBanding(cam, Camera1LegacyFeaturesHelper.ANTIBANDING_AUTO)
                        if (canDisableShutter) {
                            val next = !shutterDisabled
                            if (Camera1LegacyFeaturesHelper.disableShutterSound(cam, next)) shutterDisabled = next
                        }
                    }
                    Unit
                },
                "Snap" to {
                    manager.setZoom(0)
                    manager.takePicture(
                        onShutter = {},
                        onPictureTaken = { bytes -> Toast.makeText(context, "Camera1 takePicture: ${bytes.size}B", Toast.LENGTH_SHORT).show() },
                        onError = { e -> Toast.makeText(context, "takePicture err: ${e.message}", Toast.LENGTH_SHORT).show() },
                    )
                },
                "Reconnect" to {
                    manager.getCameraInstance()?.let { cam ->
                        val ok = Camera1LegacyFeaturesHelper.reconnectCamera(cam)
                        Toast.makeText(context, "Reconnect: $ok", Toast.LENGTH_SHORT).show()
                    }
                    Unit
                },
                "SmoothZoom" to {
                    manager.getCameraInstance()?.let { cam ->
                        Camera1LegacyFeaturesHelper.startSmoothZoom(cam, (currentInfo.maxZoom / 2).coerceAtLeast(1))
                    }
                    Unit
                },
                "StopZoom" to {
                    manager.getCameraInstance()?.let { cam ->
                        Camera1LegacyFeaturesHelper.stopSmoothZoom(cam)
                    }
                    Unit
                },
                "Callbacks" to {
                    manager.getCameraInstance()?.let { cam ->
                        Camera1LegacyFeaturesHelper.attachLegacyCallbacks(
                            camera = cam,
                            onError = { _, label -> Toast.makeText(context, "Cam1 Err: $label", Toast.LENGTH_SHORT).show() },
                            onAutoFocusMove = { moving -> Toast.makeText(context, "AF move: $moving", Toast.LENGTH_SHORT).show() },
                            onZoomChange = { z, stopped -> Toast.makeText(context, "Zoom=$z stopped=$stopped", Toast.LENGTH_SHORT).show() },
                            onOneShotPreview = { bytes -> Toast.makeText(context, "OneShot: ${bytes.size}B", Toast.LENGTH_SHORT).show() },
                        )
                    }
                    Unit
                },
            )

            Surface(Modifier.padding(top = 64.dp, start = DroidSpacing.md, end = DroidSpacing.md).wrapContentSize(), color = droid.overlaySurface, shape = RoundedCornerShape(DroidSpacing.tileCorner)) {
                Column(Modifier.padding(DroidSpacing.sm), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    Text(
                        "$stateLabel | Facing=${activeDeviceInfo?.facing ?: 0} | Disp=${displayRot}° Pic=${picRot}° | MaxZoom=${currentInfo.maxZoom} | FPS=${currentInfo.supportedFpsRanges.joinToString { "${it.first}..${it.second}" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = droid.onOverlaySurface,
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.xs)) {
                        lockChips.forEach { (label, selected, onClick) -> FilterChip(selected, onClick, label = { Text(label) }) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.xs)) {
                        quickButtons.forEach { (label, onClick) ->
                            OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text(label, color = droid.onOverlaySurface)
                            }
                        }
                        FilterChip(useTexturePreview, { useTexturePreview = !useTexturePreview }, label = { Text(if (useTexturePreview) "TextureView" else "SurfaceView") })
                    }
                }
            }
        },
        previewContent = {
            if (useTexturePreview) {
                AndroidView(
                    modifier = modifier.fillMaxSize(),
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) = manager.startPreviewWithTexture(st)
                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { manager.stopPreview(); return true }
                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                            }
                        }
                    },
                )
            } else {
                AndroidView(
                    modifier = modifier.fillMaxSize(),
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) { surfaceHolder = holder; manager.startPreviewWithHolder(holder) }
                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { surfaceHolder = holder }
                                override fun surfaceDestroyed(holder: SurfaceHolder) { surfaceHolder = null; manager.stopPreview() }
                            })
                        }
                    },
                )
            }
        },
    )

    if (showExifDialog && inspectedExif != null) ExifInspectorDialog(inspectedExif!!) { showExifDialog = false }
}
