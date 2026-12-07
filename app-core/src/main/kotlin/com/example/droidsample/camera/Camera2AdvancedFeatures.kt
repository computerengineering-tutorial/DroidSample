package com.example.droidsample.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageFormat
import android.graphics.Point
import android.graphics.Rect
import android.hardware.camera2.*
import android.hardware.camera2.params.ExtensionSessionConfiguration
import android.hardware.camera2.params.Face
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.StreamConfigurationMap
import android.location.Location
import android.media.*
import android.media.ExifInterface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

// =========================================================================================
// 1. Camera2DngHelper: True RAW/DNG Photography
// =========================================================================================

/**
 * Helper utility for capturing and writing uncompressed RAW sensor data into standard DNG
 * (Digital Negative) files using Camera2's [DngCreator].
 */
object Camera2DngHelper {

    private const val TAG = "Camera2DngHelper"

    /**
     * Checks if RAW_SENSOR capture capability is supported by this camera hardware.
     */
    fun isRawSupported(characteristics: CameraCharacteristics): Boolean {
        val capabilities = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?: return false
        return capabilities.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW)
    }

    /**
     * Returns all available RAW sensor output sizes for this camera.
     */
    fun getRawOutputSizes(characteristics: CameraCharacteristics): List<Size> {
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return emptyList()
        val rawSensorSizes = map.getOutputSizes(ImageFormat.RAW_SENSOR)?.toList()
        if (!rawSensorSizes.isNullOrEmpty()) {
            return rawSensorSizes
        }
        // Fallback to RAW10 or RAW12 if RAW_SENSOR is unavailable
        val raw10Sizes = map.getOutputSizes(ImageFormat.RAW10)?.toList()
        if (!raw10Sizes.isNullOrEmpty()) {
            return raw10Sizes
        }
        return map.getOutputSizes(ImageFormat.RAW12)?.toList() ?: emptyList()
    }

    /**
     * Creates an [ImageReader] configured for maximum resolution RAW_SENSOR capture.
     */
    fun createRawImageReader(
        characteristics: CameraCharacteristics,
        maxImages: Int = 2
    ): ImageReader? {
        val rawSizes = getRawOutputSizes(characteristics)
        if (rawSizes.isEmpty()) return null
        val largest = rawSizes.maxByOrNull { it.width.toLong() * it.height.toLong() } ?: return null
        return ImageReader.newInstance(largest.width, largest.height, ImageFormat.RAW_SENSOR, maxImages)
    }

    /**
     * Converts rotation degrees (0, 90, 180, 270) to [ExifInterface] orientation constants.
     */
    fun degreesToExifOrientation(degrees: Int): Int {
        return when ((degrees + 360) % 360) {
            0 -> ExifInterface.ORIENTATION_NORMAL
            90 -> ExifInterface.ORIENTATION_ROTATE_90
            180 -> ExifInterface.ORIENTATION_ROTATE_180
            270 -> ExifInterface.ORIENTATION_ROTATE_270
            else -> ExifInterface.ORIENTATION_NORMAL
        }
    }

    /**
     * Encapsulates raw sensor image bytes into a DNG container with camera calibration data,
     * EXIF metadata, orientation, and optional location/thumbnail, closing the [rawImage] upon completion.
     *
     * @param characteristics Hardware characteristics of the camera device that captured the image.
     * @param captureResult Capture result corresponding to the captured frame.
     * @param rawImage The raw sensor image (e.g. from an [ImageReader] with [ImageFormat.RAW_SENSOR]).
     * @param outputFile Target file where DNG data will be saved.
     * @param orientation EXIF orientation tag or clockwise rotation degrees (0, 90, 180, 270).
     * @param location Optional GPS location to embed in EXIF tags.
     * @param thumbnail Optional preview thumbnail bitmap embedded into the DNG header.
     * @param description Optional EXIF image description string.
     */
    fun saveRawDng(
        characteristics: CameraCharacteristics,
        captureResult: TotalCaptureResult,
        rawImage: Image,
        outputFile: File,
        orientation: Int,
        location: Location? = null,
        thumbnail: Bitmap? = null,
        description: String? = "RAW DNG Photo"
    ) {
        try {
            DngCreator(characteristics, captureResult).use { dngCreator ->
                val exifOrientation = if (orientation in 1..8) {
                    orientation
                } else {
                    degreesToExifOrientation(orientation)
                }
                dngCreator.setOrientation(exifOrientation)

                location?.let { dngCreator.setLocation(it) }
                description?.let { dngCreator.setDescription(it) }
                thumbnail?.let {
                    try {
                        dngCreator.setThumbnail(it)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to embed thumbnail in DNG", e)
                    }
                }

                FileOutputStream(outputFile).use { fos ->
                    dngCreator.writeImage(fos, rawImage)
                }
            }
        } finally {
            try {
                rawImage.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing raw image", e)
            }
        }
    }
}

// =========================================================================================
// 2. Camera2HighSpeedManager: 120/240 FPS Slow-Motion
// =========================================================================================

/**
 * High-speed slow-motion video configuration pairing output resolution with target FPS range.
 */
data class HighSpeedConfig(
    val size: Size,
    val fpsRange: Range<Int>
)

/**
 * Manages high-speed (120 FPS / 240 FPS) slow-motion video sessions using
 * [CameraConstrainedHighSpeedCaptureSession] and [CameraConstrainedHighSpeedCaptureSession.createHighSpeedRequestList].
 */
object Camera2HighSpeedManager {

    private const val TAG = "Camera2HighSpeedManager"

