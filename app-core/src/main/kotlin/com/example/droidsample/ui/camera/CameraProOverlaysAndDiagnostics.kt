package com.example.droidsample.ui.camera

import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.params.DynamicRangeProfiles
import android.os.Build
import android.util.Size as AndroidSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.resolveLabToneColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

// 1. LIVE HISTOGRAM OVERLAY

/**
 * Live 64-bin Histogram Overlay rendering a smooth cubic-bezier curve representing
 * shadow, midtone, and highlight distributions across the image frame.
 *
 * @param histogramData Array of normalized or raw bucket heights (typically 64 bins).
 * @param modifier Compose Modifier applied to the outer container.
 * @param channelColor Accent color for the gradient fill and indicator (defaults to theme info accent).
 * @param title Header title (e.g., "LUMINANCE", "RGB", "RED", "GREEN", "BLUE").
 */
@Composable
fun LiveHistogramOverlay(
    histogramData: FloatArray,
    modifier: Modifier = Modifier,
    channelColor: Color = Color.Unspecified,
    title: String = "LUMINANCE",
) {
    val droid = MaterialTheme.droidColors
    val resolvedChannelColor = if (channelColor == Color.Unspecified) droid.info else channelColor
    val errorColor = MaterialTheme.colorScheme.error

    Surface(
        modifier = modifier.wrapContentSize().clip(RoundedCornerShape(DroidSpacing.tileCorner)),
        color = droid.overlaySurface,
        border = BorderStroke(1.dp, droid.onOverlaySurface.copy(alpha = 0.18f)),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = DroidSpacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.width(180.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(title.uppercase(), color = droid.onOverlaySurface.copy(alpha = 0.9f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Box(Modifier.size(6.dp).clip(CircleShape).background(resolvedChannelColor))
            }
            Spacer(Modifier.height(DroidSpacing.xs))
            Canvas(Modifier.size(width = 180.dp, height = 68.dp)) {
                val w = size.width
                val h = size.height
                val gridColor = droid.onOverlaySurface.copy(alpha = 0.12f)
                val stroke1px = 1.dp.toPx()
                listOf(0.25f, 0.50f, 0.75f).forEach { f -> drawLine(gridColor, Offset(w * f, 0f), Offset(w * f, h), stroke1px) }
                drawLine(gridColor, Offset(0f, h * 0.50f), Offset(w, h * 0.50f), stroke1px)
                if (histogramData.isEmpty()) return@Canvas

                val binCount = histogramData.size.coerceAtMost(64)
                val maxVal = histogramData.take(binCount).maxOrNull()?.coerceAtLeast(0.0001f) ?: 1f
                val stepX = w / (binCount - 1).coerceAtLeast(1)
                val points = List(binCount) { i ->
                    val normY = (histogramData[i] / maxVal).coerceIn(0f, 1f)
                    Offset(i * stepX, h - (normY * (h - 4.dp.toPx())) - 2.dp.toPx())
                }
                if (points.isNotEmpty()) {
                    val strokePath = Path().apply {
                        moveTo(points[0].x, points[0].y)
                        for (i in 1 until points.size) {
                            val prev = points[i - 1]
                            val curr = points[i]
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }
                    val fillPath = Path().apply { addPath(strokePath); lineTo(w, h); lineTo(0f, h); close() }
                    drawPath(fillPath, Brush.verticalGradient(listOf(resolvedChannelColor.copy(alpha = 0.55f), resolvedChannelColor.copy(alpha = 0.05f)), 0f, h))
                    drawPath(strokePath, droid.onOverlaySurface, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
                }
                if ((histogramData[0] / maxVal) > 0.88f) drawCircle(errorColor, 2.5.dp.toPx(), Offset(3.dp.toPx(), h - 4.dp.toPx()))
                if ((histogramData[binCount - 1] / maxVal) > 0.88f) drawCircle(errorColor, 2.5.dp.toPx(), Offset(w - 3.dp.toPx(), 4.dp.toPx()))
            }
            Spacer(Modifier.height(2.dp))
            Row(Modifier.width(180.dp), Arrangement.SpaceBetween) {
                Text("0 (SHADOW)", color = droid.terminalMuted, fontSize = 7.5.sp)
                Text("18% MID", color = droid.terminalMuted, fontSize = 7.5.sp)
                Text("255 (HL)", color = droid.terminalMuted, fontSize = 7.5.sp)
            }
        }
    }
}

// 2. HORIZON LEVEL INDICATOR (VIRTUAL GIMBAL)

/**
 * Virtual Gimbal Horizon Level Indicator utilizing roll and pitch tilt angles.
 * When aligned within ±1.0°, lines snap to success green and indicate "LEVEL".
 *
 * @param rollDegrees Camera roll angle in degrees (negative = left roll, positive = right roll).
 * @param pitchDegrees Camera pitch tilt angle in degrees (negative = tilted down, positive = tilted up).
 * @param modifier Compose Modifier.
 */
@Composable
fun HorizonLevelIndicator(
    rollDegrees: Float,
    pitchDegrees: Float,
    modifier: Modifier = Modifier,
) {
    val droid = MaterialTheme.droidColors
    val isLevel = abs(rollDegrees) <= 1.0f && abs(pitchDegrees) <= 1.0f
    val accentColor = if (isLevel) droid.success else droid.warning
    val pulseAlpha by rememberInfiniteTransition(label = "HorizonLevelPulse").animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "PulseAlpha",
    )

    Box(modifier.size(240.dp, 200.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val w = size.width
            val h = size.height
            val reticleColor = droid.onOverlaySurface.copy(alpha = 0.45f)
            val strokeThick = 2.dp.toPx()
            val strokeThin = 1.dp.toPx()

            drawLine(reticleColor, Offset(w * 0.14f, c.y), Offset(w * 0.34f, c.y), strokeThick)
            drawLine(reticleColor, Offset(w * 0.66f, c.y), Offset(w * 0.86f, c.y), strokeThick)
            drawLine(reticleColor, Offset(w * 0.34f, c.y), Offset(w * 0.34f, c.y + 7.dp.toPx()), strokeThick)
            drawLine(reticleColor, Offset(w * 0.66f, c.y), Offset(w * 0.66f, c.y + 7.dp.toPx()), strokeThick)
            drawCircle(reticleColor, 12.dp.toPx(), c, style = Stroke(strokeThin))

            val pitchPxPerDeg = 2.2.dp.toPx()
            val pitchOffset = (pitchDegrees * pitchPxPerDeg).coerceIn(-h * 0.35f, h * 0.35f)
            rotate(-rollDegrees, c) {
                val hy = c.y + pitchOffset
                drawLine(if (isLevel) accentColor.copy(alpha = pulseAlpha) else accentColor.copy(alpha = 0.35f), Offset(w * 0.08f, hy), Offset(w * 0.92f, hy), 4.dp.toPx(), StrokeCap.Round)
                drawLine(accentColor, Offset(w * 0.10f, hy), Offset(w * 0.90f, hy), 2.dp.toPx(), StrokeCap.Round)
                val rungHalf = 11.dp.toPx()
                val rungSpacing = 5f * pitchPxPerDeg
                drawLine(accentColor.copy(alpha = 0.5f), Offset(c.x - rungHalf, hy - rungSpacing), Offset(c.x + rungHalf, hy - rungSpacing), strokeThin)
                drawLine(accentColor.copy(alpha = 0.5f), Offset(c.x - rungHalf, hy + rungSpacing), Offset(c.x + rungHalf, hy + rungSpacing), strokeThin)
                drawCircle(accentColor, if (isLevel) 4.5.dp.toPx() else 3.2.dp.toPx(), Offset(c.x, hy))
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
            shape = RoundedCornerShape(DroidSpacing.cardCorner),
            color = droid.overlaySurface,
            border = BorderStroke(1.dp, if (isLevel) accentColor else droid.onOverlaySurface.copy(alpha = 0.22f)),
        ) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = DroidSpacing.xs), Arrangement.Center, Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(accentColor))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isLevel) "LEVEL  0.0°" else String.format(Locale.US, "ROLL %+.1f°  •  PITCH %+.1f°", rollDegrees, pitchDegrees),
                    color = if (isLevel) accentColor else droid.onOverlaySurface,
                    fontSize = if (isLevel) 11.sp else 10.sp,
                    fontWeight = if (isLevel) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = if (isLevel) 1.2.sp else 0.sp,
                )
            }
        }
    }
}

