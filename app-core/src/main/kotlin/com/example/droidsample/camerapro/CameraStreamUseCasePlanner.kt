package com.example.droidsample.camerapro

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.RecommendedStreamConfigurationMap
import android.hardware.camera2.params.SessionConfiguration
import android.os.Build
import android.view.Surface
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * Inspects Camera2 recommended stream configurations (API 29+) and scaler stream use cases (API 33+),
 * and constructs [OutputConfiguration] and [SessionConfiguration] (API 28+) objects.
 */
class CameraStreamUseCasePlanner(
    private val cameraManager: CameraManager
) {
    private val _streamUseCases = MutableStateFlow<List<StreamUseCaseInfo>>(emptyList())
    val streamUseCases: StateFlow<List<StreamUseCaseInfo>> = _streamUseCases.asStateFlow()

    /**
     * Inspects both [RecommendedStreamConfigurationMap] (API 29+) and
     * [CameraCharacteristics.SCALER_AVAILABLE_STREAM_USE_CASES] (API 33+) for [cameraId].
     */
    fun inspectStreamUseCases(cameraId: String): CameraProResult<List<StreamUseCaseInfo>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return CameraProResult.Unsupported(
                reason = "RecommendedStreamConfigurationMap requires Android 10 (API 29)",
                requiredApiLevel = Build.VERSION_CODES.Q
            )
        }

        return try {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            val results = mutableListOf<StreamUseCaseInfo>()

            results += inspectRecommendedMapsApi29(characteristics)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                results += inspectScalerStreamUseCasesApi33(characteristics)
            }

            _streamUseCases.value = results
            CameraProResult.Success(results)
        } catch (e: SecurityException) {
            CameraProResult.PermissionDenied("android.permission.CAMERA")
        } catch (e: Exception) {
            CameraProResult.Error("Failed to inspect stream use cases for $cameraId", e)
        }
    }

    /**
     * Builds an [OutputConfiguration] with optional surface sharing (API 26+),
     * stream use case (API 33+), and mirror mode (API 33+).
     */
    fun buildOutputConfiguration(
        surface: Surface,
        streamUseCase: Long? = null,
        mirrorMode: Int? = null,
        enableSurfaceSharing: Boolean = false
    ): CameraProResult<OutputConfiguration> {
        return try {
            val config = OutputConfiguration(surface)

            if (enableSurfaceSharing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                enableSurfaceSharingApi26(config)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                configureStreamUseCaseAndMirrorApi33(config, streamUseCase, mirrorMode)
            }

            CameraProResult.Success(config)
        } catch (e: IllegalArgumentException) {
            CameraProResult.Error("Invalid OutputConfiguration parameters", e)
        } catch (e: Exception) {
            CameraProResult.Error("Failed to build OutputConfiguration", e)
        }
    }

    /**
     * Builds a [SessionConfiguration] (API 28+) from the provided [outputConfigurations].
     */
    fun buildSessionConfiguration(
        sessionType: Int = SessionConfiguration.SESSION_REGULAR,
        outputConfigurations: List<OutputConfiguration>,
        executor: Executor,
        stateCallback: CameraCaptureSession.StateCallback
    ): CameraProResult<SessionConfiguration> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return CameraProResult.Unsupported(
                reason = "SessionConfiguration requires Android 9 (API 28)",
                requiredApiLevel = Build.VERSION_CODES.P
            )
        }

        return try {
            val sessionConfig = createSessionConfigurationApi28(
                sessionType = sessionType,
                outputConfigurations = outputConfigurations,
                executor = executor,
                stateCallback = stateCallback
            )
            CameraProResult.Success(sessionConfig)
        } catch (e: Exception) {
            CameraProResult.Error("Failed to build SessionConfiguration", e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun inspectRecommendedMapsApi29(
        characteristics: CameraCharacteristics
    ): List<StreamUseCaseInfo> {
        val useCases = listOf(
            RecommendedStreamConfigurationMap.USECASE_PREVIEW to "USECASE_PREVIEW",
            RecommendedStreamConfigurationMap.USECASE_RECORD to "USECASE_RECORD",
            RecommendedStreamConfigurationMap.USECASE_VIDEO_SNAPSHOT to "USECASE_VIDEO_SNAPSHOT",
            RecommendedStreamConfigurationMap.USECASE_RAW to "USECASE_RAW",
            RecommendedStreamConfigurationMap.USECASE_ZSL to "USECASE_ZSL"
        )

        return useCases.mapNotNull { (useCaseId, name) ->
            val map = characteristics.getRecommendedStreamConfigurationMap(useCaseId)
                ?: return@mapNotNull null

            val formats = map.outputFormats.toList().sorted()
            val sizes = formats.firstOrNull()?.let { primaryFormat ->
                map.getOutputSizes(primaryFormat)
                    ?.map { SizeInfo(it.width, it.height) }
                    .orEmpty()
            }.orEmpty()

            StreamUseCaseInfo(
                useCaseName = name,
                useCaseId = useCaseId.toLong(),
                source = StreamUseCaseSource.RECOMMENDED_MAP,
                supportedFormats = formats,
                availableSizes = sizes
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun inspectScalerStreamUseCasesApi33(
        characteristics: CameraCharacteristics
    ): List<StreamUseCaseInfo> {
        val available = characteristics.get(CameraCharacteristics.SCALER_AVAILABLE_STREAM_USE_CASES)
            ?: return emptyList()

        return available.map { useCaseId ->
            StreamUseCaseInfo(
                useCaseName = scalerUseCaseName(useCaseId),
                useCaseId = useCaseId,
                source = StreamUseCaseSource.SCALER_AVAILABLE_STREAM_USE_CASES
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun enableSurfaceSharingApi26(config: OutputConfiguration) {
        config.enableSurfaceSharing()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun configureStreamUseCaseAndMirrorApi33(
        config: OutputConfiguration,
        streamUseCase: Long?,
        mirrorMode: Int?
    ) {
        if (streamUseCase != null) {
            config.setStreamUseCase(streamUseCase)
        }
        if (mirrorMode != null) {
            config.setMirrorMode(mirrorMode)
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createSessionConfigurationApi28(
        sessionType: Int,
        outputConfigurations: List<OutputConfiguration>,
        executor: Executor,
        stateCallback: CameraCaptureSession.StateCallback
    ): SessionConfiguration {
        return SessionConfiguration(sessionType, outputConfigurations, executor, stateCallback)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun scalerUseCaseName(useCaseId: Long): String {
        return when (useCaseId) {
            CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_DEFAULT.toLong() -> "DEFAULT"
            CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_PREVIEW.toLong() -> "PREVIEW"
            CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_STILL_CAPTURE.toLong() -> "STILL_CAPTURE"
            CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_VIDEO_RECORD.toLong() -> "VIDEO_RECORD"
            CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_PREVIEW_VIDEO_STILL.toLong() -> "PREVIEW_VIDEO_STILL"
            CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_VIDEO_CALL.toLong() -> "VIDEO_CALL"
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    useCaseId == CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_CROPPED_RAW.toLong()
                ) {
                    "CROPPED_RAW"
                } else {
                    "STREAM_USE_CASE_$useCaseId"
                }
            }
        }
    }
}