    /**
     * Checks if constrained high-speed recording is supported by the camera device.
     */
    fun isHighSpeedSupported(chars: CameraCharacteristics): Boolean {
        val capabilities = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?: return false
        return capabilities.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO)
    }

    /**
     * Queries all supported high-speed resolutions and frame rate ranges.
     */
    fun queryHighSpeedConfigs(chars: CameraCharacteristics): List<HighSpeedConfig> {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return emptyList()
        val sizes = map.highSpeedVideoSizes ?: return emptyList()
        val configs = mutableListOf<HighSpeedConfig>()
        for (size in sizes) {
            val ranges = map.getHighSpeedVideoFpsRangesFor(size) ?: continue
            for (range in ranges) {
                configs.add(HighSpeedConfig(size, range))
            }
        }
        return configs
    }

    /**
     * Queries available high-speed video resolutions.
     */
    fun queryHighSpeedSizes(chars: CameraCharacteristics): List<Size> {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return emptyList()
        return map.highSpeedVideoSizes?.toList() ?: emptyList()
    }

    /**
     * Queries available FPS ranges for a given high-speed resolution.
     */
    fun queryHighSpeedFpsRanges(chars: CameraCharacteristics, size: Size): List<Range<Int>> {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return emptyList()
        return map.getHighSpeedVideoFpsRangesFor(size)?.toList() ?: emptyList()
    }

    /**
     * Finds the configuration matching the preferred FPS (e.g. 240, 120) or returns the highest available.
     */
    fun selectOptimalHighSpeedConfig(
        chars: CameraCharacteristics,
        preferredFps: Int = 240
    ): HighSpeedConfig? {
        val configs = queryHighSpeedConfigs(chars)
        if (configs.isEmpty()) return null
        return configs.firstOrNull { it.fpsRange.upper >= preferredFps }
            ?: configs.maxByOrNull { it.fpsRange.upper }
    }

    /**
     * Initiates a constrained high-speed capture session, builds the high-speed request list,
     * and triggers the [onSessionReady] callback.
     */
    @Suppress("DEPRECATION")
    fun startHighSpeedSession(
        device: CameraDevice,
        surfaces: List<Surface>,
        targetFpsRange: Range<Int>,
        handler: Handler? = null,
        onSessionReady: (CameraConstrainedHighSpeedCaptureSession, List<CaptureRequest>) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val callback = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(session: CameraCaptureSession) {
                if (session is CameraConstrainedHighSpeedCaptureSession) {
                    try {
                        val requestBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                            surfaces.forEach { addTarget(it) }
                            set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, targetFpsRange)
                            set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                            set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                        }
                        val requestList = session.createHighSpeedRequestList(requestBuilder.build())
                        onSessionReady(session, requestList)
                    } catch (e: Throwable) {
                        Log.e(TAG, "Failed creating high-speed request list", e)
                        onError(e)
                    }
                } else {
                    onError(IllegalStateException("Active session is not a CameraConstrainedHighSpeedCaptureSession"))
                }
            }

            override fun onConfigureFailed(session: CameraCaptureSession) {
                onError(IllegalStateException("High-speed capture session configuration failed"))
            }
        }

        try {
            device.createConstrainedHighSpeedCaptureSession(surfaces, callback, handler)
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to start constrained high-speed capture session", e)
            onError(e)
        }
    }
}

// =========================================================================================
// 3. Camera2MultiCameraHelper: Logical Multi-Camera & Physical Lenses
// =========================================================================================

/**
 * Descriptor of a physical camera backing a logical multi-camera system (e.g. Ultra-Wide, Telephoto).
 */
data class PhysicalCameraDescriptor(
    val id: String,
    val lensFacing: Int,
    val focalLengths: List<Float>,
    val aperture: Float
)

/**
 * Inspection and configuration utilities for multi-camera systems (Android 9+ / API 28+).
 */
object Camera2MultiCameraHelper {

    private const val TAG = "Camera2MultiCameraHelper"

    /**
     * Checks if this camera is a logical multi-camera composed of multiple physical camera sensors.
     */
    fun isLogicalMultiCamera(chars: CameraCharacteristics): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val capabilities = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?: return false
        return capabilities.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
    }

    /**
     * Queries physical camera sensors composing the given logical camera ID.
     */
    fun queryPhysicalCameras(
        cameraManager: CameraManager,
        logicalCameraId: String
    ): List<PhysicalCameraDescriptor> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return emptyList()
        }
        return try {
            val logicalChars = cameraManager.getCameraCharacteristics(logicalCameraId)
            val physicalIds = logicalChars.physicalCameraIds
            if (physicalIds.isEmpty()) return emptyList()

            physicalIds.map { physicalId ->
                val pChars = cameraManager.getCameraCharacteristics(physicalId)
                val lensFacing = pChars.get(CameraCharacteristics.LENS_FACING)
                    ?: CameraCharacteristics.LENS_FACING_BACK
                val focalLengths = pChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList()
                    ?: emptyList()
                val aperture = pChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull() ?: 0f

                PhysicalCameraDescriptor(
                    id = physicalId,
                    lensFacing = lensFacing,
                    focalLengths = focalLengths,
                    aperture = aperture
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying physical cameras for logical camera $logicalCameraId", e)
            emptyList()
        }
    }

    /**
     * Creates an [OutputConfiguration] tied directly to a specific physical camera ID (API 28+).
     */
    fun createPhysicalOutputConfiguration(
        surface: Surface,
        physicalCameraId: String
    ): OutputConfiguration {
        val config = OutputConfiguration(surface)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            config.setPhysicalCameraId(physicalCameraId)
        }
        return config
    }

    /**
     * Sets a capture request key targeting a specific physical camera backing a logical camera (API 28+).
     */
    fun <T> setPhysicalCameraCaptureKey(
        builder: CaptureRequest.Builder,
        physicalCameraId: String,
        key: CaptureRequest.Key<T>,
        value: T
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setPhysicalCameraKey(key, value, physicalCameraId)
        }
    }
}

// =========================================================================================
// 4. Camera2FrameworkExtensions: Android 12+ (API 31+) Vendor Extensions
// =========================================================================================

/**
 * Inspection and session management for platform Camera2 vendor extensions (Android 12 / API 31+).
 */
object Camera2FrameworkExtensions {

    private const val TAG = "Camera2Extensions"

    /**
     * Checks if the given extension mode (e.g. HDR, Night, Bokeh, Face Retouch) is supported.
     */
    fun isExtensionSupported(context: Context, cameraId: String, extensionMode: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val extChars = cameraManager.getCameraExtensionCharacteristics(cameraId)
            extChars.supportedExtensions.contains(extensionMode)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query extension support: ${e.message}")
            false
        }
    }

    /**
     * Returns a list of supported extension modes for the specified camera.
     */
    fun getSupportedExtensions(context: Context, cameraId: String): List<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val extChars = cameraManager.getCameraExtensionCharacteristics(cameraId)
            extChars.supportedExtensions
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get supported extensions: ${e.message}")
            emptyList()
        }
    }

    /**
     * Human-readable label for a CameraExtensionCharacteristics mode.
     */
    fun getExtensionName(extensionMode: Int): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            when (extensionMode) {
                CameraExtensionCharacteristics.EXTENSION_AUTOMATIC -> "AUTOMATIC"
                CameraExtensionCharacteristics.EXTENSION_BOKEH -> "BOKEH"
                CameraExtensionCharacteristics.EXTENSION_HDR -> "HDR"
                CameraExtensionCharacteristics.EXTENSION_NIGHT -> "NIGHT"
                CameraExtensionCharacteristics.EXTENSION_FACE_RETOUCH -> "FACE_RETOUCH"
                else -> "UNKNOWN ($extensionMode)"
            }
        } else {
            "UNSUPPORTED"
        }
    }
}

