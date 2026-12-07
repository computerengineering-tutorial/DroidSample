package com.example.droidsample.systempro

/**
 * Immutable record representing a historical process exit from `ActivityManager.getHistoricalProcessExitReasons`.
 *
 * @property pid Process ID of the exited process.
 * @property processName Name of the exited process.
 * @property reasonCode Numeric exit reason code from `ApplicationExitInfo.getReason()`.
 * @property reasonName Human-readable exit reason label.
 * @property subReason Numeric sub-reason code.
 * @property status Exit status code.
 * @property timestampMs Epoch timestamp in milliseconds when the exit occurred.
 * @property pssKb Proportional set size in kilobytes.
 * @property rssKb Resident set size in kilobytes.
 * @property description Optional diagnostic description.
 * @property definingUid Defining UID from `ApplicationExitInfo.getDefiningUid()`.
 * @property packageUid Package UID from `ApplicationExitInfo.getPackageUid()`.
 * @property realUid Real UID from `ApplicationExitInfo.getRealUid()`.
 * @property userHandle Label of the `UserHandle` associated with the exit.
 * @property hasTraceStream Whether `getTraceInputStream()` returned a non-null trace stream.
 * @property stateSummary UTF-8 preview of `getProcessStateSummary()`, if set.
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
    val description: String?,
    val definingUid: Int = -1,
    val packageUid: Int = -1,
    val realUid: Int = -1,
    val userHandle: String = "",
    val hasTraceStream: Boolean = false,
    val stateSummary: String? = null,
)

/**
 * Snapshot of system memory and low-RAM status from `ActivityManager.MemoryInfo`.
 *
 * @property totalMemBytes Total accessible device memory in bytes.
 * @property availMemBytes Currently available memory in bytes.
 * @property thresholdBytes Low-memory threshold in bytes.
 * @property lowMemory Whether the system considers itself in a low-memory state.
 * @property isLowRamDevice Whether the device is configured as a low-RAM device.
 */
data class MemorySnapshot(
    val totalMemBytes: Long,
    val availMemBytes: Long,
    val thresholdBytes: Long,
    val lowMemory: Boolean,
    val isLowRamDevice: Boolean
)

/**
 * Extended snapshot of `ActivityManager` process, memory-class, lock-task, and configuration state.
 *
 * @property memoryClass Standard per-app heap limit in MB.
 * @property largeMemoryClass Large-heap limit in MB.
 * @property myProcessImportance Current process importance from `getMyMemoryState()`.
 * @property isBackgroundRestricted Whether background execution is restricted (API 28+).
 * @property lockTaskModeState Lock-task mode integer constant.
 * @property lockTaskModeLabel Human-readable lock-task mode label.
 * @property isInLockTaskMode Whether the device is currently in lock-task mode.
 * @property appTaskCount Number of tasks returned by `getAppTasks()`.
 * @property appTaskThumbnailSize Formatted thumbnail dimensions from `getAppTaskThumbnailSize()`.
 * @property glEsVersion OpenGL ES version string from `getDeviceConfigurationInfo()`.
 * @property isLowMemoryKillReportSupported Whether LMK reporting is supported (API 30+).
 * @property isRunningInUserTestHarness Whether running in a user test harness (API 29+).
 * @property isUserAMonkey Whether `isUserAMonkey()` is true.
 * @property errorProcessCount Count of processes reported by `getProcessesInErrorState()`.
 */
data class ActivityManagerSnapshot(
    val memoryClass: Int,
    val largeMemoryClass: Int,
    val myProcessImportance: Int,
    val isBackgroundRestricted: Boolean,
    val lockTaskModeState: Int,
    val lockTaskModeLabel: String,
    val isInLockTaskMode: Boolean,
    val appTaskCount: Int,
    val appTaskThumbnailSize: String,
    val glEsVersion: String,
    val isLowMemoryKillReportSupported: Boolean,
    val isRunningInUserTestHarness: Boolean,
    val isUserAMonkey: Boolean,
    val errorProcessCount: Int,
)

