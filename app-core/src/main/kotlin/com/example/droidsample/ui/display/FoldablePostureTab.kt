package com.example.droidsample.ui.display

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.display.FoldablePosture
import com.example.droidsample.display.FoldablePostureState
import com.example.droidsample.display.FoldablePostureTracker
import com.example.droidsample.display.HingeBounds
import com.example.droidsample.display.WindowMetricsSnapshot
import kotlin.math.roundToInt

/**
 * Interactive tab displaying live [FoldablePostureTracker] posture updates, hinge geometry,
 * and [WindowMetricsSnapshot] bounds.
 */
@Composable
internal fun FoldablePostureTab(
    tracker: FoldablePostureTracker,
    activity: Activity?,
    modifier: Modifier = Modifier
) {
    val postureFlow = remember(tracker, activity) {
        activity?.let { tracker.observePosture(it) }
    }
    val liveState by (postureFlow?.collectAsState(initial = FoldablePostureState())
        ?: remember { mutableStateOf(FoldablePostureState()) })

    var manualMetrics by remember { mutableStateOf<WindowMetricsSnapshot?>(null) }
    var metricsError by remember { mutableStateOf<String?>(null) }
    var previewPosture by remember { mutableStateOf<FoldablePosture?>(null) }

    LaunchedEffect(tracker, activity) {
        if (activity != null) {
            tracker.computeWindowMetrics(activity)
                .onSuccess {
                    manualMetrics = it
                    metricsError = null
                }
                .onFailure { error ->
                    metricsError = error.message ?: "Failed to compute window metrics"
                }
        }
    }

    val displayedState = remember(liveState, previewPosture, manualMetrics) {
        val baseMetrics = liveState.windowMetrics ?: manualMetrics
        if (previewPosture == null) {
            liveState.copy(windowMetrics = baseMetrics)
        } else {
            buildPreviewState(previewPosture!!, baseMetrics)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activity == null) {
            InfoBanner(
                message = "No host Activity found in Context. Live WindowInfoTracker posture " +
                    "updates require an Activity; preview postures remain interactive."
            )
        }

        // Posture Mode Selector (Live vs Preview)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Posture Source",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (previewPosture == null) {
                        "Showing live Jetpack WindowInfoTracker telemetry"
                    } else {
                        "Previewing simulated ${previewPosture?.label} posture"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = previewPosture == null,
                        onClick = { previewPosture = null },
                        label = { Text("Live") }
                    )
                    FoldablePosture.entries.forEach { posture ->
                        FilterChip(
                            selected = previewPosture == posture,
                            onClick = { previewPosture = posture },
                            label = { Text(posture.label) }
                        )
                    }
                }
            }
        }

        // Visual Posture & Hinge Diagram
        PostureDiagramCard(state = displayedState)

        // Foldable Posture Details
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Foldable Posture State",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    StatusBadge(
                        text = displayedState.postureName,
                        highlighted = displayedState.isFoldable
                    )
                }
                HorizontalDivider()
                MetricRow("Posture Enum", displayedState.posture.label)
                MetricRow("Is Foldable", if (displayedState.isFoldable) "Yes" else "No")
                MetricRow("Orientation", displayedState.orientation)
                MetricRow("Occlusion Type", displayedState.occlusionType)
                MetricRow("Is Separating", if (displayedState.isSeparating) "Yes" else "No")
                MetricRow(
                    "Hinge Bounds",
                    displayedState.hingeBounds?.let { bounds ->
                        "[${bounds.left}, ${bounds.top}, ${bounds.right}, ${bounds.bottom}] " +
                            "(${bounds.widthPx} × ${bounds.heightPx} px)"
                    } ?: "None"
                )
            }
        }

        // WindowMetrics Card + Interactive Action
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "WindowMetricsCalculator",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider()

                val metrics = displayedState.windowMetrics
                if (metrics != null) {
                    MetricRow(
                        "Current Window (px)",
                        "${metrics.currentWidthPx} × ${metrics.currentHeightPx} px"
                    )
                    MetricRow(
                        "Current Window (dp)",
                        "${metrics.currentWidthDp.roundToInt()} × ${metrics.currentHeightDp.roundToInt()} dp"
                    )
                    MetricRow(
                        "Maximum Window (px)",
                        "${metrics.maxWidthPx} × ${metrics.maxHeightPx} px"
                    )
                    MetricRow("Display Density", String.format("%.2fx", metrics.density))
                } else {
                    Text(
                        text = "Window metrics not yet computed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (metricsError != null) {
                    Text(
                        text = metricsError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        if (activity != null) {
                            tracker.computeWindowMetrics(activity)
                                .onSuccess {
                                    manualMetrics = it
                                    metricsError = null
                                }
                                .onFailure { error ->
                                    metricsError = error.message ?: "Failed to compute window metrics"
                                }
                        } else {
                            metricsError = "Activity unavailable for WindowMetricsCalculator"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text("Recompute WindowMetrics")
                }
            }
        }
    }
}

