package com.example.droidsample.ui.graphics

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.graphics.FramePacingMonitor
import java.util.Locale

/** Tab displaying live Choreographer frame-pacing metrics and ADPF performance hint controls. */
@Composable
internal fun FramePacingAdpfTab(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val monitor = remember(context) { FramePacingMonitor(context) }
    val metrics by monitor.metrics.collectAsStateWithLifecycle()

    val isAdpfSupported = remember(monitor) { monitor.isAdpfSupported() }
    var targetWorkMs by remember(metrics.vsyncPeriodNs) {
        mutableFloatStateOf((metrics.vsyncPeriodNs / 1_000_000f).coerceIn(4f, 33f))
    }
    var simulatedWorkMs by remember { mutableFloatStateOf(8f) }
    var adpfStatusMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(monitor) {
        onDispose {
            monitor.stop()
            monitor.closeAdpfSession()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Live Telemetry Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choreographer Live Telemetry",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MetricTile(
                        title = "Current FPS",
                        value = String.format(Locale.US, "%.1f", metrics.currentFps),
                        subtitle = String.format(Locale.US, "Target %.0f Hz", metrics.targetFps),
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        title = "Avg Frame Time",
                        value = String.format(Locale.US, "%.2f ms", metrics.avgFrameTimeMs),
                        subtitle = String.format(
                            Locale.US,
                            "Vsync %.2f ms",
                            metrics.vsyncPeriodNs / 1_000_000f,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MetricTile(
                        title = "Jank Frames",
                        value = metrics.jankFramesCount.toString(),
                        subtitle = "Over vsync / 16.67ms",
                        highlightError = metrics.jankFramesCount > 0,
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        title = "Total Frames",
                        value = metrics.totalFrames.toString(),
                        subtitle = if (metrics.isMonitoring) "Monitoring Active" else "Idle",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Choreographer Controls
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Choreographer Monitor",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (metrics.isMonitoring) monitor.stop() else monitor.start()
                            },
                            modifier = Modifier.weight(1f),
                            colors = if (metrics.isMonitoring) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                )
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                        ) {
                            Icon(
                                imageVector = if (metrics.isMonitoring) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (metrics.isMonitoring) "Stop Monitor" else "Start Monitor")
                        }

                        OutlinedButton(
                            onClick = { monitor.reset() },
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }
                }
            }
        }

        // ADPF PerformanceHintManager Controls
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "ADPF PerformanceHintManager",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (metrics.adpfSessionActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            },
                        ) {
                            Text(
                                text = when {
                                    !isAdpfSupported -> "API < 31"
                                    metrics.adpfSessionActive -> "Session Active"
                                    else -> "Session Closed"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    if (!isAdpfSupported) {
                        Text(
                            text = "ADPF PerformanceHintManager requires Android 12 (API 31+). " +
                                "Current device API: ${Build.VERSION.SDK_INT}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LabeledSlider(
                            label = "Target Work Duration",
                            valueText = String.format(Locale.US, "%.1f ms", targetWorkMs),
                            value = targetWorkMs,
                            onValueChange = { ms ->
                                targetWorkMs = ms
                                if (metrics.adpfSessionActive) {
                                    monitor.updateTargetWorkDuration((ms * 1_000_000f).toLong())
                                }
                            },
                            valueRange = 4f..33.3f,
                        )

                        Button(
                            onClick = {
                                if (metrics.adpfSessionActive) {
                                    monitor.closeAdpfSession()
                                    adpfStatusMessage = "Closed ADPF hint session."
                                } else {
                                    val started = monitor.startAdpfSession(
                                        targetWorkDurationNanos = (targetWorkMs * 1_000_000f).toLong(),
                                    )
                                    adpfStatusMessage = if (started) {
                                        "Started ADPF hint session for TID."
                                    } else {
                                        "ADPF hint session unavailable on this device/emulator."
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (metrics.adpfSessionActive) "Close ADPF Session" else "Start ADPF Session",
                            )
                        }

                        LabeledSlider(
                            label = "Report Actual Work Duration",
                            valueText = String.format(Locale.US, "%.1f ms", simulatedWorkMs),
                            value = simulatedWorkMs,
                            onValueChange = { simulatedWorkMs = it },
                            valueRange = 1f..33.3f,
                        )

                        OutlinedButton(
                            onClick = {
                                val nanos = (simulatedWorkMs * 1_000_000f).toLong()
                                monitor.reportActualWorkDuration(nanos)
                                adpfStatusMessage = String.format(
                                    Locale.US,
                                    "Reported actual duration: %.1f ms",
                                    simulatedWorkMs,
                                )
                            },
                            enabled = metrics.adpfSessionActive,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Report Work Duration to ADPF")
                        }

                        adpfStatusMessage?.let { status ->
                            Text(
                                text = status,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Compact metric tile card displaying a title, primary value, and subtitle with optional error styling. */
@Composable
private fun MetricTile(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    highlightError: Boolean = false,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlightError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
