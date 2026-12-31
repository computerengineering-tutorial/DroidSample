package com.example.droidsample.system

import android.app.Notification
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.job.JobWorkItem
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Snapshot of a scheduled [JobInfo] entry returned by [JobSchedulerLab.listPendingJobs].
 *
 * @property jobId Unique job identifier.
 * @property namespace JobScheduler namespace (API 34+ or `"default"`).
 * @property networkType Human-readable required network constraint.
 * @property isPersisted Whether the job persists across device reboots.
 * @property isExpedited Whether the job is marked expedited (API 31+).
 * @property isUserInitiated Whether the job is user-initiated (API 34+).
 * @property requiresCharging Whether charging is required.
 */
data class PendingJobSummary(
    val jobId: Int,
    val namespace: String,
    val networkType: String,
    val isPersisted: Boolean,
    val isExpedited: Boolean,
    val isUserInitiated: Boolean,
    val requiresCharging: Boolean,
)

/**
 * Sample [JobService] demonstrating `android.app.job.JobService` lifecycle callbacks,
 * [JobWorkItem] dequeuing, network change callbacks (API 31+), and Android 14+
 * user-initiated job notification and network byte reporting.
 */
class AppJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters?): Boolean {
        if (params == null) return false

        val jobId = params.jobId
        val label = params.extras.getString(JobSchedulerLab.EXTRA_JOB_LABEL) ?: "Job #$jobId"
        val transientHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            params.transientExtras.getString(JobSchedulerLab.EXTRA_TRANSIENT_HINT)
        } else {
            null
        }
        val isExpedited = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.isExpeditedJob else false
        val isUserInitiated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            params.isUserInitiatedJob
        } else {
            false
        }
        val deadlineExpired = params.isOverrideDeadlineExpired
        val namespace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            params.jobNamespace ?: "default"
        } else {
            "default"
        }

        JobSchedulerLab.appendEvent(
            "onStartJob(#$jobId, ns=$namespace, label=$label, expedited=$isExpedited, " +
                "userInit=$isUserInitiated, deadlineExpired=$deadlineExpired, hint=${transientHint ?: "none"})",
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isUserInitiated) {
            val notification: Notification = NotificationHelper.createForegroundServiceNotification(
                context = this,
                serviceTypeTitle = "User-Initiated Job #$jobId",
                description = "Executing $label",
            )
            setNotification(
                params,
                NotificationHelper.NOTIFICATION_ID_SERVICE_JOB,
                notification,
                JOB_END_NOTIFICATION_POLICY_DETACH,
            )
            updateEstimatedNetworkBytes(params, 64_000L, 16_000L)
        }

        serviceScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                var workItem = params.dequeueWork()
                while (workItem != null) {
                    val itemPayload = workItem.intent.getStringExtra(JobSchedulerLab.EXTRA_WORK_PAYLOAD) ?: "item"
                    JobSchedulerLab.appendEvent("Dequeued JobWorkItem for #$jobId: $itemPayload (delivery=${workItem.deliveryCount})")
                    delay(250)
                    params.completeWork(workItem)
                    workItem = params.dequeueWork()
                }
            }
            delay(400)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isUserInitiated) {
                updateTransferredNetworkBytes(params, 64_000L, 16_000L)
            }
            JobSchedulerLab.appendEvent("jobFinished(#$jobId, wantsReschedule=false)")
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        if (params == null) return false
        val stopReason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            JobSchedulerLab.describeStopReason(params.stopReason)
        } else {
            "PRE_S_STOP"
        }
        JobSchedulerLab.appendEvent("onStopJob(#${params.jobId}, reason=$stopReason)")
        return false
    }

    override fun onNetworkChanged(params: JobParameters) {
        super.onNetworkChanged(params)
        val netDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.network?.toString() ?: "none"
        } else {
            "legacy"
        }
        JobSchedulerLab.appendEvent("onNetworkChanged(#${params.jobId}, network=$netDesc)")
    }
}

/**
 * Helper for scheduling, inspecting, and cancelling jobs via [JobScheduler] across
 * API 24–36 features including [JobWorkItem], namespaces (API 34+), user-initiated jobs,
 * and pending job reason diagnostics (API 34–35+).
 */
object JobSchedulerLab {