/**
 * Wrapper managing a [CameraExtensionSession] lifecycle on Android 12+ (API 31+).
 */
@RequiresApi(Build.VERSION_CODES.S)
class FrameworkExtensionSessionHelper(
    val extensionMode: Int,
    private val session: CameraExtensionSession
) : AutoCloseable {

    private val tag = "FrameworkExtSession"

    val device: CameraDevice get() = session.device

    @Throws(CameraAccessException::class)
    fun setRepeatingRequest(
        request: CaptureRequest,
        executor: Executor,
        callback: CameraExtensionSession.ExtensionCaptureCallback
    ): Int {
        return session.setRepeatingRequest(request, executor, callback)
    }

    @Throws(CameraAccessException::class)
    fun capture(
        request: CaptureRequest,
        executor: Executor,
        callback: CameraExtensionSession.ExtensionCaptureCallback
    ): Int {
        return session.capture(request, executor, callback)
    }

    @Throws(CameraAccessException::class)
    fun stopRepeating() {
        session.stopRepeating()
    }

    override fun close() {
        try {
            session.close()
        } catch (e: Exception) {
            Log.w(tag, "Error closing CameraExtensionSession", e)
        }
    }

    companion object {
        /**
         * Asynchronously creates a [CameraExtensionSession] on Android 12+.
         */
        @RequiresApi(Build.VERSION_CODES.S)
        fun createSession(
            device: CameraDevice,
            extensionMode: Int,
            surfaces: List<Surface>,
            executor: Executor,
            onConfigured: (FrameworkExtensionSessionHelper) -> Unit,
            onConfigureFailed: (CameraExtensionSession) -> Unit,
            onError: (Throwable) -> Unit
        ) {
            try {
                val outputConfigs = surfaces.map { OutputConfiguration(it) }
                val callback = object : CameraExtensionSession.StateCallback() {
                    override fun onConfigured(session: CameraExtensionSession) {
                        onConfigured(FrameworkExtensionSessionHelper(extensionMode, session))
                    }

                    override fun onConfigureFailed(session: CameraExtensionSession) {
                        onConfigureFailed(session)
                    }

                    override fun onClosed(session: CameraExtensionSession) {
                        super.onClosed(session)
                    }
                }
                val config = ExtensionSessionConfiguration(
                    extensionMode,
                    outputConfigs,
                    executor,
                    callback
                )
                device.createExtensionSession(config)
            } catch (e: Throwable) {
                onError(e)
            }
        }
    }
}

// =========================================================================================
// 5. Camera2FaceDetectionHelper: Real-time Face & Landmark Detection
// =========================================================================================

/**
 * Parsed representation of a face detected by Camera2 ISP statistics.
 */
data class Camera2DetectedFace(
    val id: Int,
    val score: Int,
    val bounds: Rect,
    val leftEye: Point?,
    val rightEye: Point?,
    val mouth: Point?
)

/**
 * Helper to enable and parse face detection statistics from [CaptureResult].
 */
object Camera2FaceDetectionHelper {

    /**
     * Checks if face detection is supported on this camera.
     */
    fun isFaceDetectionSupported(chars: CameraCharacteristics): Boolean {
        val modes = chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)
            ?: return false
        return modes.any { it != CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF }
    }

    /**
     * Queries the maximum number of faces simultaneously detectable.
     */
    fun getMaxFaceCount(chars: CameraCharacteristics): Int {
        return chars.get(CameraCharacteristics.STATISTICS_INFO_MAX_FACE_COUNT) ?: 0
    }

    /**
     * Configures the capture request to enable face detection (FULL mode preferred for landmarks).
     *
     * @return The applied face detect mode integer.
     */
    fun enableFaceDetection(
        builder: CaptureRequest.Builder,
        chars: CameraCharacteristics,
        preferFull: Boolean = true
    ): Int {
        val availableModes = chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)
            ?: intArrayOf(CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF)

        val targetMode = if (preferFull && availableModes.contains(CameraMetadata.STATISTICS_FACE_DETECT_MODE_FULL)) {
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_FULL
        } else if (availableModes.contains(CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE)) {
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE
        } else {
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF
        }

        builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, targetMode)
        return targetMode
    }

    /**
     * Extracts detected faces and their landmarks from the given capture result.
     */
    fun parseFaces(result: TotalCaptureResult): List<Camera2DetectedFace> {
        val faces = result.get(CaptureResult.STATISTICS_FACES) ?: return emptyList()
        return faces.map { face ->
            Camera2DetectedFace(
                id = face.id,
                score = face.score,
                bounds = face.bounds,
                leftEye = face.leftEyePosition,
                rightEye = face.rightEyePosition,
                mouth = face.mouthPosition
            )
        }
    }
}

// =========================================================================================
// 6. Camera2TorchStrengthManager: Android 13+ Multi-Level Torch Strength
// =========================================================================================

/**
 * Manages multi-level flashlight torch brightness (Android 13 / API 33+).
 */
object Camera2TorchStrengthManager {

    private const val TAG = "Camera2TorchStrength"

    /**
     * Checks if multi-level torch strength adjustment is supported (level > 1).
     */
    fun isTorchStrengthSupported(chars: CameraCharacteristics): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val maxLevel = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        return maxLevel > 1
    }

    /**
     * Queries the maximum torch brightness level supported.
     */
    fun getMaxTorchLevel(chars: CameraCharacteristics): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return 1
        return chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
    }

    /**
     * Queries the default torch brightness level.
     */
    fun getDefaultTorchLevel(chars: CameraCharacteristics): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return 1
        return chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
    }

    /**
     * Sets the torch brightness strength level.
     *
     * @param cameraManager System CameraManager instance.
     * @param cameraId Camera ID with torch unit.
     * @param level Strength level (1 to maxLevel). Values <= 0 turn torch off.
     */
    fun setTorchStrength(cameraManager: CameraManager, cameraId: String, level: Int) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (level <= 0) {
                    cameraManager.setTorchMode(cameraId, false)
                } else {
                    cameraManager.turnOnTorchWithStrengthLevel(cameraId, level)
                }
            } else {
                cameraManager.setTorchMode(cameraId, level > 0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed setting torch strength level to $level on $cameraId", e)
        }
    }

    /**
     * Queries the current torch strength level on Android 13+.
     */
    fun getTorchStrength(cameraManager: CameraManager, cameraId: String): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return try {
                cameraManager.getTorchStrengthLevel(cameraId)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to get torch strength level", e)
                0
            }
        }
        return 0
    }
}

// =========================================================================================
// 7. Camera2MediaCodecPipeline: Direct Hardware Video & Audio Encoding
// =========================================================================================