/**
 * Record representing an `ApplicationStartInfo` entry from `ActivityManager.getHistoricalProcessStartReasons` (API 35+).
 *
 * @property pid Process ID of the started process.
 * @property processName Name of the started process.
 * @property reasonLabel Human-readable start reason.
 * @property startTypeLabel Start type label (COLD, WARM, HOT).
 * @property startupStateLabel Startup state label.
 * @property startComponentLabel Component type that triggered the start.
 * @property launchModeLabel Activity launch mode label.
 * @property wasForceStopped Whether the app was force-stopped prior to this start.
 * @property timestampCount Number of recorded startup phase timestamps.
 */
data class ApplicationStartRecord(
    val pid: Int,
    val processName: String,
    val reasonLabel: String,
    val startTypeLabel: String,
    val startupStateLabel: String,
    val startComponentLabel: String,
    val launchModeLabel: String,
    val wasForceStopped: Boolean,
    val timestampCount: Int,
)

/**
 * Summary of `UsageStatsManager` queries for the current app and recent time window.
 *
 * @property isAppInactive Whether `isAppInactive(packageName)` is true.
 * @property usageStatsCount Number of `UsageStats` records returned by `queryUsageStats()`.
 * @property aggregatedPackagesCount Number of packages in `queryAndAggregateUsageStats()`.
 * @property configurationCount Number of `ConfigurationStats` returned by `queryConfigurations()`.
 * @property eventStatsCount Number of `EventStats` returned by `queryEventStats()` (API 28+).
 * @property eventsCount Number of `UsageEvents.Event` entries returned by `queryEvents()`.
 * @property selfEventsCount Number of events returned by `queryEventsForSelf()` (API 28+).
 * @property filteredEventsApi35Count Number of events returned by `queryEvents(UsageEventsQuery)` (API 35+).
 */
data class UsageStatsSummary(
    val isAppInactive: Boolean,
    val usageStatsCount: Int,
    val aggregatedPackagesCount: Int,
    val configurationCount: Int,
    val eventStatsCount: Int,
    val eventsCount: Int,
    val selfEventsCount: Int,
    val filteredEventsApi35Count: Int,
)

/**
 * Summary of a currently running app process from `ActivityManager.RunningAppProcessInfo`.
 *
 * @property pid Process ID.
 * @property processName Process name.
 * @property importance Numeric importance level.
 * @property importanceName Human-readable importance label.
 * @property pkgList Packages hosted in this process.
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
 *
 * @property bucketCode Numeric standby bucket constant.
 * @property bucketName Human-readable bucket name.
 * @property supported Whether app standby bucket queries are supported on this API level.
 */
data class AppStandbyBucketInfo(
    val bucketCode: Int,
    val bucketName: String,
    val supported: Boolean
)

/**
 * Combined snapshot of power, thermal, battery optimization, and app standby state.
 *
 * @property thermalStatus Numeric thermal status from `PowerManager.currentThermalStatus`.
 * @property thermalStatusName Human-readable thermal status label.
 * @property thermalHeadroomSec Thermal headroom forecast in seconds (API 30+), or `null`.
 * @property isPowerSaveMode Whether Battery Saver is active.
 * @property isDeviceIdleMode Whether Doze mode is active.
 * @property isInteractive Whether the screen is interactive.
 * @property isIgnoringBatteryOptimizations Whether the app is exempt from battery optimizations.
 * @property appStandbyBucket Numeric standby bucket code.
 * @property appStandbyBucketName Human-readable standby bucket name.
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
 *
 * @property isHeld Whether the WakeLock is currently held.
 * @property tag Tag assigned to the WakeLock, or `null`.
 * @property timeoutMs Timeout duration in milliseconds.
 * @property acquiredAtMs Epoch timestamp when acquired, or `null`.
 */
data class WakeLockState(
    val isHeld: Boolean,
    val tag: String?,
    val timeoutMs: Long,
    val acquiredAtMs: Long?
)