/**
 * Visualizes the current window and hinge geometry from [FoldablePostureState].
 */
@Composable
private fun PostureDiagramCard(state: FoldablePostureState) {
    val outlineColor = MaterialTheme.colorScheme.primary
    val hingeColor = MaterialTheme.colorScheme.tertiary
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Hinge & Window Geometry",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                val frameWidth = size.width * 0.65f
                val frameHeight = size.height * 0.85f
                val left = (size.width - frameWidth) / 2f
                val top = (size.height - frameHeight) / 2f

                drawRoundRect(
                    color = surfaceVariantColor,
                    topLeft = Offset(left, top),
                    size = Size(frameWidth, frameHeight),
                    cornerRadius = CornerRadius(16f, 16f)
                )
                drawRoundRect(
                    color = outlineColor,
                    topLeft = Offset(left, top),
                    size = Size(frameWidth, frameHeight),
                    cornerRadius = CornerRadius(16f, 16f),
                    style = Stroke(width = 4f)
                )

                val hinge = state.hingeBounds
                if (state.isFoldable && hinge != null) {
                    val isHorizontal = state.orientation == "HORIZONTAL"
                    if (isHorizontal) {
                        val centerY = top + frameHeight / 2f
                        drawRect(
                            color = hingeColor.copy(alpha = 0.45f),
                            topLeft = Offset(left + 4f, centerY - 6f),
                            size = Size(frameWidth - 8f, 12f)
                        )
                        drawLine(
                            color = hingeColor,
                            start = Offset(left, centerY),
                            end = Offset(left + frameWidth, centerY),
                            strokeWidth = 4f
                        )
                    } else {
                        val centerX = left + frameWidth / 2f
                        drawRect(
                            color = hingeColor.copy(alpha = 0.45f),
                            topLeft = Offset(centerX - 6f, top + 4f),
                            size = Size(12f, frameHeight - 8f)
                        )
                        drawLine(
                            color = hingeColor,
                            start = Offset(centerX, top),
                            end = Offset(centerX, top + frameHeight),
                            strokeWidth = 4f
                        )
                    }
                } else {
                    drawLine(
                        color = onSurfaceVariant.copy(alpha = 0.25f),
                        start = Offset(left + 16f, top + frameHeight / 2f),
                        end = Offset(left + frameWidth - 16f, top + frameHeight / 2f),
                        strokeWidth = 2f
                    )
                }
            }
        }
    }
}

/**
 * Constructs a simulated [FoldablePostureState] for previewing the given [posture].
 */
private fun buildPreviewState(
    posture: FoldablePosture,
    metrics: WindowMetricsSnapshot?
): FoldablePostureState {
    val width = metrics?.currentWidthPx?.takeIf { it > 0 } ?: 1800
    val height = metrics?.currentHeightPx?.takeIf { it > 0 } ?: 2200
    return when (posture) {
        FoldablePosture.FLAT -> FoldablePostureState(
            isFoldable = true,
            postureName = posture.label,
            orientation = "VERTICAL",
            occlusionType = "NONE",
            isSeparating = false,
            hingeBounds = HingeBounds(width / 2, 0, width / 2, height),
            posture = posture,
            windowMetrics = metrics
        )
        FoldablePosture.BOOK -> FoldablePostureState(
            isFoldable = true,
            postureName = posture.label,
            orientation = "VERTICAL",
            occlusionType = "FULL",
            isSeparating = true,
            hingeBounds = HingeBounds(width / 2 - 12, 0, width / 2 + 12, height),
            posture = posture,
            windowMetrics = metrics
        )
        FoldablePosture.TABLETOP -> FoldablePostureState(
            isFoldable = true,
            postureName = posture.label,
            orientation = "HORIZONTAL",
            occlusionType = "FULL",
            isSeparating = true,
            hingeBounds = HingeBounds(0, height / 2 - 12, width, height / 2 + 12),
            posture = posture,
            windowMetrics = metrics
        )
        FoldablePosture.HALF_OPENED -> FoldablePostureState(
            isFoldable = true,
            postureName = posture.label,
            orientation = "UNKNOWN",
            occlusionType = "NONE",
            isSeparating = true,
            hingeBounds = HingeBounds(width / 2 - 8, 0, width / 2 + 8, height),
            posture = posture,
            windowMetrics = metrics
        )
        FoldablePosture.NOT_FOLDABLE -> FoldablePostureState(
            isFoldable = false,
            postureName = posture.label,
            orientation = "NONE",
            occlusionType = "NONE",
            isSeparating = false,
            hingeBounds = null,
            posture = posture,
            windowMetrics = metrics
        )
    }
}

/**
 * Renders a two-column key-value metric row.
 */
@Composable
internal fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Compact pill badge indicating a status label with optional primary highlighting.
 */
@Composable
internal fun StatusBadge(
    text: String,
    highlighted: Boolean
) {
    Surface(
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

/**
 * Informational banner card displaying an icon alongside [message].
 */
@Composable
internal fun InfoBanner(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
