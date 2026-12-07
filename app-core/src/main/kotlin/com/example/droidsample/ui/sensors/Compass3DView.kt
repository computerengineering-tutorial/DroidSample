package com.example.droidsample.ui.sensors

import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompassCalibration
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.sensors.MagneticFieldSample
import com.example.droidsample.sensors.MagneticInclinationSample
import com.example.droidsample.sensors.MotionSensorManager
import com.example.droidsample.sensors.OrientationMath
import com.example.droidsample.sensors.OrientationSample
import com.example.droidsample.sensors.PositionSensorManager
import com.example.droidsample.sensors.ProximitySample
import com.example.droidsample.sensors.SamplingDelay
import com.example.droidsample.sensors.ScreenRotationRemap
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Orientation source mode selectable in [Compass3DView].
 *
 * @property label Human-readable filter chip label.
 */
private enum class OrientationSource(val label: String) {
    /** Fused accelerometer and magnetometer orientation. */
    FUSED("Accel + Mag"),

    /** Coordinate-remapped orientation for different display rotations. */
    REMAPPED("Remapped"),

    /** Hardware rotation vector sensor orientation. */
    ROTATION_VECTOR("Rotation Vec"),

    /** Magnetometer-free game rotation vector sensor orientation. */
    GAME_ROTATION_VECTOR("Game Rot Vec"),
}

/**
 * Displays a 3D compass, orientation angles (azimuth, pitch, roll), coordinate remapping,
 * magnetic field strength & inclination, and proximity sensor status using [PositionSensorManager].
 */
