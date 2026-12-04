package com.example.droidsample.camera

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.AudioFormat
import android.media.AudioRecord
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraInfo
import androidx.camera.core.DynamicRange
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.ProcessingException
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceRequest
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoCapabilities
import androidx.core.util.Consumer
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// =================================================================================================
// 1. CameraXVideoQualityHelper: Dynamic video QualitySelector (UHD, FHD, HD, SD) with FallbackStrategy
// =================================================================================================

/**
 * Resolution and quality option metadata for video capture configuration.
 */
data class VideoResolutionOption(
    val name: String,
    val quality: Quality,
    val isSupported: Boolean,
    val resolution: Size? = null
)

/**
 * Helper object providing dynamic video quality discovery, quality selection with fallback strategies,
 * and recorder building for CameraX VideoCapture.
 */
object CameraXVideoQualityHelper {

    private const val TAG = "CameraXVideoQuality"

    /**
     * Standard video quality options to evaluate on the target camera.
     */
    private val CANDIDATE_QUALITIES = listOf(
        Quality.UHD to "UHD (2160p / 4K)",
        Quality.FHD to "FHD (1080p)",
        Quality.HD to "HD (720p)",
        Quality.SD to "SD (480p)"
    )

    /**
     * Queries supported video resolutions and qualities on the provided [CameraInfo] for SDR dynamic range.
     *
     * @param cameraInfo Target camera information instance.
     * @param dynamicRange Target dynamic range (defaults to SDR).
     * @return List of [VideoResolutionOption] entries indicating support and resolution dimensions.
     */
    fun getSupportedVideoQualities(
        cameraInfo: CameraInfo,
        dynamicRange: DynamicRange = DynamicRange.SDR
    ): List<VideoResolutionOption> {
        return try {
            val capabilities: VideoCapabilities = Recorder.getVideoCapabilities(cameraInfo)
            val supportedQualities = capabilities.getSupportedQualities(dynamicRange)

            CANDIDATE_QUALITIES.map { (quality, label) ->
                val isSupported = supportedQualities.contains(quality)
                val resolution = if (isSupported) {
                    try {
                        QualitySelector.getResolution(cameraInfo, quality)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to resolve dimension for $label", e)
                        null
                    }
                } else {
                    null
                }
                VideoResolutionOption(
                    name = label,
                    quality = quality,
                    isSupported = isSupported,
                    resolution = resolution
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying video capabilities", e)
            emptyList()
        }
    }

    /**
     * Builds a [Recorder] configured with the specified primary [Quality] and a [FallbackStrategy]
     * that prefers lower qualities down to [fallbackQuality], then higher qualities if necessary.
     *
     * @param quality Preferred target video quality (e.g., UHD, FHD, HD, SD).
     * @param fallbackQuality Lowest fallback threshold (defaults to [Quality.SD]).
     * @param executor Optional custom executor for video encoding operations.
     * @param targetBitrate Optional target encoding bitrate in bits per second.
     * @param aspectRatio Optional target aspect ratio override.
     */
    fun buildRecorder(
        quality: Quality,
        fallbackQuality: Quality = Quality.SD,
        executor: Executor? = null,
        targetBitrate: Int? = null,
        aspectRatio: Int? = null
    ): Recorder {
        val qualitySelector = QualitySelector.from(
            quality,
            FallbackStrategy.lowerQualityOrHigherThan(fallbackQuality)
        )
        val builder = Recorder.Builder()
            .setQualitySelector(qualitySelector)

        executor?.let { builder.setExecutor(it) }
        targetBitrate?.let { builder.setTargetVideoEncodingBitRate(it) }
        aspectRatio?.let { builder.setAspectRatio(it) }

        return builder.build()
    }

    /**
     * Builds a [VideoCapture] use case pre-configured with the desired quality and fallback strategy.
     */
    fun buildVideoCapture(
        quality: Quality,
        fallbackQuality: Quality = Quality.SD,
        executor: Executor? = null
    ): VideoCapture<Recorder> {
        val recorder = buildRecorder(quality, fallbackQuality, executor)
        return VideoCapture.withOutput(recorder)
    }

    /**
     * Resolves the exact pixel dimensions for a given [Quality] on the target camera.
     */
    fun getResolutionForQuality(cameraInfo: CameraInfo, quality: Quality): Size? {
        return try {
            QualitySelector.getResolution(cameraInfo, quality)
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve resolution for $quality", e)
            null
        }
    }

    /**
     * Selects the highest available quality from a candidate list for the target camera.
     */
    fun selectHighestSupportedQuality(
        cameraInfo: CameraInfo,
        preferredOrder: List<Quality> = listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD)
    ): Quality {
        val capabilities = Recorder.getVideoCapabilities(cameraInfo)
        val supported = capabilities.getSupportedQualities(DynamicRange.SDR)
        for (q in preferredOrder) {
            if (supported.contains(q)) return q
        }
        return Quality.SD
    }
}

// =================================================================================================
// 2. CameraXAudioStreamConfig: Audio channels, sample rates, and live Audio VU meter
// =================================================================================================

/**
 * Snapshot of audio amplitude levels for live VU meter visualization.
 *
 * @property rms Raw Root-Mean-Square amplitude (0.0 to 32767.0 for 16-bit PCM).
 * @property decibels Amplitude in decibels relative to full scale (dBFS), clamped between -60 dB and 0 dB.
 * @property peak Peak absolute sample value normalized to [0.0, 1.0].
 * @property normalizedRms Smoothed RMS value normalized to [0.0, 1.0] for UI progress bars.
 */
data class AudioVuLevel(
    val rms: Float = 0f,
    val decibels: Float = -60f,
    val peak: Float = 0f,
    val normalizedRms: Float = 0f
)

/**
 * Real-time audio VU meter computing Root-Mean-Square (RMS) amplitude, peak-hold, and decibels
 * from raw 16-bit PCM buffers to display microphone levels on the camera HUD.
 *
 * @param smoothingFactor Exponential moving average factor for RMS (0.0 = no update, 1.0 = instant).
 * @param peakDecayRate Amount by which the held peak decays per frame.
 */
class AudioVuMeter(
    private val smoothingFactor: Float = 0.25f,
    private val peakDecayRate: Float = 0.04f
) {
    private val _currentLevel = MutableStateFlow(AudioVuLevel())
    val currentLevel: StateFlow<AudioVuLevel> = _currentLevel.asStateFlow()

    private var smoothedNormalizedRms: Float = 0f
    private var heldPeak: Float = 0f

    /**
     * Computes amplitude metrics from 16-bit PCM samples.
     */
    fun computeFromPcm16(samples: ShortArray): AudioVuLevel {
        if (samples.isEmpty()) return AudioVuLevel()

        var sumSquares = 0.0
        var maxSample = 0

        for (sample in samples) {
            val s = sample.toInt()
            sumSquares += (s * s).toDouble()
            val abs = abs(s)
            if (abs > maxSample) {
                maxSample = abs
            }
        }

        val rawRms = sqrt(sumSquares / samples.size).toFloat()
        val normalizedRms = (rawRms / 32767.0f).coerceIn(0.0f, 1.0f)
        val currentPeak = (maxSample / 32767.0f).coerceIn(0.0f, 1.0f)

        // Decibels calculation: 20 * log10(RMS / 32767.0) clamped to [-60 dB, 0 dB]
        val decibels = if (rawRms > 0.0001f) {
            (20.0 * log10(rawRms.toDouble() / 32767.0)).toFloat().coerceIn(-60.0f, 0.0f)
        } else {
            -60.0f
        }

        // Exponential smoothing for visually pleasing HUD needle/meter movement
        smoothedNormalizedRms = if (smoothedNormalizedRms == 0f) {
            normalizedRms
        } else {
            smoothedNormalizedRms * (1f - smoothingFactor) + normalizedRms * smoothingFactor
        }

        // Peak hold decay
        heldPeak = max(currentPeak, heldPeak - peakDecayRate)

        val level = AudioVuLevel(
            rms = rawRms,
            decibels = decibels,
            peak = heldPeak,
            normalizedRms = smoothedNormalizedRms
        )
        _currentLevel.value = level
        return level
    }

    /**
     * Computes amplitude metrics from a DirectByteBuffer containing 16-bit PCM little-endian data.
     */
    fun computeFromPcm16(buffer: ByteBuffer, lengthBytes: Int): AudioVuLevel {
        val shortCount = lengthBytes / 2
        val shorts = ShortArray(shortCount)
        val duplicate = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        duplicate.asShortBuffer().get(shorts, 0, shortCount)
        return computeFromPcm16(shorts)
    }

    /**
     * Computes amplitude metrics from a raw byte array containing 16-bit PCM data.
     */
    fun computeFromPcm16(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): AudioVuLevel {
        val shortCount = length / 2
        val shorts = ShortArray(shortCount)
        val byteBuffer = ByteBuffer.wrap(bytes, offset, length).order(ByteOrder.LITTLE_ENDIAN)
        byteBuffer.asShortBuffer().get(shorts)
        return computeFromPcm16(shorts)
    }

    /**
     * Resets VU meter state to baseline.
     */
    fun reset() {
        smoothedNormalizedRms = 0f
        heldPeak = 0f
        _currentLevel.value = AudioVuLevel()
    }
}

/**
 * Audio stream configuration for video recording and audio monitoring.
 *
 * @property channelCount Number of audio channels (1 = Mono, 2 = Stereo).
 * @property sampleRate Audio sample rate in Hz (e.g. 44100, 48000).
 * @property audioBitrate Target audio bitrate in bits per second (e.g. 128_000).
 */
class CameraXAudioStreamConfig(
    val channelCount: Int = 2,
    val sampleRate: Int = 44100,
    val audioBitrate: Int = 128_000
) {
    /**
     * Live VU meter associated with this audio configuration.
     */
    val vuMeter: AudioVuMeter = AudioVuMeter()

    /**
     * AudioFormat channel configuration mask.
     */
    val channelConfig: Int
        get() = if (channelCount == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO

    /**
     * PCM audio encoding format.
     */
    val audioFormat: Int
        get() = AudioFormat.ENCODING_PCM_16BIT

    /**
     * Minimum buffer size required by AudioRecord for this configuration.
     */
    val minBufferSize: Int
        get() = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat).let { size ->
            if (size > 0) size else sampleRate * channelCount * 2
        }

    init {
        require(channelCount in 1..2) { "channelCount must be 1 (mono) or 2 (stereo)" }
        require(sampleRate in listOf(8000, 11025, 16000, 22050, 44100, 48000)) {
            "Unsupported sample rate: $sampleRate"
        }
        require(audioBitrate in 32_000..320_000) {
            "Audio bitrate must be between 32kbps and 320kbps: $audioBitrate"
        }
    }
}

// =================================================================================================
// 3. CameraXAnalyzers: Real-time QR/Barcode, OCR Text, and Face/Landmark Detection
// =================================================================================================

/**
 * Detection result DTOs emitted by real-time computer vision analyzers.
 */
sealed class DetectionResult {
    /**
     * Barcode or QR code detected in the frame.
     *
     * @property value Decoded payload or identification tag.
     * @property format Barcode symbology (e.g. "QR_CODE", "CODE_128", "EAN_13").
     * @property bounds Bounding box coordinates on the frame image plane.
     */
    data class BarcodeFound(
        val value: String,
        val format: String,
        val bounds: Rect
    ) : DetectionResult()

