package com.example.droidsample.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.RecommendedStreamConfigurationMap
import android.hardware.camera2.params.SessionConfiguration
import android.media.ExifInterface
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Range
import android.util.Rational
import android.util.Size
import android.util.SizeF
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Executor

// =========================================================================================
// 1. Camera2ManagerDiagnostics: Availability, Torch, Concurrency, Extensions & DeviceSetup
// =========================================================================================

/**
 * Snapshot of hardware torch strength capabilities and current level for a camera device.
 */
data class TorchStrengthDetails(
    val cameraId: String,
    val hasFlashUnit: Boolean,
    val isStrengthControlSupported: Boolean,
    val currentLevel: Int,
    val defaultTorchLevel: Int,
    val maxTorchLevel: Int,
    val singleFlashDefaultLevel: Int? = null,
    val singleFlashMaxLevel: Int? = null,
    val torchModeDefaultLevel: Int? = null,
    val torchModeMaxLevel: Int? = null
)

/**
 * Report produced by inspecting [CameraDevice.CameraDeviceSetup] on Android 15+ (API 35+).
 */
data class CameraDeviceSetupReport(
    val cameraId: String,
    val isSupported: Boolean,
    val setupId: String? = null,
    val previewTemplateCreated: Boolean = false,
    val sessionConfigSupported: Boolean? = null,
    val sessionCharacteristicsKeyCount: Int = 0
)

/**
 * Handle for unregistering availability and torch callbacks registered via
 * [Camera2ManagerDiagnostics.registerObservers].
 */
class CameraManagerObserverHandle internal constructor(
    private val cameraManager: CameraManager,
    private val availabilityCallback: CameraManager.AvailabilityCallback,
    private val torchCallback: CameraManager.TorchCallback
) : AutoCloseable {

    /**
     * Unregisters both the [CameraManager.AvailabilityCallback] and [CameraManager.TorchCallback].
     */
    override fun close() {
        try {
            cameraManager.unregisterAvailabilityCallback(availabilityCallback)
        } catch (e: Exception) {
            Log.w("Camera2MgrDiag", "Failed to unregister availability callback", e)
        }
        try {
            cameraManager.unregisterTorchCallback(torchCallback)
        } catch (e: Exception) {
            Log.w("Camera2MgrDiag", "Failed to unregister torch callback", e)
        }
    }
}

/**
 * Diagnostics and lifecycle utilities for [CameraManager] across Android API 24–36.
 *
 * Covers availability & torch callbacks (Executor on API 28+, Handler fallback),
 * multi-level torch strength (API 33+ / API 35+), concurrent camera IDs and session
 * validation (API 30+), framework extensions (API 31+), and [CameraDevice.CameraDeviceSetup]
 * pre-open inspection (API 35+).
 */
object Camera2ManagerDiagnostics {

    private const val TAG = "Camera2MgrDiag"

    /**
     * Registers both [CameraManager.AvailabilityCallback] and [CameraManager.TorchCallback]
     * to observe camera availability, access priority changes, physical camera availability,
     * and torch mode / strength changes.
     *
     * Uses the [Executor] overloads on Android 9+ (API 28+) and falls back to [Handler]
     * overloads on API 24–27.
     *
     * @param cameraManager System [CameraManager] instance.
     * @param executor Optional [Executor] used on API 28+.
     * @param handler Optional [Handler] used on API 24–27 (defaults to main looper).
     * @param onAvailabilityChanged Callback receiving `(cameraId, isAvailable)`.
     * @param onTorchChanged Callback receiving `(cameraId, isEnabled, strengthLevel)`.
     * @return A [CameraManagerObserverHandle] whose [CameraManagerObserverHandle.close] unregisters both callbacks.
     */
    fun registerObservers(
        cameraManager: CameraManager,
        executor: Executor? = null,
        handler: Handler? = null,
        onAvailabilityChanged: (cameraId: String, available: Boolean) -> Unit,
        onTorchChanged: (cameraId: String, enabled: Boolean, strengthLevel: Int?) -> Unit
    ): CameraManagerObserverHandle {
        val availabilityCb = object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) {
                onAvailabilityChanged(cameraId, true)
            }

            override fun onCameraUnavailable(cameraId: String) {
                onAvailabilityChanged(cameraId, false)
            }

            override fun onCameraAccessPrioritiesChanged() {
                Log.d(TAG, "Camera access priorities changed")
            }

            override fun onPhysicalCameraAvailable(cameraId: String, physicalCameraId: String) {
                Log.d(TAG, "Physical camera $physicalCameraId available on logical $cameraId")
            }