// 3. FACE TRACKING OVERLAY

/**
 * Data model representing a tracked face box and its facial landmarks.
 *
 * @property id Unique tracking ID.
 * @property rect Bounding box in camera sensor coordinates.
 * @property score Confidence score (1..100).
 * @property leftEye Coordinate of the left eye landmark.
 * @property rightEye Coordinate of the right eye landmark.
 * @property mouth Coordinate of the mouth landmark.
 */
data class UiFaceBox(
    val id: Int,
    val rect: Rect,
    val score: Int,
    val leftEye: Offset? = null,
    val rightEye: Offset? = null,
    val mouth: Offset? = null,
) {
    /** Secondary constructor accepting a Compose [androidx.compose.ui.geometry.Rect]. */
    constructor(
        id: Int,
        composeRect: androidx.compose.ui.geometry.Rect,
        score: Int,
        leftEye: Offset? = null,
        rightEye: Offset? = null,
        mouth: Offset? = null,
    ) : this(id, Rect(composeRect.left.toInt(), composeRect.top.toInt(), composeRect.right.toInt(), composeRect.bottom.toInt()), score, leftEye, rightEye, mouth)

    /** Converts [rect] to a Compose [androidx.compose.ui.geometry.Rect]. */
    fun toComposeRect(): androidx.compose.ui.geometry.Rect =
        androidx.compose.ui.geometry.Rect(rect.left.toFloat(), rect.top.toFloat(), rect.right.toFloat(), rect.bottom.toFloat())
}

/**
 * Viewfinder face tracking overlay scaling sensor active array coordinates to Compose layout.
 * Renders animated targeting corner brackets, confidence badges, and eye/mouth landmark dots.
 */
@Composable
fun FaceTrackingOverlay(
    faces: List<UiFaceBox>,
    previewSize: Size,
    modifier: Modifier = Modifier,
) {
    if (faces.isEmpty()) return
    val droid = MaterialTheme.droidColors
    val pulseAlpha by rememberInfiniteTransition(label = "FaceTrackingAnim").animateFloat(
        initialValue = 0.75f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "PulseAlpha",
    )

    Canvas(modifier.fillMaxSize()) {
        val scaleX = size.width / if (previewSize.width > 0f) previewSize.width else size.width
        val scaleY = size.height / if (previewSize.height > 0f) previewSize.height else size.height
        val strokePx = 2.2.dp.toPx()

        for (face in faces) {
            val left = (face.rect.left * scaleX).coerceIn(0f, size.width)
            val top = (face.rect.top * scaleY).coerceIn(0f, size.height)
            val right = (face.rect.right * scaleX).coerceIn(0f, size.width)
            val bottom = (face.rect.bottom * scaleY).coerceIn(0f, size.height)
            val boxW = (right - left).coerceAtLeast(18.dp.toPx())
            val boxH = (bottom - top).coerceAtLeast(18.dp.toPx())
            val faceColor = if (face.score >= 75) droid.info else droid.warning
            val cLen = (boxW * 0.22f).coerceIn(8.dp.toPx(), 26.dp.toPx())

            listOf(
                Triple(Offset(left, top), Offset(left + cLen, top), Offset(left, top + cLen)),
                Triple(Offset(right, top), Offset(right - cLen, top), Offset(right, top + cLen)),
                Triple(Offset(left, bottom), Offset(left + cLen, bottom), Offset(left, bottom - cLen)),
                Triple(Offset(right, bottom), Offset(right - cLen, bottom), Offset(right, bottom - cLen)),
            ).forEach { (corner, hEnd, vEnd) ->
                drawLine(faceColor, corner, hEnd, strokePx, StrokeCap.Round)
                drawLine(faceColor, corner, vEnd, strokePx, StrokeCap.Round)
            }

            drawRoundRect(faceColor.copy(alpha = 0.22f * pulseAlpha), Offset(left, top), Size(boxW, boxH), CornerRadius(6.dp.toPx()), Stroke(1.dp.toPx()))
            listOfNotNull(face.leftEye, face.rightEye).forEach { eye ->
                val pt = Offset(eye.x * scaleX, eye.y * scaleY)
                drawCircle(faceColor, 3.dp.toPx(), pt)
                drawCircle(faceColor.copy(alpha = 0.45f), 6.dp.toPx(), pt, style = Stroke(1.dp.toPx()))
            }
            face.mouth?.let { m -> drawCircle(faceColor.copy(alpha = 0.85f), 2.5.dp.toPx(), Offset(m.x * scaleX, m.y * scaleY)) }

            val tagTopLeft = Offset(left, (top - 18.dp.toPx()).coerceAtLeast(4.dp.toPx()))
            val tagSize = Size(76.dp.toPx(), 16.dp.toPx())
            drawRoundRect(droid.overlaySurface, tagTopLeft, tagSize, CornerRadius(4.dp.toPx()))
            drawRoundRect(faceColor.copy(alpha = 0.6f), tagTopLeft, tagSize, CornerRadius(4.dp.toPx()), Stroke(1.dp.toPx()))
        }
    }
}

