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
import com.example.droidsample.systempro.ActivityManagerSnapshot
import com.example.droidsample.systempro.AppStandbyBucketInfo
import com.example.droidsample.systempro.ApplicationStartRecord
import com.example.droidsample.systempro.DiagnosticOutcome
import com.example.droidsample.systempro.MemorySnapshot
import com.example.droidsample.systempro.ProcessAndExitDiagnostics
import com.example.droidsample.systempro.ProcessExitRecord
import com.example.droidsample.systempro.RunningProcessSummary
import com.example.droidsample.systempro.UsageStatsSummary
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCollapsibleSection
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
 * `ActivityManager` state & `ApplicationStartInfo` (API 35+), `UsageStatsManager` queries,
 * and running processes.
 */
@Composable
internal fun ProcessAndExitsTab(
    diagnostics: ProcessAndExitDiagnostics,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val memorySnapshot by diagnostics.memorySnapshot.collectAsStateWithLifecycle()
    val lastStartEvent by diagnostics.lastStartInfoEvent.collectAsStateWithLifecycle()

    var packageFilter by remember { mutableStateOf(context.packageName) }
    var maxExitRecords by remember { mutableFloatStateOf(20f) }
    var stateSummaryInput by remember { mutableStateOf("droidsample-healthy") }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    var standbyInfo by remember { mutableStateOf(diagnostics.getAppStandbyBucket()) }
    var amSnapshot by remember { mutableStateOf(diagnostics.getActivityManagerSnapshot()) }
    var usageSummary by remember { mutableStateOf(diagnostics.queryUsageDiagnostics()) }
    var startOutcome by remember { mutableStateOf(diagnostics.getHistoricalProcessStartReasons()) }
    var exitOutcome by remember {
        mutableStateOf(diagnostics.getHistoricalExitReasons(packageName = context.packageName, maxNum = 20))
    }
    var runningProcesses by remember { mutableStateOf(diagnostics.getRunningAppProcesses()) }

    fun refreshAll() {
        diagnostics.refreshMemorySnapshot()
        standbyInfo = diagnostics.getAppStandbyBucket()
        amSnapshot = diagnostics.getActivityManagerSnapshot()
        usageSummary = diagnostics.queryUsageDiagnostics()
        startOutcome = diagnostics.getHistoricalProcessStartReasons()
        val pkg = packageFilter.trim().ifEmpty { null }
        exitOutcome = diagnostics.getHistoricalExitReasons(packageName = pkg, maxNum = maxExitRecords.roundToInt().coerceIn(1, 50))
        runningProcesses = diagnostics.getRunningAppProcesses()
    }

    val exitRecords = (exitOutcome as? DiagnosticOutcome.Available)?.data.orEmpty()

    LabTabPage(modifier = modifier) {
        item {
            MemoryAndStandbyCard(
                memorySnapshot = memorySnapshot,
                standbyInfo = standbyInfo,
                onRefreshAll = ::refreshAll,
            )
        }

        item {
            ActivityManagerAndUsageCard(
                amSnapshot = amSnapshot,
                usageSummary = usageSummary,
                stateSummaryInput = stateSummaryInput,
                onStateSummaryChange = { stateSummaryInput = it },
                feedbackBanner = feedbackBanner,
                onSetStateSummary = {
                    val ok = diagnostics.setProcessStateSummary(stateSummaryInput)
                    feedbackBanner = if (ok) "Saved process state summary" else "setProcessStateSummary unavailable"
                },
                onWatchHeapLimit = {
                    val ok = diagnostics.configureWatchHeapLimit(256L * 1024L * 1024L)
                    feedbackBanner = if (ok) "Heap watch limit set to 256MB" else "setWatchHeapLimit failed"
                },
                onClearHeapLimit = {
                    diagnostics.configureWatchHeapLimit(null)
                    feedbackBanner = "Cleared heap watch limit"
                },
            )
        }

        item {
            LabCollapsibleSection(
                title = "ApplicationStartInfo (API 35+)",
                subtitle = "Historical process start reasons & completion listener",
                initialExpanded = false,
            ) {
                LabActionRow(
                    actions = listOf(
                        LabAction("Query Start Reasons", {
                            startOutcome = diagnostics.getHistoricalProcessStartReasons()
                        }),
                        LabAction("Register Listener", {
                            diagnostics.registerStartInfoCompletionListener()
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Unregister Listener", {
                            diagnostics.unregisterStartInfoCompletionListener()
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
                lastStartEvent?.let { LabBanner(message = "StartInfo event: $it", tone = LabTone.INFO) }
                when (val outcome = startOutcome) {
                    is DiagnosticOutcome.UnsupportedApi -> LabBanner(
                        message = "${outcome.feature} requires Android API ${outcome.minApi}+.",
                        tone = LabTone.WARNING,
                    )
                    is DiagnosticOutcome.Error -> LabBanner(message = outcome.message, tone = LabTone.ERROR)
                    is DiagnosticOutcome.Available -> {
                        if (outcome.data.isEmpty()) {
                            Text(
                                text = "No ApplicationStartInfo records available.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            outcome.data.take(5).forEach { startRec ->
                                StartRecordCard(record = startRec)
                            }
                        }
                    }
                }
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
 * Card displaying [MemorySnapshot] and [AppStandbyBucketInfo] metrics.
 */
@Composable
private fun MemoryAndStandbyCard(
    memorySnapshot: MemorySnapshot,
    standbyInfo: AppStandbyBucketInfo,
    onRefreshAll: () -> Unit,
) {
    val total = memorySnapshot.totalMemBytes.coerceAtLeast(1L)
    val usedFraction = ((total - memorySnapshot.availMemBytes).coerceAtLeast(0L).toFloat() / total.toFloat()).coerceIn(0f, 1f)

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
            "isLowRamDevice()" to memorySnapshot.isLowRamDevice.toString(),
            "Standby Bucket (API 28+)" to "${standbyInfo.bucketName} (${standbyInfo.bucketCode})",
        )
        LabBooleanRow(
            label = "Standby Bucket Supported",
            enabled = standbyInfo.supported,
            trueLabel = "Supported",
            falseLabel = "Unsupported",
        )
        LabActionRow(listOf(LabAction("Refresh Memory, Standby & Processes", onRefreshAll)))
    }
}

/**
 * Collapsible card displaying [ActivityManagerSnapshot] and [UsageStatsSummary] diagnostics.
 */
@Composable
private fun ActivityManagerAndUsageCard(
    amSnapshot: ActivityManagerSnapshot,
    usageSummary: UsageStatsSummary,
    stateSummaryInput: String,
    onStateSummaryChange: (String) -> Unit,
    feedbackBanner: String?,
    onSetStateSummary: () -> Unit,
    onWatchHeapLimit: () -> Unit,
    onClearHeapLimit: () -> Unit,
) {
    LabCollapsibleSection(
        title = "ActivityManager & UsageStats Diagnostics",
        subtitle = "Heap classes, lock-task, LMK, UsageStatsManager",
        initialExpanded = false,
    ) {
        LabKeyValueList(
            "Memory / Large Class" to "${amSnapshot.memoryClass} MB / ${amSnapshot.largeMemoryClass} MB",
            "My Process Importance" to amSnapshot.myProcessImportance.toString(),
            "Lock Task Mode" to "${amSnapshot.lockTaskModeLabel} (${amSnapshot.lockTaskModeState}, inLock=${amSnapshot.isInLockTaskMode})",
            "App Tasks / Thumb Size" to "${amSnapshot.appTaskCount} / ${amSnapshot.appTaskThumbnailSize}",
            "OpenGL ES Version" to amSnapshot.glEsVersion,
            "Error Processes Count" to amSnapshot.errorProcessCount.toString(),
        )
        LabBooleanRow("Background Restricted (API 28+)", amSnapshot.isBackgroundRestricted, trueLabel = "true", falseLabel = "false")
        LabBooleanRow("LMK Report Supported (API 30+)", amSnapshot.isLowMemoryKillReportSupported, trueLabel = "true", falseLabel = "false")
        LabBooleanRow("User Test Harness (API 29+)", amSnapshot.isRunningInUserTestHarness, trueLabel = "true", falseLabel = "false")
        LabBooleanRow("isUserAMonkey()", amSnapshot.isUserAMonkey, trueLabel = "true", falseLabel = "false")

        LabTextField(
            value = stateSummaryInput,
            onValueChange = onStateSummaryChange,
            label = "Process State Summary (API 30+)",
        )
        LabActionRow(
            actions = listOf(
                LabAction("Set State Summary", onSetStateSummary),
                LabAction("Watch Heap 256MB", onWatchHeapLimit, style = LabActionStyle.OUTLINED),
                LabAction("Clear Heap Watch", onClearHeapLimit, style = LabActionStyle.OUTLINED),
            ),
        )

        LabKeyValueList(
            "UsageStats isAppInactive" to usageSummary.isAppInactive.toString(),
            "UsageStats / Aggregated" to "${usageSummary.usageStatsCount} / ${usageSummary.aggregatedPackagesCount}",
            "Configurations / EventStats" to "${usageSummary.configurationCount} / ${usageSummary.eventStatsCount}",
            "Events / Self / API 35 Query" to "${usageSummary.eventsCount} / ${usageSummary.selfEventsCount} / ${usageSummary.filteredEventsApi35Count}",
        )
        feedbackBanner?.let { LabBanner(message = it, tone = LabTone.INFO) }
    }
}

/**
 * Card displaying details for an `ApplicationStartInfo` [ApplicationStartRecord].
 */
@Composable
private fun StartRecordCard(record: ApplicationStartRecord) {
    LabSectionCard(
        title = record.processName,
        subtitle = "PID ${record.pid} • ${record.startComponentLabel} • ${record.launchModeLabel}",
        tone = LabTone.NEUTRAL,
        badge = { LabStatusBadge("${record.startTypeLabel} / ${record.startupStateLabel}", tone = LabTone.INFO) },
    ) {
        LabKeyValueList(
            "Start Reason" to record.reasonLabel,
            "Force Stopped / Timestamps" to "${record.wasForceStopped} / ${record.timestampCount}",
        )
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
        badge = { LabStatusBadge("${record.reasonName} (${record.reasonCode})", tone = LabTone.INFO) },
    ) {
        LabKeyValueList(
            "PID / Status / SubReason" to "${record.pid} / ${record.status} / ${record.subReason}",
            "UIDs (Def / Pkg / Real)" to "${record.definingUid} / ${record.packageUid} / ${record.realUid}",
            "UserHandle / Trace" to "${record.userHandle.ifBlank { "N/A" }} / hasTrace=${record.hasTraceStream}",
            "State Summary" to (record.stateSummary ?: "None"),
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