            override fun onPhysicalCameraUnavailable(cameraId: String, physicalCameraId: String) {
                Log.d(TAG, "Physical camera $physicalCameraId unavailable on logical $cameraId")
            }
        }

        val torchCb = object : CameraManager.TorchCallback() {
            override fun onTorchModeUnavailable(cameraId: String) {
                onTorchChanged(cameraId, false, null)
            }

            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                val level = if (enabled) getTorchStrengthSafe(cameraManager, cameraId) else 0
                onTorchChanged(cameraId, enabled, level)
            }

            override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
                onTorchChanged(cameraId, newStrengthLevel > 0, newStrengthLevel)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && executor != null) {
            cameraManager.registerAvailabilityCallback(executor, availabilityCb)
            cameraManager.registerTorchCallback(executor, torchCb)
        } else {
            val resolvedHandler = handler ?: Handler(Looper.getMainLooper())
            cameraManager.registerAvailabilityCallback(availabilityCb, resolvedHandler)
            cameraManager.registerTorchCallback(torchCb, resolvedHandler)
        }

        return CameraManagerObserverHandle(cameraManager, availabilityCb, torchCb)
    }

    /**
     * Queries the current torch strength level on Android 13+ (API 33+), returning null if unsupported
     * or if the camera has no flash unit.
     */
    fun getTorchStrengthSafe(cameraManager: CameraManager, cameraId: String): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return try {
            cameraManager.getTorchStrengthLevel(cameraId)
        } catch (e: CameraAccessException) {
            Log.w(TAG, "CameraAccessException reading torch strength for $cameraId", e)
            null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Torch strength unavailable for $cameraId", e)
            null
        }
    }

    /**
     * Turns on the torch at a specific strength level on Android 13+ (API 33+), or falls back to
     * binary [CameraManager.setTorchMode] on older releases. Passing `level <= 0` turns the torch off.
     */
    fun setTorchWithStrengthSafe(
        cameraManager: CameraManager,
        cameraId: String,
        level: Int
    ): Boolean {
        return try {
            val chars = cameraManager.getCameraCharacteristics(cameraId)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            if (!hasFlash) return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (level <= 0) {
                    cameraManager.setTorchMode(cameraId, false)
                } else {
                    val maxLevel = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                    val clamped = level.coerceIn(1, maxLevel.coerceAtLeast(1))
                    cameraManager.turnOnTorchWithStrengthLevel(cameraId, clamped)
                }
            } else {
                cameraManager.setTorchMode(cameraId, level > 0)
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to set torch level=$level for $cameraId", e)
            false
        }
    }

    /**
     * Inspects torch strength capabilities and current level for [cameraId].
     */
    fun queryTorchStrengthDetails(
        cameraManager: CameraManager,
        cameraId: String
    ): TorchStrengthDetails {
        val chars = try {
            cameraManager.getCameraCharacteristics(cameraId)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot read characteristics for $cameraId", e)
            return TorchStrengthDetails(
                cameraId = cameraId,
                hasFlashUnit = false,
                isStrengthControlSupported = false,
                currentLevel = 0,
                defaultTorchLevel = 1,
                maxTorchLevel = 1
            )
        }

        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        if (!hasFlash) {
            return TorchStrengthDetails(
                cameraId = cameraId,
                hasFlashUnit = false,
                isStrengthControlSupported = false,
                currentLevel = 0,
                defaultTorchLevel = 1,
                maxTorchLevel = 1
            )
        }

        var defaultLevel = 1
        var maxLevel = 1
        var currentLevel = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            defaultLevel = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
            maxLevel = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            currentLevel = getTorchStrengthSafe(cameraManager, cameraId) ?: 0
        }

        var singleDefault: Int? = null
        var singleMax: Int? = null
        var torchDefault: Int? = null
        var torchMax: Int? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            singleDefault = chars.get(CameraCharacteristics.FLASH_SINGLE_STRENGTH_DEFAULT_LEVEL)
            singleMax = chars.get(CameraCharacteristics.FLASH_SINGLE_STRENGTH_MAX_LEVEL)
            torchDefault = chars.get(CameraCharacteristics.FLASH_TORCH_STRENGTH_DEFAULT_LEVEL)
            torchMax = chars.get(CameraCharacteristics.FLASH_TORCH_STRENGTH_MAX_LEVEL)
        }

        return TorchStrengthDetails(
            cameraId = cameraId,
            hasFlashUnit = true,
            isStrengthControlSupported = maxLevel > 1,
            currentLevel = currentLevel,
            defaultTorchLevel = defaultLevel,
            maxTorchLevel = maxLevel,
            singleFlashDefaultLevel = singleDefault,
            singleFlashMaxLevel = singleMax,
            torchModeDefaultLevel = torchDefault,
            torchModeMaxLevel = torchMax
        )
    }

    /**
     * Returns sets of camera IDs that can stream concurrently on Android 11+ (API 30+).
     */
    fun getConcurrentCameraCombinations(cameraManager: CameraManager): List<Set<String>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        return try {
            cameraManager.concurrentCameraIds.toList()
        } catch (e: CameraAccessException) {
            Log.w(TAG, "Failed to query concurrent camera IDs", e)
            emptyList()
        }
    }

    /**
     * Checks whether the given map of `cameraId -> SessionConfiguration` can run concurrently
     * on Android 11+ (API 30+).
     */
    fun isConcurrentSessionSupported(
        cameraManager: CameraManager,
        sessionConfigs: Map<String, SessionConfiguration>
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (sessionConfigs.isEmpty()) return false
        return try {
            cameraManager.isConcurrentSessionConfigurationSupported(sessionConfigs)
        } catch (e: Exception) {
            Log.w(TAG, "Concurrent session configuration check failed", e)
            false
        }
    }

    /**
     * Queries supported [CameraExtensionCharacteristics] modes for [cameraId] on Android 12+ (API 31+).
     */
    fun queryExtensionModesSummary(
        cameraManager: CameraManager,
        cameraId: String
    ): Map<Int, Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyMap()
        return try {
            val extChars = cameraManager.getCameraExtensionCharacteristics(cameraId)
            val supported = extChars.supportedExtensions.toSet()
            listOf(
                CameraExtensionCharacteristics.EXTENSION_AUTOMATIC,
                CameraExtensionCharacteristics.EXTENSION_BOKEH,
                CameraExtensionCharacteristics.EXTENSION_HDR,
                CameraExtensionCharacteristics.EXTENSION_NIGHT,
                CameraExtensionCharacteristics.EXTENSION_FACE_RETOUCH
            ).associateWith { it in supported }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to inspect extension characteristics for $cameraId", e)
            emptyMap()
        }
    }

    /**
     * Inspects [CameraDevice.CameraDeviceSetup] on Android 15+ (API 35+) to verify pre-open
     * session configuration support without opening the camera hardware.
     */
    fun inspectCameraDeviceSetup(
        cameraManager: CameraManager,
        cameraId: String,
        testSessionConfig: SessionConfiguration? = null
    ): CameraDeviceSetupReport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return CameraDeviceSetupReport(cameraId = cameraId, isSupported = false)
        }
        return try {
            val supported = cameraManager.isCameraDeviceSetupSupported(cameraId)
            if (!supported) {
                return CameraDeviceSetupReport(cameraId = cameraId, isSupported = false)
            }
            val setup = cameraManager.getCameraDeviceSetup(cameraId)
            val previewCreated = try {
                setup.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                true
            } catch (e: Exception) {
                Log.w(TAG, "CameraDeviceSetup.createCaptureRequest failed for $cameraId", e)
                false
            }
            var sessionSupported: Boolean? = null
            var sessionCharKeysCount = 0
            if (testSessionConfig != null) {
                sessionSupported = setup.isSessionConfigurationSupported(testSessionConfig)
                if (sessionSupported) {
                    val sessionChars = setup.getSessionCharacteristics(testSessionConfig)
                    sessionCharKeysCount = sessionChars.keys.size
                }
            }
            CameraDeviceSetupReport(
                cameraId = cameraId,
                isSupported = true,
                setupId = setup.id,
                previewTemplateCreated = previewCreated,
                sessionConfigSupported = sessionSupported,
                sessionCharacteristicsKeyCount = sessionCharKeysCount
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to inspect CameraDeviceSetup for $cameraId", e)
            CameraDeviceSetupReport(cameraId = cameraId, isSupported = false)
        }
    }
}

