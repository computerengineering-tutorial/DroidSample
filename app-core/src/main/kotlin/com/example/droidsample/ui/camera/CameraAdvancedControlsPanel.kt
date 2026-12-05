@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.droidsample.ui.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionCharacteristics
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.ExifInterface
import android.os.Build
import android.view.Surface
import android.graphics.SurfaceTexture
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.droidsample.camera.*
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

/** Navigation tabs available inside [CameraAdvancedControlsDialog]. */
private enum class AdvancedPanelSection(val label: String) {
    CAMERA2("Camera2 Lab"),
    EXIF("EXIF & Media"),
    CAMERAX("CameraX & Audio"),
    LEGACY_NDK("Legacy & NDK")
}

/**
 * Full-screen modal lab panel exposing advanced Camera2 diagnostics, EXIF & MediaStore tools,
 * CameraX Audio VU / GL shader configurators, and Legacy Camera1 / NDK utilities.
 */
@Composable
fun CameraAdvancedControlsDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            CameraAdvancedControlsPanel(onClose = onDismiss)
        }
    }
}

/**
 * Tabbed advanced camera controls and diagnostics lab panel.
 */
@Composable
fun CameraAdvancedControlsPanel(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableStateOf(AdvancedPanelSection.CAMERA2) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Science, contentDescription = null)
                        Text("Advanced Camera Lab")
                    }
                },
                actions = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryScrollableTabRow(selectedTabIndex = selectedSection.ordinal) {
                AdvancedPanelSection.values().forEach { section ->
                    Tab(
                        selected = selectedSection == section,
                        onClick = { selectedSection = section },
                        text = { Text(section.label) }
                    )
                }
            }

            when (selectedSection) {
                AdvancedPanelSection.CAMERA2 -> Camera2AdvancedLabTab()
                AdvancedPanelSection.EXIF -> ExifAndMediaStoreLabTab()
                AdvancedPanelSection.CAMERAX -> CameraXAudioAndShaderLabTab()
                AdvancedPanelSection.LEGACY_NDK -> LegacyAndNdkLabTab()
            }
        }
    }
}

