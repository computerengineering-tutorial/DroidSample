package com.example.droidsample.ui.camerapro

import android.graphics.ColorSpace
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.os.Build
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.Camera10BitHdrEngine
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.ColorSpaceProfileInfo
import com.example.droidsample.camerapro.HdrProfileInfo

/** Tab UI for inspecting 10-bit HDR and color space profiles, gating on Android 13 (API 33+). */
@Composable
internal fun HdrAndColorSpaceTab(
    cameraId: String?,
    hdrEngine: Camera10BitHdrEngine?,
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hdrEngine == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CameraProResultBanner(
                result = CameraProResult.Unsupported(
                    reason = "10-bit DynamicRangeProfiles & Camera10BitHdrEngine require Android 13 (API 33). Current SDK: ${Build.VERSION.SDK_INT}.",
                    requiredApiLevel = Build.VERSION_CODES.TIRAMISU
                ),
                successSummary = { "" }
            )
        }
        return
    }

    HdrAndColorSpaceTabApi33(
        cameraId = cameraId,
        hdrEngine = hdrEngine,
        onRequestCameraPermission = onRequestCameraPermission,
        modifier = modifier
    )
}

/** API 33+ implementation of [HdrAndColorSpaceTab] using [Camera10BitHdrEngine]. */
@OptIn(ExperimentalLayoutApi::class)
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun HdrAndColorSpaceTabApi33(
    cameraId: String?,
    hdrEngine: Camera10BitHdrEngine,
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier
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
            ImageFormat.RAW_SENSOR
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
                DynamicRangeProfiles.HDR10_PLUS to "HDR10_PLUS"
            )
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "10-Bit Dynamic Range Profiles (API 33+)",
                subtitle = "Inspect CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (cameraId != null) {
                                hdrInspectResult = hdrEngine.inspectDynamicRangeProfiles(cameraId)
                            }
                        },
                        enabled = cameraId != null
                    ) {
                        Text("Inspect HDR Profiles")
                    }
                }

                CameraProResultBanner(
                    result = hdrInspectResult,
                    successSummary = { list ->
                        "Found ${list.size} dynamic range profile(s) (${list.count { it.is10Bit }} 10-bit)"
                    },
                    onRequestPermission = onRequestCameraPermission
                )
            }
        }

        if (hdrProfiles.isNotEmpty()) {
            items(hdrProfiles, key = { it.profileId }) { profile ->
                SectionCard(title = profile.profileName) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            text = if (profile.is10Bit) "10-BIT" else "8-BIT",
                            highlighted = profile.is10Bit
                        )
                        StatusBadge(
                            text = if (profile.hasExtraLatency) "Extra Latency" else "Low Latency",
                            highlighted = !profile.hasExtraLatency
                        )
                    }
                    KeyValueRow("Profile ID", profile.profileId.toString())
                    KeyValueRow(
                        "Concurrent Profiles",
                        if (profile.supportedConcurrentProfiles.isEmpty()) {
                            "None"
                        } else {
                            profile.supportedConcurrentProfiles.joinToString(", ")
                        }
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "HDR OutputConfiguration Builder",
                subtitle = "Creates OutputConfiguration(surface) with setDynamicRangeProfile()"
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    profileOptions.forEach { (id, name) ->
                        FilterChip(
                            selected = selectedProfileId == id,
                            onClick = { selectedProfileId = id },
                            label = { Text(name) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val texture = SurfaceTexture(0)
                        texture.setDefaultBufferSize(1280, 720)
                        val surface = Surface(texture)
                        try {
                            outputConfigResult = hdrEngine.buildHdrOutputConfiguration(
                                surface = surface,
                                dynamicRangeProfile = selectedProfileId
                            )
                        } finally {
                            surface.release()
                            texture.release()
                        }
                    }
                ) {
                    Text("Build HDR OutputConfiguration")
                }

                CameraProResultBanner(
                    result = outputConfigResult,
                    successSummary = { config ->
                        "Built OutputConfiguration (profile=${config.dynamicRangeProfile}, maxShared=${config.maxSharedSurfaceCount})"
                    }
                )
            }
        }

        item {
            SectionCard(
                title = "ColorSpace Profiles (API 34+)",
                subtitle = "Inspect REQUEST_AVAILABLE_COLOR_SPACE_PROFILES per ImageFormat"
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableFormats.forEach { fmt ->
                        FilterChip(
                            selected = selectedImageFormat == fmt,
                            onClick = { selectedImageFormat = fmt },
                            label = { Text(imageFormatLabel(fmt)) }
                        )
                    }
                }

                Button(
                    onClick = {
                        if (cameraId != null) {
                            colorSpaceResult = hdrEngine.inspectColorSpaceProfiles(
                                cameraId = cameraId,
                                imageFormat = selectedImageFormat
                            )
                        }
                    },
                    enabled = cameraId != null
                ) {
                    Text("Inspect ColorSpace Profiles")
                }

                CameraProResultBanner(
                    result = colorSpaceResult,
                    successSummary = { list ->
                        "Found ${list.size} color space profile(s) for ${imageFormatLabel(selectedImageFormat)}"
                    },
                    onRequestPermission = onRequestCameraPermission
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    HorizontalDivider()
                    Text(
                        text = "Session ColorSpace Target (applyColorSpaceApi34)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )
                    val colorSpaceChoices = remember {
                        listOf(
                            ColorSpace.Named.SRGB,
                            ColorSpace.Named.DISPLAY_P3,
                            ColorSpace.Named.BT2020_HLG,
                            ColorSpace.Named.BT2020_PQ
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        colorSpaceChoices.forEach { named ->
                            FilterChip(
                                selected = selectedColorSpaceName == named.name,
                                onClick = { selectedColorSpaceName = named.name },
                                label = { Text(named.name) }
                            )
                        }
                    }
                    val matching = colorSpaceProfiles.find { it.colorSpaceName == selectedColorSpaceName }
                    KeyValueRow(
                        label = "Selected ColorSpace",
                        value = if (matching != null) {
                            "${matching.colorSpaceName} (id=${matching.colorSpaceId})"
                        } else {
                            "$selectedColorSpaceName (not inspected/reported)"
                        }
                    )
                    var applyColorSpaceStatus by remember { mutableStateOf<String?>(null) }
                    OutlinedButton(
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
                                    }
                                )
                                hdrEngine.applyColorSpaceApi34(sessionConfig, chosen)
                                applyColorSpaceStatus = "Applied ${chosen.name} to SessionConfiguration"
                            } catch (t: Throwable) {
                                applyColorSpaceStatus = "Apply failed: ${t.message}"
                            } finally {
                                surface.release()
                                texture.release()
                            }
                        }
                    ) {
                        Text("Apply ColorSpace to SessionConfig")
                    }
                    applyColorSpaceStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (colorSpaceProfiles.isNotEmpty()) {
            items(
                colorSpaceProfiles,
                key = { "${it.colorSpaceId}_${it.imageFormat}" }
            ) { cs ->
                SectionCard(title = cs.colorSpaceName) {
                    KeyValueRow("ColorSpace ID", cs.colorSpaceId.toString())
                    KeyValueRow("ImageFormat", imageFormatLabel(cs.imageFormat))
                    KeyValueRow(
                        "Supported DR Profiles",
                        if (cs.supportedDynamicRangeProfiles.isEmpty()) {
                            "None"
                        } else {
                            cs.supportedDynamicRangeProfiles.joinToString(", ")
                        }
                    )
                }
            }
        }
    }
}