    const val DEFAULT_NAMESPACE = "droidsample_lab"
    const val EXTRA_JOB_LABEL = "extra_job_label"
    const val EXTRA_TRANSIENT_HINT = "extra_transient_hint"
    const val EXTRA_WORK_PAYLOAD = "extra_work_payload"

    private val _jobEventFlow = MutableStateFlow<List<String>>(emptyList())

    /** Live stream of [JobScheduler] and [AppJobService] lifecycle events. */
    val jobEventFlow: StateFlow<List<String>> = _jobEventFlow.asStateFlow()

    /**
     * Appends a timestamped log line to [jobEventFlow].
     */
    fun appendEvent(message: String) {
        val entry = "[${System.currentTimeMillis() % 100_000}] $message"
        _jobEventFlow.value = (listOf(entry) + _jobEventFlow.value).take(80)
    }

    /**
     * Clears all recorded events in [jobEventFlow].
     */
    fun clearJobEvents() {
        _jobEventFlow.value = emptyList()
    }

    /**
     * Checks whether the app is currently permitted to run user-initiated jobs (API 34+).
     */
    fun canRunUserInitiatedJobs(context: Context): Boolean {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            scheduler.canRunUserInitiatedJobs()
        } else {
            false
        }
    }

    /**
     * Schedules a configurable [JobInfo] onto [AppJobService] and returns [JobScheduler.RESULT_SUCCESS]
     * or [JobScheduler.RESULT_FAILURE].
     */
    fun scheduleSampleJob(
        context: Context,
        jobId: Int = 7001,
        label: String = "Sample Job",
        requiresCharging: Boolean = false,
        requiresUnmetered: Boolean = false,
        isExpedited: Boolean = false,
        isUserInitiated: Boolean = false,
        isPersisted: Boolean = false,
        prefetch: Boolean = false,
        importantWhileForeground: Boolean = false,
        useNetworkRequest: Boolean = false,
        attachClipData: Boolean = false,
        removeSampleDebugTag: Boolean = false,
        minLatencyMs: Long = 0L,
        overrideDeadlineMs: Long = 30_000L,
        namespace: String? = null,
        traceTag: String = "droidsample_job",
        debugTag: String = "lab_job",
    ): Int {
        val scheduler = resolveScheduler(context, namespace) ?: return JobScheduler.RESULT_FAILURE
        val component = ComponentName(context, AppJobService::class.java)
        val extras = PersistableBundle().apply {
            putString(EXTRA_JOB_LABEL, label)
        }

        val builder = JobInfo.Builder(jobId, component)
            .setRequiresCharging(requiresCharging)
            .setPersisted(isPersisted)
            .setBackoffCriteria(10_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .setExtras(extras)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && useNetworkRequest) {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            builder.setRequiredNetwork(request)
        } else {
            builder.setRequiredNetworkType(
                if (requiresUnmetered) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY,
            )
        }

        if (!isExpedited && !isUserInitiated) {
            if (minLatencyMs > 0L) builder.setMinimumLatency(minLatencyMs)
            if (overrideDeadlineMs > 0L) builder.setOverrideDeadline(overrideDeadlineMs)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val transient = Bundle().apply { putString(EXTRA_TRANSIENT_HINT, "ns=${namespace ?: "default"}") }
            builder.setTransientExtras(transient)
            if (attachClipData) {
                builder.setClipData(
                    ClipData.newPlainText("job_clip", label),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setEstimatedNetworkBytes(32_768L, 8_192L)
            builder.setPrefetch(prefetch)
            @Suppress("DEPRECATION")
            builder.setImportantWhileForeground(importantWhileForeground)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isExpedited) {
            builder.setExpedited(true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            builder.setMinimumNetworkChunkBytes(4_096L)
            if (!isExpedited && !isUserInitiated) {
                builder.setPriority(JobInfo.PRIORITY_DEFAULT)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            builder.addDebugTag(debugTag)
            if (isUserInitiated && scheduler.canRunUserInitiatedJobs()) {
                builder.setUserInitiated(true)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            builder.setTraceTag(traceTag)
            if (removeSampleDebugTag) {
                builder.addDebugTag("transient_tag")
                builder.removeDebugTag("transient_tag")
            }
        }

        return try {
            val result = scheduler.schedule(builder.build())
            appendEvent(
                "schedule(#$jobId, ns=${namespace ?: "default"}, result=${if (result == JobScheduler.RESULT_SUCCESS) "SUCCESS" else "FAILURE"})",
            )
            result
        } catch (e: Exception) {
            appendEvent("schedule(#$jobId) failed: ${e.message}")
            JobScheduler.RESULT_FAILURE
        }
    }

    /**
     * Enqueues a [JobWorkItem] into [AppJobService] using `JobScheduler.enqueue` (API 26+).
     */
    fun enqueueWorkItemJob(
        context: Context,
        jobId: Int = 7002,
        payload: String = "work-item-${System.currentTimeMillis() % 1000}",
    ): Int {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return JobScheduler.RESULT_FAILURE
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            appendEvent("JobWorkItem enqueue requires API 26+")
            return JobScheduler.RESULT_FAILURE
        }

        val component = ComponentName(context, AppJobService::class.java)
        val jobInfo = JobInfo.Builder(jobId, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setExtras(PersistableBundle().apply { putString(EXTRA_JOB_LABEL, "WorkItem Queue") })
            .build()

        val workIntent = Intent().apply {
            putExtra(EXTRA_WORK_PAYLOAD, payload)
        }
        val workItem = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            JobWorkItem(workIntent, 16_384L, 4_096L, 2_048L)
        } else {
            JobWorkItem(workIntent)
        }

        return try {
            val result = scheduler.enqueue(jobInfo, workItem)
            appendEvent("enqueue(#$jobId, payload=$payload) -> ${if (result == JobScheduler.RESULT_SUCCESS) "SUCCESS" else "FAILURE"}")
            result
        } catch (e: Exception) {
            appendEvent("enqueue(#$jobId) failed: ${e.message}")
            JobScheduler.RESULT_FAILURE
        }
    }

    /**
     * Lists pending jobs in the specified [namespace] (or all namespaces on API 34+ when null).
     */
    fun listPendingJobs(context: Context, namespace: String? = null): List<PendingJobSummary> {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return emptyList()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (namespace != null) {
                val nsScheduler = scheduler.forNamespace(namespace)
                val nsName = nsScheduler.namespace ?: namespace
                nsScheduler.allPendingJobs.map { it.toSummary(nsName) }
            } else {
                scheduler.pendingJobsInAllNamespaces.flatMap { (ns, jobs) ->
                    val nsName = ns.ifBlank { "default" }
                    jobs.map { it.toSummary(nsName) }
                }
            }
        } else {
            scheduler.allPendingJobs.map { it.toSummary("default") }
        }
    }

    /**
     * Inspects pending job reasons and reason history (API 34–35+) for [jobId].
     */
    fun inspectJobReasons(context: Context, jobId: Int): String {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return "JobScheduler unavailable"
        val pendingJob = scheduler.getPendingJob(jobId)
        val lines = mutableListOf<String>()
        lines += "PendingJob #$jobId: ${if (pendingJob != null) "found (network=${describeNetworkConstraint(pendingJob)})" else "not pending"}"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val reason = scheduler.getPendingJobReason(jobId)
            lines += "Current Reason (API 34+): ${describePendingReason(reason)}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val reasons = scheduler.getPendingJobReasons(jobId)
            lines += "All Reasons (API 35+): ${reasons.joinToString { describePendingReason(it) }.ifEmpty { "none" }}"
            val history = scheduler.getPendingJobReasonsHistory(jobId)
            lines += "History Entries: ${history.size}"
            history.take(3).forEach { info ->
                val reasonNames = info.pendingJobReasons.joinToString { describePendingReason(it) }
                lines += "  @ ${info.timestampMillis}: $reasonNames"
            }
        }
        val summary = lines.joinToString("\n")
        appendEvent("Inspected reasons for #$jobId")
        return summary
    }

    /**
     * Schedules a [JobInfo.TriggerContentUri] job watching [MediaStore.Images.Media.EXTERNAL_CONTENT_URI]
     * with configurable update and max content-trigger delays.
     */
    fun scheduleContentTriggerJob(
        context: Context,
        jobId: Int = 7003,
        updateDelayMs: Long = 1_500L,
        maxDelayMs: Long = 10_000L,
        notifyDescendants: Boolean = true,
        namespace: String? = null,
    ): Int {
        val scheduler = resolveScheduler(context, namespace) ?: return JobScheduler.RESULT_FAILURE
        val component = ComponentName(context, AppJobService::class.java)
        val flags = if (notifyDescendants) JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS else 0
        val triggerUri = JobInfo.TriggerContentUri(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, flags)

        val builder = JobInfo.Builder(jobId, component)
            .addTriggerContentUri(triggerUri)
            .setTriggerContentUpdateDelay(updateDelayMs)
            .setTriggerContentMaxDelay(maxDelayMs)
            .setExtras(PersistableBundle().apply { putString(EXTRA_JOB_LABEL, "MediaStore Content Trigger") })

        return try {
            val result = scheduler.schedule(builder.build())
            appendEvent(
                "scheduleContentTrigger(#$jobId, uri=Images.EXTERNAL, result=${if (result == JobScheduler.RESULT_SUCCESS) "SUCCESS" else "FAILURE"})",
            )
            result
        } catch (e: Exception) {
            appendEvent("scheduleContentTrigger(#$jobId) failed: ${e.message}")
            JobScheduler.RESULT_FAILURE
        }
    }

    /**
     * Inspects all [JobInfo] properties for a pending [jobId] (trigger URIs, network request,
     * clip data, foreground importance, debug tags, and trace tag).
     */
    fun inspectJobInfo(context: Context, jobId: Int = 7001, namespace: String? = null): String {
        val scheduler = resolveScheduler(context, namespace) ?: return "JobScheduler unavailable"
        val job = scheduler.getPendingJob(jobId) ?: return "No pending JobInfo found for #$jobId (ns=${namespace ?: "default"})"
        val lines = mutableListOf(
            "JobInfo #$jobId (${job.service.shortClassName})",
            "  networkType=${describeNetworkConstraint(job)}, persisted=${job.isPersisted}, charging=${job.isRequireCharging}",
            "  backoffPolicy=${job.backoffPolicy}, initialBackoffMs=${job.initialBackoffMillis}",
            "  triggerContentUris=${job.triggerContentUris?.joinToString { "${it.uri} (flags=${it.flags})" } ?: "none"}",
            "  triggerContentUpdateDelayMs=${job.triggerContentUpdateDelay}, maxDelayMs=${job.triggerContentMaxDelay}",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            lines += "  clipData=${job.clipData?.description?.label ?: "none"}, clipGrantFlags=${job.clipGrantFlags}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            val importantWhileForeground = job.isImportantWhileForeground
            lines += "  importantWhileForeground=$importantWhileForeground, prefetch=${job.isPrefetch}"
            lines += "  requiredNetwork=${job.requiredNetwork ?: "default"}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lines += "  expedited=${job.isExpedited}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            lines += "  userInitiated=${job.isUserInitiated}, debugTags=${job.debugTags}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            lines += "  traceTag=${job.traceTag ?: "none"}"
        }
        appendEvent("Inspected JobInfo #$jobId")
        return lines.joinToString("\n")
    }

    /**
     * Cancels a specific [jobId], optionally scoped to [namespace] on API 34+.
     */
    fun cancelJob(context: Context, jobId: Int, namespace: String? = null) {
        val scheduler = resolveScheduler(context, namespace) ?: return
        scheduler.cancel(jobId)
        appendEvent("cancel(#$jobId, ns=${namespace ?: "default"})")
    }

    /**
     * Cancels all pending jobs in the default namespace or across all namespaces (API 34+).
     */
    fun cancelAllJobs(context: Context, allNamespaces: Boolean = false) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (allNamespaces && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            scheduler.cancelInAllNamespaces()
            appendEvent("cancelInAllNamespaces() called")
        } else {
            scheduler.cancelAll()
            appendEvent("cancelAll() called")
        }
    }

    private fun resolveScheduler(context: Context, namespace: String?): JobScheduler? {
        val base = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return null
        return if (!namespace.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            base.forNamespace(namespace)
        } else {
            base
        }
    }

    private fun describeNetworkConstraint(job: JobInfo): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val req = job.requiredNetwork ?: return "NONE"
            return when {
                req.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> "UNMETERED"
                req.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) -> "NOT_ROAMING"
                req.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
                req.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> "ANY"
                else -> req.toString()
            }
        }
        @Suppress("DEPRECATION")
        return when (val netType = job.networkType) {
            JobInfo.NETWORK_TYPE_NONE -> "NONE"
            JobInfo.NETWORK_TYPE_ANY -> "ANY"
            JobInfo.NETWORK_TYPE_UNMETERED -> "UNMETERED"
            JobInfo.NETWORK_TYPE_NOT_ROAMING -> "NOT_ROAMING"
            JobInfo.NETWORK_TYPE_CELLULAR -> "CELLULAR"
            else -> "TYPE_$netType"
        }
    }

    private fun JobInfo.toSummary(namespace: String): PendingJobSummary {
        return PendingJobSummary(
            jobId = id,
            namespace = namespace,
            networkType = describeNetworkConstraint(this),
            isPersisted = isPersisted,
            isExpedited = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) isExpedited else false,
            isUserInitiated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) isUserInitiated else false,
            requiresCharging = isRequireCharging,
        )
    }

    private fun describePendingReason(reason: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return "CODE_$reason"
        return when (reason) {
            JobScheduler.PENDING_JOB_REASON_APP -> "APP"
            JobScheduler.PENDING_JOB_REASON_APP_STANDBY -> "APP_STANDBY"
            JobScheduler.PENDING_JOB_REASON_BACKGROUND_RESTRICTION -> "BACKGROUND_RESTRICTION"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_BATTERY_NOT_LOW -> "BATTERY_NOT_LOW"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_CHARGING -> "CHARGING"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_CONNECTIVITY -> "CONNECTIVITY"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_CONTENT_TRIGGER -> "CONTENT_TRIGGER"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_DEADLINE -> "DEADLINE"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_DEVICE_IDLE -> "DEVICE_IDLE"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_MINIMUM_LATENCY -> "MIN_LATENCY"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_PREFETCH -> "PREFETCH"
            JobScheduler.PENDING_JOB_REASON_CONSTRAINT_STORAGE_NOT_LOW -> "STORAGE_NOT_LOW"
            JobScheduler.PENDING_JOB_REASON_DEVICE_STATE -> "DEVICE_STATE"
            JobScheduler.PENDING_JOB_REASON_EXECUTING -> "EXECUTING"
            JobScheduler.PENDING_JOB_REASON_INVALID_JOB_ID -> "INVALID_JOB_ID"
            JobScheduler.PENDING_JOB_REASON_JOB_SCHEDULER_OPTIMIZATION -> "OPTIMIZATION"
            JobScheduler.PENDING_JOB_REASON_QUOTA -> "QUOTA"
            JobScheduler.PENDING_JOB_REASON_USER -> "USER"
            else -> "UNDEFINED($reason)"
        }
    }

    /**
     * Formats [JobParameters.getStopReason] constants into readable labels.
     */
    fun describeStopReason(stopReason: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return "CODE_$stopReason"
        return when (stopReason) {
            JobParameters.STOP_REASON_CANCELLED_BY_APP -> "CANCELLED_BY_APP"
            JobParameters.STOP_REASON_PREEMPT -> "PREEMPT"
            JobParameters.STOP_REASON_TIMEOUT -> "TIMEOUT"
            JobParameters.STOP_REASON_DEVICE_STATE -> "DEVICE_STATE"
            JobParameters.STOP_REASON_CONSTRAINT_BATTERY_NOT_LOW -> "BATTERY_NOT_LOW"
            JobParameters.STOP_REASON_CONSTRAINT_CHARGING -> "CHARGING"
            JobParameters.STOP_REASON_CONSTRAINT_CONNECTIVITY -> "CONNECTIVITY"
            JobParameters.STOP_REASON_CONSTRAINT_DEVICE_IDLE -> "DEVICE_IDLE"
            JobParameters.STOP_REASON_CONSTRAINT_STORAGE_NOT_LOW -> "STORAGE_NOT_LOW"
            JobParameters.STOP_REASON_QUOTA -> "QUOTA"
            JobParameters.STOP_REASON_BACKGROUND_RESTRICTION -> "BACKGROUND_RESTRICTION"
            JobParameters.STOP_REASON_APP_STANDBY -> "APP_STANDBY"
            JobParameters.STOP_REASON_USER -> "USER"
            JobParameters.STOP_REASON_SYSTEM_PROCESSING -> "SYSTEM_PROCESSING"
            else -> "REASON_$stopReason"
        }
    }
}
