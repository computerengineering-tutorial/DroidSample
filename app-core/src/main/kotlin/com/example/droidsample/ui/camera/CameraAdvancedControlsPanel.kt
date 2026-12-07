@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.droidsample.ui.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.SurfaceTexture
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
import android.view.SurfaceView
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.droidsample.camera.AudioVuMeter
import com.example.droidsample.camera.Camera1LegacyFeaturesHelper
import com.example.droidsample.camera.Camera2CharacteristicsInspector
import com.example.droidsample.camera.Camera2DngHelper
import com.example.droidsample.camera.Camera2FaceDetectionHelper
import com.example.droidsample.camera.Camera2FrameworkExtensions
import com.example.droidsample.camera.Camera2HighSpeedManager
import com.example.droidsample.camera.Camera2IspModesHelper
import com.example.droidsample.camera.Camera2ManagerDiagnostics
import com.example.droidsample.camera.Camera2MediaCodecPipeline
import com.example.droidsample.camera.Camera2MultiCameraHelper
import com.example.droidsample.camera.CameraExifHelper
import com.example.droidsample.camera.CameraMediaStoreHelper
import com.example.droidsample.camera.CameraXAudioStreamConfig
import com.example.droidsample.camera.ExifMetadata
import com.example.droidsample.camera.FboOffscreenResult
import com.example.droidsample.camera.FrameworkExtensionSessionHelper
import com.example.droidsample.camera.GlCapabilitiesSnapshot
import com.example.droidsample.camera.GlPipelineLab
import com.example.droidsample.camera.HighSpeedConfig
import com.example.droidsample.camera.ImageWriterProbeResult
import com.example.droidsample.camera.MatrixTransformReport
import com.example.droidsample.camera.MlKitBarcodeScannerHook
import com.example.droidsample.camera.MlKitFaceDetectorHook
import com.example.droidsample.camera.MlKitTextRecognizerHook
import com.example.droidsample.camera.NativeMetadataHolder
import com.example.droidsample.camera.NdkCameraConstants
import com.example.droidsample.camera.NdkCameraControlSettings
import com.example.droidsample.camera.NdkCaptureStats
import com.example.droidsample.camera.NdkFaceRect
import com.example.droidsample.camera.PlatformExifInspector
import com.example.droidsample.camera.PlatformExifReport
import com.example.droidsample.camera.ShaderType
import com.example.droidsample.camera.SurfaceViewConfigReport
import com.example.droidsample.camera.WatermarkConfig
import com.example.droidsample.camera.WatermarkPosition
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.sin

/**
 * Navigation tabs available inside [CameraAdvancedControlsDialog].
 *
 * @property label Tab display title.
 */
private enum class AdvancedPanelSection(val label: String) {
    /** Camera2 diagnostics, ISP controls, RAW/DNG, multi-camera, and MediaCodec probes. */
    CAMERA2("Camera2 Lab"),

    /** EXIF inspection and MediaStore utilities. */
    EXIF("EXIF & Media"),

    /** Audio VU meter, GL shaders, watermarks, and ML Kit hooks. */
    CAMERAX("CameraX & Audio"),

    /** Legacy Camera1 NV21 histogram and NDK DTO/constant checks. */
    LEGACY_NDK("Legacy & NDK"),
}

/**
 * Full-screen modal lab panel exposing advanced Camera2 diagnostics, EXIF & MediaStore tools,
 * CameraX Audio VU / GL shader configurators, and Legacy Camera1 / NDK utilities.
 */
