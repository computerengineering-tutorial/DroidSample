package com.example.droidsample.ui.sensors

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.sensors.CelestialGravity
import com.example.droidsample.sensors.FilterMode
import com.example.droidsample.sensors.HighPassFilter
import com.example.droidsample.sensors.LimitedAxesMotionSample
import com.example.droidsample.sensors.LowPassFilter
import com.example.droidsample.sensors.MotionSample
import com.example.droidsample.sensors.MotionSensorManager
import com.example.droidsample.sensors.RotationVectorSample
import com.example.droidsample.sensors.SamplingDelay
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale

private const val MAX_HISTORY_POINTS = 120

/**
 * Configuration option for a selectable motion sensor in [MotionOscilloscopeView].
 *
 * @property type Android [Sensor] type constant.
 * @property name Human-readable sensor display name with units.
 * @property defaultMaxY Default vertical full-scale bound for waveform plotting.
 */
data class MotionSensorOption(
    val type: Int,
    val name: String,
    val defaultMaxY: Float,
)

/**
 * Displays a real-time 3-axis oscilloscope waveform, numeric readouts, celestial gravity
 * comparison, rotation vector quaternion, and API 33+ limited-axes motion diagnostics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotionOscilloscopeView(
    samplingDelay: SamplingDelay,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val motionManager = remember(context) { MotionSensorManager(context) }

    val sensorOptions = remember(motionManager) {
        listOf(
            MotionSensorOption(Sensor.TYPE_ACCELEROMETER, "Accelerometer (m/s²)", 20f),
            MotionSensorOption(Sensor.TYPE_GYROSCOPE, "Gyroscope (rad/s)", 10f),
            MotionSensorOption(Sensor.TYPE_GRAVITY, "Gravity Vector (m/s²)", 15f),
            MotionSensorOption(Sensor.TYPE_LINEAR_ACCELERATION, "Linear Acceleration (m/s²)", 15f),
        )
    }

    var selectedSensor by remember { mutableStateOf(sensorOptions[0]) }
    var isSensorMenuExpanded by remember { mutableStateOf(false) }
    var filterMode by remember { mutableStateOf(FilterMode.NONE) }
    var cutoffFrequencyHz by remember { mutableFloatStateOf(2.0f) }
    var isPaused by remember { mutableStateOf(false) }
    var useGameRotationVector by remember { mutableStateOf(false) }
    var flushStatus by remember { mutableStateOf<String?>(null) }

    val sampleIntervalSec = remember(samplingDelay) {
        if (samplingDelay.delayUs > 0) samplingDelay.delayUs / 1_000_000f else 0.005f
    }
    val lowPassAlpha = remember(cutoffFrequencyHz, sampleIntervalSec) {
        LowPassFilter.computeAlpha(
            cutoffFrequencyHz = cutoffFrequencyHz,
            sampleIntervalSec = sampleIntervalSec,
        )
    }
    val highPassAlpha = remember(cutoffFrequencyHz, sampleIntervalSec) {
        HighPassFilter.computeAlpha(
            cutoffFrequencyHz = cutoffFrequencyHz,
            sampleIntervalSec = sampleIntervalSec,
        )
    }

    val lowPassFilter = remember { LowPassFilter(lowPassAlpha) }
    val highPassFilter = remember { HighPassFilter(highPassAlpha) }
    val diagnosticListener = remember {
        object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {}
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
    }

    val xHistory = remember { mutableStateListOf<Float>() }
    val yHistory = remember { mutableStateListOf<Float>() }
    val zHistory = remember { mutableStateListOf<Float>() }
    var currentSample by remember { mutableStateOf(MotionSample()) }
    var rotationSample by remember { mutableStateOf(RotationVectorSample()) }
    var limitedAxesSample by remember { mutableStateOf<LimitedAxesMotionSample?>(null) }

    val hasSelectedSensor = remember(selectedSensor.type, motionManager) {
        motionManager.hasSensor(selectedSensor.type)
    }
    val hasLimitedAxesAccel = remember(motionManager) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            motionManager.hasSensor(Sensor.TYPE_ACCELEROMETER_LIMITED_AXES)
    }

    LaunchedEffect(selectedSensor.type, samplingDelay, filterMode, isPaused, lowPassAlpha, highPassAlpha) {
        if (isPaused) return@LaunchedEffect

        xHistory.clear()
        yHistory.clear()
        zHistory.clear()

        motionManager.observeMotionSensor(
            sensorType = selectedSensor.type,
            samplingDelay = samplingDelay,
            filterMode = filterMode,
            filterAlpha = when (filterMode) {
                FilterMode.LOW_PASS -> lowPassAlpha
                FilterMode.HIGH_PASS -> highPassAlpha
                FilterMode.NONE -> 0.2f
            },
        ).collectLatest { sample ->
            currentSample = sample

            xHistory.add(sample.x)
            yHistory.add(sample.y)
            zHistory.add(sample.z)

            if (xHistory.size > MAX_HISTORY_POINTS) xHistory.removeAt(0)
            if (yHistory.size > MAX_HISTORY_POINTS) yHistory.removeAt(0)
            if (zHistory.size > MAX_HISTORY_POINTS) zHistory.removeAt(0)
        }
    }

    LaunchedEffect(useGameRotationVector, samplingDelay, isPaused) {
        if (isPaused) return@LaunchedEffect
        motionManager.observeRotationVector(
            useGameRotationVector = useGameRotationVector,
            samplingDelay = samplingDelay,
        ).collectLatest { rotationSample = it }
    }

    LaunchedEffect(hasLimitedAxesAccel, samplingDelay, isPaused) {
        if (!isPaused && hasLimitedAxesAccel && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            motionManager.observeLimitedAxesMotion(
                sensorType = Sensor.TYPE_ACCELEROMETER_LIMITED_AXES,
                samplingDelay = samplingDelay,
            ).collectLatest { limitedAxesSample = it }
        }
    }

    val closestGravity: CelestialGravity = remember(currentSample.magnitude) {
        MotionSensorManager.closestCelestialGravity(currentSample.magnitude)
    }

    val droid = MaterialTheme.droidColors
    val xColor = droid.chartPalette[5]
    val yColor = droid.chartPalette[1]
    val zColor = droid.chartPalette[0]
    val activeAlpha = when (filterMode) {
        FilterMode.LOW_PASS -> lowPassAlpha
        FilterMode.HIGH_PASS -> highPassAlpha
        FilterMode.NONE -> 1.0f
    }

    LabScrollPage(modifier = modifier) {
        // Top Controls: Sensor Dropdown & Pause/Resume
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        ) {
            ExposedDropdownMenuBox(
                expanded = isSensorMenuExpanded,
                onExpandedChange = { isSensorMenuExpanded = !isSensorMenuExpanded },
                modifier = Modifier.weight(1f),
            ) {
                OutlinedTextField(
                    value = selectedSensor.name,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Active Sensor") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isSensorMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(DroidSpacing.tileCorner),
                )
                ExposedDropdownMenu(
                    expanded = isSensorMenuExpanded,
                    onDismissRequest = { isSensorMenuExpanded = false },
                ) {
                    sensorOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.name) },
                            onClick = {
                                selectedSensor = option
                                isSensorMenuExpanded = false
                            },
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = { isPaused = !isPaused },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isPaused) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                ),
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = if (isPaused) "Resume" else "Pause",
                )
                Spacer(modifier = Modifier.width(DroidSpacing.xs))
                Text(if (isPaused) "Resume" else "Pause")
            }
        }

        // Filter Mode & Cutoff Controls
        LabSectionCard(
            title = "Signal Filter",
            subtitle = "LP α=${String.format(Locale.US, "%.3f", lowPassAlpha)} · HP α=${String.format(Locale.US, "%.3f", highPassAlpha)} · dt=${String.format(Locale.US, "%.3f", sampleIntervalSec)}s",
            icon = Icons.Default.Timeline,
        ) {
            LabChipSelector(
                options = FilterMode.entries,
                selected = filterMode,
                onSelect = { filterMode = it },
                labelProvider = {
                    when (it) {
                        FilterMode.NONE -> "Raw"
                        FilterMode.LOW_PASS -> "Low-Pass (Smooth)"
                        FilterMode.HIGH_PASS -> "High-Pass"
                    }
                },
            )

            LabLabeledSlider(
                label = "Cutoff (α=${String.format(Locale.US, "%.3f", activeAlpha)})",
                value = cutoffFrequencyHz,
                onValueChange = { cutoffFrequencyHz = it },
                valueText = "${String.format(Locale.US, "%.1f", cutoffFrequencyHz)} Hz",
                valueRange = 0.5f..10.0f,
            )
            LabKeyValueRow(
                label = "Active Sensor Type",
                value = "${currentSample.sensorType}",
                monospace = true,
            )
        }

        // Real-Time Value Badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
        ) {
            AxisValueCard(label = "X", value = currentSample.x, color = xColor, modifier = Modifier.weight(1f))
            AxisValueCard(label = "Y", value = currentSample.y, color = yColor, modifier = Modifier.weight(1f))
            AxisValueCard(label = "Z", value = currentSample.z, color = zColor, modifier = Modifier.weight(1f))
            AxisValueCard(
                label = "|V|",
                value = currentSample.magnitude,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f),
            )
        }

        // Oscilloscope Graph View on Canvas
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
            shape = RoundedCornerShape(DroidSpacing.cardCorner),
            colors = CardDefaults.cardColors(containerColor = droid.terminalSurface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(DroidSpacing.sm),
            ) {
                val gridColor = droid.terminalMuted.copy(alpha = 0.25f)
                val zeroColor = droid.onTerminalSurface.copy(alpha = 0.4f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val width = size.width
                    val height = size.height
                    val centerY = height / 2f

                    val numHGrids = 4
                    for (i in 0..numHGrids) {
                        val y = height * (i / numHGrids.toFloat())
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1f,
                        )
                    }

                    drawLine(
                        color = zeroColor,
                        start = Offset(0f, centerY),
                        end = Offset(width, centerY),
                        strokeWidth = 1.5f,
                    )

                    val maxVal = selectedSensor.defaultMaxY
                    fun scaleY(v: Float): Float {
                        val normalized = (v / maxVal).coerceIn(-1.5f, 1.5f)
                        return centerY - (normalized * (height / 3f))
                    }

                    fun drawTrace(history: List<Float>, color: Color) {
                        if (history.size < 2) return
                        val path = Path()
                        val stepX = width / (MAX_HISTORY_POINTS - 1).toFloat()

                        val startOffset = MAX_HISTORY_POINTS - history.size
                        path.moveTo(startOffset * stepX, scaleY(history[0]))

                        for (i in 1 until history.size) {
                            path.lineTo((startOffset + i) * stepX, scaleY(history[i]))
                        }

                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }

                    drawTrace(xHistory, xColor)
                    drawTrace(yHistory, yColor)
                    drawTrace(zHistory, zColor)
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(DroidSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LegendItem("X Axis", xColor)
                    LegendItem("Y Axis", yColor)
                    LegendItem("Z Axis", zColor)
                }
            }
        }

        // Hardware, Celestial Gravity & Filter/FIFO Controls
        LabSectionCard(title = "Hardware & FIFO Diagnostics") {
            LabBooleanRow(
                label = "Hardware Status",
                enabled = hasSelectedSensor,
                trueLabel = "Online",
                falseLabel = "Absent",
            )
            LabKeyValueRow(
                label = "Closest Gravity",
                value = "${closestGravity.displayName} (${String.format(Locale.US, "%.2f", closestGravity.gravityMs2)} m/s²)",
                monospace = true,
                tone = LabTone.PRIMARY,
            )
            LabActionRow(
                actions = listOf(
                    LabAction(
                        label = "Reset Filters",
                        icon = Icons.Default.Refresh,
                        style = LabActionStyle.OUTLINED,
                        onClick = {
                            lowPassFilter.reset()
                            highPassFilter.reset()
                            xHistory.clear()
                            yHistory.clear()
                            zHistory.clear()
                        },
                    ),
                    LabAction(
                        label = "Flush FIFO",
                        style = LabActionStyle.OUTLINED,
                        onClick = {
                            val flushed = motionManager.flushListener(diagnosticListener)
                            flushStatus = if (flushed) "FIFO Flushed" else "No active FIFO"
                        },
                    ),
                ),
            )
            flushStatus?.let { status ->
                LabBanner(message = status, tone = LabTone.INFO)
            }
        }

        // Rotation Vector Quaternion Card
        LabSectionCard(
            title = if (useGameRotationVector) "Game Rotation Vector" else "Rotation Vector (Quaternion)",
        ) {
            LabSwitchRow(
                title = "Use Game Rotation Vector",
                subtitle = "Magnetometer-free relative orientation",
                checked = useGameRotationVector,
                onCheckedChange = { useGameRotationVector = it },
            )
            LabKeyValueRow(
                label = "Quaternion (±${String.format(Locale.US, "%.2f", rotationSample.estimatedAccuracyRad)} rad)",
                value = "(${String.format(Locale.US, "%+.3f", rotationSample.x)}, ${String.format(Locale.US, "%+.3f", rotationSample.y)}, ${String.format(Locale.US, "%+.3f", rotationSample.z)}, w=${String.format(Locale.US, "%+.3f", rotationSample.scalar)})",
                monospace = true,
            )
            val unitQuaternion = remember(rotationSample) {
                MotionSensorManager.convertRotationVectorToQuaternion(
                    rotationVector = floatArrayOf(
                        rotationSample.x,
                        rotationSample.y,
                        rotationSample.z,
                        rotationSample.scalar,
                    ),
                    timestamp = rotationSample.timestamp,
                )
            }
            LabKeyValueRow(
                label = "Unit Quaternion",
                value = "(${String.format(Locale.US, "%+.3f", unitQuaternion.x)}, ${String.format(Locale.US, "%+.3f", unitQuaternion.y)}, ${String.format(Locale.US, "%+.3f", unitQuaternion.z)}, w=${String.format(Locale.US, "%+.3f", unitQuaternion.scalar)})",
                monospace = true,
            )
        }

        // Limited-Axes Motion Card (API 33+)
        limitedAxesSample?.let { limited ->
            LabSectionCard(title = "Limited-Axes Accelerometer (API 33+)") {
                LabKeyValueRow(
                    label = "Sensor Type",
                    value = "${limited.sensorType}",
                    monospace = true,
                )
                LabKeyValueRow(
                    label = "Axes",
                    value = "X=${String.format(Locale.US, "%+.2f", limited.x)} (${if (limited.xSupported) "OK" else "N/A"})  " +
                        "Y=${String.format(Locale.US, "%+.2f", limited.y)} (${if (limited.ySupported) "OK" else "N/A"})  " +
                        "Z=${String.format(Locale.US, "%+.2f", limited.z)} (${if (limited.zSupported) "OK" else "N/A"})",
                    monospace = true,
                )
            }
        }
    }
}

/**
 * Displays a labeled numeric value card for a single motion sensor axis (X, Y, Z, or magnitude).
 */
@Composable
private fun AxisValueCard(
    label: String,
    value: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = DroidSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = String.format(Locale.US, "%+.2f", value),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * Renders a color swatch and label representing one axis in the oscilloscope legend.
 */
@Composable
private fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(4.dp)
                .background(color, RoundedCornerShape(2.dp)),
        )
        Spacer(modifier = Modifier.width(DroidSpacing.xs))
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.droidColors.onTerminalSurface.copy(alpha = 0.85f),
            fontWeight = FontWeight.Medium,
        )
    }
}