/** Camera2 lab tab for inspecting camera IDs, availability/torch state, and capabilities. */
@Composable
private fun Camera2AdvancedLabTab() {
    val context = LocalContext.current
    val cameraManager = remember { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    val cameraIds = remember {
        try {
            cameraManager.cameraIdList.toList()
        } catch (_: Exception) {
            emptyList()
        }
    }
    var selectedId by remember { mutableStateOf(cameraIds.firstOrNull() ?: "0") }

    // Live observer state
    val availabilityMap = remember { mutableStateMapOf<String, Boolean>() }
    val torchStateMap = remember { mutableStateMapOf<String, String>() }

    DisposableEffect(cameraManager) {
        val handle = Camera2ManagerDiagnostics.registerObservers(
            cameraManager = cameraManager,
            executor = ContextCompat.getMainExecutor(context),
            onAvailabilityChanged = { id, available ->
                availabilityMap[id] = available
            },
            onTorchChanged = { id, enabled, level ->
                torchStateMap[id] = if (enabled) "ON (level=${level ?: 1})" else "OFF"
            }
        )
        onDispose { handle.close() }
    }

    val chars = remember(selectedId) {
        try {
            cameraManager.getCameraCharacteristics(selectedId)
        } catch (_: Exception) {
            null
        }
    }

    val torchDetails = remember(selectedId) {
        Camera2ManagerDiagnostics.queryTorchStrengthDetails(cameraManager, selectedId)
    }
    var torchSlider by remember(selectedId) { mutableIntStateOf(torchDetails.currentLevel) }

    val charReport = remember(selectedId) {
        Camera2CharacteristicsInspector.inspectCamera(context, selectedId)
    }
    val concurrentCombos = remember {
        Camera2ManagerDiagnostics.getConcurrentCameraCombinations(cameraManager)
    }
    val concurrentEmptySupported = remember {
        Camera2ManagerDiagnostics.isConcurrentSessionSupported(cameraManager, emptyMap())
    }
    val extSummary = remember(selectedId) {
        Camera2ManagerDiagnostics.queryExtensionModesSummary(cameraManager, selectedId)
    }
    val setupReport = remember(selectedId) {
        Camera2ManagerDiagnostics.inspectCameraDeviceSetup(cameraManager, selectedId, null)
    }

    var dngReaderCheck by remember { mutableStateOf<String?>(null) }
    var highSpeedStatus by remember { mutableStateOf<String?>(null) }
    var multiCamProbeStatus by remember { mutableStateOf<String?>(null) }
    var ispAeLock by remember { mutableStateOf(false) }
    var ispAwbLock by remember { mutableStateOf(false) }
    var ispNrMode by remember { mutableIntStateOf(CameraMetadata.NOISE_REDUCTION_MODE_FAST) }
    var ispProbeStatus by remember { mutableStateOf<String?>(null) }
    var fwExtStatus by remember { mutableStateOf<String?>(null) }
    var codecPipelineStatus by remember { mutableStateOf("Idle") }
    var activeCodecPipeline by remember { mutableStateOf<Camera2MediaCodecPipeline?>(null) }
    var codecTempFile by remember { mutableStateOf<File?>(null) }
    var isCodecRecording by remember { mutableStateOf(false) }
    var isCodecPaused by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            activeCodecPipeline?.release()
            activeCodecPipeline = null
            codecTempFile?.delete()
            codecTempFile = null
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cameraIds.forEach { id ->
                    FilterChip(
                        selected = selectedId == id,
                        onClick = { selectedId = id },
                        label = { Text("Cam $id") }
                    )
                }
            }
        }

        item {
            LabCard("Live CameraManager Observers") {
                Text("Availability: ${availabilityMap.entries.joinToString { "${it.key}=${if (it.value) "Avail" else "Busy"}" }.ifEmpty { "Waiting..." }}")
                Text("Torch Events: ${torchStateMap.entries.joinToString { "${it.key}:${it.value}" }.ifEmpty { "None yet" }}")
                Text("Concurrent Combos: ${concurrentCombos.size} (empty check=$concurrentEmptySupported)")
            }
        }

        item {
            LabCard("Torch Strength & DeviceSetup (API 33+/35+)") {
                Text("Has Flash: ${torchDetails.hasFlashUnit} | Multi-level: ${torchDetails.isStrengthControlSupported}")
                Text("Current: ${Camera2ManagerDiagnostics.getTorchStrengthSafe(cameraManager, selectedId) ?: 0} | Default: ${torchDetails.defaultTorchLevel} | Max: ${torchDetails.maxTorchLevel}")
                if (torchDetails.singleFlashMaxLevel != null || torchDetails.torchModeMaxLevel != null) {
                    Text("API 35 SingleMax=${torchDetails.singleFlashMaxLevel}, TorchMax=${torchDetails.torchModeMaxLevel}")
                }
                if (torchDetails.hasFlashUnit) {
                    Slider(
                        value = torchSlider.toFloat(),
                        onValueChange = { level ->
                            val intLevel = level.toInt()
                            torchSlider = intLevel
                            Camera2ManagerDiagnostics.setTorchWithStrengthSafe(cameraManager, selectedId, intLevel)
                        },
                        valueRange = 0f..torchDetails.maxTorchLevel.coerceAtLeast(1).toFloat(),
                        steps = (torchDetails.maxTorchLevel - 1).coerceAtLeast(0)
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text("CameraDeviceSetup (API 35+): supported=${setupReport.isSupported}, setupId=${setupReport.setupId ?: "N/A"}, previewTemplate=${setupReport.previewTemplateCreated}, sessionSupported=${setupReport.sessionConfigSupported}, sessionKeys=${setupReport.sessionCharacteristicsKeyCount}")
            }
        }

        if (chars != null && charReport != null) {
            item {
                val nrModes = remember(selectedId) {
                    Camera2IspModesHelper.getSupportedNoiseReductionModes(chars)
                }
                val aeLockSupported = remember(selectedId) {
                    Camera2IspModesHelper.isAeLockSupported(chars)
                }
                val awbLockSupported = remember(selectedId) {
                    Camera2IspModesHelper.isAwbLockSupported(chars)
                }
                LabCard("Characteristics & ISP Capabilities") {
                    Text("Total Keys: ${charReport.totalCharacteristicsKeys} | Req Keys: ${charReport.availableCaptureRequestKeys.size} | Res Keys: ${charReport.availableCaptureResultKeys.size}")
                    Text("Session Keys: ${charReport.availableSessionKeys.size} | Physical Req Keys: ${charReport.availablePhysicalCameraRequestKeys.size}")
                    Text("Recommended Maps: Preview=${charReport.hasRecommendedPreviewMap}, Record=${charReport.hasRecommendedRecordMap}, Snap=${charReport.hasRecommendedSnapshotMap}")
                    Text("Zoom Range: ${charReport.zoomRatioRange} | AutoFraming=${charReport.isAutoFramingAvailable} | LowLight=${charReport.lowLightBoostLuminanceRange}")
                    Text("OIS=${Camera2IspModesHelper.isOisSupported(chars)}, EIS=${Camera2IspModesHelper.isVideoStabilizationSupported(chars)}, PreviewStab=${Camera2IspModesHelper.isPreviewStabilizationSupported(chars)}")
                    Text("DistortionCorr=${Camera2IspModesHelper.isDistortionCorrectionSupported(chars)} (${Camera2IspModesHelper.getSupportedDistortionCorrectionModes(chars).size} modes)")
                    Text("AE Lock=$aeLockSupported, AWB Lock=$awbLockSupported")
                    Text("Color Effects=${Camera2IspModesHelper.getSupportedColorEffects(chars).size}, NR=${nrModes.size}, Edge=${Camera2IspModesHelper.getSupportedEdgeModes(chars).size}, Antibanding=${Camera2IspModesHelper.getSupportedAntibandingModes(chars).size}")
                    Text("Mono Effect Supported=${Camera2IspModesHelper.isColorEffectSupported(chars, CameraCharacteristics.CONTROL_EFFECT_MODE_MONO)}")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = ispAeLock,
                            onClick = { ispAeLock = !ispAeLock },
                            enabled = aeLockSupported,
                            label = { Text("AE Lock") }
                        )
                        FilterChip(
                            selected = ispAwbLock,
                            onClick = { ispAwbLock = !ispAwbLock },
                            enabled = awbLockSupported,
                            label = { Text("AWB Lock") }
                        )
                        nrModes.forEach { mode ->
                            val label = when (mode) {
                                CameraMetadata.NOISE_REDUCTION_MODE_OFF -> "NR:OFF"
                                CameraMetadata.NOISE_REDUCTION_MODE_FAST -> "NR:FAST"
                                CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY -> "NR:HQ"
                                else -> "NR:$mode"
                            }
                            FilterChip(
                                selected = ispNrMode == mode,
                                onClick = { ispNrMode = mode },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                cameraManager.openCamera(
                                    selectedId,
                                    ContextCompat.getMainExecutor(context),
                                    object : CameraDevice.StateCallback() {
                                        override fun onOpened(device: CameraDevice) {
                                            try {
                                                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                                                Camera2IspModesHelper.setNoiseReductionMode(builder, ispNrMode)
                                                Camera2IspModesHelper.setAeLock(builder, ispAeLock)
                                                Camera2IspModesHelper.setAwbLock(builder, ispAwbLock)
                                                val built = builder.build()
                                                ispProbeStatus = "ISP Request built: NR=${built.get(CaptureRequest.NOISE_REDUCTION_MODE)}, AE_LOCK=${built.get(CaptureRequest.CONTROL_AE_LOCK)}, AWB_LOCK=${built.get(CaptureRequest.CONTROL_AWB_LOCK)}"
                                            } catch (e: Exception) {
                                                ispProbeStatus = "ISP request error: ${e.message}"
                                            } finally {
                                                device.close()
                                            }
                                        }
                                        override fun onDisconnected(device: CameraDevice) {
                                            device.close()
                                            ispProbeStatus = "Device disconnected"
                                        }
                                        override fun onError(device: CameraDevice, error: Int) {
                                            device.close()
                                            ispProbeStatus = "ISP probe error=$error"
                                        }
                                    }
                                )
                            } catch (e: SecurityException) {
                                ispProbeStatus = "Camera permission needed: ${e.message}"
                            } catch (e: Exception) {
                                ispProbeStatus = "ISP probe failed: ${e.message}"
                            }
                        }
                    ) {
                        Text("Apply ISP Modes to CaptureRequest")
                    }
                    ispProbeStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }

            item {
                val isRaw = Camera2DngHelper.isRawSupported(chars)
                val rawSizes = Camera2DngHelper.getRawOutputSizes(chars)
                val isHighSpeed = Camera2HighSpeedManager.isHighSpeedSupported(chars)
                val hsConfigs = Camera2HighSpeedManager.queryHighSpeedConfigs(chars)
                val hsSizes = Camera2HighSpeedManager.queryHighSpeedSizes(chars)
                val optimalHs = Camera2HighSpeedManager.selectOptimalHighSpeedConfig(chars, 240)
                val firstHsFps = hsSizes.firstOrNull()?.let { Camera2HighSpeedManager.queryHighSpeedFpsRanges(chars, it) } ?: emptyList()

                LabCard("RAW DNG, High-Speed & Face Detection") {
                    Text("RAW Supported: $isRaw | Sizes: ${rawSizes.take(3).joinToString { "${it.width}x${it.height}" }.ifEmpty { "None" }}")
                    Text("Exif Orientation (90°): ${Camera2DngHelper.degreesToExifOrientation(90)}")
                    Button(
                        onClick = {
                            val reader = Camera2DngHelper.createRawImageReader(chars)
                            dngReaderCheck = if (reader != null) {
                                val info = "${reader.width}x${reader.height} fmt=${reader.imageFormat}"
                                reader.close()
                                "Created & closed RAW ImageReader ($info)"
                            } else {
                                "RAW ImageReader unavailable on this camera"
                            }
                        },
                        enabled = isRaw
                    ) {
                        Text("Probe RAW ImageReader")
                    }
                    dngReaderCheck?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Text("High-Speed Supported: $isHighSpeed | Configs: ${hsConfigs.size} | Sizes: ${hsSizes.size} | First FPS Ranges: ${firstHsFps.size}")
                    Text("Optimal HS: ${optimalHs?.let { "${it.size.width}x${it.size.height} @ ${it.fpsRange}" } ?: "None"}")
                    OutlinedButton(
                        onClick = {
                            if (!isHighSpeed || optimalHs == null) {
                                highSpeedStatus = "High-speed not supported on Cam $selectedId"
                                return@OutlinedButton
                            }
                            try {
                                cameraManager.openCamera(
                                    selectedId,
                                    ContextCompat.getMainExecutor(context),
                                    object : CameraDevice.StateCallback() {
                                        override fun onOpened(device: CameraDevice) {
                                            val st = SurfaceTexture(0).apply {
                                                setDefaultBufferSize(optimalHs.size.width, optimalHs.size.height)
                                            }
                                            val surf = Surface(st)
                                            Camera2HighSpeedManager.startHighSpeedSession(
                                                device = device,
                                                surfaces = listOf(surf),
                                                targetFpsRange = optimalHs.fpsRange,
                                                onSessionReady = { session, reqList ->
                                                    highSpeedStatus = "HS Session Ready (${reqList.size} burst requests)"
                                                    session.close()
                                                    device.close()
                                                    surf.release()
                                                    st.release()
                                                },
                                                onError = { err ->
                                                    highSpeedStatus = "HS Error: ${err.message}"
                                                    device.close()
                                                    surf.release()
                                                    st.release()
                                                }
                                            )
                                        }
                                        override fun onDisconnected(device: CameraDevice) {
                                            device.close()
                                            highSpeedStatus = "Device disconnected"
                                        }
                                        override fun onError(device: CameraDevice, error: Int) {
                                            device.close()
                                            highSpeedStatus = "Open error=$error"
                                        }
                                    }
                                )
                            } catch (e: SecurityException) {
                                highSpeedStatus = "Camera permission needed: ${e.message}"
                            } catch (e: Exception) {
                                highSpeedStatus = "Probe failed: ${e.message}"
                            }
                        },
                        enabled = isHighSpeed && optimalHs != null
                    ) {
                        Text("Probe High-Speed Session")
                    }
                    highSpeedStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text("Face Detection: ${Camera2FaceDetectionHelper.isFaceDetectionSupported(chars)} (max=${Camera2FaceDetectionHelper.getMaxFaceCount(chars)})")
                }
            }

            item {
                val isLogical = Camera2MultiCameraHelper.isLogicalMultiCamera(chars)
                val physicals = Camera2MultiCameraHelper.queryPhysicalCameras(cameraManager, selectedId)
                val fwExtensions = Camera2FrameworkExtensions.getSupportedExtensions(context, selectedId)
                val hdrSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Camera2FrameworkExtensions.isExtensionSupported(context, selectedId, CameraExtensionCharacteristics.EXTENSION_HDR)
                } else {
                    false
                }

                LabCard("Multi-Camera & Framework Extensions") {
                    Text("Logical Multi-Camera: $isLogical | Physical Lenses: ${physicals.size}")
                    physicals.forEach { phys ->
                        Text("  • ID ${phys.id}: focal=${phys.focalLengths}, f/${phys.aperture}")
                    }
                    OutlinedButton(
                        onClick = {
                            val targetPhys = physicals.firstOrNull()?.id ?: selectedId
                            val st = SurfaceTexture(0).apply { setDefaultBufferSize(640, 480) }
                            val surf = Surface(st)
                            var createdSurfaceValid = false
                            try {
                                val outCfg = Camera2MultiCameraHelper.createPhysicalOutputConfiguration(surf, targetPhys)
                                createdSurfaceValid = outCfg.surface?.isValid == true
                                cameraManager.openCamera(
                                    selectedId,
                                    ContextCompat.getMainExecutor(context),
                                    object : CameraDevice.StateCallback() {
                                        override fun onOpened(device: CameraDevice) {
                                            try {
                                                val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                                    device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW, setOf(targetPhys))
                                                } else {
                                                    device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                                                }
                                                Camera2MultiCameraHelper.setPhysicalCameraCaptureKey(
                                                    builder = builder,
                                                    physicalCameraId = targetPhys,
                                                    key = CaptureRequest.CONTROL_AE_MODE,
                                                    value = CaptureRequest.CONTROL_AE_MODE_ON
                                                )
                                                multiCamProbeStatus = "Physical OutputConfig ($outCfg) + Key set for cam $targetPhys"
                                            } catch (e: Exception) {
                                                multiCamProbeStatus = "Physical key probe: ${e.message}"
                                            } finally {
                                                device.close()
                                                surf.release()
                                                st.release()
                                            }
                                        }
                                        override fun onDisconnected(device: CameraDevice) {
                                            device.close()
                                            surf.release()
                                            st.release()
                                        }
                                        override fun onError(device: CameraDevice, error: Int) {
                                            device.close()
                                            surf.release()
                                            st.release()
                                            multiCamProbeStatus = "Physical probe error=$error"
                                        }
                                    }
                                )
                            } catch (e: SecurityException) {
                                surf.release()
                                st.release()
                                multiCamProbeStatus = "Camera permission needed (OutputConfig valid=$createdSurfaceValid)"
                            } catch (e: Exception) {
                                surf.release()
                                st.release()
                                multiCamProbeStatus = "Physical config created (surfaceValid=$createdSurfaceValid): ${e.message}"
                            }
                        }
                    ) {
                        Text("Probe Physical Multi-Cam Config")
                    }
                    multiCamProbeStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Text("Framework Extensions (API 31+): ${fwExtensions.joinToString { Camera2FrameworkExtensions.getExtensionName(it) }.ifEmpty { "None" }}")
                    Text("HDR Supported: $hdrSupported | Diag Summary: ${extSummary.entries.joinToString { "${Camera2FrameworkExtensions.getExtensionName(it.key)}=${it.value}" }.ifEmpty { "N/A" }}")
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                fwExtStatus = "Framework extensions require Android 12 (API 31)+"
                                return@OutlinedButton
                            }
                            val mode = fwExtensions.firstOrNull()
                            if (mode == null) {
                                fwExtStatus = "No framework extensions supported on Cam $selectedId"
                                return@OutlinedButton
                            }
                            val executor = ContextCompat.getMainExecutor(context)
                            try {
                                cameraManager.openCamera(
                                    selectedId,
                                    executor,
                                    object : CameraDevice.StateCallback() {
                                        override fun onOpened(device: CameraDevice) {
                                            val st = SurfaceTexture(0).apply { setDefaultBufferSize(640, 480) }
                                            val surf = Surface(st)
                                            FrameworkExtensionSessionHelper.createSession(
                                                device = device,
                                                extensionMode = mode,
                                                surfaces = listOf(surf),
                                                executor = executor,
                                                onConfigured = { helper ->
                                                    fwExtStatus = "Configured ${Camera2FrameworkExtensions.getExtensionName(helper.extensionMode)} extension session"
                                                    helper.close()
                                                    device.close()
                                                    surf.release()
                                                    st.release()
                                                },
                                                onConfigureFailed = { _: CameraExtensionSession ->
                                                    fwExtStatus = "Extension session configure failed"
                                                    device.close()
                                                    surf.release()
                                                    st.release()
                                                },
                                                onError = { err ->
                                                    fwExtStatus = "Extension session error: ${err.message}"
                                                    device.close()
                                                    surf.release()
                                                    st.release()
                                                }
                                            )
                                        }
                                        override fun onDisconnected(device: CameraDevice) {
                                            device.close()
                                            fwExtStatus = "Device disconnected"
                                        }
                                        override fun onError(device: CameraDevice, error: Int) {
                                            device.close()
                                            fwExtStatus = "Open error=$error"
                                        }
                                    }
                                )
                            } catch (e: SecurityException) {
                                fwExtStatus = "Camera permission needed: ${e.message}"
                            } catch (e: Exception) {
                                fwExtStatus = "Extension probe failed: ${e.message}"
                            }
                        },
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && fwExtensions.isNotEmpty()
                    ) {
                        Text("Probe Framework Extension Session")
                    }
                    fwExtStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }

            item {
                LabCard("Camera2 MediaCodec Pipeline Probe") {
                    Text("Status: $codecPipelineStatus")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val pipeline = Camera2MediaCodecPipeline(width = 1280, height = 720, enableAudio = false)
                                try {
                                    val tempFile = File(context.cacheDir, "probe_codec_${System.currentTimeMillis()}.mp4")
                                    codecTempFile?.delete()
                                    codecTempFile = tempFile
                                    val surface = pipeline.start(
                                        outputFile = tempFile,
                                        onStarted = {
                                            activeCodecPipeline = pipeline
                                            isCodecRecording = true
                                            isCodecPaused = false
                                            codecPipelineStatus = "Recording (surface valid=${pipeline.isRecording()})"
                                        },
                                        onError = { err ->
                                            codecPipelineStatus = "Start error: ${err.message}"
                                            pipeline.release()
                                            tempFile.delete()
                                        }
                                    )
                                    if (!isCodecRecording) {
                                        codecPipelineStatus = "Prepared input surface (valid=${surface.isValid})"
                                    }
                                } catch (e: Exception) {
                                    codecPipelineStatus = "Probe error: ${e.message}"
                                    pipeline.release()
                                }
                            },
                            enabled = !isCodecRecording
                        ) {
                            Text("Start Codec")
                        }
                        OutlinedButton(
                            onClick = {
                                activeCodecPipeline?.let { pipeline ->
                                    pipeline.pause()
                                    isCodecPaused = pipeline.isPaused()
                                    codecPipelineStatus = if (isCodecPaused) "Paused" else "Pause ignored"
                                }
                            },
                            enabled = isCodecRecording && !isCodecPaused
                        ) {
                            Text("Pause")
                        }
                        OutlinedButton(
                            onClick = {
                                activeCodecPipeline?.let { pipeline ->
                                    pipeline.resume()
                                    isCodecPaused = pipeline.isPaused()
                                    codecPipelineStatus = if (!isCodecPaused) "Recording (Resumed)" else "Still paused"
                                }
                            },
                            enabled = isCodecRecording && isCodecPaused
                        ) {
                            Text("Resume")
                        }
                        OutlinedButton(
                            onClick = {
                                val pipeline = activeCodecPipeline ?: return@OutlinedButton
                                pipeline.stop(
                                    onStopped = { saved ->
                                        saved.delete()
                                        activeCodecPipeline = null
                                        isCodecRecording = false
                                        isCodecPaused = false
                                        codecPipelineStatus = "Stopped & finalized"
                                    },
                                    onError = { err ->
                                        pipeline.release()
                                        codecTempFile?.delete()
                                        activeCodecPipeline = null
                                        isCodecRecording = false
                                        isCodecPaused = false
                                        codecPipelineStatus = "Stopped (${err.message})"
                                    }
                                )
                            },
                            enabled = isCodecRecording
                        ) {
                            Text("Stop")
                        }
                    }
                }
            }
        }
    }
}

