package com.example.droidsample.ui.camera

import android.annotation.SuppressLint
import android.hardware.camera2.CameraCharacteristics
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
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.droidsample.camera.*
import java.io.File

/**
 * CameraX viewfinder and capture UI supporting extensions, concurrent cameras, and ML vision analysis.
 */
@SuppressLint("DefaultLocale")
@Composable
fun CameraXView(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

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
    var selectedEffectMode by remember { mutableStateOf("NONE") } // NONE, SHADER, WATERMARK

    var primaryPreviewView by remember { mutableStateOf<PreviewView?>(null) }
    var showProDrawer by remember { mutableStateOf(false) }
    var tapFocusOffset by remember { mutableStateOf<Offset?>(null) }
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }
    var lastCapturedFile by remember { mutableStateOf<File?>(null) }
    var exposureComp by remember { mutableIntStateOf(0) }
    var recordAudio by remember { mutableStateOf(true) }

    // Video quality selector
    var selectedVideoQuality by remember { mutableStateOf<androidx.camera.video.Quality>(androidx.camera.video.Quality.HIGHEST) }
    var selectedVideoQualityName by remember { mutableStateOf("HIGHEST") }

    // Vision Analysis detection state
    var visionDetectionText by remember { mutableStateOf<String?>(null) }
    var visionFaces by remember { mutableStateOf<List<UiFaceBox>>(emptyList()) }

    var showExifDialog by remember { mutableStateOf(false) }
    var inspectedExif by remember { mutableStateOf<ExifMetadata?>(null) }

    val visionAnalyzer = remember {
        CameraXVisionAnalyzer { result ->
            when (result) {
                is DetectionResult.BarcodeFound -> {
                    visionDetectionText = "Barcode (${result.format}): ${result.value}"
                }
                is DetectionResult.TextFound -> {
                    visionDetectionText = "OCR: ${result.fullText.take(50)}"
                }
                is DetectionResult.FaceFound -> {
                    visionFaces = listOf(
                        UiFaceBox(
                            id = 1,
                            rect = result.bounds,
                            score = 90
                        )
                    )
                }
            }
        }
    }

    // Initialize managers
    LaunchedEffect(Unit) {
        cameraXManager.initialize {
            primaryPreviewView?.surfaceProvider?.let { provider ->
                cameraXManager.bindUseCases(lifecycleOwner, provider)
            }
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
            "WATERMARK" -> listOf<CameraEffect>(
                TimestampWatermarkEffect(
                    watermarkConfig = WatermarkConfig(
                        customText = "DroidSample",
                        showTimestamp = true
                    )
                )
            )
            else -> emptyList()
        }
    }

    // React to mode changes
    LaunchedEffect(currentMode, selectedExtension, selectedVideoQuality, selectedEffectMode) {
        when (currentMode) {
            UnifiedCameraMode.PHOTO -> {
                concurrentManager.stopConcurrentStream()
                extensionsManager.unbindAll()
                primaryPreviewView?.surfaceProvider?.let {
                    cameraXManager.bindUseCases(
                        lifecycleOwner,
                        it,
                        enableAnalysis = false,
                        enableVideo = false,
                        effects = activeEffects
                    )
                }
            }
            UnifiedCameraMode.VIDEO -> {
                concurrentManager.stopConcurrentStream()
                extensionsManager.unbindAll()
                primaryPreviewView?.surfaceProvider?.let {
                    cameraXManager.bindUseCases(
                        lifecycleOwner,
                        it,
                        enableAnalysis = false,
                        enableVideo = true,
                        videoQuality = selectedVideoQuality,
                        effects = activeEffects
                    )
                }
            }
            UnifiedCameraMode.PRO -> {
                concurrentManager.stopConcurrentStream()
                extensionsManager.unbindAll()
                primaryPreviewView?.surfaceProvider?.let {
                    cameraXManager.bindUseCases(
                        lifecycleOwner,
                        it,
                        enableAnalysis = true,
                        enableVideo = false,
                        customAnalyzer = visionAnalyzer,
                        effects = activeEffects
                    )
                }
            }
            UnifiedCameraMode.EXTENSIONS -> {
                concurrentManager.stopConcurrentStream()
                cameraXManager.unbindAll()
                primaryPreviewView?.surfaceProvider?.let { provider ->
                    extensionsManager.bindExtensionUseCase(
                        lifecycleOwner,
                        provider,
                        if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                        selectedExtension
                    )
                }
            }
            UnifiedCameraMode.CONCURRENT -> {
                extensionsManager.unbindAll()
                cameraXManager.unbindAll()
                val backP = primaryPreviewView?.surfaceProvider
                val frontP = frontPreviewView?.surfaceProvider
                if (backP != null && frontP != null) {
                    concurrentManager.startConcurrentStream(
                        lifecycleOwner = lifecycleOwner,
                        backSurfaceProvider = backP,
                        frontSurfaceProvider = frontP,
                        onError = { err ->
                            Toast.makeText(context, "Concurrent: ${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    LaunchedEffect(recordingState) {
        if (recordingState is VideoRecordingState.Finalized) {
            val uri = (recordingState as VideoRecordingState.Finalized).outputUri
            val path = uri.path
            val file = if (path != null) File(path) else null
            if (file != null && file.exists()) {
                val pubUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name)
                lastCapturedUri = pubUri ?: uri
            } else {
                lastCapturedUri = uri
            }
            Toast.makeText(context, "Saved video: $lastCapturedUri", Toast.LENGTH_SHORT).show()
        } else if (recordingState is VideoRecordingState.Error) {
            Toast.makeText(context, (recordingState as VideoRecordingState.Error).message, Toast.LENGTH_LONG).show()
        }
    }

    UnifiedCameraScaffold(
        engineTitle = "CameraX Suite",
        currentMode = currentMode,
        onModeChange = { newMode ->
            if (recordingState is VideoRecordingState.Recording) {
                cameraXManager.stopVideoRecording()
            }
            currentMode = newMode
            if (newMode == UnifiedCameraMode.PRO) {
                showProDrawer = true
            }
        },
        availableModes = listOf(
            UnifiedCameraMode.PHOTO,
            UnifiedCameraMode.VIDEO,
            UnifiedCameraMode.PRO,
            UnifiedCameraMode.EXTENSIONS,
            UnifiedCameraMode.CONCURRENT
        ),
        flashMode = when (flashMode) {
            ImageCapture.FLASH_MODE_ON -> "ON"
            ImageCapture.FLASH_MODE_OFF -> "OFF"
            else -> "AUTO"
        },
        onCycleFlash = {
            cameraXManager.cycleFlashMode()
        },
        onFlipCamera = {
            primaryPreviewView?.surfaceProvider?.let { provider ->
                cameraXManager.toggleCameraFacing(lifecycleOwner, provider)
            }
        },
        recordingState = recordingState,
        onPauseResumeRecording = {
            if (recordingState is VideoRecordingState.Recording) {
                cameraXManager.pauseVideoRecording()
            } else if (recordingState is VideoRecordingState.Paused) {
                cameraXManager.resumeVideoRecording()
            }
        },
        zoomRatio = zoomRatio,
        onZoomChange = { newZoom ->
            cameraXManager.setZoomRatio(newZoom)
        },
        tapFocusOffset = tapFocusOffset,
        onTapToFocus = { offset ->
            tapFocusOffset = offset
            primaryPreviewView?.meteringPointFactory?.let { factory ->
                val point = factory.createPoint(offset.x, offset.y)
                cameraXManager.tapToFocus(point)
            }
        },
        detectedFaces = visionFaces,
        lastCapturedUri = lastCapturedUri,
        onThumbnailClick = {
            lastCapturedUri?.let { uri ->
                Toast.makeText(context, "Last captured: $uri", Toast.LENGTH_SHORT).show()
            }
        },
        onShutterClick = {
            when (currentMode) {
                UnifiedCameraMode.VIDEO -> {
                    if (recordingState is VideoRecordingState.Recording || recordingState is VideoRecordingState.Paused) {
                        cameraXManager.stopVideoRecording()
                    } else {
                        val file = CameraIntentsHelper.createVideoFile(context)
                        cameraXManager.startVideoRecording(file, recordAudio = recordAudio) { uri ->
                            val pubUri = CameraMediaStoreHelper.saveVideoToPublicMovies(context, file, file.name)
                            lastCapturedUri = pubUri ?: uri
                        }
                    }
                }
                UnifiedCameraMode.EXTENSIONS -> {
                    val file = CameraIntentsHelper.createImageFile(context)
                    extensionsManager.takePhoto(
                        file,
                        onSuccess = {
                            lastCapturedFile = file
                            val pubUri = CameraMediaStoreHelper.saveImageToPublicDcim(context, file.readBytes(), file.name)
                            lastCapturedUri = pubUri ?: Uri.fromFile(file)
                            Toast.makeText(context, "Captured with OEM Extension: ${file.name}", Toast.LENGTH_SHORT).show()
                        },
                        onError = { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() }
                    )
                }
                else -> {
                    val file = CameraIntentsHelper.createImageFile(context)
                    cameraXManager.capturePhotoToFile(
                        file,
                        onSuccess = {
                            lastCapturedFile = file
                            val pubUri = CameraMediaStoreHelper.saveImageToPublicDcim(context, file.readBytes(), file.name)
                            lastCapturedUri = pubUri ?: Uri.fromFile(file)
                            Toast.makeText(context, "Captured: ${file.name}", Toast.LENGTH_SHORT).show()
                        },
                        onError = { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() }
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
                onExposureCompChange = {
                    exposureComp = it
                    cameraXManager.setExposureCompensation(it)
                },
                zoomRatio = zoomRatio,
                maxZoomRatio = 10.0f,
                onZoomRatioChange = {
                    cameraXManager.setZoomRatio(it)
                },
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
            // Video Quality Selector Chips in VIDEO mode
            if (currentMode == UnifiedCameraMode.VIDEO) {
                LaunchedEffect(cameraXManager.getCameraInfo(), selectedVideoQuality) {
                    cameraXManager.getCameraInfo()?.let { info ->
                        videoQualityOptions = CameraXVideoQualityHelper.getSupportedVideoQualities(info)
                        val bestQ = CameraXVideoQualityHelper.selectHighestSupportedQuality(info)
                        val res = CameraXVideoQualityHelper.getResolutionForQuality(info, selectedVideoQuality)
                            ?: CameraXVideoQualityHelper.getResolutionForQuality(info, bestQ)
                        selectedQualityResolution = res?.let { "${it.width}x${it.height}" }
                    }
                }
                Surface(
                    modifier = Modifier
                        .padding(top = 64.dp)
                        .wrapContentWidth(),
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                androidx.camera.video.Quality.HIGHEST to "AUTO",
                                androidx.camera.video.Quality.UHD to "4K",
                                androidx.camera.video.Quality.FHD to "1080P",
                                androidx.camera.video.Quality.HD to "720P",
                                androidx.camera.video.Quality.SD to "480P"
                            ).forEach { (quality, label) ->
                                FilterChip(
                                    selected = selectedVideoQualityName == label,
                                    onClick = {
                                        selectedVideoQuality = quality
                                        selectedVideoQualityName = label
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (videoQualityOptions.isNotEmpty() || selectedQualityResolution != null) {
                            Text(
                                text = "Selected=${selectedQualityResolution ?: "Auto"} | " + videoQualityOptions.filter { it.isSupported }.joinToString(" | ") {
                                    "${it.name.substringBefore(" ")}:${it.resolution?.let { r -> "${r.width}x${r.height}" } ?: "?"}"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            // CameraEffect (GL Shader & Timestamp Watermark) selector in PHOTO mode
            if (currentMode == UnifiedCameraMode.PHOTO) {
                Surface(
                    modifier = Modifier.padding(top = 64.dp),
                    color = Color.Black.copy(alpha = 0.70f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("NONE" to "No FX", "SHADER" to "GL Sepia", "WATERMARK" to "Watermark").forEach { (key, label) ->
                            FilterChip(
                                selected = selectedEffectMode == key,
                                onClick = { selectedEffectMode = key },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Dual Concurrent Camera status banner
            if (currentMode == UnifiedCameraMode.CONCURRENT) {
                Surface(
                    modifier = Modifier.padding(top = 64.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = when (val cs = concurrentState) {
                            is ConcurrentCameraState.Supported -> "Dual Concurrent Supported (${cs.concurrentCombinationsCount} combos)"
                            is ConcurrentCameraState.CheckingSupport -> "Checking Dual Camera support..."
                            is ConcurrentCameraState.Streaming -> "Dual Front + Back Streaming Active"
                            is ConcurrentCameraState.Unsupported -> "Dual Unsupported: ${cs.reason}"
                            is ConcurrentCameraState.Error -> "Dual Error: ${cs.message}"
                            ConcurrentCameraState.Idle -> "Initializing Dual Camera..."
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Live Image Analysis HUD & Camera2 Interop Controls in PRO mode
            if (currentMode == UnifiedCameraMode.PRO) {
                Surface(
                    modifier = Modifier
                        .padding(top = 64.dp, start = 16.dp, end = 16.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("CameraX Vision AI & Interop", style = MaterialTheme.typography.labelMedium, color = Color.Yellow)
                        Text("FPS: ${String.format("%.1f", analysisStats.fps)} | Luma: ${String.format("%.1f", analysisStats.averageLuminance)}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        visionDetectionText?.let {
                            Text(it, color = Color.Green, style = MaterialTheme.typography.bodySmall)
                        }
                        interopSummary?.let {
                            Text(it, color = Color.Cyan, style = MaterialTheme.typography.labelSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = { cameraXManager.toggleTorch() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text(if (torchEnabled) "Torch Off" else "Torch On", color = Color.White) }
                            OutlinedButton(
                                onClick = {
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
                                            setCaptureRequestOption(
                                                CaptureRequest.CONTROL_AWB_MODE,
                                                CameraMetadata.CONTROL_AWB_MODE_AUTO
                                            )
                                        }
                                        interopSummary = "ID=$camId HW=$hw Rot=${orient}° ISO=$iso Exp=$exp"
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("Interop", color = Color.White) }
                            OutlinedButton(
                                onClick = {
                                    cameraXManager.getCameraControl()?.let { ctrl ->
                                        CameraXCamera2InteropHelper.setManualExposure(ctrl, 10_000_000L, 400)
                                        CameraXCamera2InteropHelper.setManualFocusDistance(ctrl, 2.0f)
                                        interopSummary = "Manual Exp=10ms ISO=400 Focus=2.0D"
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("Manual", color = Color.White) }
                            OutlinedButton(
                                onClick = {
                                    cameraXManager.getCameraControl()?.let { ctrl ->
                                        CameraXCamera2InteropHelper.clearAllCamera2Settings(ctrl)
                                        cameraXManager.setTorch(false)
                                        interopSummary = "Cleared Camera2 interop"
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("Reset", color = Color.White) }
                            OutlinedButton(
                                onClick = {
                                    cameraXManager.capturePhotoToMemory(
                                        onSuccess = { proxy ->
                                            val w = proxy.width
                                            val h = proxy.height
                                            proxy.close()
                                            Toast.makeText(context, "In-memory ImageProxy: ${w}x${h}", Toast.LENGTH_SHORT).show()
                                        },
                                        onError = { e ->
                                            Toast.makeText(context, "Mem capture err: ${e.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("MemSnap", color = Color.White) }
                        }
                    }
                }
            }

            // OEM Extensions Filter Bar
            if (currentMode == UnifiedCameraMode.EXTENSIONS) {
                Surface(
                    modifier = Modifier
                        .padding(top = 64.dp)
                        .wrapContentWidth(),
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(modifier = Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = selectedExtension == ExtensionMode.NONE,
                            onClick = { selectedExtension = ExtensionMode.NONE },
                            label = { Text("None") }
                        )
                        FilterChip(
                            selected = selectedExtension == ExtensionMode.HDR,
                            onClick = { selectedExtension = ExtensionMode.HDR },
                            enabled = availableExtensions.isHdrAvailable,
                            label = { Text("HDR") }
                        )
                        FilterChip(
                            selected = selectedExtension == ExtensionMode.NIGHT,
                            onClick = { selectedExtension = ExtensionMode.NIGHT },
                            enabled = availableExtensions.isNightAvailable,
                            label = { Text("Night") }
                        )
                        FilterChip(
                            selected = selectedExtension == ExtensionMode.BOKEH,
                            onClick = { selectedExtension = ExtensionMode.BOKEH },
                            enabled = availableExtensions.isBokeAvailable,
                            label = { Text("Bokeh") }
                        )
                        FilterChip(
                            selected = selectedExtension == ExtensionMode.FACE_RETOUCH,
                            onClick = { selectedExtension = ExtensionMode.FACE_RETOUCH },
                            enabled = availableExtensions.isFaceRetouchAvailable,
                            label = { Text("Retouch") }
                        )
                        OutlinedButton(
                            onClick = {
                                extensionsManager.querySupportedExtensions(
                                    if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_FRONT_CAMERA
                                    else CameraSelector.DEFAULT_BACK_CAMERA
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text("Requery", color = Color.White) }
                    }
                }
            }
        },
        previewContent = {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }.also {
                            primaryPreviewView = it
                            when (currentMode) {
                                UnifiedCameraMode.PHOTO -> cameraXManager.bindUseCases(lifecycleOwner, it.surfaceProvider, enableAnalysis = false, enableVideo = false, effects = activeEffects)
                                UnifiedCameraMode.VIDEO -> cameraXManager.bindUseCases(lifecycleOwner, it.surfaceProvider, enableAnalysis = false, enableVideo = true, effects = activeEffects)
                                UnifiedCameraMode.PRO -> cameraXManager.bindUseCases(lifecycleOwner, it.surfaceProvider, enableAnalysis = true, enableVideo = false, effects = activeEffects)
                                UnifiedCameraMode.EXTENSIONS -> extensionsManager.bindExtensionUseCase(
                                    lifecycleOwner,
                                    it.surfaceProvider,
                                    if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                                    selectedExtension
                                )
                                UnifiedCameraMode.CONCURRENT -> {
                                    frontPreviewView?.surfaceProvider?.let { fp ->
                                        concurrentManager.startConcurrentStream(lifecycleOwner, it.surfaceProvider, fp)
                                    }
                                }
                            }
                        }
                    }
                )
                if (currentMode == UnifiedCameraMode.CONCURRENT) {
                    AndroidView(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 140.dp)
                            .size(width = 130.dp, height = 180.dp),
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            }.also { fpv ->
                                frontPreviewView = fpv
                                primaryPreviewView?.surfaceProvider?.let { bp ->
                                    concurrentManager.startConcurrentStream(lifecycleOwner, bp, fpv.surfaceProvider)
                                }
                            }
                        }
                    )
                }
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
