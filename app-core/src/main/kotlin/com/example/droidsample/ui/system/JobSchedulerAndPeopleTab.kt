package com.example.droidsample.ui.system

import android.app.job.JobScheduler
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WorkHistory
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.system.JobSchedulerLab
import com.example.droidsample.system.LeasedBlobInfo
import com.example.droidsample.system.PendingJobSummary
import com.example.droidsample.system.PeopleAndBlobLab
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab 6: Interactive `android.app.job.JobScheduler` (including namespaces, `JobWorkItem`,
 * user-initiated jobs, and pending reason history) and `android.app.blob.BlobStoreManager`
 * shared blob session/lease lab.
 */
@Composable
fun JobSchedulerAndPeopleTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val jobEvents by JobSchedulerLab.jobEventFlow.collectAsStateWithLifecycle()

    var requiresCharging by remember { mutableStateOf(false) }
    var requiresUnmetered by remember { mutableStateOf(false) }
    var isExpedited by remember { mutableStateOf(false) }
    var isUserInitiated by remember { mutableStateOf(false) }
    var isPersisted by remember { mutableStateOf(false) }
    var prefetch by remember { mutableStateOf(false) }
    var importantWhileForeground by remember { mutableStateOf(false) }
    var useNetworkRequest by remember { mutableStateOf(false) }
    var attachClipData by remember { mutableStateOf(false) }
    var removeSampleDebugTag by remember { mutableStateOf(false) }
    var useCustomNamespace by remember { mutableStateOf(false) }

    var pendingJobs by remember { mutableStateOf(JobSchedulerLab.listPendingJobs(context)) }
    var reasonDump by remember { mutableStateOf("Tap 'Inspect Reasons' to query API 34/35 pending job reasons.") }
    val canUserInitiated = remember { JobSchedulerLab.canRunUserInitiatedJobs(context) }

    var blobPayload by remember { mutableStateOf("DroidSample shared SHA-256 blob payload") }
    var leasedBlobs by remember { mutableStateOf(PeopleAndBlobLab.getLeasedBlobsInfo(context)) }
    var remainingQuotaBytes by remember { mutableStateOf(PeopleAndBlobLab.getRemainingLeaseQuotaBytes(context)) }
    var blobStatusMessage by remember { mutableStateOf<String?>(null) }

    fun refreshJobs() {
        val ns = if (useCustomNamespace) JobSchedulerLab.DEFAULT_NAMESPACE else null
        pendingJobs = JobSchedulerLab.listPendingJobs(context, ns)
    }

    fun refreshBlobs() {
        leasedBlobs = PeopleAndBlobLab.getLeasedBlobsInfo(context)
        remainingQuotaBytes = PeopleAndBlobLab.getRemainingLeaseQuotaBytes(context)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "JobScheduler Lab (API 21–35)",
                subtitle = "AppJobService, JobWorkItem, Namespaces & Reason History",
                icon = Icons.Default.WorkHistory,
                badge = { LabStatusBadge("${pendingJobs.size} Pending", tone = LabTone.INFO) },
                headerAction = {
                    LabQuickActions("Refresh" to { refreshJobs() }, style = LabActionStyle.OUTLINED)
                },
            ) {
                LabBooleanRow(
                    label = "canRunUserInitiatedJobs (API 34+)",
                    enabled = canUserInitiated,
                    trueLabel = "ALLOWED",
                    falseLabel = "RESTRICTED",
                )
                LabSwitchList(
                    Triple("Requires Charging", requiresCharging) { requiresCharging = it },
                    Triple("Requires Unmetered Network", requiresUnmetered) { requiresUnmetered = it },
                    Triple("Expedited (API 31+)", isExpedited) { isExpedited = it },
                    Triple("User-Initiated (API 34+)", isUserInitiated) { isUserInitiated = it },
                    Triple("Persisted Across Reboot", isPersisted) { isPersisted = it },
                    Triple("Prefetch Hint (API 28+)", prefetch) { prefetch = it },
                    Triple("Important While Foreground (API 28+)", importantWhileForeground) { importantWhileForeground = it },
                    Triple("Custom NetworkRequest (API 28+)", useNetworkRequest) { useNetworkRequest = it },
                    Triple("Attach ClipData (API 26+)", attachClipData) { attachClipData = it },
                    Triple("Test removeDebugTag (API 35+)", removeSampleDebugTag) { removeSampleDebugTag = it },
                    Triple("Scoped Namespace (${JobSchedulerLab.DEFAULT_NAMESPACE})", useCustomNamespace) { useCustomNamespace = it },
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Schedule #7001", {
                            val res = JobSchedulerLab.scheduleSampleJob(
                                context = context,
                                jobId = 7001,
                                requiresCharging = requiresCharging,
                                requiresUnmetered = requiresUnmetered,
                                isExpedited = isExpedited,
                                isUserInitiated = isUserInitiated,
                                isPersisted = isPersisted,
                                prefetch = prefetch,
                                importantWhileForeground = importantWhileForeground,
                                useNetworkRequest = useNetworkRequest,
                                attachClipData = attachClipData,
                                removeSampleDebugTag = removeSampleDebugTag,
                                namespace = if (useCustomNamespace) JobSchedulerLab.DEFAULT_NAMESPACE else null,
                            )
                            reasonDump = if (res == JobScheduler.RESULT_SUCCESS) "Scheduled #7001 successfully" else "Schedule #7001 failed"
                            refreshJobs()
                        }, Icons.Default.PlayArrow),
                        LabAction("Enqueue WorkItem #7002", {
                            JobSchedulerLab.enqueueWorkItemJob(context, jobId = 7002)
                            refreshJobs()
                        }, style = LabActionStyle.TONAL),
                        LabAction("Content Trigger #7003", {
                            val res = JobSchedulerLab.scheduleContentTriggerJob(
                                context = context,
                                jobId = 7003,
                                namespace = if (useCustomNamespace) JobSchedulerLab.DEFAULT_NAMESPACE else null,
                            )
                            reasonDump = if (res == JobScheduler.RESULT_SUCCESS) {
                                JobSchedulerLab.inspectJobInfo(
                                    context,
                                    jobId = 7003,
                                    namespace = if (useCustomNamespace) JobSchedulerLab.DEFAULT_NAMESPACE else null,
                                )
                            } else {
                                "Content Trigger #7003 failed"
                            }
                            refreshJobs()
                        }, style = LabActionStyle.TONAL),
                        LabAction("Inspect Reasons #7001", {
                            reasonDump = JobSchedulerLab.inspectJobReasons(context, 7001)
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Inspect JobInfo #7001", {
                            reasonDump = JobSchedulerLab.inspectJobInfo(
                                context,
                                jobId = 7001,
                                namespace = if (useCustomNamespace) JobSchedulerLab.DEFAULT_NAMESPACE else null,
                            )
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Cancel #7001", {
                            JobSchedulerLab.cancelJob(
                                context,
                                7001,
                                namespace = if (useCustomNamespace) JobSchedulerLab.DEFAULT_NAMESPACE else null,
                            )
                            refreshJobs()
                        }, Icons.Default.Cancel, style = LabActionStyle.OUTLINED),
                        LabAction("Cancel All", {
                            JobSchedulerLab.cancelAllJobs(context, allNamespaces = true)
                            refreshJobs()
                        }, Icons.Default.DeleteSweep, style = LabActionStyle.DESTRUCTIVE),
                    ),
                )
                LabCodeBlock(text = reasonDump, title = "Pending Job Reasons (API 34–35+)")
            }
        }

        if (pendingJobs.isNotEmpty()) {
            items(pendingJobs, key = { "${it.namespace}_${it.jobId}" }) { job ->
                PendingJobCard(job = job)
            }
        }

        item {
            LabLogConsole(
                title = "AppJobService Event Log",
                logs = jobEvents,
                onClear = { JobSchedulerLab.clearJobEvents() },
                emptyMessage = "No JobScheduler events recorded yet.",
            )
        }

        item {
            BlobStoreSection(
                blobPayload = blobPayload,
                onPayloadChange = { blobPayload = it },
                leasedBlobs = leasedBlobs,
                remainingQuotaBytes = remainingQuotaBytes,
                statusMessage = blobStatusMessage,
                onWriteAndLease = {
                    val res = PeopleAndBlobLab.writeAndLeaseBlob(context, payloadText = blobPayload)
                    blobStatusMessage = res.fold(
                        onSuccess = { "Committed & leased blob '${it.label}' (${it.sha256Hex.take(12)}...)" },
                        onFailure = { it.message ?: "Blob write failed" },
                    )
                    refreshBlobs()
                },
                onReadBlob = { info ->
                    val res = PeopleAndBlobLab.readLeasedBlob(context, info)
                    blobStatusMessage = res.fold(
                        onSuccess = { "Read ${it.length} chars: $it" },
                        onFailure = { it.message ?: "Blob read failed" },
                    )
                },
                onReleaseBlob = { info ->
                    val ok = PeopleAndBlobLab.releaseBlobLease(context, info)
                    blobStatusMessage = if (ok) "Released lease on ${info.sha256Hex.take(12)}..." else "Release failed"
                    refreshBlobs()
                },
                onRefresh = { refreshBlobs() },
            )
        }
    }
}

