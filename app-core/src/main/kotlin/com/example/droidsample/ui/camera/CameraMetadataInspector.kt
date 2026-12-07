package com.example.droidsample.ui.camera

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraExtensionCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Range
import android.util.Size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.droidsample.camera.Camera2CharacteristicsInspector
import com.example.droidsample.camera.Camera2ExtensionConfigHelper
import com.example.droidsample.camera.Camera2ManagerDiagnostics
import com.example.droidsample.camera.Camera2MultiCameraHelper
import com.example.droidsample.camera.Camera2SessionOpsHelper
import com.example.droidsample.camera.CameraCaptureSessionOpsReport
import com.example.droidsample.camera.ExtensionSessionConfigReport
import com.example.droidsample.camera.OutputConfigurationProbeReport
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Detailed hardware and capability metadata extracted from [CameraCharacteristics] for a camera device.
 */
data class CameraDetailedMetadata(
    val cameraId: String,
    val facing: String,
    val hardwareLevel: String,
    val sensorOrientation: Int,
    val activeArray: Rect?,
    val isoRange: Range<Int>?,
    val exposureRangeMs: Pair<Double, Double>?,
    val capabilities: List<String>,
    val physicalCameras: List<String>,
    val flashAvailable: Boolean,
    val jpegSizes: List<Size>,
    val yuvSizes: List<Size>,
    val focalLengths: List<Float>,
)

/**
 * Parses detailed camera metadata from [CameraCharacteristics].
 */
fun extractCameraDetailedMetadata(cameraId: String, chars: CameraCharacteristics): CameraDetailedMetadata {
    val facingStr = when (chars.get(CameraCharacteristics.LENS_FACING)) {
        CameraCharacteristics.LENS_FACING_FRONT -> "Front"
        CameraCharacteristics.LENS_FACING_BACK -> "Back"
        CameraCharacteristics.LENS_FACING_EXTERNAL -> "External"
        else -> "Unknown"
    }
    val levelInt = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
    val levelStr = when (levelInt) {
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
        else -> "UNKNOWN ($levelInt)"
    }
    val capNames = mapOf(
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE to "BACKWARD_COMPATIBLE",
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR to "MANUAL_SENSOR",
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING to "MANUAL_POST_PROCESSING",
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW to "RAW",
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_READ_SENSOR_SETTINGS to "READ_SENSOR_SETTINGS",
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE to "BURST_CAPTURE",
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT to "DEPTH_OUTPUT",
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA to "LOGICAL_MULTI_CAMERA",
    )
    val capsList = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.map { cap -> capNames[cap] ?: "CAPABILITY_$cap" } ?: emptyList()
    val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
    return CameraDetailedMetadata(
        cameraId = cameraId,
        facing = facingStr,
        hardwareLevel = levelStr,
        sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0,
        activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE),
        isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
        exposureRangeMs = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.let { Pair(it.lower / 1_000_000.0, it.upper / 1_000_000.0) },
        capabilities = capsList,
        physicalCameras = chars.physicalCameraIds.toList(),
        flashAvailable = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false,
        jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList() ?: emptyList(),
        yuvSizes = map?.getOutputSizes(ImageFormat.YUV_420_888)?.toList() ?: emptyList(),
        focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList() ?: emptyList(),
    )
}

