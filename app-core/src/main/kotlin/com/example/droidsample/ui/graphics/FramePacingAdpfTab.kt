package com.example.droidsample.ui.graphics

import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.graphics.AdpfSessionDiagnostics
import com.example.droidsample.graphics.FramePacingMonitor
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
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

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Choreographer Live Telemetry",
                subtitle = String.format(
                    Locale.US,
                    "Target %.0f Hz · Vsync %.2f ms",
                    metrics.targetFps,
                    metrics.vsyncPeriodNs / 1_000_000f,
                ),
                icon = Icons.Default.Speed,
                badge = {
                    LabStatusBadge(
                        text = if (metrics.isMonitoring) "Monitoring" else "Idle",
                        tone = if (metrics.isMonitoring) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric(
                            label = "Current FPS",
                            value = String.format(Locale.US, "%.1f", metrics.currentFps),
                            tone = LabTone.PRIMARY,
                        ),
                        LabMetric(
                            label = "Avg Frame Time",
                            value = String.format(Locale.US, "%.2f ms", metrics.avgFrameTimeMs),
                            tone = LabTone.INFO,
                        ),
                        LabMetric(
                            label = "Jank (>16.67ms)",
                            value = metrics.jankFramesCount.toString(),
                            tone = if (metrics.jankFramesCount > 0) LabTone.ERROR else LabTone.NEUTRAL,
                        ),
                        LabMetric(
                            label = "Total Frames",
                            value = metrics.totalFrames.toString(),
                            tone = if (metrics.isMonitoring) LabTone.SUCCESS else LabTone.NEUTRAL,
                        ),
                    ),
                    columns = 2,
                )
            }
        }

        item {
            LabSectionCard(title = "Choreographer Monitor") {
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = if (metrics.isMonitoring) "Stop Monitor" else "Start Monitor",
                            icon = if (metrics.isMonitoring) Icons.Default.Stop else Icons.Default.PlayArrow,
                            style = if (metrics.isMonitoring) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
                            onClick = {
                                if (metrics.isMonitoring) monitor.stop() else monitor.start()
                            },
                        ),
                        LabAction(
                            label = "Reset",
                            icon = Icons.Default.RestartAlt,
                            style = LabActionStyle.OUTLINED,
                            onClick = { monitor.reset() },
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "ADPF PerformanceHintManager",
                icon = Icons.Default.Bolt,
                badge = {
                    LabStatusBadge(
                        text = when {
                            !isAdpfSupported -> "API < 31"
                            metrics.adpfSessionActive -> "Session Active"
                            else -> "Session Closed"
                        },
                        tone = when {
                            !isAdpfSupported -> LabTone.WARNING
                            metrics.adpfSessionActive -> LabTone.SUCCESS
                            else -> LabTone.NEUTRAL
                        },
                    )
                },
            ) {
                if (!isAdpfSupported) {
                    LabBanner(
                        message = "ADPF PerformanceHintManager requires Android 12 (API 31+). " +
                            "Current device API: ${Build.VERSION.SDK_INT}.",
                        tone = LabTone.WARNING,
                    )
                } else {
                    LabLabeledSlider(
                        label = "Target Work Duration",
                        value = targetWorkMs,
                        onValueChange = { ms ->
                            targetWorkMs = ms
                            if (metrics.adpfSessionActive) {
                                monitor.updateTargetWorkDuration((ms * 1_000_000f).toLong())
                            }
                        },
                        valueText = String.format(Locale.US, "%.1f ms", targetWorkMs),
                        valueRange = 4f..33.3f,
                    )

                    LabActionRow(
                        actions = listOf(
                            LabAction(
                                label = if (metrics.adpfSessionActive) "Close ADPF Session" else "Start ADPF Session",
                                icon = Icons.Default.Bolt,
                                style = if (metrics.adpfSessionActive) LabActionStyle.DESTRUCTIVE else LabActionStyle.FILLED,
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
                            ),
                        ),
                    )

                    LabLabeledSlider(
                        label = "Report Actual Work Duration",
                        value = simulatedWorkMs,
                        onValueChange = { simulatedWorkMs = it },
                        valueText = String.format(Locale.US, "%.1f ms", simulatedWorkMs),
                        valueRange = 1f..33.3f,
                    )

                    LabActionRow(
                        actions = listOf(
                            LabAction(
                                label = "Report Work Duration to ADPF",
                                style = LabActionStyle.OUTLINED,
                                enabled = metrics.adpfSessionActive,
                                onClick = {
                                    val nanos = (simulatedWorkMs * 1_000_000f).toLong()
                                    monitor.reportActualWorkDuration(nanos)
                                    adpfStatusMessage = String.format(
                                        Locale.US,
                                        "Reported actual duration: %.1f ms",
                                        simulatedWorkMs,
                                    )
                                },
                            ),
                        ),
                    )

                    adpfStatusMessage?.let { status ->
                        LabBanner(message = status, tone = LabTone.INFO)
                    }

                    var preferPowerEff by remember { mutableStateOf(false) }
                    var adpfDiag by remember { mutableStateOf<AdpfSessionDiagnostics?>(null) }
                    LabSwitchRow(
                        title = "Prefer Power Efficiency (API 34+)",
                        checked = preferPowerEff,
                        onCheckedChange = { preferPowerEff = it },
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                    )
                    LabQuickActions(
                        "Inspect ADPF & VSync Hints" to {
                            adpfDiag = monitor.inspectAdpfDiagnostics(preferPowerEff)
                        },
                        style = LabActionStyle.TONAL,
                    )
                    adpfDiag?.let { diag ->
                        LabBooleanList(
                            "ADPF Session Active" to diag.sessionActive,
                            "Power Efficiency Applied" to diag.powerEfficiencyApplied,
                            "Threads Updated (API 34+)" to diag.threadsUpdated,
                            trueLabel = "Yes",
                            falseLabel = "No",
                        )
                        LabKeyValueList(
                            "Preferred Update Rate (ns)" to diag.preferredUpdateRateNanos.toString(),
                            "Choreographer VSync Samples" to diag.vsyncCallbackCount.toString(),
                            monospace = true,
                        )
                    }
                }
            }
        }
    }
}
