package com.example.droidsample.systempro

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Diagnostics for historical process exits, memory pressure, running processes, and app standby buckets.
 */
class ProcessAndExitDiagnostics(private val context: Context) {

    private val activityManager: ActivityManager? =
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

    private val usageStatsManager: UsageStatsManager? =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    private val _memorySnapshot = MutableStateFlow(readMemorySnapshot())
    val memorySnapshot: StateFlow<MemorySnapshot> = _memorySnapshot.asStateFlow()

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

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readExitReasonsApi30(
        am: ActivityManager,
        packageName: String?,
        pid: Int,
        maxNum: Int
    ): List<ProcessExitRecord> {
        val reasons = am.getHistoricalProcessExitReasons(packageName, pid, maxNum)
        return reasons.map { info ->
            ProcessExitRecord(
                pid = info.pid,
                processName = info.processName,
                reasonCode = info.reason,
                reasonName = mapExitReasonName(info.reason),
                subReason = 0,
                status = info.status,
                timestampMs = info.timestamp,
                pssKb = info.pss,
                rssKb = info.rss,
                description = info.description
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
    private fun mapExitReasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_UNKNOWN -> "UNKNOWN"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        else -> "REASON_$reason"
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
