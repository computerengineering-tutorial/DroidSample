package com.example.droidsample.ui.sensors

import android.Manifest
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.sensors.HealthSensorManager
import com.example.droidsample.sensors.SamplingDelay
import com.example.droidsample.sensors.StepCountSample
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale

private const val DAILY_GOAL_STEPS = 10_000f

/**
 * Displays step counter progress toward the daily goal, live step detector pulse events,
 * and a one-shot significant motion trigger card using [HealthSensorManager].
 */
@Composable
fun StepTrackerView(
    samplingDelay: SamplingDelay,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val healthManager = remember(context) { HealthSensorManager(context) }

    var hasPermission by remember { mutableStateOf(healthManager.hasActivityRecognitionPermission()) }
    val hasStepCounter = remember(healthManager) { healthManager.hasStepCounter() }
    val hasStepDetector = remember(healthManager) { healthManager.hasStepDetector() }
    val hasSignificantMotion = remember(healthManager) { healthManager.hasSignificantMotion() }

    var stepData by remember { mutableStateOf(StepCountSample()) }
    var lastDetectorTimestamp by remember { mutableLongStateOf(0L) }
    var isDetectorFlashing by remember { mutableStateOf(false) }

    var isSignificantMotionArmed by remember { mutableStateOf(false) }
    var significantMotionTriggered by remember { mutableStateOf(false) }
    val cancelTriggerListener = remember {
        object : TriggerEventListener() {
            override fun onTrigger(event: TriggerEvent?) {}
        }
    }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            listOf(Manifest.permission.ACTIVITY_RECOGNITION)
        } else {
            emptyList()
        }
    }
    val permissionState = rememberLabPermissionState(requiredPermissions) { results ->
        hasPermission = results[Manifest.permission.ACTIVITY_RECOGNITION] == true ||
            healthManager.hasActivityRecognitionPermission()
    }

    LaunchedEffect(hasPermission, samplingDelay) {
        if (!hasPermission) return@LaunchedEffect

        healthManager.observeStepCounter(samplingDelay).collectLatest { sample ->
            stepData = sample
        }
    }

    LaunchedEffect(hasPermission) {
        if (!hasPermission) return@LaunchedEffect

        healthManager.observeStepDetector().collectLatest { timestamp ->
            lastDetectorTimestamp = timestamp
            isDetectorFlashing = true
            delay(300)
            isDetectorFlashing = false
        }
    }

    val progressFraction = remember(stepData.sessionSteps) {
        (stepData.sessionSteps / DAILY_GOAL_STEPS).coerceIn(0f, 1f)
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "progress",
    )

    val droid = MaterialTheme.droidColors
    val pulseColor by animateColorAsState(
        targetValue = if (isDetectorFlashing) MaterialTheme.colorScheme.primary else droid.success,
        label = "pulseColor",
    )

    LabScrollPage(modifier = modifier) {
        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            LabPermissionBanner(
                state = permissionState,
                title = "Permission Required",
                description = "Activity recognition permission is required to read hardware step sensors.",
            )
        }

        // Circular Animated Step Progress Dial
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(230.dp)
                    .padding(DroidSpacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                val progressColor = droid.success
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 18.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset(
                        (size.width - diameter) / 2f,
                        (size.height - diameter) / 2f,
                    )

                    drawArc(
                        color = trackColor,
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )

                    drawArc(
                        color = progressColor,
                        startAngle = 135f,
                        sweepAngle = 270f * animatedProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                        contentDescription = null,
                        tint = pulseColor,
                        modifier = Modifier.size(36.dp),
                    )
                    Spacer(modifier = Modifier.height(DroidSpacing.xs))
                    Text(
                        text = "${stepData.sessionSteps}",
                        style = MaterialTheme.typography.headlineLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "SESSION STEPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Goal: ${DAILY_GOAL_STEPS.toInt()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (hasStepCounter) "Counter Online" else "Counter Absent",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasStepCounter) droid.success else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // Estimated Metrics Grid (Km, Kcal)
        val estimatedKm = stepData.sessionSteps * 0.00078f
        val estimatedKcal = stepData.sessionSteps * 0.042f

        LabMetricGrid(
            metrics = listOf(
                LabMetric(
                    label = "Distance",
                    value = "${String.format(Locale.US, "%.2f", estimatedKm)} km",
                    icon = Icons.AutoMirrored.Filled.DirectionsRun,
                    tone = LabTone.INFO,
                ),
                LabMetric(
                    label = "Calories",
                    value = "${estimatedKcal.toInt()} kcal",
                    icon = Icons.Default.LocalFireDepartment,
                    tone = LabTone.WARNING,
                ),
            ),
            columns = 2,
        )

        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Reset Session Step Counter",
                    icon = Icons.Default.Refresh,
                    style = LabActionStyle.OUTLINED,
                    onClick = {
                        healthManager.resetSessionSteps()
                        stepData = stepData.copy(sessionSteps = 0L)
                    },
                ),
            ),
        )

        // Step Detector & Boot Total Info Card
        LabSectionCard(
            title = "Hardware Step Detector",
            subtitle = when {
                !hasStepDetector -> "Step detector sensor not present"
                isDetectorFlashing -> "Step Pulse Detected!"
                else -> "Listening for per-step impacts..."
            },
            badge = {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(pulseColor),
                )
            },
        ) {
            LabKeyValueRow(
                label = "Total Boot Steps",
                value = "${stepData.totalBootSteps}",
                monospace = true,
                tone = LabTone.PRIMARY,
            )
            if (lastDetectorTimestamp > 0L) {
                LabKeyValueRow(
                    label = "Last Step Event (ns)",
                    value = "$lastDetectorTimestamp",
                    monospace = true,
                )
            }
        }

        // Significant Motion Trigger Card
        LabSectionCard(
            title = "Significant Motion Trigger",
            subtitle = if (hasSignificantMotion) {
                "Low-power trigger that fires once when prolonged movement (walking, driving) is detected."
            } else {
                "Significant motion trigger sensor is not present on this device."
            },
            icon = Icons.Default.NotificationsActive,
            tone = if (isSignificantMotionArmed) LabTone.WARNING else LabTone.NEUTRAL,
            badge = {
                LabStatusBadge(
                    text = if (isSignificantMotionArmed) "Armed" else "Disarmed",
                    tone = if (isSignificantMotionArmed) LabTone.WARNING else LabTone.NEUTRAL,
                )
            },
        ) {
            AnimatedVisibility(visible = significantMotionTriggered) {
                LabBanner(
                    message = "Significant Motion Event Dispatched!",
                    tone = LabTone.SUCCESS,
                )
            }

            LabActionRow(
                actions = buildList {
                    add(
                        LabAction(
                            label = if (isSignificantMotionArmed) "Awaiting Motion..." else "Arm Motion",
                            style = LabActionStyle.FILLED,
                            enabled = hasSignificantMotion && !isSignificantMotionArmed,
                            onClick = {
                                if (!isSignificantMotionArmed) {
                                    significantMotionTriggered = false
                                    val armed = healthManager.armSignificantMotionTrigger {
                                        significantMotionTriggered = true
                                        isSignificantMotionArmed = false
                                    }
                                    isSignificantMotionArmed = armed
                                }
                            },
                        ),
                    )
                    if (isSignificantMotionArmed) {
                        add(
                            LabAction(
                                label = "Cancel",
                                style = LabActionStyle.OUTLINED,
                                onClick = {
                                    healthManager.cancelSignificantMotionTrigger(cancelTriggerListener)
                                    isSignificantMotionArmed = false
                                },
                            ),
                        )
                    }
                },
            )
        }
    }
}
