package com.example.droidsample.ui.sensors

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompassCalibration
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.flow.collectLatest

/**
 * Displays emerging and spatial hardware sensors managed by [NovelSensorManager], including
 * foldable hinge angle and [DevicePosture], API 33+ head tracker, true-north heading, and
 * 6-DoF pose tracking.
 */
@Composable
fun NovelSensorsView(
    samplingDelay: SamplingDelay,
    modifier: Modifier = Modifier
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Novel & Spatial Sensors",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Foldable hinge angle, head tracking, true-north heading, and 6-DoF pose",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Foldable Hinge Angle & DevicePosture Card
        HingeAngleCard(
            hasHinge = hasHinge,
            sample = hingeSample
        )

        // True-North Heading Card (API 33+)
        NovelSensorCard(
            title = "True-North Heading (API 33+)",
            isAvailable = hasHeading,
            icon = Icons.Default.CompassCalibration,
            accentColor = Color(0xFF00897B)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Heading: ${String.format("%.1f", headingSample.headingDegrees)}°",
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Accuracy: ±${String.format("%.1f", headingSample.accuracyDegrees)}°",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Head Tracker Card (API 33+)
        NovelSensorCard(
            title = "Head Tracker (API 33+)",
            isAvailable = hasHeadTracker,
            icon = Icons.Default.Sensors,
            accentColor = Color(0xFF5E35B1)
        ) {
            Text(
                text = "Rotation (rad): rx=${String.format("%+.3f", headTrackerSample.rx)}  ry=${String.format("%+.3f", headTrackerSample.ry)}  rz=${String.format("%+.3f", headTrackerSample.rz)}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Velocity (rad/s): vx=${String.format("%+.3f", headTrackerSample.vx)}  vy=${String.format("%+.3f", headTrackerSample.vy)}  vz=${String.format("%+.3f", headTrackerSample.vz)}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Discontinuities: ${headTrackerSample.discontinuityCount}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 6-DoF Pose Card (API 24+)
        NovelSensorCard(
            title = "6-DoF Pose (API 24+)",
            isAvailable = hasPose6Dof,
            icon = Icons.Default.Timeline,
            accentColor = Color(0xFF1E88E5)
        ) {
            Text(
                text = "Quaternion: (${String.format("%+.3f", pose6DofSample.qx)}, ${String.format("%+.3f", pose6DofSample.qy)}, ${String.format("%+.3f", pose6DofSample.qz)}, w=${String.format("%+.3f", pose6DofSample.qw)})",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Translation (m): tx=${String.format("%+.3f", pose6DofSample.tx)}  ty=${String.format("%+.3f", pose6DofSample.ty)}  tz=${String.format("%+.3f", pose6DofSample.tz)}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Delta Trans: (${String.format("%+.3f", pose6DofSample.deltaTx)}, ${String.format("%+.3f", pose6DofSample.deltaTy)}, ${String.format("%+.3f", pose6DofSample.deltaTz)})  Seq #${pose6DofSample.sequenceNumber}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    sample: HingeAngleSample
) {
    val postureColor = when (sample.posture) {
        DevicePosture.CLOSED -> Color(0xFFE53935)
        DevicePosture.HALF_OPENED -> Color(0xFFFB8C00)
        DevicePosture.FLAT -> Color(0xFF43A047)
        DevicePosture.REVERSE_FLEX -> Color(0xFF1E88E5)
        DevicePosture.FLIPPED -> Color(0xFF8E24AA)
        DevicePosture.UNKNOWN -> Color.Gray
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Foldable Hinge Angle",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (hasHinge) postureColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (hasHinge) sample.posture.displayName else "Unavailable",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (hasHinge) postureColor else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (hasHinge) "${String.format("%.1f", sample.angleDegrees)}°" else "No Hinge Sensor",
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = sample.posture.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { (sample.angleDegrees / 360f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = postureColor,
                trackColor = postureColor.copy(alpha = 0.15f)
            )
        }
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
    accentColor: Color,
    content: @Composable () -> Unit
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isAvailable) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (isAvailable) "Supported" else "Absent",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isAvailable) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (isAvailable) {
                content()
            } else {
                Text(
                    text = "Hardware sensor not present on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