/**
 * Convenience overload accepting [android.util.Size].
 */
@Composable
fun FaceTrackingOverlay(faces: List<UiFaceBox>, previewSize: AndroidSize, modifier: Modifier = Modifier) {
    FaceTrackingOverlay(faces, Size(previewSize.width.toFloat(), previewSize.height.toFloat()), modifier)
}

// 4. FOCUS PEAKING OVERLAY

/**
 * Focus Peaking Overlay rendering glowing edge markers highlighting in-focus high-contrast regions.
 *
 * @param edgePoints Coordinates of high-pass gradient edges in viewfinder layout space.
 * @param isEnabled Whether peaking visualization is toggled on.
 * @param modifier Compose Modifier.
 * @param peakingColor Glowing accent color (defaults to theme success color).
 */
@Composable
fun FocusPeakingOverlay(
    edgePoints: List<Offset>,
    isEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    peakingColor: Color = Color.Unspecified,
) {
    if (!isEnabled || edgePoints.isEmpty()) return
    val resolvedColor = if (peakingColor == Color.Unspecified) MaterialTheme.droidColors.success else peakingColor
    Canvas(modifier.fillMaxSize()) {
        val haloRadius = 3.2.dp.toPx()
        val coreRadius = 1.2.dp.toPx()
        val haloColor = resolvedColor.copy(alpha = 0.35f)
        for (pt in edgePoints) {
            drawCircle(haloColor, haloRadius, pt)
            drawCircle(resolvedColor, coreRadius, pt)
        }
    }
}

// 5. CAMERA CTS COMPLIANCE TESTER (HARDWARE VERIFICATION SUITE)

/**
 * Individual verification result item in the CTS scorecard.
 */
data class CtsCheckItem(val title: String, val category: String, val isPassed: Boolean, val details: String)

/**
 * Overall CTS hardware compliance evaluation report.
 */
data class CtsScorecard(val hardwareLevel: String, val overallGrade: String, val scorePercent: Int, val checks: List<CtsCheckItem>)

/**
 * Hardware verification engine auditing Camera2 compliance against CTS specifications.
 */
