package com.example.droidsample.ui.camera

import android.annotation.SuppressLint
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.extensions.ExtensionMode
import androidx.camera.video.Quality
import androidx.camera.view.PreviewView
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.droidsample.camera.AvailableExtensions
import com.example.droidsample.camera.CameraAnalysisStats
import com.example.droidsample.camera.CameraExifHelper
import com.example.droidsample.camera.CameraIntentsHelper
import com.example.droidsample.camera.CameraMediaStoreHelper
import com.example.droidsample.camera.CameraXCamera2InteropHelper
import com.example.droidsample.camera.CameraXConcurrentManager
import com.example.droidsample.camera.CameraXExtensionsManager
import com.example.droidsample.camera.CameraXManager
import com.example.droidsample.camera.CameraXVideoQualityHelper
import com.example.droidsample.camera.CameraXVisionAnalyzer
import com.example.droidsample.camera.ConcurrentCameraState
import com.example.droidsample.camera.DetectionResult
import com.example.droidsample.camera.ExifMetadata
import com.example.droidsample.camera.ExtensionsState
import com.example.droidsample.camera.GlShaderEffect
import com.example.droidsample.camera.ShaderType
import com.example.droidsample.camera.TimestampWatermarkEffect
import com.example.droidsample.camera.VideoRecordingState
import com.example.droidsample.camera.VideoResolutionOption
import com.example.droidsample.camera.WatermarkConfig
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import java.io.File
import java.util.Locale

/**
 * CameraX viewfinder and capture UI supporting OEM extensions, concurrent front/back cameras,
 * GPU shader effects, Camera2 interop, and ML Kit vision analysis.
 */