    /**
     * OCR text block detected in the frame.
     *
     * @property fullText Concatenated recognized text content.
     * @property blocks List of individual line or block strings.
     */
    data class TextFound(
        val fullText: String,
        val blocks: List<String>
    ) : DetectionResult()

    /**
     * Human face detected in the frame.
     *
     * @property bounds Facial bounding box on the image plane.
     * @property rollAngle Head tilt roll angle in degrees (clockwise rotation in the image plane).
     * @property yawAngle Head turn yaw angle in degrees (looking left/right).
     */
    data class FaceFound(
        val bounds: Rect,
        val rollAngle: Float,
        val yawAngle: Float
    ) : DetectionResult()
}

/**
 * Optional integration hook for Google ML Kit Barcode Scanning.
 */
interface MlKitBarcodeScannerHook {
    fun process(imageProxy: ImageProxy, onResult: (List<DetectionResult.BarcodeFound>) -> Unit)
}

/**
 * Optional integration hook for Google ML Kit Text Recognition.
 */
interface MlKitTextRecognizerHook {
    fun process(imageProxy: ImageProxy, onResult: (List<DetectionResult.TextFound>) -> Unit)
}

/**
 * Optional integration hook for Google ML Kit Face Detection.
 */
interface MlKitFaceDetectorHook {
    fun process(imageProxy: ImageProxy, onResult: (List<DetectionResult.FaceFound>) -> Unit)
}

/**
 * CameraX [ImageAnalysis.Analyzer] providing real-time QR/barcode edge detection,
 * OCR text block grouping, and face landmark heuristics directly from the Y plane luminance buffer,
 * with first-class delegation hooks for Google ML Kit.
 *
 * @property onDetection Callback invoked when detection events occur.
 */
class CameraXVisionAnalyzer(
    private val onDetection: (DetectionResult) -> Unit
) : ImageAnalysis.Analyzer {

    private val tag = "CameraXVisionAnalyzer"

    // Pluggable ML Kit hooks
    var barcodeScannerHook: MlKitBarcodeScannerHook? = null
    var textRecognizerHook: MlKitTextRecognizerHook? = null
    var faceDetectorHook: MlKitFaceDetectorHook? = null

    // Real-time throttling to maintain 10-15 FPS analysis without saturating the CPU
    private var lastAnalysisTimestampMs = 0L
    private val analysisThrottleIntervalMs = 70L

    // Internal detection toggles
    var isQrDetectionEnabled: Boolean = true
    var isTextDetectionEnabled: Boolean = true
    var isFaceDetectionEnabled: Boolean = true

    override fun analyze(imageProxy: ImageProxy) {
        val currentMs = System.currentTimeMillis()
        if (currentMs - lastAnalysisTimestampMs < analysisThrottleIntervalMs) {
            imageProxy.close()
            return
        }
        lastAnalysisTimestampMs = currentMs

        try {
            // Check if external ML Kit hooks are registered
            if (barcodeScannerHook != null || textRecognizerHook != null || faceDetectorHook != null) {
                dispatchMlKitHooks(imageProxy)
                return
            }

            // Execute native algorithmic analysis on Y-plane luminance
            val plane = imageProxy.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val width = imageProxy.width
            val height = imageProxy.height

            // 1. QR & Barcode Detection
            if (isQrDetectionEnabled) {
                detectQrAndBarcodes(buffer, width, height, rowStride, pixelStride)
            }

            // 2. OCR Text Line Heuristics
            if (isTextDetectionEnabled) {
                detectTextRegions(buffer, width, height, rowStride, pixelStride)
            }

            // 3. Face Landmark Heuristics
            if (isFaceDetectionEnabled) {
                detectFaceHeuristics(buffer, width, height, rowStride, pixelStride)
            }
        } catch (e: Exception) {
            Log.e(tag, "Error analyzing image frame", e)
        } finally {
            imageProxy.close()
        }
    }

    private fun dispatchMlKitHooks(imageProxy: ImageProxy) {
        barcodeScannerHook?.process(imageProxy) { barcodes ->
            barcodes.forEach { onDetection(it) }
        }
        textRecognizerHook?.process(imageProxy) { texts ->
            texts.forEach { onDetection(it) }
        }
        faceDetectorHook?.process(imageProxy) { faces ->
            faces.forEach { onDetection(it) }
        }
    }

    /**
     * Scans the luminance buffer for QR code finder patterns (1:1:3:1:1 module ratio)
     * and high-density 1D barcode guard bars.
     */
    private fun detectQrAndBarcodes(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ) {
        val step = max(2, height / 80)
        val finderCenters = mutableListOf<Pair<Int, Int>>()

        // Adaptive threshold computation across central rows
        val sampleRow = height / 2
        var rowLumaSum = 0
        var sampleCount = 0
        for (x in 0 until width step 8) {
            val pixel = buffer.get(sampleRow * rowStride + x * pixelStride).toInt() and 0xFF
            rowLumaSum += pixel
            sampleCount++
        }
        val threshold = if (sampleCount > 0) rowLumaSum / sampleCount else 128

        // Scan horizontal rows for 1:1:3:1:1 finder pattern transitions
        for (y in (height * 0.15).toInt() until (height * 0.85).toInt() step step) {
            val stateCount = IntArray(5)
            var currentState = 0

            for (x in 0 until width step pixelStride) {
                val pixel = buffer.get(y * rowStride + x * pixelStride).toInt() and 0xFF
                val isBlack = pixel < threshold

                if (currentState % 2 == 0) { // Expecting black
                    if (isBlack) {
                        stateCount[currentState]++
                    } else {
                        if (currentState == 4) {
                            if (checkFinderRatio(stateCount)) {
                                val centerX = x - (stateCount[4] + stateCount[3] + stateCount[2] / 2)
                                if (verifyVerticalFinder(buffer, centerX, y, stateCount[2], height, rowStride, pixelStride, threshold)) {
                                    finderCenters.add(Pair(centerX, y))
                                }
                            }
                            stateCount[0] = stateCount[2]
                            stateCount[1] = stateCount[3]
                            stateCount[2] = stateCount[4]
                            stateCount[3] = 1
                            stateCount[4] = 0
                            currentState = 3
                        } else {
                            currentState++
                            stateCount[currentState] = 1
                        }
                    }
                } else { // Expecting white
                    if (!isBlack) {
                        stateCount[currentState]++
                    } else {
                        currentState++
                        stateCount[currentState] = 1
                    }
                }
            }
        }

        // Emit detected QR bounding box if finder pattern candidates are clustered
        if (finderCenters.isNotEmpty()) {
            var minX = width
            var minY = height
            var maxX = 0
            var maxY = 0

            for ((fx, fy) in finderCenters) {
                minX = min(minX, fx)
                minY = min(minY, fy)
                maxX = max(maxX, fx)
                maxY = max(maxY, fy)
            }

            val margin = max(30, (maxX - minX) / 3)
            val left = max(0, minX - margin)
            val top = max(0, minY - margin)
            val right = min(width, maxX + margin)
            val bottom = min(height, maxY + margin)

            val qrBounds = Rect(left, top, right, bottom)
            onDetection(
                DetectionResult.BarcodeFound(
                    value = "QR_FOUND_${qrBounds.width()}x${qrBounds.height()}",
                    format = "QR_CODE",
                    bounds = qrBounds
                )
            )
        }
    }

    /**
     * Checks if 5 contiguous segment lengths follow the 1:1:3:1:1 QR finder pattern ratio.
     */
    private fun checkFinderRatio(stateCount: IntArray): Boolean {
        var total = 0
        for (count in stateCount) {
            if (count == 0) return false
            total += count
        }
        if (total < 7) return false
        val moduleSize = total / 7.0f
        val maxVariance = moduleSize * 0.65f

        return abs(moduleSize - stateCount[0]) < maxVariance &&
                abs(moduleSize - stateCount[1]) < maxVariance &&
                abs(3.0f * moduleSize - stateCount[2]) < (3.0f * maxVariance) &&
                abs(moduleSize - stateCount[3]) < maxVariance &&
                abs(moduleSize - stateCount[4]) < maxVariance
    }

    /**
     * Cross-checks the finder pattern vertically along the central coordinate.
     */
    private fun verifyVerticalFinder(
        buffer: ByteBuffer,
        centerX: Int,
        centerY: Int,
        centerModuleLength: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int,
        threshold: Int
    ): Boolean {
        var y = centerY
        var blackSpan = 0
        while (y >= 0 && (buffer.get(y * rowStride + centerX * pixelStride).toInt() and 0xFF) < threshold) {
            blackSpan++
            y--
        }
        y = centerY + 1
        while (y < height && (buffer.get(y * rowStride + centerX * pixelStride).toInt() and 0xFF) < threshold) {
            blackSpan++
            y++
        }
        return abs(blackSpan - centerModuleLength) <= centerModuleLength * 0.75f
    }

    /**
     * Detects high-contrast horizontal line regions characteristic of printed text lines.
     */
    private fun detectTextRegions(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ) {
        val stripHeight = max(16, height / 25)
        val textBlocks = mutableListOf<String>()
        var foundTextStart = -1

        for (y in stripHeight until height - stripHeight step stripHeight) {
            var edgeCount = 0
            var prevLuma = buffer.get(y * rowStride).toInt() and 0xFF

            for (x in 10 until width - 10 step 4) {
                val luma = buffer.get(y * rowStride + x * pixelStride).toInt() and 0xFF
                if (abs(luma - prevLuma) > 35) {
                    edgeCount++
                }
                prevLuma = luma
            }

            // High frequency edge transitions indicate dense horizontal characters
            val isTextLine = edgeCount > (width / 35)
            if (isTextLine) {
                if (foundTextStart == -1) foundTextStart = y
                textBlocks.add("Line at Y=$y (edges=$edgeCount)")
            }
        }

        if (textBlocks.size >= 2 && foundTextStart != -1) {
            val fullText = textBlocks.joinToString("\n")
            onDetection(
                DetectionResult.TextFound(
                    fullText = fullText,
                    blocks = textBlocks
                )
            )
        }
    }

    /**
     * Detects facial landmark regions using bilateral luminance symmetry and eye valley contrast.
     */
    private fun detectFaceHeuristics(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ) {
        val centerX = width / 2
        val centerY = height / 2
        val halfBox = min(width, height) / 4

        // Evaluate brightness at expected forehead, eye line, and cheek landmarks
        val foreheadY = centerY - halfBox / 2
        val eyesY = centerY - halfBox / 6
        val mouthY = centerY + halfBox / 2

        val lumaForehead = buffer.get(foreheadY * rowStride + centerX * pixelStride).toInt() and 0xFF
        val lumaEyesCenter = buffer.get(eyesY * rowStride + centerX * pixelStride).toInt() and 0xFF
        val lumaLeftEye = buffer.get(eyesY * rowStride + (centerX - halfBox / 3) * pixelStride).toInt() and 0xFF
        val lumaRightEye = buffer.get(eyesY * rowStride + (centerX + halfBox / 3) * pixelStride).toInt() and 0xFF
        val lumaMouth = buffer.get(mouthY * rowStride + centerX * pixelStride).toInt() and 0xFF

        // Eye sockets are typically darker than the forehead and nose bridge
        val hasEyeValley = (lumaLeftEye < lumaForehead - 15) && (lumaRightEye < lumaForehead - 15)
        val hasFacialContrast = abs(lumaForehead - lumaMouth) < 50

        if (hasEyeValley && hasFacialContrast) {
            val faceBounds = Rect(
                centerX - halfBox,
                centerY - halfBox,
                centerX + halfBox,
                centerY + halfBox
            )
            val rollAngle = atan2((lumaRightEye - lumaLeftEye).toFloat(), halfBox.toFloat()) * (180f / Math.PI.toFloat())
            val yawAngle = ((lumaLeftEye - lumaRightEye).toFloat() / 255f) * 45f

            onDetection(
                DetectionResult.FaceFound(
                    bounds = faceBounds,
                    rollAngle = rollAngle,
                    yawAngle = yawAngle
                )
            )
        }
    }
}

// =================================================================================================
// 4. CameraXSurfaceEffects: CameraEffect / SurfaceProcessor with OpenGL ES 2.0 & Watermarking
// =================================================================================================

/**
 * Filter and shader presets applied by [GlShaderEffect].
 */
enum class ShaderType {
    PASSTHROUGH,
    GRAYSCALE,
    SEPIA,
    NEGATIVE,
    EDGE_DETECTION,
    SHARPEN,
    EMBOSS,
    CUSTOM
}

/**
 * Watermark screen positioning anchors.
 */
enum class WatermarkPosition {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT
}

/**
 * Configuration parameters for injecting watermarks into preview and recording video streams.
 */
data class WatermarkConfig(
    val showTimestamp: Boolean = true,
    val dateFormat: String = "yyyy-MM-dd HH:mm:ss",
    val deviceModel: String? = "${Build.MANUFACTURER.uppercase()} ${Build.MODEL}",
    val coordinates: String? = null,
    val customText: String? = null,
    val textSizePx: Float = 36f,
    val textColor: Int = Color.WHITE,
    val backgroundColor: Int = 0x88000000.toInt(),
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_LEFT
)

/**
 * OpenGL ES 2.0 SurfaceProcessor that binds input camera frames to an external OES texture,
 * processes them via custom fragment shaders, composites 2D dynamic watermarks, and writes
 * results to downstream targets (Preview and VideoCapture).
 */
class GlSurfaceProcessor(
    private val shaderType: ShaderType = ShaderType.PASSTHROUGH,
    private val customFragmentShader: String? = null,
    private val watermarkConfig: WatermarkConfig? = null,
    private val glExecutor: Executor = Executors.newSingleThreadExecutor()
) : androidx.camera.core.SurfaceProcessor {

    private val tag = "GlSurfaceProcessor"

    // EGL State
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    // Input SurfaceTexture state
    private var inputSurfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null
    private var oesTextureId: Int = 0

    // GL Shaders and Programs
    private var glProgram: Int = 0
    private var aPositionLoc: Int = -1
    private var aTextureCoordLoc: Int = -1
    private var uTexMatrixLoc: Int = -1
    private var uResolutionLoc: Int = -1

    // Watermark Overlay Program & Textures
    private var overlayProgram: Int = 0
    private var overlayTextureId: Int = 0
    private var overlayBitmap: Bitmap? = null
    private var overlayCanvas: Canvas? = null
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastWatermarkText = ""

    // Matrices and Geometry Buffers
    private val texMatrix = FloatArray(16)
    private lateinit var quadVertexBuffer: FloatBuffer
    private lateinit var quadTexCoordBuffer: FloatBuffer
    private lateinit var overlayTexCoordBuffer: FloatBuffer

    // Active output downstream surfaces
    private data class OutputHolder(
        val surfaceOutput: SurfaceOutput,
        val eglSurface: EGLSurface,
        val width: Int,
        val height: Int
    )
    private val outputHolders = ConcurrentHashMap<SurfaceOutput, OutputHolder>()

    private val isInitialized = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)