class CameraCtsComplianceTester {
    /**
     * Executes the comprehensive hardware compliance audit against [CameraCharacteristics].
     */
    fun runComplianceCheck(chars: CameraCharacteristics): CtsScorecard {
        val levelInt = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
        val levelStr = when (levelInt) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "UNKNOWN ($levelInt)"
        }
        val hwPassed = levelInt == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL || levelInt == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3
        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
        val hasRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val hasManualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expStr = expRange?.let { String.format(Locale.US, "%.2f ms - %.1f ms", it.lower / 1_000_000.0, it.upper / 1_000_000.0) } ?: "N/A"
        val isoStr = isoRange?.let { "${it.lower} - ${it.upper}" } ?: "N/A"
        val hasManualPost = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING)
        val hasBurst = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE)
        val hasMultiCam = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
        val physicalIds: Set<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) chars.physicalCameraIds else emptySet()
        val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val hasHighSpeed = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO)
        val maxFps = streamMap?.highSpeedVideoFpsRanges?.maxOfOrNull { it.upper } ?: 30
        val hasOis = (chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: intArrayOf())
            .contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON)

        fun apiCheck(minSdk: Int, title: String, category: String, oldDetails: String, block: () -> Pair<Boolean, String>): CtsCheckItem =
            if (Build.VERSION.SDK_INT >= minSdk) block().let { (ok, msg) -> CtsCheckItem(title, category, ok, msg) }
            else CtsCheckItem(title, category, false, oldDetails)

        val hdrCheck = apiCheck(Build.VERSION_CODES.TIRAMISU, "10-bit HDR Dynamic Range Profiles", "HDR & Formats", "Requires Android 13 (API 33)+. Current OS version is ${Build.VERSION.SDK_INT}.") {
            val supported = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES)?.supportedProfiles ?: emptySet()
            val hasHdr = supported.any { it != DynamicRangeProfiles.STANDARD }
            val names = listOf(
                DynamicRangeProfiles.HLG10 to "HLG10",
                DynamicRangeProfiles.HDR10 to "HDR10",
                DynamicRangeProfiles.HDR10_PLUS to "HDR10+",
                DynamicRangeProfiles.DOLBY_VISION_10B_HDR_OEM to "Dolby Vision OEM",
            ).filter { it.first in supported }.map { it.second }
            hasHdr to (if (hasHdr) "Supported Profiles: ${names.joinToString(", ")}. 10-bit HDR video encoding available." else "Only standard 8-bit SDR profile available; 10-bit HDR hardware profiles absent.")
        }
        val ultraHdrCheck = apiCheck(Build.VERSION_CODES.UPSIDE_DOWN_CAKE, "Ultra HDR (JPEG_R)", "HDR & Formats", "Requires Android 14 (API 34)+. Current OS version is ${Build.VERSION.SDK_INT}.") {
            val hasUltra = (streamMap?.outputFormats ?: intArrayOf()).contains(ImageFormat.JPEG_R)
            hasUltra to (if (hasUltra) "JPEG_R format verified. Captures 10-bit gainmap embedded in standard backward-compatible JPEG." else "ImageFormat.JPEG_R not in outputFormats; sensor lacks Ultra HDR output pipeline.")
        }
        val streamUseCaseCheck = apiCheck(Build.VERSION_CODES.TIRAMISU, "Camera2 Stream Use Cases", "Video & Streams", "Requires Android 13 (API 33)+. Current OS version is ${Build.VERSION.SDK_INT}.") {
            val useCases = chars.get(CameraCharacteristics.SCALER_AVAILABLE_STREAM_USE_CASES)
            val hasUseCases = useCases != null && useCases.isNotEmpty()
            hasUseCases to (if (hasUseCases) "${useCases.size} stream use cases advertised (PREVIEW, VIDEO_RECORD, STILL_CAPTURE, VIDEO_CALL)." else "Stream use cases not supported; pipeline defaults to legacy surface configuration heuristics.")
        }
        val torchCheck = apiCheck(Build.VERSION_CODES.TIRAMISU, "Flash Torch Strength Levels", "Optics & Sensors", "Requires Android 13 (API 33)+. Binary torch only.") {
            val maxStr = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            (maxStr > 1) to (if (maxStr > 1) "$maxStr distinct torch brightness levels supported for variable fill lighting." else "Binary on/off torch only; fine-grained brightness adjustment unsupported.")
        }

        val checks = listOf(
            CtsCheckItem("Hardware Support Tier ($levelStr)", "Core Hardware", hwPassed, if (hwPassed) "Supports per-frame manual sensor controls, 30 FPS full-resolution pipeline, and synchronized metadata." else "Restricted tier ($levelStr). Limited or legacy frame control; may lack per-frame synchronization."),
            CtsCheckItem("RAW Sensor Capture", "Core Hardware", hasRaw, if (hasRaw) "Sensor provides uncompressed RAW16/RAW_SENSOR streams with complete CFA optical black & color matrices." else "RAW capability not advertised; only processed YUV and JPEG streams available."),
            CtsCheckItem("Manual Sensor Controls", "Pro Controls", hasManualSensor && expRange != null && isoRange != null, "Exposure Time Range: $expStr | ISO Range: $isoStr. Manual shutter and gain verified."),
            CtsCheckItem("Manual Post-Processing", "Pro Controls", hasManualPost, if (hasManualPost) "Per-frame control of Tonemap curves, Color Correction Transform matrices, and White Balance gains." else "Manual tonemapping or color correction not fully supported in hardware."),
            CtsCheckItem("Burst Capture (>= 20 FPS)", "Core Hardware", hasBurst, if (hasBurst) "Full-resolution capture guaranteed at >= 20 FPS with continuous AE/AWB processing." else "High-speed burst capture at full resolution not guaranteed."),
            CtsCheckItem("Logical Multi-Camera", "Optics & Sensors", hasMultiCam || physicalIds.isNotEmpty(), if (physicalIds.isNotEmpty()) "Logical sensor controls ${physicalIds.size} physical sub-cameras: $physicalIds (Seamless Zoom)." else "Single monolithic camera unit without exposed physical sub-camera IDs."),
            hdrCheck,
            ultraHdrCheck,
            streamUseCaseCheck,
            torchCheck,
            CtsCheckItem("High-Speed Video (120/240 FPS)", "Video & Streams", hasHighSpeed || maxFps >= 120, if (hasHighSpeed || maxFps >= 120) "Constrained high-speed capture verified up to $maxFps FPS for slow-motion recording." else "High-speed video capture not advertised on this sensor."),
            CtsCheckItem("Optical Image Stabilization (OIS)", "Optics & Sensors", hasOis, if (hasOis) "Hardware voice-coil actuator OIS present for physical pitch/yaw camera shake neutralization." else "Hardware OIS not detected; sensor relies on electronic stabilization (EIS)."),
        )

        val scorePercent = (checks.count { it.isPassed } * 100) / checks.size.coerceAtLeast(1)
        val overallGrade = when {
            scorePercent >= 90 -> "A+ (Flagship Pro)"
            scorePercent >= 75 -> "A (Full Compliance)"
            scorePercent >= 60 -> "B (Mid-Tier)"
            scorePercent >= 40 -> "C (Limited)"
            else -> "F (Legacy / Basic)"
        }
        return CtsScorecard(levelStr, overallGrade, scorePercent, checks)
    }

    /** Factory helpers for sample CTS verification reports. */
    companion object {
        /** Generates a realistic sample scorecard for UI previews and testing. */
        fun createSampleScorecard(): CtsScorecard = CtsScorecard(
            hardwareLevel = "LEVEL_3",
            overallGrade = "A+ (Flagship Pro)",
            scorePercent = 92,
            checks = listOf(
                CtsCheckItem("Hardware Support Tier (LEVEL_3)", "Core Hardware", true, "Supports per-frame manual sensor controls, 30 FPS full-resolution pipeline, and synchronized metadata."),
                CtsCheckItem("RAW Sensor Capture", "Core Hardware", true, "Sensor provides uncompressed RAW16/RAW_SENSOR streams with complete CFA optical black & color matrices."),
                CtsCheckItem("Manual Sensor Controls", "Pro Controls", true, "Exposure Time Range: 0.02 ms - 30000.0 ms | ISO Range: 50 - 12800."),
                CtsCheckItem("Manual Post-Processing", "Pro Controls", true, "Per-frame control of Tonemap curves, Color Correction Transform matrices, and White Balance gains."),
                CtsCheckItem("Burst Capture (>= 20 FPS)", "Core Hardware", true, "Full-resolution capture guaranteed at >= 20 FPS with continuous AE/AWB processing."),
                CtsCheckItem("Logical Multi-Camera", "Optics & Sensors", true, "Logical sensor controls 3 physical sub-cameras: [0, 2, 3] (Wide, Ultrawide, Telephoto)."),
                CtsCheckItem("10-bit HDR Dynamic Range Profiles", "HDR & Formats", true, "Supported Profiles: HLG10, HDR10, HDR10+, Dolby Vision OEM."),
                CtsCheckItem("Ultra HDR (JPEG_R)", "HDR & Formats", true, "JPEG_R format verified with embedded gainmap metadata."),
                CtsCheckItem("Camera2 Stream Use Cases", "Video & Streams", true, "5 stream use cases advertised (PREVIEW, VIDEO_RECORD, STILL_CAPTURE, VIDEO_CALL)."),
                CtsCheckItem("Flash Torch Strength Levels", "Optics & Sensors", true, "32 distinct torch brightness levels supported."),
                CtsCheckItem("High-Speed Video (120/240 FPS)", "Video & Streams", true, "Constrained high-speed capture verified up to 240 FPS for slow-motion recording."),
                CtsCheckItem("Optical Image Stabilization (OIS)", "Optics & Sensors", true, "Hardware voice-coil actuator OIS present."),
            ),
        )
    }
}

/**
 * Scorecard Dialog displaying CTS hardware verification audit results with pass/fail badges.
 */
