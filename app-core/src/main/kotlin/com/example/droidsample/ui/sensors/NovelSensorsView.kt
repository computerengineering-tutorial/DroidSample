package com.example.droidsample.ui.sensors

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompassCalibration
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.sensors.DevicePosture
import com.example.droidsample.sensors.HeadTrackerSample
import com.example.droidsample.sensors.HeadingSample
import com.example.droidsample.sensors.HingeAngleSample
import com.example.droidsample.sensors.NovelSensorManager
import com.example.droidsample.sensors.Pose6DofSample
import com.example.droidsample.sensors.SamplingDelay
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.resolveLabToneColors
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale

/**
 * Displays emerging and spatial hardware sensors managed by [NovelSensorManager], including
 * foldable hinge angle and [DevicePosture], API 33+ head tracker, true-north heading, and
 * 6-DoF pose tracking.
 */
@Composable
fun NovelSensorsView(
    samplingDelay: SamplingDelay,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val novelManager = remember(context) { NovelSensorManager(context) }

    val hasHinge = remember(novelManager) { novelManager.hasHingeAngleSensor() }
    val hasHeadTracker = remember(novelManager) { novelManager.hasHeadTrackerSensor() }
    val hasHeading = remember(novelManager) { novelManager.hasHeadingSensor() }
    val hasPose6Dof = remember(novelManager) { novelManager.hasPose6DofSensor() }

    var hingeSample by remember { mutableStateOf(HingeAngleSample()) }
    var headTrackerSample by remember { mutableStateOf(HeadTrackerSample()) }
    var headingSample by remember { mutableStateOf(HeadingSample()) }
    var pose6DofSample by remember { mutableStateOf(Pose6DofSample()) }

    LaunchedEffect(hasHinge, samplingDelay) {
        if (hasHinge) {
            novelManager.observeHingeAngle(samplingDelay).collectLatest { hingeSample = it }
        }
    }

    LaunchedEffect(hasHeadTracker, samplingDelay) {
        if (hasHeadTracker) {
            novelManager.observeHeadTracker(samplingDelay).collectLatest { headTrackerSample = it }
        }
    }

    LaunchedEffect(hasHeading, samplingDelay) {
        if (hasHeading) {
            novelManager.observeHeading(samplingDelay).collectLatest { headingSample = it }
        }
    }

    LaunchedEffect(hasPose6Dof, samplingDelay) {
        if (hasPose6Dof) {
            novelManager.observePose6Dof(samplingDelay).collectLatest { pose6DofSample = it }
        }
    }

    LabScrollPage(modifier = modifier) {
        LabSectionCard(
            title = "Novel & Spatial Sensors",
            subtitle = "Foldable hinge angle, head tracking, true-north heading, and 6-DoF pose",
            icon = Icons.Default.Sensors,
        ) {
            HingeAngleCard(
                hasHinge = hasHinge,
                sample = hingeSample,
            )
        }

        NovelSensorCard(
            title = "True-North Heading (API 33+)",
            isAvailable = hasHeading,
            icon = Icons.Default.CompassCalibration,
            tone = LabTone.SUCCESS,
        ) {
            LabKeyValueRow(
                label = "Heading",
                value = "${String.format(Locale.US, "%.1f", headingSample.headingDegrees)}°",
                monospace = true,
            )
            LabKeyValueRow(
                label = "Accuracy",
                value = "±${String.format(Locale.US, "%.1f", headingSample.accuracyDegrees)}°",
                monospace = true,
            )
        }

        NovelSensorCard(
            title = "Head Tracker (API 33+)",
            isAvailable = hasHeadTracker,
            icon = Icons.Default.Sensors,
            tone = LabTone.PRIMARY,
        ) {
            LabKeyValueRow(
                label = "Rotation (rad)",
                value = "rx=${String.format(Locale.US, "%+.3f", headTrackerSample.rx)}  ry=${String.format(Locale.US, "%+.3f", headTrackerSample.ry)}  rz=${String.format(Locale.US, "%+.3f", headTrackerSample.rz)}",
                monospace = true,
            )
            LabKeyValueRow(
                label = "Velocity (rad/s)",
                value = "vx=${String.format(Locale.US, "%+.3f", headTrackerSample.vx)}  vy=${String.format(Locale.US, "%+.3f", headTrackerSample.vy)}  vz=${String.format(Locale.US, "%+.3f", headTrackerSample.vz)}",
                monospace = true,
            )
            LabKeyValueRow(
                label = "Discontinuities",
                value = "${headTrackerSample.discontinuityCount}",
                monospace = true,
            )
        }

        NovelSensorCard(
            title = "6-DoF Pose (API 24+)",
            isAvailable = hasPose6Dof,
            icon = Icons.Default.Timeline,
            tone = LabTone.INFO,
        ) {
            LabKeyValueRow(
                label = "Quaternion",
                value = "(${String.format(Locale.US, "%+.3f", pose6DofSample.qx)}, ${String.format(Locale.US, "%+.3f", pose6DofSample.qy)}, ${String.format(Locale.US, "%+.3f", pose6DofSample.qz)}, w=${String.format(Locale.US, "%+.3f", pose6DofSample.qw)})",
                monospace = true,
            )
            LabKeyValueRow(
                label = "Translation (m)",
                value = "tx=${String.format(Locale.US, "%+.3f", pose6DofSample.tx)}  ty=${String.format(Locale.US, "%+.3f", pose6DofSample.ty)}  tz=${String.format(Locale.US, "%+.3f", pose6DofSample.tz)}",
                monospace = true,
            )
            LabKeyValueRow(
                label = "Delta Trans / Seq",
                value = "(${String.format(Locale.US, "%+.3f", pose6DofSample.deltaTx)}, ${String.format(Locale.US, "%+.3f", pose6DofSample.deltaTy)}, ${String.format(Locale.US, "%+.3f", pose6DofSample.deltaTz)})  #${pose6DofSample.sequenceNumber}",
                monospace = true,
            )
            LabKeyValueRow(
                label = "Delta Quaternion",
                value = "(${String.format(Locale.US, "%+.3f", pose6DofSample.deltaQx)}, ${String.format(Locale.US, "%+.3f", pose6DofSample.deltaQy)}, ${String.format(Locale.US, "%+.3f", pose6DofSample.deltaQz)}, w=${String.format(Locale.US, "%+.3f", pose6DofSample.deltaQw)})",
                monospace = true,
            )
        }
    }
}