/**
 * Direct hardware video and audio recording pipeline using [MediaCodec] + [MediaMuxer] + [AudioRecord].
 *
 * Provides a dedicated input [Surface] created directly from the hardware video encoder, avoiding
 * intermediate memory copies, and synchronizes audio AAC packets into a final MP4 container.
 */
class Camera2MediaCodecPipeline(
    val width: Int,
    val height: Int,
    val fps: Int = 30,
    val bitrate: Int = 10_000_000,
    val videoMimeType: String = MediaFormat.MIMETYPE_VIDEO_AVC,
    val audioBitrate: Int = 128_000,
    val sampleRate: Int = 44_100,
    val channelCount: Int = 1,
    val enableAudio: Boolean = true,
    val iFrameInterval: Int = 1
) {

    private val tag = "MediaCodecPipeline"

    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    private var mediaMuxer: MediaMuxer? = null

    private var inputSurface: Surface? = null
    val surface: Surface? get() = inputSurface

    private val isRecording = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)
    private var targetOutputFile: File? = null

    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var isMuxerStarted = false
    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private val muxerLock = Object()

    private var hasAudio = enableAudio
    private var videoDrainThread: Thread? = null
    private var audioInputThread: Thread? = null
    private var audioDrainThread: Thread? = null

    @Volatile
    private var pauseStartNs = 0L

    @Volatile
    private var totalPauseOffsetUs = 0L

    @Volatile
    private var lastVideoPtsUs = 0L

    @Volatile
    private var lastAudioPtsUs = 0L

    /**
     * Prepares encoders, allocates input surface, and configures muxer for the target file.
     * Must be called before adding the surface to the CameraCaptureSession.
     *
     * @return The hardware input [Surface] for the Camera2 session.
     */
    @Synchronized
    fun prepare(outputFile: File): Surface {
        targetOutputFile = outputFile
        totalPauseOffsetUs = 0L
        lastVideoPtsUs = 0L
        lastAudioPtsUs = 0L
        videoTrackIndex = -1
        audioTrackIndex = -1
        isMuxerStarted = false
        hasAudio = enableAudio

        // 1. Configure Video Encoder
        val videoFormat = MediaFormat.createVideoFormat(videoMimeType, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, iFrameInterval)
        }

        val vEncoder = MediaCodec.createEncoderByType(videoMimeType)
        vEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = vEncoder.createInputSurface()
        vEncoder.start()
        videoEncoder = vEncoder

        // 2. Configure Audio Subsystem (if requested)
        if (hasAudio) {
            try {
                val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, audioBitrate)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
                }

                val aEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                aEncoder.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                aEncoder.start()
                audioEncoder = aEncoder

                val channelConfig = if (channelCount == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
                val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT)
                val bufferSize = maxOf(minBufferSize * 2, 8192)

                @SuppressLint("MissingPermission")
                val record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfig,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )

                if (record.state == AudioRecord.STATE_INITIALIZED) {
                    audioRecord = record
                } else {
                    Log.w(tag, "AudioRecord initialization failed, recording video only")
                    record.release()
                    audioRecord = null
                    hasAudio = false
                }
            } catch (e: Exception) {
                Log.w(tag, "Audio pipeline setup failed (${e.message}), falling back to video only", e)
                hasAudio = false
            }
        }

        // 3. Configure MediaMuxer
        mediaMuxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        return inputSurface ?: throw IllegalStateException("Input surface failed to initialize")
    }

    /**
     * Starts encoding and muxing threads.
     */
    @Synchronized
    fun start(
        onStarted: () -> Unit = {},
        onError: (Throwable) -> Unit = {}
    ) {
        if (isRecording.get()) return
        val vEncoder = videoEncoder ?: run {
            onError(IllegalStateException("Pipeline not prepared. Call prepare() first."))
            return
        }

        try {
            isRecording.set(true)
            isPaused.set(false)

            // Start AudioRecord
            if (hasAudio) {
                try {
                    audioRecord?.startRecording()
                } catch (e: Exception) {
                    Log.w(tag, "Could not start audio recording, falling back to video only", e)
                    hasAudio = false
                }
            }

            // Launch Video Drain Loop
            videoDrainThread = Thread({
                drainVideoLoop(vEncoder)
            }, "MediaCodecPipeline-VideoDrain").apply { start() }

            // Launch Audio Threads
            if (hasAudio && audioEncoder != null && audioRecord != null) {
                audioInputThread = Thread({
                    audioInputLoop()
                }, "MediaCodecPipeline-AudioInput").apply { start() }

                audioDrainThread = Thread({
                    drainAudioLoop()
                }, "MediaCodecPipeline-AudioDrain").apply { start() }
            }

            onStarted()
        } catch (e: Throwable) {
            isRecording.set(false)
            onError(e)
        }
    }

    /**
     * Convenience method to prepare and start in a single call.
     */
    fun start(
        outputFile: File,
        onStarted: () -> Unit = {},
        onError: (Throwable) -> Unit = {}
    ): Surface {
        val s = prepare(outputFile)
        start(onStarted, onError)
        return s
    }

    /**
     * Pauses the recording. Video encoder surface input is suspended.
     */
    fun pause() {
        if (!isRecording.get() || isPaused.get()) return
        isPaused.set(true)
        pauseStartNs = System.nanoTime()
        try {
            val bundle = Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 1) }
            videoEncoder?.setParameters(bundle)
        } catch (e: Exception) {
            Log.w(tag, "Failed to suspend video encoder surface input", e)
        }
    }

    /**
     * Resumes the recording.
     */
    fun resume() {
        if (!isRecording.get() || !isPaused.get()) return
        totalPauseOffsetUs += (System.nanoTime() - pauseStartNs) / 1000L
        isPaused.set(false)
        try {
            val bundle = Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 0) }
            videoEncoder?.setParameters(bundle)
        } catch (e: Exception) {
            Log.w(tag, "Failed to resume video encoder surface input", e)
        }
    }

    fun isRecording(): Boolean = isRecording.get()
    fun isPaused(): Boolean = isPaused.get()

    /**
     * Stops the pipeline gracefully, signals end-of-stream, waits for frames to drain,
     * finalizes the MP4 container, and invokes [onStopped].
     */
    fun stop(
        onStopped: (File) -> Unit = {},
        onError: (Throwable) -> Unit = {}
    ) {
        if (!isRecording.getAndSet(false)) {
            targetOutputFile?.let { onStopped(it) }
            return
        }

        Thread({
            try {
                // Signal End-of-Stream to hardware video encoder
                try {
                    videoEncoder?.signalEndOfInputStream()
                } catch (e: Exception) {
                    Log.w(tag, "Failed to signal EOS on video encoder", e)
                }

                // Wait for drain threads to finish processing remaining packets
                try {
                    videoDrainThread?.join(2000)
                    audioInputThread?.join(1000)
                    audioDrainThread?.join(1000)
                } catch (_: InterruptedException) {}

                releaseInternal()

                val savedFile = targetOutputFile
                if (savedFile != null && savedFile.exists() && savedFile.length() > 0) {
                    onStopped(savedFile)
                } else {
                    onError(IOException("Recorded video file is empty or missing"))
                }
            } catch (e: Throwable) {
                Log.e(tag, "Error stopping MediaCodec pipeline", e)
                onError(e)
            }
        }, "MediaCodecPipeline-Stopper").start()
    }

    /**
     * Immediate teardown of hardware encoders, record instances, and surfaces.
     */
    fun release() {
        isRecording.set(false)
        releaseInternal()
    }

    private fun checkStartMuxerLocked() {
        val videoReady = videoTrackIndex >= 0
        val audioReady = !hasAudio || audioTrackIndex >= 0
        if (videoReady && audioReady && !isMuxerStarted) {
            mediaMuxer?.start()
            isMuxerStarted = true
            muxerLock.notifyAll()
        }
    }

    private fun drainVideoLoop(encoder: MediaCodec) {
        val bufferInfo = MediaCodec.BufferInfo()
        val timeoutUs = 10_000L

        while (isRecording.get() || !isMuxerStarted) {
            val status = try {
                encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            } catch (e: Exception) {
                Log.e(tag, "Error dequeuing video output buffer", e)
                break
            }

            if (status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val newFormat = encoder.outputFormat
                synchronized(muxerLock) {
                    if (!isMuxerStarted) {
                        videoTrackIndex = mediaMuxer?.addTrack(newFormat) ?: -1
                        checkStartMuxerLocked()
                    }
                }
            } else if (status >= 0) {
                val encodedData = encoder.getOutputBuffer(status)
                if (encodedData != null) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        bufferInfo.size = 0
                    }

                    if (bufferInfo.size > 0 && !isPaused.get()) {
                        synchronized(muxerLock) {
                            while (!isMuxerStarted && isRecording.get()) {
                                try {
                                    muxerLock.wait(50)
                                } catch (_: InterruptedException) {
                                    break
                                }
                            }
                            if (isMuxerStarted && videoTrackIndex >= 0) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)

                                bufferInfo.presentationTimeUs = maxOf(0L, bufferInfo.presentationTimeUs - totalPauseOffsetUs)
                                if (bufferInfo.presentationTimeUs <= lastVideoPtsUs) {
                                    bufferInfo.presentationTimeUs = lastVideoPtsUs + 1
                                }
                                lastVideoPtsUs = bufferInfo.presentationTimeUs

                                mediaMuxer?.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                            }
                        }
                    }

                    encoder.releaseOutputBuffer(status, false)
                }

                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    break
                }
            }
        }
    }

    private fun audioInputLoop() {
        val record = audioRecord ?: return
        val encoder = audioEncoder ?: return
        val audioBuffer = ByteArray(4096)
        var totalAudioBytes = 0L

        while (isRecording.get()) {
            if (isPaused.get()) {
                try {
                    Thread.sleep(15)
                } catch (_: InterruptedException) {
                    break
                }
                continue
            }

            val readBytes = record.read(audioBuffer, 0, audioBuffer.size)
            if (readBytes > 0) {
                val inputIndex = try {
                    encoder.dequeueInputBuffer(10_000L)
                } catch (e: Exception) {
                    -1
                }
                if (inputIndex >= 0) {
                    val inputBuffer = encoder.getInputBuffer(inputIndex)
                    inputBuffer?.clear()
                    inputBuffer?.put(audioBuffer, 0, readBytes)

                    val ptsUs = (totalAudioBytes * 1_000_000L) / (sampleRate * channelCount * 2L)
                    totalAudioBytes += readBytes
                    encoder.queueInputBuffer(inputIndex, 0, readBytes, ptsUs, 0)
                }
            }
        }

        // Queue End-of-Stream to Audio Encoder
        try {
            val eosIndex = encoder.dequeueInputBuffer(10_000L)
            if (eosIndex >= 0) {
                encoder.queueInputBuffer(eosIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
        } catch (_: Exception) {}
    }

    private fun drainAudioLoop() {
        val encoder = audioEncoder ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        val timeoutUs = 10_000L

        while (isRecording.get() || !isMuxerStarted) {
            val status = try {
                encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            } catch (e: Exception) {
                Log.e(tag, "Error dequeuing audio output buffer", e)
                break
            }

            if (status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val newFormat = encoder.outputFormat
                synchronized(muxerLock) {
                    if (!isMuxerStarted) {
                        audioTrackIndex = mediaMuxer?.addTrack(newFormat) ?: -1
                        checkStartMuxerLocked()
                    }
                }
            } else if (status >= 0) {
                val encodedData = encoder.getOutputBuffer(status)
                if (encodedData != null) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        bufferInfo.size = 0
                    }

                    if (bufferInfo.size > 0 && !isPaused.get()) {
                        synchronized(muxerLock) {
                            while (!isMuxerStarted && isRecording.get()) {
                                try {
                                    muxerLock.wait(50)
                                } catch (_: InterruptedException) {
                                    break
                                }
                            }
                            if (isMuxerStarted && audioTrackIndex >= 0) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)

                                bufferInfo.presentationTimeUs = maxOf(0L, bufferInfo.presentationTimeUs - totalPauseOffsetUs)
                                if (bufferInfo.presentationTimeUs <= lastAudioPtsUs) {
                                    bufferInfo.presentationTimeUs = lastAudioPtsUs + 1
                                }
                                lastAudioPtsUs = bufferInfo.presentationTimeUs

                                mediaMuxer?.writeSampleData(audioTrackIndex, encodedData, bufferInfo)
                            }
                        }
                    }

                    encoder.releaseOutputBuffer(status, false)
                }

                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    break
                }
            }
        }
    }

    private fun releaseInternal() {
        synchronized(muxerLock) {
            if (isMuxerStarted) {
                try {
                    mediaMuxer?.stop()
                } catch (e: Exception) {
                    Log.w(tag, "Failed to cleanly stop MediaMuxer", e)
                }
                isMuxerStarted = false
            }
            try {
                mediaMuxer?.release()
            } catch (e: Exception) {
                Log.w(tag, "Failed to release MediaMuxer", e)
            }
            mediaMuxer = null
        }

        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        try {
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        try {
            videoEncoder?.stop()
        } catch (_: Exception) {}
        try {
            videoEncoder?.release()
        } catch (_: Exception) {}
        videoEncoder = null

        try {
            audioEncoder?.stop()
        } catch (_: Exception) {}
        try {
            audioEncoder?.release()
        } catch (_: Exception) {}
        audioEncoder = null

        try {
            inputSurface?.release()
        } catch (_: Exception) {}
        inputSurface = null
    }
}