// =========================================================================================
// 2. Camera2CharacteristicsInspector: Capture Keys, Session Keys & Hardware Capabilities
// =========================================================================================

/**
 * Detailed capability & key inventory extracted from [CameraCharacteristics].
 */
data class CameraCharacteristicsReport(
    val hardwareLevel: Int,
    val lensFacing: Int,
    val sensorOrientation: Int,
    val totalCharacteristicsKeys: Int,
    val availableCaptureRequestKeys: List<String>,
    val availableCaptureResultKeys: List<String>,
    val availablePhysicalCameraRequestKeys: List<String>,
    val availableSessionKeys: List<String>,
    val availableSessionCharacteristicsKeys: List<String>,
    val keysNeedingPermission: List<String>,
    val physicalCameraIds: Set<String>,
    val hasRecommendedPreviewMap: Boolean,
    val hasRecommendedRecordMap: Boolean,
    val hasRecommendedSnapshotMap: Boolean,
    val aeModes: List<Int>,
    val afModes: List<Int>,
    val awbModes: List<Int>,
    val aeCompensationRange: Range<Int>?,
    val aeCompensationStep: Rational?,
    val isAeLockAvailable: Boolean,
    val isAwbLockAvailable: Boolean,
    val maxRegionsAe: Int,
    val maxRegionsAf: Int,
    val maxRegionsAwb: Int,
    val zoomRatioRange: Range<Float>?,
    val isAutoFramingAvailable: Boolean,
    val lowLightBoostLuminanceRange: Range<Float>?,
    val automotiveLensFacing: IntArray?,
    val automotiveLocation: Int?
)

/**
 * Inspects [CameraCharacteristics] key inventories and hardware control capabilities.
 */
object Camera2CharacteristicsInspector {

    /**
     * Extracts a [CameraCharacteristicsReport] from [chars], guarding API 28+, 29+, 30+, 33+,
     * 34+, and 35+ methods and keys safely.
     */
    fun inspect(chars: CameraCharacteristics): CameraCharacteristicsReport {
        val requestKeys = chars.availableCaptureRequestKeys.map { it.name }
        val resultKeys = chars.availableCaptureResultKeys.map { it.name }
        val totalKeys = chars.keys.size

        val physicalRequestKeys = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            chars.availablePhysicalCameraRequestKeys?.map { it.name } ?: emptyList()
        } else {
            emptyList()
        }