/** EXIF and MediaStore lab tab for inspecting metadata reports, attributes, and thumbnails. */
@Composable
private fun ExifAndMediaStoreLabTab() {
    val context = LocalContext.current
    var report by remember { mutableStateOf<PlatformExifReport?>(null) }
    var streamReport by remember { mutableStateOf<PlatformExifReport?>(null) }
    var rawAttrInfo by remember { mutableStateOf<String>("Not inspected") }
    var thumbInfo by remember { mutableStateOf<String>("None") }
    var savedUriText by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LabCard("PlatformExifInspector & CameraMediaStoreHelper") {
                Text("JPEG Supported: ${PlatformExifInspector.isMimeTypeSupported("image/jpeg")} | DNG Supported: ${PlatformExifInspector.isMimeTypeSupported("image/x-adobe-dng")}")
                Text("GPS Rational (37.7749): ${CameraExifHelper.toGpsRationalString(37.7749)}")
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = {
                    try {
                        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
                            eraseColor(AndroidColor.DKGRAY)
                        }
                        val tempFile = File(context.cacheDir, "exif_lab_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(tempFile).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                        }
                        CameraExifHelper.writeExif(
                            tempFile.absolutePath,
                            ExifMetadata(
                                make = Build.MANUFACTURER,
                                model = Build.MODEL,
                                iso = 200,
                                fNumber = 1.8,
                                exposureTimeSec = 0.01,
                                focalLengthMm = 24.0,
                                latitude = 37.7749,
                                longitude = -122.4194,
                                altitude = 15.0
                            )
                        )
                        PlatformExifInspector.updateOrientationAndSave(
                            tempFile.absolutePath,
                            ExifInterface.ORIENTATION_ROTATE_90
                        )
                        report = PlatformExifInspector.inspectFile(tempFile)
                        streamReport = tempFile.inputStream().use {
                            PlatformExifInspector.inspectStream(it, exifDataOnly = true)
                        }
                        val (bytes, range) = PlatformExifInspector.readAttributeRawInfo(tempFile, ExifInterface.TAG_MAKE)
                        rawAttrInfo = "TAG_MAKE bytes=${bytes?.size ?: 0}, range=${range?.contentToString() ?: "N/A"}"
                        val thumb = PlatformExifInspector.extractThumbnailBitmap(tempFile)
                        thumbInfo = if (thumb != null) "${thumb.width}x${thumb.height}" else "No embedded thumbnail"

                        val uri = CameraMediaStoreHelper.saveBitmapToPublicDcim(context, bmp, "LAB_${System.currentTimeMillis()}.jpg")
                        savedUriText = uri?.toString() ?: "Saved locally"
                        CameraMediaStoreHelper.triggerMediaScan(context, tempFile.absolutePath, "image/jpeg") { scannedUri ->
                            // Callback received asynchronously
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, "EXIF Lab error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Generate Sample JPEG, Write EXIF & Inspect")
                }
                savedUriText?.let { Text("MediaStore URI: $it", style = MaterialTheme.typography.bodySmall) }
            }
        }

        report?.let { r ->
            item {
                LabCard("PlatformExifReport") {
                    Text("Orientation: ${r.orientationLabel} (${PlatformExifInspector.describeOrientation(r.orientation)})")
                    Text("Device: ${r.make} ${r.model}")
                    Text("Exposure: f/${r.fNumber} | ${r.exposureTimeSec}s | ISO ${r.isoSpeedRatings}")
                    Text("GPS: lat=${r.latitude}, lon=${r.longitude}, alt=${r.altitudeMeters}m (hasTag=${r.hasGpsLatitudeTag})")
                    Text("Stream-only Orientation: ${streamReport?.orientationLabel}")
                    Text("Raw Attr: $rawAttrInfo")
                    Text("Thumbnail: $thumbInfo (hasThumb=${r.hasThumbnail})")
                }
            }
        }
    }
}

