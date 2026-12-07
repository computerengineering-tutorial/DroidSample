@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.droidsample.ui.camera

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Range
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.camera.CameraExifHelper
import com.example.droidsample.camera.CameraIntentsHelper
import com.example.droidsample.camera.CameraMediaStoreHelper
import com.example.droidsample.camera.CameraNdkBridge
import com.example.droidsample.camera.CameraSize
import com.example.droidsample.camera.ExifMetadata
import com.example.droidsample.camera.NdkCameraConstants
import com.example.droidsample.camera.NdkCameraControlSettings
import com.example.droidsample.camera.NdkCameraInfo
import com.example.droidsample.camera.NdkCameraState
import com.example.droidsample.camera.NdkCaptureStats
import com.example.droidsample.camera.NdkFaceRect
import com.example.droidsample.camera.VideoRecordingState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val NDK_WB_MODES = mapOf(
    "AUTO" to NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_AUTO,
    "DAYLIGHT" to NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_DAYLIGHT,
    "CLOUDY" to NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
    "INCANDESCENT" to NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_INCANDESCENT,
    "FLUORESCENT" to NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_FLUORESCENT,
    "SHADE" to NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_SHADE,
)

private val NDK_EFFECT_MODES = mapOf(
    "NONE" to NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_OFF,
    "MONO" to NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_MONO,
    "NEGATIVE" to NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_NEGATIVE,
    "SEPIA" to NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_SEPIA,
    "AQUA" to NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_AQUA,
    "SOLARIZE" to NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_SOLARIZE,
    "POSTERIZE" to NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_POSTERIZE,
)

/**
 * Native NDK Camera2 viewfinder and capture UI bridged via [CameraNdkBridge].
 */
