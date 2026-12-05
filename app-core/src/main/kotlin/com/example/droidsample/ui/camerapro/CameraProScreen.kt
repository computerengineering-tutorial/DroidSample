package com.example.droidsample.ui.camerapro

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.droidsample.camerapro.Camera10BitHdrEngine
import com.example.droidsample.camerapro.CameraIspPipelineLab
import com.example.droidsample.camerapro.CameraStreamUseCasePlanner
import com.example.droidsample.camerapro.EglOffscreenRenderer

/** Navigation tabs within [CameraProScreen]. */
private enum class CameraProTab(val title: String) {
    HDR_AND_COLOR("10-bit HDR & Color"),
    STREAM_USE_CASES("Stream Use Cases"),
    ISP_PIPELINE("ISP Pipeline Lab"),
    EGL_OFFSCREEN("EGL14 Offscreen")
}

/** Camera selector entry pairing a camera ID with its lens facing label. */
private data class CameraEntry(
    val id: String,
    val facingLabel: String
)

/** Top-level screen for the Camera Pro showcase covering HDR, stream use cases, ISP, and EGL14. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CameraProScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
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

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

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
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = CameraProTab.entries

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Camera2 Pro & EGL14") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (cameraEntries.isEmpty()) {
                                "No Camera2 devices detected"
                            } else {
                                "Target Camera ID"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                        if (!hasCameraPermission) {
                            TextButton(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            ) {
                                Text("Grant CAMERA")
                            }
                        } else {
                            StatusBadge(text = "CAMERA Granted", highlighted = true)
                        }
                    }

                    if (cameraEntries.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            cameraEntries.forEach { entry ->
                                FilterChip(
                                    selected = selectedCameraId == entry.id,
                                    onClick = { selectedCameraId = entry.id },
                                    label = { Text("ID ${entry.id} (${entry.facingLabel})") }
                                )
                            }
                        }
                    }
                }
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) }
                    )
                }
            }

            when (tabs[selectedTabIndex]) {
                CameraProTab.HDR_AND_COLOR -> HdrAndColorSpaceTab(
                    cameraId = selectedCameraId,
                    hdrEngine = hdrEngine,
                    onRequestCameraPermission = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.padding(top = 12.dp)
                )
                CameraProTab.STREAM_USE_CASES -> StreamUseCasesTab(
                    cameraId = selectedCameraId,
                    planner = streamPlanner,
                    onRequestCameraPermission = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.padding(top = 12.dp)
                )
                CameraProTab.ISP_PIPELINE -> IspPipelineLabTab(
                    cameraId = selectedCameraId,
                    cameraManager = cameraManager,
                    ispLab = ispLab,
                    onRequestCameraPermission = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.padding(top = 12.dp)
                )
                CameraProTab.EGL_OFFSCREEN -> EglOffscreenTab(
                    renderer = eglRenderer,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}