/** CameraX lab tab for testing audio VU metering, audio stream settings, shaders, and watermarks. */
@Composable
private fun CameraXAudioAndShaderLabTab() {
    val vuMeter = remember { AudioVuMeter() }
    val vuLevel by vuMeter.currentLevel.collectAsState()
    val audioConfig = remember { CameraXAudioStreamConfig(channelCount = 2, sampleRate = 48000, audioBitrate = 192_000) }
    var testFreqHz by remember { mutableFloatStateOf(440f) }

    var selectedShader by remember { mutableStateOf(ShaderType.GRAYSCALE) }
    var watermarkPos by remember { mutableStateOf(WatermarkPosition.BOTTOM_RIGHT) }
    var includeGps by remember { mutableStateOf(true) }

    val watermarkConfig = remember(watermarkPos, includeGps) {
        WatermarkConfig(
            customText = "DroidSample",
            showTimestamp = true,
            coordinates = if (includeGps) "37.4220, -122.0841" else null,
            position = watermarkPos
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LabCard("AudioVuMeter & CameraXAudioStreamConfig") {
                Text("Stream Config: ${audioConfig.channelCount}ch @ ${audioConfig.sampleRate}Hz (${audioConfig.audioBitrate / 1000} kbps)")
                Text("dBFS: ${String.format("%.1f", vuLevel.decibels)} dB | RMS: ${String.format("%.1f", vuLevel.rms)} | Peak: ${String.format("%.2f", vuLevel.peak)}")
                LinearProgressIndicator(
                    progress = { vuLevel.normalizedRms },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val samples = ShortArray(1024) { i ->
                            (sin(2.0 * Math.PI * testFreqHz * i / audioConfig.sampleRate) * 16000.0).toInt().toShort()
                        }
                        vuMeter.computeFromPcm16(samples)
                    }) {
                        Text("Pulse ShortArray")
                    }
                    OutlinedButton(onClick = {
                        val buf = ByteBuffer.allocateDirect(512).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until 256) {
                            buf.putShort((sin(i * 0.2) * 12000).toInt().toShort())
                        }
                        buf.rewind()
                        vuMeter.computeFromPcm16(buf, 512)
                    }) {
                        Text("Pulse ByteBuffer")
                    }
                    OutlinedButton(onClick = { vuMeter.reset() }) {
                        Text("Reset")
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(onClick = {
                    val bytes = ByteArray(512) { ((it * 17) % 120).toByte() }
                    vuMeter.computeFromPcm16(bytes, 0, bytes.size)
                }) {
                    Text("Pulse ByteArray")
                }
            }
        }

        item {
            LabCard("CameraX GL Shader & Watermark Config") {
                Text("ShaderType: ${selectedShader.name}")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ShaderType.PASSTHROUGH, ShaderType.GRAYSCALE, ShaderType.SEPIA, ShaderType.NEGATIVE).forEach { shader ->
                        FilterChip(
                            selected = selectedShader == shader,
                            onClick = { selectedShader = shader },
                            label = { Text(shader.name) }
                        )
                    }
                }
                Text("Watermark Position: ${watermarkConfig.position.name} | GPS=${watermarkConfig.coordinates != null}")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WatermarkPosition.values().forEach { pos ->
                        FilterChip(
                            selected = watermarkPos == pos,
                            onClick = { watermarkPos = pos },
                            label = { Text(pos.name.take(6)) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeGps, onCheckedChange = { includeGps = it })
                    Text("Include GPS in WatermarkConfig")
                }
                Text(
                    "Effects ready: GlShaderEffect, TimestampWatermarkEffect, GlSurfaceProcessor",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            LabCard("ML Kit Vision Analyzer Hooks") {
                Text(
                    "Hooks available: ${MlKitBarcodeScannerHook::class.java.simpleName}, " +
                        "${MlKitTextRecognizerHook::class.java.simpleName}, " +
                        "${MlKitFaceDetectorHook::class.java.simpleName}"
                )
            }
        }
    }
}

