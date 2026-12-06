package com.example.droidsample.ui.camerapro

import android.graphics.ColorSpace
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.os.Build
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.Camera10BitHdrEngine
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.ColorSpaceProfileInfo
import com.example.droidsample.camerapro.HdrProfileInfo
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueRow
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

    HdrAndColorSpaceTabApi33(
        cameraId = cameraId,
        hdrEngine = hdrEngine,
        onRequestCameraPermission = onRequestCameraPermission,
        modifier = modifier,
    )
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
    var outputConfigResult by remember { mutableStateOf<CameraProResult<OutputConfiguration>?>(null) }

    var selectedProfileId by remember { mutableLongStateOf(DynamicRangeProfiles.HLG10) }
    var selectedImageFormat by remember { mutableIntStateOf(ImageFormat.PRIVATE) }
    var selectedColorSpaceName by remember { mutableStateOf("BT2020_HLG") }

    val availableFormats = remember {
        listOf(
            ImageFormat.PRIVATE,
            ImageFormat.YUV_420_888,
            ImageFormat.JPEG,
            ImageFormat.YCBCR_P010,
            ImageFormat.RAW_SENSOR,
        )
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
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Inspect HDR Profiles",
                            enabled = cameraId != null,
                            onClick = {
                                if (cameraId != null) {
                                    hdrInspectResult = hdrEngine.inspectDynamicRangeProfiles(cameraId)
                                }
                            },
                        ),
                    ),
                )

                CameraProResultBanner(
                    result = hdrInspectResult,
                    successSummary = { list ->
                        "Found ${list.size} dynamic range profile(s) (${list.count { it.is10Bit }} 10-bit)"
                    },
                    onRequestPermission = onRequestCameraPermission,
                )
            }
        }

        if (hdrProfiles.isNotEmpty()) {
            items(hdrProfiles, key = { it.profileId }) { profile ->
                LabSectionCard(
                    title = profile.profileName,
                    badge = {
                        LabStatusBadge(
                            text = if (profile.is10Bit) "10-BIT" else "8-BIT",
                            tone = if (profile.is10Bit) LabTone.SUCCESS else LabTone.NEUTRAL,
                        )
                    },
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LabStatusBadge(
                            text = if (profile.hasExtraLatency) "Extra Latency" else "Low Latency",
                            tone = if (!profile.hasExtraLatency) LabTone.PRIMARY else LabTone.WARNING,
                        )
                    }
                    LabKeyValueRow("Profile ID", profile.profileId.toString(), monospace = true)
                    LabKeyValueRow(
                        "Concurrent Profiles",
                        if (profile.supportedConcurrentProfiles.isEmpty()) {
                            "None"
                        } else {
                            profile.supportedConcurrentProfiles.joinToString(", ")
                        },
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "HDR OutputConfiguration Builder",
                subtitle = "Creates OutputConfiguration(surface) with setDynamicRangeProfile()",
            ) {
                val selectedOption = profileOptions.firstOrNull { it.first == selectedProfileId }
                    ?: profileOptions.first()
                LabChipSelector(
                    options = profileOptions,
                    selected = selectedOption,
                    onSelect = { selectedProfileId = it.first },
                    labelProvider = { it.second },
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Build HDR OutputConfiguration",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                val texture = SurfaceTexture(0)
                                texture.setDefaultBufferSize(1280, 720)
                                val surface = Surface(texture)
                                try {
                                    outputConfigResult = hdrEngine.buildHdrOutputConfiguration(
                                        surface = surface,
                                        dynamicRangeProfile = selectedProfileId,
                                    )
                                } finally {
                                    surface.release()
                                    texture.release()
                                }
                            },
                        ),
                    ),
                )

                CameraProResultBanner(
                    result = outputConfigResult,
                    successSummary = { config ->
                        "Built OutputConfiguration (profile=${config.dynamicRangeProfile}, maxShared=${config.maxSharedSurfaceCount})"
                    },
                )
            }
        }

        item {
            LabSectionCard(
                title = "ColorSpace Profiles (API 34+)",
                subtitle = "Inspect REQUEST_AVAILABLE_COLOR_SPACE_PROFILES per ImageFormat",
            ) {
                LabChipSelector(
                    options = availableFormats,
                    selected = selectedImageFormat,
                    onSelect = { selectedImageFormat = it },
                    labelProvider = { imageFormatLabel(it) },
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Inspect ColorSpace Profiles",
                            enabled = cameraId != null,
                            onClick = {
                                if (cameraId != null) {
                                    colorSpaceResult = hdrEngine.inspectColorSpaceProfiles(
                                        cameraId = cameraId,
                                        imageFormat = selectedImageFormat,
                                    )
                                }
                            },
                        ),
                    ),
                )

                CameraProResultBanner(
                    result = colorSpaceResult,
                    successSummary = { list ->
                        "Found ${list.size} color space profile(s) for ${imageFormatLabel(selectedImageFormat)}"
                    },
                    onRequestPermission = onRequestCameraPermission,
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    HorizontalDivider()
                    Text(
                        text = "Session ColorSpace Target (applyColorSpaceApi34)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    val colorSpaceChoices = remember {
                        listOf(
                            ColorSpace.Named.SRGB,
                            ColorSpace.Named.DISPLAY_P3,
                            ColorSpace.Named.BT2020_HLG,
                            ColorSpace.Named.BT2020_PQ,
                        )
                    }
                    val selectedNamed = colorSpaceChoices.firstOrNull { it.name == selectedColorSpaceName }
                        ?: colorSpaceChoices.first()
                    LabChipSelector(
                        options = colorSpaceChoices,
                        selected = selectedNamed,
                        onSelect = { selectedColorSpaceName = it.name },
                        labelProvider = { it.name },
                    )
                    val matching = colorSpaceProfiles.find { it.colorSpaceName == selectedColorSpaceName }
                    LabKeyValueRow(
                        label = "Selected ColorSpace",
                        value = if (matching != null) {
                            "${matching.colorSpaceName} (id=${matching.colorSpaceId})"
                        } else {
                            "$selectedColorSpaceName (not inspected/reported)"
                        },
                        monospace = true,
                    )
                    var applyColorSpaceStatus by remember { mutableStateOf<String?>(null) }
                    LabActionRow(
                        actions = listOf(
                            LabAction(
                                label = "Apply ColorSpace to SessionConfig",
                                style = LabActionStyle.OUTLINED,
                                onClick = {
                                    val chosen = colorSpaceChoices.first { it.name == selectedColorSpaceName }
                                    val texture = SurfaceTexture(0)
                                    texture.setDefaultBufferSize(1280, 720)
                                    val surface = Surface(texture)
                                    try {
                                        val outConfig = OutputConfiguration(surface)
                                        val sessionConfig = SessionConfiguration(
                                            SessionConfiguration.SESSION_REGULAR,
                                            listOf(outConfig),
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
                                    } finally {
                                        surface.release()
                                        texture.release()
                                    }
                                },
                            ),
                        ),
                    )
                    applyColorSpaceStatus?.let { status ->
                        LabBanner(
                            message = status,
                            tone = if (status.startsWith("Apply failed")) LabTone.ERROR else LabTone.INFO,
                        )
                    }
                }
            }
        }

        if (colorSpaceProfiles.isNotEmpty()) {
            items(
                colorSpaceProfiles,
                key = { "${it.colorSpaceId}_${it.imageFormat}" },
            ) { cs ->
                LabSectionCard(title = cs.colorSpaceName) {
                    LabKeyValueRow("ColorSpace ID", cs.colorSpaceId.toString(), monospace = true)
                    LabKeyValueRow("ImageFormat", imageFormatLabel(cs.imageFormat), monospace = true)
                    LabKeyValueRow(
                        "Supported DR Profiles",
                        if (cs.supportedDynamicRangeProfiles.isEmpty()) {
                            "None"
                        } else {
                            cs.supportedDynamicRangeProfiles.joinToString(", ")
                        },
                        monospace = true,
                    )
                }
            }
        }
    }
}