/**
 * Current exact-alarm capability and next scheduled alarm clock info from `AlarmManager`.
 *
 * @property canScheduleExactAlarms Whether exact alarms can be scheduled.
 * @property nextAlarmTriggerAtMs Trigger timestamp of next alarm clock, or `null`.
 * @property nextAlarmShowIntentPackage Creator package of the next alarm's show intent, or `null`.
 * @property requiresPermissionPrompt Whether the user must grant exact alarm permission.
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
    /** Notification was posted successfully. */
    data class Posted(val notificationId: Int, val styleName: String) : NotificationPostResult

    /** Notification permission was denied. */
    data object PermissionDenied : NotificationPostResult

    /** Requested notification feature requires a higher Android API level. */
    data class UnsupportedApi(val minApi: Int, val feature: String) : NotificationPostResult

    /** Posting failed with an unexpected error. */
    data class Failed(val reason: String) : NotificationPostResult
}

/**
 * Wrapper for diagnostic queries that may be gated by Android API level.
 */
sealed interface DiagnosticOutcome<out T> {
    /** Diagnostic data was successfully retrieved. */
    data class Available<T>(val data: T) : DiagnosticOutcome<T>

    /** Feature is unavailable below [minApi]. */
    data class UnsupportedApi(val minApi: Int, val feature: String) : DiagnosticOutcome<Nothing>

    /** Query failed with [message]. */
    data class Error(val message: String) : DiagnosticOutcome<Nothing>
}

/**
 * Configuration toggles for `StrictMode.ThreadPolicy.Builder`.
 *
 * @property detectDiskReads Detect disk reads on the calling thread.
 * @property detectDiskWrites Detect disk writes on the calling thread.
 * @property detectNetwork Detect network operations on the calling thread.
 * @property detectCustomSlowCalls Detect `StrictMode.noteSlowCall` invocations.
 * @property detectResourceMismatches Detect resource type/density mismatches.
 * @property detectUnbufferedIo Detect unbuffered I/O streams (API 26+).
 * @property detectExplicitGc Detect explicit `System.gc()` calls (API 34+).
 * @property penaltyLog Log violations to logcat.
 * @property penaltyDropBox Record violations to DropBoxManager.
 * @property penaltyFlashScreen Flash the screen on violation.
 */
data class StrictModeThreadConfig(
    val detectDiskReads: Boolean = true,
    val detectDiskWrites: Boolean = true,
    val detectNetwork: Boolean = true,
    val detectCustomSlowCalls: Boolean = true,
    val detectResourceMismatches: Boolean = false,
    val detectUnbufferedIo: Boolean = false,
    val detectExplicitGc: Boolean = false,
    val penaltyLog: Boolean = true,
    val penaltyDropBox: Boolean = false,
    val penaltyFlashScreen: Boolean = false,
)

/**
 * Configuration toggles for `StrictMode.VmPolicy.Builder`.
 *
 * @property detectActivityLeaks Detect leaked Activity instances.
 * @property detectLeakedClosableObjects Detect unclosed Closeable objects.
 * @property detectLeakedSqlLiteObjects Detect unclosed SQLite objects.
 * @property detectLeakedRegistrationObjects Detect leaked BroadcastReceiver/ServiceConnection registrations.
 * @property detectCleartextNetwork Detect unencrypted network traffic.
 * @property detectFileUriExposure Detect `file://` URI exposure across IPC.
 * @property detectUntaggedSockets Detect untagged sockets.
 * @property detectContentUriWithoutPermission Detect `content://` URIs without grant flags (API 26+).
 * @property detectNonSdkApiUsage Detect reflection/JNI access to non-SDK APIs (API 28+).
 * @property detectCredentialProtectedWhileLocked Detect credential-protected storage access while locked (API 29+).
 * @property detectImplicitDirectBoot Detect implicit direct-boot component access (API 29+).
 * @property detectIncorrectContextUse Detect UI operations on non-visual Contexts (API 31+).
 * @property detectUnsafeIntentLaunch Detect unsafe intent launches (API 31+).
 * @property detectBlockedBackgroundActivityLaunch Detect blocked background activity launches (API 36+).
 * @property penaltyLog Log VM violations to logcat.
 * @property penaltyDropBox Record VM violations to DropBoxManager.
 */