@Composable
fun CameraAdvancedControlsDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
    modifier: Modifier = Modifier,
) {
    var selectedSection by remember { mutableStateOf(AdvancedPanelSection.CAMERA2) }
    val tabs = remember { AdvancedPanelSection.entries.map { LabTab(title = it.label) } }

    DroidLabScaffold(
        title = "Advanced Camera Lab",
        subtitle = selectedSection.label,
        onBack = onClose,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedSection.ordinal,
        onSelectTab = { selectedSection = AdvancedPanelSection.entries[it] },
        actions = { IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close") } },
    ) {
        when (selectedSection) {
            AdvancedPanelSection.CAMERA2 -> Camera2AdvancedLabTab()
            AdvancedPanelSection.EXIF -> ExifAndMediaStoreLabTab()
            AdvancedPanelSection.CAMERAX -> CameraXAudioAndShaderLabTab()
            AdvancedPanelSection.LEGACY_NDK -> LegacyAndNdkLabTab()
        }
    }
}

/**
 * Camera2 lab tab for inspecting camera IDs, availability/torch observers, ISP capabilities,
 * RAW DNG, high-speed sessions, multi-camera subsystems, framework extensions, and MediaCodec pipelines.
 */
@Composable
private fun Camera2AdvancedLabTab() {
    val context = LocalContext.current
    val cameraManager = remember { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    val cameraIds = remember { runCatching { cameraManager.cameraIdList.toList() }.getOrDefault(emptyList()) }
    var selectedId by remember { mutableStateOf(cameraIds.firstOrNull() ?: "0") }

    val availabilityMap = remember { mutableStateMapOf<String, Boolean>() }
    val torchStateMap = remember { mutableStateMapOf<String, String>() }

    DisposableEffect(cameraManager) {
        val handle = Camera2ManagerDiagnostics.registerObservers(
            cameraManager = cameraManager,
            executor = ContextCompat.getMainExecutor(context),
            onAvailabilityChanged = { id, available -> availabilityMap[id] = available },
            onTorchChanged = { id, enabled, level -> torchStateMap[id] = if (enabled) "ON (level=${level ?: 1})" else "OFF" },
        )
        onDispose { handle.close() }
    }

    val chars = remember(selectedId) { runCatching { cameraManager.getCameraCharacteristics(selectedId) }.getOrNull() }
    val torchDetails = remember(selectedId) { Camera2ManagerDiagnostics.queryTorchStrengthDetails(cameraManager, selectedId) }
    var torchSlider by remember(selectedId) { mutableIntStateOf(torchDetails.currentLevel) }
    val charReport = remember(selectedId) { Camera2CharacteristicsInspector.inspectCamera(context, selectedId) }
    val concurrentCombos = remember { Camera2ManagerDiagnostics.getConcurrentCameraCombinations(cameraManager) }
    val concurrentEmptySupported = remember { Camera2ManagerDiagnostics.isConcurrentSessionSupported(cameraManager, emptyMap()) }
    val extSummary = remember(selectedId) { Camera2ManagerDiagnostics.queryExtensionModesSummary(cameraManager, selectedId) }
    val setupReport = remember(selectedId) { Camera2ManagerDiagnostics.inspectCameraDeviceSetup(cameraManager, selectedId, null) }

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

    LabTabPage {
        if (cameraIds.isNotEmpty()) {
            item { LabChipSelector(cameraIds, selectedId, { selectedId = it }, { "Cam $it" }, scrollable = true) }
        }

        item {
            LabMetricCard(
                title = "Camera2 Lab Telemetry",
                icon = Icons.Default.Sensors,
                metrics = listOf(
                    LabMetric("Camera ID", "Cam $selectedId", Icons.Default.CameraAlt, LabTone.PRIMARY),
                    LabMetric("Concurrent", "${concurrentCombos.size} combos", Icons.Default.Sensors, LabTone.INFO),
                    LabMetric("Torch Max", "${torchDetails.maxTorchLevel}", Icons.Default.FlashOn, if (torchDetails.hasFlashUnit) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("MediaCodec", if (isCodecRecording) (if (isCodecPaused) "Paused" else "Recording") else "Idle", Icons.Default.Videocam, if (isCodecRecording) LabTone.SUCCESS else LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabInfoSection(
                title = "Live CameraManager Observers",
                "Availability" to availabilityMap.entries.joinToString { "${it.key}=${if (it.value) "Avail" else "Busy"}" }.ifEmpty { "Waiting..." },
                "Torch Events" to torchStateMap.entries.joinToString { "${it.key}:${it.value}" }.ifEmpty { "None yet" },
                "Concurrent Combos" to "${concurrentCombos.size} (empty check=$concurrentEmptySupported)",
                icon = Icons.Default.Sensors,
                monospace = true,
            )
        }

        item {
            LabSectionCard("Torch Strength & DeviceSetup (API 33+/35+)", icon = Icons.Default.FlashOn) {
                LabBooleanList(
                    "Flash Unit" to torchDetails.hasFlashUnit,
                    "Multi-level Strength" to torchDetails.isStrengthControlSupported,
                    trueLabel = "Present",
                    falseLabel = "None",
                )
                val torchItems = buildList {
                    add("Level (Curr / Def / Max)" to "${Camera2ManagerDiagnostics.getTorchStrengthSafe(cameraManager, selectedId) ?: 0} / ${torchDetails.defaultTorchLevel} / ${torchDetails.maxTorchLevel}")
                    if (torchDetails.singleFlashMaxLevel != null || torchDetails.torchModeMaxLevel != null) {
                        add("API 35 Max (Single / Torch)" to "${torchDetails.singleFlashMaxLevel} / ${torchDetails.torchModeMaxLevel}")
                    }
                }
                LabKeyValueList(torchItems, monospace = true)
                if (torchDetails.hasFlashUnit) {
                    LabLabeledSlider(
                        label = "Torch Level",
                        value = torchSlider.toFloat(),
                        onValueChange = { level ->
                            torchSlider = level.toInt()
                            Camera2ManagerDiagnostics.setTorchWithStrengthSafe(cameraManager, selectedId, torchSlider)
                        },
                        valueText = "$torchSlider / ${torchDetails.maxTorchLevel.coerceAtLeast(1)}",
                        valueRange = 0f..torchDetails.maxTorchLevel.coerceAtLeast(1).toFloat(),
                        steps = (torchDetails.maxTorchLevel - 1).coerceAtLeast(0),
                    )
                }
                HorizontalDivider()
                LabKeyValueRow(
                    label = "DeviceSetup (API 35+)",
                    value = "supported=${setupReport.isSupported}, id=${setupReport.setupId ?: "N/A"}, preview=${setupReport.previewTemplateCreated}, session=${setupReport.sessionConfigSupported}, keys=${setupReport.sessionCharacteristicsKeyCount}",
                    monospace = true,
                    maxLines = 3,
                )
            }
        }

        if (chars != null && charReport != null) {
            item {
                val nrModes = remember(selectedId) { Camera2IspModesHelper.getSupportedNoiseReductionModes(chars) }
                val aeLockSupported = remember(selectedId) { Camera2IspModesHelper.isAeLockSupported(chars) }
                val awbLockSupported = remember(selectedId) { Camera2IspModesHelper.isAwbLockSupported(chars) }
                LabCollapsibleSection("Characteristics & ISP Capabilities", icon = Icons.Default.Tune, initialExpanded = true) {
                    LabKeyValueList(
                        "Keys (Total / Req / Res)" to "${charReport.totalCharacteristicsKeys} / ${charReport.availableCaptureRequestKeys.size} / ${charReport.availableCaptureResultKeys.size}",
                        "Session / Physical Req Keys" to "${charReport.availableSessionKeys.size} / ${charReport.availablePhysicalCameraRequestKeys.size}",
                        "Recommended Maps" to "Prev=${charReport.hasRecommendedPreviewMap}, Rec=${charReport.hasRecommendedRecordMap}, Snap=${charReport.hasRecommendedSnapshotMap}",
                        "Zoom / AutoFrame / LowLight" to "${charReport.zoomRatioRange} | AF=${charReport.isAutoFramingAvailable} | LL=${charReport.lowLightBoostLuminanceRange}",
                        "Stabilization (OIS/EIS/Prev)" to "${Camera2IspModesHelper.isOisSupported(chars)} / ${Camera2IspModesHelper.isVideoStabilizationSupported(chars)} / ${Camera2IspModesHelper.isPreviewStabilizationSupported(chars)}",
                        "Distortion / AE / AWB Lock" to "${Camera2IspModesHelper.isDistortionCorrectionSupported(chars)} (${Camera2IspModesHelper.getSupportedDistortionCorrectionModes(chars).size} modes) | AE=$aeLockSupported | AWB=$awbLockSupported",
                        "ISP Modes (Eff/NR/Edge/AB)" to "${Camera2IspModesHelper.getSupportedColorEffects(chars).size} / ${nrModes.size} / ${Camera2IspModesHelper.getSupportedEdgeModes(chars).size} / ${Camera2IspModesHelper.getSupportedAntibandingModes(chars).size}",
                        monospace = true,
                    )
                    LabBooleanRow("Mono Color Effect", Camera2IspModesHelper.isColorEffectSupported(chars, CameraCharacteristics.CONTROL_EFFECT_MODE_MONO))
                    HorizontalDivider()
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                        FilterChip(ispAeLock, { ispAeLock = !ispAeLock }, enabled = aeLockSupported, label = { Text("AE Lock") })
                        FilterChip(ispAwbLock, { ispAwbLock = !ispAwbLock }, enabled = awbLockSupported, label = { Text("AWB Lock") })
                        nrModes.forEach { mode ->
                            val label = when (mode) {
                                CameraMetadata.NOISE_REDUCTION_MODE_OFF -> "NR:OFF"
                                CameraMetadata.NOISE_REDUCTION_MODE_FAST -> "NR:FAST"
                                CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY -> "NR:HQ"
                                else -> "NR:$mode"
                            }
                            FilterChip(ispNrMode == mode, { ispNrMode = mode }, label = { Text(label) })
                        }
                    }
                    LabQuickActions(
                        "Apply ISP Modes to CaptureRequest" to {
                            probeIspModes(context, cameraManager, selectedId, ispNrMode, ispAeLock, ispAwbLock) { ispProbeStatus = it }
                        },
                        style = LabActionStyle.OUTLINED,
                    )
                    ispProbeStatus?.let { LabBanner(it, tone = LabTone.INFO) }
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

                LabSectionCard("RAW DNG, High-Speed & Face Detection", icon = Icons.Default.Speed) {
                    LabBooleanRow("RAW Sensor Support", isRaw)
                    LabKeyValueList(
                        "RAW Sizes" to rawSizes.take(3).joinToString { "${it.width}x${it.height}" }.ifEmpty { "None" },
                        "EXIF Orientation (90°)" to "${Camera2DngHelper.degreesToExifOrientation(90)}",
                        monospace = true,
                    )
                    LabQuickActions(
                        "Probe RAW ImageReader" to {
                            val reader = Camera2DngHelper.createRawImageReader(chars)
                            dngReaderCheck = if (reader != null) {
                                val info = "${reader.width}x${reader.height} fmt=${reader.imageFormat}"
                                reader.close()
                                "Created & closed RAW ImageReader ($info)"
                            } else {
                                "RAW ImageReader unavailable on this camera"
                            }
                        },
                        style = LabActionStyle.FILLED,
                        enabled = isRaw,
                    )
                    dngReaderCheck?.let { LabBanner(it, tone = LabTone.INFO) }

                    HorizontalDivider()
                    LabBooleanRow("High-Speed Video", isHighSpeed)
                    LabKeyValueList(
                        "HS Configs / Sizes / FPS" to "${hsConfigs.size} / ${hsSizes.size} / ${firstHsFps.size}",
                        "Optimal HS" to (optimalHs?.let { "${it.size.width}x${it.size.height} @ ${it.fpsRange}" } ?: "None"),
                        "Face Detection" to "${Camera2FaceDetectionHelper.isFaceDetectionSupported(chars)} (max=${Camera2FaceDetectionHelper.getMaxFaceCount(chars)})",
                        monospace = true,
                    )
                    LabQuickActions(
                        "Probe High-Speed Session" to {
                            if (!isHighSpeed || optimalHs == null) highSpeedStatus = "High-speed not supported on Cam $selectedId"
                            else probeHighSpeedSession(context, cameraManager, selectedId, optimalHs) { highSpeedStatus = it }
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = isHighSpeed && optimalHs != null,
                    )
                    highSpeedStatus?.let { LabBanner(it, tone = LabTone.INFO) }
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

                LabCollapsibleSection("Multi-Camera & Framework Extensions", icon = Icons.Default.CameraAlt, initialExpanded = false) {
                    LabBooleanRow("Logical Multi-Camera", isLogical)
                    val physItems = listOf("Physical Lenses" to "${physicals.size}") +
                        physicals.map { "Physical ID ${it.id}" to "focal=${it.focalLengths}, f/${it.aperture}" }
                    LabKeyValueList(physItems, monospace = true)
                    LabQuickActions(
                        "Probe Physical Multi-Cam Config" to {
                            probePhysicalMultiCam(context, cameraManager, selectedId, physicals.firstOrNull()?.id ?: selectedId) { multiCamProbeStatus = it }
                        },
                        style = LabActionStyle.OUTLINED,
                    )
                    multiCamProbeStatus?.let { LabBanner(it, tone = LabTone.INFO) }

                    HorizontalDivider()
                    LabKeyValueList(
                        "Framework Extensions (API 31+)" to fwExtensions.joinToString { Camera2FrameworkExtensions.getExtensionName(it) }.ifEmpty { "None" },
                        "HDR / Diag Summary" to "$hdrSupported | ${extSummary.entries.joinToString { "${Camera2FrameworkExtensions.getExtensionName(it.key)}=${it.value}" }.ifEmpty { "N/A" }}",
                        monospace = true,
                    )
                    LabQuickActions(
                        "Probe Framework Extension Session" to {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                fwExtStatus = "Framework extensions require Android 12 (API 31)+"
                            } else {
                                val mode = fwExtensions.firstOrNull()
                                if (mode == null) fwExtStatus = "No framework extensions supported on Cam $selectedId"
                                else probeFrameworkExtension(context, cameraManager, selectedId, mode) { fwExtStatus = it }
                            }
                        },
                        style = LabActionStyle.OUTLINED,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && fwExtensions.isNotEmpty(),
                    )
                    fwExtStatus?.let { LabBanner(it, tone = LabTone.INFO) }
                }
            }

            item {
                LabSectionCard(
                    title = "Camera2 MediaCodec Pipeline Probe",
                    icon = Icons.Default.Videocam,
                    badge = {
                        LabStatusBadge(
                            text = if (isCodecRecording) (if (isCodecPaused) "Paused" else "Recording") else "Idle",
                            tone = if (isCodecRecording) LabTone.SUCCESS else LabTone.NEUTRAL,
                        )
                    },
                ) {
                    LabKeyValueRow("Status", codecPipelineStatus, monospace = true)
                    LabActionRow(
                        listOf(
                            LabAction("Start Codec", {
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
                                        },
                                    )
                                    if (!isCodecRecording) codecPipelineStatus = "Prepared input surface (valid=${surface.isValid})"
                                } catch (e: Exception) {
                                    codecPipelineStatus = "Probe error: ${e.message}"
                                    pipeline.release()
                                }
                            }, Icons.Default.PlayArrow, enabled = !isCodecRecording),
                            LabAction("Pause", {
                                activeCodecPipeline?.let { p ->
                                    p.pause()
                                    isCodecPaused = p.isPaused()
                                    codecPipelineStatus = if (isCodecPaused) "Paused" else "Pause ignored"
                                }
                            }, style = LabActionStyle.OUTLINED, enabled = isCodecRecording && !isCodecPaused),
                            LabAction("Resume", {
                                activeCodecPipeline?.let { p ->
                                    p.resume()
                                    isCodecPaused = p.isPaused()
                                    codecPipelineStatus = if (!isCodecPaused) "Recording (Resumed)" else "Still paused"
                                }
                            }, style = LabActionStyle.OUTLINED, enabled = isCodecRecording && isCodecPaused),
                            LabAction("Stop", {
                                activeCodecPipeline?.let { pipeline ->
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
                                        },
                                    )
                                }
                            }, Icons.Default.Stop, LabActionStyle.DESTRUCTIVE, enabled = isCodecRecording),
                        ),
                    )
                }
            }
        }
    }
}

/** Opens [cameraId] with shared error/disconnect handling and delegates to [onOpened]. */
private fun openCameraProbe(
    context: Context,
    cameraManager: CameraManager,
    cameraId: String,
    label: String,
    onStatus: (String) -> Unit,
    onErrorCleanup: () -> Unit = {},
    onOpened: (CameraDevice) -> Unit,
) {
    try {
        cameraManager.openCamera(
            cameraId,
            ContextCompat.getMainExecutor(context),
            object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) = onOpened(device)
                override fun onDisconnected(device: CameraDevice) {
                    device.close()
                    onErrorCleanup()
                    onStatus("Device disconnected")
                }
                override fun onError(device: CameraDevice, error: Int) {
                    device.close()
                    onErrorCleanup()
                    onStatus("$label error=$error")
                }
            },
        )
    } catch (e: SecurityException) {
        onErrorCleanup()
        onStatus("Camera permission needed: ${e.message}")
    } catch (e: Exception) {
        onErrorCleanup()
        onStatus("$label failed: ${e.message}")
    }
}

