package com.example.droidsample.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.StreamConfigurationMap
import android.media.ImageReader
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.nio.ByteBuffer

/**
 * Inspection data for Camera2 hardware capabilities.
 */
data class Camera2CharacteristicsInfo(
    val cameraId: String,
    val hardwareLevel: String,
    val lensFacing: Int, // CameraCharacteristics.LENS_FACING_BACK / FRONT / EXTERNAL
    val sensorOrientation: Int,
    val activeArraySize: Rect?,
    val isoRange: Range<Int>?,
    val exposureTimeRangeNs: Range<Long>?,
    val focusDistanceCalibration: String?,
    val isFlashAvailable: Boolean,
    val supportedAfModes: List<Int>,
    val supportedAeModes: List<Int>,
    val supportedAwbModes: List<Int>,
    val maxZoomRatio: Float,
    val minZoomRatio: Float,
    val supportedJpegSizes: List<Size>,
    val supportedYuvSizes: List<Size>,
    val supportedPreviewSizes: List<Size>,
    val supportedSceneModes: List<Int> = emptyList()
)

/**
 * Current configuration for Camera2 manual controls.
 */
data class Camera2ControlSettings(
    val aeMode: Int = CaptureRequest.CONTROL_AE_MODE_ON,
    val afMode: Int = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
    val awbMode: Int = CaptureRequest.CONTROL_AWB_MODE_AUTO,
    val flashMode: Int = CaptureRequest.FLASH_MODE_OFF,
    val iso: Int? = null, // Manual ISO (requires AE_MODE_OFF)
    val exposureTimeNs: Long? = null, // Manual exposure time (requires AE_MODE_OFF)
    val focusDistanceDiopters: Float? = null, // Manual focus (requires AF_MODE_OFF)
    val exposureCompensation: Int = 0, // EV compensation index
    val zoomRatio: Float = 1.0f,
    val sceneMode: Int = CaptureRequest.CONTROL_SCENE_MODE_DISABLED,
    val colorEffect: Int = CaptureRequest.CONTROL_EFFECT_MODE_OFF,
    val isEisStabilizationEnabled: Boolean = false,
    val isOisStabilizationEnabled: Boolean = false,
    val isPreviewStabilizationEnabled: Boolean = false,
    val edgeMode: Int? = null,
    val distortionCorrectionMode: Int? = null,
    val antibandingMode: Int? = null,
    val isFaceDetectionEnabled: Boolean = true,
    val isRawCaptureEnabled: Boolean = false
)

/**
 * Reactive states for Camera2 session.
 */
sealed class Camera2State {
    data object Idle : Camera2State()
    data class Opening(val cameraId: String) : Camera2State()
    data class Configured(val cameraId: String, val info: Camera2CharacteristicsInfo) : Camera2State()
    data class Previewing(val cameraId: String, val settings: Camera2ControlSettings) : Camera2State()
    data class PhotoCaptured(val jpegBytes: ByteArray) : Camera2State()
    data class Error(val message: String, val errorType: Int = 0) : Camera2State()
}

/**
 * Low-level camera controller utilizing android.hardware.camera2 API with full manual AE/AF/AWB/Zoom.
 */
class Camera2Manager(private val context: Context) {

    private val tag = "Camera2Manager"
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null
    private var imageReaderJpeg: ImageReader? = null
    private var imageReaderRaw: ImageReader? = null
    private var latestRawImage: android.media.Image? = null
    private var latestRawCaptureResult: TotalCaptureResult? = null
    private var previewSurface: Surface? = null
    private var pendingSurface: Surface? = null
    private var pendingCaptureWidth: Int = 1920
    private var pendingCaptureHeight: Int = 1080

    private var activeCameraId: String = ""
    private var activeCharacteristics: CameraCharacteristics? = null

    // Video Recording fields
    private var mediaRecorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var isRecordingVideo = false
    private val _recordingState = MutableStateFlow<VideoRecordingState>(VideoRecordingState.Idle)
    val recordingState: StateFlow<VideoRecordingState> = _recordingState.asStateFlow()
    private var recordingStartTime = 0L
    private var recordingTimerRunnable: Runnable? = null