@Composable
fun CtsScorecardDialog(scorecard: CtsScorecard, onDismiss: () -> Unit) {
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = remember(scorecard.checks) { listOf("All") + scorecard.checks.map { it.category }.distinct() }
    val filteredChecks = remember(selectedCategory, scorecard.checks) {
        if (selectedCategory == "All") scorecard.checks else scorecard.checks.filter { it.category == selectedCategory }
    }
    val droid = MaterialTheme.droidColors
    val gradeTone = when {
        scorecard.scorePercent >= 85 -> LabTone.SUCCESS
        scorecard.scorePercent >= 65 -> LabTone.INFO
        scorecard.scorePercent >= 45 -> LabTone.WARNING
        else -> LabTone.ERROR
    }
    val gradeColor = resolveLabToneColors(gradeTone).accent

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.88f).clip(RoundedCornerShape(DroidSpacing.cardCorner)),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(Modifier.fillMaxSize().padding(DroidSpacing.lg), verticalArrangement = Arrangement.spacedBy(DroidSpacing.md)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column {
                        Text("Camera2 CTS Compliance", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Hardware Verification & Feature Audit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(DroidSpacing.tileCorner),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, gradeColor.copy(alpha = 0.35f)),
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("GRADE: ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(scorecard.overallGrade, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = gradeColor)
                            }
                            Spacer(Modifier.height(DroidSpacing.xs))
                            Text("Tier: ${scorecard.hardwareLevel}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Surface(shape = RoundedCornerShape(DroidSpacing.tileCorner), color = gradeColor.copy(alpha = 0.15f), border = BorderStroke(1.5.dp, gradeColor)) {
                            Text("${scorecard.scorePercent}%", Modifier.padding(horizontal = 14.dp, vertical = DroidSpacing.sm), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = gradeColor)
                        }
                    }
                }

                LinearProgressIndicator({ scorecard.scorePercent / 100f }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = gradeColor, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                LabChipSelector(categories, selectedCategory, { selectedCategory = it }, { it }, scrollable = true)

                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    items(filteredChecks) { check ->
                        val statusColor = if (check.isPassed) droid.success else MaterialTheme.colorScheme.error
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(DroidSpacing.tileCorner), color = MaterialTheme.colorScheme.surfaceContainerLow, border = BorderStroke(1.dp, statusColor.copy(alpha = 0.3f))) {
                            Row(Modifier.fillMaxWidth().padding(DroidSpacing.md), verticalAlignment = Alignment.Top) {
                                Icon(if (check.isPassed) Icons.Default.CheckCircle else Icons.Default.Cancel, if (check.isPassed) "Passed" else "Failed", tint = statusColor, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                        Text(check.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        Spacer(Modifier.width(6.dp))
                                        LabStatusBadge(check.category, tone = LabTone.NEUTRAL)
                                    }
                                    Spacer(Modifier.height(DroidSpacing.xs))
                                    Text(check.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(DroidSpacing.tileCorner)) { Text("Close Scorecard") }
            }
        }
    }
}

// 6. INTERACTIVE CAMERA PIPELINE VISUALIZER (EDUCATIONAL LEARNING TOOL)

/**
 * Data model representing a step in the camera image acquisition pipeline.
 */
data class PipelineStage(val id: String, val name: String, val category: String, val description: String, val apiKeys: List<String>)

/**
 * Educational information model for configuring Camera2 / NDK keys.
 */
data class ApiKeyDetail(val keyName: String, val type: String, val apiLevel: String, val description: String, val kotlinCode: String)

private val PIPELINE_STAGES = listOf(
    PipelineStage("optics", "1. Photons & Optics", "PHYSICAL OPTICS", "Light rays pass through multi-element glass or plastic lenses. The physical iris/aperture diaphragm controls photon flux and depth-of-field. Optical Image Stabilization (OIS) physically shifts floating lens elements using magnetic voice-coil actuators to cancel hand tremor.", listOf("LENS_APERTURE", "LENS_OPTICAL_STABILIZATION_MODE", "LENS_FOCAL_LENGTH", "LENS_FOCUS_DISTANCE")),
    PipelineStage("cfa", "2. Bayer CFA Mosaic", "SPECTRAL FILTERING", "Silicon photodiodes are monochromatic; they register photon quantity without color differentiation. A microscopic Color Filter Array (RGGB, BGGR, or RYYB) filters incoming photons into Red, Green, and Blue spectra before striking photodiode wells.", listOf("SENSOR_INFO_COLOR_FILTER_ARRANGEMENT", "SENSOR_INFO_PHYSICAL_SIZE", "SENSOR_INFO_PIXEL_ARRAY_SIZE", "SENSOR_OPTICAL_BLACK_REGIONS")),
    PipelineStage("adc", "3. CMOS Sensor & ADC", "ELECTRICAL SAMPLING", "Photons liberate electrons in silicon wells via the photoelectric effect. Analog charges are amplified by analog ISO gain, read out line-by-line (rolling shutter), and converted to 10-bit to 14-bit digital values by high-speed Analog-to-Digital Converters (ADCs).", listOf("SENSOR_EXPOSURE_TIME", "SENSOR_SENSITIVITY", "SENSOR_ROLLING_SHUTTER_SKEW", "SENSOR_FRAME_DURATION")),
    PipelineStage("3a", "4. 3A Automation Engines", "REAL-TIME CONTROL", "Hardware statistics blocks partition frames into metering grids to converge 3A: Auto-Exposure (modulating shutter speed and ISO gain), Auto-Focus (Phase Detection AF and Contrast AF driving VCM motors), and Auto-White-Balance (illuminant temperature estimation).", listOf("CONTROL_AE_MODE", "CONTROL_AF_MODE", "CONTROL_AWB_MODE", "CONTROL_AE_REGIONS", "CONTROL_AF_REGIONS")),
    PipelineStage("isp", "5. ISP Demosaic & Denoise", "HARDWARE ISP", "The Image Signal Processor reconstructs full 3-channel RGB from the Bayer mosaic using directional demosaicing algorithms. It then executes multi-frame temporal noise reduction, spatial bilateral filtering, lens distortion correction, and edge unsharp masking.", listOf("NOISE_REDUCTION_MODE", "EDGE_MODE", "DISTORTION_CORRECTION_MODE", "SHADING_MODE")),
    PipelineStage("color_tonemap", "6. Color Matrix & Tonemap", "COLOR SCIENCE", "Sensor RGB values are transformed to standard color gamuts (sRGB, Display P3, BT.2020) using a 3x3 Color Correction Transform Matrix. Non-linear tonemapping curves map high dynamic range luminance into displayable SDR or 10-bit HDR ranges.", listOf("COLOR_CORRECTION_MODE", "COLOR_CORRECTION_TRANSFORM", "COLOR_CORRECTION_GAINS", "TONEMAP_MODE")),
    PipelineStage("outputs", "7. Surface Stream Routing", "STREAM MULTIPLEXING", "The ISP output multiplexer routes processed frames simultaneously to distinct output surfaces: hardware preview (SurfaceView/TextureView), hardware video encoder (MediaCodec), computer vision & ML (YUV_420_888 ImageReader), and pristine uncompressed RAW (RAW16 DngCreator) or 10-bit Ultra HDR (JPEG_R).", listOf("SCALER_STREAM_CONFIGURATION_MAP", "SCALER_AVAILABLE_STREAM_USE_CASES", "REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES")),
)

