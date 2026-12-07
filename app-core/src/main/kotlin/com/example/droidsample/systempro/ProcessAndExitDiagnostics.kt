package com.example.droidsample.systempro

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.ApplicationStartInfo
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor
import java.util.function.Consumer

/**
 * Diagnostics for historical process exits, `ActivityManager` state, `ApplicationStartInfo` (API 35+),
 * memory pressure, running processes, and `UsageStatsManager` queries.
 */
class ProcessAndExitDiagnostics(private val context: Context) {

    private val activityManager: ActivityManager? =
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

    private val usageStatsManager: UsageStatsManager? =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    private val mainExecutor: Executor = Executor { runnable ->
        android.os.Handler(context.mainLooper).post(runnable)
    }

    private var startInfoListener: Any? = null

    private val _memorySnapshot = MutableStateFlow(readMemorySnapshot())

    /** Live [StateFlow] of the latest [MemorySnapshot]. */
    val memorySnapshot: StateFlow<MemorySnapshot> = _memorySnapshot.asStateFlow()

    private val _lastStartInfoEvent = MutableStateFlow<String?>(null)

    /** Live [StateFlow] of the latest `ApplicationStartInfo` completion callback message. */
    val lastStartInfoEvent: StateFlow<String?> = _lastStartInfoEvent.asStateFlow()