        val sessionKeys = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            chars.availableSessionKeys?.map { it.name } ?: emptyList()
        } else {
            emptyList()
        }

        val physicalIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            chars.physicalCameraIds
        } else {
            emptySet()
        }

        val permissionKeys = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            chars.keysNeedingPermission.map { it.name }
        } else {
            emptyList()
        }

        val hasRecPreview = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            chars.getRecommendedStreamConfigurationMap(RecommendedStreamConfigurationMap.USECASE_PREVIEW) != null
        } else {
            false
        }
        val hasRecRecord = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            chars.getRecommendedStreamConfigurationMap(RecommendedStreamConfigurationMap.USECASE_RECORD) != null
        } else {
            false
        }
        val hasRecSnapshot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            chars.getRecommendedStreamConfigurationMap(RecommendedStreamConfigurationMap.USECASE_SNAPSHOT) != null
        } else {
            false
        }

        val sessionCharKeys = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            chars.availableSessionCharacteristicsKeys.map { it.name }
        } else {
            emptyList()
        }

        val zoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
        } else {
            null
        }

        val autoFraming = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            chars.get(CameraCharacteristics.CONTROL_AUTOFRAMING_AVAILABLE) == true
        } else {
            false
        }

        val lowLightRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            chars.get(CameraCharacteristics.CONTROL_LOW_LIGHT_BOOST_INFO_LUMINANCE_RANGE)
        } else {
            null
        }

        val autoLensFacing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            chars.get(CameraCharacteristics.AUTOMOTIVE_LENS_FACING)
        } else {
            null
        }

        val autoLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            chars.get(CameraCharacteristics.AUTOMOTIVE_LOCATION)
        } else {
            null
        }

        return CameraCharacteristicsReport(
            hardwareLevel = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
                ?: CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY,
            lensFacing = chars.get(CameraCharacteristics.LENS_FACING)
                ?: CameraCharacteristics.LENS_FACING_BACK,
            sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0,
            totalCharacteristicsKeys = totalKeys,
            availableCaptureRequestKeys = requestKeys,
            availableCaptureResultKeys = resultKeys,
            availablePhysicalCameraRequestKeys = physicalRequestKeys,
            availableSessionKeys = sessionKeys,
            availableSessionCharacteristicsKeys = sessionCharKeys,
            keysNeedingPermission = permissionKeys,
            physicalCameraIds = physicalIds,
            hasRecommendedPreviewMap = hasRecPreview,
            hasRecommendedRecordMap = hasRecRecord,
            hasRecommendedSnapshotMap = hasRecSnapshot,
            aeModes = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)?.toList() ?: emptyList(),
            afModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.toList() ?: emptyList(),
            awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.toList() ?: emptyList(),
            aeCompensationRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
            aeCompensationStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP),
            isAeLockAvailable = chars.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true,
            isAwbLockAvailable = chars.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) == true,
            maxRegionsAe = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0,
            maxRegionsAf = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0,
            maxRegionsAwb = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AWB) ?: 0,
            zoomRatioRange = zoomRange,
            isAutoFramingAvailable = autoFraming,
            lowLightBoostLuminanceRange = lowLightRange,
            automotiveLensFacing = autoLensFacing,
            automotiveLocation = autoLocation
        )
    }

    /**
     * Convenience helper to inspect a camera by ID via [CameraManager].
     */
    fun inspectCamera(context: Context, cameraId: String): CameraCharacteristicsReport? {
        return try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            inspect(manager.getCameraCharacteristics(cameraId))
        } catch (e: Exception) {
            Log.w("Camera2CharInspector", "Failed to inspect characteristics for $cameraId", e)
            null
        }
    }

    /**
     * Extracts deep sensor, lens calibration, stream, and OIS characteristics from [CameraCharacteristics].
     */
    fun inspectSensorAndLens(context: Context, cameraId: String): CameraSensorAndLensReport? {
        return try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val chars = manager.getCameraCharacteristics(cameraId)
            val physicalSize: SizeF? = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            val pixelArray: Size? = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val cfa = chars.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT)
            val whiteLevel = chars.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL)
            val maxAnalogIso = chars.get(CameraCharacteristics.SENSOR_MAX_ANALOG_SENSITIVITY)
            val blackPattern = chars.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN)
            val calTransform1 = chars.get(CameraCharacteristics.SENSOR_CALIBRATION_TRANSFORM1)
            val forwardMat1 = chars.get(CameraCharacteristics.SENSOR_FORWARD_MATRIX1)
            val hyperfocal = chars.get(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE)
            val minFocusDist = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            val intrinsic = chars.get(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION)
            val distortion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                chars.get(CameraCharacteristics.LENS_DISTORTION)
            } else {
                null
            }
            val controlModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_MODES)?.toList() ?: emptyList()
            val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.map { "${it.lower}..${it.upper}" } ?: emptyList()
            val croppingType = chars.get(CameraCharacteristics.SCALER_CROPPING_TYPE)
            val mandatoryStreamsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                chars.get(CameraCharacteristics.SCALER_MANDATORY_STREAM_COMBINATIONS)?.size ?: 0
            } else {
                0
            }
            val oisDataModes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_OIS_DATA_MODES)?.toList() ?: emptyList()
            } else {
                emptyList()
            }
            val syncMaxLatency = chars.get(CameraCharacteristics.SYNC_MAX_LATENCY)

            CameraSensorAndLensReport(
                cameraId = cameraId,
                physicalSizeMm = physicalSize?.let { "${it.width} x ${it.height} mm" } ?: "N/A",
                pixelArraySize = pixelArray?.let { "${it.width} x ${it.height}" } ?: "N/A",
                cfaArrangement = cfa ?: -1,
                whiteLevel = whiteLevel ?: -1,
                maxAnalogSensitivity = maxAnalogIso ?: -1,
                hasBlackLevelPattern = blackPattern != null,
                hasCalibrationTransform1 = calTransform1 != null,
                hasForwardMatrix1 = forwardMat1 != null,
                hyperfocalDistance = hyperfocal ?: 0f,
                minFocusDistance = minFocusDist ?: 0f,
                hasIntrinsicCalibration = intrinsic != null,
                hasLensDistortion = distortion != null,
                controlModesCount = controlModes.size,
                targetFpsRanges = fpsRanges,
                scalerCroppingType = croppingType ?: -1,
                mandatoryStreamCombinationsCount = mandatoryStreamsCount,
                oisDataModesCount = oisDataModes.size,
                syncMaxLatency = syncMaxLatency ?: -1
            )
        } catch (e: Exception) {
            Log.w("Camera2CharInspector", "Failed to inspect sensor/lens for $cameraId", e)
            null
        }
    }

    /**
     * Probes [OutputConfiguration] surface sharing, timestamp base (API 33+), readout timestamp
     * (API 33+), and sensor pixel mode (API 31+) using a temporary [ImageReader] surface.
     */
    fun probeOutputConfiguration(width: Int = 640, height: Int = 480): OutputConfigurationProbeReport {
        val reader1 = ImageReader.newInstance(width, height, ImageFormat.YUV_420_888, 2)
        val reader2 = ImageReader.newInstance(width, height, ImageFormat.YUV_420_888, 2)
        return try {
            val config = OutputConfiguration(reader1.surface)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                config.enableSurfaceSharing()
                config.addSurface(reader2.surface)
                config.removeSurface(reader2.surface)
            }
            val surfaceCount = config.surfaces.size
            var timestampBase = -1
            var readoutEnabled = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                config.timestampBase = OutputConfiguration.TIMESTAMP_BASE_MONOTONIC
                timestampBase = config.timestampBase
                config.isReadoutTimestampEnabled = true
                readoutEnabled = config.isReadoutTimestampEnabled
                // Reference all timestamp base constants for diagnostics
                val bases = listOf(
                    OutputConfiguration.TIMESTAMP_BASE_DEFAULT,
                    OutputConfiguration.TIMESTAMP_BASE_SENSOR,
                    OutputConfiguration.TIMESTAMP_BASE_MONOTONIC,
                    OutputConfiguration.TIMESTAMP_BASE_REALTIME,
                    OutputConfiguration.TIMESTAMP_BASE_CHOREOGRAPHER_SYNCED
                )
                Log.d("Camera2CharInspector", "Supported TimestampBase enum count=${bases.size}")
            }
            var pixelModeAdded = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                config.addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_DEFAULT)
                config.removeSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_DEFAULT)
                pixelModeAdded = true
            }
            OutputConfigurationProbeReport(
                surfaceCount = surfaceCount,
                timestampBase = timestampBase,
                readoutTimestampEnabled = readoutEnabled,
                sensorPixelModeProbed = pixelModeAdded
            )
        } catch (e: Exception) {
            Log.w("Camera2CharInspector", "OutputConfiguration probe error", e)
            OutputConfigurationProbeReport(0, -1, false, false)
        } finally {
            reader1.close()
            reader2.close()
        }
    }

    /**
     * Inspects optional live [CaptureRequest], [CaptureResult], and [CameraCaptureSession]
     * pipeline telemetry, returning safe defaults when no active capture session is running.
     */
    fun inspectCapturePipeline(
        request: CaptureRequest? = null,
        result: CaptureResult? = null,
        session: CameraCaptureSession? = null
    ): CapturePipelineInspectionReport {
        val reqKeysCount = request?.keys?.size ?: 0
        val reqTag = request?.tag?.toString() ?: "none"
        val isReprocessReq = request?.isReprocess ?: false
        val zslEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            request?.get(CaptureRequest.CONTROL_ENABLE_ZSL) ?: false
        } else {
            false
        }
        val blackLevelLock = request?.get(CaptureRequest.BLACK_LEVEL_LOCK) ?: false
        val captureIntent = request?.get(CaptureRequest.CONTROL_CAPTURE_INTENT) ?: -1

        val resCameraId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            result?.cameraId ?: "none"
        } else {
            "API<31"
        }
        val resKeysCount = result?.keys?.size ?: 0
        val resSeqId = result?.sequenceId ?: -1
        val resFrameNum = result?.frameNumber ?: -1L
        val rollingSkewNs = result?.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW) ?: 0L
        val frameDurationNs = result?.get(CaptureResult.SENSOR_FRAME_DURATION) ?: 0L
        val aeState = result?.get(CaptureResult.CONTROL_AE_STATE) ?: -1
        val afState = result?.get(CaptureResult.CONTROL_AF_STATE) ?: -1
        val awbState = result?.get(CaptureResult.CONTROL_AWB_STATE) ?: -1

        val isReprocessableSession = session?.isReprocessable ?: false
        val supportsOffline = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && session != null) {
            try {
                session.inputSurface?.let { session.supportsOfflineProcessing(it) } ?: false
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        return CapturePipelineInspectionReport(
            requestKeysCount = reqKeysCount,
            requestTag = reqTag,
            isReprocessRequest = isReprocessReq,
            zslEnabled = zslEnabled,
            blackLevelLock = blackLevelLock,
            captureIntent = captureIntent,
            resultCameraId = resCameraId,
            resultKeysCount = resKeysCount,
            resultSequenceId = resSeqId,
            resultFrameNumber = resFrameNum,
            rollingShutterSkewNs = rollingSkewNs,
            frameDurationNs = frameDurationNs,
            aeState = aeState,
            afState = afState,
            awbState = awbState,
            isReprocessableSession = isReprocessableSession,
            supportsOfflineProcessing = supportsOffline
        )
    }
}