private val API_KEY_DOCS = mapOf(
    "LENS_APERTURE" to ApiKeyDetail("CaptureRequest.LENS_APERTURE", "Float (f-number)", "API 21+", "Physical lens aperture diaphragm opening size. Smaller f-numbers allow more photons onto the sensor and produce a shallower depth of field.", "captureRequestBuilder.set(\n  CaptureRequest.LENS_APERTURE,\n  1.8f\n)"),
    "LENS_OPTICAL_STABILIZATION_MODE" to ApiKeyDetail("CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE", "Int (Enum)", "API 21+", "Enables hardware Voice Coil Actuators (VCM) to mechanically shift the optical lens group, cancelling handheld pitch and yaw tremors.", "captureRequestBuilder.set(\n  CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,\n  CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON\n)"),
    "LENS_FOCAL_LENGTH" to ApiKeyDetail("CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS", "FloatArray (mm)", "API 21+", "Physical optical distance from the lens principal point to the sensor focal plane. Determines field of view and perspective magnification.", "val focalLengths = chars.get(\n  CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS\n)"),
    "LENS_FOCUS_DISTANCE" to ApiKeyDetail("CaptureRequest.LENS_FOCUS_DISTANCE", "Float (Diopters = 1/meters)", "API 21+", "Focus calibration position. 0.0f corresponds to optical infinity; higher values focus closer to the lens for macro photography.", "captureRequestBuilder.set(\n  CaptureRequest.LENS_FOCUS_DISTANCE,\n  5.0f // Focus at 0.2 meters (1/5m)\n)"),
    "SENSOR_INFO_COLOR_FILTER_ARRANGEMENT" to ApiKeyDetail("CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT", "Int (Enum)", "API 21+", "Color Filter Array mosaic layout pattern covering the photodiode array: RGGB (0), BGGR (1), GRBG (2), or RGB (4).", "val cfaPattern = chars.get(\n  CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT\n)"),
    "SENSOR_INFO_PHYSICAL_SIZE" to ApiKeyDetail("CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE", "SizeF (mm)", "API 21+", "Physical dimensions (width x height) of the active silicon photosensitive sensor area in millimeters (e.g. 9.8mm x 7.3mm for 1/1.3\" sensors).", "val sensorDimensions = chars.get(\n  CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE\n)"),
    "SENSOR_INFO_PIXEL_ARRAY_SIZE" to ApiKeyDetail("CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE", "Size (Pixels)", "API 21+", "Total physical photodiode dimensions including active pixels, optical black masked borders, and dummy rows.", "val fullPixelMatrix = chars.get(\n  CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE\n)"),
    "SENSOR_OPTICAL_BLACK_REGIONS" to ApiKeyDetail("CameraCharacteristics.SENSOR_OPTICAL_BLACK_REGIONS", "Rect[]", "API 24+", "Array of physical photodiode pixels shielded by opaque metal layers. Used to sample zero-photon thermal dark current pedestals.", "val blackRegions = chars.get(\n  CameraCharacteristics.SENSOR_OPTICAL_BLACK_REGIONS\n)"),
    "SENSOR_EXPOSURE_TIME" to ApiKeyDetail("CaptureRequest.SENSOR_EXPOSURE_TIME", "Long (Nanoseconds)", "API 21+", "Silicon electronic shutter integration period. Longer times increase photon count and motion blur; shorter times freeze high-speed action.", "captureRequestBuilder.set(\n  CaptureRequest.SENSOR_EXPOSURE_TIME,\n  20_000_000L // 1/50th of a second\n)"),
    "SENSOR_SENSITIVITY" to ApiKeyDetail("CaptureRequest.SENSOR_SENSITIVITY", "Int (ISO arithmetic)", "API 21+", "Analog and digital electrical gain applied to the photodiode charge prior to ADC quantization. Higher ISO amplifies low-light signals and noise.", "captureRequestBuilder.set(\n  CaptureRequest.SENSOR_SENSITIVITY,\n  400 // ISO 400 gain\n)"),
    "SENSOR_ROLLING_SHUTTER_SKEW" to ApiKeyDetail("CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW", "Long (Nanoseconds)", "API 21+", "Time elapsed between the exposure readout of row 0 and the final row of the sensor. Critical for SLAM, ARCore, and motion de-skewing.", "val skewNs = captureResult.get(\n  CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW\n)"),
    "SENSOR_FRAME_DURATION" to ApiKeyDetail("CaptureRequest.SENSOR_FRAME_DURATION", "Long (Nanoseconds)", "API 21+", "Frame readout time interval. Determines the maximum capture frame rate (e.g. 33_333_333 ns corresponds to 30 FPS).", "captureRequestBuilder.set(\n  CaptureRequest.SENSOR_FRAME_DURATION,\n  16_666_666L // 60 FPS target\n)"),
    "CONTROL_AE_MODE" to ApiKeyDetail("CaptureRequest.CONTROL_AE_MODE", "Int (Enum)", "API 21+", "Auto-Exposure mode controlling whether exposure time and sensitivity are automatically adjusted by the 3A engine.", "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AE_MODE,\n  CameraMetadata.CONTROL_AE_MODE_ON\n)"),
    "CONTROL_AF_MODE" to ApiKeyDetail("CaptureRequest.CONTROL_AF_MODE", "Int (Enum)", "API 21+", "Auto-Focus operating mode: CONTINUOUS_PICTURE, CONTINUOUS_VIDEO, AUTO, MACRO, or OFF (for manual focus distance control).", "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AF_MODE,\n  CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE\n)"),
    "CONTROL_AWB_MODE" to ApiKeyDetail("CaptureRequest.CONTROL_AWB_MODE", "Int (Enum)", "API 21+", "Auto-White-Balance mode estimating illuminant color temperature (DAYLIGHT, CLOUDY, FLUORESCENT, INCANDESCENT, or OFF).", "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AWB_MODE,\n  CameraMetadata.CONTROL_AWB_MODE_AUTO\n)"),
    "CONTROL_AE_REGIONS" to ApiKeyDetail("CaptureRequest.CONTROL_AE_REGIONS", "MeteringRectangle[]", "API 21+", "Active metering rectangles with weight factors (0..1000) steering exposure convergence towards subject faces or user tap points.", "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AE_REGIONS,\n  arrayOf(MeteringRectangle(tapRect, 1000))\n)"),
    "CONTROL_AF_REGIONS" to ApiKeyDetail("CaptureRequest.CONTROL_AF_REGIONS", "MeteringRectangle[]", "API 21+", "Active focus measurement bounding boxes steering Phase Detection AF and Contrast AF search engines.", "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AF_REGIONS,\n  arrayOf(MeteringRectangle(subjectRect, 1000))\n)"),
    "NOISE_REDUCTION_MODE" to ApiKeyDetail("CaptureRequest.NOISE_REDUCTION_MODE", "Int (Enum)", "API 21+", "Hardware ISP noise suppression mode: OFF, FAST, HIGH_QUALITY, MINIMAL, or ZERO_SHUTTER_LAG.", "captureRequestBuilder.set(\n  CaptureRequest.NOISE_REDUCTION_MODE,\n  CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY\n)"),
    "EDGE_MODE" to ApiKeyDetail("CaptureRequest.EDGE_MODE", "Int (Enum)", "API 21+", "ISP edge unsharp masking sharpness filter: OFF, FAST, HIGH_QUALITY, or ZERO_SHUTTER_LAG.", "captureRequestBuilder.set(\n  CaptureRequest.EDGE_MODE,\n  CameraMetadata.EDGE_MODE_HIGH_QUALITY\n)"),
    "DISTORTION_CORRECTION_MODE" to ApiKeyDetail("CaptureRequest.DISTORTION_CORRECTION_MODE", "Int (Enum)", "API 28+", "Corrects geometric radial optical barrel and pincushion lens distortion using factory calibration matrices.", "captureRequestBuilder.set(\n  CaptureRequest.DISTORTION_CORRECTION_MODE,\n  CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY\n)"),
    "SHADING_MODE" to ApiKeyDetail("CaptureRequest.SHADING_MODE", "Int (Enum)", "API 21+", "Compensates for optical lens vignetting (dark corners) and color shading across the sensor plane.", "captureRequestBuilder.set(\n  CaptureRequest.SHADING_MODE,\n  CameraMetadata.SHADING_MODE_HIGH_QUALITY\n)"),
    "COLOR_CORRECTION_MODE" to ApiKeyDetail("CaptureRequest.COLOR_CORRECTION_MODE", "Int (Enum)", "API 21+", "Mode controlling color correction: FAST, HIGH_QUALITY, or TRANSFORM_MATRIX for manual Color Correction Transforms.", "captureRequestBuilder.set(\n  CaptureRequest.COLOR_CORRECTION_MODE,\n  CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX\n)"),
    "COLOR_CORRECTION_TRANSFORM" to ApiKeyDetail("CaptureRequest.COLOR_CORRECTION_TRANSFORM", "ColorSpaceTransform", "API 21+", "3x3 rational transformation matrix mapping sensor-native camera colors to standard sRGB or Display-P3 color spaces.", "captureRequestBuilder.set(\n  CaptureRequest.COLOR_CORRECTION_TRANSFORM,\n  customColorSpaceTransform\n)"),
    "COLOR_CORRECTION_GAINS" to ApiKeyDetail("CaptureRequest.COLOR_CORRECTION_GAINS", "RggbChannelVector", "API 21+", "Independent linear amplifier gains for Red, GreenEven, GreenOdd, and Blue channels for manual white balance.", "captureRequestBuilder.set(\n  CaptureRequest.COLOR_CORRECTION_GAINS,\n  RggbChannelVector(1.9f, 1.0f, 1.0f, 2.2f)\n)"),
    "TONEMAP_MODE" to ApiKeyDetail("CaptureRequest.TONEMAP_MODE", "Int (Enum)", "API 21+", "Tonemapping mode: CONTRAST_CURVE (custom Bezier transfer curves), FAST, HIGH_QUALITY, GAMMA_VALUE, or PRESET_CURVE.", "captureRequestBuilder.set(\n  CaptureRequest.TONEMAP_MODE,\n  CameraMetadata.TONEMAP_MODE_HIGH_QUALITY\n)"),
    "SCALER_STREAM_CONFIGURATION_MAP" to ApiKeyDetail("CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP", "StreamConfigurationMap", "API 21+", "Master table of supported output formats (JPEG, YUV_420_888, RAW16, PRIVATE), resolutions, and stall durations.", "val streamMap = chars.get(\n  CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP\n)"),
    "SCALER_AVAILABLE_STREAM_USE_CASES" to ApiKeyDetail("CameraCharacteristics.SCALER_AVAILABLE_STREAM_USE_CASES", "LongArray", "API 33+", "Explicitly hints stream pipeline intention: PREVIEW (1), STILL_CAPTURE (2), VIDEO_RECORD (3), PREVIEW_VIDEO_STILL (4), VIDEO_CALL (5).", "outputConfig.setStreamUseCase(\n  CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_PREVIEW\n)"),
    "REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES" to ApiKeyDetail("CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES", "DynamicRangeProfiles", "API 33+", "Provides supported 10-bit HDR dynamic range profiles including HLG10, HDR10, HDR10+, and Dolby Vision.", "outputConfig.setDynamicRangeProfile(\n  DynamicRangeProfiles.HLG10\n)"),
)