    /**
     * Queries `ActivityManager.getHistoricalProcessExitReasons` on API 30+.
     */
    fun getHistoricalExitReasons(
        packageName: String? = context.packageName,
        pid: Int = 0,
        maxNum: Int = 20
    ): DiagnosticOutcome<List<ProcessExitRecord>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return DiagnosticOutcome.UnsupportedApi(
                minApi = Build.VERSION_CODES.R,
                feature = "ApplicationExitInfo"
            )
        }
        val am = activityManager
            ?: return DiagnosticOutcome.Error("ActivityManager unavailable")
        return runCatching {
            readExitReasonsApi30(am, packageName, pid, maxNum)
        }.fold(
            onSuccess = { DiagnosticOutcome.Available(it) },
            onFailure = { DiagnosticOutcome.Error(it.message ?: "Failed to query exit reasons") }
        )
    }

    /**
     * Reads historical process exit records from `ActivityManager.getHistoricalProcessExitReasons` (API 30+).
     */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun readExitReasonsApi30(
        am: ActivityManager,
        packageName: String?,
        pid: Int,
        maxNum: Int
    ): List<ProcessExitRecord> {
        val reasons = am.getHistoricalProcessExitReasons(packageName, pid, maxNum)
        return reasons.map { info ->
            val hasTrace = runCatching {
                info.traceInputStream?.use { stream -> stream.read() != -1 } ?: false
            }.getOrDefault(false)
            val summaryPreview = runCatching {
                info.processStateSummary?.let { bytes -> String(bytes, Charsets.UTF_8) }
            }.getOrNull()

            ProcessExitRecord(
                pid = info.pid,
                processName = info.processName,
                reasonCode = info.reason,
                reasonName = mapExitReasonName(info.reason),
                subReason = info.importance,
                status = info.status,
                timestampMs = info.timestamp,
                pssKb = info.pss,
                rssKb = info.rss,
                description = info.description,
                definingUid = info.definingUid,
                packageUid = info.packageUid,
                realUid = info.realUid,
                userHandle = info.userHandle.toString(),
                hasTraceStream = hasTrace,
                stateSummary = summaryPreview,
            )
        }
    }

    /**
     * Refreshes and returns the current [MemorySnapshot].
     */
    fun refreshMemorySnapshot(): MemorySnapshot {
        val snapshot = readMemorySnapshot()
        _memorySnapshot.value = snapshot
        return snapshot
    }

    /**
     * Reads `ActivityManager.MemoryInfo` and `isLowRamDevice`.
     */
    fun readMemorySnapshot(): MemorySnapshot {
        val am = activityManager ?: return MemorySnapshot(
            totalMemBytes = 0L,
            availMemBytes = 0L,
            thresholdBytes = 0L,
            lowMemory = false,
            isLowRamDevice = false
        )
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return MemorySnapshot(
            totalMemBytes = memInfo.totalMem,
            availMemBytes = memInfo.availMem,
            thresholdBytes = memInfo.threshold,
            lowMemory = memInfo.lowMemory,
            isLowRamDevice = am.isLowRamDevice
        )
    }

    /**
     * Reads an extended [ActivityManagerSnapshot] covering heap limits, lock-task state,
     * `getMyMemoryState`, `getAppTasks`, `getDeviceConfigurationInfo`, and test-harness flags.
     */
    fun getActivityManagerSnapshot(): ActivityManagerSnapshot {
        val am = activityManager ?: return ActivityManagerSnapshot(
            memoryClass = 0,
            largeMemoryClass = 0,
            myProcessImportance = -1,
            isBackgroundRestricted = false,
            lockTaskModeState = ActivityManager.LOCK_TASK_MODE_NONE,
            lockTaskModeLabel = "UNAVAILABLE",
            isInLockTaskMode = false,
            appTaskCount = 0,
            appTaskThumbnailSize = "N/A",
            glEsVersion = "N/A",
            isLowMemoryKillReportSupported = false,
            isRunningInUserTestHarness = false,
            isUserAMonkey = false,
            errorProcessCount = 0,
        )

        val myState = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(myState)
        val lockMode = am.lockTaskModeState
        val lockModeLabel = when (lockMode) {
            ActivityManager.LOCK_TASK_MODE_NONE -> "NONE"
            ActivityManager.LOCK_TASK_MODE_LOCKED -> "LOCKED"
            ActivityManager.LOCK_TASK_MODE_PINNED -> "PINNED"
            else -> "MODE_$lockMode"
        }
        val thumbSize = am.appTaskThumbnailSize
        val configInfo = am.deviceConfigurationInfo

        return ActivityManagerSnapshot(
            memoryClass = am.memoryClass,
            largeMemoryClass = am.largeMemoryClass,
            myProcessImportance = myState.importance,
            isBackgroundRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                am.isBackgroundRestricted
            } else {
                false
            },
            lockTaskModeState = lockMode,
            lockTaskModeLabel = lockModeLabel,
            isInLockTaskMode = lockMode != ActivityManager.LOCK_TASK_MODE_NONE,
            appTaskCount = am.appTasks.size,
            appTaskThumbnailSize = "${thumbSize.width}x${thumbSize.height}",
            glEsVersion = configInfo.glEsVersion,
            isLowMemoryKillReportSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ActivityManager.isLowMemoryKillReportSupported()
            } else {
                false
            },
            isRunningInUserTestHarness = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ActivityManager.isRunningInUserTestHarness()
            } else {
                false
            },
            isUserAMonkey = ActivityManager.isUserAMonkey(),
            errorProcessCount = am.processesInErrorState?.size ?: 0,
        )
    }

    /**
     * Stores custom state bytes via `ActivityManager.setProcessStateSummary` (API 30+).
     */
    fun setProcessStateSummary(summary: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val am = activityManager ?: return false
        return runCatching {
            am.setProcessStateSummary(summary.toByteArray(Charsets.UTF_8))
            true
        }.getOrDefault(false)
    }

    /**
     * Configures or clears the ART heap-watch limit via `ActivityManager.setWatchHeapLimit` / `clearWatchHeapLimit`.
     */
    fun configureWatchHeapLimit(limitBytes: Long?): Boolean {
        val am = activityManager ?: return false
        return runCatching {
            if (limitBytes != null && limitBytes > 0L) {
                am.setWatchHeapLimit(limitBytes)
            } else {
                am.clearWatchHeapLimit()
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Queries `ActivityManager.getHistoricalProcessStartReasons` on API 35+.
     */
    fun getHistoricalProcessStartReasons(maxNum: Int = 10): DiagnosticOutcome<List<ApplicationStartRecord>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return DiagnosticOutcome.UnsupportedApi(
                minApi = Build.VERSION_CODES.VANILLA_ICE_CREAM,
                feature = "ApplicationStartInfo"
            )
        }
        val am = activityManager ?: return DiagnosticOutcome.Error("ActivityManager unavailable")
        return runCatching {
            readStartReasonsApi35(am, maxNum)
        }.fold(
            onSuccess = { DiagnosticOutcome.Available(it) },
            onFailure = { DiagnosticOutcome.Error(it.message ?: "Failed to query start reasons") }
        )
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun readStartReasonsApi35(am: ActivityManager, maxNum: Int): List<ApplicationStartRecord> {
        return am.getHistoricalProcessStartReasons(maxNum).map { info ->
            ApplicationStartRecord(
                pid = info.pid,
                processName = info.processName,
                reasonLabel = mapStartReason(info.reason),
                startTypeLabel = mapStartType(info.startType),
                startupStateLabel = mapStartupState(info.startupState),
                startComponentLabel = mapStartComponent(info.startComponent),
                launchModeLabel = mapLaunchMode(info.launchMode),
                wasForceStopped = info.wasForceStopped(),
                timestampCount = info.startupTimestamps.size,
            )
        }
    }

    /**
     * Registers `ActivityManager.addApplicationStartInfoCompletionListener` on API 35+.
     */
    fun registerStartInfoCompletionListener(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("ApplicationStartInfo requires API 35+"))
        }
        val am = activityManager ?: return Result.failure(IllegalStateException("ActivityManager unavailable"))
        return registerStartInfoListenerApi35(am)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun registerStartInfoListenerApi35(am: ActivityManager): Result<Unit> = runCatching {
        if (startInfoListener == null) {
            val listener = Consumer<ApplicationStartInfo> { info ->
                _lastStartInfoEvent.value = "${info.processName} (${mapStartType(info.startType)} / ${mapStartupState(info.startupState)})"
            }
            am.addApplicationStartInfoCompletionListener(mainExecutor, listener)
            startInfoListener = listener
            _lastStartInfoEvent.value = "Listener registered"
        }
    }

    /**
     * Unregisters the `ApplicationStartInfo` completion listener on API 35+.
     */
    fun unregisterStartInfoCompletionListener(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("ApplicationStartInfo requires API 35+"))
        }
        val am = activityManager ?: return Result.failure(IllegalStateException("ActivityManager unavailable"))
        return unregisterStartInfoListenerApi35(am)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun unregisterStartInfoListenerApi35(am: ActivityManager): Result<Unit> = runCatching {
        @Suppress("UNCHECKED_CAST")
        val listener = startInfoListener as? Consumer<ApplicationStartInfo>
        if (listener != null) {
            am.removeApplicationStartInfoCompletionListener(listener)
            startInfoListener = null
            _lastStartInfoEvent.value = "Listener unregistered"
        }
    }

    /**
     * Returns whether the device is configured as a low-RAM device.
     */
    fun isLowRamDevice(): Boolean = activityManager?.isLowRamDevice ?: false

    /**
     * Returns currently running app processes visible to this app via `ActivityManager.getRunningAppProcesses()`.
     */
    fun getRunningAppProcesses(): List<RunningProcessSummary> {
        val processes = activityManager?.runningAppProcesses ?: return emptyList()
        return processes.map { proc ->
            RunningProcessSummary(
                pid = proc.pid,
                processName = proc.processName.orEmpty(),
                importance = proc.importance,
                importanceName = mapImportanceName(proc.importance),
                pkgList = proc.pkgList?.toList().orEmpty()
            )
        }
    }

    /**
     * Queries `UsageStatsManager.getAppStandbyBucket()` on API 28+.
     */
    fun getAppStandbyBucket(): AppStandbyBucketInfo {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return AppStandbyBucketInfo(
                bucketCode = -1,
                bucketName = "UNSUPPORTED_PRE_API_28",
                supported = false
            )
        }
        val usm = usageStatsManager ?: return AppStandbyBucketInfo(
            bucketCode = -1,
            bucketName = "SERVICE_UNAVAILABLE",
            supported = false
        )
        return readStandbyBucketApi28(usm)
    }

    /**
     * Queries `UsageStatsManager` usage stats, configurations, event stats, and events over the past [windowHours].
     */
    fun queryUsageDiagnostics(windowHours: Int = 24): UsageStatsSummary {
        val usm = usageStatsManager ?: return UsageStatsSummary(
            isAppInactive = false,
            usageStatsCount = 0,
            aggregatedPackagesCount = 0,
            configurationCount = 0,
            eventStatsCount = 0,
            eventsCount = 0,
            selfEventsCount = 0,
            filteredEventsApi35Count = 0,
        )
        val end = System.currentTimeMillis()
        val begin = end - windowHours.coerceIn(1, 168) * 3_600_000L

        val inactive = runCatching { usm.isAppInactive(context.packageName) }.getOrDefault(false)
        val usageStats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, begin, end).size
        }.getOrDefault(0)
        val aggregated = runCatching {
            usm.queryAndAggregateUsageStats(begin, end).size
        }.getOrDefault(0)
        val configs = runCatching {
            usm.queryConfigurations(UsageStatsManager.INTERVAL_DAILY, begin, end).size
        }.getOrDefault(0)
        val eventStats = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                usm.queryEventStats(UsageStatsManager.INTERVAL_DAILY, begin, end).size
            }.getOrDefault(0)
        } else {
            0
        }
        val eventsCount = runCatching {
            val events = usm.queryEvents(begin, end)
            var count = 0
            val event = android.app.usage.UsageEvents.Event()
            while (events.hasNextEvent() && count < 500) {
                events.getNextEvent(event)
                count++
            }
            count
        }.getOrDefault(0)
        val selfEventsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val events = usm.queryEventsForSelf(begin, end)
                var count = 0
                val event = android.app.usage.UsageEvents.Event()
                while (events.hasNextEvent() && count < 500) {
                    events.getNextEvent(event)
                    count++
                }
                count
            }.getOrDefault(0)
        } else {
            0
        }
        val filteredEventsApi35 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                val query = UsageEventsQuery.Builder(begin, end)
                    .setPackageNames(context.packageName)
                    .build()
                val events = usm.queryEvents(query)
                var count = 0
                val event = android.app.usage.UsageEvents.Event()
                while (events != null && events.hasNextEvent() && count < 500) {
                    events.getNextEvent(event)
                    count++
                }
                count
            }.getOrDefault(0)
        } else {
            0
        }

        return UsageStatsSummary(
            isAppInactive = inactive,
            usageStatsCount = usageStats,
            aggregatedPackagesCount = aggregated,
            configurationCount = configs,
            eventStatsCount = eventStats,
            eventsCount = eventsCount,
            selfEventsCount = selfEventsCount,
            filteredEventsApi35Count = filteredEventsApi35,
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun readStandbyBucketApi28(usm: UsageStatsManager): AppStandbyBucketInfo {
        val bucket = usm.appStandbyBucket
        return AppStandbyBucketInfo(
            bucketCode = bucket,
            bucketName = mapStandbyBucketName(bucket),
            supported = true
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun mapExitReasonName(reason: Int): String = when {
        reason == ApplicationExitInfo.REASON_UNKNOWN -> "UNKNOWN"
        reason == ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        reason == ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        reason == ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        reason == ApplicationExitInfo.REASON_CRASH -> "CRASH"
        reason == ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        reason == ApplicationExitInfo.REASON_ANR -> "ANR"
        reason == ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        reason == ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        reason == ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        reason == ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        reason == ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        reason == ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        reason == ApplicationExitInfo.REASON_OTHER -> "OTHER"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            reason == ApplicationExitInfo.REASON_FREEZER -> "FREEZER"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            reason == ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> "PACKAGE_STATE_CHANGE"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            reason == ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "PACKAGE_UPDATED"
        else -> "REASON_$reason"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun mapStartReason(reason: Int): String = when (reason) {
        ApplicationStartInfo.START_REASON_ALARM -> "ALARM"
        ApplicationStartInfo.START_REASON_BACKUP -> "BACKUP"
        ApplicationStartInfo.START_REASON_BOOT_COMPLETE -> "BOOT_COMPLETE"
        ApplicationStartInfo.START_REASON_BROADCAST -> "BROADCAST"
        ApplicationStartInfo.START_REASON_CONTENT_PROVIDER -> "CONTENT_PROVIDER"
        ApplicationStartInfo.START_REASON_JOB -> "JOB"
        ApplicationStartInfo.START_REASON_LAUNCHER -> "LAUNCHER"
        ApplicationStartInfo.START_REASON_LAUNCHER_RECENTS -> "LAUNCHER_RECENTS"
        ApplicationStartInfo.START_REASON_PUSH -> "PUSH"
        ApplicationStartInfo.START_REASON_SERVICE -> "SERVICE"
        ApplicationStartInfo.START_REASON_START_ACTIVITY -> "START_ACTIVITY"
        else -> "OTHER($reason)"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun mapStartType(type: Int): String = when (type) {
        ApplicationStartInfo.START_TYPE_COLD -> "COLD"
        ApplicationStartInfo.START_TYPE_WARM -> "WARM"
        ApplicationStartInfo.START_TYPE_HOT -> "HOT"
        else -> "UNSET"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun mapStartupState(state: Int): String = when (state) {
        ApplicationStartInfo.STARTUP_STATE_STARTED -> "STARTED"
        ApplicationStartInfo.STARTUP_STATE_FIRST_FRAME_DRAWN -> "FIRST_FRAME_DRAWN"
        ApplicationStartInfo.STARTUP_STATE_ERROR -> "ERROR"
        else -> "STATE_$state"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun mapStartComponent(component: Int): String = when (component) {
        ApplicationStartInfo.START_COMPONENT_ACTIVITY -> "ACTIVITY"
        ApplicationStartInfo.START_COMPONENT_BROADCAST -> "BROADCAST"
        ApplicationStartInfo.START_COMPONENT_CONTENT_PROVIDER -> "CONTENT_PROVIDER"
        ApplicationStartInfo.START_COMPONENT_SERVICE -> "SERVICE"
        else -> "OTHER"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun mapLaunchMode(mode: Int): String = when (mode) {
        ApplicationStartInfo.LAUNCH_MODE_STANDARD -> "STANDARD"
        ApplicationStartInfo.LAUNCH_MODE_SINGLE_TOP -> "SINGLE_TOP"
        ApplicationStartInfo.LAUNCH_MODE_SINGLE_TASK -> "SINGLE_TASK"
        ApplicationStartInfo.LAUNCH_MODE_SINGLE_INSTANCE -> "SINGLE_INSTANCE"
        ApplicationStartInfo.LAUNCH_MODE_SINGLE_INSTANCE_PER_TASK -> "SINGLE_INSTANCE_PER_TASK"
        else -> "MODE_$mode"
    }

    private fun mapImportanceName(importance: Int): String = when (importance) {
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "FOREGROUND"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE -> "FOREGROUND_SERVICE"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_TOP_SLEEPING -> "TOP_SLEEPING"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "VISIBLE"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE -> "PERCEPTIBLE"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_CANT_SAVE_STATE -> "CANT_SAVE_STATE"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE -> "SERVICE"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED -> "CACHED"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_GONE -> "GONE"
        else -> "IMPORTANCE_$importance"
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun mapStandbyBucketName(bucket: Int): String = when {
        bucket == UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "ACTIVE"
        bucket == UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "WORKING_SET"
        bucket == UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "FREQUENT"
        bucket == UsageStatsManager.STANDBY_BUCKET_RARE -> "RARE"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            bucket == UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> "RESTRICTED"
        else -> "BUCKET_$bucket"
    }
}