/** Opens [cameraId] briefly to build an ISP [CaptureRequest] with NR, AE lock, and AWB lock settings. */
private fun probeIspModes(
    context: Context,
    cameraManager: CameraManager,
    cameraId: String,
    ispNrMode: Int,
    ispAeLock: Boolean,
    ispAwbLock: Boolean,
    onStatus: (String) -> Unit,
) {
    openCameraProbe(context, cameraManager, cameraId, "ISP probe", onStatus) { device ->
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            Camera2IspModesHelper.setNoiseReductionMode(builder, ispNrMode)
            Camera2IspModesHelper.setAeLock(builder, ispAeLock)
            Camera2IspModesHelper.setAwbLock(builder, ispAwbLock)
            val built = builder.build()
            onStatus(
                "ISP Request built: NR=${built.get(CaptureRequest.NOISE_REDUCTION_MODE)}, " +
                    "AE_LOCK=${built.get(CaptureRequest.CONTROL_AE_LOCK)}, " +
                    "AWB_LOCK=${built.get(CaptureRequest.CONTROL_AWB_LOCK)}",
            )
        } catch (e: Exception) {
            onStatus("ISP request error: ${e.message}")
        } finally {
            device.close()
        }
    }
}

/** Opens [cameraId] with a backing [SurfaceTexture]/[Surface] and invokes [onReady] with a cleanup callback. */
private fun openCameraSurfaceProbe(
    context: Context,
    cameraManager: CameraManager,
    cameraId: String,
    width: Int,
    height: Int,
    label: String,
    onStatus: (String) -> Unit,
    onReady: (CameraDevice, Surface, () -> Unit) -> Unit,
) {
    openCameraProbe(context, cameraManager, cameraId, label, onStatus) { device ->
        val st = SurfaceTexture(0).apply { setDefaultBufferSize(width, height) }
        val surf = Surface(st)
        onReady(device, surf) { device.close(); surf.release(); st.release() }
    }
}

