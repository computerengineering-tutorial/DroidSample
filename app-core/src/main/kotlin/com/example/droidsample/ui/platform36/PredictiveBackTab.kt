package com.example.droidsample.ui.platform36

import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.platform36.PredictiveBackPhase
import com.example.droidsample.platform36.PredictiveBackStateModel
import com.example.droidsample.platform36.PredictiveBackSwipeEdge
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

/**
 * Interactive tab for intercepting predictive back gestures and simulating back gesture telemetry.
 */
@Composable
internal fun PredictiveBackTab(
    model: PredictiveBackStateModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var interceptBack by rememberSaveable { mutableStateOf(true) }
    var simProgress by rememberSaveable { mutableFloatStateOf(0.35f) }
    var simEdge by rememberSaveable { mutableStateOf(PredictiveBackSwipeEdge.LEFT) }

    PredictiveBackHandler(enabled = interceptBack) { progressFlow ->
        model.trackBackGesture(progressFlow)
    }

    val translationSign = when (state.swipeEdge) {
        PredictiveBackSwipeEdge.LEFT -> 1f
        PredictiveBackSwipeEdge.RIGHT -> -1f
        PredictiveBackSwipeEdge.NONE, PredictiveBackSwipeEdge.UNKNOWN -> 0f
    }

    val phaseTone = when (state.phase) {
        PredictiveBackPhase.IDLE -> LabTone.NEUTRAL
        PredictiveBackPhase.IN_PROGRESS -> LabTone.WARNING
        PredictiveBackPhase.COMMITTED -> LabTone.SUCCESS
        PredictiveBackPhase.CANCELLED -> LabTone.ERROR
    }

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = "Gesture Telemetry",
            icon = Icons.Default.Gesture,
            badge = { LabStatusBadge(text = state.phase.name, tone = phaseTone) },
            metrics = listOf(
                LabMetric("Progress", "${(state.progress * 100).roundToInt()}%", Icons.AutoMirrored.Filled.TrendingUp, LabTone.PRIMARY),
                LabMetric("Peak", "${(state.peakProgress * 100).roundToInt()}%", Icons.Default.Gesture, LabTone.INFO),
                LabMetric("Completed", "${state.completedGesturesCount}", Icons.Default.CheckCircle, LabTone.SUCCESS),
                LabMetric("Cancelled", "${state.cancelledGesturesCount}", Icons.Default.Cancel, LabTone.WARNING),
            ),
        )

        LabSectionCard(title = "PredictiveBackHandler", icon = Icons.Default.Gesture) {
            LabSwitchRow(
                title = "Intercept system back",
                subtitle = if (interceptBack) "Intercepting system back gestures into telemetry" else "Disabled — system back navigates normally",
                checked = interceptBack,
                onCheckedChange = { interceptBack = it },
            )
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                LabBanner("Live system Predictive Back animations require Android 14 (API 34+). Current API: ${Build.VERSION.SDK_INT}. Use the simulator below to test telemetry.", tone = LabTone.INFO)
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = state.progress.coerceIn(0f, 1f)
                        val scale = 1f - (p * 0.10f)
                        scaleX = scale
                        scaleY = scale
                        translationX = translationSign * p * 48f
                        alpha = 1f - (p * 0.2f)
                    },
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Gesture Preview", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                        LabStatusBadge(text = state.phase.name, tone = phaseTone)
                    }
                    LinearProgressIndicator(progress = { state.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Progress: ${(state.progress * 100).roundToInt()}% • Edge: ${state.swipeEdge.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        LabInfoSection(
            "Telemetry Snapshot",
            "Phase" to state.phase.name,
            "Progress" to "${(state.progress * 100).roundToInt()}%",
            "Peak Progress" to "${(state.peakProgress * 100).roundToInt()}%",
            "Swipe Edge" to state.swipeEdge.name,
            "Touch Coordinates" to "(${state.touchX.roundToInt()}, ${state.touchY.roundToInt()})",
            "Completed Gestures" to state.completedGesturesCount.toString(),
            "Cancelled Gestures" to state.cancelledGesturesCount.toString(),
            "Last Event Timestamp" to if (state.lastEventTimestampMs == 0L) "—" else "${state.lastEventTimestampMs} ms",
            monospace = true,
        )

        LabSectionCard(title = "Gesture Simulator") {
            LabLabeledSlider(
                label = "Simulated Progress",
                value = simProgress,
                onValueChange = { value ->
                    simProgress = value
                    if (state.phase == PredictiveBackPhase.IN_PROGRESS) {
                        model.onBackProgressed(createBackEvent(progress = value, edge = simEdge))
                    }
                },
                valueText = "${(simProgress * 100).roundToInt()}%",
            )
            LabChipSelector(listOf(PredictiveBackSwipeEdge.LEFT, PredictiveBackSwipeEdge.RIGHT, PredictiveBackSwipeEdge.NONE), simEdge, { simEdge = it }, { it.name })
            LabActionRow(
                listOf(
                    LabAction("Start", { model.onBackStarted(createBackEvent(progress = simProgress, edge = simEdge)) }, style = LabActionStyle.TONAL),
                    LabAction("Progress", { model.onBackProgressed(createBackEvent(progress = simProgress, edge = simEdge)) }, style = LabActionStyle.TONAL),
                    LabAction("Commit", { model.onBackCommitted(); onShowMessage("Back gesture committed") }, style = LabActionStyle.FILLED),
                    LabAction("Cancel", { model.onBackCancelled(); onShowMessage("Back gesture cancelled") }, style = LabActionStyle.OUTLINED),
                    LabAction("Reset Telemetry", { model.resetTelemetry(); onShowMessage("Predictive back telemetry reset") }, style = LabActionStyle.DESTRUCTIVE),
                ),
            )
        }
    }
}

/**
 * Builds a [BackEventCompat] for simulated back gestures from normalized [progress] and swipe [edge].
 */
private fun createBackEvent(
    progress: Float,
    edge: PredictiveBackSwipeEdge,
): BackEventCompat {
    val swipeEdgeInt = when (edge) {
        PredictiveBackSwipeEdge.LEFT -> BackEventCompat.EDGE_LEFT
        PredictiveBackSwipeEdge.RIGHT -> BackEventCompat.EDGE_RIGHT
        PredictiveBackSwipeEdge.NONE, PredictiveBackSwipeEdge.UNKNOWN -> BackEventCompat.EDGE_NONE
    }
    val touchX = when (edge) {
        PredictiveBackSwipeEdge.LEFT -> 24f + progress * 300f
        PredictiveBackSwipeEdge.RIGHT -> 1000f - progress * 300f
        else -> 500f
    }
    return BackEventCompat(
        touchX = touchX,
        touchY = 640f,
        progress = progress.coerceIn(0f, 1f),
        swipeEdge = swipeEdgeInt,
    )
}
