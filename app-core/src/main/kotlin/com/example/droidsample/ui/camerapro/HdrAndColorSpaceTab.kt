package com.example.droidsample.ui.camerapro

import android.graphics.ColorSpace
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.Camera10BitHdrEngine
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.ColorSpaceDiagnostics
import com.example.droidsample.camerapro.ColorSpaceProfileInfo
import com.example.droidsample.camerapro.HdrProfileInfo
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/** Tab UI for inspecting 10-bit HDR and color space profiles, gating on Android 13 (API 33+). */
@Composable
internal fun HdrAndColorSpaceTab(
    cameraId: String?,
    hdrEngine: Camera10BitHdrEngine?,
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hdrEngine == null) {
        LabScrollPage(modifier = modifier) {
            CameraProResultBanner(
                result = CameraProResult.Unsupported(
                    reason = "10-bit DynamicRangeProfiles & Camera10BitHdrEngine require Android 13 (API 33). Current SDK: ${Build.VERSION.SDK_INT}.",
                    requiredApiLevel = Build.VERSION_CODES.TIRAMISU,
                ),
                successSummary = { "" },
            )
        }
        return
    }
    HdrAndColorSpaceTabApi33(cameraId, hdrEngine, onRequestCameraPermission, modifier)
}

/** API 33+ implementation of [HdrAndColorSpaceTab] using [Camera10BitHdrEngine]. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun HdrAndColorSpaceTabApi33(
    cameraId: String?,
    hdrEngine: Camera10BitHdrEngine,
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hdrProfiles by hdrEngine.hdrProfiles.collectAsStateWithLifecycle()
    val colorSpaceProfiles by hdrEngine.colorSpaceProfiles.collectAsStateWithLifecycle()

    var hdrInspectResult by remember { mutableStateOf<CameraProResult<List<HdrProfileInfo>>?>(null) }
    var colorSpaceResult by remember { mutableStateOf<CameraProResult<List<ColorSpaceProfileInfo>>?>(null) }
    var drColorSpaceResult by remember { mutableStateOf<CameraProResult<List<String>>?>(null) }
    var outputConfigResult by remember { mutableStateOf<CameraProResult<OutputConfiguration>?>(null) }

    var selectedProfileId by remember { mutableLongStateOf(DynamicRangeProfiles.HLG10) }
    var selectedImageFormat by remember { mutableIntStateOf(ImageFormat.PRIVATE) }
    var selectedColorSpaceName by remember { mutableStateOf("BT2020_HLG") }
    var selectedIlluminant by remember { mutableStateOf("D65") }
    var cctKelvin by remember { mutableIntStateOf(6500) }
    var colorSpaceDiagnostics by remember { mutableStateOf<ColorSpaceDiagnostics?>(null) }

    val availableFormats = remember {
        listOf(ImageFormat.PRIVATE, ImageFormat.YUV_420_888, ImageFormat.JPEG, ImageFormat.YCBCR_P010, ImageFormat.RAW_SENSOR)
    }
    val profileOptions = remember(hdrProfiles) {
        if (hdrProfiles.isNotEmpty()) {
            hdrProfiles.map { it.profileId to it.profileName }
        } else {
            listOf(
                DynamicRangeProfiles.STANDARD to "STANDARD",
                DynamicRangeProfiles.HLG10 to "HLG10",
                DynamicRangeProfiles.HDR10 to "HDR10",
                DynamicRangeProfiles.HDR10_PLUS to "HDR10_PLUS",
            )
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "10-Bit Dynamic Range Profiles (API 33+)",
                subtitle = "Inspect CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES",
            ) {
                LabQuickActions(
                    "Inspect HDR Profiles" to { cameraId?.let { hdrInspectResult = hdrEngine.inspectDynamicRangeProfiles(it) } },
                    style = LabActionStyle.FILLED,
                    enabled = cameraId != null,
                )
                CameraProResultBanner(
                    result = hdrInspectResult,
                    successSummary = { list -> "Found ${list.size} dynamic range profile(s) (${list.count { it.is10Bit }} 10-bit)" },
                    onRequestPermission = onRequestCameraPermission,
                )
            }
        }

        if (hdrProfiles.isNotEmpty()) {
            items(hdrProfiles, key = { it.profileId }) { profile ->
                LabInfoSection(
                    profile.profileName,
                    "Profile ID" to profile.profileId.toString(),
                    "Latency" to if (profile.hasExtraLatency) "Extra Latency" else "Low Latency",
                    "Concurrent Profiles" to (profile.supportedConcurrentProfiles.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "None"),
                    monospace = true,
                    badge = { LabStatusBadge(if (profile.is10Bit) "10-BIT" else "8-BIT", if (profile.is10Bit) LabTone.SUCCESS else LabTone.NEUTRAL) },
                )
            }
        }

        item {
            LabSectionCard(
                title = "HDR OutputConfiguration Builder",
                subtitle = "Creates OutputConfiguration(surface) with setDynamicRangeProfile()",
            ) {
                LabChipSelector(
                    options = profileOptions,
                    selected = profileOptions.firstOrNull { it.first == selectedProfileId } ?: profileOptions.first(),
                    onSelect = { selectedProfileId = it.first },
                    labelProvider = { it.second },
                )
                LabQuickActions(
                    "Build HDR OutputConfiguration" to {
                        withTempSurface { surface ->
                            outputConfigResult = hdrEngine.buildHdrOutputConfiguration(surface = surface, dynamicRangeProfile = selectedProfileId)
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                CameraProResultBanner(
                    result = outputConfigResult,
                    successSummary = { "Built OutputConfiguration (profile=${it.dynamicRangeProfile}, maxShared=${it.maxSharedSurfaceCount})" },
                )
            }
        }

        item {
            LabSectionCard(
                title = "ColorSpace Profiles (API 34+)",
                subtitle = "Inspect REQUEST_AVAILABLE_COLOR_SPACE_PROFILES per ImageFormat",
            ) {
                LabChipSelector(availableFormats, selectedImageFormat, { selectedImageFormat = it }, ::imageFormatLabel)
                LabQuickActions(
                    "Inspect ColorSpace Profiles" to {
                        cameraId?.let { colorSpaceResult = hdrEngine.inspectColorSpaceProfiles(cameraId = it, imageFormat = selectedImageFormat) }
                    },
                    "Spaces for Dynamic Range" to {
                        cameraId?.let {
                            drColorSpaceResult = hdrEngine.inspectColorSpaceProfilesForDynamicRange(
                                cameraId = it,
                                imageFormat = selectedImageFormat,
                                dynamicRangeProfile = selectedProfileId,
                            )
                        }
                    },
                    style = LabActionStyle.FILLED,
                    enabled = cameraId != null,
                )
                CameraProResultBanner(
                    result = colorSpaceResult,
                    successSummary = { "Found ${it.size} color space profile(s) for ${imageFormatLabel(selectedImageFormat)}" },
                    onRequestPermission = onRequestCameraPermission,
                )
                CameraProResultBanner(
                    result = drColorSpaceResult,
                    successSummary = { list -> "DynamicRange spaces: ${list.joinToString("; ").ifEmpty { "None" }}" },
                    onRequestPermission = onRequestCameraPermission,
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    HorizontalDivider()
                    Text("Session ColorSpace Target (applyColorSpaceApi34)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                    val colorSpaceChoices = remember {
                        listOf(ColorSpace.Named.SRGB, ColorSpace.Named.DISPLAY_P3, ColorSpace.Named.BT2020_HLG, ColorSpace.Named.BT2020_PQ)
                    }
                    LabChipSelector(
                        options = colorSpaceChoices,
                        selected = colorSpaceChoices.firstOrNull { it.name == selectedColorSpaceName } ?: colorSpaceChoices.first(),
                        onSelect = { selectedColorSpaceName = it.name },
                        labelProvider = { it.name },
                    )
                    val matching = colorSpaceProfiles.find { it.colorSpaceName == selectedColorSpaceName }
                    LabKeyValueRow(
                        label = "Selected ColorSpace",
                        value = if (matching != null) "${matching.colorSpaceName} (id=${matching.colorSpaceId})" else "$selectedColorSpaceName (not inspected/reported)",
                        monospace = true,
                    )
                    var applyColorSpaceStatus by remember { mutableStateOf<String?>(null) }
                    LabQuickActions(
                        "Apply ColorSpace to SessionConfig" to {
                            val chosen = colorSpaceChoices.first { it.name == selectedColorSpaceName }
                            withTempSurface { surface ->
                                try {
                                    val sessionConfig = SessionConfiguration(
                                        SessionConfiguration.SESSION_REGULAR,
                                        listOf(OutputConfiguration(surface)),
                                        Runnable::run,
                                        object : CameraCaptureSession.StateCallback() {
                                            override fun onConfigured(session: CameraCaptureSession) {}
                                            override fun onConfigureFailed(session: CameraCaptureSession) {}
                                        },
                                    )
                                    hdrEngine.applyColorSpaceApi34(sessionConfig, chosen)
                                    applyColorSpaceStatus = "Applied ${chosen.name} to SessionConfiguration"
                                } catch (t: Throwable) {
                                    applyColorSpaceStatus = "Apply failed: ${t.message}"
                                }
                            }
                        },
                        style = LabActionStyle.OUTLINED,
                    )
                    applyColorSpaceStatus?.let { LabBanner(message = it, tone = if (it.startsWith("Apply failed")) LabTone.ERROR else LabTone.INFO) }
                }
            }
        }

        if (colorSpaceProfiles.isNotEmpty()) {
            items(colorSpaceProfiles, key = { "${it.colorSpaceId}_${it.imageFormat}" }) { cs ->
                LabInfoSection(
                    cs.colorSpaceName,
                    "ColorSpace ID" to cs.colorSpaceId.toString(),
                    "ImageFormat" to imageFormatLabel(cs.imageFormat),
                    "Supported DR Profiles" to (cs.supportedDynamicRangeProfiles.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "None"),
                    monospace = true,
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "ColorSpace Colorimetry & Adaptation",
                subtitle = "Chromaticity, CCT-to-XYZ, Bradford adaptation & DataSpace round-trip",
                initialExpanded = false,
            ) {
                val csChoices = remember {
                    listOf(ColorSpace.Named.SRGB, ColorSpace.Named.DISPLAY_P3, ColorSpace.Named.BT2020_HLG, ColorSpace.Named.BT2020_PQ)
                }
                val illuminants = remember { listOf("D65", "D50", "D55", "D60", "D75", "A", "B", "C", "E") }
                LabChipSelector(
                    options = csChoices,
                    selected = csChoices.firstOrNull { it.name == selectedColorSpaceName } ?: csChoices.first(),
                    onSelect = { selectedColorSpaceName = it.name },
                    labelProvider = { it.name },
                )
                LabChipSelector(
                    options = illuminants,
                    selected = selectedIlluminant,
                    onSelect = { selectedIlluminant = it },
                    labelProvider = { it },
                )
                LabLabeledSlider(
                    label = "CCT (Kelvin)",
                    value = cctKelvin.toFloat(),
                    onValueChange = { cctKelvin = it.toInt() },
                    valueText = "${cctKelvin}K",
                    valueRange = 2700f..9000f,
                )
                LabQuickActions(
                    "Analyze ColorSpace" to {
                        val chosen = csChoices.firstOrNull { it.name == selectedColorSpaceName } ?: ColorSpace.Named.SRGB
                        colorSpaceDiagnostics = hdrEngine.analyzeColorSpace(chosen, cctKelvin, selectedIlluminant)
                    },
                    style = LabActionStyle.TONAL,
                )
                colorSpaceDiagnostics?.let { diag ->
                    LabBooleanList(
                        "Is sRGB" to diag.isSrgb,
                        "Is Wide Gamut" to diag.isWideGamut,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                    LabKeyValueList(
                        "ColorSpace" to diag.colorSpaceName,
                        "Model" to "${diag.model} (${diag.componentCount} ch)",
                        "Range" to "[${diag.minValue}, ${diag.maxValue}]",
                        "DataSpace ID" to (diag.dataSpaceId?.toString() ?: "N/A"),
                        "DataSpace Round-Trip" to (diag.roundTripColorSpaceName ?: "N/A"),
                        "Adapted White" to diag.adaptedWhiteName,
                        "CCT White XYZ" to diag.whiteXyz,
                        "Adaptation Row 0" to diag.d65ToD50MatrixSample,
                        "RGB->XYZ Sample" to diag.sampleTransformRgbToXyz,
                        "Connected sRGB Out" to diag.sampleConnectedOutput,
                        "Matched sRGB" to (diag.matchedSrgbName ?: "None"),
                        monospace = true,
                    )
                }
            }
        }
    }
}