/**
 * Deep sensor, lens calibration, stream, and OIS metadata extracted from [CameraCharacteristics].
 *
 * @property cameraId Camera device ID.
 * @property physicalSizeMm Physical sensor area in millimeters.
 * @property pixelArraySize Total photodiode pixel array dimensions.
 * @property cfaArrangement Color filter array layout constant.
 * @property whiteLevel Maximum raw pixel value (`SENSOR_INFO_WHITE_LEVEL`).
 * @property maxAnalogSensitivity Maximum analog ISO sensitivity.
 * @property hasBlackLevelPattern Whether `SENSOR_BLACK_LEVEL_PATTERN` is present.
 * @property hasCalibrationTransform1 Whether `SENSOR_CALIBRATION_TRANSFORM1` is present.
 * @property hasForwardMatrix1 Whether `SENSOR_FORWARD_MATRIX1` is present.
 * @property hyperfocalDistance Lens hyperfocal distance in diopters.
 * @property minFocusDistance Minimum focus distance in diopters.
 * @property hasIntrinsicCalibration Whether `LENS_INTRINSIC_CALIBRATION` is present.
 * @property hasLensDistortion Whether `LENS_DISTORTION` is present (API 28+).
 * @property controlModesCount Number of supported `CONTROL_AVAILABLE_MODES`.
 * @property targetFpsRanges Available AE target FPS ranges.
 * @property scalerCroppingType Scaler cropping type constant.
 * @property mandatoryStreamCombinationsCount Count of mandatory stream combinations (API 29+).
 * @property oisDataModesCount Count of supported OIS data modes (API 28+).
 * @property syncMaxLatency Hardware synchronization max latency constant.
 */