@SuppressLint("DefaultLocale")
@Composable
fun CameraXView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val droid = MaterialTheme.droidColors

    val cameraXManager = remember { CameraXManager(context) }
    val extensionsManager = remember { CameraXExtensionsManager(context) }
    val concurrentManager = remember { CameraXConcurrentManager(context) }

    var currentMode by remember { mutableStateOf(UnifiedCameraMode.PHOTO) }
    var selectedExtension by remember { mutableIntStateOf(ExtensionMode.NONE) }
    val rawAvailableExtensions by extensionsManager.availableExtensions.collectAsState()
    val availableExtensions: AvailableExtensions = rawAvailableExtensions
    val extensionsState: ExtensionsState by extensionsManager.state.collectAsState()

    val lensFacing by cameraXManager.lensFacing.collectAsState()
    val flashMode by cameraXManager.flashMode.collectAsState()
    val torchEnabled by cameraXManager.torchEnabled.collectAsState()
    val zoomRatio by cameraXManager.zoomRatio.collectAsState()
    val rawAnalysisStats by cameraXManager.analysisStats.collectAsState()
    val analysisStats: CameraAnalysisStats = rawAnalysisStats
    val recordingState by cameraXManager.recordingState.collectAsState()
    val rawConcurrentState by concurrentManager.state.collectAsState()
    val concurrentState: ConcurrentCameraState = rawConcurrentState

    var frontPreviewView by remember { mutableStateOf<PreviewView?>(null) }
    var interopSummary by remember { mutableStateOf<String?>(null) }
    var videoQualityOptions by remember { mutableStateOf<List<VideoResolutionOption>>(emptyList()) }
    var selectedQualityResolution by remember { mutableStateOf<String?>(null) }
    var selectedEffectMode by remember { mutableStateOf("NONE") }
    var primaryPreviewView by remember { mutableStateOf<PreviewView?>(null) }
    var showProDrawer by remember { mutableStateOf(false) }
    var tapFocusOffset by remember { mutableStateOf<Offset?>(null) }
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }
    var lastCapturedFile by remember { mutableStateOf<File?>(null) }
    var exposureComp by remember { mutableIntStateOf(0) }
    var recordAudio by remember { mutableStateOf(true) }
    var selectedVideoQuality by remember { mutableStateOf(Quality.HIGHEST) }
    var selectedVideoQualityName by remember { mutableStateOf("HIGHEST") }
    var visionDetectionText by remember { mutableStateOf<String?>(null) }
    var visionFaces by remember { mutableStateOf<List<UiFaceBox>>(emptyList()) }
    var showExifDialog by remember { mutableStateOf(false) }
    var inspectedExif by remember { mutableStateOf<ExifMetadata?>(null) }

    val visionAnalyzer = remember {
        CameraXVisionAnalyzer { result ->
            when (result) {
                is DetectionResult.BarcodeFound -> visionDetectionText = "Barcode (${result.format}): ${result.value}"
                is DetectionResult.TextFound -> visionDetectionText = "OCR (${result.blocks.size} blocks): ${result.fullText.take(50)}"
                is DetectionResult.FaceFound -> {
                    visionFaces = listOf(UiFaceBox(id = 1, rect = result.bounds, score = 90))
                    visionDetectionText = "Face roll=${String.format(Locale.US, "%.1f", result.rollAngle)}° yaw=${String.format(Locale.US, "%.1f", result.yawAngle)}°"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        cameraXManager.initialize {
            primaryPreviewView?.surfaceProvider?.let { cameraXManager.bindUseCases(lifecycleOwner, it) }
        }
        extensionsManager.initialize()
        concurrentManager.checkConcurrentSupport {}
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraXManager.shutdown()
            concurrentManager.stopConcurrentStream()
            extensionsManager.unbindAll()
        }
    }

    val activeEffects = remember(selectedEffectMode) {
        when (selectedEffectMode) {
            "SHADER" -> listOf<CameraEffect>(GlShaderEffect(shaderType = ShaderType.SEPIA))
            "WATERMARK" -> listOf<CameraEffect>(TimestampWatermarkEffect(WatermarkConfig(customText = "DroidSample", showTimestamp = true)))
            else -> emptyList()
        }
    }

    LaunchedEffect(currentMode, selectedExtension, selectedVideoQuality, selectedEffectMode) {
        bindCameraXForMode(
            mode = currentMode,
            lifecycleOwner = lifecycleOwner,
            primaryProvider = primaryPreviewView?.surfaceProvider,
            frontProvider = frontPreviewView?.surfaceProvider,
            lensFacing = lensFacing,
            selectedExtension = selectedExtension,
            videoQuality = selectedVideoQuality,
            activeEffects = activeEffects,
            visionAnalyzer = visionAnalyzer,
            cameraXManager = cameraXManager,
            extensionsManager = extensionsManager,
            concurrentManager = concurrentManager,
            onConcurrentError = { Toast.makeText(context, "Concurrent: ${it.message}", Toast.LENGTH_SHORT).show() },
        )
    }

    LaunchedEffect(recordingState) {
        if (recordingState is VideoRecordingState.Finalized) {
            val uri = (recordingState as VideoRecordingState.Finalized).outputUri
            val file = uri.path?.let(::File)
            lastCapturedUri = if (file != null && file.exists()) CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name) ?: uri else uri
            Toast.makeText(context, "Saved video: $lastCapturedUri", Toast.LENGTH_SHORT).show()
        } else if (recordingState is VideoRecordingState.Error) {
            Toast.makeText(context, (recordingState as VideoRecordingState.Error).message, Toast.LENGTH_LONG).show()
        }
    }

    fun onPhotoSaved(file: File, labelPrefix: String) {
        lastCapturedFile = file
        val pubUri = CameraMediaStoreHelper.saveImageToPublicDcim(context, file.readBytes(), file.name)
        lastCapturedUri = pubUri ?: Uri.fromFile(file)
        Toast.makeText(context, "$labelPrefix: ${file.name}", Toast.LENGTH_SHORT).show()
    }

    UnifiedCameraScaffold(
        engineTitle = "CameraX Suite",
        currentMode = currentMode,
        onModeChange = { newMode ->
            if (recordingState is VideoRecordingState.Recording) cameraXManager.stopVideoRecording()
            currentMode = newMode
            if (newMode == UnifiedCameraMode.PRO) showProDrawer = true
        },
        availableModes = listOf(UnifiedCameraMode.PHOTO, UnifiedCameraMode.VIDEO, UnifiedCameraMode.PRO, UnifiedCameraMode.EXTENSIONS, UnifiedCameraMode.CONCURRENT),
        flashMode = when (flashMode) {
            ImageCapture.FLASH_MODE_ON -> "ON"
            ImageCapture.FLASH_MODE_OFF -> "OFF"
            else -> "AUTO"
        },
        onCycleFlash = { cameraXManager.cycleFlashMode() },
        onFlipCamera = { primaryPreviewView?.surfaceProvider?.let { cameraXManager.toggleCameraFacing(lifecycleOwner, it) } },
        recordingState = recordingState,
        onPauseResumeRecording = {
            if (recordingState is VideoRecordingState.Recording) cameraXManager.pauseVideoRecording()
            else if (recordingState is VideoRecordingState.Paused) cameraXManager.resumeVideoRecording()
        },
        zoomRatio = zoomRatio,
        onZoomChange = { cameraXManager.setZoomRatio(it) },
        tapFocusOffset = tapFocusOffset,
        onTapToFocus = { offset ->
            tapFocusOffset = offset
            primaryPreviewView?.meteringPointFactory?.let { cameraXManager.tapToFocus(it.createPoint(offset.x, offset.y)) }
        },
        detectedFaces = visionFaces,
        lastCapturedUri = lastCapturedUri,
        onThumbnailClick = { lastCapturedUri?.let { Toast.makeText(context, "Last captured: $it", Toast.LENGTH_SHORT).show() } },
        onShutterClick = {
            when (currentMode) {
                UnifiedCameraMode.VIDEO -> {
                    if (recordingState is VideoRecordingState.Recording || recordingState is VideoRecordingState.Paused) {
                        cameraXManager.stopVideoRecording()
                    } else {
                        val file = CameraIntentsHelper.createVideoFile(context)
                        cameraXManager.startVideoRecording(file, recordAudio = recordAudio) { uri ->
                            lastCapturedUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name) ?: uri
                        }
                    }
                }
                UnifiedCameraMode.EXTENSIONS -> {
                    val file = CameraIntentsHelper.createImageFile(context)
                    extensionsManager.takePhoto(
                        file,
                        onSuccess = { onPhotoSaved(file, "Captured with OEM Extension") },
                        onError = { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() },
                    )
                }
                else -> {
                    val file = CameraIntentsHelper.createImageFile(context)
                    cameraXManager.capturePhotoToFile(
                        file,
                        onSuccess = { onPhotoSaved(file, "Captured") },
                        onError = { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() },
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
                exposureCompRange = -4..4,
                onExposureCompChange = { exposureComp = it; cameraXManager.setExposureCompensation(it) },
                zoomRatio = zoomRatio,
                maxZoomRatio = 10.0f,
                onZoomRatioChange = { cameraXManager.setZoomRatio(it) },
                focusDistance = null,
                onFocusDistanceChange = {},
                selectedWbMode = "AUTO",
                supportedWbModes = listOf("AUTO"),
                onWbModeChange = {},
                selectedSceneMode = null,
                supportedSceneModes = emptyList(),
                onSceneModeChange = {},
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
            when (currentMode) {
                UnifiedCameraMode.VIDEO -> {
                    LaunchedEffect(cameraXManager.getCameraInfo(), selectedVideoQuality) {
                        cameraXManager.getCameraInfo()?.let { info ->
                            videoQualityOptions = CameraXVideoQualityHelper.getSupportedVideoQualities(info)
                            val bestQ = CameraXVideoQualityHelper.selectHighestSupportedQuality(info)
                            val res = CameraXVideoQualityHelper.getResolutionForQuality(info, selectedVideoQuality)
                                ?: CameraXVideoQualityHelper.getResolutionForQuality(info, bestQ)
                            selectedQualityResolution = res?.let { "${it.width}x${it.height}" }
                        }
                    }
                    Surface(Modifier.padding(top = 64.dp, start = DroidSpacing.sm, end = DroidSpacing.sm).wrapContentWidth(), color = droid.overlaySurface, shape = RoundedCornerShape(DroidSpacing.cardCorner)) {
                        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.xs)) {
                                listOf(Quality.HIGHEST to "AUTO", Quality.UHD to "4K", Quality.FHD to "1080P", Quality.HD to "720P", Quality.SD to "480P").forEach { (q, lbl) ->
                                    FilterChip(selectedVideoQualityName == lbl, { selectedVideoQuality = q; selectedVideoQualityName = lbl }, label = { Text(lbl) })
                                }
                            }
                            if (videoQualityOptions.isNotEmpty() || selectedQualityResolution != null) {
                                Text(
                                    text = "Selected=${selectedQualityResolution ?: "Auto"} | " +
                                        videoQualityOptions.filter { it.isSupported }.joinToString(" | ") { "${it.name.substringBefore(" ")}(${it.quality}):${it.resolution?.let { r -> "${r.width}x${r.height}" } ?: "?"}" },
                                    color = droid.onOverlaySurface,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            (recordingState as? VideoRecordingState.Recording)?.let { rec ->
                                Text("Recording: ${rec.bytesWritten} bytes", color = droid.warning, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                UnifiedCameraMode.PHOTO -> {
                    Surface(Modifier.padding(top = 64.dp, start = DroidSpacing.sm), color = droid.overlaySurface, shape = RoundedCornerShape(DroidSpacing.cardCorner)) {
                        Row(Modifier.padding(horizontal = DroidSpacing.sm, vertical = DroidSpacing.xs), Arrangement.spacedBy(6.dp)) {
                            listOf("NONE" to "No FX", "SHADER" to "GL Sepia", "WATERMARK" to "Watermark").forEach { (key, label) ->
                                FilterChip(selectedEffectMode == key, { selectedEffectMode = key }, label = { Text(label) })
                            }
                        }
                    }
                }

                UnifiedCameraMode.CONCURRENT -> {
                    Surface(Modifier.padding(top = 64.dp, start = DroidSpacing.sm), color = droid.overlaySurface, shape = RoundedCornerShape(DroidSpacing.tileCorner)) {
                        Text(
                            text = when (val cs = concurrentState) {
                                is ConcurrentCameraState.Supported -> "Dual Concurrent Supported (${cs.concurrentCombinationsCount} combos)"
                                is ConcurrentCameraState.CheckingSupport -> "Checking Dual Camera support..."
                                is ConcurrentCameraState.Streaming -> "Dual Front + Back Streaming Active"
                                is ConcurrentCameraState.Unsupported -> "Dual Unsupported: ${cs.reason}"
                                is ConcurrentCameraState.Error -> "Dual Error: ${cs.message}"
                                ConcurrentCameraState.Idle -> "Initializing Dual Camera..."
                            },
                            color = droid.onOverlaySurface,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = DroidSpacing.md, vertical = 6.dp),
                        )
                    }
                }

                UnifiedCameraMode.PRO -> {
                    val proButtons = listOf<Pair<String, () -> Unit>>(
                        (if (torchEnabled) "Torch Off" else "Torch On") to { cameraXManager.toggleTorch() },
                        "Interop" to {
                            cameraXManager.setLinearZoom(0.25f)
                            val info = cameraXManager.getCameraInfo()
                            val ctrl = cameraXManager.getCameraControl()
                            if (info != null && ctrl != null) {
                                val camId = CameraXCamera2InteropHelper.getCameraId(info)
                                val hw = CameraXCamera2InteropHelper.queryHardwareLevel(info)
                                val orient = CameraXCamera2InteropHelper.querySensorOrientation(info)
                                val iso = CameraXCamera2InteropHelper.queryIsoRange(info)
                                val exp = CameraXCamera2InteropHelper.queryExposureTimeRange(info)
                                CameraXCamera2InteropHelper.setOpticalStabilization(ctrl, true)
                                CameraXCamera2InteropHelper.setEdgeEnhancementMode(ctrl, CameraMetadata.EDGE_MODE_FAST)
                                CameraXCamera2InteropHelper.setNoiseReductionMode(ctrl, CameraMetadata.NOISE_REDUCTION_MODE_FAST)
                                CameraXCamera2InteropHelper.applyCamera2Settings(ctrl) {
                                    setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
                                }
                                interopSummary = "ID=$camId HW=$hw Rot=${orient}° ISO=$iso Exp=$exp"
                            }
                        },
                        "Manual" to {
                            val ctrl = cameraXManager.getCameraControl()
                            if (ctrl != null) {
                                CameraXCamera2InteropHelper.setManualExposure(ctrl, 10_000_000L, 400)
                                CameraXCamera2InteropHelper.setManualFocusDistance(ctrl, 2.0f)
                                interopSummary = "Manual Exp=10ms ISO=400 Focus=2.0D"
                            }
                        },
                        "Reset" to {
                            val ctrl = cameraXManager.getCameraControl()
                            if (ctrl != null) {
                                CameraXCamera2InteropHelper.clearAllCamera2Settings(ctrl)
                                cameraXManager.setTorch(false)
                                interopSummary = "Cleared Camera2 interop"
                            }
                        },
                        "MemSnap" to {
                            cameraXManager.capturePhotoToMemory(
                                onSuccess = { proxy ->
                                    val msg = "In-memory ImageProxy: ${proxy.width}x${proxy.height}"
                                    proxy.close()
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                onError = { Toast.makeText(context, "Mem capture err: ${it.message}", Toast.LENGTH_SHORT).show() },
                            )
                        },
                    )
                    Surface(Modifier.padding(top = 64.dp, start = DroidSpacing.lg, end = DroidSpacing.lg), color = droid.overlaySurface, shape = RoundedCornerShape(DroidSpacing.tileCorner)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                            Text("CameraX Vision AI & Interop", style = MaterialTheme.typography.labelMedium, color = droid.warning)
                            Text("FPS: ${String.format(Locale.US, "%.1f", analysisStats.fps)} | Luma: ${String.format(Locale.US, "%.1f", analysisStats.averageLuminance)} | ${analysisStats.frameWidth}x${analysisStats.frameHeight} @ ${analysisStats.timestampMs}", color = droid.onOverlaySurface, style = MaterialTheme.typography.bodySmall)
                            visionDetectionText?.let { Text(it, color = droid.success, style = MaterialTheme.typography.bodySmall) }
                            interopSummary?.let { Text(it, color = droid.info, style = MaterialTheme.typography.labelSmall) }
                            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.xs)) {
                                proButtons.forEach { (label, onClick) ->
                                    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                        Text(label, color = droid.onOverlaySurface)
                                    }
                                }
                            }
                        }
                    }
                }

                UnifiedCameraMode.EXTENSIONS -> {
                    val extChips = listOf(
                        Triple(ExtensionMode.NONE, "None", true),
                        Triple(ExtensionMode.AUTO, "Auto", availableExtensions.isAutoAvailable),
                        Triple(ExtensionMode.HDR, "HDR", availableExtensions.isHdrAvailable),
                        Triple(ExtensionMode.NIGHT, "Night", availableExtensions.isNightAvailable),
                        Triple(ExtensionMode.BOKEH, "Bokeh", availableExtensions.isBokeAvailable),
                        Triple(ExtensionMode.FACE_RETOUCH, "Retouch", availableExtensions.isFaceRetouchAvailable),
                    )
                    Surface(Modifier.padding(top = 64.dp, start = DroidSpacing.sm, end = DroidSpacing.sm).wrapContentWidth(), color = droid.overlaySurface, shape = RoundedCornerShape(DroidSpacing.cardCorner)) {
                        Row(Modifier.padding(6.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.xs)) {
                            extChips.forEach { (mode, label, enabled) ->
                                FilterChip(selectedExtension == mode, { selectedExtension = mode }, enabled = enabled, label = { Text(label) })
                            }
                            (extensionsState as? ExtensionsState.Ready)?.let { ready ->
                                Text("Mode=${ready.currentMode}", color = droid.onOverlaySurface, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    extensionsManager.querySupportedExtensions(
                                        if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) { Text("Requery", color = droid.onOverlaySurface) }
                        }
                    }
                }
            }
        },
        previewContent = {
            Box(modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }.also { pv ->
                            primaryPreviewView = pv
                            bindCameraXForMode(
                                mode = currentMode,
                                lifecycleOwner = lifecycleOwner,
                                primaryProvider = pv.surfaceProvider,
                                frontProvider = frontPreviewView?.surfaceProvider,
                                lensFacing = lensFacing,
                                selectedExtension = selectedExtension,
                                videoQuality = selectedVideoQuality,
                                activeEffects = activeEffects,
                                visionAnalyzer = visionAnalyzer,
                                cameraXManager = cameraXManager,
                                extensionsManager = extensionsManager,
                                concurrentManager = concurrentManager,
                            )
                        }
                    },
                )
                if (currentMode == UnifiedCameraMode.CONCURRENT) {
                    AndroidView(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = DroidSpacing.lg, bottom = 140.dp).size(130.dp, 180.dp),
                        factory = { ctx ->
                            PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }.also { fpv ->
                                frontPreviewView = fpv
                                primaryPreviewView?.surfaceProvider?.let { bp -> concurrentManager.startConcurrentStream(lifecycleOwner, bp, fpv.surfaceProvider) }
                            }
                        },
                    )
                }
            }
        },
    )

    if (showExifDialog && inspectedExif != null) {
        ExifInspectorDialog(inspectedExif!!) { showExifDialog = false }
    }
}