/**
 * Displays the foldable hinge angle gauge and current [DevicePosture] classification.
 */
@Composable
private fun HingeAngleCard(
    hasHinge: Boolean,
    sample: HingeAngleSample,
) {
    val postureTone = when (sample.posture) {
        DevicePosture.CLOSED -> LabTone.ERROR
        DevicePosture.HALF_OPENED -> LabTone.WARNING
        DevicePosture.FLAT -> LabTone.SUCCESS
        DevicePosture.REVERSE_FLEX -> LabTone.INFO
        DevicePosture.FLIPPED -> LabTone.PRIMARY
        DevicePosture.UNKNOWN -> LabTone.NEUTRAL
    }
    val postureColor = if (sample.posture == DevicePosture.FLIPPED) {
        MaterialTheme.droidColors.chartPalette[3]
    } else {
        resolveLabToneColors(postureTone).accent
    }

    LabSectionCard(
        title = "Foldable Hinge Angle",
        subtitle = sample.posture.description,
        badge = {
            LabStatusBadge(
                text = if (hasHinge) sample.posture.displayName else "Unavailable",
                tone = if (hasHinge) postureTone else LabTone.ERROR,
            )
        },
    ) {
        Text(
            text = if (hasHinge) "${String.format(Locale.US, "%.1f", sample.angleDegrees)}°" else "No Hinge Sensor",
            style = MaterialTheme.typography.headlineMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )

        LinearProgressIndicator(
            progress = { (sample.angleDegrees / 360f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(DroidSpacing.xs)),
            color = postureColor,
            trackColor = postureColor.copy(alpha = 0.15f),
        )
    }
}

/**
 * Reusable card container for a novel/spatial sensor stream with an availability badge.
 */
@Composable
private fun NovelSensorCard(
    title: String,
    isAvailable: Boolean,
    icon: ImageVector,
    tone: LabTone,
    content: @Composable ColumnScope.() -> Unit,
) {
    LabSectionCard(
        title = title,
        icon = icon,
        tone = tone,
        badge = {
            LabStatusBadge(
                text = if (isAvailable) "Supported" else "Absent",
                tone = if (isAvailable) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        if (isAvailable) {
            content()
        } else {
            Text(
                text = "Hardware sensor not present on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
