package com.example.droidsample.ui.camera

import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.StreamConfigurationMap
import android.os.Build
import android.util.Range
import android.util.Size as AndroidSize
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// ======================================================================================
// 1. LIVE HISTOGRAM OVERLAY
// ======================================================================================

/**
 * Live 64-bin Histogram Overlay rendering a smooth cubic-bezier curve representing
 * shadow, midtone, and highlight distributions across the image frame.
 *
 * @param histogramData Array of normalized or raw bucket heights (typically 64 bins).
 * @param modifier Compose Modifier applied to the outer container.
 * @param channelColor Accent color for the gradient fill and indicator.
 * @param title Header title (e.g., "LUMINANCE", "RGB", "RED", "GREEN", "BLUE").
 */
@Composable
fun LiveHistogramOverlay(
    histogramData: FloatArray,
    modifier: Modifier = Modifier,
    channelColor: Color = Color(0xFF00E5FF),
    title: String = "LUMINANCE"
) {
    Surface(
        modifier = modifier
            .wrapContentSize()
            .clip(RoundedCornerShape(12.dp)),
        color = Color.Black.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header: Channel Name and Active Indicator Dot
            Row(
                modifier = Modifier.width(180.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.uppercase(),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(channelColor)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Canvas Area Chart
            Canvas(
                modifier = Modifier.size(width = 180.dp, height = 68.dp)
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height

                // Draw background grid lines at 25% (Shadows), 50% (Midtone), 75% (Highlights)
                val gridColor = Color.White.copy(alpha = 0.12f)
                val stroke1px = 1.dp.toPx()
                drawLine(gridColor, Offset(canvasWidth * 0.25f, 0f), Offset(canvasWidth * 0.25f, canvasHeight), strokeWidth = stroke1px)
                drawLine(gridColor, Offset(canvasWidth * 0.50f, 0f), Offset(canvasWidth * 0.50f, canvasHeight), strokeWidth = stroke1px)
                drawLine(gridColor, Offset(canvasWidth * 0.75f, 0f), Offset(canvasWidth * 0.75f, canvasHeight), strokeWidth = stroke1px)
                drawLine(gridColor, Offset(0f, canvasHeight * 0.50f), Offset(canvasWidth, canvasHeight * 0.50f), strokeWidth = stroke1px)

                if (histogramData.isEmpty()) return@Canvas

                // Sample up to 64 bins
                val binCount = histogramData.size.coerceAtMost(64)
                val maxVal = histogramData.take(binCount).maxOrNull()?.coerceAtLeast(0.0001f) ?: 1f
                val stepX = canvasWidth / (binCount - 1).coerceAtLeast(1)

                val points = ArrayList<Offset>(binCount)
                for (i in 0 until binCount) {
                    val normY = (histogramData[i] / maxVal).coerceIn(0f, 1f)
                    val x = i * stepX
                    val y = canvasHeight - (normY * (canvasHeight - 4.dp.toPx())) - 2.dp.toPx()
                    points.add(Offset(x, y))
                }

                if (points.isNotEmpty()) {
                    // Build smooth cubic Bezier curve across points
                    val strokePath = Path().apply {
                        moveTo(points[0].x, points[0].y)
                        for (i in 1 until points.size) {
                            val prev = points[i - 1]
                            val curr = points[i]
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }

                    // Fill path closed along the bottom baseline
                    val fillPath = Path().apply {
                        addPath(strokePath)
                        lineTo(canvasWidth, canvasHeight)
                        lineTo(0f, canvasHeight)
                        close()
                    }

                    // Draw translucent gradient under the curve
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                channelColor.copy(alpha = 0.55f),
                                channelColor.copy(alpha = 0.05f)
                            ),
                            startY = 0f,
                            endY = canvasHeight
                        )
                    )

                    // Draw top stroke line
                    drawPath(
                        path = strokePath,
                        color = Color.White,
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Shadow Clipping Warning (Black point blowout)
                if ((histogramData[0] / maxVal) > 0.88f) {
                    drawCircle(
                        color = Color(0xFFFF5252),
                        radius = 2.5.dp.toPx(),
                        center = Offset(3.dp.toPx(), canvasHeight - 4.dp.toPx())
                    )
                }

                // Highlight Clipping Warning (White point blowout)
                if ((histogramData[binCount - 1] / maxVal) > 0.88f) {
                    drawCircle(
                        color = Color(0xFFFF5252),
                        radius = 2.5.dp.toPx(),
                        center = Offset(canvasWidth - 3.dp.toPx(), 4.dp.toPx())
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Sub-axis labels
            Row(
                modifier = Modifier.width(180.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("0 (SHADOW)", color = Color.Gray, fontSize = 7.5.sp)
                Text("18% MID", color = Color.Gray, fontSize = 7.5.sp)
                Text("255 (HL)", color = Color.Gray, fontSize = 7.5.sp)
            }
        }
    }
}

// ======================================================================================
// 2. HORIZON LEVEL INDICATOR (VIRTUAL GIMBAL)
// ======================================================================================

/**
 * Virtual Gimbal Horizon Level Indicator utilizing roll and pitch tilt angles.
 * When the angle is aligned within ±1.0°, lines snap to vibrant neon green and indicate "LEVEL".
 *
 * @param rollDegrees Camera roll angle in degrees (negative = left roll, positive = right roll).
 * @param pitchDegrees Camera pitch tilt angle in degrees (negative = tilted down, positive = tilted up).
 * @param modifier Compose Modifier.
 */
@Composable
fun HorizonLevelIndicator(
    rollDegrees: Float,
    pitchDegrees: Float,
    modifier: Modifier = Modifier
) {
    // Both axes within +/- 1.0 degree constitutes calibrated level
    val isLevel = kotlin.math.abs(rollDegrees) <= 1.0f && kotlin.math.abs(pitchDegrees) <= 1.0f

    val accentColor = if (isLevel) Color(0xFF00FF66) else Color(0xFFFFD600)
    val glowColor = accentColor.copy(alpha = 0.35f)

    // Pulse animation when level is achieved
    val infiniteTransition = rememberInfiniteTransition(label = "HorizonLevelPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseAlpha"
    )

    Box(
        modifier = modifier.size(240.dp, 200.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasCenter = center
            val w = size.width
            val h = size.height

            // 1. Draw central fixed reference reticle (HUD aircraft wings)
            val reticleColor = Color.White.copy(alpha = 0.45f)
            val strokeThick = 2.dp.toPx()
            val strokeThin = 1.dp.toPx()

            // Left & Right fixed wing bars
            drawLine(reticleColor, Offset(w * 0.14f, canvasCenter.y), Offset(w * 0.34f, canvasCenter.y), strokeWidth = strokeThick)
            drawLine(reticleColor, Offset(w * 0.66f, canvasCenter.y), Offset(w * 0.86f, canvasCenter.y), strokeWidth = strokeThick)
            // Downward tick marks on wings
            drawLine(reticleColor, Offset(w * 0.34f, canvasCenter.y), Offset(w * 0.34f, canvasCenter.y + 7.dp.toPx()), strokeWidth = strokeThick)
            drawLine(reticleColor, Offset(w * 0.66f, canvasCenter.y), Offset(w * 0.66f, canvasCenter.y + 7.dp.toPx()), strokeWidth = strokeThick)

            // Center target reticle circle
            drawCircle(
                color = reticleColor,
                radius = 12.dp.toPx(),
                center = canvasCenter,
                style = Stroke(width = strokeThin)
            )

            // 2. Draw dynamic horizon bar (rotates with roll, shifts with pitch)
            val pitchPxPerDegree = 2.2.dp.toPx()
            val pitchOffset = (pitchDegrees * pitchPxPerDegree).coerceIn(-h * 0.35f, h * 0.35f)

            rotate(degrees = -rollDegrees, pivot = canvasCenter) {
                val horizonY = canvasCenter.y + pitchOffset

                // Outer glow line
                drawLine(
                    color = if (isLevel) accentColor.copy(alpha = pulseAlpha) else glowColor,
                    start = Offset(w * 0.08f, horizonY),
                    end = Offset(w * 0.92f, horizonY),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Crisp horizon core line
                drawLine(
                    color = accentColor,
                    start = Offset(w * 0.10f, horizonY),
                    end = Offset(w * 0.90f, horizonY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Pitch ladder rungs (+5° above, -5° below)
                val rungLen = 22.dp.toPx()
                val rungSpacing = 5f * pitchPxPerDegree
                drawLine(
                    color = accentColor.copy(alpha = 0.5f),
                    start = Offset(canvasCenter.x - rungLen / 2, horizonY - rungSpacing),
                    end = Offset(canvasCenter.x + rungLen / 2, horizonY - rungSpacing),
                    strokeWidth = strokeThin
                )
                drawLine(
                    color = accentColor.copy(alpha = 0.5f),
                    start = Offset(canvasCenter.x - rungLen / 2, horizonY + rungSpacing),
                    end = Offset(canvasCenter.x + rungLen / 2, horizonY + rungSpacing),
                    strokeWidth = strokeThin
                )

                // Gimbal center alignment dot
                drawCircle(
                    color = accentColor,
                    radius = if (isLevel) 4.5.dp.toPx() else 3.2.dp.toPx(),
                    center = Offset(canvasCenter.x, horizonY)
                )
            }
        }

        // 3. Status Readout Pill at Bottom
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.Black.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, if (isLevel) accentColor else Color.White.copy(alpha = 0.22f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (isLevel) {
                    Text(
                        text = "LEVEL  0.0°",
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                } else {
                    Text(
                        text = String.format("ROLL %+.1f°  •  PITCH %+.1f°", rollDegrees, pitchDegrees),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

// ======================================================================================
// 3. FACE TRACKING OVERLAY
// ======================================================================================

/**
 * Data model representing a tracked face box and its facial landmarks.
 *
 * @param id Unique tracking ID.
 * @param rect Bounding box in camera sensor coordinates.
 * @param score Confidence score (1..100).
 * @param leftEye Coordinate of the left eye landmark.
 * @param rightEye Coordinate of the right eye landmark.
 * @param mouth Coordinate of the mouth landmark.
 */
data class UiFaceBox(
    val id: Int,
    val rect: Rect,
    val score: Int,
    val leftEye: Offset? = null,
    val rightEye: Offset? = null,
    val mouth: Offset? = null
) {
    constructor(
        id: Int,
        composeRect: androidx.compose.ui.geometry.Rect,
        score: Int,
        leftEye: Offset? = null,
        rightEye: Offset? = null,
        mouth: Offset? = null
    ) : this(
        id = id,
        rect = Rect(
            composeRect.left.toInt(),
            composeRect.top.toInt(),
            composeRect.right.toInt(),
            composeRect.bottom.toInt()
        ),
        score = score,
        leftEye = leftEye,
        rightEye = rightEye,
        mouth = mouth
    )

    fun toComposeRect(): androidx.compose.ui.geometry.Rect =
        androidx.compose.ui.geometry.Rect(
            rect.left.toFloat(),
            rect.top.toFloat(),
            rect.right.toFloat(),
            rect.bottom.toFloat()
        )
}

/**
 * Viewfinder face tracking overlay scaling sensor active array coordinates to Compose layout.
 * Renders animated targeting corner brackets, confidence badges, and eye/mouth landmark dots.
 */
@Composable
fun FaceTrackingOverlay(
    faces: List<UiFaceBox>,
    previewSize: Size,
    modifier: Modifier = Modifier
) {
    if (faces.isEmpty()) return

    val infiniteTransition = rememberInfiniteTransition(label = "FaceTrackingAnim")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.75f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseAlpha"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val srcW = if (previewSize.width > 0f) previewSize.width else size.width
        val srcH = if (previewSize.height > 0f) previewSize.height else size.height
        val scaleX = size.width / srcW
        val scaleY = size.height / srcH

        for (face in faces) {
            val left = (face.rect.left * scaleX).coerceIn(0f, size.width)
            val top = (face.rect.top * scaleY).coerceIn(0f, size.height)
            val right = (face.rect.right * scaleX).coerceIn(0f, size.width)
            val bottom = (face.rect.bottom * scaleY).coerceIn(0f, size.height)
            val boxW = (right - left).coerceAtLeast(18.dp.toPx())
            val boxH = (bottom - top).coerceAtLeast(18.dp.toPx())

            val faceColor = if (face.score >= 75) Color(0xFF00E5FF) else Color(0xFFFFD600)
            val cornerLen = (boxW * 0.22f).coerceIn(8.dp.toPx(), 26.dp.toPx())
            val strokePx = 2.2.dp.toPx()

            // 1. Draw glowing corner brackets
            // Top-Left
            drawLine(faceColor, Offset(left, top), Offset(left + cornerLen, top), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(faceColor, Offset(left, top), Offset(left, top + cornerLen), strokeWidth = strokePx, cap = StrokeCap.Round)

            // Top-Right
            drawLine(faceColor, Offset(right - cornerLen, top), Offset(right, top), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(faceColor, Offset(right, top), Offset(right, top + cornerLen), strokeWidth = strokePx, cap = StrokeCap.Round)

            // Bottom-Left
            drawLine(faceColor, Offset(left, bottom - cornerLen), Offset(left, bottom), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(faceColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeWidth = strokePx, cap = StrokeCap.Round)

            // Bottom-Right
            drawLine(faceColor, Offset(right - cornerLen, bottom), Offset(right, bottom), strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(faceColor, Offset(right, bottom - cornerLen), Offset(right, bottom), strokeWidth = strokePx, cap = StrokeCap.Round)

            // Subtle bounding box border
            drawRoundRect(
                color = faceColor.copy(alpha = 0.22f * pulseAlpha),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )

            // 2. Draw landmarks
            face.leftEye?.let { eye ->
                val eyeOffset = Offset(eye.x * scaleX, eye.y * scaleY)
                drawCircle(color = faceColor, radius = 3.dp.toPx(), center = eyeOffset)
                drawCircle(color = faceColor.copy(alpha = 0.45f), radius = 6.dp.toPx(), center = eyeOffset, style = Stroke(1.dp.toPx()))
            }
            face.rightEye?.let { eye ->
                val eyeOffset = Offset(eye.x * scaleX, eye.y * scaleY)
                drawCircle(color = faceColor, radius = 3.dp.toPx(), center = eyeOffset)
                drawCircle(color = faceColor.copy(alpha = 0.45f), radius = 6.dp.toPx(), center = eyeOffset, style = Stroke(1.dp.toPx()))
            }
            face.mouth?.let { mouth ->
                val mouthOffset = Offset(mouth.x * scaleX, mouth.y * scaleY)
                drawCircle(color = faceColor.copy(alpha = 0.85f), radius = 2.5.dp.toPx(), center = mouthOffset)
            }

            // 3. Score & ID tag badge pill above the bounding box
            val tagY = (top - 18.dp.toPx()).coerceAtLeast(4.dp.toPx())
            val tagW = 76.dp.toPx()
            val tagH = 16.dp.toPx()

            drawRoundRect(
                color = Color.Black.copy(alpha = 0.72f),
                topLeft = Offset(left, tagY),
                size = Size(tagW, tagH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawRoundRect(
                color = faceColor.copy(alpha = 0.6f),
                topLeft = Offset(left, tagY),
                size = Size(tagW, tagH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

/**
 * Convenience overload accepting android.util.Size.
 */
@Composable
fun FaceTrackingOverlay(
    faces: List<UiFaceBox>,
    previewSize: AndroidSize,
    modifier: Modifier = Modifier
) {
    FaceTrackingOverlay(
        faces = faces,
        previewSize = Size(previewSize.width.toFloat(), previewSize.height.toFloat()),
        modifier = modifier
    )
}

// ======================================================================================
// 4. FOCUS PEAKING OVERLAY
// ======================================================================================

/**
 * Focus Peaking Overlay rendering glowing neon edge markers highlighting in-focus high-contrast regions.
 *
 * @param edgePoints Coordinates of high-pass gradient edges in viewfinder layout space.
 * @param isEnabled Whether peaking visualization is toggled on.
 * @param modifier Compose Modifier.
 * @param peakingColor Glowing neon color (default is vibrant neon green Color(0xFF39FF14)).
 */
@Composable
fun FocusPeakingOverlay(
    edgePoints: List<Offset>,
    isEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    peakingColor: Color = Color(0xFF39FF14)
) {
    if (!isEnabled || edgePoints.isEmpty()) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val haloRadius = 3.2.dp.toPx()
        val coreRadius = 1.2.dp.toPx()
        val haloColor = peakingColor.copy(alpha = 0.35f)

        for (pt in edgePoints) {
            // Glowing translucent halo
            drawCircle(
                color = haloColor,
                radius = haloRadius,
                center = pt
            )
            // Sharp center core dot
            drawCircle(
                color = peakingColor,
                radius = coreRadius,
                center = pt
            )
        }
    }
}

// ======================================================================================
// 5. CAMERA CTS COMPLIANCE TESTER (HARDWARE VERIFICATION SUITE)
// ======================================================================================

/**
 * Individual verification result item in the CTS scorecard.
 */
data class CtsCheckItem(
    val title: String,
    val category: String,
    val isPassed: Boolean,
    val details: String
)

/**
 * Overall CTS hardware compliance evaluation report.
 */
data class CtsScorecard(
    val hardwareLevel: String,
    val overallGrade: String,
    val scorePercent: Int,
    val checks: List<CtsCheckItem>
)

/**
 * Hardware verification engine auditing Camera2 compliance against CTS specifications.
 */
class CameraCtsComplianceTester {

    /**
     * Executes the comprehensive hardware compliance audit against CameraCharacteristics.
     */
    fun runComplianceCheck(chars: CameraCharacteristics): CtsScorecard {
        val checks = mutableListOf<CtsCheckItem>()

        // 1. Hardware Level
        val levelInt = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
        val levelStr = when (levelInt) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "UNKNOWN ($levelInt)"
        }
        val isHardwareLevelPassed = levelInt == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL ||
                levelInt == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3
        checks.add(
            CtsCheckItem(
                title = "Hardware Support Tier ($levelStr)",
                category = "Core Hardware",
                isPassed = isHardwareLevelPassed,
                details = if (isHardwareLevelPassed) {
                    "Supports per-frame manual sensor controls, 30 FPS full-resolution pipeline, and synchronized metadata."
                } else {
                    "Restricted tier ($levelStr). Limited or legacy frame control; may lack per-frame synchronization."
                }
            )
        )

        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()

        // 2. RAW Sensor Capability
        val hasRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        checks.add(
            CtsCheckItem(
                title = "RAW Sensor Capture",
                category = "Core Hardware",
                isPassed = hasRaw,
                details = if (hasRaw) {
                    "Sensor provides uncompressed RAW16/RAW_SENSOR streams with complete CFA optical black & color matrices."
                } else {
                    "RAW capability not advertised; only processed YUV and JPEG streams available."
                }
            )
        )

        // 3. Manual Sensor Controls
        val hasManualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expStr = if (expRange != null) {
            String.format("%.2f ms - %.1f ms", expRange.lower / 1_000_000.0, expRange.upper / 1_000_000.0)
        } else "N/A"
        val isoStr = if (isoRange != null) "${isoRange.lower} - ${isoRange.upper}" else "N/A"

        checks.add(
            CtsCheckItem(
                title = "Manual Sensor Controls",
                category = "Pro Controls",
                isPassed = hasManualSensor && expRange != null && isoRange != null,
                details = "Exposure Time Range: $expStr | ISO Range: $isoStr. Manual shutter and gain verified."
            )
        )

        // 4. Manual Post-Processing
        val hasManualPost = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING)
        checks.add(
            CtsCheckItem(
                title = "Manual Post-Processing",
                category = "Pro Controls",
                isPassed = hasManualPost,
                details = if (hasManualPost) {
                    "Per-frame control of Tonemap curves, Color Correction Transform matrices, and White Balance gains."
                } else {
                    "Manual tonemapping or color correction not fully supported in hardware."
                }
            )
        )

        // 5. Burst Capture
        val hasBurst = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE)
        checks.add(
            CtsCheckItem(
                title = "Burst Capture (>= 20 FPS)",
                category = "Core Hardware",
                isPassed = hasBurst,
                details = if (hasBurst) {
                    "Full-resolution capture guaranteed at >= 20 FPS with continuous AE/AWB processing."
                } else {
                    "High-speed burst capture at full resolution not guaranteed."
                }
            )
        )

        // 6. Logical Multi-Camera Physical IDs
        val hasMultiCam = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
        val physicalIds: Set<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            chars.physicalCameraIds
        } else {
            emptySet()
        }
        checks.add(
            CtsCheckItem(
                title = "Logical Multi-Camera",
                category = "Optics & Sensors",
                isPassed = hasMultiCam || physicalIds.isNotEmpty(),
                details = if (physicalIds.isNotEmpty()) {
                    "Logical sensor controls ${physicalIds.size} physical sub-cameras: $physicalIds (Seamless Zoom)."
                } else {
                    "Single monolithic camera unit without exposed physical sub-camera IDs."
                }
            )
        )

        // 7. 10-bit HDR / Dynamic Range Profiles (Android 13+ / API 33)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val profiles = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES)
            val supportedProfiles = profiles?.supportedProfiles ?: emptySet()
            val has10BitHdr = supportedProfiles.any { it != DynamicRangeProfiles.STANDARD }
            val profileNames = mutableListOf<String>()
            if (supportedProfiles.contains(DynamicRangeProfiles.HLG10)) profileNames.add("HLG10")
            if (supportedProfiles.contains(DynamicRangeProfiles.HDR10)) profileNames.add("HDR10")
            if (supportedProfiles.contains(DynamicRangeProfiles.HDR10_PLUS)) profileNames.add("HDR10+")
            if (supportedProfiles.contains(DynamicRangeProfiles.DOLBY_VISION_10B_HDR_OEM)) profileNames.add("Dolby Vision OEM")

            checks.add(
                CtsCheckItem(
                    title = "10-bit HDR Dynamic Range Profiles",
                    category = "HDR & Formats",
                    isPassed = has10BitHdr,
                    details = if (has10BitHdr) {
                        "Supported Profiles: ${profileNames.joinToString(", ")}. 10-bit HDR video encoding available."
                    } else {
                        "Only standard 8-bit SDR profile available; 10-bit HDR hardware profiles absent."
                    }
                )
            )
        } else {
            checks.add(
                CtsCheckItem(
                    title = "10-bit HDR Dynamic Range Profiles",
                    category = "HDR & Formats",
                    isPassed = false,
                    details = "Requires Android 13 (API 33)+. Current OS version is ${Build.VERSION.SDK_INT}."
                )
            )
        }

        // 8. Ultra HDR Output (Android 14+ / API 34)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val formats = streamMap?.outputFormats ?: intArrayOf()
            val hasUltraHdr = formats.contains(ImageFormat.JPEG_R)
            checks.add(
                CtsCheckItem(
                    title = "Ultra HDR (JPEG_R)",
                    category = "HDR & Formats",
                    isPassed = hasUltraHdr,
                    details = if (hasUltraHdr) {
                        "JPEG_R format verified. Captures 10-bit gainmap embedded in standard backward-compatible JPEG."
                    } else {
                        "ImageFormat.JPEG_R not in outputFormats; sensor lacks Ultra HDR output pipeline."
                    }
                )
            )
        } else {
            checks.add(
                CtsCheckItem(
                    title = "Ultra HDR (JPEG_R)",
                    category = "HDR & Formats",
                    isPassed = false,
                    details = "Requires Android 14 (API 34)+. Current OS version is ${Build.VERSION.SDK_INT}."
                )
            )
        }

        // 9. Stream Use Cases (Android 13+ / API 33)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val streamUseCases = chars.get(CameraCharacteristics.SCALER_AVAILABLE_STREAM_USE_CASES)
            val hasUseCases = streamUseCases != null && streamUseCases.isNotEmpty()
            checks.add(
                CtsCheckItem(
                    title = "Camera2 Stream Use Cases",
                    category = "Video & Streams",
                    isPassed = hasUseCases,
                    details = if (hasUseCases && streamUseCases != null) {
                        "${streamUseCases.size} stream use cases advertised (PREVIEW, VIDEO_RECORD, STILL_CAPTURE, VIDEO_CALL)."
                    } else {
                        "Stream use cases not supported; pipeline defaults to legacy surface configuration heuristics."
                    }
                )
            )
        } else {
            checks.add(
                CtsCheckItem(
                    title = "Camera2 Stream Use Cases",
                    category = "Video & Streams",
                    isPassed = false,
                    details = "Requires Android 13 (API 33)+. Current OS version is ${Build.VERSION.SDK_INT}."
                )
            )
        }

        // 10. Flash Torch Strength Levels (Android 13+ / API 33)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val maxStrength = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            val hasMultiLevelTorch = maxStrength > 1
            checks.add(
                CtsCheckItem(
                    title = "Flash Torch Strength Levels",
                    category = "Optics & Sensors",
                    isPassed = hasMultiLevelTorch,
                    details = if (hasMultiLevelTorch) {
                        "$maxStrength distinct torch brightness levels supported for variable fill lighting."
                    } else {
                        "Binary on/off torch only; fine-grained brightness adjustment unsupported."
                    }
                )
            )
        } else {
            checks.add(
                CtsCheckItem(
                    title = "Flash Torch Strength Levels",
                    category = "Optics & Sensors",
                    isPassed = false,
                    details = "Requires Android 13 (API 33)+. Binary torch only."
                )
            )
        }

        // 11. High-Speed Video (120/240 FPS)
        val hasHighSpeed = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO)
        val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val highSpeedFps = streamMap?.highSpeedVideoFpsRanges ?: emptyArray()
        val maxFps = highSpeedFps.map { it.upper }.maxOrNull() ?: 30
        checks.add(
            CtsCheckItem(
                title = "High-Speed Video (120/240 FPS)",
                category = "Video & Streams",
                isPassed = hasHighSpeed || maxFps >= 120,
                details = if (hasHighSpeed || maxFps >= 120) {
                    "Constrained high-speed capture verified up to $maxFps FPS for slow-motion recording."
                } else {
                    "High-speed video capture not advertised on this sensor."
                }
            )
        )

        // 12. Optical Image Stabilization (OIS)
        val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: intArrayOf()
        val hasOis = oisModes.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON)
        checks.add(
            CtsCheckItem(
                title = "Optical Image Stabilization (OIS)",
                category = "Optics & Sensors",
                isPassed = hasOis,
                details = if (hasOis) {
                    "Hardware voice-coil actuator OIS present for physical pitch/yaw camera shake neutralization."
                } else {
                    "Hardware OIS not detected; sensor relies on electronic stabilization (EIS)."
                }
            )
        )

        // Calculate Score & Overall Grade
        val passedCount = checks.count { it.isPassed }
        val scorePercent = (passedCount * 100) / checks.size.coerceAtLeast(1)

        val overallGrade = when {
            scorePercent >= 90 -> "A+ (Flagship Pro)"
            scorePercent >= 75 -> "A (Full Compliance)"
            scorePercent >= 60 -> "B (Mid-Tier)"
            scorePercent >= 40 -> "C (Limited)"
            else -> "F (Legacy / Basic)"
        }

        return CtsScorecard(
            hardwareLevel = levelStr,
            overallGrade = overallGrade,
            scorePercent = scorePercent,
            checks = checks
        )
    }

    companion object {
        /**
         * Generates a realistic sample scorecard for UI previews and testing.
         */
        fun createSampleScorecard(): CtsScorecard {
            return CtsScorecard(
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
                    CtsCheckItem("Optical Image Stabilization (OIS)", "Optics & Sensors", true, "Hardware voice-coil actuator OIS present.")
                )
            )
        }
    }
}

/**
 * Scorecard Dialog displaying CTS hardware verification audit results with pass/fail badges.
 */
@Composable
fun CtsScorecardDialog(
    scorecard: CtsScorecard,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = remember(scorecard.checks) {
        listOf("All") + scorecard.checks.map { it.category }.distinct()
    }
    val filteredChecks = remember(selectedCategory, scorecard.checks) {
        if (selectedCategory == "All") scorecard.checks
        else scorecard.checks.filter { it.category == selectedCategory }
    }

    val gradeColor = when {
        scorecard.scorePercent >= 85 -> Color(0xFF00FF66)
        scorecard.scorePercent >= 65 -> Color(0xFF00E5FF)
        scorecard.scorePercent >= 45 -> Color(0xFFFFD600)
        else -> Color(0xFFFF5252)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(20.dp)),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Camera2 CTS Compliance",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Hardware Verification & Feature Audit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Scorecard Summary Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, gradeColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "GRADE: ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = scorecard.overallGrade,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = gradeColor
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tier: ${scorecard.hardwareLevel}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Percentage Score Badge
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = gradeColor.copy(alpha = 0.15f),
                            border = BorderStroke(1.5.dp, gradeColor)
                        ) {
                            Text(
                                text = "${scorecard.scorePercent}%",
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                                color = gradeColor
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Linear Progress Bar
                LinearProgressIndicator(
                    progress = { scorecard.scorePercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = gradeColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Category Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { category ->
                        val isSelected = category == selectedCategory
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = category },
                            label = { Text(category, fontSize = 12.sp) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Verification Check Items List
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredChecks) { check ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(
                                1.dp,
                                if (check.isPassed) Color(0xFF00FF66).copy(alpha = 0.3f)
                                else Color(0xFFFF5252).copy(alpha = 0.3f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = if (check.isPassed) Icons.Default.CheckCircle else Icons.Default.Cancel,
                                    contentDescription = if (check.isPassed) "Passed" else "Failed",
                                    tint = if (check.isPassed) Color(0xFF00FF66) else Color(0xFFFF5252),
                                    modifier = Modifier.size(22.dp)
                                )

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = check.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = check.category,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = check.details,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Dismiss Button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Close Scorecard")
                }
            }
        }
    }
}

// ======================================================================================
// 6. INTERACTIVE CAMERA PIPELINE VISUALIZER (EDUCATIONAL LEARNING TOOL)
// ======================================================================================

/**
 * Data model representing a step in the camera image acquisition pipeline.
 */
data class PipelineStage(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val apiKeys: List<String>
)

/**
 * Educational information model for configuring Camera2 / NDK keys.
 */
data class ApiKeyDetail(
    val keyName: String,
    val type: String,
    val apiLevel: String,
    val description: String,
    val kotlinCode: String
)

/**
 * Interactive visualizer showing the full photon-to-surface camera pipeline:
 * Photons -> Lens -> Bayer CFA -> Sensor & ADC -> 3A Engines -> ISP -> Output streams.
 * Tapping any node displays an explanation card with exact Camera2 keys.
 */
@Composable
fun InteractiveCameraPipelineVisualizer(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stages = remember {
        listOf(
            PipelineStage(
                id = "optics",
                name = "1. Photons & Optics",
                category = "PHYSICAL OPTICS",
                description = "Light rays pass through multi-element glass or plastic lenses. The physical iris/aperture diaphragm controls photon flux and depth-of-field. Optical Image Stabilization (OIS) physically shifts floating lens elements using magnetic voice-coil actuators to cancel hand tremor.",
                apiKeys = listOf("LENS_APERTURE", "LENS_OPTICAL_STABILIZATION_MODE", "LENS_FOCAL_LENGTH", "LENS_FOCUS_DISTANCE")
            ),
            PipelineStage(
                id = "cfa",
                name = "2. Bayer CFA Mosaic",
                category = "SPECTRAL FILTERING",
                description = "Silicon photodiodes are monochromatic; they register photon quantity without color differentiation. A microscopic Color Filter Array (RGGB, BGGR, or RYYB) filters incoming photons into Red, Green, and Blue spectra before striking photodiode wells.",
                apiKeys = listOf("SENSOR_INFO_COLOR_FILTER_ARRANGEMENT", "SENSOR_INFO_PHYSICAL_SIZE", "SENSOR_INFO_PIXEL_ARRAY_SIZE", "SENSOR_OPTICAL_BLACK_REGIONS")
            ),
            PipelineStage(
                id = "adc",
                name = "3. CMOS Sensor & ADC",
                category = "ELECTRICAL SAMPLING",
                description = "Photons liberate electrons in silicon wells via the photoelectric effect. Analog charges are amplified by analog ISO gain, read out line-by-line (rolling shutter), and converted to 10-bit to 14-bit digital values by high-speed Analog-to-Digital Converters (ADCs).",
                apiKeys = listOf("SENSOR_EXPOSURE_TIME", "SENSOR_SENSITIVITY", "SENSOR_ROLLING_SHUTTER_SKEW", "SENSOR_FRAME_DURATION")
            ),
            PipelineStage(
                id = "3a",
                name = "4. 3A Automation Engines",
                category = "REAL-TIME CONTROL",
                description = "Hardware statistics blocks partition frames into metering grids to converge 3A: Auto-Exposure (modulating shutter speed and ISO gain), Auto-Focus (Phase Detection AF and Contrast AF driving VCM motors), and Auto-White-Balance (illuminant temperature estimation).",
                apiKeys = listOf("CONTROL_AE_MODE", "CONTROL_AF_MODE", "CONTROL_AWB_MODE", "CONTROL_AE_REGIONS", "CONTROL_AF_REGIONS")
            ),
            PipelineStage(
                id = "isp",
                name = "5. ISP Demosaic & Denoise",
                category = "HARDWARE ISP",
                description = "The Image Signal Processor reconstructs full 3-channel RGB from the Bayer mosaic using directional demosaicing algorithms. It then executes multi-frame temporal noise reduction, spatial bilateral filtering, lens distortion correction, and edge unsharp masking.",
                apiKeys = listOf("NOISE_REDUCTION_MODE", "EDGE_MODE", "DISTORTION_CORRECTION_MODE", "SHADING_MODE")
            ),
            PipelineStage(
                id = "color_tonemap",
                name = "6. Color Matrix & Tonemap",
                category = "COLOR SCIENCE",
                description = "Sensor RGB values are transformed to standard color gamuts (sRGB, Display P3, BT.2020) using a 3x3 Color Correction Transform Matrix. Non-linear tonemapping curves map high dynamic range luminance into displayable SDR or 10-bit HDR ranges.",
                apiKeys = listOf("COLOR_CORRECTION_MODE", "COLOR_CORRECTION_TRANSFORM", "COLOR_CORRECTION_GAINS", "TONEMAP_MODE")
            ),
            PipelineStage(
                id = "outputs",
                name = "7. Surface Stream Routing",
                category = "STREAM MULTIPLEXING",
                description = "The ISP output multiplexer routes processed frames simultaneously to distinct output surfaces: hardware preview (SurfaceView/TextureView), hardware video encoder (MediaCodec), computer vision & ML (YUV_420_888 ImageReader), and pristine uncompressed RAW (RAW16 DngCreator) or 10-bit Ultra HDR (JPEG_R).",
                apiKeys = listOf("SCALER_STREAM_CONFIGURATION_MAP", "SCALER_AVAILABLE_STREAM_USE_CASES", "REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES")
            )
        )
    }

    var activeStageIndex by remember { mutableStateOf(0) }
    var selectedApiKey by remember { mutableStateOf<ApiKeyDetail?>(null) }
    var isAutoPlaying by remember { mutableStateOf(false) }

    // Auto-advance loop when playing
    LaunchedEffect(isAutoPlaying) {
        while (isAutoPlaying) {
            kotlinx.coroutines.delay(4000)
            activeStageIndex = (activeStageIndex + 1) % stages.size
        }
    }

    val currentStage = stages[activeStageIndex]

    // Particle flow animation
    val infiniteTransition = rememberInfiniteTransition(label = "PipelineFlow")
    val flowProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "FlowProgress"
    )

    Surface(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Inside the Camera Pipeline",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Photons → CFA → ADC → 3A → ISP → Streams",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close Visualizer")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Stage Navigation Tabs (Horizontal Scroll)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                stages.forEachIndexed { index, stage ->
                    val isSelected = index == activeStageIndex
                    val isCompleted = index < activeStageIndex
                    Surface(
                        modifier = Modifier.clickable { activeStageIndex = index },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else if (isCompleted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (isSelected) BorderStroke(1.5.dp, Color(0xFF00E5FF)) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stage.name.substringAfter(". "),
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Animated Visual Pipeline Flow Canvas
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .clip(RoundedCornerShape(14.dp)),
                color = Color.Black.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val centerY = h / 2f
                    val totalStages = stages.size
                    val nodeRadius = 14.dp.toPx()
                    val spacing = w / (totalStages + 1)

                    // Connecting pipeline conduit line
                    drawLine(
                        color = Color.White.copy(alpha = 0.2f),
                        start = Offset(spacing, centerY),
                        end = Offset(spacing * totalStages, centerY),
                        strokeWidth = 3.dp.toPx()
                    )

                    // Animated flow particles traveling along pipeline
                    val totalConduitLen = spacing * (totalStages - 1)
                    val particleX = spacing + (flowProgress * totalConduitLen)
                    drawCircle(
                        color = Color(0xFF00E5FF).copy(alpha = 0.4f),
                        radius = 8.dp.toPx(),
                        center = Offset(particleX, centerY)
                    )
                    drawCircle(
                        color = Color(0xFF00E5FF),
                        radius = 4.dp.toPx(),
                        center = Offset(particleX, centerY)
                    )

                    // Draw each stage node
                    for (i in 0 until totalStages) {
                        val nodeX = spacing * (i + 1)
                        val isSelected = i == activeStageIndex
                        val isPassed = i < activeStageIndex

                        val nodeColor = when {
                            isSelected -> Color(0xFF00E5FF)
                            isPassed -> Color(0xFF00FF66)
                            else -> Color.Gray
                        }

                        // Outer glowing ring for active node
                        if (isSelected) {
                            drawCircle(
                                color = nodeColor.copy(alpha = 0.35f),
                                radius = nodeRadius + 6.dp.toPx(),
                                center = Offset(nodeX, centerY)
                            )
                        }

                        // Core Node
                        drawCircle(
                            color = Color.Black,
                            radius = nodeRadius,
                            center = Offset(nodeX, centerY)
                        )
                        drawCircle(
                            color = nodeColor,
                            radius = nodeRadius,
                            center = Offset(nodeX, centerY),
                            style = Stroke(width = if (isSelected) 3.dp.toPx() else 1.8.dp.toPx())
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Active Stage Explanation Card
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.3f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Category Tag & Stage Title
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF00E5FF).copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = currentStage.category,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00E5FF)
                            )
                        }

                        Text(
                            text = "Stage ${activeStageIndex + 1} of ${stages.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = currentStage.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = currentStage.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // API Keys Header
                    Text(
                        text = "CONFIGURING CAMERA2 & NDK KEYS (TAP FOR DOCS):",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.8.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Interactive API Key Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        currentStage.apiKeys.forEach { key ->
                            Surface(
                                modifier = Modifier.clickable {
                                    selectedApiKey = lookupApiKeyDetails(key)
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = Color(0xFF00E5FF)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = key,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Navigation Controls Row (Prev / AutoPlay / Next)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        activeStageIndex = (activeStageIndex - 1 + stages.size) % stages.size
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Previous")
                }

                IconButton(
                    onClick = { isAutoPlaying = !isAutoPlaying }
                ) {
                    Icon(
                        imageVector = if (isAutoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isAutoPlaying) "Pause" else "Auto Play",
                        tint = if (isAutoPlaying) Color(0xFF00FF66) else MaterialTheme.colorScheme.primary
                    )
                }

                Button(
                    onClick = {
                        activeStageIndex = (activeStageIndex + 1) % stages.size
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Next Stage")
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(imageVector = Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next")
                }
            }
        }
    }

    // Modal Explanation Card for clicked API key
    selectedApiKey?.let { api ->
        Dialog(onDismissRequest = { selectedApiKey = null }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp)),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF00E5FF).copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = api.apiLevel,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF00E5FF)
                            )
                        }
                        IconButton(onClick = { selectedApiKey = null }) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Dismiss")
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = api.keyName,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Type: ${api.type}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = api.description,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.8f)
                    ) {
                        Text(
                            text = api.kotlinCode,
                            modifier = Modifier.padding(10.dp),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF00FF66)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { selectedApiKey = null },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Got It")
                    }
                }
            }
        }
    }
}

/**
 * Knowledge base dictionary mapping Camera2 keys to detailed educational documentation.
 */
private fun lookupApiKeyDetails(key: String): ApiKeyDetail {
    return when (key) {
        "LENS_APERTURE" -> ApiKeyDetail(
            keyName = "CaptureRequest.LENS_APERTURE",
            type = "Float (f-number)",
            apiLevel = "API 21+",
            description = "Physical lens aperture diaphragm opening size. Smaller f-numbers allow more photons onto the sensor and produce a shallower depth of field.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.LENS_APERTURE,\n  1.8f\n)"
        )
        "LENS_OPTICAL_STABILIZATION_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Enables hardware Voice Coil Actuators (VCM) to mechanically shift the optical lens group, cancelling handheld pitch and yaw tremors.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,\n  CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON\n)"
        )
        "LENS_FOCAL_LENGTH" -> ApiKeyDetail(
            keyName = "CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS",
            type = "FloatArray (mm)",
            apiLevel = "API 21+",
            description = "Physical optical distance from the lens principal point to the sensor focal plane. Determines field of view and perspective magnification.",
            kotlinCode = "val focalLengths = chars.get(\n  CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS\n)"
        )
        "LENS_FOCUS_DISTANCE" -> ApiKeyDetail(
            keyName = "CaptureRequest.LENS_FOCUS_DISTANCE",
            type = "Float (Diopters = 1/meters)",
            apiLevel = "API 21+",
            description = "Focus calibration position. 0.0f corresponds to optical infinity; higher values focus closer to the lens for macro photography.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.LENS_FOCUS_DISTANCE,\n  5.0f // Focus at 0.2 meters (1/5m)\n)"
        )
        "SENSOR_INFO_COLOR_FILTER_ARRANGEMENT" -> ApiKeyDetail(
            keyName = "CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Color Filter Array mosaic layout pattern covering the photodiode array: RGGB (0), BGGR (1), GRBG (2), or RGB (4).",
            kotlinCode = "val cfaPattern = chars.get(\n  CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT\n)"
        )
        "SENSOR_INFO_PHYSICAL_SIZE" -> ApiKeyDetail(
            keyName = "CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE",
            type = "SizeF (mm)",
            apiLevel = "API 21+",
            description = "Physical dimensions (width x height) of the active silicon photosensitive sensor area in millimeters (e.g. 9.8mm x 7.3mm for 1/1.3\" sensors).",
            kotlinCode = "val sensorDimensions = chars.get(\n  CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE\n)"
        )
        "SENSOR_INFO_PIXEL_ARRAY_SIZE" -> ApiKeyDetail(
            keyName = "CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE",
            type = "Size (Pixels)",
            apiLevel = "API 21+",
            description = "Total physical photodiode dimensions including active pixels, optical black masked borders, and dummy rows.",
            kotlinCode = "val fullPixelMatrix = chars.get(\n  CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE\n)"
        )
        "SENSOR_OPTICAL_BLACK_REGIONS" -> ApiKeyDetail(
            keyName = "CameraCharacteristics.SENSOR_OPTICAL_BLACK_REGIONS",
            type = "Rect[]",
            apiLevel = "API 24+",
            description = "Array of physical photodiode pixels shielded by opaque metal layers. Used to sample zero-photon thermal dark current pedestals.",
            kotlinCode = "val blackRegions = chars.get(\n  CameraCharacteristics.SENSOR_OPTICAL_BLACK_REGIONS\n)"
        )
        "SENSOR_EXPOSURE_TIME" -> ApiKeyDetail(
            keyName = "CaptureRequest.SENSOR_EXPOSURE_TIME",
            type = "Long (Nanoseconds)",
            apiLevel = "API 21+",
            description = "Silicon electronic shutter integration period. Longer times increase photon count and motion blur; shorter times freeze high-speed action.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.SENSOR_EXPOSURE_TIME,\n  20_000_000L // 1/50th of a second\n)"
        )
        "SENSOR_SENSITIVITY" -> ApiKeyDetail(
            keyName = "CaptureRequest.SENSOR_SENSITIVITY",
            type = "Int (ISO arithmetic)",
            apiLevel = "API 21+",
            description = "Analog and digital electrical gain applied to the photodiode charge prior to ADC quantization. Higher ISO amplifies low-light signals and noise.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.SENSOR_SENSITIVITY,\n  400 // ISO 400 gain\n)"
        )
        "SENSOR_ROLLING_SHUTTER_SKEW" -> ApiKeyDetail(
            keyName = "CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW",
            type = "Long (Nanoseconds)",
            apiLevel = "API 21+",
            description = "Time elapsed between the exposure readout of row 0 and the final row of the sensor. Critical for SLAM, ARCore, and motion de-skewing.",
            kotlinCode = "val skewNs = captureResult.get(\n  CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW\n)"
        )
        "SENSOR_FRAME_DURATION" -> ApiKeyDetail(
            keyName = "CaptureRequest.SENSOR_FRAME_DURATION",
            type = "Long (Nanoseconds)",
            apiLevel = "API 21+",
            description = "Frame readout time interval. Determines the maximum capture frame rate (e.g. 33_333_333 ns corresponds to 30 FPS).",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.SENSOR_FRAME_DURATION,\n  16_666_666L // 60 FPS target\n)"
        )
        "CONTROL_AE_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.CONTROL_AE_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Auto-Exposure mode controlling whether exposure time and sensitivity are automatically adjusted by the 3A engine.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AE_MODE,\n  CameraMetadata.CONTROL_AE_MODE_ON\n)"
        )
        "CONTROL_AF_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.CONTROL_AF_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Auto-Focus operating mode: CONTINUOUS_PICTURE, CONTINUOUS_VIDEO, AUTO, MACRO, or OFF (for manual focus distance control).",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AF_MODE,\n  CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE\n)"
        )
        "CONTROL_AWB_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.CONTROL_AWB_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Auto-White-Balance mode estimating illuminant color temperature (DAYLIGHT, CLOUDY, FLUORESCENT, INCANDESCENT, or OFF).",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AWB_MODE,\n  CameraMetadata.CONTROL_AWB_MODE_AUTO\n)"
        )
        "CONTROL_AE_REGIONS" -> ApiKeyDetail(
            keyName = "CaptureRequest.CONTROL_AE_REGIONS",
            type = "MeteringRectangle[]",
            apiLevel = "API 21+",
            description = "Active metering rectangles with weight factors (0..1000) steering exposure convergence towards subject faces or user tap points.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AE_REGIONS,\n  arrayOf(MeteringRectangle(tapRect, 1000))\n)"
        )
        "CONTROL_AF_REGIONS" -> ApiKeyDetail(
            keyName = "CaptureRequest.CONTROL_AF_REGIONS",
            type = "MeteringRectangle[]",
            apiLevel = "API 21+",
            description = "Active focus measurement bounding boxes steering Phase Detection AF and Contrast AF search engines.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.CONTROL_AF_REGIONS,\n  arrayOf(MeteringRectangle(subjectRect, 1000))\n)"
        )
        "NOISE_REDUCTION_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.NOISE_REDUCTION_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Hardware ISP noise suppression mode: OFF, FAST, HIGH_QUALITY, MINIMAL, or ZERO_SHUTTER_LAG.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.NOISE_REDUCTION_MODE,\n  CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY\n)"
        )
        "EDGE_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.EDGE_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "ISP edge unsharp masking sharpness filter: OFF, FAST, HIGH_QUALITY, or ZERO_SHUTTER_LAG.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.EDGE_MODE,\n  CameraMetadata.EDGE_MODE_HIGH_QUALITY\n)"
        )
        "DISTORTION_CORRECTION_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.DISTORTION_CORRECTION_MODE",
            type = "Int (Enum)",
            apiLevel = "API 28+",
            description = "Corrects geometric radial optical barrel and pincushion lens distortion using factory calibration matrices.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.DISTORTION_CORRECTION_MODE,\n  CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY\n)"
        )
        "SHADING_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.SHADING_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Compensates for optical lens vignetting (dark corners) and color shading across the sensor plane.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.SHADING_MODE,\n  CameraMetadata.SHADING_MODE_HIGH_QUALITY\n)"
        )
        "COLOR_CORRECTION_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.COLOR_CORRECTION_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Mode controlling color correction: FAST, HIGH_QUALITY, or TRANSFORM_MATRIX for manual Color Correction Transforms.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.COLOR_CORRECTION_MODE,\n  CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX\n)"
        )
        "COLOR_CORRECTION_TRANSFORM" -> ApiKeyDetail(
            keyName = "CaptureRequest.COLOR_CORRECTION_TRANSFORM",
            type = "ColorSpaceTransform",
            apiLevel = "API 21+",
            description = "3x3 rational transformation matrix mapping sensor-native camera colors to standard sRGB or Display-P3 color spaces.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.COLOR_CORRECTION_TRANSFORM,\n  customColorSpaceTransform\n)"
        )
        "COLOR_CORRECTION_GAINS" -> ApiKeyDetail(
            keyName = "CaptureRequest.COLOR_CORRECTION_GAINS",
            type = "RggbChannelVector",
            apiLevel = "API 21+",
            description = "Independent linear amplifier gains for Red, GreenEven, GreenOdd, and Blue channels for manual white balance balance.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.COLOR_CORRECTION_GAINS,\n  RggbChannelVector(1.9f, 1.0f, 1.0f, 2.2f)\n)"
        )
        "TONEMAP_MODE" -> ApiKeyDetail(
            keyName = "CaptureRequest.TONEMAP_MODE",
            type = "Int (Enum)",
            apiLevel = "API 21+",
            description = "Tonemapping mode: CONTRAST_CURVE (custom Bezier transfer curves), FAST, HIGH_QUALITY, GAMMA_VALUE, or PRESET_CURVE.",
            kotlinCode = "captureRequestBuilder.set(\n  CaptureRequest.TONEMAP_MODE,\n  CameraMetadata.TONEMAP_MODE_HIGH_QUALITY\n)"
        )
        "SCALER_STREAM_CONFIGURATION_MAP" -> ApiKeyDetail(
            keyName = "CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP",
            type = "StreamConfigurationMap",
            apiLevel = "API 21+",
            description = "Master table of supported output formats (JPEG, YUV_420_888, RAW16, PRIVATE), resolutions, and stall durations.",
            kotlinCode = "val streamMap = chars.get(\n  CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP\n)"
        )
        "SCALER_AVAILABLE_STREAM_USE_CASES" -> ApiKeyDetail(
            keyName = "CameraCharacteristics.SCALER_AVAILABLE_STREAM_USE_CASES",
            type = "LongArray",
            apiLevel = "API 33+",
            description = "Explicitly hints stream pipeline intention: PREVIEW (1), STILL_CAPTURE (2), VIDEO_RECORD (3), PREVIEW_VIDEO_STILL (4), VIDEO_CALL (5).",
            kotlinCode = "outputConfig.setStreamUseCase(\n  CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_PREVIEW\n)"
        )
        "REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES" -> ApiKeyDetail(
            keyName = "CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES",
            type = "DynamicRangeProfiles",
            apiLevel = "API 33+",
            description = "Provides supported 10-bit HDR dynamic range profiles including HLG10, HDR10, HDR10+, and Dolby Vision.",
            kotlinCode = "outputConfig.setDynamicRangeProfile(\n  DynamicRangeProfiles.HLG10\n)"
        )
        else -> ApiKeyDetail(
            keyName = key,
            type = "Camera2 Configuration Key",
            apiLevel = "API 21+",
            description = "Configures hardware parameters in the Camera2 / NDK processing pipeline.",
            kotlinCode = "// Consult Camera2 official reference for $key"
        )
    }
}