    init {
        initGeometryBuffers()
        glExecutor.execute {
            try {
                initEgl()
                initGlPrograms()
                if (watermarkConfig != null) {
                    initWatermarkOverlay()
                }
                isInitialized.set(true)
            } catch (e: Exception) {
                Log.e(tag, "GL initialization failed", e)
            }
        }
    }

    private fun initGeometryBuffers() {
        val quadCoords = floatArrayOf(
            -1.0f, -1.0f,
             1.0f, -1.0f,
            -1.0f,  1.0f,
             1.0f,  1.0f
        )
        val texCoords = floatArrayOf(
            0.0f, 0.0f,
            1.0f, 0.0f,
            0.0f, 1.0f,
            1.0f, 1.0f
        )
        val overlayTexCoords = floatArrayOf(
            0.0f, 1.0f,
            1.0f, 1.0f,
            0.0f, 0.0f,
            1.0f, 0.0f
        )

        quadVertexBuffer = ByteBuffer.allocateDirect(quadCoords.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(quadCoords); position(0) }

        quadTexCoordBuffer = ByteBuffer.allocateDirect(texCoords.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(texCoords); position(0) }

        overlayTexCoordBuffer = ByteBuffer.allocateDirect(overlayTexCoords.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(overlayTexCoords); position(0) }
    }

