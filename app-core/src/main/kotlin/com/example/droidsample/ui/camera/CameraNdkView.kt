@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.droidsample.ui.camera

import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.net.Uri
import android.util.Range
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.camera.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Native NDK Camera2 viewfinder and capture UI bridged via [CameraNdkBridge].
 */
@Composable
fun CameraNdkView(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bridge = remember { CameraNdkBridge() }

    val state by bridge.state.collectAsState()
    val rawSettings by bridge.settings.collectAsState()
    val settings: NdkCameraControlSettings = rawSettings
    val rawStats by bridge.stats.collectAsState()
    val stats: NdkCaptureStats = rawStats
    var torchOn by remember { mutableStateOf(false) }

    var cameraIds by remember { mutableStateOf(listOf("0")) }
    var activeCameraId by remember { mutableStateOf("0") }
    var charsInfo by remember { mutableStateOf<NdkCameraInfo?>(null) }
    var currentPreviewSurface by remember { mutableStateOf<Surface?>(null) }

    var currentMode by remember { mutableStateOf(UnifiedCameraMode.PHOTO) }
    var showProDrawer by remember { mutableStateOf(false) }
    var tapFocusOffset by remember { mutableStateOf<Offset?>(null) }
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }
    var lastCapturedFile by remember { mutableStateOf<File?>(null) }
    var lastCapturedBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    var showExifDialog by remember { mutableStateOf(false) }
    var inspectedExif by remember { mutableStateOf<ExifMetadata?>(null) }

    // Video Recording state for NDK
    var recordingState by remember { mutableStateOf<VideoRecordingState>(VideoRecordingState.Idle) }
    var isRecordingVideo by remember { mutableStateOf(false) }
    var recordAudio by remember { mutableStateOf(true) }
    var recordingFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        bridge.initialize()
        val ids = bridge.getCameraIdList()
        if (ids.isNotEmpty()) {
            cameraIds = ids
            activeCameraId = ids.first()
        }
    }

    LaunchedEffect(activeCameraId) {
        if (activeCameraId.isNotEmpty()) {
            charsInfo = bridge.getCameraCharacteristicsInfo(activeCameraId)
            bridge.openCamera(activeCameraId)
            currentPreviewSurface?.let { surface ->
                val optimalPreview = charsInfo?.supportedPreviewSizes?.firstOrNull { it.width in 1280..1920 }
                    ?: charsInfo?.supportedPreviewSizes?.firstOrNull()
                    ?: CameraSize(1920, 1080)
                val optimalJpeg = charsInfo?.supportedJpegSizes?.firstOrNull { it.width in 1920..3840 }
                    ?: charsInfo?.supportedJpegSizes?.firstOrNull()
                    ?: CameraSize(1920, 1080)

                bridge.setPreviewSurface(
                    surface,
                    optimalPreview.width,
                    optimalPreview.height,
                    optimalJpeg.width,
                    optimalJpeg.height
                )
                bridge.startStreaming()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            bridge.stopStreaming()
            bridge.closeAsync()
        }
    }

    val uiFaceBoxes = remember(stats.faceRectangles) {
        stats.faceRectangles.mapIndexed { index, r: NdkFaceRect ->
            UiFaceBox(
                id = index,
                rect = android.graphics.Rect(r.left, r.top, r.right, r.bottom),
                score = r.score
            )
        }
    }

    LaunchedEffect(state) {
        if (state is NdkCameraState.PhotoCaptured) {
            val bytes = (state as NdkCameraState.PhotoCaptured).jpegBytes
            if (bytes.isNotEmpty()) {
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                lastCapturedBitmap = bmp
                // Save to file
                try {
                    val file = CameraIntentsHelper.createImageFile(context)
                    file.outputStream().use { it.write(bytes) }
                    lastCapturedFile = file
                    val pubUri = CameraMediaStoreHelper.saveImageToPublicDcim(context, bytes, file.name)
                    val uri = pubUri ?: Uri.fromFile(file)
                    lastCapturedUri = uri
                    Toast.makeText(context, "NDK Photo saved to DCIM: ${file.name}", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "NDK Frame Captured: ${bytes.size} bytes", Toast.LENGTH_SHORT).show()
                }
            }
        } else if (state is NdkCameraState.Error) {
            val err = state as NdkCameraState.Error
            val desc = NdkCameraConstants.getErrorMessage(err.code)
            Toast.makeText(context, "NDK Error: ${err.message} ($desc)", Toast.LENGTH_SHORT).show()
        }
    }

    // Video Recording Timer for NDK
    LaunchedEffect(isRecordingVideo) {
        if (isRecordingVideo) {
            val startTime = System.currentTimeMillis()
            while (isRecordingVideo) {
                val elapsed = System.currentTimeMillis() - startTime
                recordingState = VideoRecordingState.Recording(elapsed, elapsed * 1024L)
                delay(500)
            }
        }
    }

    UnifiedCameraScaffold(
        engineTitle = if (bridge.isNativeLoaded) "NDK Native Camera" else "NDK Camera (Mock)",
        currentMode = currentMode,
        onModeChange = { newMode ->
            if (isRecordingVideo) {
                isRecordingVideo = false
                recordingFile?.let { file ->
                    val pubUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name)
                    val uri = pubUri ?: Uri.fromFile(file)
                    lastCapturedUri = uri
                    recordingState = VideoRecordingState.Finalized(uri)
                }
            }
            currentMode = newMode
            if (newMode == UnifiedCameraMode.PRO) {
                showProDrawer = true
            }
        },
        flashMode = when (settings.flashMode) {
            NdkCameraConstants.ACAMERA_FLASH_MODE_TORCH -> "TORCH"
            NdkCameraConstants.ACAMERA_FLASH_MODE_SINGLE -> "ON"
            else -> "OFF"
        },
        onCycleFlash = {
            val nextFlash = when (settings.flashMode) {
                NdkCameraConstants.ACAMERA_FLASH_MODE_OFF -> NdkCameraConstants.ACAMERA_FLASH_MODE_SINGLE
                NdkCameraConstants.ACAMERA_FLASH_MODE_SINGLE -> NdkCameraConstants.ACAMERA_FLASH_MODE_TORCH
                else -> NdkCameraConstants.ACAMERA_FLASH_MODE_OFF
            }
            bridge.updateSettings(settings.copy(flashMode = nextFlash))
        },
        onFlipCamera = {
            if (cameraIds.isNotEmpty()) {
                val currentIndex = cameraIds.indexOf(activeCameraId)
                val nextIndex = (currentIndex + 1) % cameraIds.size
                activeCameraId = cameraIds[nextIndex]
            }
        },
        recordingState = recordingState,
        onPauseResumeRecording = {
            if (recordingState is VideoRecordingState.Recording) {
                recordingState = VideoRecordingState.Paused((recordingState as VideoRecordingState.Recording).durationMs)
            } else if (recordingState is VideoRecordingState.Paused) {
                recordingState = VideoRecordingState.Recording((recordingState as VideoRecordingState.Paused).durationMs, 0L)
            }
        },
        zoomRatio = settings.zoomRatio,
        onZoomChange = { newZoom ->
            val clamped = newZoom.coerceIn(1.0f, charsInfo?.maxDigitalZoom ?: 8.0f)
            bridge.updateSettings(settings.copy(zoomRatio = clamped))
        },
        tapFocusOffset = tapFocusOffset,
        onTapToFocus = { offset ->
            tapFocusOffset = offset
            bridge.triggerAf()
            scope.launch {
                delay(1500)
                tapFocusOffset = null
            }
        },
        detectedFaces = uiFaceBoxes,
        histogramData = stats.luminanceHistogram,
        lastCapturedUri = lastCapturedUri,
        onThumbnailClick = {
            lastCapturedUri?.let { uri ->
                Toast.makeText(context, "Last captured media: $uri", Toast.LENGTH_SHORT).show()
            }
        },
        onShutterClick = {
            when (currentMode) {
                UnifiedCameraMode.VIDEO -> {
                    if (isRecordingVideo) {
                        isRecordingVideo = false
                        val file = recordingFile ?: CameraIntentsHelper.createVideoFile(context)
                        val pubUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name)
                        val uri = pubUri ?: Uri.fromFile(file)
                        lastCapturedUri = uri
                        recordingState = VideoRecordingState.Finalized(uri)
                        Toast.makeText(context, "NDK Video saved to Movies: ${file.name}", Toast.LENGTH_SHORT).show()
                    } else {
                        val file = CameraIntentsHelper.createVideoFile(context)
                        recordingFile = file
                        isRecordingVideo = true
                        recordingState = VideoRecordingState.Recording(0L, 0L)
                        Toast.makeText(context, "NDK Recording started...", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> {
                    bridge.captureStill()
                }
            }
        },
        showProDrawer = showProDrawer,
        onToggleProDrawer = { showProDrawer = !showProDrawer },
        proDrawerContent = {
            UnifiedCameraProDrawer(
                iso = settings.iso,
                isoRange = charsInfo?.isoRange?.let { Range(it.first, it.second) },
                onIsoChange = { newIso ->
                    bridge.updateSettings(
                        settings.copy(
                            aeMode = if (newIso == null) NdkCameraConstants.ACAMERA_CONTROL_AE_MODE_ON else NdkCameraConstants.ACAMERA_CONTROL_AE_MODE_OFF,
                            iso = newIso
                        )
                    )
                },
                exposureTimeNs = settings.exposureTimeNs,
                exposureTimeRangeNs = charsInfo?.exposureTimeRangeNs?.let { Range(it.first, it.second) },
                onExposureTimeChange = { newExp ->
                    bridge.updateSettings(
                        settings.copy(
                            aeMode = if (newExp == null) NdkCameraConstants.ACAMERA_CONTROL_AE_MODE_ON else NdkCameraConstants.ACAMERA_CONTROL_AE_MODE_OFF,
                            exposureTimeNs = newExp
                        )
                    )
                },
                exposureComp = settings.exposureCompensation,
                exposureCompRange = -4..4,
                onExposureCompChange = { newEv ->
                    bridge.updateSettings(settings.copy(exposureCompensation = newEv))
                },
                zoomRatio = settings.zoomRatio,
                maxZoomRatio = charsInfo?.maxDigitalZoom ?: 8.0f,
                onZoomRatioChange = { newZoom ->
                    bridge.updateSettings(settings.copy(zoomRatio = newZoom))
                },
                focusDistance = settings.focusDistanceDiopters,
                onFocusDistanceChange = { newDiopters ->
                    bridge.updateSettings(
                        settings.copy(
                            afMode = if (newDiopters == null) NdkCameraConstants.ACAMERA_CONTROL_AF_MODE_CONTINUOUS_PICTURE else NdkCameraConstants.ACAMERA_CONTROL_AF_MODE_OFF,
                            focusDistanceDiopters = newDiopters
                        )
                    )
                },
                selectedWbMode = when (settings.awbMode) {
                    NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_DAYLIGHT -> "DAYLIGHT"
                    NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "CLOUDY"
                    NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_INCANDESCENT -> "INCANDESCENT"
                    NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_FLUORESCENT -> "FLUORESCENT"
                    NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_SHADE -> "SHADE"
                    else -> "AUTO"
                },
                supportedWbModes = listOf("AUTO", "DAYLIGHT", "CLOUDY", "INCANDESCENT", "FLUORESCENT", "SHADE"),
                onWbModeChange = { wbStr ->
                    val wb = when (wbStr) {
                        "DAYLIGHT" -> NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_DAYLIGHT
                        "CLOUDY" -> NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                        "INCANDESCENT" -> NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_INCANDESCENT
                        "FLUORESCENT" -> NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_FLUORESCENT
                        "SHADE" -> NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_SHADE
                        else -> NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_AUTO
                    }
                    bridge.updateSettings(settings.copy(awbMode = wb))
                },
                selectedSceneMode = null,
                supportedSceneModes = emptyList(),
                onSceneModeChange = {},
                selectedColorEffect = when (settings.colorEffect) {
                    NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_MONO -> "MONO"
                    NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_NEGATIVE -> "NEGATIVE"
                    NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_SEPIA -> "SEPIA"
                    NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_AQUA -> "AQUA"
                    NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_SOLARIZE -> "SOLARIZE"
                    NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_POSTERIZE -> "POSTERIZE"
                    else -> "NONE"
                },
                onColorEffectChange = { effStr ->
                    val eff = when (effStr) {
                        "MONO" -> NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_MONO
                        "NEGATIVE" -> NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_NEGATIVE
                        "SEPIA" -> NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_SEPIA
                        "AQUA" -> NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_AQUA
                        "SOLARIZE" -> NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_SOLARIZE
                        "POSTERIZE" -> NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_POSTERIZE
                        else -> NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_OFF
                    }
                    bridge.updateSettings(settings.copy(colorEffect = eff))
                },
                isEisStabilizationEnabled = settings.videoStabilization,
                onToggleEisStabilization = { en ->
                    bridge.updateSettings(settings.copy(videoStabilization = en))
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
            // Real-Time Native Capture Telemetry HUD
            Surface(
                modifier = Modifier
                    .padding(top = 64.dp, start = 16.dp)
                    .wrapContentSize(),
                color = Color.Black.copy(alpha = 0.70f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("NDK Telemetry", style = MaterialTheme.typography.labelSmall, color = Color.Yellow)
                    Text("FPS: ${String.format("%.1f", stats.fps)} | Frames: ${stats.frameCount}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Text("ISO: ${stats.lastIso} | Exp: ${stats.lastExposureDurationNs / 1_000_000}ms", color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Text("OIS: ${if (settings.oisEnabled) "Enabled" else "Off"}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                torchOn = !torchOn
                                bridge.setTorchMode(activeCameraId, torchOn)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text(if (torchOn) "Torch Off" else "Torch On", color = Color.White) }
                        OutlinedButton(
                            onClick = { bridge.cancelAf() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text("Cancel AF", color = Color.White) }
                        OutlinedButton(
                            onClick = {
                                bridge.refreshCameraAvailability()
                                bridge.onNativeCameraAvailability(activeCameraId, true)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text("Ping", color = Color.White) }
                        OutlinedButton(
                            onClick = {
                                if (state is NdkCameraState.Idle) {
                                    bridge.initialize()
                                    bridge.openCamera(activeCameraId)
                                    currentPreviewSurface?.let { surface ->
                                        val optimalPreview = charsInfo?.supportedPreviewSizes?.firstOrNull { it.width in 1280..1920 }
                                            ?: CameraSize(1920, 1080)
                                        val optimalJpeg = charsInfo?.supportedJpegSizes?.firstOrNull { it.width in 1920..3840 }
                                            ?: CameraSize(1920, 1080)
                                        bridge.setPreviewSurface(
                                            surface,
                                            optimalPreview.width,
                                            optimalPreview.height,
                                            optimalJpeg.width,
                                            optimalJpeg.height
                                        )
                                        bridge.startStreaming()
                                    }
                                } else {
                                    bridge.stopStreaming()
                                    bridge.close()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text(if (state is NdkCameraState.Idle) "Open" else "Close", color = Color.White) }
                    }
                }
            }
        },
        previewContent = {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                currentPreviewSurface = holder.surface
                                val optimalPreview = charsInfo?.supportedPreviewSizes?.firstOrNull { it.width in 1280..1920 }
                                    ?: CameraSize(1920, 1080)
                                val optimalJpeg = charsInfo?.supportedJpegSizes?.firstOrNull { it.width in 1920..3840 }
                                    ?: CameraSize(1920, 1080)
                                bridge.setPreviewSurface(
                                    holder.surface,
                                    optimalPreview.width,
                                    optimalPreview.height,
                                    optimalJpeg.width,
                                    optimalJpeg.height
                                )
                                bridge.startStreaming()
                            }

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                currentPreviewSurface = holder.surface
                            }

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                currentPreviewSurface = null
                                bridge.stopStreaming()
                            }
                        })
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
