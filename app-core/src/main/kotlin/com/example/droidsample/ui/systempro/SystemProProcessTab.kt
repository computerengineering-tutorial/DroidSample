package com.example.droidsample.ui.systempro

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.DiagnosticOutcome
import com.example.droidsample.systempro.ProcessAndExitDiagnostics
import com.example.droidsample.systempro.ProcessExitRecord
import com.example.droidsample.systempro.RunningProcessSummary
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

/**
 * Interactive tab for inspecting process exit history (`ApplicationExitInfo`),
 * `ActivityManager.MemoryInfo`, `UsageStatsManager` app standby bucket, and running processes.
 */
@Composable
internal fun ProcessAndExitsTab(
    diagnostics: ProcessAndExitDiagnostics,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val memorySnapshot by diagnostics.memorySnapshot.collectAsStateWithLifecycle()

    var packageFilter by remember { mutableStateOf(context.packageName) }
    var maxExitRecords by remember { mutableFloatStateOf(20f) }
    var standbyInfo by remember { mutableStateOf(diagnostics.getAppStandbyBucket()) }
    var exitOutcome by remember {
        mutableStateOf(diagnostics.getHistoricalExitReasons(packageName = context.packageName, maxNum = 20))
    }
    var runningProcesses by remember { mutableStateOf(diagnostics.getRunningAppProcesses()) }

    fun refreshAll() {
        diagnostics.refreshMemorySnapshot()
        standbyInfo = diagnostics.getAppStandbyBucket()
        val pkg = packageFilter.trim().ifEmpty { null }
        exitOutcome = diagnostics.getHistoricalExitReasons(packageName = pkg, maxNum = maxExitRecords.roundToInt().coerceIn(1, 50))
        runningProcesses = diagnostics.getRunningAppProcesses()
    }

    val total = memorySnapshot.totalMemBytes.coerceAtLeast(1L)
    val usedFraction = ((total - memorySnapshot.availMemBytes).coerceAtLeast(0L).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val exitRecords = (exitOutcome as? DiagnosticOutcome.Available)?.data.orEmpty()

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Memory & Standby Bucket",
                badge = {
                    LabStatusBadge(
                        text = if (memorySnapshot.lowMemory) "LOW RAM" else "NORMAL",
                        tone = if (memorySnapshot.lowMemory) LabTone.ERROR else LabTone.SUCCESS,
                    )
                },
            ) {
                LinearProgressIndicator(progress = { usedFraction }, modifier = Modifier.fillMaxWidth())
                LabKeyValueList(
                    "Available / Total" to "${LabFormatters.formatBytes(memorySnapshot.availMemBytes)} / ${LabFormatters.formatBytes(memorySnapshot.totalMemBytes)}",
                    "Low-Memory Threshold" to LabFormatters.formatBytes(memorySnapshot.thresholdBytes),
                    "isLowRamDevice()" to diagnostics.isLowRamDevice().toString(),
                    "Standby Bucket (API 28+)" to "${standbyInfo.bucketName} (${standbyInfo.bucketCode})",
                )
                LabActionRow(listOf(LabAction("Refresh Memory, Standby & Processes", ::refreshAll)))
            }
        }

        item {
            LabSectionCard(title = "Historical Exit Reasons (API 30+)") {
                LabTextField(
                    value = packageFilter,
                    onValueChange = { packageFilter = it },
                    label = "Package Filter (blank = all)",
                )
                LabLabeledSlider(
                    label = "Max Records",
                    value = maxExitRecords,
                    onValueChange = { maxExitRecords = it },
                    valueText = "${maxExitRecords.roundToInt()}",
                    valueRange = 1f..50f,
                )
                LabQuickActions(
                    "Query ApplicationExitInfo" to {
                        val pkg = packageFilter.trim().ifEmpty { null }
                        exitOutcome = diagnostics.getHistoricalExitReasons(
                            packageName = pkg,
                            maxNum = maxExitRecords.roundToInt().coerceIn(1, 50),
                        )
                    },
                    style = LabActionStyle.OUTLINED,
                )
                when (val outcome = exitOutcome) {
                    is DiagnosticOutcome.UnsupportedApi -> LabBanner(
                        message = "${outcome.feature} requires Android API ${outcome.minApi}+.",
                        tone = LabTone.WARNING,
                    )
                    is DiagnosticOutcome.Error -> LabBanner(message = outcome.message, tone = LabTone.ERROR)
                    is DiagnosticOutcome.Available -> if (outcome.data.isEmpty()) {
                        Text(
                            text = "No historical exit reasons recorded for this filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LabStatusBadge("Showing ${outcome.data.size} record(s)", tone = LabTone.INFO)
                    }
                }
            }
        }

        items(exitRecords, key = { "${it.pid}_${it.timestampMs}_${it.reasonCode}" }) { record ->
            ExitRecordCard(record = record)
        }

        item {
            LabSectionCard(title = "Running App Processes (${runningProcesses.size})") {
                if (runningProcesses.isEmpty()) {
                    Text(
                        text = "No running app processes reported.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(runningProcesses, key = { "${it.pid}_${it.processName}" }) { proc ->
            RunningProcessCard(process = proc)
        }
    }
}

/**
 * Card displaying details for a historical [ProcessExitRecord].
 */
@Composable
private fun ExitRecordCard(record: ProcessExitRecord) {
    LabSectionCard(
        title = record.processName,
        subtitle = record.description,
        tone = LabTone.NEUTRAL,
        badge = { LabStatusBadge(record.reasonName, tone = LabTone.INFO) },
    ) {
        LabKeyValueList(
            "PID / Status" to "${record.pid} / ${record.status}",
            "PSS / RSS" to "${record.pssKb} KB / ${record.rssKb} KB",
            "Timestamp" to LabFormatters.formatTimestamp(record.timestampMs, withDate = true),
        )
    }
}

/**
 * Card displaying details for a currently running [RunningProcessSummary].
 */
@Composable
private fun RunningProcessCard(process: RunningProcessSummary) {
    LabSectionCard(
        title = process.processName.ifBlank { "(unnamed)" },
        subtitle = process.pkgList.takeIf { it.isNotEmpty() }?.let { "Packages: ${it.joinToString()}" },
        tone = LabTone.NEUTRAL,
        badge = { LabStatusBadge(process.importanceName, tone = LabTone.PRIMARY) },
    ) {
        LabKeyValueRow("PID / Importance", "${process.pid} / ${process.importance}")
    }
}
