package com.example.droidsample.ui.platform36

import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import kotlin.math.roundToInt

/**
 * Interactive tab for intercepting predictive back gestures and simulating back gesture telemetry.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PredictiveBackTab(
    model: PredictiveBackStateModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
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
        PredictiveBackSwipeEdge.NONE,
        PredictiveBackSwipeEdge.UNKNOWN -> 0f
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Handler Toggle & Live Preview Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PredictiveBackHandler",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (interceptBack) {
                                "Intercepting system back gestures into telemetry"
                            } else {
                                "Disabled — system back navigates normally"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = interceptBack,
                        onCheckedChange = { interceptBack = it }
                    )
                }

                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    Text(
                        text = "Live system Predictive Back animations require Android 14 (API 34+). Current API: ${Build.VERSION.SDK_INT}. Use the simulator below to test telemetry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Animated preview surface driven by live gesture progress
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = state.progress.coerceIn(0f, 1f)
                            val scale = 1f - (p * 0.10f)
                            scaleX = scale
                            scaleY = scale
                            translationX = translationSign * p * 48f
                            alpha = 1f - (p * 0.2f)
                        }
                ) {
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
                                text = "Gesture Preview",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                            PhaseBadge(state.phase)
                        }
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Progress: ${(state.progress * 100).roundToInt()}% • Edge: ${state.swipeEdge.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Telemetry Readout Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Telemetry Snapshot",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TelemetryRow("Phase", state.phase.name)
                TelemetryRow("Progress", "${(state.progress * 100).roundToInt()}%")
                TelemetryRow("Peak Progress", "${(state.peakProgress * 100).roundToInt()}%")
                TelemetryRow("Swipe Edge", state.swipeEdge.name)
                TelemetryRow("Touch Coordinates", "(${state.touchX.roundToInt()}, ${state.touchY.roundToInt()})")
                TelemetryRow("Completed Gestures", state.completedGesturesCount.toString())
                TelemetryRow("Cancelled Gestures", state.cancelledGesturesCount.toString())
                TelemetryRow(
                    "Last Event Timestamp",
                    if (state.lastEventTimestampMs == 0L) "—" else "${state.lastEventTimestampMs} ms"
                )
            }
        }

        // Interactive Simulator Controls
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Gesture Simulator",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = "Simulated Progress: ${(simProgress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = simProgress,
                    onValueChange = { value ->
                        simProgress = value
                        if (state.phase == PredictiveBackPhase.IN_PROGRESS) {
                            model.onBackProgressed(
                                createBackEvent(progress = value, edge = simEdge)
                            )
                        }
                    },
                    valueRange = 0f..1f
                )

                Text(
                    text = "Swipe Edge",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        PredictiveBackSwipeEdge.LEFT,
                        PredictiveBackSwipeEdge.RIGHT,
                        PredictiveBackSwipeEdge.NONE
                    ).forEach { edge ->
                        FilterChip(
                            selected = simEdge == edge,
                            onClick = { simEdge = edge },
                            label = { Text(edge.name) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            model.onBackStarted(createBackEvent(progress = simProgress, edge = simEdge))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Start")
                    }
                    FilledTonalButton(
                        onClick = {
                            model.onBackProgressed(createBackEvent(progress = simProgress, edge = simEdge))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Progress")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            model.onBackCommitted()
                            onShowMessage("Back gesture committed")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Commit")
                    }
                    OutlinedButton(
                        onClick = {
                            model.onBackCancelled()
                            onShowMessage("Back gesture cancelled")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                }

                HorizontalDivider()

                OutlinedButton(
                    onClick = {
                        model.resetTelemetry()
                        onShowMessage("Predictive back telemetry reset")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset Telemetry")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

/**
 * Builds a [BackEventCompat] for simulated back gestures from normalized [progress] and swipe [edge].
 */
private fun createBackEvent(
    progress: Float,
    edge: PredictiveBackSwipeEdge
): BackEventCompat {
    val swipeEdgeInt = when (edge) {
        PredictiveBackSwipeEdge.LEFT -> BackEventCompat.EDGE_LEFT
        PredictiveBackSwipeEdge.RIGHT -> BackEventCompat.EDGE_RIGHT
        PredictiveBackSwipeEdge.NONE,
        PredictiveBackSwipeEdge.UNKNOWN -> BackEventCompat.EDGE_NONE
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
        swipeEdge = swipeEdgeInt
    )
}

/**
 * Renders a badge reflecting the current [PredictiveBackPhase].
 */
@Composable
private fun PhaseBadge(phase: PredictiveBackPhase) {
    val (containerColor, contentColor) = when (phase) {
        PredictiveBackPhase.IDLE ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        PredictiveBackPhase.IN_PROGRESS ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        PredictiveBackPhase.COMMITTED ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        PredictiveBackPhase.CANCELLED ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = phase.name,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Row displaying a key-value pair for predictive back telemetry.
 */
@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}