// =========================================================================================
// 8. Camera2IspModesHelper: Pro ISP Tuning & Stabilizations
// =========================================================================================

/**
 * Helper to inspect and apply ISP algorithms including Color Effects, OIS/EIS,
 * Noise Reduction, Edge Modes, Distortion Correction, AE/AWB Locks, and Anti-Banding.
 */
object Camera2IspModesHelper {

    // --- Color Effects ---

    /**
     * Returns list of supported [CaptureRequest.CONTROL_EFFECT_MODE] constants.
     */
    fun getSupportedColorEffects(chars: CameraCharacteristics): List<Int> {
        return chars.get(CameraCharacteristics.CONTROL_AVAILABLE_EFFECTS)?.toList() ?: emptyList()
    }

    /**
     * Checks if a particular color effect mode is supported.
     */
    fun isColorEffectSupported(chars: CameraCharacteristics, effectMode: Int): Boolean {
        return chars.get(CameraCharacteristics.CONTROL_AVAILABLE_EFFECTS)?.contains(effectMode) == true
    }

    /**
     * Sets the active color effect (e.g. MONO, SEPIA, NEGATIVE, AQUA).
     */
    fun setColorEffect(builder: CaptureRequest.Builder, effectMode: Int) {
        builder.set(CaptureRequest.CONTROL_EFFECT_MODE, effectMode)
    }

