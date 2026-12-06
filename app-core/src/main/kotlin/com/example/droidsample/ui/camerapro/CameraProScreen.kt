package com.example.droidsample.ui.camerapro

import android.Manifest
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.camerapro.Camera10BitHdrEngine
import com.example.droidsample.camerapro.CameraIspPipelineLab
import com.example.droidsample.camerapro.CameraStreamUseCasePlanner
import com.example.droidsample.camerapro.EglOffscreenRenderer
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState

/** Navigation tabs within [CameraProScreen]. */
private enum class CameraProTab(val title: String) {
    HDR_AND_COLOR("10-bit HDR & Color"),
    STREAM_USE_CASES("Stream Use Cases"),
    ISP_PIPELINE("ISP Pipeline Lab"),
    EGL_OFFSCREEN("EGL14 Offscreen"),
}

/** Camera selector entry pairing a camera ID with its lens facing label. */
private data class CameraEntry(
    val id: String,
    val facingLabel: String,
)

/** Top-level screen for the Camera Pro showcase covering HDR, stream use cases, ISP, and EGL14. */
@Composable
fun CameraProScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cameraManager = remember(context) {
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    }

    val hdrEngine = remember(cameraManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Camera10BitHdrEngine(cameraManager)
        } else {
            null
        }
    }
    val streamPlanner = remember(cameraManager) { CameraStreamUseCasePlanner(cameraManager) }
    val ispLab = remember(cameraManager) { CameraIspPipelineLab(cameraManager) }
    val eglRenderer = remember { EglOffscreenRenderer() }

    val permissionState = rememberLabPermissionState(listOf(Manifest.permission.CAMERA))
    val hasCameraPermission = permissionState.allGranted

    val cameraEntries = remember(cameraManager, hasCameraPermission) {
        runCatching {
            cameraManager.cameraIdList.map { id ->
                val facing = runCatching {
                    when (
                        cameraManager.getCameraCharacteristics(id)
                            .get(CameraCharacteristics.LENS_FACING)
                    ) {
                        CameraCharacteristics.LENS_FACING_BACK -> "Back"
                        CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                        CameraCharacteristics.LENS_FACING_EXTERNAL -> "External"
                        else -> "Unknown"
                    }
                }.getOrDefault("Camera")
                CameraEntry(id = id, facingLabel = facing)
            }
        }.getOrDefault(emptyList())
    }

    var selectedCameraId by remember(cameraEntries) {
        mutableStateOf(cameraEntries.firstOrNull()?.id)
    }
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = CameraProTab.entries

    DroidLabScaffold(
        title = "Camera2 Pro & EGL14",
        subtitle = "10-bit HDR • Stream Use Cases • ISP • EGL14",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(title = it.title) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        actions = {
            LabStatusBadge(
                text = if (hasCameraPermission) "CAMERA Granted" else "No Permission",
                tone = if (hasCameraPermission) LabTone.SUCCESS else LabTone.WARNING,
                modifier = Modifier.padding(end = DroidSpacing.sm),
            )
        },
        topBanner = {
            Column(modifier = Modifier.fillMaxWidth()) {
                LabPermissionBanner(
                    state = permissionState,
                    title = "Camera Permission Required",
                    description = "Grant CAMERA permission to inspect Camera2 characteristics and run live ISP captures.",
                    actionLabel = "Grant CAMERA",
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DroidSpacing.lg, vertical = DroidSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                    ) {
                        if (cameraEntries.isEmpty()) {
                            LabBanner(
                                message = "No Camera2 devices detected",
                                tone = LabTone.WARNING,
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Target Camera ID",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            val selectedEntry = cameraEntries.firstOrNull { it.id == selectedCameraId }
                                ?: cameraEntries.first()
                            LabChipSelector(
                                options = cameraEntries,
                                selected = selectedEntry,
                                onSelect = { selectedCameraId = it.id },
                                labelProvider = { "ID ${it.id} (${it.facingLabel})" },
                                scrollable = true,
                            )
                        }
                    }
                }
            }
        },
    ) {
        when (tabs[selectedTabIndex]) {
            CameraProTab.HDR_AND_COLOR -> HdrAndColorSpaceTab(
                cameraId = selectedCameraId,
                hdrEngine = hdrEngine,
                onRequestCameraPermission = { permissionState.launchRequest() },
            )
            CameraProTab.STREAM_USE_CASES -> StreamUseCasesTab(
                cameraId = selectedCameraId,
                planner = streamPlanner,
                onRequestCameraPermission = { permissionState.launchRequest() },
            )
            CameraProTab.ISP_PIPELINE -> IspPipelineLabTab(
                cameraId = selectedCameraId,
                cameraManager = cameraManager,
                ispLab = ispLab,
                onRequestCameraPermission = { permissionState.launchRequest() },
            )
            CameraProTab.EGL_OFFSCREEN -> EglOffscreenTab(
                renderer = eglRenderer,
            )
        }
    }
}