// ======================================================================================
// 7. MOCK DATA GENERATOR UTILITY (FOR TESTING & DEMONSTRATION)
// ======================================================================================

object CameraDiagnosticsMockData {
    /**
     * Generates a 64-bin bell curve histogram for testing.
     */
    fun generateSampleHistogram(): FloatArray {
        val bins = FloatArray(64)
        for (i in 0 until 64) {
            // Gaussian bell curve centered around midtone index 32
            val x = (i - 30) / 12.0
            bins[i] = (kotlin.math.exp(-0.5 * x * x) * 100.0).toFloat()
        }
        return bins
    }

    /**
     * Alias for [generateSampleHistogram] for quick UI test harness previews.
     */
    fun sampleHistogram(): FloatArray = generateSampleHistogram()

    /**
     * Generates a sample CTS scorecard report for UI previews.
     */
    fun sampleCtsScorecard(): CtsScorecard = CameraCtsComplianceTester.createSampleScorecard()

    /**
     * Generates sample tracked face bounding boxes with landmarks.
     */
    fun generateSampleFaces(previewWidth: Float = 1080f, previewHeight: Float = 1920f): List<UiFaceBox> {
        val centerX = previewWidth * 0.5f
        val centerY = previewHeight * 0.42f
        val halfW = previewWidth * 0.22f
        val halfH = previewHeight * 0.16f

        return listOf(
            UiFaceBox(
                id = 1,
                rect = Rect(
                    (centerX - halfW).toInt(),
                    (centerY - halfH).toInt(),
                    (centerX + halfW).toInt(),
                    (centerY + halfH).toInt()
                ),
                score = 96,
                leftEye = Offset(centerX - halfW * 0.45f, centerY - halfH * 0.25f),
                rightEye = Offset(centerX + halfW * 0.45f, centerY - halfH * 0.25f),
                mouth = Offset(centerX, centerY + halfH * 0.45f)
            )
        )
    }

    /**
     * Generates simulated high-contrast focus peaking edge coordinates.
     */
    fun generateSamplePeakingPoints(width: Float, height: Float, count: Int = 80): List<Offset> {
        val points = mutableListOf<Offset>()
        val centerX = width * 0.5f
        val centerY = height * 0.45f
        for (i in 0 until count) {
            val angle = (i * 2 * Math.PI / count).toFloat()
            val radius = 100f + (i % 7) * 8f
            val px = centerX + kotlin.math.cos(angle) * radius
            val py = centerY + kotlin.math.sin(angle) * radius
            points.add(Offset(px, py))
        }
        return points
    }
}