    // --- Optical Image Stabilization (OIS) ---

    /**
     * Checks if hardware Lens Optical Stabilization is available.
     */
    fun isOisSupported(chars: CameraCharacteristics): Boolean {
        val modes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: return false
        return modes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)
    }

    /**
     * Enables or disables Lens Optical Stabilization.
     */
    fun setOpticalStabilization(builder: CaptureRequest.Builder, enable: Boolean) {
        val mode = if (enable) {
            CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON
        } else {
            CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF
        }
        builder.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, mode)
    }

    // --- Video Electronic Image Stabilization (EIS) ---

    /**
     * Checks if software Electronic Image Stabilization (EIS) is available.
     */
    fun isVideoStabilizationSupported(chars: CameraCharacteristics): Boolean {
        val modes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: return false
        return modes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)
    }

    /**
     * Checks if preview stabilization is supported (Android 13+ / API 33+).
     */
    fun isPreviewStabilizationSupported(chars: CameraCharacteristics): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val modes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: return false
        return modes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION)
    }

    /**
     * Enables or disables Video Electronic Image Stabilization (EIS).
     */
    fun setVideoStabilization(builder: CaptureRequest.Builder, enable: Boolean) {
        val mode = if (enable) {
            CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
        } else {
            CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        }
        builder.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, mode)
    }

    /**
     * Enables or disables real-time preview stabilization (Android 13+ / API 33+).
     */
    fun setPreviewStabilization(builder: CaptureRequest.Builder, enable: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val mode = if (enable) {
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
            } else {
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            }
            builder.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, mode)
        }
    }

    // --- Noise Reduction ---

    /**
     * Returns supported noise reduction modes (OFF, FAST, HIGH_QUALITY, MINIMAL, ZERO_SHUTTER_LAG).
     */
    fun getSupportedNoiseReductionModes(chars: CameraCharacteristics): List<Int> {
        return chars.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)?.toList() ?: emptyList()
    }

    /**
     * Sets the active noise reduction algorithm.
     */
    fun setNoiseReductionMode(builder: CaptureRequest.Builder, mode: Int) {
        builder.set(CaptureRequest.NOISE_REDUCTION_MODE, mode)
    }

    // --- Edge Enhancement ---

    /**
     * Returns supported edge enhancement sharpening modes (OFF, FAST, HIGH_QUALITY, ZERO_SHUTTER_LAG).
     */
    fun getSupportedEdgeModes(chars: CameraCharacteristics): List<Int> {
        return chars.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)?.toList() ?: emptyList()
    }

    /**
     * Sets the active edge enhancement / sharpening mode.
     */
    fun setEdgeMode(builder: CaptureRequest.Builder, mode: Int) {
        builder.set(CaptureRequest.EDGE_MODE, mode)
    }

    // --- Distortion Correction (Android 9+ / API 28+) ---

    /**
     * Checks if geometric lens distortion correction is available.
     */
    fun isDistortionCorrectionSupported(chars: CameraCharacteristics): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val modes = chars.get(CameraCharacteristics.DISTORTION_CORRECTION_AVAILABLE_MODES) ?: return false
        return modes.any { it != CameraMetadata.DISTORTION_CORRECTION_MODE_OFF }
    }

    /**
     * Returns supported distortion correction modes.
     */
    fun getSupportedDistortionCorrectionModes(chars: CameraCharacteristics): List<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyList()
        return chars.get(CameraCharacteristics.DISTORTION_CORRECTION_AVAILABLE_MODES)?.toList() ?: emptyList()
    }

    /**
     * Sets the distortion correction mode (OFF, FAST, HIGH_QUALITY).
     */
    fun setDistortionCorrectionMode(builder: CaptureRequest.Builder, mode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.set(CaptureRequest.DISTORTION_CORRECTION_MODE, mode)
        }
    }

    // --- AE / AWB Locks ---

    /**
     * Checks if Auto Exposure lock is supported.
     */
    fun isAeLockSupported(chars: CameraCharacteristics): Boolean {
        return chars.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true
    }

    /**
     * Locks or unlocks Auto Exposure state.
     */
    fun setAeLock(builder: CaptureRequest.Builder, locked: Boolean) {
        builder.set(CaptureRequest.CONTROL_AE_LOCK, locked)
    }

    /**
     * Checks if Auto White Balance lock is supported.
     */
    fun isAwbLockSupported(chars: CameraCharacteristics): Boolean {
        return chars.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) == true
    }

    /**
     * Locks or unlocks Auto White Balance state.
     */
    fun setAwbLock(builder: CaptureRequest.Builder, locked: Boolean) {
        builder.set(CaptureRequest.CONTROL_AWB_LOCK, locked)
    }

    // --- Anti-Banding ---

    /**
     * Returns supported anti-banding modes (OFF, 50HZ, 60HZ, AUTO).
     */
    fun getSupportedAntibandingModes(chars: CameraCharacteristics): List<Int> {
        return chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES)?.toList() ?: emptyList()
    }

    /**
     * Sets the anti-banding frequency mode to eliminate light flicker.
     */
    fun setAntibandingMode(builder: CaptureRequest.Builder, mode: Int) {
        builder.set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, mode)
    }
}

