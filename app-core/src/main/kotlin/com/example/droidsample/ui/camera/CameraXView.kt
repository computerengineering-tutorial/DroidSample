package com.example.droidsample.ui.camera

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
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
    val availableExtensions by extensionsManager.availableExtensions.collectAsState()

    val lensFacing by cameraXManager.lensFacing.collectAsState()
    val flashMode by cameraXManager.flashMode.collectAsState()
    val torchEnabled by cameraXManager.torchEnabled.collectAsState()
    val zoomRatio by cameraXManager.zoomRatio.collectAsState()
    val analysisStats by cameraXManager.analysisStats.collectAsState()
    val recordingState by cameraXManager.recordingState.collectAsState()
    val concurrentState by concurrentManager.state.collectAsState()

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

    // React to mode changes
    LaunchedEffect(currentMode, selectedExtension, selectedVideoQuality) {
        when (currentMode) {
            UnifiedCameraMode.PHOTO -> {
                concurrentManager.stopConcurrentStream()
                extensionsManager.unbindAll()
                primaryPreviewView?.surfaceProvider?.let {
                    cameraXManager.bindUseCases(lifecycleOwner, it, enableAnalysis = false, enableVideo = false)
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
                        videoQuality = selectedVideoQuality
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
                        customAnalyzer = visionAnalyzer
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
            UnifiedCameraMode.EXTENSIONS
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
                Surface(
                    modifier = Modifier
                        .padding(top = 64.dp)
                        .wrapContentWidth(),
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(modifier = Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                }
            }

            // Live Image Analysis HUD in PRO mode
            if (currentMode == UnifiedCameraMode.PRO) {
                Surface(
                    modifier = Modifier
                        .padding(top = 64.dp, start = 16.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("CameraX Vision AI", style = MaterialTheme.typography.labelMedium, color = Color.Yellow)
                        Text("FPS: ${String.format("%.1f", analysisStats.fps)}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        Text("Luminance: ${String.format("%.1f", analysisStats.averageLuminance)}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        visionDetectionText?.let {
                            Text(it, color = Color.Green, style = MaterialTheme.typography.bodySmall)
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
                    }
                }
            }
        },
        previewContent = {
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
                            UnifiedCameraMode.PHOTO -> cameraXManager.bindUseCases(lifecycleOwner, it.surfaceProvider, enableAnalysis = false, enableVideo = false)
                            UnifiedCameraMode.VIDEO -> cameraXManager.bindUseCases(lifecycleOwner, it.surfaceProvider, enableAnalysis = false, enableVideo = true)
                            UnifiedCameraMode.PRO -> cameraXManager.bindUseCases(lifecycleOwner, it.surfaceProvider, enableAnalysis = true, enableVideo = false)
                            UnifiedCameraMode.EXTENSIONS -> extensionsManager.bindExtensionUseCase(
                                lifecycleOwner,
                                it.surfaceProvider,
                                if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                                selectedExtension
                            )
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