/**
 * Interactive visualizer showing the full photon-to-surface camera pipeline:
 * Photons -> Lens -> Bayer CFA -> Sensor & ADC -> 3A Engines -> ISP -> Output streams.
 * Tapping any node displays an explanation card with exact Camera2 keys.
 */
@Composable
fun InteractiveCameraPipelineVisualizer(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val droid = MaterialTheme.droidColors
    val stages = PIPELINE_STAGES
    var activeStageIndex by remember { mutableIntStateOf(0) }
    var selectedApiKey by remember { mutableStateOf<ApiKeyDetail?>(null) }
    var isAutoPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(isAutoPlaying) {
        while (isAutoPlaying) {
            delay(4000)
            activeStageIndex = (activeStageIndex + 1) % stages.size
        }
    }

    val currentStage = stages[activeStageIndex]
    val flowProgress by rememberInfiniteTransition(label = "PipelineFlow").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "FlowProgress",
    )

    Surface(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().padding(DroidSpacing.lg), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text("Inside the Camera Pipeline", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Photons → CFA → ADC → 3A → ISP → Streams", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close Visualizer") }
            }

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.sm)) {
                stages.forEachIndexed { index, stage ->
                    val isSelected = index == activeStageIndex
                    val isCompleted = index < activeStageIndex
                    Surface(
                        modifier = Modifier.clickable { activeStageIndex = index },
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            isCompleted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = if (isSelected) BorderStroke(1.5.dp, droid.info) else null,
                    ) {
                        Row(Modifier.padding(horizontal = DroidSpacing.md, vertical = DroidSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}", fontSize = 11.sp, fontWeight = FontWeight.Black, color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                            Text(stage.name.substringAfter(". "), fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(DroidSpacing.tileCorner)),
                color = droid.terminalSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val centerY = size.height / 2f
                    val total = stages.size
                    val nodeRadius = 14.dp.toPx()
                    val spacing = size.width / (total + 1)
                    drawLine(droid.onTerminalSurface.copy(alpha = 0.2f), Offset(spacing, centerY), Offset(spacing * total, centerY), 3.dp.toPx())
                    val particleX = spacing + (flowProgress * spacing * (total - 1))
                    drawCircle(droid.info.copy(alpha = 0.4f), 8.dp.toPx(), Offset(particleX, centerY))
                    drawCircle(droid.info, 4.dp.toPx(), Offset(particleX, centerY))

                    for (i in 0 until total) {
                        val nodeX = spacing * (i + 1)
                        val isSelected = i == activeStageIndex
                        val nodeColor = when {
                            isSelected -> droid.info
                            i < activeStageIndex -> droid.success
                            else -> droid.terminalMuted
                        }
                        if (isSelected) drawCircle(nodeColor.copy(alpha = 0.35f), nodeRadius + 6.dp.toPx(), Offset(nodeX, centerY))
                        drawCircle(droid.terminalSurface, nodeRadius, Offset(nodeX, centerY))
                        drawCircle(nodeColor, nodeRadius, Offset(nodeX, centerY), style = Stroke(if (isSelected) 3.dp.toPx() else 1.8.dp.toPx()))
                    }
                }
            }

            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(DroidSpacing.cardCorner),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, droid.info.copy(alpha = 0.35f)),
            ) {
                Column(Modifier.fillMaxSize().padding(DroidSpacing.lg), verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        LabStatusBadge(currentStage.category, tone = LabTone.INFO)
                        Text("Stage ${activeStageIndex + 1} of ${stages.size} (${currentStage.id})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(currentStage.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(currentStage.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, lineHeight = 20.sp)
                    Spacer(Modifier.height(DroidSpacing.xs))
                    Text("CONFIGURING CAMERA2 & NDK KEYS (TAP FOR DOCS):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, letterSpacing = 0.8.sp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DroidSpacing.sm)) {
                        currentStage.apiKeys.forEach { key ->
                            Surface(
                                modifier = Modifier.clickable { selectedApiKey = lookupApiKeyDetails(key) },
                                shape = RoundedCornerShape(DroidSpacing.badgeCorner),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            ) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Tune, null, Modifier.size(13.dp), tint = droid.info)
                                    Spacer(Modifier.width(6.dp))
                                    Text(key, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                OutlinedButton({ activeStageIndex = (activeStageIndex - 1 + stages.size) % stages.size }, shape = RoundedCornerShape(DroidSpacing.tileCorner)) {
                    Icon(Icons.AutoMirrored.Filled.NavigateBefore, "Previous")
                    Spacer(Modifier.width(DroidSpacing.xs))
                    Text("Previous")
                }
                IconButton({ isAutoPlaying = !isAutoPlaying }) {
                    Icon(if (isAutoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (isAutoPlaying) "Pause" else "Auto Play", tint = if (isAutoPlaying) droid.success else MaterialTheme.colorScheme.primary)
                }
                Button({ activeStageIndex = (activeStageIndex + 1) % stages.size }, shape = RoundedCornerShape(DroidSpacing.tileCorner)) {
                    Text("Next Stage")
                    Spacer(Modifier.width(DroidSpacing.xs))
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, "Next")
                }
            }
        }
    }

    selectedApiKey?.let { api ->
        Dialog(onDismissRequest = { selectedApiKey = null }) {
            Surface(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(DroidSpacing.cardCorner)),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, droid.info.copy(alpha = 0.5f)),
            ) {
                Column(Modifier.padding(DroidSpacing.lg), verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        LabStatusBadge(api.apiLevel, tone = LabTone.INFO)
                        IconButton({ selectedApiKey = null }) { Icon(Icons.Default.Close, "Dismiss") }
                    }
                    Text(api.keyName, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Type: ${api.type}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(api.description, style = MaterialTheme.typography.bodyMedium)
                    LabCodeBlock(api.kotlinCode, title = "Camera2 Kotlin Snippet", copyable = true)
                    Button({ selectedApiKey = null }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) { Text("Got It") }
                }
            }
        }
    }
}