/** Probes creating and tearing down a constrained high-speed capture session on [cameraId]. */
private fun probeHighSpeedSession(
    context: Context,
    cameraManager: CameraManager,
    cameraId: String,
    optimalHs: HighSpeedConfig,
    onStatus: (String) -> Unit,
) = openCameraSurfaceProbe(context, cameraManager, cameraId, optimalHs.size.width, optimalHs.size.height, "HS probe", onStatus) { device, surf, cleanup ->
    Camera2HighSpeedManager.startHighSpeedSession(
        device = device,
        surfaces = listOf(surf),
        targetFpsRange = optimalHs.fpsRange,
        onSessionReady = { session, reqList -> onStatus("HS Session Ready (${reqList.size} burst requests)"); session.close(); cleanup() },
        onError = { err -> onStatus("HS Error: ${err.message}"); cleanup() },
    )
}

/** Probes creating a physical camera [android.hardware.camera2.params.OutputConfiguration] and capture key. */
private fun probePhysicalMultiCam(
    context: Context,
    cameraManager: CameraManager,
    cameraId: String,
    targetPhys: String,
    onStatus: (String) -> Unit,
) {
    val st = SurfaceTexture(0).apply { setDefaultBufferSize(640, 480) }
    val surf = Surface(st)
    var createdSurfaceValid = false
    try {
        val outCfg = Camera2MultiCameraHelper.createPhysicalOutputConfiguration(surf, targetPhys)
        createdSurfaceValid = outCfg.surface?.isValid == true
        openCameraProbe(context, cameraManager, cameraId, "Physical probe", onStatus, { surf.release(); st.release() }) { device ->
            try {
                val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW, setOf(targetPhys))
                else device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                Camera2MultiCameraHelper.setPhysicalCameraCaptureKey(builder, targetPhys, CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                onStatus("Physical OutputConfig ($outCfg) + Key set for cam $targetPhys")
            } catch (e: Exception) {
                onStatus("Physical key probe: ${e.message}")
            } finally {
                device.close(); surf.release(); st.release()
            }
        }
    } catch (e: Exception) {
        surf.release(); st.release()
        onStatus("Physical config (surfaceValid=$createdSurfaceValid): ${e.message}")
    }
}