/**
 * Renders all properties of a [PendingJobSummary] inside a collapsible card.
 */
@Composable
private fun PendingJobCard(job: PendingJobSummary) {
    LabCollapsibleSection(
        title = "Job #${job.jobId} (${job.namespace})",
        subtitle = "Network: ${job.networkType}",
        badge = {
            LabStatusBadge(
                text = if (job.isUserInitiated) "USER-INIT" else if (job.isExpedited) "EXPEDITED" else "STANDARD",
                tone = if (job.isUserInitiated || job.isExpedited) LabTone.INFO else LabTone.NEUTRAL,
            )
        },
        initialExpanded = false,
    ) {
        LabKeyValueList(
            "Job ID" to job.jobId.toString(),
            "Namespace" to job.namespace,
            "Network Type" to job.networkType,
            "Persisted" to job.isPersisted.toString(),
            "Expedited" to job.isExpedited.toString(),
            "User-Initiated" to job.isUserInitiated.toString(),
            "Requires Charging" to job.requiresCharging.toString(),
            monospace = true,
        )
    }
}

/**
 * Interactive `android.app.blob.BlobStoreManager` card for SHA-256 session write, commit,
 * lease acquisition, read-back, and lease release (API 30+).
 */
@Composable
private fun BlobStoreSection(
    blobPayload: String,
    onPayloadChange: (String) -> Unit,
    leasedBlobs: List<LeasedBlobInfo>,
    remainingQuotaBytes: Long,
    statusMessage: String?,
    onWriteAndLease: () -> Unit,
    onReadBlob: (LeasedBlobInfo) -> Unit,
    onReleaseBlob: (LeasedBlobInfo) -> Unit,
    onRefresh: () -> Unit,
) {
    LabSectionCard(
        title = "BlobStoreManager Lab (API 30+)",
        subtitle = "Remaining Lease Quota: ${if (remainingQuotaBytes >= 0) LabFormatters.formatBytes(remainingQuotaBytes) else "Unavailable"}",
        icon = Icons.Default.Storage,
        badge = { LabStatusBadge("${leasedBlobs.size} Leased", tone = LabTone.PRIMARY) },
        headerAction = { LabQuickActions("Refresh" to onRefresh, style = LabActionStyle.OUTLINED) },
    ) {
        LabTextField(
            value = blobPayload,
            onValueChange = onPayloadChange,
            label = "Blob UTF-8 Payload",
            placeholder = "Enter text to hash with SHA-256 and commit...",
        )
        LabActionRow(
            actions = listOf(
                LabAction("Write, Commit & Lease Blob", onWriteAndLease, Icons.Default.Storage),
            ),
        )
        statusMessage?.let { msg ->
            LabBanner(message = msg, tone = LabTone.INFO)
        }
        if (leasedBlobs.isEmpty()) {
            Text(
                text = "No active leased blobs found.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            leasedBlobs.forEach { blob ->
                LabKeyValueList(
                    "Label" to blob.label,
                    "Tag" to blob.tag,
                    "SHA-256" to blob.sha256Hex,
                    "Expires" to LabFormatters.formatTimestamp(blob.expiryTimeMillis, withDate = true),
                    monospace = true,
                )
                LabQuickActions(
                    "Read Back" to { onReadBlob(blob) },
                    "Release Lease" to { onReleaseBlob(blob) },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }
    }
}