data class StrictModeVmConfig(
    val detectActivityLeaks: Boolean = true,
    val detectLeakedClosableObjects: Boolean = true,
    val detectLeakedSqlLiteObjects: Boolean = true,
    val detectLeakedRegistrationObjects: Boolean = true,
    val detectCleartextNetwork: Boolean = true,
    val detectFileUriExposure: Boolean = true,
    val detectUntaggedSockets: Boolean = false,
    val detectContentUriWithoutPermission: Boolean = true,
    val detectNonSdkApiUsage: Boolean = false,
    val detectCredentialProtectedWhileLocked: Boolean = false,
    val detectImplicitDirectBoot: Boolean = false,
    val detectIncorrectContextUse: Boolean = true,
    val detectUnsafeIntentLaunch: Boolean = true,
    val detectBlockedBackgroundActivityLaunch: Boolean = false,
    val penaltyLog: Boolean = true,
    val penaltyDropBox: Boolean = false,
)

/**
 * Snapshot of `SystemHealthManager` `HealthStats` for the current UID.
 *
 * @property dataType Root `HealthStats.getDataType()` name.
 * @property userCpuTimeMs User CPU time in milliseconds.
 * @property systemCpuTimeMs System CPU time in milliseconds.
 * @property wifiRxBytes Wi-Fi received bytes.
 * @property wifiTxBytes Wi-Fi transmitted bytes.
 * @property mobileRxBytes Mobile received bytes.
 * @property mobileTxBytes Mobile transmitted bytes.
 * @property partialWakelockCount Number of partial wakelock timer entries.
 * @property partialWakelockTimeMs Total partial wakelock time in milliseconds.
 * @property jobTimerCount Number of scheduled job timer entries.
 * @property sensorTimerCount Number of sensor timer entries.
 * @property foregroundActivityCount Foreground activity timer count.
 * @property foregroundActivityTimeMs Foreground activity timer duration in milliseconds.
 * @property packageStatsCount Number of child `PackageHealthStats` entries.
 * @property pidStatsCount Number of child `PidHealthStats` entries.
 * @property processStatsCount Number of child `ProcessHealthStats` entries.
 */
data class SystemHealthSnapshot(
    val dataType: String,
    val userCpuTimeMs: Long,
    val systemCpuTimeMs: Long,
    val wifiRxBytes: Long,
    val wifiTxBytes: Long,
    val mobileRxBytes: Long,
    val mobileTxBytes: Long,
    val partialWakelockCount: Int,
    val partialWakelockTimeMs: Long,
    val jobTimerCount: Int,
    val sensorTimerCount: Int,
    val foregroundActivityCount: Int,
    val foregroundActivityTimeMs: Long,
    val packageStatsCount: Int,
    val pidStatsCount: Int,
    val processStatsCount: Int,
)

/**
 * Record of an API 35+ `PowerMonitor` and its latest energy reading.
 *
 * @property name Monitor name from `PowerMonitor.getName()`.
 * @property typeLabel Monitor type label (`CONSUMER` or `MEASUREMENT`).
 * @property consumedEnergyUws Consumed energy in micro-watt-seconds, or `ENERGY_UNAVAILABLE`.
 * @property timestampMs Timestamp of the reading in milliseconds.
 */
data class PowerMonitorRecord(
    val name: String,
    val typeLabel: String,
    val consumedEnergyUws: Long,
    val timestampMs: Long,
)

/**
 * Snapshot of API 36+ `SystemHealthManager` CPU and GPU headroom capabilities and readings.
 *
 * @property supported Whether CPU/GPU headroom APIs are supported (API 36+).
 * @property cpuHeadroom Latest `getCpuHeadroom()` value, or `null` if unavailable.
 * @property cpuWindowRangeMs Allowed CPU calculation window range string.
 * @property cpuMinIntervalMs Minimum interval between CPU headroom calls in ms.
 * @property maxCpuTidsSize Maximum number of TIDs supported by `CpuHeadroomParams`.
 * @property gpuHeadroom Latest `getGpuHeadroom()` value, or `null` if unavailable.
 * @property gpuWindowRangeMs Allowed GPU calculation window range string.
 * @property gpuMinIntervalMs Minimum interval between GPU headroom calls in ms.
 * @property error Optional error message if headroom query failed.
 */
data class HeadroomSnapshot(
    val supported: Boolean,
    val cpuHeadroom: Float?,
    val cpuWindowRangeMs: String,
    val cpuMinIntervalMs: Long,
    val maxCpuTidsSize: Int,
    val gpuHeadroom: Float?,
    val gpuWindowRangeMs: String,
    val gpuMinIntervalMs: Long,
    val error: String? = null,
)

