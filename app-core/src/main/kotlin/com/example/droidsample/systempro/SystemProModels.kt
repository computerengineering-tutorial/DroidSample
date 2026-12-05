package com.example.droidsample.systempro

/**
 * Immutable record representing a historical process exit from `ActivityManager.getHistoricalProcessExitReasons`.
 */
data class ProcessExitRecord(
    val pid: Int,
    val processName: String,
    val reasonCode: Int,
    val reasonName: String,
    val subReason: Int,
    val status: Int,
    val timestampMs: Long,
    val pssKb: Long,
    val rssKb: Long,
    val description: String?
)

/**
 * Snapshot of system memory and low-RAM status from `ActivityManager.MemoryInfo`.
 */
data class MemorySnapshot(
    val totalMemBytes: Long,
    val availMemBytes: Long,
    val thresholdBytes: Long,
    val lowMemory: Boolean,
    val isLowRamDevice: Boolean
)

/**
 * Summary of a currently running app process from `ActivityManager.RunningAppProcessInfo`.
 */
data class RunningProcessSummary(
    val pid: Int,
    val processName: String,
    val importance: Int,
    val importanceName: String,
    val pkgList: List<String>
)

/**
 * App standby bucket state from `UsageStatsManager.getAppStandbyBucket` (API 28+).
 */
data class AppStandbyBucketInfo(
    val bucketCode: Int,
    val bucketName: String,
    val supported: Boolean
)

/**
 * Combined snapshot of power, thermal, battery optimization, and app standby state.
 */
data class PowerThermalSnapshot(
    val thermalStatus: Int,
    val thermalStatusName: String,
    val thermalHeadroomSec: Float?,
    val isPowerSaveMode: Boolean,
    val isDeviceIdleMode: Boolean,
    val isInteractive: Boolean,
    val isIgnoringBatteryOptimizations: Boolean,
    val appStandbyBucket: Int,
    val appStandbyBucketName: String = "UNKNOWN"
)

/**
 * Current state of the managed partial WakeLock.
 */
data class WakeLockState(
    val isHeld: Boolean,
    val tag: String?,
    val timeoutMs: Long,
    val acquiredAtMs: Long?
)

/**
 * Current exact-alarm capability and next scheduled alarm clock info from `AlarmManager`.
 */
data class ExactAlarmStatus(
    val canScheduleExactAlarms: Boolean,
    val nextAlarmTriggerAtMs: Long?,
    val nextAlarmShowIntentPackage: String?,
    val requiresPermissionPrompt: Boolean
)

/**
 * Outcome of posting a rich notification via `RichNotificationEngine`.
 */
sealed interface NotificationPostResult {
    data class Posted(val notificationId: Int, val styleName: String) : NotificationPostResult
    data object PermissionDenied : NotificationPostResult
    data class UnsupportedApi(val minApi: Int, val feature: String) : NotificationPostResult
    data class Failed(val reason: String) : NotificationPostResult
}

/**
 * Wrapper for diagnostic queries that may be gated by Android API level.
 */
sealed interface DiagnosticOutcome<out T> {
    data class Available<T>(val data: T) : DiagnosticOutcome<T>
    data class UnsupportedApi(val minApi: Int, val feature: String) : DiagnosticOutcome<Nothing>
    data class Error(val message: String) : DiagnosticOutcome<Nothing>
}