data class CameraSensorAndLensReport(
    val cameraId: String,
    val physicalSizeMm: String,
    val pixelArraySize: String,
    val cfaArrangement: Int,
    val whiteLevel: Int,
    val maxAnalogSensitivity: Int,
    val hasBlackLevelPattern: Boolean,
    val hasCalibrationTransform1: Boolean,
    val hasForwardMatrix1: Boolean,
    val hyperfocalDistance: Float,
    val minFocusDistance: Float,
    val hasIntrinsicCalibration: Boolean,
    val hasLensDistortion: Boolean,
    val controlModesCount: Int,
    val targetFpsRanges: List<String>,
    val scalerCroppingType: Int,
    val mandatoryStreamCombinationsCount: Int,
    val oisDataModesCount: Int,
    val syncMaxLatency: Int
)

/**
 * Probe result from inspecting [OutputConfiguration] capabilities.
 *
 * @property surfaceCount Number of surfaces attached after add/remove probe.
 * @property timestampBase Configured timestamp base on API 33+, or -1.
 * @property readoutTimestampEnabled Whether readout timestamp was enabled on API 33+.
 * @property sensorPixelModeProbed Whether sensor pixel mode add/remove succeeded on API 31+.
 */
data class OutputConfigurationProbeReport(
    val surfaceCount: Int,
    val timestampBase: Int,
    val readoutTimestampEnabled: Boolean,
    val sensorPixelModeProbed: Boolean
)

/**
 * Snapshot of [CaptureRequest], [CaptureResult], and [CameraCaptureSession] pipeline telemetry.
 *
 * @property requestKeysCount Number of keys in the inspected [CaptureRequest].
 * @property requestTag Tag string on the [CaptureRequest].
 * @property isReprocessRequest Whether the request is a reprocess request.
 * @property zslEnabled Whether `CONTROL_ENABLE_ZSL` is enabled.
 * @property blackLevelLock Whether `BLACK_LEVEL_LOCK` is enabled.
 * @property captureIntent `CONTROL_CAPTURE_INTENT` constant, or -1.
 * @property resultCameraId Camera ID from [CaptureResult.getCameraId] (API 31+).
 * @property resultKeysCount Number of keys in [CaptureResult].
 * @property resultSequenceId Capture sequence ID.
 * @property resultFrameNumber Capture frame number.
 * @property rollingShutterSkewNs `SENSOR_ROLLING_SHUTTER_SKEW` in nanoseconds.
 * @property frameDurationNs `SENSOR_FRAME_DURATION` in nanoseconds.
 * @property aeState `CONTROL_AE_STATE` constant, or -1.
 * @property afState `CONTROL_AF_STATE` constant, or -1.
 * @property awbState `CONTROL_AWB_STATE` constant, or -1.
 * @property isReprocessableSession Whether the capture session is reprocessable.
 * @property supportsOfflineProcessing Whether offline processing is supported (API 30+).
 */