/** Binds CameraX, extension, or concurrent use cases for the selected [UnifiedCameraMode]. */
private fun bindCameraXForMode(
    mode: UnifiedCameraMode,
    lifecycleOwner: LifecycleOwner,
    primaryProvider: Preview.SurfaceProvider?,
    frontProvider: Preview.SurfaceProvider?,
    lensFacing: Int,
    selectedExtension: Int,
    videoQuality: Quality,
    activeEffects: List<CameraEffect>,
    visionAnalyzer: CameraXVisionAnalyzer,
    cameraXManager: CameraXManager,
    extensionsManager: CameraXExtensionsManager,
    concurrentManager: CameraXConcurrentManager,
    onConcurrentError: (Throwable) -> Unit = {},
) {
    when (mode) {
        UnifiedCameraMode.PHOTO -> {
            concurrentManager.stopConcurrentStream(); extensionsManager.unbindAll()
            primaryProvider?.let { cameraXManager.bindUseCases(lifecycleOwner, it, enableAnalysis = false, enableVideo = false, effects = activeEffects) }
        }
        UnifiedCameraMode.VIDEO -> {
            concurrentManager.stopConcurrentStream(); extensionsManager.unbindAll()
            primaryProvider?.let { cameraXManager.bindUseCases(lifecycleOwner, it, enableAnalysis = false, enableVideo = true, videoQuality = videoQuality, effects = activeEffects) }
        }
        UnifiedCameraMode.PRO -> {
            concurrentManager.stopConcurrentStream(); extensionsManager.unbindAll()
            primaryProvider?.let { cameraXManager.bindUseCases(lifecycleOwner, it, enableAnalysis = true, enableVideo = false, customAnalyzer = visionAnalyzer, effects = activeEffects) }
        }
        UnifiedCameraMode.EXTENSIONS -> {
            concurrentManager.stopConcurrentStream(); cameraXManager.unbindAll()
            val selector = if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            primaryProvider?.let { extensionsManager.bindExtensionUseCase(lifecycleOwner, it, selector, selectedExtension) }
        }
        UnifiedCameraMode.CONCURRENT -> {
            extensionsManager.unbindAll(); cameraXManager.unbindAll()
            if (primaryProvider != null && frontProvider != null) {
                concurrentManager.startConcurrentStream(lifecycleOwner, primaryProvider, frontProvider, onError = onConcurrentError)
            }
        }
    }
}