// =========================================================================================
// 10. ExtensionSessionConfiguration & CameraCaptureSession Advanced Operations
// =========================================================================================

/**
 * Diagnostics snapshot of [ExtensionSessionConfiguration] properties on Android 12+ (API 31+)
 * and ColorSpace / Postview output configuration on Android 14+ (API 34+).
 *
 * @property extensionMode The extension mode passed to [ExtensionSessionConfiguration].
 * @property outputCount Number of [OutputConfiguration] instances returned by `getOutputConfigurations()`.
 * @property hasExecutor Whether `getExecutor()` returned a non-null [Executor].
 * @property hasStateCallback Whether `getStateCallback()` returned a non-null [CameraExtensionSession.StateCallback].
 * @property colorSpaceName Name of the [ColorSpace] returned after `setColorSpace()`.
 * @property colorSpaceClearedName Status string after calling `clearColorSpace()`.
 * @property hasPostviewOutput Whether `getPostviewOutputConfiguration()` returned non-null after `setPostviewOutputConfiguration()`.
 * @property api34FeaturesAvailable Whether API 34+ (`setColorSpace` / `setPostviewOutputConfiguration`) ran.
 */
data class ExtensionSessionConfigReport(
    val extensionMode: Int,
    val outputCount: Int,
    val hasExecutor: Boolean,
    val hasStateCallback: Boolean,
    val colorSpaceName: String,
    val colorSpaceClearedName: String,
    val hasPostviewOutput: Boolean,
    val api34FeaturesAvailable: Boolean
)

/**
 * Helper for building and inspecting [ExtensionSessionConfiguration] instances across API 31–36.
 */
object Camera2ExtensionConfigHelper {