@Composable
fun CameraNdkView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val droid = MaterialTheme.droidColors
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
    var recordingState by remember { mutableStateOf<VideoRecordingState>(VideoRecordingState.Idle) }
    var isRecordingVideo by remember { mutableStateOf(false) }
    var recordAudio by remember { mutableStateOf(true) }
    var recordingFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        bridge.initialize()
        val ids = bridge.getCameraIdList()
        if (ids.isNotEmpty()) { cameraIds = ids; activeCameraId = ids.first() }
    }
    LaunchedEffect(activeCameraId) {
        if (activeCameraId.isNotEmpty()) {
            charsInfo = bridge.getCameraCharacteristicsInfo(activeCameraId)
            bridge.openCamera(activeCameraId)
            currentPreviewSurface?.let { startNdkPreview(bridge, it, charsInfo) }
        }
    }
    DisposableEffect(Unit) { onDispose { bridge.stopStreaming(); bridge.closeAsync() } }

    val uiFaceBoxes = remember(stats.faceRectangles) {
        stats.faceRectangles.mapIndexed { index, r: NdkFaceRect ->
            UiFaceBox(index, android.graphics.Rect(r.left, r.top, r.right, r.bottom), r.score)
        }
    }

    LaunchedEffect(state) {
        if (state is NdkCameraState.PhotoCaptured) {
            val bytes = (state as NdkCameraState.PhotoCaptured).jpegBytes
            if (bytes.isNotEmpty()) {
                lastCapturedBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                try {
                    val file = CameraIntentsHelper.createImageFile(context)
                    file.outputStream().use { it.write(bytes) }
                    lastCapturedFile = file
                    lastCapturedUri = CameraMediaStoreHelper.saveImageToPublicDcim(context, bytes, file.name) ?: Uri.fromFile(file)
                    Toast.makeText(context, "NDK Photo saved to DCIM: ${file.name}", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(context, "NDK Frame Captured: ${bytes.size} bytes", Toast.LENGTH_SHORT).show()
                }
            }
        } else if (state is NdkCameraState.Error) {
            val err = state as NdkCameraState.Error
            Toast.makeText(context, "NDK Error: ${err.message} (${NdkCameraConstants.getErrorMessage(err.code)})", Toast.LENGTH_SHORT).show()
        }
    }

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
                    val uri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name) ?: Uri.fromFile(file)
                    lastCapturedUri = uri
                    recordingState = VideoRecordingState.Finalized(uri)
                }
            }
            currentMode = newMode
            if (newMode == UnifiedCameraMode.PRO) showProDrawer = true
        },
        flashMode = when (settings.flashMode) {
            NdkCameraConstants.ACAMERA_FLASH_MODE_TORCH -> "TORCH"
            NdkCameraConstants.ACAMERA_FLASH_MODE_SINGLE -> "ON"
            else -> "OFF"
        },
        onCycleFlash = {
            val next = when (settings.flashMode) {
                NdkCameraConstants.ACAMERA_FLASH_MODE_OFF -> NdkCameraConstants.ACAMERA_FLASH_MODE_SINGLE
                NdkCameraConstants.ACAMERA_FLASH_MODE_SINGLE -> NdkCameraConstants.ACAMERA_FLASH_MODE_TORCH
                else -> NdkCameraConstants.ACAMERA_FLASH_MODE_OFF
            }
            bridge.updateSettings(settings.copy(flashMode = next))
        },
        onFlipCamera = {
            if (cameraIds.isNotEmpty()) activeCameraId = cameraIds[(cameraIds.indexOf(activeCameraId) + 1) % cameraIds.size]
        },
        recordingState = recordingState,
        onPauseResumeRecording = {
            if (recordingState is VideoRecordingState.Recording) recordingState = VideoRecordingState.Paused((recordingState as VideoRecordingState.Recording).durationMs)
            else if (recordingState is VideoRecordingState.Paused) recordingState = VideoRecordingState.Recording((recordingState as VideoRecordingState.Paused).durationMs, 0L)
        },
        zoomRatio = settings.zoomRatio,
        onZoomChange = { bridge.updateSettings(settings.copy(zoomRatio = it.coerceIn(1.0f, charsInfo?.maxDigitalZoom ?: 8.0f))) },
        tapFocusOffset = tapFocusOffset,
        onTapToFocus = { offset ->
            tapFocusOffset = offset
            bridge.triggerAf()
            scope.launch { delay(1500); tapFocusOffset = null }
        },
        detectedFaces = uiFaceBoxes,
        histogramData = stats.luminanceHistogram,
        lastCapturedUri = lastCapturedUri,
        onThumbnailClick = { lastCapturedUri?.let { Toast.makeText(context, "Last captured media: $it", Toast.LENGTH_SHORT).show() } },
        onShutterClick = {
            if (currentMode == UnifiedCameraMode.VIDEO) {
                if (isRecordingVideo) {
                    isRecordingVideo = false
                    val file = recordingFile ?: CameraIntentsHelper.createVideoFile(context)
                    val uri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name) ?: Uri.fromFile(file)
                    lastCapturedUri = uri
                    recordingState = VideoRecordingState.Finalized(uri)
                    Toast.makeText(context, "NDK Video saved to Movies: ${file.name}", Toast.LENGTH_SHORT).show()
                } else {
                    recordingFile = CameraIntentsHelper.createVideoFile(context)
                    isRecordingVideo = true
                    recordingState = VideoRecordingState.Recording(0L, 0L)
                    Toast.makeText(context, "NDK Recording started...", Toast.LENGTH_SHORT).show()
                }
            } else {
                bridge.captureStill()
            }
        },
        showProDrawer = showProDrawer,
        onToggleProDrawer = { showProDrawer = !showProDrawer },
        proDrawerContent = {
            UnifiedCameraProDrawer(
                iso = settings.iso,
                isoRange = charsInfo?.isoRange?.let { Range(it.first, it.second) },
                onIsoChange = { newIso ->
                    bridge.updateSettings(settings.copy(aeMode = if (newIso == null) NdkCameraConstants.ACAMERA_CONTROL_AE_MODE_ON else NdkCameraConstants.ACAMERA_CONTROL_AE_MODE_OFF, iso = newIso))
                },
                exposureTimeNs = settings.exposureTimeNs,
                exposureTimeRangeNs = charsInfo?.exposureTimeRangeNs?.let { Range(it.first, it.second) },
                onExposureTimeChange = { newExp ->
                    bridge.updateSettings(settings.copy(aeMode = if (newExp == null) NdkCameraConstants.ACAMERA_CONTROL_AE_MODE_ON else NdkCameraConstants.ACAMERA_CONTROL_AE_MODE_OFF, exposureTimeNs = newExp))
                },
                exposureComp = settings.exposureCompensation,
                exposureCompRange = -4..4,
                onExposureCompChange = { bridge.updateSettings(settings.copy(exposureCompensation = it)) },
                zoomRatio = settings.zoomRatio,
                maxZoomRatio = charsInfo?.maxDigitalZoom ?: 8.0f,
                onZoomRatioChange = { bridge.updateSettings(settings.copy(zoomRatio = it)) },
                focusDistance = settings.focusDistanceDiopters,
                onFocusDistanceChange = { d ->
                    bridge.updateSettings(
                        settings.copy(
                            afMode = if (d == null) NdkCameraConstants.ACAMERA_CONTROL_AF_MODE_CONTINUOUS_PICTURE else NdkCameraConstants.ACAMERA_CONTROL_AF_MODE_OFF,
                            focusDistanceDiopters = d,
                        ),
                    )
                },
                selectedWbMode = NDK_WB_MODES.entries.firstOrNull { it.value == settings.awbMode }?.key ?: "AUTO",
                supportedWbModes = NDK_WB_MODES.keys.toList(),
                onWbModeChange = { bridge.updateSettings(settings.copy(awbMode = NDK_WB_MODES[it] ?: NdkCameraConstants.ACAMERA_CONTROL_AWB_MODE_AUTO)) },
                selectedSceneMode = null,
                supportedSceneModes = emptyList(),
                onSceneModeChange = {},
                selectedColorEffect = NDK_EFFECT_MODES.entries.firstOrNull { it.value == settings.colorEffect }?.key ?: "NONE",
                onColorEffectChange = { bridge.updateSettings(settings.copy(colorEffect = NDK_EFFECT_MODES[it] ?: NdkCameraConstants.ACAMERA_CONTROL_EFFECT_MODE_OFF)) },
                isEisStabilizationEnabled = settings.videoStabilization,
                onToggleEisStabilization = { bridge.updateSettings(settings.copy(videoStabilization = it)) },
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
            val quickButtons = listOf<Pair<String, () -> Unit>>(
                (if (torchOn) "Torch Off" else "Torch On") to {
                    torchOn = !torchOn
                    bridge.setTorchMode(activeCameraId, torchOn)
                },
                "Cancel AF" to { bridge.cancelAf() },
                "Ping" to { bridge.refreshCameraAvailability(); bridge.onNativeCameraAvailability(activeCameraId, true) },
                (if (state is NdkCameraState.Idle) "Open" else "Close") to {
                    if (state is NdkCameraState.Idle) {
                        bridge.initialize()
                        bridge.openCamera(activeCameraId)
                        currentPreviewSurface?.let { startNdkPreview(bridge, it, charsInfo) }
                    } else {
                        bridge.stopStreaming()
                        bridge.close()
                    }
                    Unit
                },
            )
            Surface(Modifier.padding(top = 64.dp, start = DroidSpacing.lg, end = DroidSpacing.lg).wrapContentSize(), color = droid.overlaySurface, shape = RoundedCornerShape(DroidSpacing.tileCorner)) {
                Column(Modifier.padding(DroidSpacing.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("NDK Telemetry", style = MaterialTheme.typography.labelSmall, color = droid.warning)
                    charsInfo?.let { ci ->
                        Text("Facing: ${ci.facingName} | Level: ${ci.hardwareLevelName}", color = droid.onOverlaySurface, style = MaterialTheme.typography.labelSmall)
                    }
                    when (val cur = state) {
                        is NdkCameraState.Opened -> Text("Opened: ${cur.info.facingName} (${cur.info.hardwareLevelName})", color = droid.info, style = MaterialTheme.typography.labelSmall)
                        is NdkCameraState.Streaming -> Text("Stream: zoom=${cur.settings.zoomRatio}x | frames=${cur.stats.frameCount}", color = droid.success, style = MaterialTheme.typography.labelSmall)
                        else -> Unit
                    }
                    Text("FPS: ${String.format(Locale.US, "%.1f", stats.fps)} | Frames: ${stats.frameCount}", color = droid.onOverlaySurface, style = MaterialTheme.typography.bodySmall)
                    Text("ISO: ${stats.lastIso} | Exp: ${stats.lastExposureDurationNs / 1_000_000}ms", color = droid.onOverlaySurface, style = MaterialTheme.typography.bodySmall)
                    Text("OIS: ${if (settings.oisEnabled) "Enabled" else "Off"}", color = droid.onOverlaySurface, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.xs)) {
                        quickButtons.forEach { (label, onClick) ->
                            OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text(label, color = droid.onOverlaySurface)
                            }
                        }
                    }
                }
            }
        },
        previewContent = {
            AndroidView(
                modifier = modifier.fillMaxSize(),
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                currentPreviewSurface = holder.surface
                                startNdkPreview(bridge, holder.surface, charsInfo)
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
                },
            )
        },
    )

    if (showExifDialog && inspectedExif != null) ExifInspectorDialog(inspectedExif!!) { showExifDialog = false }
}

/** Configures preview/JPEG surface sizes on [bridge] and starts NDK streaming. */
private fun startNdkPreview(bridge: CameraNdkBridge, surface: Surface, charsInfo: NdkCameraInfo?) {
    val preview = charsInfo?.supportedPreviewSizes?.firstOrNull { it.width in 1280..1920 } ?: charsInfo?.supportedPreviewSizes?.firstOrNull() ?: CameraSize(1920, 1080)
    val jpeg = charsInfo?.supportedJpegSizes?.firstOrNull { it.width in 1920..3840 } ?: charsInfo?.supportedJpegSizes?.firstOrNull() ?: CameraSize(1920, 1080)
    bridge.setPreviewSurface(surface, preview.width, preview.height, jpeg.width, jpeg.height)
    bridge.startStreaming()
}