data class CapturePipelineInspectionReport(
    val requestKeysCount: Int,
    val requestTag: String,
    val isReprocessRequest: Boolean,
    val zslEnabled: Boolean,
    val blackLevelLock: Boolean,
    val captureIntent: Int,
    val resultCameraId: String,
    val resultKeysCount: Int,
    val resultSequenceId: Int,
    val resultFrameNumber: Long,
    val rollingShutterSkewNs: Long,
    val frameDurationNs: Long,
    val aeState: Int,
    val afState: Int,
    val awbState: Int,
    val isReprocessableSession: Boolean,
    val supportsOfflineProcessing: Boolean
)

// =========================================================================================
// 3. PlatformExifInspector: android.media.ExifInterface Inspection & Editing
// =========================================================================================

/**
 * Structured EXIF inspection result produced using the platform [android.media.ExifInterface].
 */
data class PlatformExifReport(
    val orientation: Int,
    val orientationLabel: String,
    val make: String?,
    val model: String?,
    val exposureTimeSec: Double?,
    val fNumber: Double?,
    val apertureValue: Double?,
    val isoSpeedRatings: String?,
    val exposureBiasValue: Double?,
    val exposureMode: Int?,
    val exposureProgram: Int?,
    val focalLengthMm: Double?,
    val focalLength35mm: Int?,
    val digitalZoomRatio: Double?,
    val flash: Int?,
    val whiteBalance: Int?,
    val contrast: Int?,
    val saturation: Int?,
    val sharpness: Int?,
    val latitude: Double?,
    val longitude: Double?,
    val altitudeMeters: Double?,
    val gpsDateStamp: String?,
    val gpsTimeStamp: String?,
    val dateTimeString: String?,
    val dateTimeOriginalMs: Long?,
    val dateTimeDigitizedMs: Long?,
    val gpsDateTimeMs: Long?,
    val hasThumbnail: Boolean,
    val isThumbnailCompressed: Boolean?,
    val thumbnailSizeBytes: Int,
    val thumbnailRange: LongArray?,
    val hasGpsLatitudeTag: Boolean
)

/**
 * Inspects and updates EXIF metadata using the platform [android.media.ExifInterface],
 * covering GPS coordinates/altitude, exposure settings, orientation transforms, timestamps,
 * attribute byte ranges, and embedded thumbnails.
 */
object PlatformExifInspector {

    private const val TAG = "PlatformExifInspector"