/** Probes creating and tearing down a Camera2 framework extension session on API 31+. */
private fun probeFrameworkExtension(
    context: Context,
    cameraManager: CameraManager,
    cameraId: String,
    mode: Int,
    onStatus: (String) -> Unit,
) {
    val executor = ContextCompat.getMainExecutor(context)
    openCameraSurfaceProbe(context, cameraManager, cameraId, 640, 480, "Extension probe", onStatus) { device, surf, cleanup ->
        FrameworkExtensionSessionHelper.createSession(
            device = device,
            extensionMode = mode,
            surfaces = listOf(surf),
            executor = executor,
            onConfigured = { helper -> onStatus("Configured ${Camera2FrameworkExtensions.getExtensionName(helper.extensionMode)} extension session"); helper.close(); cleanup() },
            onConfigureFailed = { _: CameraExtensionSession -> onStatus("Extension session configure failed"); cleanup() },
            onError = { err -> onStatus("Extension session error: ${err.message}"); cleanup() },
        )
    }
}

/**
 * EXIF and MediaStore lab tab for inspecting metadata reports, attributes, and thumbnails.
 */
@Composable
private fun ExifAndMediaStoreLabTab() {
    val context = LocalContext.current
    var report by remember { mutableStateOf<PlatformExifReport?>(null) }
    var streamReport by remember { mutableStateOf<PlatformExifReport?>(null) }
    var rawAttrInfo by remember { mutableStateOf("Not inspected") }
    var thumbInfo by remember { mutableStateOf("None") }
    var savedUriText by remember { mutableStateOf<String?>(null) }

    LabTabPage {
        item {
            LabSectionCard("PlatformExifInspector & CameraMediaStoreHelper", icon = Icons.Default.Image) {
                LabBooleanList(
                    "MIME image/jpeg" to PlatformExifInspector.isMimeTypeSupported("image/jpeg"),
                    "MIME image/x-adobe-dng" to PlatformExifInspector.isMimeTypeSupported("image/x-adobe-dng"),
                )
                LabKeyValueRow("GPS Rational (37.7749)", CameraExifHelper.toGpsRationalString(37.7749), monospace = true)
                LabQuickActions(
                    "Generate Sample JPEG, Write EXIF & Inspect" to {
                        try {
                            val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(AndroidColor.DKGRAY) }
                            val tempFile = File(context.cacheDir, "exif_lab_${System.currentTimeMillis()}.jpg")
                            FileOutputStream(tempFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                            CameraExifHelper.writeExif(tempFile.absolutePath, ExifMetadata(make = Build.MANUFACTURER, model = Build.MODEL, iso = 200, fNumber = 1.8, exposureTimeSec = 0.01, focalLengthMm = 24.0, latitude = 37.7749, longitude = -122.4194, altitude = 15.0))
                            PlatformExifInspector.updateOrientationAndSave(tempFile.absolutePath, ExifInterface.ORIENTATION_ROTATE_90)
                            report = PlatformExifInspector.inspectFile(tempFile)
                            streamReport = tempFile.inputStream().use { PlatformExifInspector.inspectStream(it, exifDataOnly = true) }
                            val (bytes, range) = PlatformExifInspector.readAttributeRawInfo(tempFile, ExifInterface.TAG_MAKE)
                            rawAttrInfo = "TAG_MAKE bytes=${bytes?.size ?: 0}, range=${range?.contentToString() ?: "N/A"}"
                            val thumb = PlatformExifInspector.extractThumbnailBitmap(tempFile)
                            thumbInfo = if (thumb != null) "${thumb.width}x${thumb.height}" else "No embedded thumbnail"
                            savedUriText = CameraMediaStoreHelper.saveBitmapToPublicDcim(context, bmp, "LAB_${System.currentTimeMillis()}.jpg")?.toString() ?: "Saved locally"
                            CameraMediaStoreHelper.triggerMediaScan(context, tempFile.absolutePath, "image/jpeg") { _ -> }
                        } catch (e: Exception) {
                            Toast.makeText(context, "EXIF Lab error: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    style = LabActionStyle.FILLED,
                )
                savedUriText?.let { LabKeyValueRow("MediaStore URI", it, monospace = true, copyable = true, tone = LabTone.SUCCESS) }
            }
        }

        report?.let { r ->
            item {
                LabInfoSection(
                    title = "PlatformExifReport",
                    "Orientation" to "${r.orientationLabel} (${PlatformExifInspector.describeOrientation(r.orientation)})",
                    "Device" to "${r.make} ${r.model}",
                    "Exposure" to "f/${r.fNumber} | ${r.exposureTimeSec}s | ISO ${r.isoSpeedRatings}",
                    "GPS" to "lat=${r.latitude}, lon=${r.longitude}, alt=${r.altitudeMeters}m (hasTag=${r.hasGpsLatitudeTag})",
                    "Stream-only Orientation" to "${streamReport?.orientationLabel}",
                    "Raw Attr" to rawAttrInfo,
                    "Thumbnail" to "$thumbInfo (hasThumb=${r.hasThumbnail})",
                    icon = Icons.Default.Code,
                    monospace = true,
                )
            }
            item {
                LabCollapsibleSection(
                    title = "Extended EXIF Tags & Timestamps",
                    subtitle = "Optics, image processing, and temporal metadata",
                    icon = Icons.Default.Code,
                    initialExpanded = false,
                ) {
                    LabKeyValueList(
                        "Aperture Value (APEX)" to "${r.apertureValue ?: "N/A"}",
                        "Exposure Bias (EV)" to "${r.exposureBiasValue ?: "N/A"}",
                        "Exposure Mode / Program" to "${r.exposureMode ?: "N/A"} / ${r.exposureProgram ?: "N/A"}",
                        "Focal Length (mm / 35mm)" to "${r.focalLengthMm ?: "N/A"} / ${r.focalLength35mm ?: "N/A"}",
                        "Digital Zoom Ratio" to "${r.digitalZoomRatio ?: "N/A"}",
                        "Flash / White Balance" to "${r.flash ?: "N/A"} / ${r.whiteBalance ?: "N/A"}",
                        "Contrast / Sat / Sharp" to "${r.contrast ?: "N/A"} / ${r.saturation ?: "N/A"} / ${r.sharpness ?: "N/A"}",
                        "GPS Date / Time Stamp" to "${r.gpsDateStamp ?: "N/A"} ${r.gpsTimeStamp ?: ""}".trim(),
                        "DateTime String" to (r.dateTimeString ?: "N/A"),
                        "Original / Digitized (ms)" to "${r.dateTimeOriginalMs ?: "N/A"} / ${r.dateTimeDigitizedMs ?: "N/A"}",
                        "GPS DateTime (ms)" to "${r.gpsDateTimeMs ?: "N/A"}",
                        "Thumbnail Size" to "${r.thumbnailSizeBytes} bytes",
                        monospace = true,
                    )
                }
            }
        }
    }
}

/**
 * CameraX lab tab for testing audio VU metering, audio stream settings, shaders, and watermarks.
 */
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
        WatermarkConfig(customText = "DroidSample", showTimestamp = true, coordinates = if (includeGps) "37.4220, -122.0841" else null, position = watermarkPos)
    }

    LabTabPage {
        item {
            LabSectionCard("AudioVuMeter & CameraXAudioStreamConfig", icon = Icons.Default.AudioFile) {
                LabKeyValueList(
                    "Stream Config" to "${audioConfig.channelCount}ch @ ${audioConfig.sampleRate}Hz (${audioConfig.audioBitrate / 1000} kbps)",
                    "dBFS / RMS / Peak" to "${String.format(Locale.US, "%.1f", vuLevel.decibels)} dB | ${String.format(Locale.US, "%.1f", vuLevel.rms)} | ${String.format(Locale.US, "%.2f", vuLevel.peak)}",
                    monospace = true,
                )
                LinearProgressIndicator({ vuLevel.normalizedRms }, Modifier.fillMaxWidth().height(10.dp))
                LabActionRow(
                    listOf(
                        LabAction("Pulse ShortArray", {
                            vuMeter.computeFromPcm16(ShortArray(1024) { i -> (sin(2.0 * Math.PI * testFreqHz * i / audioConfig.sampleRate) * 16000.0).toInt().toShort() })
                        }),
                        LabAction("Pulse ByteBuffer", {
                            val buf = ByteBuffer.allocateDirect(512).order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until 256) buf.putShort((sin(i * 0.2) * 12000).toInt().toShort())
                            buf.rewind()
                            vuMeter.computeFromPcm16(buf, 512)
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Pulse ByteArray", {
                            val bytes = ByteArray(512) { ((it * 17) % 120).toByte() }
                            vuMeter.computeFromPcm16(bytes, 0, bytes.size)
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Reset", { vuMeter.reset() }, style = LabActionStyle.TEXT),
                    ),
                )
            }
        }

        item {
            LabSectionCard("CameraX GL Shader & Watermark Config", icon = Icons.Default.Science) {
                LabKeyValueRow("ShaderType", selectedShader.name, monospace = true)
                LabChipSelector(listOf(ShaderType.PASSTHROUGH, ShaderType.GRAYSCALE, ShaderType.SEPIA, ShaderType.NEGATIVE), selectedShader, { selectedShader = it }, { it.name }, scrollable = true)
                LabKeyValueRow("Watermark Position", "${watermarkConfig.position.name} | GPS=${watermarkConfig.coordinates != null}", monospace = true)
                LabChipSelector(WatermarkPosition.entries, watermarkPos, { watermarkPos = it }, { it.name.take(6) }, scrollable = true)
                LabSwitchRow("Include GPS in WatermarkConfig", includeGps, { includeGps = it })
                Text("Effects ready: GlShaderEffect, TimestampWatermarkEffect, GlSurfaceProcessor", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            LabInfoSection(
                title = "ML Kit Vision Analyzer Hooks",
                "Hooks Available" to "${MlKitBarcodeScannerHook::class.java.simpleName}, ${MlKitTextRecognizerHook::class.java.simpleName}, ${MlKitFaceDetectorHook::class.java.simpleName}",
                icon = Icons.Default.Memory,
                monospace = true,
            )
        }

        item {
            GlPipelineLabCard()
        }
    }
}

/**
 * Interactive card inside the CameraX Audio & Shader Lab tab for running [GlPipelineLab]
 * offscreen GLES20/GLES11Ext passes, [android.graphics.Matrix] transforms, [android.media.ImageWriter]
 * probes, and [android.view.SurfaceView] configuration checks.
 */
@Composable
private fun GlPipelineLabCard() {
    var glCaps by remember { mutableStateOf<GlCapabilitiesSnapshot?>(null) }
    var fboResult by remember { mutableStateOf<FboOffscreenResult?>(null) }
    var matrixReport by remember { mutableStateOf<MatrixTransformReport?>(null) }
    var writerProbe by remember { mutableStateOf<ImageWriterProbeResult?>(null) }
    var surfaceReport by remember { mutableStateOf<SurfaceViewConfigReport?>(null) }
    var probeSurfaceView by remember { mutableStateOf<SurfaceView?>(null) }

    LabSectionCard(
        title = "GL, Matrix, SurfaceView & ImageWriter Lab",
        subtitle = "Offscreen GLES20 FBO/VBO, GLES11Ext OES, Matrix & ImageWriter probes",
        icon = Icons.Default.Science,
    ) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { probeSurfaceView = it } },
            modifier = Modifier.size(1.dp),
        )
        LabActionRow(
            listOf(
                LabAction("Query GL Caps", { glCaps = GlPipelineLab.queryGlCapabilities() }),
                LabAction("Run FBO Pass", { fboResult = GlPipelineLab.runOffscreenFboPass() }, style = LabActionStyle.OUTLINED),
                LabAction("Matrix Lab", { matrixReport = GlPipelineLab.runMatrixTransformLab() }, style = LabActionStyle.OUTLINED),
                LabAction("Probe ImageWriter", { writerProbe = GlPipelineLab.probeImageWriter() }, style = LabActionStyle.OUTLINED),
                LabAction("Config SurfaceView", {
                    probeSurfaceView?.let { sv ->
                        surfaceReport = GlPipelineLab.configureSurfaceView(sv)
                    }
                }, style = LabActionStyle.OUTLINED),
            ),
        )

        glCaps?.let { c ->
            LabKeyValueList(
                "Vendor / Renderer" to "${c.vendor} / ${c.renderer}",
                "GL / GLSL Version" to "${c.version} | ${c.shadingLanguageVersion}",
                "Max Tex / RB Size" to "${c.maxTextureSize} / ${c.maxRenderbufferSize}",
                "Precision (High Float)" to c.precisionRange,
                "Extensions Count" to "${c.extensionCount}",
                monospace = true,
            )
            LabBooleanList(
                "GL_OES_EGL_image_external" to c.hasExternalOes,
                "GL_OES_framebuffer_object" to c.hasOesFbo,
                "GL_EXT_texture_filter_anisotropic" to c.hasAnisotropicFilter,
            )
        }

        fboResult?.let { f ->
            LabKeyValueList(
                "FBO Target" to "${f.width}x${f.height} (complete=${f.fboComplete}, valid=${f.programValidated})",
                "Active Attribs / Uniforms" to "${f.activeAttributes.joinToString()} | ${f.activeUniforms.joinToString()}",
                "Center Pixel / glError" to "${f.centerPixelRgba} (err=0x${f.glError.toString(16)})",
                "GLES11Ext OES Probe" to f.oesProbeStatus,
                monospace = true,
            )
        }

        matrixReport?.let { m ->
            LabKeyValueList(
                "Identity / Affine / RectStaysRect" to "${m.isIdentity} / ${m.isAffine} / ${m.rectStaysRect}",
                "Invert / PolyToPoly" to "${m.invertSucceeded} / ${m.polyToPolySucceeded}",
                "Mapped Radius / Rect" to "${m.mappedRadius} | ${m.mappedRectSummary}",
                "Values" to m.valuesSummary,
                "ShortString" to m.shortString,
                "Dump" to m.dumpText.replace('\n', ' '),
                monospace = true,
            )
        }

        writerProbe?.let { w ->
            LabKeyValueList(
                "ImageWriter Size / Max" to "${w.width}x${w.height} (max=${w.maxImages})",
                "Format / HwBuf / DataSpace" to "${w.format} / ${w.hardwareBufferFormat} / ${w.dataSpace}",
                "Usage Flags / Queued / Released" to "0x${w.usage.toString(16)} / ${w.imageQueued} / ${w.imageReleasedCallbackFired}",
                monospace = true,
            )
        }

        surfaceReport?.let { s ->
            LabKeyValueList(
                "Z-Order (MediaOverlay / OnTop)" to "${s.zOrderMediaOverlay} / ${s.zOrderOnTop}",
                "Secure / Lifecycle / HDR" to "${s.isSecure} / ${s.surfaceLifecycleMode} / ${s.desiredHdrHeadroom}",
                "CompOrder / SurfaceCtrl / HostToken" to "${s.compositionOrder} / ${s.hasSurfaceControl} / ${s.hasHostToken}",
                monospace = true,
            )
        }
    }
}

/**
 * Legacy Camera1 and NDK utilities lab tab for shutter-sound checks and NV21 histogram diagnostics.
 */
@Composable
private fun LegacyAndNdkLabTab() {
    val droid = MaterialTheme.droidColors
    var histogram by remember { mutableStateOf<FloatArray?>(null) }
    var binCounts by remember { mutableStateOf<IntArray?>(null) }
    val canDisableShutter = remember { Camera1LegacyFeaturesHelper.canDisableShutterSound(0) }

    LabTabPage {
        item {
            LabSectionCard("Camera1LegacyFeaturesHelper", icon = Icons.Default.GraphicEq) {
                LabBooleanRow("Disable Shutter Sound (Cam 0)", canDisableShutter, trueLabel = "Allowed", falseLabel = "Restricted")
                LabQuickActions(
                    "Compute Sample NV21 Histogram" to {
                        val w = 64
                        val h = 64
                        val nv21 = ByteArray(w * h * 3 / 2) { idx -> if (idx < w * h) ((idx * 4) % 256).toByte() else 128.toByte() }
                        histogram = Camera1LegacyFeaturesHelper.computeNv21Histogram(nv21, w, h)
                        binCounts = Camera1LegacyFeaturesHelper.computeNv21HistogramCounts(nv21, w, h, numBins = 32)
                    },
                    style = LabActionStyle.FILLED,
                )
                histogram?.let { hist ->
                    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                        val barW = size.width / hist.size.coerceAtLeast(1)
                        val maxVal = hist.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
                        hist.forEachIndexed { idx, v ->
                            val barH = (v / maxVal) * size.height
                            drawRect(droid.success, Offset(idx * barW, size.height - barH), Size((barW - 1f).coerceAtLeast(1f), barH))
                        }
                    }
                    LabKeyValueRow("32-bin Total Pixel Count", "${binCounts?.sum() ?: 0}", monospace = true)
                }
            }
        }

        item {
            val sampleErr = NdkCameraConstants.getErrorMessage(NdkCameraConstants.ACAMERA_ERROR_CAMERA_DISCONNECTED)
            val sampleStats = NdkCaptureStats(fps = 30.0f, frameCount = 120L, lastIso = 100, lastExposureDurationNs = 16_000_000L, faceRectangles = listOf(NdkFaceRect(10, 20, 110, 120, 95)))
            val sampleSettings = NdkCameraControlSettings()
            val holder = NativeMetadataHolder()
            LabInfoSection(
                title = "NDK Camera Constants & DTOs",
                "Sample Error" to sampleErr,
                "NdkCaptureStats" to "fps=${sampleStats.fps}, faces=${sampleStats.faceRectangles.size}",
                "NdkCameraControlSettings" to "aeMode=${sampleSettings.aeMode}, zoom=${sampleSettings.zoomRatio}",
                "NativeMetadataHolder" to "physicalIds=${holder.physicalCameraIds.size}, facing=${holder.facing}",
                icon = Icons.Default.DeveloperBoard,
                monospace = true,
            )
        }
    }
}