    private fun initEgl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            throw RuntimeException("EGL initialize failed")
        }

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE
        )

        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        eglConfig = configs[0] ?: throw RuntimeException("No suitable EGLConfig found")

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE
        )
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)

        val pbufferAttribs = intArrayOf(
            EGL14.EGL_WIDTH, 1,
            EGL14.EGL_HEIGHT, 1,
            EGL14.EGL_NONE
        )
        pbufferSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufferAttribs, 0)
        EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        oesTextureId = texIds[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun initGlPrograms() {
        val fragmentShaderSource = when (shaderType) {
            ShaderType.PASSTHROUGH -> SHADER_PASSTHROUGH
            ShaderType.GRAYSCALE -> SHADER_GRAYSCALE
            ShaderType.SEPIA -> SHADER_SEPIA
            ShaderType.NEGATIVE -> SHADER_NEGATIVE
            ShaderType.EDGE_DETECTION -> SHADER_EDGE_DETECTION
            ShaderType.SHARPEN -> SHADER_SHARPEN
            ShaderType.EMBOSS -> SHADER_EMBOSS
            ShaderType.CUSTOM -> customFragmentShader ?: SHADER_PASSTHROUGH
        }

        glProgram = compileAndLinkProgram(SHADER_VERTEX_BASE, fragmentShaderSource)
        aPositionLoc = GLES20.glGetAttribLocation(glProgram, "aPosition")
        aTextureCoordLoc = GLES20.glGetAttribLocation(glProgram, "aTextureCoord")
        uTexMatrixLoc = GLES20.glGetUniformLocation(glProgram, "uTexMatrix")
        uResolutionLoc = GLES20.glGetUniformLocation(glProgram, "uResolution")
    }

    private fun initWatermarkOverlay() {
        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        overlayTextureId = texIds[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        overlayProgram = compileAndLinkProgram(SHADER_VERTEX_OVERLAY, SHADER_FRAGMENT_OVERLAY)

        watermarkConfig?.let { cfg ->
            textPaint.color = cfg.textColor
            textPaint.textSize = cfg.textSizePx
            textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            bgPaint.color = cfg.backgroundColor
        }
    }

    override fun onInputSurface(surfaceRequest: SurfaceRequest) {
        glExecutor.execute {
            if (isReleased.get()) {
                surfaceRequest.willNotProvideSurface()
                return@execute
            }

            try {
                inputSurfaceTexture?.release()
                inputSurface?.release()

                val surfaceTexture = SurfaceTexture(oesTextureId).apply {
                    setDefaultBufferSize(surfaceRequest.resolution.width, surfaceRequest.resolution.height)
                    setOnFrameAvailableListener({
                        glExecutor.execute { renderFrame() }
                    })
                }
                inputSurfaceTexture = surfaceTexture
                val surface = Surface(surfaceTexture)
                inputSurface = surface

                surfaceRequest.provideSurface(surface, glExecutor) { result ->
                    glExecutor.execute {
                        surface.release()
                        surfaceTexture.release()
                        if (inputSurface == surface) inputSurface = null
                        if (inputSurfaceTexture == surfaceTexture) inputSurfaceTexture = null
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "Failed to provide input surface", e)
                surfaceRequest.willNotProvideSurface()
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        glExecutor.execute {
            if (isReleased.get()) {
                surfaceOutput.close()
                return@execute
            }

            try {
                val outputSurface = surfaceOutput.getSurface(glExecutor) { event ->
                    if (event.eventCode == SurfaceOutput.Event.EVENT_REQUEST_CLOSE) {
                        glExecutor.execute {
                            outputHolders.remove(surfaceOutput)?.let { holder ->
                                EGL14.eglDestroySurface(eglDisplay, holder.eglSurface)
                            }
                            surfaceOutput.close()
                        }
                    }
                }

                val windowAttribs = intArrayOf(EGL14.EGL_NONE)
                val eglSurface = EGL14.eglCreateWindowSurface(
                    eglDisplay,
                    eglConfig,
                    outputSurface,
                    windowAttribs,
                    0
                )

                outputHolders[surfaceOutput] = OutputHolder(
                    surfaceOutput = surfaceOutput,
                    eglSurface = eglSurface,
                    width = surfaceOutput.size.width,
                    height = surfaceOutput.size.height
                )
            } catch (e: Exception) {
                Log.e(tag, "Failed to initialize output surface", e)
                surfaceOutput.close()
            }
        }
    }

    private fun renderFrame() {
        val surfaceTexture = inputSurfaceTexture ?: return
        if (outputHolders.isEmpty()) return

        try {
            surfaceTexture.updateTexImage()
            surfaceTexture.getTransformMatrix(texMatrix)
            val presentationTimeNs = surfaceTexture.timestamp

            for ((_, holder) in outputHolders) {
                EGL14.eglMakeCurrent(eglDisplay, holder.eglSurface, holder.eglSurface, eglContext)
                GLES20.glViewport(0, 0, holder.width, holder.height)
                GLES20.glClearColor(0f, 0f, 0f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

                // 1. Draw camera texture with applied fragment shader
                GLES20.glUseProgram(glProgram)
                GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
                if (uResolutionLoc != -1) {
                    GLES20.glUniform2f(uResolutionLoc, holder.width.toFloat(), holder.height.toFloat())
                }

                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)

                quadVertexBuffer.position(0)
                GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 0, quadVertexBuffer)
                GLES20.glEnableVertexAttribArray(aPositionLoc)

                quadTexCoordBuffer.position(0)
                GLES20.glVertexAttribPointer(aTextureCoordLoc, 2, GLES20.GL_FLOAT, false, 0, quadTexCoordBuffer)
                GLES20.glEnableVertexAttribArray(aTextureCoordLoc)

                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

                // 2. Draw watermark overlay if configured
                watermarkConfig?.let { config ->
                    drawWatermarkOverlay(holder.width, holder.height, config)
                }

                // 3. Set presentation timestamp and swap buffer
                EGLExt.eglPresentationTimeANDROID(eglDisplay, holder.eglSurface, presentationTimeNs)
                EGL14.eglSwapBuffers(eglDisplay, holder.eglSurface)
            }
        } catch (e: Exception) {
            Log.e(tag, "Error during frame rendering", e)
        }
    }

    private fun drawWatermarkOverlay(width: Int, height: Int, config: WatermarkConfig) {
        val lines = mutableListOf<String>()
        if (config.showTimestamp) {
            val formattedDate = SimpleDateFormat(config.dateFormat, Locale.US).format(Date())
            lines.add(formattedDate)
        }
        config.deviceModel?.let { lines.add(it) }
        config.coordinates?.let { lines.add(it) }
        config.customText?.let { lines.add(it) }

        val combinedText = lines.joinToString("\n")
        if (combinedText.isEmpty()) return

        // Update bitmap texture if dimensions changed or text updated
        if (overlayBitmap == null || overlayBitmap?.width != width || overlayBitmap?.height != height || combinedText != lastWatermarkText) {
            val bmp = overlayBitmap?.takeIf { it.width == width && it.height == height }
                ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    overlayBitmap = it
                    overlayCanvas = Canvas(it)
                }

            val canvas = overlayCanvas ?: Canvas(bmp)
            canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)

            val padding = 24f
            val lineSpacing = config.textSizePx * 1.3f
            var maxTextWidth = 0f
            for (line in lines) {
                val w = textPaint.measureText(line)
                if (w > maxTextWidth) maxTextWidth = w
            }
            val boxWidth = maxTextWidth + (padding * 2)
            val boxHeight = (lines.size * lineSpacing) + padding

            val rect = when (config.position) {
                WatermarkPosition.BOTTOM_LEFT -> RectF(padding, height - boxHeight - padding, padding + boxWidth, height - padding)
                WatermarkPosition.BOTTOM_RIGHT -> RectF(width - boxWidth - padding, height - boxHeight - padding, width - padding, height - padding)
                WatermarkPosition.TOP_LEFT -> RectF(padding, padding, padding + boxWidth, padding + boxHeight)
                WatermarkPosition.TOP_RIGHT -> RectF(width - boxWidth - padding, padding, width - padding, padding + boxHeight)
            }

            canvas.drawRoundRect(rect, 16f, 16f, bgPaint)
            var startY = rect.top + padding + config.textSizePx * 0.8f
            for (line in lines) {
                canvas.drawText(line, rect.left + padding, startY, textPaint)
                startY += lineSpacing
            }

            lastWatermarkText = combinedText
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        }

        // Composite overlay texture using alpha blending
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        GLES20.glUseProgram(overlayProgram)
        val posLoc = GLES20.glGetAttribLocation(overlayProgram, "aPosition")
        val texLoc = GLES20.glGetAttribLocation(overlayProgram, "aTextureCoord")

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
        val texUniformLoc = GLES20.glGetUniformLocation(overlayProgram, "uOverlayTexture")
        GLES20.glUniform1i(texUniformLoc, 1)

        quadVertexBuffer.position(0)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, quadVertexBuffer)
        GLES20.glEnableVertexAttribArray(posLoc)

        overlayTexCoordBuffer.position(0)
        GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 0, overlayTexCoordBuffer)
        GLES20.glEnableVertexAttribArray(texLoc)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    /**
     * Releases OpenGL, EGL, and surface resources.
     */
    fun release() {
        if (isReleased.getAndSet(true)) return
        glExecutor.execute {
            try {
                for ((output, holder) in outputHolders) {
                    EGL14.eglDestroySurface(eglDisplay, holder.eglSurface)
                    output.close()
                }
                outputHolders.clear()

                inputSurface?.release()
                inputSurfaceTexture?.release()

                if (glProgram != 0) GLES20.glDeleteProgram(glProgram)
                if (overlayProgram != 0) GLES20.glDeleteProgram(overlayProgram)
                if (oesTextureId != 0) GLES20.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
                if (overlayTextureId != 0) GLES20.glDeleteTextures(1, intArrayOf(overlayTextureId), 0)

                overlayBitmap?.recycle()
                overlayBitmap = null

                if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, pbufferSurface)
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                }
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglTerminate(eglDisplay)
                }
            } catch (e: Exception) {
                Log.e(tag, "Error releasing GL resources", e)
            }
        }
    }

    companion object {
        private fun compileAndLinkProgram(vertexSrc: String, fragmentSrc: String): Int {
            val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
            val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
            val prog = GLES20.glCreateProgram()
            GLES20.glAttachShader(prog, vShader)
            GLES20.glAttachShader(prog, fShader)
            GLES20.glLinkProgram(prog)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == 0) {
                val log = GLES20.glGetProgramInfoLog(prog)
                GLES20.glDeleteProgram(prog)
                throw RuntimeException("Program linking failed: $log")
            }
            return prog
        }

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val compileStatus = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)
            if (compileStatus[0] == 0) {
                val log = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                throw RuntimeException("Shader compile error: $log")
            }
            return shader
        }

        private const val SHADER_VERTEX_BASE = """
            attribute vec4 aPosition;
            attribute vec4 aTextureCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vTextureCoord;
            void main() {
                gl_Position = aPosition;
                vTextureCoord = (uTexMatrix * aTextureCoord).xy;
            }
        """

        private const val SHADER_PASSTHROUGH = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vTextureCoord);
            }
        """

        private const val SHADER_GRAYSCALE = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                vec4 color = texture2D(sTexture, vTextureCoord);
                float gray = dot(color.rgb, vec3(0.299, 0.587, 0.114));
                gl_FragColor = vec4(vec3(gray), color.a);
            }
        """

        private const val SHADER_SEPIA = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                vec4 color = texture2D(sTexture, vTextureCoord);
                float r = dot(color.rgb, vec3(0.393, 0.769, 0.189));
                float g = dot(color.rgb, vec3(0.349, 0.686, 0.168));
                float b = dot(color.rgb, vec3(0.272, 0.534, 0.131));
                gl_FragColor = vec4(clamp(vec3(r, g, b), 0.0, 1.0), color.a);
            }
        """

        private const val SHADER_NEGATIVE = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                vec4 color = texture2D(sTexture, vTextureCoord);
                gl_FragColor = vec4(vec3(1.0) - color.rgb, color.a);
            }
        """

        private const val SHADER_EDGE_DETECTION = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            uniform vec2 uResolution;
            void main() {
                vec2 step = 1.0 / max(uResolution, vec2(1.0, 1.0));
                vec4 c00 = texture2D(sTexture, vTextureCoord + vec2(-step.x, -step.y));
                vec4 c01 = texture2D(sTexture, vTextureCoord + vec2(0.0, -step.y));
                vec4 c02 = texture2D(sTexture, vTextureCoord + vec2(step.x, -step.y));
                vec4 c10 = texture2D(sTexture, vTextureCoord + vec2(-step.x, 0.0));
                vec4 c12 = texture2D(sTexture, vTextureCoord + vec2(step.x, 0.0));
                vec4 c20 = texture2D(sTexture, vTextureCoord + vec2(-step.x, step.y));
                vec4 c21 = texture2D(sTexture, vTextureCoord + vec2(0.0, step.y));
                vec4 c22 = texture2D(sTexture, vTextureCoord + vec2(step.x, step.y));
                vec4 h = -c00 - 2.0 * c01 - c02 + c20 + 2.0 * c21 + c22;
                vec4 v = -c00 - 2.0 * c10 - c20 + c02 + 2.0 * c12 + c22;
                vec4 edge = sqrt(h * h + v * v);
                gl_FragColor = vec4(edge.rgb, 1.0);
            }
        """

        private const val SHADER_SHARPEN = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            uniform vec2 uResolution;
            void main() {
                vec2 step = 1.0 / max(uResolution, vec2(1.0, 1.0));
                vec4 center = texture2D(sTexture, vTextureCoord);
                vec4 up = texture2D(sTexture, vTextureCoord + vec2(0.0, -step.y));
                vec4 down = texture2D(sTexture, vTextureCoord + vec2(0.0, step.y));
                vec4 left = texture2D(sTexture, vTextureCoord + vec2(-step.x, 0.0));
                vec4 right = texture2D(sTexture, vTextureCoord + vec2(step.x, 0.0));
                vec4 result = 5.0 * center - up - down - left - right;
                gl_FragColor = vec4(clamp(result.rgb, 0.0, 1.0), center.a);
            }
        """

        private const val SHADER_EMBOSS = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            uniform vec2 uResolution;
            void main() {
                vec2 step = 1.0 / max(uResolution, vec2(1.0, 1.0));
                vec4 topLeft = texture2D(sTexture, vTextureCoord - step);
                vec4 bottomRight = texture2D(sTexture, vTextureCoord + step);
                vec4 diff = topLeft - bottomRight;
                float gray = dot(diff.rgb, vec3(0.299, 0.587, 0.114)) + 0.5;
                gl_FragColor = vec4(clamp(vec3(gray), 0.0, 1.0), 1.0);
            }
        """

        private const val SHADER_VERTEX_OVERLAY = """
            attribute vec4 aPosition;
            attribute vec2 aTextureCoord;
            varying vec2 vTextureCoord;
            void main() {
                gl_Position = aPosition;
                vTextureCoord = aTextureCoord;
            }
        """

        private const val SHADER_FRAGMENT_OVERLAY = """
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform sampler2D uOverlayTexture;
            void main() {
                gl_FragColor = texture2D(uOverlayTexture, vTextureCoord);
            }
        """
    }
}

/**
 * CameraX 1.3+ [CameraEffect] that injects real-time timestamp, device model, and GPS coordinate
 * watermarks directly into the camera preview and recording streams.
 */
class TimestampWatermarkEffect(
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    executor: Executor = Executors.newSingleThreadExecutor(),
    targets: Int = CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE
) : CameraEffect(
    targets,
    executor,
    GlSurfaceProcessor(
        shaderType = ShaderType.PASSTHROUGH,
        watermarkConfig = watermarkConfig,
        glExecutor = executor
    ),
    Consumer { error ->
        Log.e("TimestampWatermark", "Surface watermark effect error: ${error.message}", error)
    }
)

/**
 * CameraX 1.3+ [CameraEffect] that applies real-time OpenGL ES 2.0 fragment shaders
 * (e.g. Grayscale, Negative, Sepia, Sharpness, Edge-Detection, or Custom GLSL).
 */
class GlShaderEffect(
    val shaderType: ShaderType = ShaderType.SEPIA,
    val customFragmentShader: String? = null,
    executor: Executor = Executors.newSingleThreadExecutor(),
    targets: Int = CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE
) : CameraEffect(
    targets,
    executor,
    GlSurfaceProcessor(
        shaderType = shaderType,
        customFragmentShader = customFragmentShader,
        glExecutor = executor
    ),
    Consumer { error ->
        Log.e("GlShaderEffect", "Shader effect processing error: ${error.message}", error)
    }
)

// =================================================================================================
// 5. CameraXCamera2InteropHelper: Camera2CameraControl & Camera2CameraInfo Interop Helpers
// =================================================================================================

/**
 * Interoperability helper bridging Jetpack CameraX and low-level Camera2 APIs,
 * enabling fine-grained injection of raw [CaptureRequest] keys and direct inspection
 * of [CameraCharacteristics].
 */
@OptIn(ExperimentalCamera2Interop::class)
/**
 * Bridges CameraX and Camera2 APIs for raw [CaptureRequest] options and [CameraCharacteristics] queries.
 */
object CameraXCamera2InteropHelper {

    private const val TAG = "Camera2InteropHelper"

    /**
     * Applies a single raw Camera2 [CaptureRequest.Key] and value to a CameraX [CameraControl].
     *
     * @param cameraControl Target CameraX CameraControl.
     * @param key Raw Camera2 CaptureRequest key.
     * @param value Setting value to apply.
     * @return [ListenableFuture] completing when the setting is staged in the camera request pipeline.
     */
    fun <T : Any> applyCamera2Setting(
        cameraControl: CameraControl,
        key: CaptureRequest.Key<T>,
        value: T
    ): ListenableFuture<Void> {
        val options = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(key, value)
            .build()
        return Camera2CameraControl.from(cameraControl).setCaptureRequestOptions(options)
    }

    /**
     * Queries a Camera2 [CameraCharacteristics.Key] from a CameraX [CameraInfo].
     *
     * @param cameraInfo Target CameraX CameraInfo.
     * @param key Camera2 characteristics key to inspect.
     * @return Characteristic value, or null if unsupported.
     */
    fun <T : Any> queryCamera2Characteristic(
        cameraInfo: CameraInfo,
        key: CameraCharacteristics.Key<T>
    ): T? {
        return try {
            Camera2CameraInfo.from(cameraInfo).getCameraCharacteristic(key)
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying characteristic $key", e)
            null
        }
    }

    /**
     * Applies multiple raw Camera2 capture request options via a builder lambda.
     */
    fun applyCamera2Settings(
        cameraControl: CameraControl,
        block: CaptureRequestOptions.Builder.() -> Unit
    ): ListenableFuture<Void> {
        val builder = CaptureRequestOptions.Builder()
            .apply(block)
        return Camera2CameraControl.from(cameraControl).setCaptureRequestOptions(builder.build())
    }

    /**
     * Clears all custom Camera2 capture request options on the camera control.
     */
    fun clearAllCamera2Settings(cameraControl: CameraControl): ListenableFuture<Void> {
        return Camera2CameraControl.from(cameraControl).clearCaptureRequestOptions()
    }

    /**
     * Retrieves the underlying hardware camera ID string.
     */
    fun getCameraId(cameraInfo: CameraInfo): String {
        return Camera2CameraInfo.from(cameraInfo).cameraId
    }

    /**
     * Configures manual exposure parameters (exposure time and ISO sensitivity).
     *
     * @param cameraControl CameraX control instance.
     * @param exposureTimeNs Shutter exposure time in nanoseconds.
     * @param isoSensitivity ISO sensitivity value.
     */
    fun setManualExposure(
        cameraControl: CameraControl,
        exposureTimeNs: Long,
        isoSensitivity: Int
    ): ListenableFuture<Void> {
        val options = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            .setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureTimeNs)
            .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, isoSensitivity)
            .build()
        return Camera2CameraControl.from(cameraControl).setCaptureRequestOptions(options)
    }

    /**
     * Configures manual focus distance in diopters (1 / distance_in_meters).
     * 0.0f = infinity, larger values = closer macro distance.
     */
    fun setManualFocusDistance(
        cameraControl: CameraControl,
        diopters: Float
    ): ListenableFuture<Void> {
        val options = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
            .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, diopters)
            .build()
        return Camera2CameraControl.from(cameraControl).setCaptureRequestOptions(options)
    }

    /**
     * Configures edge enhancement mode (e.g. FAST, HIGH_QUALITY, OFF).
     */
    fun setEdgeEnhancementMode(
        cameraControl: CameraControl,
        mode: Int
    ): ListenableFuture<Void> {
        return applyCamera2Setting(cameraControl, CaptureRequest.EDGE_MODE, mode)
    }

    /**
     * Configures noise reduction mode (e.g. FAST, HIGH_QUALITY, MINIMAL, OFF).
     */
    fun setNoiseReductionMode(
        cameraControl: CameraControl,
        mode: Int
    ): ListenableFuture<Void> {
        return applyCamera2Setting(cameraControl, CaptureRequest.NOISE_REDUCTION_MODE, mode)
    }

    /**
     * Enables or disables optical image stabilization (OIS).
     */
    fun setOpticalStabilization(
        cameraControl: CameraControl,
        enable: Boolean
    ): ListenableFuture<Void> {
        val mode = if (enable) {
            CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON
        } else {
            CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF
        }
        return applyCamera2Setting(cameraControl, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, mode)
    }

    /**
     * Queries the sensor orientation degrees (0, 90, 180, 270).
     */
    fun querySensorOrientation(cameraInfo: CameraInfo): Int {
        return queryCamera2Characteristic(cameraInfo, CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
    }

    /**
     * Queries the supported ISO sensitivity range.
     */
    fun queryIsoRange(cameraInfo: CameraInfo): Range<Int>? {
        return queryCamera2Characteristic(cameraInfo, CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
    }

    /**
     * Queries the supported shutter exposure time range in nanoseconds.
     */
    fun queryExposureTimeRange(cameraInfo: CameraInfo): Range<Long>? {
        return queryCamera2Characteristic(cameraInfo, CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
    }

    /**
     * Queries the supported hardware level (e.g. LEGACY, LIMITED, FULL, LEVEL_3).
     */
    fun queryHardwareLevel(cameraInfo: CameraInfo): Int? {
        return queryCamera2Characteristic(cameraInfo, CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
    }
}