    /**
     * Checks whether [mimeType] is supported by platform [ExifInterface] on Android 11+ (API 30+).
     */
    fun isMimeTypeSupported(mimeType: String): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ExifInterface.isSupportedMimeType(mimeType)
        } else {
            mimeType.equals("image/jpeg", ignoreCase = true) ||
                mimeType.equals("image/x-adobe-dng", ignoreCase = true)
        }
    }

    /**
     * Reads and inspects EXIF tags from [file].
     */
    @Throws(IOException::class)
    fun inspectFile(file: File): PlatformExifReport {
        val exif = ExifInterface(file.absolutePath)
        return inspect(exif)
    }

    /**
     * Reads and inspects EXIF tags from an [InputStream], optionally using
     * [ExifInterface.STREAM_TYPE_EXIF_DATA_ONLY] on Android 11+ (API 30+).
     */
    @Throws(IOException::class)
    fun inspectStream(inputStream: InputStream, exifDataOnly: Boolean = false): PlatformExifReport {
        val exif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val streamType = if (exifDataOnly) {
                ExifInterface.STREAM_TYPE_EXIF_DATA_ONLY
            } else {
                ExifInterface.STREAM_TYPE_FULL_IMAGE_DATA
            }
            ExifInterface(inputStream, streamType)
        } else {
            ExifInterface(inputStream)
        }
        return inspect(exif)
    }

    /**
     * Extracts all orientation, exposure, GPS/altitude, timestamp, and thumbnail metadata
     * from an already-opened [ExifInterface].
     */
    fun inspect(exif: ExifInterface): PlatformExifReport {
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_UNDEFINED
        )

        val latLong = FloatArray(2)
        val hasLatLong = exif.getLatLong(latLong)
        val altitude = exif.getAltitude(Double.NaN).takeIf { !it.isNaN() }

        val hasGpsLatTag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exif.hasAttribute(ExifInterface.TAG_GPS_LATITUDE)
        } else {
            exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE) != null
        }

        val dateTimeOriginalMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            exif.dateTimeOriginal.takeIf { it > 0L }
        } else {
            null
        }
        val dateTimeDigitizedMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            exif.dateTimeDigitized.takeIf { it > 0L }
        } else {
            null
        }
        val gpsDateTimeMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            exif.gpsDateTime.takeIf { it > 0L }
        } else {
            null
        }

        val hasThumb = exif.hasThumbnail()
        val thumbCompressed = if (hasThumb && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            exif.isThumbnailCompressed
        } else {
            null
        }
        val thumbBytes = if (hasThumb) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                exif.thumbnailBytes
            } else {
                @Suppress("DEPRECATION")
                exif.thumbnail
            }
        } else {
            null
        }
        val thumbRange = if (hasThumb) exif.thumbnailRange else null

        return PlatformExifReport(
            orientation = orientation,
            orientationLabel = describeOrientation(orientation),
            make = exif.getAttribute(ExifInterface.TAG_MAKE),
            model = exif.getAttribute(ExifInterface.TAG_MODEL),
            exposureTimeSec = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0)
                .takeIf { it > 0.0 },
            fNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
                .takeIf { it > 0.0 },
            apertureValue = exif.getAttributeDouble(ExifInterface.TAG_APERTURE_VALUE, -1.0)
                .takeIf { it > 0.0 },
            isoSpeedRatings = exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS),
            exposureBiasValue = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, Double.NaN)
                .takeIf { !it.isNaN() },
            exposureMode = exif.getAttributeInt(ExifInterface.TAG_EXPOSURE_MODE, -1)
                .takeIf { it >= 0 },
            exposureProgram = exif.getAttributeInt(ExifInterface.TAG_EXPOSURE_PROGRAM, -1)
                .takeIf { it >= 0 },
            focalLengthMm = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
                .takeIf { it > 0.0 },
            focalLength35mm = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, -1)
                .takeIf { it > 0 },
            digitalZoomRatio = exif.getAttributeDouble(ExifInterface.TAG_DIGITAL_ZOOM_RATIO, -1.0)
                .takeIf { it > 0.0 },
            flash = exif.getAttributeInt(ExifInterface.TAG_FLASH, -1).takeIf { it >= 0 },
            whiteBalance = exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)
                .takeIf { it >= 0 },
            contrast = exif.getAttributeInt(ExifInterface.TAG_CONTRAST, -1).takeIf { it >= 0 },
            saturation = exif.getAttributeInt(ExifInterface.TAG_SATURATION, -1).takeIf { it >= 0 },
            sharpness = exif.getAttributeInt(ExifInterface.TAG_SHARPNESS, -1).takeIf { it >= 0 },
            latitude = if (hasLatLong) latLong[0].toDouble() else null,
            longitude = if (hasLatLong) latLong[1].toDouble() else null,
            altitudeMeters = altitude,
            gpsDateStamp = exif.getAttribute(ExifInterface.TAG_GPS_DATESTAMP),
            gpsTimeStamp = exif.getAttribute(ExifInterface.TAG_GPS_TIMESTAMP),
            dateTimeString = exif.getAttribute(ExifInterface.TAG_DATETIME),
            dateTimeOriginalMs = dateTimeOriginalMs,
            dateTimeDigitizedMs = dateTimeDigitizedMs,
            gpsDateTimeMs = gpsDateTimeMs,
            hasThumbnail = hasThumb,
            isThumbnailCompressed = thumbCompressed,
            thumbnailSizeBytes = thumbBytes?.size ?: 0,
            thumbnailRange = thumbRange,
            hasGpsLatitudeTag = hasGpsLatTag
        )
    }

    /**
     * Reads raw bytes and byte range for an EXIF attribute on Android 10+ (API 29+).
     */
    fun readAttributeRawInfo(file: File, tag: String): Pair<ByteArray?, LongArray?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null to null
        return try {
            val exif = ExifInterface(file.absolutePath)
            val bytes = exif.getAttributeBytes(tag)
            val range = exif.getAttributeRange(tag)
            bytes to range
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read raw EXIF attribute $tag", e)
            null to null
        }
    }

    /**
     * Extracts the embedded thumbnail [Bitmap] on Android 8.0+ (API 26+).
     */
    fun extractThumbnailBitmap(file: File): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            val exif = ExifInterface(file.absolutePath)
            if (exif.hasThumbnail()) exif.thumbnailBitmap else null
        } catch (e: Exception) {
            Log.w(TAG, "Failed to extract EXIF thumbnail bitmap", e)
            null
        }
    }

    /**
     * Updates the [ExifInterface.TAG_ORIENTATION] attribute and persists changes via [ExifInterface.saveAttributes].
     */
    fun updateOrientationAndSave(filePath: String, orientation: Int): Boolean {
        return try {
            val exif = ExifInterface(filePath)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            exif.saveAttributes()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update EXIF orientation for $filePath", e)
            false
        }
    }

    /**
     * Returns a human-readable label for all [ExifInterface] orientation constants.
     */
    fun describeOrientation(orientation: Int): String {
        return when (orientation) {
            ExifInterface.ORIENTATION_NORMAL -> "NORMAL"
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "FLIP_HORIZONTAL"
            ExifInterface.ORIENTATION_ROTATE_180 -> "ROTATE_180"
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> "FLIP_VERTICAL"
            ExifInterface.ORIENTATION_TRANSPOSE -> "TRANSPOSE"
            ExifInterface.ORIENTATION_ROTATE_90 -> "ROTATE_90"
            ExifInterface.ORIENTATION_TRANSVERSE -> "TRANSVERSE"
            ExifInterface.ORIENTATION_ROTATE_270 -> "ROTATE_270"
            ExifInterface.ORIENTATION_UNDEFINED -> "UNDEFINED"
            else -> "UNKNOWN ($orientation)"
        }
    }
}