/**
 * Live status of [AppNotificationListenerService].
 *
 * @property accessGranted Whether `NotificationManager.isNotificationListenerAccessGranted` is true.
 * @property isConnected Whether `onListenerConnected()` has fired and service is bound.
 * @property interruptionFilterLabel Current interruption filter label.
 * @property listenerHints Bitmask of current listener hints.
 * @property lastEvent Summary of the most recent listener callback.
 */
data class NotificationListenerSnapshot(
    val accessGranted: Boolean,
    val isConnected: Boolean,
    val interruptionFilterLabel: String,
    val listenerHints: Int,
    val lastEvent: String,
)

/**
 * Summary of an active `StatusBarNotification` and its `NotificationListenerService.Ranking`.
 *
 * @property key Unique notification key.
 * @property packageName Posting package name.
 * @property id Notification ID.
 * @property tag Optional notification tag.
 * @property postTimeMs Post timestamp in milliseconds.
 * @property groupKey Group key.
 * @property isOngoing Whether the notification is ongoing.
 * @property isClearable Whether the notification is clearable.
 * @property rank Position in the `RankingMap`.
 * @property importance Numeric importance level.
 * @property importanceExplanation Explanation string for the importance.
 * @property canBubble Whether the notification can bubble.
 * @property isConversation Whether the notification is a conversation.
 * @property userSentimentLabel User sentiment label.
 * @property smartActionsCount Number of smart actions in ranking.
 * @property smartRepliesCount Number of smart replies in ranking.
 */
data class ActiveNotificationRecord(
    val key: String,
    val packageName: String,
    val id: Int,
    val tag: String?,
    val postTimeMs: Long,
    val groupKey: String,
    val isOngoing: Boolean,
    val isClearable: Boolean,
    val rank: Int,
    val importance: Int,
    val importanceExplanation: String,
    val canBubble: Boolean,
    val isConversation: Boolean,
    val userSentimentLabel: String,
    val smartActionsCount: Int,
    val smartRepliesCount: Int,
)

/**
 * Snapshot of `SdkSandboxManager` state and synced preferences (API 33+/34+).
 *
 * @property supported Whether `SdkSandboxManager` is available on this API level.
 * @property sandboxStateLabel Human-readable `getSdkSandboxState()` label.
 * @property loadedSdksCount Number of currently loaded `SandboxedSdk` instances.
 * @property appOwnedInterfacesCount Number of registered `AppOwnedSdkSandboxInterface` instances.
 * @property syncedPrefsKeys Set of SharedPreferences keys synced to the sandbox.
 * @property deathCallbackRegistered Whether a `SdkSandboxProcessDeathCallback` is currently registered.
 * @property error Optional error message if sandbox query failed.
 */
data class SdkSandboxSnapshot(
    val supported: Boolean,
    val sandboxStateLabel: String,
    val loadedSdksCount: Int,
    val appOwnedInterfacesCount: Int,
    val syncedPrefsKeys: Set<String>,
    val deathCallbackRegistered: Boolean,
    val error: String? = null,
)

/**
 * Result of probing `SettingsPreferenceServiceClient` (API 36+).
 *
 * @property supported Whether `SettingsPreferenceServiceClient` is supported (API 36+).
 * @property targetPackage Target package queried.
 * @property metadataResultLabel Result code label from `getAllPreferenceMetadata`.
 * @property metadataCount Number of `SettingsPreferenceMetadata` entries returned.
 * @property samplePrefTitle Title of the queried preference, if available.
 * @property valueResultLabel Result code label from `getPreferenceValue`.
 * @property valueSummary Formatted value returned by `getPreferenceValue`.
 * @property error Optional error or diagnostic message.
 */
data class SettingsPreferenceSnapshot(
    val supported: Boolean,
    val targetPackage: String,
    val metadataResultLabel: String,
    val metadataCount: Int,
    val samplePrefTitle: String?,
    val valueResultLabel: String,
    val valueSummary: String?,
    val error: String? = null,
)