@Composable
fun Compass3DView(
    samplingDelay: SamplingDelay,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val positionManager = remember(context) { PositionSensorManager(context) }
    val motionManager = remember(context) { MotionSensorManager(context) }

    var orientationSource by remember { mutableStateOf(OrientationSource.FUSED) }
    var selectedRemap by remember { mutableStateOf(ScreenRotationRemap.ROTATION_0) }

    var orientation by remember { mutableStateOf(OrientationSample()) }
    var magneticField by remember { mutableStateOf(MagneticFieldSample()) }
    var inclination by remember { mutableStateOf(MagneticInclinationSample()) }
    var proximity by remember { mutableStateOf(ProximitySample()) }
    var rvOrientation by remember { mutableStateOf<OrientationSample?>(null) }
    var cameraRemappedOrientation by remember { mutableStateOf<OrientationSample?>(null) }
    var prevRotationMatrix by remember { mutableStateOf<FloatArray?>(null) }
    var angleDeltaRad by remember { mutableStateOf(FloatArray(3)) }

    val hasMagnetometer = remember(positionManager) { positionManager.hasMagnetometer() }
    val hasProximity = remember(positionManager) { positionManager.hasProximitySensor() }
    val hasFusion = remember(positionManager) { positionManager.hasOrientationFusion() }

    LaunchedEffect(samplingDelay, orientationSource, selectedRemap) {
        val flow = when (orientationSource) {
            OrientationSource.FUSED -> positionManager.observeOrientation(samplingDelay)
            OrientationSource.REMAPPED -> positionManager.observeRemappedOrientation(selectedRemap, samplingDelay)
            OrientationSource.ROTATION_VECTOR -> positionManager.observeRotationVectorOrientation(
                useGameRotationVector = false,
                samplingDelay = samplingDelay,
            )
            OrientationSource.GAME_ROTATION_VECTOR -> positionManager.observeRotationVectorOrientation(
                useGameRotationVector = true,
                samplingDelay = samplingDelay,
            )
        }
        flow.collectLatest { sample ->
            orientation = sample
        }
    }

    LaunchedEffect(samplingDelay) {
        positionManager.observeMagneticField(samplingDelay).collectLatest { sample ->
            magneticField = sample
        }
    }

    LaunchedEffect(samplingDelay) {
        positionManager.observeMagneticInclination(samplingDelay).collectLatest { sample ->
            inclination = sample
        }
    }

    LaunchedEffect(samplingDelay) {
        positionManager.observeProximity(samplingDelay).collectLatest { sample ->
            proximity = sample
        }
    }

    LaunchedEffect(samplingDelay) {
        motionManager.observeRotationVector(samplingDelay = samplingDelay).collectLatest { rv ->
            rvOrientation = PositionSensorManager.computeOrientationFromRotationVector(
                rotationVector = floatArrayOf(rv.x, rv.y, rv.z, rv.scalar),
                timestamp = rv.timestamp,
            )
        }
    }

    LaunchedEffect(magneticField) {
        val r = FloatArray(9)
        val i = FloatArray(9)
        val ok = OrientationMath.computeRotationMatrix(
            gravity = floatArrayOf(0f, 0f, SensorManager.GRAVITY_EARTH),
            geomagnetic = floatArrayOf(magneticField.x, magneticField.y, magneticField.z),
            outR = r,
            outI = i,
        )
        if (ok) {
            val cameraR = PositionSensorManager.remapForCameraAxes(r)
            if (cameraR != null) {
                val camAngles = FloatArray(3)
                OrientationMath.computeOrientation(cameraR, camAngles)
                cameraRemappedOrientation = OrientationSample(
                    azimuthDegrees = OrientationMath.radiansToDegrees360(camAngles[0]),
                    pitchDegrees = OrientationMath.radiansToDegrees(camAngles[1]),
                    rollDegrees = OrientationMath.radiansToDegrees(camAngles[2]),
                    azimuthRad = camAngles[0],
                    pitchRad = camAngles[1],
                    rollRad = camAngles[2],
                    timestamp = magneticField.timestamp,
                )
            }
            val prev = prevRotationMatrix
            angleDeltaRad = if (prev != null) {
                PositionSensorManager.computeAngleChangeBetween(r, prev)
            } else {
                FloatArray(3)
            }
            prevRotationMatrix = r.copyOf()
        }
    }

    val mathCheckLabel = remember(magneticField) {
        val r = FloatArray(9)
        val i = FloatArray(9)
        val angles = FloatArray(3)
        val ok = OrientationMath.computeRotationMatrix(
            gravity = floatArrayOf(0f, 0f, SensorManager.GRAVITY_EARTH),
            geomagnetic = floatArrayOf(magneticField.x, magneticField.y, magneticField.z),
            outR = r,
            outI = i,
        )
        if (ok) {
            OrientationMath.computeOrientation(r, angles)
            val az = OrientationMath.radiansToDegrees360(angles[0])
            val pitch = OrientationMath.radiansToDegrees(angles[1])
            "Flat-ref Az=${az.toInt()}° Pitch=${pitch.toInt()}°"
        } else {
            "Flat-ref: awaiting field"
        }
    }

    val animatedAzimuth by animateFloatAsState(
        targetValue = orientation.azimuthDegrees,
        animationSpec = spring(stiffness = 300f),
        label = "azimuth",
    )

    val droid = MaterialTheme.droidColors
    val northColor = MaterialTheme.colorScheme.error
    val southColor = droid.info
    val tickInactiveColor = MaterialTheme.colorScheme.outline

    LabScrollPage(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "3D Compass & Orientation",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = getCardinalDirection(orientation.azimuthDegrees),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            AccuracyBadge(accuracy = orientation.accuracy)
        }

        LabChipSelector(
            options = OrientationSource.entries,
            selected = orientationSource,
            onSelect = { orientationSource = it },
            labelProvider = { it.label },
        )

        if (orientationSource == OrientationSource.REMAPPED) {
            LabChipSelector(
                options = ScreenRotationRemap.entries,
                selected = selectedRemap,
                onSelect = { selectedRemap = it },
                labelProvider = { it.name.replace("ROTATION_", "") + "°" },
            )
        }

        // Circular Rotating Compass Dial
        Box(
            modifier = Modifier
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(230.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DroidSpacing.lg)
                        .graphicsLayer { rotationZ = -animatedAzimuth },
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.width / 2f

                    for (i in 0 until 360 step 30) {
                        val angleRad = Math.toRadians(i.toDouble() - 90.0)
                        val tickLen = if (i % 90 == 0) 18f else 10f
                        val startX = (center.x + (radius - tickLen) * cos(angleRad)).toFloat()
                        val startY = (center.y + (radius - tickLen) * sin(angleRad)).toFloat()
                        val endX = (center.x + radius * cos(angleRad)).toFloat()
                        val endY = (center.y + radius * sin(angleRad)).toFloat()

                        val color = if (i == 0) northColor else tickInactiveColor
                        val stroke = if (i % 90 == 0) 3f else 1.5f
                        drawLine(
                            color = color,
                            start = Offset(startX, startY),
                            end = Offset(endX, endY),
                            strokeWidth = stroke,
                        )
                    }

                    val needlePath = Path().apply {
                        moveTo(center.x, center.y - radius + 22f)
                        lineTo(center.x - 14f, center.y)
                        lineTo(center.x + 14f, center.y)
                        close()
                    }
                    drawPath(needlePath, color = northColor)

                    val southPath = Path().apply {
                        moveTo(center.x, center.y + radius - 22f)
                        lineTo(center.x - 14f, center.y)
                        lineTo(center.x + 14f, center.y)
                        close()
                    }
                    drawPath(southPath, color = southColor)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${orientation.azimuthDegrees.toInt()}°",
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "HEADING",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }

        // 3D Tilt Visualizer
        LabSectionCard(
            title = "3D Artificial Horizon & Tilt",
            icon = Icons.Default.CompassCalibration,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(DroidSpacing.tileCorner))
                    .background(droid.terminalSurface),
                contentAlignment = Alignment.Center,
            ) {
                val horizonColor = droid.success
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = -orientation.rollDegrees
                            translationY = (orientation.pitchDegrees / 90f) * 60f
                        },
                ) {
                    val midY = size.height / 2f
                    drawLine(
                        color = horizonColor,
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 3f,
                    )
                    drawCircle(
                        color = horizonColor,
                        radius = 6f,
                        center = Offset(size.width / 2f, midY),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DroidSpacing.sm)
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Pitch: ${String.format(Locale.US, "%+.1f", orientation.pitchDegrees)}°",
                        color = droid.onTerminalSurface,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    )
                    Text(
                        text = "Roll: ${String.format(Locale.US, "%+.1f", orientation.rollDegrees)}°",
                        color = droid.onTerminalSurface,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        // Magnetic Field Strength Card
        LabSectionCard(
            title = "Geomagnetic Field Strength",
            icon = Icons.Default.Sensors,
            badge = {
                LabStatusBadge(
                    text = "${String.format(Locale.US, "%.1f", magneticField.totalFieldUt)} µT",
                    tone = LabTone.PRIMARY,
                )
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Bx: ${String.format(Locale.US, "%+.1f", magneticField.x)} µT",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = droid.chartPalette[5],
                )
                Text(
                    text = "By: ${String.format(Locale.US, "%+.1f", magneticField.y)} µT",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = droid.chartPalette[1],
                )
                Text(
                    text = "Bz: ${String.format(Locale.US, "%+.1f", magneticField.z)} µT",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = droid.chartPalette[0],
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Inclination: ${String.format(Locale.US, "%+.1f", inclination.inclinationDegrees)}° (${String.format(Locale.US, "%.2f", inclination.inclinationRadians)} rad)",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LabStatusBadge(
                    text = when {
                        !hasMagnetometer -> "No Mag"
                        inclination.isWithinEarthNominalRange -> "Earth Nominal"
                        else -> "Distorted Field"
                    },
                    tone = if (hasMagnetometer && inclination.isWithinEarthNominalRange) LabTone.SUCCESS else LabTone.ERROR,
                )
            }

            Text(
                text = mathCheckLabel,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.outline,
            )
        }

        // Orientation Diagnostics
        LabSectionCard(
            title = "Orientation Diagnostics",
            icon = Icons.Default.NearMe,
            tone = LabTone.INFO,
            badge = {
                LabStatusBadge(
                    text = if (hasFusion) "Fusion Ready" else "No Fusion",
                    tone = if (hasFusion) LabTone.SUCCESS else LabTone.WARNING,
                )
            },
        ) {
            val rvText = rvOrientation?.let {
                "Az=${it.azimuthDegrees.toInt()}° Pitch=${String.format(Locale.US, "%+.1f", it.pitchDegrees)}° Roll=${String.format(Locale.US, "%+.1f", it.rollDegrees)}°"
            } ?: "Awaiting rotation vector..."
            val camText = cameraRemappedOrientation?.let {
                "Az=${it.azimuthDegrees.toInt()}° Pitch=${String.format(Locale.US, "%+.1f", it.pitchDegrees)}° Roll=${String.format(Locale.US, "%+.1f", it.rollDegrees)}°"
            } ?: "Awaiting field matrix..."

            LabKeyValueRow("RotVec Euler", rvText, monospace = true)
            LabKeyValueRow("Camera Axes (X/Z)", camText, monospace = true)
            LabKeyValueRow(
                label = "Euler (rad)",
                value = "Az=${String.format(Locale.US, "%+.3f", orientation.azimuthRad)} P=${String.format(Locale.US, "%+.3f", orientation.pitchRad)} R=${String.format(Locale.US, "%+.3f", orientation.rollRad)} rad",
                monospace = true,
            )
            LabKeyValueRow(
                label = "Angle Delta",
                value = "ΔAz=${String.format(Locale.US, "%+.3f", angleDeltaRad[0])} ΔP=${String.format(Locale.US, "%+.3f", angleDeltaRad[1])} ΔR=${String.format(Locale.US, "%+.3f", angleDeltaRad[2])} rad",
                monospace = true,
                tone = LabTone.PRIMARY,
            )
        }

        // Proximity Sensor Card
        LabSectionCard(
            title = "Proximity Sensor",
            subtitle = if (hasProximity) "Distance: ${proximity.distanceCm} cm" else "Not supported",
            badge = {
                LabStatusBadge(
                    text = if (proximity.isNear) "NEAR (Obstructed)" else "FAR (Clear)",
                    tone = if (proximity.isNear) LabTone.ERROR else LabTone.SUCCESS,
                )
            },
        ) {
            LabKeyValueRow(
                label = "Hardware State",
                value = if (hasProximity) "${proximity.distanceCm} cm" else "Unavailable",
                monospace = true,
            )
            LabKeyValueRow(
                label = "Max Range",
                value = if (hasProximity) "${proximity.maxRangeCm} cm" else "Unavailable",
                monospace = true,
            )
        }
    }
}

/**
 * Displays a color-coded pill badge indicating the current sensor calibration accuracy level.
 */
@Composable
private fun AccuracyBadge(accuracy: Int) {
    val (text, tone) = when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "High Precision" to LabTone.SUCCESS
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "Medium Accuracy" to LabTone.WARNING
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "Low Accuracy" to LabTone.ERROR
        else -> "Unreliable / Calibrate" to LabTone.NEUTRAL
    }
    LabStatusBadge(text = text, tone = tone)
}

/**
 * Converts an azimuth angle in degrees to a human-readable cardinal or intercardinal direction label.
 */
private fun getCardinalDirection(deg: Float): String {
    val normalized = (deg % 360f + 360f) % 360f
    return when {
        normalized in 337.5f..360f || normalized in 0f..22.5f -> "North (N)"
        normalized in 22.5f..67.5f -> "North-East (NE)"
        normalized in 67.5f..112.5f -> "East (E)"
        normalized in 112.5f..157.5f -> "South-East (SE)"
        normalized in 157.5f..202.5f -> "South (S)"
        normalized in 202.5f..247.5f -> "South-West (SW)"
        normalized in 247.5f..292.5f -> "West (W)"
        else -> "North-West (NW)"
    }
}