    // Photo capture to file callbacks
    private var pendingPhotoFile: File? = null
    private var photoSuccessCallback: ((File) -> Unit)? = null
    private var photoErrorCallback: ((Throwable) -> Unit)? = null

    private val _state = MutableStateFlow<Camera2State>(Camera2State.Idle)
    val state: StateFlow<Camera2State> = _state.asStateFlow()

    private val _settings = MutableStateFlow(Camera2ControlSettings())
    val settings: StateFlow<Camera2ControlSettings> = _settings.asStateFlow()

    private val _cameraList = MutableStateFlow<List<String>>(emptyList())
    val cameraList: StateFlow<List<String>> = _cameraList.asStateFlow()

    private val _detectedFaces = MutableStateFlow<List<Camera2DetectedFace>>(emptyList())
    val detectedFaces: StateFlow<List<Camera2DetectedFace>> = _detectedFaces.asStateFlow()

    private val repeatingCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val faces = Camera2FaceDetectionHelper.parseFaces(result)
            if (faces.isNotEmpty() || _detectedFaces.value.isNotEmpty()) {
                _detectedFaces.value = faces
            }
        }
    }

    private val availabilityCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) {
            refreshCameraList()
        }

        override fun onCameraUnavailable(cameraId: String) {
            refreshCameraList()
        }
    }

    init {
        startBackgroundThread()
        cameraManager.registerAvailabilityCallback(availabilityCallback, backgroundHandler)
        refreshCameraList()
    }

    private fun startBackgroundThread() {
        backgroundThread = HandlerThread("Camera2BackgroundThread").apply {
            start()
            backgroundHandler = Handler(looper)
        }
    }

    private fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        try {
            backgroundThread?.join()
            backgroundThread = null
            backgroundHandler = null
        } catch (e: InterruptedException) {
            Log.e(tag, "Failed to stop background thread", e)
        }
    }

    fun refreshCameraList() {
        try {
            _cameraList.value = cameraManager.cameraIdList.toList()
        } catch (e: CameraAccessException) {
            Log.e(tag, "Failed to query camera list", e)
        }
    }

    /**
     * Inspects camera characteristics for a specific camera ID.
     */
    fun getCameraCharacteristicsInfo(cameraId: String): Camera2CharacteristicsInfo? {
        return try {
            val chars = cameraManager.getCameraCharacteristics(cameraId)
            val levelInt = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            val hardwareLevelStr = when (levelInt) {
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                else -> "UNKNOWN ($levelInt)"
            }

            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList() ?: emptyList()
            val yuvSizes = map?.getOutputSizes(ImageFormat.YUV_420_888)?.toList() ?: emptyList()
            val previewSizes = map?.getOutputSizes(SurfaceTexture::class.java)?.toList() ?: emptyList()

            val minZoom: Float
            val maxZoom: Float
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val zoomRange = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                minZoom = zoomRange?.lower ?: 1.0f
                maxZoom = zoomRange?.upper ?: 1.0f
            } else {
                val maxCrop = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1.0f
                minZoom = 1.0f
                maxZoom = maxCrop
            }

            val calibrationInt = chars.get(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION)
            val calibStr = when (calibrationInt) {
                CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED -> "UNCALIBRATED"
                CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_APPROXIMATE -> "APPROXIMATE"
                CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED -> "CALIBRATED"
                else -> "NONE"
            }

            Camera2CharacteristicsInfo(
                cameraId = cameraId,
                hardwareLevel = hardwareLevelStr,
                lensFacing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK,
                sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0,
                activeArraySize = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE),
                isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
                exposureTimeRangeNs = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
                focusDistanceCalibration = calibStr,
                isFlashAvailable = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false,
                supportedAfModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.toList() ?: emptyList(),
                supportedAeModes = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)?.toList() ?: emptyList(),
                supportedAwbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.toList() ?: emptyList(),
                maxZoomRatio = maxZoom,
                minZoomRatio = minZoom,
                supportedJpegSizes = jpegSizes,
                supportedYuvSizes = yuvSizes,
                supportedPreviewSizes = previewSizes,
                supportedSceneModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES)?.toList() ?: emptyList()
            )
        } catch (e: Exception) {
            Log.e(tag, "Error reading characteristics for camera $cameraId", e)
            null
        }
    }

    /**
     * Obtains the display rotation from the WindowManager.
     */
    fun getDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                context.display.rotation
            } catch (e: Exception) {
                Surface.ROTATION_0
            }
        } else {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
    }

    /**
     * Queries the optimal preview size for a given camera ID matching target aspect ratio.
     */
    fun getOptimalPreviewSize(cameraId: String, targetRatio: Float = 16f / 9f): Size? {
        val chars = try {
            cameraManager.getCameraCharacteristics(cameraId)
        } catch (e: Exception) {
            return null
        }
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(SurfaceTexture::class.java) ?: return null
        return sizes.minByOrNull {
            val ratio = it.width.toFloat() / it.height.toFloat()
            kotlin.math.abs(ratio - targetRatio)
        } ?: sizes.firstOrNull()
    }

    /**
     * Opens camera device asynchronously with CameraDevice.StateCallback.
     */
    @SuppressLint("MissingPermission")
    fun openCamera(cameraId: String) {
        val handler = backgroundHandler ?: return
        handler.post {
            val savedSurface = previewSurface ?: pendingSurface
            closeCameraInternal()
            pendingSurface = savedSurface
            activeCameraId = cameraId
            _state.value = Camera2State.Opening(cameraId)

            try {
                activeCharacteristics = cameraManager.getCameraCharacteristics(cameraId)
                val info = getCameraCharacteristicsInfo(cameraId)

                cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        if (info != null) {
                            _state.value = Camera2State.Configured(cameraId, info)
                        }
                        // Automatically start preview if a surface was already provided
                        val surface = pendingSurface
                        if (surface != null && surface.isValid) {
                            startPreviewInternal(camera, surface, pendingCaptureWidth, pendingCaptureHeight)
                        }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        cameraDevice = null
                        _state.value = Camera2State.Idle
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        cameraDevice = null
                        _state.value = Camera2State.Error("Camera open failed with code $error", error)
                    }
                }, handler)
            } catch (e: Exception) {
                Log.e(tag, "Failed to open camera2 device: $cameraId", e)
                _state.value = Camera2State.Error("Exception opening camera: ${e.message}")
            }
        }
    }

    /**
     * Starts preview session with the given Surface (e.g. from TextureView / SurfaceView).
     */
    fun startPreview(surface: Surface, captureWidth: Int = 1920, captureHeight: Int = 1080) {
        pendingSurface = surface
        pendingCaptureWidth = captureWidth
        pendingCaptureHeight = captureHeight
        previewSurface = surface

        val handler = backgroundHandler ?: return
        handler.post {
            val device = cameraDevice ?: return@post // Will auto-start in onOpened once camera opens
            startPreviewInternal(device, surface, captureWidth, captureHeight)
        }
    }

    private fun startPreviewInternal(device: CameraDevice, surface: Surface, captureWidth: Int, captureHeight: Int) {
        val handler = backgroundHandler ?: return
        previewSurface = surface

        // Setup ImageReader for still JPEG capture using supported size
        imageReaderJpeg?.close()
        val map = activeCharacteristics?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG) ?: emptyArray()
        val chosenJpeg = jpegSizes.find { it.width == captureWidth && it.height == captureHeight }
            ?: jpegSizes.maxByOrNull { it.width * it.height }
            ?: Size(captureWidth, captureHeight)

        val reader = ImageReader.newInstance(chosenJpeg.width, chosenJpeg.height, ImageFormat.JPEG, 2)
        reader.setOnImageAvailableListener({ ir ->
            val image = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
            val buffer: ByteBuffer = image.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            image.close()

            val file = pendingPhotoFile
            if (file != null) {
                try {
                    file.outputStream().use { it.write(bytes) }
                    photoSuccessCallback?.invoke(file)
                } catch (e: Exception) {
                    photoErrorCallback?.invoke(e)
                } finally {
                    pendingPhotoFile = null
                    photoSuccessCallback = null
                    photoErrorCallback = null
                }
            }
            _state.value = Camera2State.PhotoCaptured(bytes)
        }, handler)
        imageReaderJpeg = reader

        imageReaderRaw?.close()
        imageReaderRaw = activeCharacteristics?.let { chars ->
            if (Camera2DngHelper.isRawSupported(chars)) {
                Camera2DngHelper.createRawImageReader(chars)?.apply {
                    setOnImageAvailableListener({ rawReader ->
                        val rawImg = rawReader.acquireLatestImage() ?: return@setOnImageAvailableListener
                        latestRawImage?.close()
                        latestRawImage = rawImg
                        val capRes = latestRawCaptureResult
                        if (capRes != null && _settings.value.isRawCaptureEnabled) {
                            val dngFile = File(context.cacheDir, "RAW_${System.currentTimeMillis()}.dng")
                            Camera2DngHelper.saveRawDng(
                                characteristics = chars,
                                captureResult = capRes,
                                rawImage = rawImg,
                                outputFile = dngFile,
                                orientation = getJpegOrientation()
                            )
                            latestRawImage = null
                            latestRawCaptureResult = null
                        }
                    }, handler)
                }
            } else {
                null
            }
        }

        try {
            val targets = buildList {
                add(surface)
                add(reader.surface)
                imageReaderRaw?.surface?.let { add(it) }
            }
            @Suppress("DEPRECATION")
            device.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    try {
                        val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(surface)
                        }
                        previewRequestBuilder = builder
                        applyControlSettings(builder, _settings.value)

                        session.setRepeatingRequest(builder.build(), repeatingCaptureCallback, handler)
                        _state.value = Camera2State.Previewing(activeCameraId, _settings.value)
                    } catch (e: Exception) {
                        Log.e(tag, "Failed to start repeating preview request", e)
                        _state.value = Camera2State.Error("Preview request failed: ${e.message}")
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    _state.value = Camera2State.Error("CaptureSession configuration failed")
                }
            }, handler)
        } catch (e: Exception) {
            Log.e(tag, "createCaptureSession failed", e)
            _state.value = Camera2State.Error("Session creation error: ${e.message}")
        }
    }

    /**
     * Updates one or more manual/auto controls and updates repeating request.
     */
    fun updateControls(update: (Camera2ControlSettings) -> Camera2ControlSettings) {
        val newSettings = update(_settings.value)
        _settings.value = newSettings

        val handler = backgroundHandler ?: return
        handler.post {
            val session = captureSession ?: return@post
            val builder = previewRequestBuilder ?: return@post

            applyControlSettings(builder, newSettings)
            try {
                session.setRepeatingRequest(builder.build(), repeatingCaptureCallback, handler)
                _state.value = Camera2State.Previewing(activeCameraId, newSettings)
            } catch (e: Exception) {
                Log.e(tag, "Failed to apply updated controls", e)
            }
        }
    }

    private fun applyControlSettings(builder: CaptureRequest.Builder, settings: Camera2ControlSettings) {
        val chars = activeCharacteristics

        // Scene mode
        if (settings.sceneMode != CaptureRequest.CONTROL_SCENE_MODE_DISABLED) {
            builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE)
            builder.set(CaptureRequest.CONTROL_SCENE_MODE, settings.sceneMode)
        } else {
            builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
        }

        // 1. AE Mode & Manual Exposure
        builder.set(CaptureRequest.CONTROL_AE_MODE, settings.aeMode)
        if (settings.aeMode == CaptureRequest.CONTROL_AE_MODE_OFF) {
            settings.iso?.let { iso ->
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso)
            }
            settings.exposureTimeNs?.let { exposureNs ->
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureNs)
            }
        } else {
            // Exposure compensation when AE is active
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, settings.exposureCompensation)
        }

        // 2. AF Mode & Manual Focus
        builder.set(CaptureRequest.CONTROL_AF_MODE, settings.afMode)
        if (settings.afMode == CaptureRequest.CONTROL_AF_MODE_OFF) {
            settings.focusDistanceDiopters?.let { diopters ->
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, diopters)
            }
        }

        // 3. AWB Mode
        builder.set(CaptureRequest.CONTROL_AWB_MODE, settings.awbMode)

        // 4. Flash / Torch Mode
        builder.set(CaptureRequest.FLASH_MODE, settings.flashMode)

        // 5. Zoom Ratio
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, settings.zoomRatio)
        } else {
            // Crop region fallback
            chars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)?.let { activeArray ->
                val zoom = settings.zoomRatio.coerceAtLeast(1.0f)
                val cropWidth = (activeArray.width() / zoom).toInt()
                val cropHeight = (activeArray.height() / zoom).toInt()
                val left = (activeArray.width() - cropWidth) / 2
                val top = (activeArray.height() - cropHeight) / 2
                val cropRect = Rect(left, top, left + cropWidth, top + cropHeight)
                builder.set(CaptureRequest.SCALER_CROP_REGION, cropRect)
            }
        }

        // 6. Color Effects (ISP)
        if (chars != null && Camera2IspModesHelper.isColorEffectSupported(chars, settings.colorEffect)) {
            Camera2IspModesHelper.setColorEffect(builder, settings.colorEffect)
        }

        // 7. Video & Optical Image Stabilization
        if (chars != null) {
            if (Camera2IspModesHelper.isVideoStabilizationSupported(chars)) {
                Camera2IspModesHelper.setVideoStabilization(builder, settings.isEisStabilizationEnabled)
            }
            if (Camera2IspModesHelper.isOisSupported(chars)) {
                Camera2IspModesHelper.setOpticalStabilization(builder, settings.isOisStabilizationEnabled)
            }
            if (Camera2IspModesHelper.isPreviewStabilizationSupported(chars)) {
                Camera2IspModesHelper.setPreviewStabilization(builder, settings.isPreviewStabilizationEnabled)
            }
            settings.edgeMode?.let { mode ->
                Camera2IspModesHelper.setEdgeMode(builder, mode)
            }
            settings.distortionCorrectionMode?.let { mode ->
                Camera2IspModesHelper.setDistortionCorrectionMode(builder, mode)
            }
            settings.antibandingMode?.let { mode ->
                Camera2IspModesHelper.setAntibandingMode(builder, mode)
            }
        }

        // 8. Face Detection
        if (settings.isFaceDetectionEnabled && chars != null && Camera2FaceDetectionHelper.isFaceDetectionSupported(chars)) {
            Camera2FaceDetectionHelper.enableFaceDetection(builder, chars)
        }
    }

    /**
     * Starts video recording using standard MediaRecorder connected to Camera2.
     */
    fun startVideoRecording(
        outputFile: File,
        recordAudio: Boolean = true,
        onStarted: () -> Unit = {},
        onFinalized: (Uri) -> Unit = {},
        onError: (Throwable) -> Unit = {}
    ) {
        val handler = backgroundHandler ?: run {
            onError(IllegalStateException("Background handler not available"))
            return
        }
        handler.post {
            val device = cameraDevice ?: run {
                onError(IllegalStateException("Camera device is not open"))
                return@post
            }
            val surface = previewSurface ?: run {
                onError(IllegalStateException("Preview surface not initialized"))
                return@post
            }

            try {
                captureSession?.abortCaptures()
                captureSession?.close()
                captureSession = null

                val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }

                if (recordAudio) {
                    try {
                        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                    } catch (e: Exception) {
                        Log.w(tag, "Audio source MIC not accessible, continuing silent", e)
                    }
                }
                recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setOutputFile(outputFile.absolutePath)
                recorder.setVideoEncodingBitRate(10_000_000)
                recorder.setVideoFrameRate(30)

                val videoSize = getOptimalVideoSize(activeCameraId) ?: Size(1920, 1080)
                recorder.setVideoSize(videoSize.width, videoSize.height)
                recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                if (recordAudio) {
                    try {
                        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                        recorder.setAudioEncodingBitRate(128_000)
                        recorder.setAudioSamplingRate(44100)
                    } catch (e: Exception) {
                        Log.w(tag, "Audio encoder setup failed", e)
                    }
                }
                recorder.setOrientationHint(getJpegOrientation())
                recorder.prepare()

                val recordSurface = recorder.surface
                val targets = listOf(surface, recordSurface)

                @Suppress("DEPRECATION")
                device.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        try {
                            val recordBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                addTarget(surface)
                                addTarget(recordSurface)
                            }
                            previewRequestBuilder = recordBuilder
                            applyControlSettings(recordBuilder, _settings.value)
                            session.setRepeatingRequest(recordBuilder.build(), null, handler)

                            recorder.start()
                            mediaRecorder = recorder
                            recordingFile = outputFile
                            isRecordingVideo = true
                            recordingStartTime = System.currentTimeMillis()

                            _recordingState.value = VideoRecordingState.Recording(0L, 0L)
                            startRecordingTimer()
                            onStarted()
                        } catch (e: Exception) {
                            Log.e(tag, "Failed to start repeating record request or recorder", e)
                            _recordingState.value = VideoRecordingState.Error(e.message ?: "Failed to record", e)
                            onError(e)
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        _recordingState.value = VideoRecordingState.Error("Video session configuration failed")
                        onError(IllegalStateException("Video session configuration failed"))
                    }
                }, handler)
            } catch (e: Exception) {
                Log.e(tag, "startVideoRecording initialization failed", e)
                _recordingState.value = VideoRecordingState.Error(e.message ?: "Record preparation failed", e)
                onError(e)
            }
        }
    }

    /**
     * Stops video recording and restarts normal camera preview.
     */
    fun stopVideoRecording(onFinalized: ((Uri) -> Unit)? = null) {
        val handler = backgroundHandler ?: return
        handler.post {
            if (!isRecordingVideo) return@post
            stopRecordingTimer()
            val file = recordingFile
            try {
                mediaRecorder?.stop()
                mediaRecorder?.reset()
                mediaRecorder?.release()
                mediaRecorder = null
                isRecordingVideo = false

                if (file != null && file.exists()) {
                    val uri = Uri.fromFile(file)
                    _recordingState.value = VideoRecordingState.Finalized(uri)
                    onFinalized?.invoke(uri)
                } else {
                    _recordingState.value = VideoRecordingState.Idle
                }
            } catch (e: Exception) {
                Log.e(tag, "Error during mediaRecorder stop", e)
                _recordingState.value = VideoRecordingState.Error(e.message ?: "Error stopping video", e)
            } finally {
                recordingFile = null
                val dev = cameraDevice
                val surf = previewSurface
                if (dev != null && surf != null && surf.isValid) {
                    startPreviewInternal(dev, surf, pendingCaptureWidth, pendingCaptureHeight)
                }
            }
        }
    }

    /**
     * Pauses ongoing video recording.
     */
    fun pauseVideoRecording() {
        val handler = backgroundHandler ?: return
        handler.post {
            if (!isRecordingVideo) return@post
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    mediaRecorder?.pause()
                    val duration = System.currentTimeMillis() - recordingStartTime
                    _recordingState.value = VideoRecordingState.Paused(duration)
                } catch (e: Exception) {
                    Log.e(tag, "Failed to pause video recording", e)
                }
            }
        }
    }

    /**
     * Resumes paused video recording.
     */
    fun resumeVideoRecording() {
        val handler = backgroundHandler ?: return
        handler.post {
            if (!isRecordingVideo) return@post
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    mediaRecorder?.resume()
                    val duration = System.currentTimeMillis() - recordingStartTime
                    val bytes = recordingFile?.length() ?: 0L
                    _recordingState.value = VideoRecordingState.Recording(duration, bytes)
                } catch (e: Exception) {
                    Log.e(tag, "Failed to resume video recording", e)
                }
            }
        }
    }

    private fun startRecordingTimer() {
        stopRecordingTimer()
        recordingTimerRunnable = object : Runnable {
            override fun run() {
                if (isRecordingVideo) {
                    val duration = System.currentTimeMillis() - recordingStartTime
                    val bytes = recordingFile?.length() ?: 0L
                    _recordingState.value = VideoRecordingState.Recording(duration, bytes)
                    backgroundHandler?.postDelayed(this, 500)
                }
            }
        }.also {
            backgroundHandler?.postDelayed(it, 500)
        }
    }

    private fun stopRecordingTimer() {
        recordingTimerRunnable?.let { backgroundHandler?.removeCallbacks(it) }
        recordingTimerRunnable = null
    }

    /**
     * Captures a single still photo directly saving to target File.
     */
    fun capturePhotoToFile(
        outputFile: File,
        onSuccess: (File) -> Unit = {},
        onError: (Throwable) -> Unit = {}
    ) {
        pendingPhotoFile = outputFile
        photoSuccessCallback = onSuccess
        photoErrorCallback = onError
        takePicture()
    }

    /**
     * Triggers Auto-Focus and Auto-Exposure at a specific normalized (0..1) view coordinate.
     */
    fun tapToFocus(normalizedX: Float, normalizedY: Float) {
        val handler = backgroundHandler ?: return
        handler.post {
            val session = captureSession ?: return@post
            val chars = activeCharacteristics ?: return@post
            val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return@post

            val clampedX = normalizedX.coerceIn(0f, 1f)
            val clampedY = normalizedY.coerceIn(0f, 1f)

            val centerX = (clampedX * activeArray.width()).toInt() + activeArray.left
            val centerY = (clampedY * activeArray.height()).toInt() + activeArray.top
            val halfSize = (activeArray.width() * 0.05f).toInt().coerceAtLeast(50)

            val focusRect = Rect(
                (centerX - halfSize).coerceIn(activeArray.left, activeArray.right),
                (centerY - halfSize).coerceIn(activeArray.top, activeArray.bottom),
                (centerX + halfSize).coerceIn(activeArray.left, activeArray.right),
                (centerY + halfSize).coerceIn(activeArray.top, activeArray.bottom)
            )

            val meteringRectangle = MeteringRectangle(
                focusRect,
                MeteringRectangle.METERING_WEIGHT_MAX
            )

            val builder = previewRequestBuilder ?: return@post
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(meteringRectangle))
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(meteringRectangle))
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)

            try {
                session.capture(builder.build(), null, handler)
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
                session.setRepeatingRequest(builder.build(), null, handler)
            } catch (e: Exception) {
                Log.e(tag, "tapToFocus failed", e)
            }
        }
    }

    /**
     * Updates digital or optical zoom ratio.
     */
    fun setZoomRatio(zoom: Float) {
        val chars = activeCharacteristics
        val minZoom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars?.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.lower ?: 1.0f
        } else 1.0f
        val maxZoom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars?.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.upper ?: 8.0f
        } else {
            chars?.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 8.0f
        }
        val clamped = zoom.coerceIn(minZoom, maxZoom)
        updateControls { it.copy(zoomRatio = clamped) }
    }

    /**
     * Cycles flash mode through OFF -> SINGLE -> TORCH -> OFF.
     */
    fun cycleFlashMode() {
        val nextFlash = when (_settings.value.flashMode) {
            CaptureRequest.FLASH_MODE_OFF -> CaptureRequest.FLASH_MODE_SINGLE
            CaptureRequest.FLASH_MODE_SINGLE -> CaptureRequest.FLASH_MODE_TORCH
            CaptureRequest.FLASH_MODE_TORCH -> CaptureRequest.FLASH_MODE_OFF
            else -> CaptureRequest.FLASH_MODE_OFF
        }
        updateControls { it.copy(flashMode = nextFlash) }
    }

    fun setFlashMode(flashMode: Int) {
        updateControls { it.copy(flashMode = flashMode) }
    }

    fun setAwbMode(awbMode: Int) {
        updateControls { it.copy(awbMode = awbMode) }
    }

    fun setSceneMode(sceneMode: Int) {
        updateControls { it.copy(sceneMode = sceneMode) }
    }

    fun setColorEffect(effect: Int) {
        updateControls { it.copy(colorEffect = effect) }
    }

    fun setStabilization(eis: Boolean, ois: Boolean = false) {
        updateControls { it.copy(isEisStabilizationEnabled = eis, isOisStabilizationEnabled = ois) }
    }

    fun setFaceDetectionEnabled(enabled: Boolean) {
        updateControls { it.copy(isFaceDetectionEnabled = enabled) }
    }

    fun setRawCaptureEnabled(enabled: Boolean) {
        updateControls { it.copy(isRawCaptureEnabled = enabled) }
    }

    fun getCameraManager(): CameraManager = cameraManager

    fun getActiveCharacteristics(): CameraCharacteristics? = activeCharacteristics

    fun getOptimalVideoSize(cameraId: String): Size? {
        val chars = try {
            cameraManager.getCameraCharacteristics(cameraId)
        } catch (e: Exception) {
            return null
        }
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(MediaRecorder::class.java) ?: return null
        return sizes.firstOrNull { it.width == 1920 && it.height == 1080 }
            ?: sizes.firstOrNull { it.width == 1280 && it.height == 720 }
            ?: sizes.firstOrNull()
    }

    fun toggleCameraFacing() {
        val currentFacing = activeCharacteristics?.get(CameraCharacteristics.LENS_FACING)
            ?: CameraCharacteristics.LENS_FACING_BACK
        val targetFacing = if (currentFacing == CameraCharacteristics.LENS_FACING_BACK) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        for (id in _cameraList.value) {
            try {
                val chars = cameraManager.getCameraCharacteristics(id)
                if (chars.get(CameraCharacteristics.LENS_FACING) == targetFacing) {
                    openCamera(id)
                    return
                }
            } catch (_: Exception) {}
        }
    }

    /**
     * Captures a single still photo with current settings.
     */
    fun takePicture() {
        val handler = backgroundHandler ?: return
        handler.post {
            val device = cameraDevice ?: return@post
            val session = captureSession ?: return@post
            val reader = imageReaderJpeg ?: return@post

            try {
                val stillBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(reader.surface)
                    if (_settings.value.isRawCaptureEnabled) {
                        imageReaderRaw?.surface?.let { addTarget(it) }
                    }
                }
                applyControlSettings(stillBuilder, _settings.value)
                stillBuilder.set(CaptureRequest.JPEG_ORIENTATION, getJpegOrientation())

                session.capture(
                    stillBuilder.build(),
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            latestRawCaptureResult = result
                            val rawImg = latestRawImage
                            val chars = activeCharacteristics
                            if (rawImg != null && chars != null && _settings.value.isRawCaptureEnabled) {
                                val dngFile = File(context.cacheDir, "RAW_${System.currentTimeMillis()}.dng")
                                Camera2DngHelper.saveRawDng(
                                    characteristics = chars,
                                    captureResult = result,
                                    rawImage = rawImg,
                                    outputFile = dngFile,
                                    orientation = getJpegOrientation()
                                )
                                latestRawImage = null
                                latestRawCaptureResult = null
                            }
                        }
                    },
                    handler
                )
            } catch (e: Exception) {
                Log.e(tag, "Failed to capture still image", e)
            }
        }
    }

    private fun getJpegOrientation(): Int {
        val sensorOrientation = activeCharacteristics?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        val facing = activeCharacteristics?.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
        val displayRotation = getDisplayRotation()
        val degrees = when (displayRotation) {
            Surface.ROTATION_0 -> 0
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
            (sensorOrientation + degrees) % 360
        } else {
            (sensorOrientation - degrees + 360) % 360
        }
    }

    /**
     * Closes the active session and device.
     */
    fun closeCamera() {
        val handler = backgroundHandler ?: return
        handler.post {
            pendingSurface = null
            closeCameraInternal()
            _state.value = Camera2State.Idle
        }
    }

    private fun closeCameraInternal() {
        stopRecordingTimer()
        if (isRecordingVideo) {
            try {
                mediaRecorder?.stop()
            } catch (_: Exception) {}
            isRecordingVideo = false
        }
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {}
        mediaRecorder = null
        recordingFile = null

        try {
            captureSession?.abortCaptures()
            captureSession?.close()
            captureSession = null
        } catch (e: Exception) {
            Log.e(tag, "Error closing capture session", e)
        }

        try {
            cameraDevice?.close()
            cameraDevice = null
        } catch (e: Exception) {
            Log.e(tag, "Error closing camera device", e)
        }

        imageReaderJpeg?.close()
        imageReaderJpeg = null
        latestRawImage?.close()
        latestRawImage = null
        latestRawCaptureResult = null
        imageReaderRaw?.close()
        imageReaderRaw = null
        previewSurface = null
        previewRequestBuilder = null
    }

    fun destroy() {
        try {
            cameraManager.unregisterAvailabilityCallback(availabilityCallback)
        } catch (e: Exception) {
            Log.e(tag, "Error unregistering availability callback", e)
        }
        closeCamera()
        stopBackgroundThread()
    }
}