/**
 * Snapshot of `android.adservices.*` Privacy Sandbox availability and query results (API 34+/35+).
 *
 * @property supported Whether the device meets the minimum API level for AdServices platform APIs.
 * @property adServicesEnabled Result of `AdServicesState.isAdServicesStateEnabled()`.
 * @property adServicesExtensionVersion `SdkExtensions.getExtensionVersion(SdkExtensions.AD_SERVICES)` value.
 * @property topicsStatus Human-readable result or error from `TopicsManager.getTopics`.
 * @property topicsCount Number of unencrypted `Topic` items returned.
 * @property encryptedTopicsCount Number of `EncryptedTopic` items returned.
 * @property adIdValue Advertising ID string or status from `AdIdManager.getAdId`.
 * @property limitAdTracking Whether `AdId.isLimitAdTrackingEnabled()` is true.
 * @property appSetIdValue App Set ID string or status from `AppSetIdManager.getAppSetId`.
 * @property appSetScope Scope label (`SCOPE_APP`, `SCOPE_DEVELOPER`, or status) from `AppSetId.getScope()`.
 * @property measurementApiStatus Status label from `MeasurementManager.getMeasurementApiStatus`.
 * @property adSelectionAvailable Whether `AdSelectionManager.get(context)` succeeded.
 * @property customAudienceAvailable Whether `CustomAudienceManager.get(context)` succeeded.
 * @property protectedSignalsAvailable Whether `ProtectedSignalsManager.get(context)` succeeded (API 35+).
 * @property onDevicePersonalizationAvailable Whether `OnDevicePersonalizationManager` service is available (API 35+).
 * @property lastError Optional error message from the most recent probe.
 */
data class PrivacySandboxSnapshot(
    val supported: Boolean = false,
    val adServicesEnabled: Boolean = false,
    val adServicesExtensionVersion: Int = 0,
    val topicsStatus: String = "Not queried",
    val topicsCount: Int = 0,
    val encryptedTopicsCount: Int = 0,
    val adIdValue: String = "Not queried",
    val limitAdTracking: Boolean = false,
    val appSetIdValue: String = "Not queried",
    val appSetScope: String = "N/A",
    val measurementApiStatus: String = "Not queried",
    val adSelectionAvailable: Boolean = false,
    val customAudienceAvailable: Boolean = false,
    val protectedSignalsAvailable: Boolean = false,
    val onDevicePersonalizationAvailable: Boolean = false,
    val lastError: String? = null,
)

/**
 * Result of probing or invoking `android.os.BugreportManager` (API 29+/31+).
 *
 * @property supported Whether `BugreportManager` is supported on this API level (API 29+).
 * @property serviceAvailable Whether `Context.BUGREPORT_SERVICE` / `BugreportManager` was obtained.
 * @property statusLabel Human-readable status or callback summary.
 * @property lastError Optional error or permission note (e.g., `DUMP` permission required).
 */
data class BugreportProbeResult(
    val supported: Boolean,
    val serviceAvailable: Boolean,
    val statusLabel: String,
    val lastError: String? = null,
)

/**
 * Result of probing `android.app.sdksandbox.sdkprovider.SdkSandboxController` (API 34+).
 *
 * @property supported Whether `SdkSandboxController` is supported on this API level (API 34+).
 * @property controllerAvailable Whether `SdkSandboxController` was obtained (only non-null inside a sandbox).
 * @property clientPackageName Client package name reported by `SdkSandboxController.getClientPackageName()`.
 * @property sandboxedSdksCount Number of sandboxed SDKs visible to the controller.
 * @property appOwnedInterfacesCount Number of app-owned interfaces visible to the controller.
 * @property activityHandlerRegistered Whether a `SdkSandboxActivityHandler` was registered during probe.
 * @property importanceListenerRegistered Whether a `SdkSandboxClientImportanceListener` was registered during probe.
 * @property statusLabel Summary of the controller probe result.
 */
data class SdkSandboxControllerProbeResult(
    val supported: Boolean,
    val controllerAvailable: Boolean,
    val clientPackageName: String,
    val sandboxedSdksCount: Int,
    val appOwnedInterfacesCount: Int,
    val activityHandlerRegistered: Boolean,
    val importanceListenerRegistered: Boolean,
    val statusLabel: String,
)
