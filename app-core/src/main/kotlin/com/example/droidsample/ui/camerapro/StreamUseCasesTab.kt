package com.example.droidsample.ui.camerapro

import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.os.Build
import android.view.Surface
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.CameraStreamUseCasePlanner
import com.example.droidsample.camerapro.StreamUseCaseInfo
import com.example.droidsample.camerapro.StreamUseCaseSource

/** Filter options for displayed stream use cases in [StreamUseCasesTab]. */
private enum class StreamSourceFilter(val label: String) {
    ALL("All"),
    RECOMMENDED("Recommended Map (API 29+)"),
    SCALER("Scaler Use Cases (API 33+)")
}

/** Tab UI for inspecting stream use cases and building configurations via [CameraStreamUseCasePlanner]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StreamUseCasesTab(
    cameraId: String?,
    planner: CameraStreamUseCasePlanner,
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val streamUseCases by planner.streamUseCases.collectAsStateWithLifecycle()

    var inspectResult by remember { mutableStateOf<CameraProResult<List<StreamUseCaseInfo>>?>(null) }
    var outputConfigResult by remember { mutableStateOf<CameraProResult<OutputConfiguration>?>(null) }
    var sessionConfigResult by remember { mutableStateOf<CameraProResult<SessionConfiguration>?>(null) }

    var sourceFilter by remember { mutableStateOf(StreamSourceFilter.ALL) }
    var enableSurfaceSharing by remember { mutableStateOf(false) }
    var selectedStreamUseCase by remember { mutableStateOf<Long?>(null) }
    var selectedMirrorMode by remember { mutableStateOf<Int?>(null) }
    var selectedSessionType by remember {
        mutableIntStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                SessionConfiguration.SESSION_REGULAR
            } else {
                0
            }
        )
    }

    val filteredUseCases = remember(streamUseCases, sourceFilter) {
        when (sourceFilter) {
            StreamSourceFilter.ALL -> streamUseCases
            StreamSourceFilter.RECOMMENDED ->
                streamUseCases.filter { it.source == StreamUseCaseSource.RECOMMENDED_MAP }
            StreamSourceFilter.SCALER ->
                streamUseCases.filter { it.source == StreamUseCaseSource.SCALER_AVAILABLE_STREAM_USE_CASES }
        }
    }

    val streamUseCaseChoices: List<Pair<Long?, String>> = remember(streamUseCases) {
        val discoveredScaler = streamUseCases
            .filter { it.source == StreamUseCaseSource.SCALER_AVAILABLE_STREAM_USE_CASES }
            .map { it.useCaseId to it.useCaseName }
        if (discoveredScaler.isNotEmpty()) {
            listOf<Pair<Long?, String>>(null to "Unset") + discoveredScaler
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                null to "Unset",
                CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_DEFAULT.toLong() to "DEFAULT",
                CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_PREVIEW.toLong() to "PREVIEW",
                CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_STILL_CAPTURE.toLong() to "STILL_CAPTURE",
                CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_VIDEO_RECORD.toLong() to "VIDEO_RECORD"
            )
        } else {
            listOf(null to "Unset (API 33+)")
        }
    }

    val mirrorModeChoices: List<Pair<Int?, String>> = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                null to "Unset",
                OutputConfiguration.MIRROR_MODE_AUTO to "AUTO",
                OutputConfiguration.MIRROR_MODE_NONE to "NONE",
                OutputConfiguration.MIRROR_MODE_H to "H",
                OutputConfiguration.MIRROR_MODE_V to "V"
            )
        } else {
            listOf(null to "Unset (API 33+)")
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
                title = "Stream Use Cases & Recommended Maps",
                subtitle = "Queries RecommendedStreamConfigurationMap (API 29+) & SCALER_AVAILABLE_STREAM_USE_CASES (API 33+)"
            ) {
                Button(
                    onClick = {
                        if (cameraId != null) {
                            inspectResult = planner.inspectStreamUseCases(cameraId)
                        }
                    },
                    enabled = cameraId != null
                ) {
                    Text("Inspect Stream Use Cases")
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StreamSourceFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = sourceFilter == filter,
                            onClick = { sourceFilter = filter },
                            label = { Text(filter.label) }
                        )
                    }
                }

                CameraProResultBanner(
                    result = inspectResult,
                    successSummary = { list -> "Discovered ${list.size} stream use case entry/entries" },
                    onRequestPermission = onRequestCameraPermission
                )
            }
        }

        if (filteredUseCases.isNotEmpty()) {
            items(
                filteredUseCases,
                key = { "${it.source.name}_${it.useCaseId}_${it.useCaseName}" }
            ) { info ->
                SectionCard(title = info.useCaseName) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusBadge(
                            text = info.source.name,
                            highlighted = info.source == StreamUseCaseSource.SCALER_AVAILABLE_STREAM_USE_CASES
                        )
                    }
                    KeyValueRow("Use Case ID", info.useCaseId.toString())
                    if (info.supportedFormats.isNotEmpty()) {
                        KeyValueRow(
                            "Formats",
                            info.supportedFormats.joinToString(", ") { imageFormatLabel(it) }
                        )
                    }
                    if (info.availableSizes.isNotEmpty()) {
                        val previewSizes = info.availableSizes.take(4)
                            .joinToString(", ") { "${it.width}x${it.height}" }
                        val suffix = if (info.availableSizes.size > 4) {
                            " (+${info.availableSizes.size - 4} more)"
                        } else {
                            ""
                        }
                        KeyValueRow("Sizes", "$previewSizes$suffix")
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "OutputConfiguration & SessionConfiguration Builder",
                subtitle = "Configure surface sharing (API 26+), stream use case & mirror mode (API 33+), and SessionConfiguration (API 28+)"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Enable Surface Sharing (API 26+)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = enableSurfaceSharing,
                        onCheckedChange = { enableSurfaceSharing = it }
                    )
                }

                Text(
                    text = "Stream Use Case (API 33+)",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    streamUseCaseChoices.forEach { (id, label) ->
                        FilterChip(
                            selected = selectedStreamUseCase == id,
                            onClick = { selectedStreamUseCase = id },
                            label = { Text(label) }
                        )
                    }
                }

                Text(
                    text = "Mirror Mode (API 33+)",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    mirrorModeChoices.forEach { (mode, label) ->
                        FilterChip(
                            selected = selectedMirrorMode == mode,
                            onClick = { selectedMirrorMode = mode },
                            label = { Text(label) }
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Text(
                        text = "Session Type (API 28+)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedSessionType == SessionConfiguration.SESSION_REGULAR,
                            onClick = { selectedSessionType = SessionConfiguration.SESSION_REGULAR },
                            label = { Text("SESSION_REGULAR") }
                        )
                        FilterChip(
                            selected = selectedSessionType == SessionConfiguration.SESSION_HIGH_SPEED,
                            onClick = { selectedSessionType = SessionConfiguration.SESSION_HIGH_SPEED },
                            label = { Text("SESSION_HIGH_SPEED") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val texture = SurfaceTexture(0)
                            texture.setDefaultBufferSize(1280, 720)
                            val surface = Surface(texture)
                            try {
                                outputConfigResult = planner.buildOutputConfiguration(
                                    surface = surface,
                                    streamUseCase = selectedStreamUseCase,
                                    mirrorMode = selectedMirrorMode,
                                    enableSurfaceSharing = enableSurfaceSharing
                                )
                            } finally {
                                surface.release()
                                texture.release()
                            }
                        }
                    ) {
                        Text("Build OutputConfig")
                    }

                    Button(
                        onClick = {
                            val texture = SurfaceTexture(0)
                            texture.setDefaultBufferSize(1280, 720)
                            val surface = Surface(texture)
                            try {
                                val outRes = planner.buildOutputConfiguration(
                                    surface = surface,
                                    streamUseCase = selectedStreamUseCase,
                                    mirrorMode = selectedMirrorMode,
                                    enableSurfaceSharing = enableSurfaceSharing
                                )
                                outputConfigResult = outRes
                                if (outRes is CameraProResult.Success) {
                                    sessionConfigResult = planner.buildSessionConfiguration(
                                        sessionType = selectedSessionType,
                                        outputConfigurations = listOf(outRes.data),
                                        executor = ContextCompat.getMainExecutor(context),
                                        stateCallback = object : CameraCaptureSession.StateCallback() {
                                            override fun onConfigured(session: CameraCaptureSession) {}
                                            override fun onConfigureFailed(session: CameraCaptureSession) {}
                                        }
                                    )
                                }
                            } finally {
                                surface.release()
                                texture.release()
                            }
                        }
                    ) {
                        Text("Build SessionConfig")
                    }
                }

                CameraProResultBanner(
                    result = outputConfigResult,
                    successSummary = { cfg ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            "OutputConfiguration ready (useCase=${cfg.streamUseCase}, mirror=${cfg.mirrorMode})"
                        } else {
                            "OutputConfiguration ready (surfaceGroup=${cfg.surfaceGroupId})"
                        }
                    }
                )

                CameraProResultBanner(
                    result = sessionConfigResult,
                    successSummary = { sessionCfg ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            "SessionConfiguration built (type=${sessionCfg.sessionType}, outputs=${sessionCfg.outputConfigurations.size})"
                        } else {
                            "SessionConfiguration built"
                        }
                    }
                )
            }
        }
    }
}