    /**
     * Constructs and inspects an [ExtensionSessionConfiguration] with optional API 34+
     * [ColorSpace.Named] and postview [OutputConfiguration] settings.
     */
    fun inspectExtensionSessionConfiguration(
        extensionMode: Int,
        executor: Executor,
        colorSpaceNamed: ColorSpace.Named? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ColorSpace.Named.SRGB else null
    ): ExtensionSessionConfigReport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return ExtensionSessionConfigReport(
                extensionMode = extensionMode,
                outputCount = 0,
                hasExecutor = false,
                hasStateCallback = false,
                colorSpaceName = "Requires API 31+",
                colorSpaceClearedName = "Requires API 34+",
                hasPostviewOutput = false,
                api34FeaturesAvailable = false
            )
        }
        return inspectExtensionSessionConfigurationApi31(extensionMode, executor, colorSpaceNamed)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun inspectExtensionSessionConfigurationApi31(
        extensionMode: Int,
        executor: Executor,
        colorSpaceNamed: ColorSpace.Named?
    ): ExtensionSessionConfigReport {
        val mainReader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 1)
        val postviewReader = ImageReader.newInstance(320, 240, ImageFormat.JPEG, 1)
        return try {
            val mainOutput = OutputConfiguration(mainReader.surface)
            val callback = object : CameraExtensionSession.StateCallback() {
                override fun onConfigured(session: CameraExtensionSession) {}
                override fun onConfigureFailed(session: CameraExtensionSession) {}
            }
            val config = ExtensionSessionConfiguration(
                extensionMode,
                listOf(mainOutput),
                executor,
                callback
            )
            var csName = "API 34+ required"
            var csCleared = "API 34+ required"
            var hasPostview = false
            val isApi34 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            if (isApi34) {
                val api34Result = configureApi34ExtensionOptions(config, postviewReader.surface, colorSpaceNamed)
                csName = api34Result.first
                csCleared = api34Result.second
                hasPostview = api34Result.third
            }
            ExtensionSessionConfigReport(
                extensionMode = config.extension,
                outputCount = config.outputConfigurations.size,
                hasExecutor = config.executor === executor,
                hasStateCallback = config.stateCallback === callback,
                colorSpaceName = csName,
                colorSpaceClearedName = csCleared,
                hasPostviewOutput = hasPostview,
                api34FeaturesAvailable = isApi34
            )
        } finally {
            runCatching { mainReader.close() }
            runCatching { postviewReader.close() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun configureApi34ExtensionOptions(
        config: ExtensionSessionConfiguration,
        postviewSurface: Surface,
        colorSpaceNamed: ColorSpace.Named?
    ): Triple<String, String, Boolean> {
        val targetColorSpace = colorSpaceNamed ?: ColorSpace.Named.SRGB
        config.setColorSpace(targetColorSpace)
        val setCsName = config.colorSpace?.name ?: "null"
        config.clearColorSpace()
        val clearedCsName = config.colorSpace?.name ?: "Cleared (null)"
        config.setColorSpace(targetColorSpace)
        val postviewConfig = OutputConfiguration(postviewSurface)
        config.setPostviewOutputConfiguration(postviewConfig)
        val hasPostview = config.postviewOutputConfiguration != null
        return Triple(setCsName, clearedCsName, hasPostview)
    }
}

/**
 * Diagnostics snapshot of [CameraCaptureSession] offline, burst, single-request, and output
 * configuration operations.
 *
 * @property supportsOfflineProcessing Whether [CameraCaptureSession.supportsOfflineProcessing] is true.
 * @property offlineSwitchStatus Result or availability of [CameraCaptureSession.switchToOffline].
 * @property burstRequestsStatus Result or availability of [CameraCaptureSession.captureBurstRequests].
 * @property repeatingBurstStatus Result or availability of [CameraCaptureSession.setRepeatingBurstRequests].
 * @property singleRequestStatus Result or availability of [CameraCaptureSession.captureSingleRequest].
 * @property singleRepeatingStatus Result or availability of [CameraCaptureSession.setSingleRepeatingRequest].
 * @property finalizeOutputStatus Result or availability of [CameraCaptureSession.finalizeOutputConfigurations].
 * @property updateOutputStatus Result or availability of [CameraCaptureSession.updateOutputConfiguration].
 */
data class CameraCaptureSessionOpsReport(
    val supportsOfflineProcessing: Boolean,
    val offlineSwitchStatus: String,
    val burstRequestsStatus: String,
    val repeatingBurstStatus: String,
    val singleRequestStatus: String,
    val singleRepeatingStatus: String,
    val finalizeOutputStatus: String,
    val updateOutputStatus: String
)

/**
 * Helper for invoking and probing [CameraCaptureSession] offline switching, executor-based
 * burst/single requests, and dynamic output configuration updates.
 */
object Camera2SessionOpsHelper {

    /**
     * Checks whether [session] supports offline processing for [surface] on API 30+.
     */
    fun supportsOfflineProcessing(session: CameraCaptureSession, surface: Surface): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return runCatching { session.supportsOfflineProcessing(surface) }.getOrDefault(false)
    }

    /**
     * Switches [session] to a [CameraOfflineSession] for [surfaces] on API 30+.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    @Throws(CameraAccessException::class)
    fun switchToOfflineSession(
        session: CameraCaptureSession,
        surfaces: Collection<Surface>,
        executor: Executor,
        callback: CameraOfflineSession.CameraOfflineSessionCallback
    ): CameraOfflineSession? {
        return session.switchToOffline(surfaces, executor, callback)
    }

    /**
     * Submits a single [CaptureRequest] via executor on API 28+.
     */
    @RequiresApi(Build.VERSION_CODES.P)
    @Throws(CameraAccessException::class)
    fun captureSingle(
        session: CameraCaptureSession,
        request: CaptureRequest,
        executor: Executor,
        callback: CameraCaptureSession.CaptureCallback
    ): Int = session.captureSingleRequest(request, executor, callback)

    /**
     * Submits a repeating single [CaptureRequest] via executor on API 28+.
     */
    @RequiresApi(Build.VERSION_CODES.P)
    @Throws(CameraAccessException::class)
    fun setSingleRepeating(
        session: CameraCaptureSession,
        request: CaptureRequest,
        executor: Executor,
        callback: CameraCaptureSession.CaptureCallback
    ): Int = session.setSingleRepeatingRequest(request, executor, callback)

    /**
     * Submits a burst of [CaptureRequest]s via executor on API 28+.
     */
    @RequiresApi(Build.VERSION_CODES.P)
    @Throws(CameraAccessException::class)
    fun captureBurst(
        session: CameraCaptureSession,
        requests: List<CaptureRequest>,
        executor: Executor,
        callback: CameraCaptureSession.CaptureCallback
    ): Int = session.captureBurstRequests(requests, executor, callback)

    /**
     * Submits a repeating burst of [CaptureRequest]s via executor on API 28+.
     */
    @RequiresApi(Build.VERSION_CODES.P)
    @Throws(CameraAccessException::class)
    fun setRepeatingBurst(
        session: CameraCaptureSession,
        requests: List<CaptureRequest>,
        executor: Executor,
        callback: CameraCaptureSession.CaptureCallback
    ): Int = session.setRepeatingBurstRequests(requests, executor, callback)

    /**
     * Finalizes deferred [OutputConfiguration]s on [session].
     */
    @Throws(CameraAccessException::class)
    fun finalizeOutputs(session: CameraCaptureSession, outputs: List<OutputConfiguration>) {
        session.finalizeOutputConfigurations(outputs)
    }

    /**
     * Updates an [OutputConfiguration] on [session] on API 26+.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    @Throws(CameraAccessException::class)
    fun updateOutput(session: CameraCaptureSession, output: OutputConfiguration) {
        session.updateOutputConfiguration(output)
    }

    /**
     * Probes all [CameraCaptureSession] operations against an optional live [session] (or reports
     * API-level readiness when [session] is null).
     */
    fun probeSessionOperations(
        session: CameraCaptureSession?,
        surface: Surface?,
        request: CaptureRequest?,
        outputConfig: OutputConfiguration?,
        executor: Executor
    ): CameraCaptureSessionOpsReport {
        val supportsOffline = if (session != null && surface != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            supportsOfflineProcessing(session, surface)
        } else false

        val offlineStatus = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> "Requires API 30+"
            session == null || surface == null -> "API 30+ ready (no active session)"
            else -> runCatching {
                val offlineCb = object : CameraOfflineSession.CameraOfflineSessionCallback() {
                    override fun onReady(s: CameraOfflineSession) { s.close() }
                    override fun onSwitchFailed(s: CameraOfflineSession) {}
                    override fun onIdle(s: CameraOfflineSession) {}
                    override fun onError(s: CameraOfflineSession, status: Int) {}
                    override fun onClosed(s: CameraOfflineSession) {}
                }
                val offline = switchToOfflineSession(session, listOf(surface), executor, offlineCb)
                if (offline != null) "Switched to offline session" else "Returned null"
            }.getOrElse { "Error: ${it.javaClass.simpleName}" }
        }

        val dummyCb = object : CameraCaptureSession.CaptureCallback() {}

        val burstStatus = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.P -> "Requires API 28+"
            session == null || request == null -> "API 28+ ready (no active session)"
            else -> runCatching { "Seq #${captureBurst(session, listOf(request), executor, dummyCb)}" }
                .getOrElse { "Error: ${it.javaClass.simpleName}" }
        }

        val repBurstStatus = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.P -> "Requires API 28+"
            session == null || request == null -> "API 28+ ready (no active session)"
            else -> runCatching { "Seq #${setRepeatingBurst(session, listOf(request), executor, dummyCb)}" }
                .getOrElse { "Error: ${it.javaClass.simpleName}" }
        }

        val singleStatus = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.P -> "Requires API 28+"
            session == null || request == null -> "API 28+ ready (no active session)"
            else -> runCatching { "Seq #${captureSingle(session, request, executor, dummyCb)}" }
                .getOrElse { "Error: ${it.javaClass.simpleName}" }
        }

        val singleRepStatus = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.P -> "Requires API 28+"
            session == null || request == null -> "API 28+ ready (no active session)"
            else -> runCatching { "Seq #${setSingleRepeating(session, request, executor, dummyCb)}" }
                .getOrElse { "Error: ${it.javaClass.simpleName}" }
        }

        val finalizeStatus = when {
            session == null || outputConfig == null -> "API 24+ ready (no active session)"
            else -> runCatching {
                finalizeOutputs(session, listOf(outputConfig))
                "Finalized"
            }.getOrElse { "Error: ${it.javaClass.simpleName}" }
        }

        val updateStatus = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O -> "Requires API 26+"
            session == null || outputConfig == null -> "API 26+ ready (no active session)"
            else -> runCatching {
                updateOutput(session, outputConfig)
                "Updated"
            }.getOrElse { "Error: ${it.javaClass.simpleName}" }
        }

        return CameraCaptureSessionOpsReport(
            supportsOfflineProcessing = supportsOffline,
            offlineSwitchStatus = offlineStatus,
            burstRequestsStatus = burstStatus,
            repeatingBurstStatus = repBurstStatus,
            singleRequestStatus = singleStatus,
            singleRepeatingStatus = singleRepStatus,
            finalizeOutputStatus = finalizeStatus,
            updateOutputStatus = updateStatus
        )
    }
}