/** Legacy Camera1 and NDK utilities lab tab for shutter-sound checks and histogram diagnostics. */
@Composable
private fun LegacyAndNdkLabTab() {
    var histogram by remember { mutableStateOf<FloatArray?>(null) }
    var binCounts by remember { mutableStateOf<IntArray?>(null) }
    val canDisableShutter = remember { Camera1LegacyFeaturesHelper.canDisableShutterSound(0) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LabCard("Camera1LegacyFeaturesHelper") {
                Text("Can Disable Shutter Sound (Cam 0): $canDisableShutter")
                Button(onClick = {
                    val w = 64
                    val h = 64
                    val nv21 = ByteArray(w * h * 3 / 2) { idx ->
                        if (idx < w * h) ((idx * 4) % 256).toByte() else 128.toByte()
                    }
                    histogram = Camera1LegacyFeaturesHelper.computeNv21Histogram(nv21, w, h)
                    binCounts = Camera1LegacyFeaturesHelper.computeNv21HistogramCounts(nv21, w, h, numBins = 32)
                }) {
                    Text("Compute Sample NV21 Histogram")
                }
                histogram?.let { hist ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    ) {
                        val barW = size.width / hist.size.coerceAtLeast(1)
                        val maxVal = hist.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
                        hist.forEachIndexed { idx, v ->
                            val barH = (v / maxVal) * size.height
                            drawRect(
                                color = Color(0xFF4CAF50),
                                topLeft = Offset(idx * barW, size.height - barH),
                                size = Size((barW - 1f).coerceAtLeast(1f), barH)
                            )
                        }
                    }
                    Text("32-bin total pixel count: ${binCounts?.sum() ?: 0}")
                }
            }
        }

        item {
            LabCard("NDK Camera Constants & DTOs") {
                val sampleErr = NdkCameraConstants.getErrorMessage(NdkCameraConstants.ACAMERA_ERROR_CAMERA_DISCONNECTED)
                val sampleStats = NdkCaptureStats(
                    fps = 30.0f,
                    frameCount = 120L,
                    lastIso = 100,
                    lastExposureDurationNs = 16_000_000L,
                    faceRectangles = listOf(NdkFaceRect(10, 20, 110, 120, 95))
                )
                val sampleSettings = NdkCameraControlSettings()
                val holder = NativeMetadataHolder()
                Text("Sample Error: $sampleErr")
                Text("NdkCaptureStats: fps=${sampleStats.fps}, faces=${sampleStats.faceRectangles.size}")
                Text("NdkCameraControlSettings: aeMode=${sampleSettings.aeMode}, zoom=${sampleSettings.zoomRatio}")
                Text("NativeMetadataHolder: physicalIds=${holder.physicalCameraIds.size}, facing=${holder.facing}")
            }
        }
    }
}

/** Reusable titled card container used across the advanced camera lab tabs. */
@Composable
private fun LabCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