/**
 * Diagnostics screen that inspects Camera2 hardware characteristics, CTS scorecards, and pipeline stages.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CameraMetadataInspector(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val cm = remember { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    var cameraList by remember { mutableStateOf<List<CameraDetailedMetadata>>(emptyList()) }
    var selectedCameraId by remember { mutableStateOf<String?>(null) }
    var showCtsDialog by remember { mutableStateOf(false) }
    var showPipelineVisualizer by remember { mutableStateOf(false) }
    var showAdvancedLab by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val list = cm.cameraIdList.mapNotNull { id ->
            runCatching { extractCameraDetailedMetadata(id, cm.getCameraCharacteristics(id)) }.getOrNull()
        }
        cameraList = list
        selectedCameraId = list.firstOrNull()?.cameraId
    }

    val currentMeta = cameraList.find { it.cameraId == selectedCameraId }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Camera Hardware Diagnostics",
                subtitle = "Total cameras detected: ${cameraList.size}",
                icon = Icons.Default.CameraAlt,
                badge = { LabStatusBadge("${cameraList.size} sensors", tone = if (cameraList.isNotEmpty()) LabTone.PRIMARY else LabTone.WARNING) },
            ) {
                LabActionRow(
                    listOf(
                        LabAction("CTS Compliance", { showCtsDialog = true }, Icons.Default.Verified),
                        LabAction("Pipeline Flow", { showPipelineVisualizer = true }, Icons.Default.AccountTree, LabActionStyle.OUTLINED),
                        LabAction("Lab", { showAdvancedLab = true }, Icons.Default.Science, LabActionStyle.TONAL),
                    ),
                )
                if (cameraList.isNotEmpty() && currentMeta != null) {
                    LabChipSelector(cameraList, currentMeta, { selectedCameraId = it.cameraId }, { "Cam ${it.cameraId} (${it.facing})" }, scrollable = true)
                }
            }
        }

        if (currentMeta == null) {
            item {
                LabEmptyState(Icons.Default.VideocamOff, "No Camera Devices Found", "No accessible Camera2 sensors were reported by CameraManager.")
            }
        } else {
            item {
                LabMetricCard(
                    title = "Hardware Level & Sensor",
                    icon = Icons.Default.Memory,
                    badge = { LabStatusBadge(currentMeta.hardwareLevel, tone = LabTone.INFO) },
                    metrics = listOf(
                        LabMetric("Hardware Level", currentMeta.hardwareLevel, Icons.Default.Memory, LabTone.INFO),
                        LabMetric("Facing", currentMeta.facing, Icons.Default.CameraAlt, LabTone.PRIMARY),
                        LabMetric("Orientation", "${currentMeta.sensorOrientation}°", Icons.Default.Exposure, LabTone.NEUTRAL),
                        LabMetric("Flash Unit", if (currentMeta.flashAvailable) "Available" else "None", tone = if (currentMeta.flashAvailable) LabTone.SUCCESS else LabTone.NEUTRAL),
                    ),
                )
            }

            item {
                val exposureItems = buildList {
                    currentMeta.activeArray?.let { add("Active Array" to "${it.width()} x ${it.height()} px") }
                    currentMeta.isoRange?.let { add("ISO Range" to "${it.lower} .. ${it.upper}") }
                    currentMeta.exposureRangeMs?.let {
                        add("Exposure Range" to "${String.format(Locale.US, "%.3f", it.first)}ms .. ${String.format(Locale.US, "%.1f", it.second)}ms")
                    }
                    add("Focal Lengths" to currentMeta.focalLengths.joinToString(", ") { "${it}mm" }.ifEmpty { "N/A" })
                }
                LabInfoSection("Exposure & Sensitivity", *exposureItems.toTypedArray(), icon = Icons.Default.Exposure, monospace = true)
            }

            if (currentMeta.physicalCameras.isNotEmpty()) {
                item {
                    val physicalDescriptors = remember(currentMeta.cameraId) {
                        Camera2MultiCameraHelper.queryPhysicalCameras(cm, currentMeta.cameraId)
                    }
                    val descItems = buildList {
                        add("Physical Sensor IDs" to currentMeta.physicalCameras.joinToString(", "))
                        physicalDescriptors.forEach { d ->
                            add("Physical ${d.id}" to "facing=${d.lensFacing}, f=${d.focalLengths.joinToString()}mm, f/${d.aperture}")
                        }
                    }
                    LabInfoSection(
                        title = "Logical Multi-Camera Subsystems",
                        *descItems.toTypedArray(),
                        icon = Icons.Default.DeviceHub,
                        monospace = true,
                        copyable = true,
                        badge = { LabStatusBadge("${currentMeta.physicalCameras.size} physical", tone = LabTone.PRIMARY) },
                    )
                }
            }

            item {
                LabSectionCard("Capabilities", badge = { LabStatusBadge("${currentMeta.capabilities.size}") }) {
                    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(DroidSpacing.xs), Arrangement.spacedBy(DroidSpacing.xs)) {
                        currentMeta.capabilities.forEach { LabStatusBadge(it, tone = LabTone.INFO) }
                    }
                }
            }

            item {
                val report = remember(currentMeta.cameraId) { Camera2CharacteristicsInspector.inspectCamera(context, currentMeta.cameraId) }
                val torchDetails = remember(currentMeta.cameraId) { Camera2ManagerDiagnostics.queryTorchStrengthDetails(cm, currentMeta.cameraId) }
                val setupReport = remember(currentMeta.cameraId) { Camera2ManagerDiagnostics.inspectCameraDeviceSetup(cm, currentMeta.cameraId) }
                val sensorLensReport = remember(currentMeta.cameraId) { Camera2CharacteristicsInspector.inspectSensorAndLens(context, currentMeta.cameraId) }
                var outputProbe by remember { mutableStateOf<OutputConfigurationProbeReport?>(null) }
                var extConfigReport by remember { mutableStateOf<ExtensionSessionConfigReport?>(null) }
                var sessionOpsReport by remember { mutableStateOf<CameraCaptureSessionOpsReport?>(null) }
                val pipelineReport = remember(currentMeta.cameraId) { Camera2CharacteristicsInspector.inspectCapturePipeline() }

                val diagItems = buildList {
                    report?.let { r ->
                        add("Total Keys / Facing" to "${r.totalCharacteristicsKeys} / ${r.lensFacing}")
                        add("Capture Req / Res Keys" to "${r.availableCaptureRequestKeys.size} / ${r.availableCaptureResultKeys.size}")
                        add("Session Keys" to "${r.availableSessionKeys.size}")
                        add("AE / AF / AWB Modes" to "${r.aeModes.joinToString()} | ${r.afModes.joinToString()} | ${r.awbModes.joinToString()}")
                        add("AE Comp Range / Step" to "${r.aeCompensationRange ?: "N/A"} / ${r.aeCompensationStep ?: "N/A"}")
                        add("Max Regions (AE/AF/AWB)" to "${r.maxRegionsAe} / ${r.maxRegionsAf} / ${r.maxRegionsAwb}")
                        add("AE / AWB Lock" to "${r.isAeLockAvailable} / ${r.isAwbLockAvailable}")
                        add("Zoom Ratio Range" to "${r.zoomRatioRange ?: "N/A"}")
                        add("Automotive Facing / Loc" to "${r.automotiveLensFacing?.joinToString() ?: "N/A"} / ${r.automotiveLocation ?: "N/A"}")
                    }
                    add("Torch Strength Control" to "${torchDetails.isStrengthControlSupported} (max=${torchDetails.maxTorchLevel}, singleDef=${torchDetails.singleFlashDefaultLevel ?: "N/A"}, torchDef=${torchDetails.torchModeDefaultLevel ?: "N/A"})")
                    add("DeviceSetup (API 35+)" to "${setupReport.isSupported} (id=${setupReport.setupId ?: "N/A"})")
                }
                LabCollapsibleSection("Diagnostics & Characteristics Report", initialExpanded = true) {
                    LabBooleanRow("Flash Unit", currentMeta.flashAvailable, trueLabel = "Available", falseLabel = "None")
                    LabKeyValueList(diagItems, monospace = true)
                    sensorLensReport?.let { sl ->
                        LabKeyValueList(
                            "Sensor (${sl.cameraId})" to "${sl.physicalSizeMm} | ${sl.pixelArraySize} | CFA=${sl.cfaArrangement}",
                            "White / MaxAnalogISO" to "${sl.whiteLevel} / ${sl.maxAnalogSensitivity}",
                            "BlackLvl / Cal1 / Fwd1" to "${sl.hasBlackLevelPattern} / ${sl.hasCalibrationTransform1} / ${sl.hasForwardMatrix1}",
                            "Hyperfocal / MinFocus" to "${sl.hyperfocalDistance} / ${sl.minFocusDistance} D",
                            "Intrinsic / Distortion" to "${sl.hasIntrinsicCalibration} / ${sl.hasLensDistortion}",
                            "CtrlModes / Cropping / Sync" to "${sl.controlModesCount} / ${sl.scalerCroppingType} / ${sl.syncMaxLatency}",
                            "MandatoryStreams / OIS" to "${sl.mandatoryStreamCombinationsCount} / ${sl.oisDataModesCount}",
                            "Target FPS Ranges" to sl.targetFpsRanges.joinToString(),
                            monospace = true,
                        )
                    }
                    LabActionRow(
                        listOf(
                            LabAction("Probe OutputConfiguration", {
                                outputProbe = Camera2CharacteristicsInspector.probeOutputConfiguration()
                            }, style = LabActionStyle.OUTLINED),
                            LabAction("Probe ExtensionSessionConfig", {
                                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    CameraExtensionCharacteristics.EXTENSION_AUTOMATIC
                                } else 0
                                extConfigReport = Camera2ExtensionConfigHelper.inspectExtensionSessionConfiguration(
                                    extensionMode = mode,
                                    executor = ContextCompat.getMainExecutor(context)
                                )
                            }, style = LabActionStyle.OUTLINED),
                            LabAction("Probe CaptureSession Ops", {
                                sessionOpsReport = Camera2SessionOpsHelper.probeSessionOperations(
                                    session = null,
                                    surface = null,
                                    request = null,
                                    outputConfig = null,
                                    executor = ContextCompat.getMainExecutor(context)
                                )
                            }, style = LabActionStyle.OUTLINED),
                        ),
                    )
                    outputProbe?.let { op ->
                        LabKeyValueList(
                            "OutputConfig Surfaces / Base" to "${op.surfaceCount} / ${op.timestampBase}",
                            "ReadoutTS / SensorPixelMode" to "${op.readoutTimestampEnabled} / ${op.sensorPixelModeProbed}",
                            monospace = true,
                        )
                    }
                    extConfigReport?.let { ext ->
                        LabBooleanRow("Extension Executor / Callback", ext.hasExecutor && ext.hasStateCallback, trueLabel = "Valid", falseLabel = "Missing")
                        LabBooleanRow("Extension Postview / API 34+", ext.hasPostviewOutput && ext.api34FeaturesAvailable, trueLabel = "Configured", falseLabel = "Unavailable")
                        LabKeyValueList(
                            "Extension Mode / Outputs" to "${ext.extensionMode} / ${ext.outputCount}",
                            "ColorSpace (Set -> Clear)" to "${ext.colorSpaceName} -> ${ext.colorSpaceClearedName}",
                            monospace = true,
                        )
                    }
                    sessionOpsReport?.let { ops ->
                        LabBooleanRow("Session Supports Offline", ops.supportsOfflineProcessing, trueLabel = "Supported", falseLabel = "Inactive/No")
                        LabKeyValueList(
                            "Offline Switch" to ops.offlineSwitchStatus,
                            "Burst / RepBurst" to "${ops.burstRequestsStatus} | ${ops.repeatingBurstStatus}",
                            "Single / RepSingle" to "${ops.singleRequestStatus} | ${ops.singleRepeatingStatus}",
                            "Finalize / Update Output" to "${ops.finalizeOutputStatus} | ${ops.updateOutputStatus}",
                            monospace = true,
                        )
                    }
                    LabKeyValueList(
                        "Pipeline Req (Keys/Tag/Reproc)" to "${pipelineReport.requestKeysCount} / ${pipelineReport.requestTag} / ${pipelineReport.isReprocessRequest}",
                        "ZSL / BlackLvlLock / Intent" to "${pipelineReport.zslEnabled} / ${pipelineReport.blackLevelLock} / ${pipelineReport.captureIntent}",
                        "Res Cam/Keys/Seq/Frame" to "${pipelineReport.resultCameraId} / ${pipelineReport.resultKeysCount} / ${pipelineReport.resultSequenceId} / ${pipelineReport.resultFrameNumber}",
                        "Skew / FrameDur (ns)" to "${pipelineReport.rollingShutterSkewNs} / ${pipelineReport.frameDurationNs}",
                        "3A States (AE/AF/AWB)" to "${pipelineReport.aeState} / ${pipelineReport.afState} / ${pipelineReport.awbState}",
                        "Session Reproc / Offline" to "${pipelineReport.isReprocessableSession} / ${pipelineReport.supportsOfflineProcessing}",
                        monospace = true,
                    )
                }
            }

            item {
                LabCollapsibleSection("Supported Resolutions", subtitle = "Top JPEG and YUV_420_888 stream sizes", icon = Icons.Default.PhotoSizeSelectLarge, initialExpanded = true) {
                    Text("JPEG Resolutions (Top 5):", style = MaterialTheme.typography.labelMedium)
                    val jpegItems = currentMeta.jpegSizes.take(5).mapIndexed { idx, s ->
                        val mp = String.format(Locale.US, "%.1f", (s.width * s.height) / 1_000_000.0)
                        "JPEG #${idx + 1}" to "${s.width} x ${s.height} ($mp MP)"
                    }
                    LabKeyValueList(jpegItems, monospace = true)
                    Text("YUV_420_888 Resolutions (Top 3):", style = MaterialTheme.typography.labelMedium)
                    LabKeyValueList(currentMeta.yuvSizes.take(3).mapIndexed { idx, s -> "YUV #${idx + 1}" to "${s.width} x ${s.height}" }, monospace = true)
                }
            }
        }
    }

    if (showCtsDialog) CtsScorecardDialog(CameraDiagnosticsMockData.sampleCtsScorecard()) { showCtsDialog = false }
    if (showPipelineVisualizer) {
        Dialog(onDismissRequest = { showPipelineVisualizer = false }) {
            InteractiveCameraPipelineVisualizer(onClose = { showPipelineVisualizer = false }, modifier = Modifier.fillMaxSize())
        }
    }
    if (showAdvancedLab) CameraAdvancedControlsDialog(onDismiss = { showAdvancedLab = false })
}
