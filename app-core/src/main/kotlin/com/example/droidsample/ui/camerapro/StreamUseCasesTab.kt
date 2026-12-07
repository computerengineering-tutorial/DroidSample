package com.example.droidsample.ui.camerapro

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.os.Build
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.CameraStreamUseCasePlanner
import com.example.droidsample.camerapro.StreamUseCaseInfo
import com.example.droidsample.camerapro.StreamUseCaseSource
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/** Filter options for displayed stream use cases in [StreamUseCasesTab]. */
private enum class StreamSourceFilter(val label: String) {
    ALL("All"),
    RECOMMENDED("Recommended Map (API 29+)"),
    SCALER("Scaler Use Cases (API 33+)"),
}

/** Tab UI for inspecting stream use cases and building configurations via [CameraStreamUseCasePlanner]. */
@Composable
internal fun StreamUseCasesTab(
    cameraId: String?,
    planner: CameraStreamUseCasePlanner,
    onRequestCameraPermission: () -> Unit,
    modifier: Modifier = Modifier,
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
        mutableIntStateOf(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) SessionConfiguration.SESSION_REGULAR else 0)
    }

    val filteredUseCases = remember(streamUseCases, sourceFilter) {
        when (sourceFilter) {
            StreamSourceFilter.ALL -> streamUseCases
            StreamSourceFilter.RECOMMENDED -> streamUseCases.filter { it.source == StreamUseCaseSource.RECOMMENDED_MAP }
            StreamSourceFilter.SCALER -> streamUseCases.filter { it.source == StreamUseCaseSource.SCALER_AVAILABLE_STREAM_USE_CASES }
        }
    }

    val streamUseCaseChoices: List<Pair<Long?, String>> = remember(streamUseCases) {
        val discoveredScaler = streamUseCases
            .filter { it.source == StreamUseCaseSource.SCALER_AVAILABLE_STREAM_USE_CASES }
            .map { it.useCaseId to it.useCaseName }
        when {
            discoveredScaler.isNotEmpty() -> listOf<Pair<Long?, String>>(null to "Unset") + discoveredScaler
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(
                null to "Unset",
                CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_DEFAULT.toLong() to "DEFAULT",
                CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_PREVIEW.toLong() to "PREVIEW",
                CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_STILL_CAPTURE.toLong() to "STILL_CAPTURE",
                CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_VIDEO_RECORD.toLong() to "VIDEO_RECORD",
            )
            else -> listOf(null to "Unset (API 33+)")
        }
    }

    val mirrorModeChoices: List<Pair<Int?, String>> = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                null to "Unset",
                OutputConfiguration.MIRROR_MODE_AUTO to "AUTO",
                OutputConfiguration.MIRROR_MODE_NONE to "NONE",
                OutputConfiguration.MIRROR_MODE_H to "H",
                OutputConfiguration.MIRROR_MODE_V to "V",
            )
        } else {
            listOf(null to "Unset (API 33+)")
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Stream Use Cases & Recommended Maps",
                subtitle = "Queries RecommendedStreamConfigurationMap (API 29+) & SCALER_AVAILABLE_STREAM_USE_CASES (API 33+)",
            ) {
                LabQuickActions(
                    "Inspect Stream Use Cases" to { cameraId?.let { inspectResult = planner.inspectStreamUseCases(it) } },
                    style = LabActionStyle.FILLED,
                    enabled = cameraId != null,
                )
                LabChipSelector(StreamSourceFilter.entries, sourceFilter, { sourceFilter = it }, { it.label })
                CameraProResultBanner(
                    result = inspectResult,
                    successSummary = { "Discovered ${it.size} stream use case entry/entries" },
                    onRequestPermission = onRequestCameraPermission,
                )
            }
        }

        if (filteredUseCases.isNotEmpty()) {
            items(filteredUseCases, key = { "${it.source.name}_${it.useCaseId}_${it.useCaseName}" }) { info ->
                val rows = buildList {
                    add("Use Case ID" to info.useCaseId.toString())
                    if (info.supportedFormats.isNotEmpty()) {
                        add("Formats" to info.supportedFormats.joinToString(", ", transform = ::imageFormatLabel))
                    }
                    if (info.availableSizes.isNotEmpty()) {
                        val preview = info.availableSizes.take(4).joinToString(", ") { "${it.width}x${it.height}" }
                        val suffix = if (info.availableSizes.size > 4) " (+${info.availableSizes.size - 4} more)" else ""
                        add("Sizes" to "$preview$suffix")
                    }
                }
                LabSectionCard(
                    title = info.useCaseName,
                    badge = {
                        LabStatusBadge(
                            text = info.source.name,
                            tone = if (info.source == StreamUseCaseSource.SCALER_AVAILABLE_STREAM_USE_CASES) LabTone.PRIMARY else LabTone.NEUTRAL,
                        )
                    },
                ) {
                    LabKeyValueList(items = rows, monospace = true)
                }
            }
        }

        item {
            LabSectionCard(
                title = "OutputConfiguration & SessionConfiguration Builder",
                subtitle = "Configure surface sharing (API 26+), stream use case & mirror mode (API 33+), and SessionConfiguration (API 28+)",
            ) {
                LabSwitchRow("Enable Surface Sharing (API 26+)", enableSurfaceSharing, { enableSurfaceSharing = it })

                Text("Stream Use Case (API 33+)", style = MaterialTheme.typography.labelLarge)
                LabChipSelector(
                    options = streamUseCaseChoices,
                    selected = streamUseCaseChoices.firstOrNull { it.first == selectedStreamUseCase } ?: streamUseCaseChoices.first(),
                    onSelect = { selectedStreamUseCase = it.first },
                    labelProvider = { it.second },
                )

                Text("Mirror Mode (API 33+)", style = MaterialTheme.typography.labelLarge)
                LabChipSelector(
                    options = mirrorModeChoices,
                    selected = mirrorModeChoices.firstOrNull { it.first == selectedMirrorMode } ?: mirrorModeChoices.first(),
                    onSelect = { selectedMirrorMode = it.first },
                    labelProvider = { it.second },
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Text("Session Type (API 28+)", style = MaterialTheme.typography.labelLarge)
                    val sessionTypes = remember {
                        listOf(SessionConfiguration.SESSION_REGULAR to "SESSION_REGULAR", SessionConfiguration.SESSION_HIGH_SPEED to "SESSION_HIGH_SPEED")
                    }
                    LabChipSelector(
                        options = sessionTypes,
                        selected = sessionTypes.firstOrNull { it.first == selectedSessionType } ?: sessionTypes.first(),
                        onSelect = { selectedSessionType = it.first },
                        labelProvider = { it.second },
                    )
                }

                LabQuickActions(
                    "Build OutputConfig" to {
                        withTempSurface { surface ->
                            outputConfigResult = planner.buildOutputConfiguration(
                                surface = surface,
                                streamUseCase = selectedStreamUseCase,
                                mirrorMode = selectedMirrorMode,
                                enableSurfaceSharing = enableSurfaceSharing,
                            )
                        }
                    },
                    "Build SessionConfig" to {
                        withTempSurface { surface ->
                            val outRes = planner.buildOutputConfiguration(
                                surface = surface,
                                streamUseCase = selectedStreamUseCase,
                                mirrorMode = selectedMirrorMode,
                                enableSurfaceSharing = enableSurfaceSharing,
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
                                    },
                                )
                            }
                        }
                    },
                    style = LabActionStyle.TONAL,
                )

                CameraProResultBanner(
                    result = outputConfigResult,
                    successSummary = { cfg ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            "OutputConfiguration ready (useCase=${cfg.streamUseCase}, mirror=${cfg.mirrorMode})"
                        } else {
                            "OutputConfiguration ready (surfaceGroup=${cfg.surfaceGroupId})"
                        }
                    },
                )
                CameraProResultBanner(
                    result = sessionConfigResult,
                    successSummary = { sessionCfg ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            "SessionConfiguration built (type=${sessionCfg.sessionType}, outputs=${sessionCfg.outputConfigurations.size})"
                        } else {
                            "SessionConfiguration built"
                        }
                    },
                )
            }
        }
    }
}
