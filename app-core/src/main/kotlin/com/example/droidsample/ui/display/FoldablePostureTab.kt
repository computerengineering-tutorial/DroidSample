package com.example.droidsample.ui.display

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.droidsample.display.FoldablePosture
import com.example.droidsample.display.FoldablePostureState
import com.example.droidsample.display.FoldablePostureTracker
import com.example.droidsample.display.HingeBounds
import com.example.droidsample.display.WindowMetricsSnapshot
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive tab displaying live [FoldablePostureTracker] posture updates, hinge geometry,
 * and [WindowMetricsSnapshot] bounds.
 */
@Composable
internal fun FoldablePostureTab(
    tracker: FoldablePostureTracker,
    activity: Activity?,
    modifier: Modifier = Modifier,
) {
    val postureFlow = remember(tracker, activity) { activity?.let { tracker.observePosture(it) } }
    val liveState by (postureFlow?.collectAsState(initial = FoldablePostureState())
        ?: remember { mutableStateOf(FoldablePostureState()) })

    var manualMetrics by remember { mutableStateOf<WindowMetricsSnapshot?>(null) }
    var metricsError by remember { mutableStateOf<String?>(null) }
    var previewPosture by remember { mutableStateOf<FoldablePosture?>(null) }

    fun refreshMetrics() {
        if (activity == null) {
            metricsError = "Activity unavailable for WindowMetricsCalculator"
            return
        }
        tracker.computeWindowMetrics(activity)
            .onSuccess { manualMetrics = it; metricsError = null }
            .onFailure { metricsError = it.message ?: "Failed to compute window metrics" }
    }

    LaunchedEffect(tracker, activity) { if (activity != null) refreshMetrics() }

    val displayedState = remember(liveState, previewPosture, manualMetrics) {
        val baseMetrics = liveState.windowMetrics ?: manualMetrics
        if (previewPosture == null) liveState.copy(windowMetrics = baseMetrics)
        else buildPreviewState(previewPosture!!, baseMetrics)
    }

    LabTabPage(modifier = modifier) {
        if (activity == null) {
            item {
                LabBanner(
                    message = "No host Activity found in Context. Live WindowInfoTracker posture updates require an Activity; preview postures remain interactive.",
                    title = "Activity Unavailable",
                    tone = LabTone.WARNING,
                )
            }
        }

        item {
            LabMetricCard(
                title = "Posture Telemetry",
                columns = 3,
                metrics = listOf(
                    LabMetric("Posture", displayedState.postureName, Icons.Default.AspectRatio, if (displayedState.isFoldable) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Orientation", displayedState.orientation, Icons.Default.ScreenRotation, LabTone.INFO),
                    LabMetric("Separating", if (displayedState.isSeparating) "Yes" else "No", Icons.Default.VerticalSplit, if (displayedState.isSeparating) LabTone.PRIMARY else LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabSectionCard(
                title = "Posture Source",
                subtitle = previewPosture?.let { "Previewing simulated ${it.label} posture" }
                    ?: "Showing live Jetpack WindowInfoTracker telemetry",
            ) {
                LabChipSelector(
                    options = listOf<FoldablePosture?>(null) + FoldablePosture.entries,
                    selected = previewPosture,
                    onSelect = { previewPosture = it },
                    labelProvider = { it?.label ?: "Live" },
                    scrollable = true,
                )
            }
        }

        item { PostureDiagramCard(state = displayedState) }

        item {
            LabSectionCard(
                title = "Foldable Posture State",
                badge = {
                    LabStatusBadge(
                        text = displayedState.postureName,
                        tone = if (displayedState.isFoldable) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabKeyValueList(
                    "Posture Enum" to displayedState.posture.label,
                    "Orientation" to displayedState.orientation,
                    "Occlusion Type" to displayedState.occlusionType,
                    "Hinge Bounds" to (displayedState.hingeBounds?.let {
                        "[${it.left}, ${it.top}, ${it.right}, ${it.bottom}] (${it.widthPx} × ${it.heightPx} px)"
                    } ?: "None"),
                    monospace = true,
                )
                LabBooleanList(
                    "Is Foldable" to displayedState.isFoldable,
                    "Is Separating" to displayedState.isSeparating,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
            }
        }

        item {
            LabSectionCard(title = "WindowMetricsCalculator", icon = Icons.Default.AspectRatio) {
                val metrics = displayedState.windowMetrics
                if (metrics != null) {
                    LabKeyValueList(
                        "Current Window (px)" to "${metrics.currentWidthPx} × ${metrics.currentHeightPx} px",
                        "Current Window (dp)" to "${metrics.currentWidthDp.roundToInt()} × ${metrics.currentHeightDp.roundToInt()} dp",
                        "Maximum Window (px)" to "${metrics.maxWidthPx} × ${metrics.maxHeightPx} px",
                        "Display Density" to String.format(Locale.US, "%.2fx", metrics.density),
                        monospace = true,
                    )
                } else {
                    Text(
                        text = "Window metrics not yet computed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (metricsError != null) {
                    LabBanner(message = metricsError.orEmpty(), tone = LabTone.ERROR)
                }
                LabActionRow(listOf(LabAction("Recompute WindowMetrics", ::refreshMetrics, Icons.Default.Refresh)))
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

    LabSectionCard(title = "Hinge & Window Geometry") {
        Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
            val frameWidth = size.width * 0.65f
            val frameHeight = size.height * 0.85f
            val left = (size.width - frameWidth) / 2f
            val top = (size.height - frameHeight) / 2f

            drawRoundRect(surfaceVariantColor, Offset(left, top), Size(frameWidth, frameHeight), CornerRadius(16f, 16f))
            drawRoundRect(outlineColor, Offset(left, top), Size(frameWidth, frameHeight), CornerRadius(16f, 16f), style = Stroke(width = 4f))

            if (state.isFoldable && state.hingeBounds != null) {
                if (state.orientation == "HORIZONTAL") {
                    val centerY = top + frameHeight / 2f
                    drawRect(hingeColor.copy(alpha = 0.45f), Offset(left + 4f, centerY - 6f), Size(frameWidth - 8f, 12f))
                    drawLine(hingeColor, Offset(left, centerY), Offset(left + frameWidth, centerY), strokeWidth = 4f)
                } else {
                    val centerX = left + frameWidth / 2f
                    drawRect(hingeColor.copy(alpha = 0.45f), Offset(centerX - 6f, top + 4f), Size(12f, frameHeight - 8f))
                    drawLine(hingeColor, Offset(centerX, top), Offset(centerX, top + frameHeight), strokeWidth = 4f)
                }
            } else {
                drawLine(
                    onSurfaceVariant.copy(alpha = 0.25f),
                    Offset(left + 16f, top + frameHeight / 2f),
                    Offset(left + frameWidth - 16f, top + frameHeight / 2f),
                    strokeWidth = 2f,
                )
            }
        }
    }
}

/**
 * Constructs a simulated [FoldablePostureState] for previewing the given [posture].
 */
private fun buildPreviewState(posture: FoldablePosture, metrics: WindowMetricsSnapshot?): FoldablePostureState {
    val w = metrics?.currentWidthPx?.takeIf { it > 0 } ?: 1800
    val h = metrics?.currentHeightPx?.takeIf { it > 0 } ?: 2200
    return when (posture) {
        FoldablePosture.FLAT -> FoldablePostureState(true, posture.label, "VERTICAL", "NONE", false, HingeBounds(w / 2, 0, w / 2, h), posture, metrics)
        FoldablePosture.BOOK -> FoldablePostureState(true, posture.label, "VERTICAL", "FULL", true, HingeBounds(w / 2 - 12, 0, w / 2 + 12, h), posture, metrics)
        FoldablePosture.TABLETOP -> FoldablePostureState(true, posture.label, "HORIZONTAL", "FULL", true, HingeBounds(0, h / 2 - 12, w, h / 2 + 12), posture, metrics)
        FoldablePosture.HALF_OPENED -> FoldablePostureState(true, posture.label, "UNKNOWN", "NONE", true, HingeBounds(w / 2 - 8, 0, w / 2 + 8, h), posture, metrics)
        FoldablePosture.NOT_FOLDABLE -> FoldablePostureState(false, posture.label, "NONE", "NONE", false, null, posture, metrics)
    }
}
