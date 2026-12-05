package com.example.droidsample.ui.systempro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.droidsample.systempro.DiagnosticOutcome
import com.example.droidsample.systempro.ProcessAndExitDiagnostics
import com.example.droidsample.systempro.ProcessExitRecord
import com.example.droidsample.systempro.RunningProcessSummary
import kotlin.math.roundToInt

/**
 * Interactive tab for inspecting process exit history (`ApplicationExitInfo`),
 * `ActivityManager.MemoryInfo`, `UsageStatsManager` app standby bucket, and running processes.
 */
@Composable
internal fun ProcessAndExitsTab(
    diagnostics: ProcessAndExitDiagnostics,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val memorySnapshot by diagnostics.memorySnapshot.collectAsStateWithLifecycle()

    var packageFilter by remember { mutableStateOf(context.packageName) }
    var maxExitRecords by remember { mutableFloatStateOf(20f) }
    var standbyInfo by remember { mutableStateOf(diagnostics.getAppStandbyBucket()) }
    var exitOutcome by remember {
        mutableStateOf(
            diagnostics.getHistoricalExitReasons(
                packageName = context.packageName,
                maxNum = 20
            )
        )
    }
    var runningProcesses by remember { mutableStateOf(diagnostics.getRunningAppProcesses()) }

    fun refreshAll() {
        diagnostics.refreshMemorySnapshot()
        standbyInfo = diagnostics.getAppStandbyBucket()
        val pkg = packageFilter.trim().ifEmpty { null }
        exitOutcome = diagnostics.getHistoricalExitReasons(
            packageName = pkg,
            maxNum = maxExitRecords.roundToInt().coerceIn(1, 50)
        )
        runningProcesses = diagnostics.getRunningAppProcesses()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SystemProSectionCard(
                title = "Memory & Standby Bucket",
                trailing = {
                    SystemProStatusChip(
                        text = if (memorySnapshot.lowMemory) "LOW RAM" else "NORMAL",
                        containerColor = if (memorySnapshot.lowMemory) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (memorySnapshot.lowMemory) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
            ) {
                val total = memorySnapshot.totalMemBytes.coerceAtLeast(1L)
                val usedFraction = ((total - memorySnapshot.availMemBytes).coerceAtLeast(0L).toFloat() / total.toFloat())
                    .coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { usedFraction },
                    modifier = Modifier.fillMaxWidth()
                )
                SystemProKeyValueRow(
                    label = "Available / Total",
                    value = "${formatSystemProBytes(memorySnapshot.availMemBytes)} / ${formatSystemProBytes(memorySnapshot.totalMemBytes)}"
                )
                SystemProKeyValueRow(
                    label = "Low-Memory Threshold",
                    value = formatSystemProBytes(memorySnapshot.thresholdBytes)
                )
                SystemProKeyValueRow(
                    label = "isLowRamDevice()",
                    value = diagnostics.isLowRamDevice().toString()
                )
                SystemProKeyValueRow(
                    label = "Standby Bucket (API 28+)",
                    value = "${standbyInfo.bucketName} (${standbyInfo.bucketCode})"
                )
                Button(
                    onClick = { refreshAll() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Memory, Standby & Processes")
                }
            }
        }

        item {
            SystemProSectionCard(
                title = "Historical Exit Reasons (API 30+)"
            ) {
                OutlinedTextField(
                    value = packageFilter,
                    onValueChange = { packageFilter = it },
                    label = { Text("Package Filter (blank = all)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Max Records: ${maxExitRecords.roundToInt()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = maxExitRecords,
                    onValueChange = { maxExitRecords = it },
                    valueRange = 1f..50f
                )
                OutlinedButton(
                    onClick = {
                        val pkg = packageFilter.trim().ifEmpty { null }
                        exitOutcome = diagnostics.getHistoricalExitReasons(
                            packageName = pkg,
                            maxNum = maxExitRecords.roundToInt().coerceIn(1, 50)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Query ApplicationExitInfo")
                }

                when (val outcome = exitOutcome) {
                    is DiagnosticOutcome.UnsupportedApi -> {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${outcome.feature} requires Android API ${outcome.minApi}+.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is DiagnosticOutcome.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = outcome.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is DiagnosticOutcome.Available -> {
                        if (outcome.data.isEmpty()) {
                            Text(
                                text = "No historical exit reasons recorded for this filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Showing ${outcome.data.size} record(s)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        val exitRecords = (exitOutcome as? DiagnosticOutcome.Available)?.data.orEmpty()
        items(exitRecords, key = { "${it.pid}_${it.timestampMs}_${it.reasonCode}" }) { record ->
            ExitRecordCard(record = record)
        }

        item {
            SystemProSectionCard(
                title = "Running App Processes (${runningProcesses.size})"
            ) {
                if (runningProcesses.isEmpty()) {
                    Text(
                        text = "No running app processes reported.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(runningProcesses, key = { "${it.pid}_${it.processName}" }) { proc ->
            RunningProcessCard(process = proc)
        }
    }
}

/** Card displaying details for a historical [ProcessExitRecord]. */
@Composable
private fun ExitRecordCard(record: ProcessExitRecord) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = record.processName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                SystemProStatusChip(
                    text = record.reasonName,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            SystemProKeyValueRow("PID / Status", "${record.pid} / ${record.status}")
            SystemProKeyValueRow("PSS / RSS", "${record.pssKb} KB / ${record.rssKb} KB")
            SystemProKeyValueRow("Timestamp", formatSystemProTimestamp(record.timestampMs))
            if (!record.description.isNullOrBlank()) {
                Text(
                    text = record.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Card displaying details for a currently running [RunningProcessSummary]. */
@Composable
private fun RunningProcessCard(process: RunningProcessSummary) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = process.processName.ifBlank { "(unnamed)" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                SystemProStatusChip(
                    text = process.importanceName,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            SystemProKeyValueRow("PID / Importance", "${process.pid} / ${process.importance}")
            if (process.pkgList.isNotEmpty()) {
                Text(
                    text = "Packages: ${process.pkgList.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