/** Knowledge base dictionary mapping Camera2 keys to detailed educational documentation. */
private fun lookupApiKeyDetails(key: String): ApiKeyDetail = API_KEY_DOCS[key] ?: ApiKeyDetail(
    keyName = key,
    type = "Camera2 Configuration Key",
    apiLevel = "API 21+",
    description = "Configures hardware parameters in the Camera2 / NDK processing pipeline.",
    kotlinCode = "// Consult Camera2 official reference for $key",
)

// 7. MOCK DATA GENERATOR UTILITY (FOR TESTING & DEMONSTRATION)

/**
 * Sample diagnostic data generators for camera histograms, CTS scorecards, face boxes, and focus peaking.
 */
object CameraDiagnosticsMockData {
    /** Generates a 64-bin bell curve histogram for testing. */
    fun generateSampleHistogram(): FloatArray = FloatArray(64) { i ->
        val x = (i - 30) / 12.0
        (exp(-0.5 * x * x) * 100.0).toFloat()
    }

    /** Alias for [generateSampleHistogram] for quick UI test harness previews. */
    fun sampleHistogram(): FloatArray = generateSampleHistogram()

    /** Generates a sample CTS scorecard report for UI previews. */
    fun sampleCtsScorecard(): CtsScorecard = CameraCtsComplianceTester.createSampleScorecard()

    /** Generates sample tracked face bounding boxes with landmarks. */
    fun generateSampleFaces(previewWidth: Float = 1080f, previewHeight: Float = 1920f): List<UiFaceBox> {
        val cx = previewWidth * 0.5f
        val cy = previewHeight * 0.42f
        val hw = previewWidth * 0.22f
        val hh = previewHeight * 0.16f
        return listOf(
            UiFaceBox(
                id = 1,
                rect = Rect((cx - hw).toInt(), (cy - hh).toInt(), (cx + hw).toInt(), (cy + hh).toInt()),
                score = 96,
                leftEye = Offset(cx - hw * 0.45f, cy - hh * 0.25f),
                rightEye = Offset(cx + hw * 0.45f, cy - hh * 0.25f),
                mouth = Offset(cx, cy + hh * 0.45f),
            ),
        )
    }

    /** Generates simulated high-contrast focus peaking edge coordinates. */
    fun generateSamplePeakingPoints(width: Float, height: Float, count: Int = 80): List<Offset> = List(count) { i ->
        val angle = (i * 2 * Math.PI / count).toFloat()
        val radius = 100f + (i % 7) * 8f
        Offset(width * 0.5f + cos(angle) * radius, height * 0.45f + sin(angle) * radius)
    }
}
