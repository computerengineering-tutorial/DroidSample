# Phase 2 Master Execution Plan — System Services, Diagnostics, Storage, Surfaces & Enterprise (5 Subagents)

> **Target:** `minSdk = 24`, `compileSdk = 36` (`/home/jenil-sheth/Android/Sdk/platforms/android-36/android.jar`)
> **Protocol:** Every subagent works strictly within its disjoint domain & UI directories (never edit `ui/common/`, `theme/`, `AndroidManifest.xml`, `Navigation.kt`, `FeatureCatalog.kt`, or `Analyzer/`), uses only public `android-36/android.jar` APIs guarded by `@RequiresApi` + `Build.VERSION.SDK_INT >= ...`, builds all UI with `ui/common` components per [COMMON_UI_GUIDE.md](COMMON_UI_GUIDE.md), closes all `OBJECT_GAPS` unused attributes, writes full KDocs on all public symbols, wires 100% of new helpers/methods into Compose UI, and runs Analyzer self-audits (no Gradle builds inside subagents).
> **Already Completed Baseline:** `UI_GAPS` (100.0%, 0 unwired) and `docs --missing` (0 missing) are already complete across all Phase 2 domains.

---

## Subagent 2.1 — `system` Architect (`system` Domain)

### 1. Strict Boundary & Forbidden Files
- **Allowed Read/Write:**
  - `app-core/src/main/kotlin/com/example/droidsample/system/**`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/system/**`
- **Forbidden (Never Edit):** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, or any other domain/UI folder.

### 2. Existing Files, UI Gaps, KDocs & Parse Errors
- **Domain Files (`system/`):** `AlarmManagerHelper.kt`, `AppForegroundService.kt`, `NotificationHelper.kt`, `PowerBatteryManager.kt`, `SystemBroadcastReceiver.kt`, `WorkSchedulerHelper.kt`
- **UI Files (`ui/system/`):** `BackgroundSchedulerView.kt`, `BatteryHealthView.kt`, `ForegroundServiceView.kt`, `NotificationLabView.kt`, `SystemEventLogView.kt`, `SystemScreen.kt` (tabs: `Notifications`, `Event Log`, `Battery & Power`, `Foreground`, `Scheduler`)
- **Current `ui-gaps --domain system`:** `40/40 (100.0%, 0 unwired)` — **must remain 100.0%**.
- **Current `docs --missing --domain system`:** `0 missing` — **must remain 0 missing**.
- **`OBJECT_GAPS` to Close (4 classes, 12 unused attributes):**
  - `AppForegroundService.ForegroundServiceStatus` (5): `isRunning`, `serviceTypeMask`, `typeDescription`, `startedAt`, `elapsedSeconds`
  - `WorkSchedulerConstraints` (5): `networkType`, `requiresCharging`, `requiresDeviceIdle`, `requiresBatteryNotLow`, `requiresStorageNotLow`
  - `SystemBroadcastEvent` (1): `timestamp`
  - `BatterySnapshot` (1): `capacityPercent`

### 3. Class-by-Class `API_GAPS` Breakdown (Actionable Non-Deprecated Classes)
- **`android.app.NotificationManager` (36m / 34o remaining):**
  - Channels & Groups: `createNotificationChannelGroup`, `createNotificationChannelGroups`, `getNotificationChannelGroup(id)`, `getNotificationChannelGroups()`, `deleteNotificationChannelGroup(id)`, `getNotificationChannel(id, conversationId)`, `deleteNotificationChannel(id)`.
  - DND & Zen Rules: `isNotificationPolicyAccessGranted()`, `getCurrentInterruptionFilter()`, `setInterruptionFilter(int)`, `getNotificationPolicy()`, `getConsolidatedNotificationPolicy()`, `setNotificationPolicy(Policy)`, `addAutomaticZenRule(AutomaticZenRule)`, `updateAutomaticZenRule(id, rule)`, `removeAutomaticZenRule(id)`, `getAutomaticZenRule(id)`, `getAutomaticZenRuleState(id)`, `getAutomaticZenRules()`, `areAutomaticZenRulesUserManaged()`, `setAutomaticZenRuleState(id, Condition)`.
  - Bubbles, Promoted & Permissions: `areBubblesAllowed()` (API 29-30) / `areBubblesEnabled()` (API 31+), `getBubblePreference()` (`BUBBLE_PREFERENCE_ALL`, `BUBBLE_PREFERENCE_SELECTED`, `BUBBLE_PREFERENCE_NONE`), `canPostPromotedNotifications()` (API 36), `canUseFullScreenIntent()` (API 34+), `areNotificationsPaused()`, `shouldHideSilentStatusBarIcons()`, `getNotificationDelegate()`, `setNotificationDelegate(pkg)`, `cancelAsPackage(pkg, tag, id)`, `cancel(tag, id)`.
- **`android.app.NotificationChannel` (28m / 8o remaining):**
  - Conversation & Bubbles: `setConversationId(parentChannelId, conversationId)`, `getParentChannelId()`, `getConversationId()`, `isConversation()`, `isImportantConversation()`, `isDemoted()`, `setAllowBubbles(boolean)`, `canBubble()`.
  - Policy & Effects: `setBypassDnd(boolean)`, `canBypassDnd()`, `setShowBadge(boolean)`, `canShowBadge()`, `setBlockable(boolean)`, `isBlockable()`, `enableLights(boolean)`, `setLightColor(int)`, `shouldShowLights()`, `enableVibration(boolean)`, `setVibrationPattern(long[])`, `setVibrationEffect(VibrationEffect)` (API 35+), `getVibrationEffect()`, `shouldVibrate()`, `setSound(Uri, AudioAttributes)`, `getAudioAttributes()`, `setLockscreenVisibility(int)`, `hasUserSetImportance()`, `hasUserSetSound()`, `setGroup(groupId)`, `getGroup()`.
  - Constants: `DEFAULT_CHANNEL_ID`, `EDIT_CONVERSATION`, `EDIT_IMPORTANCE`, `EDIT_LAUNCHER`, `EDIT_LOCKED_DEVICE`, `EDIT_SOUND`, `EDIT_VIBRATION`, `EDIT_ZEN`.
- **`android.app.NotificationChannelGroup` (6m remaining):**
  - `NotificationChannelGroup(id, name)`, `getId()`, `getName()`, `setDescription(String)`, `getDescription()`, `getChannels()`, `isBlocked()`.
- **`android.app.Notification$Builder` (49m remaining):**
  - Rich Builders: `addPerson(Person)`, `setShortcutId(String)`, `setLocusId(LocusId)`, `setBubbleMetadata(BubbleMetadata)`, `setForegroundServiceBehavior(int)`, `setAllowSystemGeneratedContextualActions(boolean)`, `setBadgeIconType(int)`, `setCategory(String)`, `setColorized(boolean)`, `setGroup(String)`, `setGroupSummary(boolean)`, `setGroupAlertBehavior(int)`, `setSortKey(String)`, `setSubText(CharSequence)`, `setSettingsText(CharSequence)`, `setShortCriticalText(String)` (API 36), `setTimeoutAfter(long)`, `setUsesChronometer(boolean)`, `setChronometerCountDown(boolean)`, `setProgress(max, progress, indeterminate)`, `setPublicVersion(Notification)`, `setRemoteInputHistory(CharSequence[])`, `setFullScreenIntent(PendingIntent, highPriority)`, `setDeleteIntent(PendingIntent)`, `setVisibility(int)`, `setOnlyAlertOnce(boolean)`, `setLocalOnly(boolean)`, `addExtras(Bundle)`, `getStyle()`, `createContentView()`, `createBigContentView()`, `createHeadsUpContentView()`.
- **`android.app.AlarmManager` (9m / 9o remaining):**
  - `canScheduleExactAlarms()` (API 31+), `getNextAlarmClock()`, `setAlarmClock(AlarmClockInfo, PendingIntent)`, `setWindow(type, windowStartMillis, windowLengthMillis, tag, executor, OnAlarmListener)` (API 31+), `setAndAllowWhileIdle(...)`, `setExactAndAllowWhileIdle(...)`, `cancel(OnAlarmListener)`, `cancelAll()`.
  - Constants: `ACTION_NEXT_ALARM_CLOCK_CHANGED`, `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`.
- **`android.os.PowerManager` (22m / 29o remaining) & `android.os.BatteryManager` (2m / 19o remaining) & `android.os.SystemClock` (7m remaining):**
  - `PowerManager`: `getCurrentThermalStatus()` (API 29+), `addThermalStatusListener(Executor, OnThermalStatusChangedListener)`, `removeThermalStatusListener(...)`, `getThermalHeadroom(int)` (API 30+), `getThermalHeadroomThresholds()` (API 35+), `addThermalHeadroomListener(...)` (API 36), `getBatteryDischargePrediction()` (API 31+), `isBatteryDischargePredictionPersonalized()` (API 31+), `isLowPowerStandbyEnabled()` (API 33+), `isExemptFromLowPowerStandby()` (API 33+), `isAllowedInLowPowerStandby(int/String)` (API 34+), `getLocationPowerSaveMode()` (API 28+), `isSustainedPerformanceModeSupported()`.
  - `BatteryManager`: `computeChargeTimeRemaining()` (API 28+), `getIntProperty(...)`, `getLongProperty(...)`, `getStringProperty(...)` (API 34+), `EXTRA_CYCLE_COUNT` (API 34+), `EXTRA_CHARGING_STATUS` (API 34+), `EXTRA_CAPACITY_LEVEL` (API 36).
  - `SystemClock`: `uptimeMillis()`, `uptimeNanos()`, `elapsedRealtime()`, `elapsedRealtimeNanos()`, `currentThreadTimeMillis()`, `currentGnssTimeClock()` (API 29+), `currentNetworkTimeClock()` (API 33+).
- **`android.content.pm.ServiceInfo` (2m / 17o remaining):**
  - `getForegroundServiceType()` (API 29+), foreground service type constants (`FOREGROUND_SERVICE_TYPE_*`).

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.app.job.*` (API 21+ base, API 26–35 extensions):**
   - `JobScheduler` (`Context.JOB_SCHEDULER_SERVICE`):
     - `schedule(JobInfo): Int`, `enqueue(JobInfo, JobWorkItem): Int` (API 26+), `cancel(jobId)`, `cancelAll()`, `getAllPendingJobs(): List<JobInfo>`, `getPendingJob(jobId): JobInfo?`.
     - API 34+: `forNamespace(String): JobScheduler`, `getNamespace(): String?`, `getPendingJobsInAllNamespaces(): Map<String, List<JobInfo>>`, `cancelInAllNamespaces()`, `canRunUserInitiatedJobs(): Boolean`, `getPendingJobReason(jobId): Int`.
     - API 35+: `getPendingJobReasons(jobId): IntArray`, `getPendingJobReasonsHistory(jobId): List<PendingJobReasonsInfo>` (`getPendingJobReasons()`, `getTimestampMillis()`).
     - Constants: `RESULT_SUCCESS`, `RESULT_FAILURE`, `PENDING_JOB_REASON_*`.
   - `JobInfo` & `JobInfo.Builder(jobId, ComponentName)`:
     - `setRequiredNetworkType(int)` (`NETWORK_TYPE_NONE`, `ANY`, `UNMETERED`, `NOT_ROAMING`, `CELLULAR`, `METERED`), `setRequiredNetwork(NetworkRequest)` (API 28+), `setRequiresCharging(Boolean)`, `setRequiresDeviceIdle(Boolean)`, `setRequiresBatteryNotLow(Boolean)` (API 26+), `setRequiresStorageNotLow(Boolean)` (API 26+), `setMinimumLatency(Long)`, `setOverrideDeadline(Long)`, `setPeriodic(Long)` / `setPeriodic(intervalMillis, flexMillis)`, `setPersisted(Boolean)`, `setBackoffCriteria(initialBackoffMillis, backoffPolicy)`, `setExtras(PersistableBundle)`, `setTransientExtras(Bundle)` (API 26+), `setEstimatedNetworkBytes(downloadBytes, uploadBytes)` (API 28+), `setMinimumNetworkChunkBytes(Long)` (API 33+), `setExpedited(Boolean)` (API 31+), `setUserInitiated(Boolean)` (API 34+), `setPriority(int)` (API 33+, `PRIORITY_MIN`..`MAX`), `setPrefetch(Boolean)` (API 28+), `addDebugTag(String)` (API 34+), `setTraceTag(String)` (API 35+), `build()`.
   - `JobService` (`AppJobService : JobService()`):
     - `onStartJob(JobParameters): Boolean`, `onStopJob(JobParameters): Boolean`, `jobFinished(JobParameters, wantsReschedule: Boolean)`, `onNetworkChanged(JobParameters)` (API 31+), `setNotification(params, notificationId, notification, jobEndNotificationPolicy)` (API 34+, `JOB_END_NOTIFICATION_POLICY_DETACH` / `REMOVE`), `updateEstimatedNetworkBytes(...)` (API 34+), `updateTransferredNetworkBytes(...)` (API 34+).
   - `JobParameters` & `JobWorkItem`:
     - `getJobId()`, `getExtras()`, `getTransientExtras()`, `getNetwork()`, `getStopReason()` (API 31+, `STOP_REASON_*`), `isExpeditedJob()` (API 31+), `isUserInitiatedJob()` (API 34+), `isOverrideDeadlineExpired()`, `dequeueWork()`, `completeWork(JobWorkItem)`.
2. **`android.app.people.*` (API 31+ / `@RequiresApi(Build.VERSION_CODES.S)`):**
   - `PeopleManager` (`Context.PEOPLE_SERVICE`):
     - `addOrUpdateStatus(conversationId: String, status: ConversationStatus)`
     - `getStatuses(conversationId: String): List<ConversationStatus>`
     - `clearStatus(conversationId: String, statusId: String)`
     - `clearStatuses(conversationId: String)`
   - `ConversationStatus.Builder(id: String, activity: Int)`:
     - Activities: `ACTIVITY_ANNIVERSARY`, `ACTIVITY_AUDIO`, `ACTIVITY_BIRTHDAY`, `ACTIVITY_GAME`, `ACTIVITY_LOCATION`, `ACTIVITY_NEW_STORY`, `ACTIVITY_OTHER`, `ACTIVITY_UPCOMING_BIRTHDAY`, `ACTIVITY_VIDEO`.
     - Availability: `setAvailability(int)` (`AVAILABILITY_AVAILABLE`, `BUSY`, `OFFLINE`, `UNKNOWN`), `setDescription(CharSequence)`, `setIcon(Icon)`, `setStartTimeMillis(Long)`, `setEndTimeMillis(Long)`, `build()`.
3. **`android.app.blob.*` (API 30+ / `@RequiresApi(Build.VERSION_CODES.R)`):**
   - `BlobStoreManager` (`Context.BLOB_STORE_SERVICE`):
     - `createSession(BlobHandle): Long`, `openSession(sessionId: Long): BlobStoreManager.Session`, `abandonSession(sessionId: Long)`, `openBlob(BlobHandle): ParcelFileDescriptor`, `acquireLease(BlobHandle, descriptionResOrCharSeq, expiryTimeMillis)`, `releaseLease(BlobHandle)`, `getLeasedBlobs(): List<BlobHandle>`, `getRemainingLeaseQuotaBytes(): Long`.
   - `BlobStoreManager.Session`: `openWrite(offsetBytes, lengthBytes)`, `openRead()`, `getSize()`, `allowPackageAccess(pkg, cert)`, `allowSameSignatureAccess()`, `allowPublicAccess()`, `commit(Executor, Consumer<Int>)`, `abandon()`, `close()`.
   - `BlobHandle`: `BlobHandle.createWithSha256(digest, label, expiryTimeMillis, tag)`, `getSha256Digest()`, `getLabel()`, `getExpiryTimeMillis()`, `getTag()`.

### 5. Exact Kotlin + Compose UI Plan
- **New Domain Files (`app-core/src/main/kotlin/com/example/droidsample/system/`):**
  1. `JobSchedulerLab.kt`: `AppJobService : JobService()` + `JobSchedulerLab` object/helper exposing `scheduleSampleJob(...)`, `enqueueWorkItemJob(...)`, `listPendingJobs()`, `inspectJobReasons(jobId)`, `cancelJob(jobId)`, `cancelAllJobs()`, `canRunUserInitiatedJobs()`, and `jobEventFlow`.
  2. `PeopleAndBlobLab.kt`: `PeopleManager` conversation status CRUD (`addOrUpdateConversationStatus`, `getConversationStatuses`, `clearConversationStatus`, `clearAllConversationStatuses`) + `BlobStoreManager` SHA-256 session write/commit/lease/read/release round-trip (`writeAndLeaseBlob`, `readLeasedBlob`, `getLeasedBlobsInfo`, `releaseBlobLease`, `getRemainingLeaseQuotaBytes`).
- **Updated Domain Files (`system/`):**
  - `NotificationHelper.kt`: Add `NotificationChannelGroup` creation/listing, DND `NotificationManager` policy & `AutomaticZenRule` inspector, bubble preference & `canPostPromotedNotifications()` probe, `Person.Builder` + `LocusId` + `setShortCriticalText` + `InboxStyle` / `BigPictureStyle` / `CallStyle` builders.
  - `PowerBatteryManager.kt`: Add thermal headroom (`getThermalHeadroom`, `getThermalHeadroomThresholds`, `addThermalHeadroomListener`), `getBatteryDischargePrediction()`, `isLowPowerStandbyEnabled()`, `BatteryManager` `EXTRA_CYCLE_COUNT` / `computeChargeTimeRemaining()` / `getStringProperty`, and `SystemClock` GNSS/network clocks.
  - `AlarmManagerHelper.kt`: Add `getNextAlarmClock()`, `setAlarmClock(...)`, `setWindow(...)` with `OnAlarmListener`, `cancelAll()`.
- **UI Changes (`ui/system/` — using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Surface all `OBJECT_GAPS` attributes (`ForegroundServiceStatus` fields in `ForegroundServiceView.kt`, `WorkSchedulerConstraints` fields in `BackgroundSchedulerView.kt`, `SystemBroadcastEvent.timestamp` in `SystemEventLogView.kt`, `BatterySnapshot.capacityPercent` in `BatteryHealthView.kt`) using `LabKeyValueRow` / `LabBooleanRow`.
  - Create `JobSchedulerAndPeopleTab.kt` (using `LabTabPage`, `LabSectionCard`, `LabSwitchRow`, `LabActionRow`, `LabLogConsole`): add a 6th `LabTab` `"JobScheduler & Blob"` in `SystemScreen.kt` (`DroidLabScaffold` automatically switches to `PrimaryScrollableTabRow` for `4+` tabs) hosting `JobSchedulerView` + `BlobStore` card.
  - Wire `PeopleManager` conversation status controls into `NotificationLabView.kt` alongside the new `NotificationChannelGroup`, DND/Zen rule, Bubble preference, and `Notification$Builder` style controls.
  - Wire new `PowerManager` thermal headroom / discharge prediction / `SystemClock` telemetry into `BatteryHealthView.kt` and new `AlarmManager` methods into `BackgroundSchedulerView.kt`.

### 6. Manifest / Permission Notes & Self-Audit
- **Report to Coordinator (for `AndroidManifest.xml`):**
  ```xml
  <service
      android:name="com.example.droidsample.system.AppJobService"
      android:exported="false"
      android:permission="android.permission.BIND_JOB_SERVICE" />
  ```
  (Note: `RUN_USER_INITIATED_JOBS` permission if testing `setUserInitiated(true)` on API 34+.)
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain system
  python3 Analyzer/ast_helper.py docs --missing --domain system
  python3 Analyzer/ast_helper.py object-gaps --domain system
  python3 Analyzer/ast_helper.py api-gaps --domain system --no-write --top 30
  ```

---

## Subagent 2.2 — `systempro` Architect (`systempro` Domain)

### 1. Strict Boundary & Forbidden Files
- **Allowed Read/Write:**
  - `app-core/src/main/kotlin/com/example/droidsample/systempro/**`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/systempro/**`
- **Forbidden (Never Edit):** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, or any other domain/UI folder.

### 2. Existing Files, UI Gaps, KDocs & Parse Errors
- **Domain Files (`systempro/`):** `ExactAlarmScheduler.kt`, `PowerAndThermalLab.kt`, `ProcessAndExitDiagnostics.kt`, `RichNotificationEngine.kt`, `SystemExtendedDiagnostics.kt`, `SystemProModels.kt`
- **UI Files (`ui/systempro/`):** `SystemProAlarmsTab.kt`, `SystemProComponents.kt`, `SystemProExtendedTab.kt`, `SystemProNotificationsTab.kt`, `SystemProPowerTab.kt`, `SystemProProcessTab.kt`, `SystemProScreen.kt` (tabs: `Process & ExitReasons`, `Power & Thermal Lab`, `Rich Notifications`, `Exact Alarms`, `Security & Profiling`)
- **Current `ui-gaps --domain systempro`:** `38/38 (100.0%, 0 unwired)` — **must remain 100.0%**.
- **Current `docs --missing --domain systempro`:** `0 missing` — **must remain 0 missing**.
- **`OBJECT_GAPS` to Close (6 classes, 9 unused attributes):**
  - `PowerThermalSnapshot` (3): `thermalStatus`, `thermalStatusName`, `thermalHeadroomSec`
  - `ProfilingResultRecord` (2): `profilingType`, `timestampMs`
  - `AppStandbyBucketInfo` (1): `supported`
  - `NotificationPolicySnapshot` (1): `interruptionFilter`
  - `PowerDiagnosticsSnapshot` (1): `thermalStatus`
  - `ProcessExitRecord` (1): `subReason`

### 3. Class-by-Class `API_GAPS` Breakdown (Actionable Non-Deprecated Classes)
- **`android.app.ActivityManager` (37m / 9o remaining):**
  - `getMemoryInfo(ActivityManager.MemoryInfo)`, `getMyMemoryState(RunningAppProcessInfo)`, `getMemoryClass()`, `getLargeMemoryClass()`, `isLowRamDevice()`, `isBackgroundRestricted()` (API 28+), `getLockTaskModeState()` (`LOCK_TASK_MODE_NONE`, `LOCK_TASK_MODE_LOCKED`, `LOCK_TASK_MODE_PINNED`), `isInLockTaskMode()`, `getAppTasks()`, `getAppTaskThumbnailSize()`, `getDeviceConfigurationInfo()`, `getHistoricalProcessExitReasons(pkg, pid, maxNum)` (API 30+), `getHistoricalProcessStartReasons(maxNum)` (API 35+), `addApplicationStartInfoCompletionListener(Executor, Consumer<ApplicationStartInfo>)` (API 35+), `removeApplicationStartInfoCompletionListener(...)`, `setProcessStateSummary(byte[])` (API 30+), `isLowMemoryKillReportSupported()` (API 30+), `isRunningInUserTestHarness()` (API 29+), `isUserAMonkey()`, `getRunningAppProcesses()`, `getProcessesInErrorState()`, `setWatchHeapLimit(long)` / `clearWatchHeapLimit()`.
- **`android.app.ApplicationExitInfo` (6m / 3o remaining):**
  - `getDefiningUid()`, `getPackageUid()`, `getRealUid()`, `getProcessStateSummary()`, `getTraceInputStream()`, `getUserHandle()`, `getDescription()`, `getImportance()`, `getPid()`, `getProcessName()`, `getPss()`, `getRss()`, `getReason()`, `getStatus()`, `getTimestamp()`.
  - Constants: `REASON_FREEZER` (API 33+), `REASON_PACKAGE_STATE_CHANGE`, `REASON_PACKAGE_UPDATED`.
- **`android.app.usage.UsageStatsManager` (7m / 7o remaining):**
  - `getAppStandbyBucket()` (API 28+, `STANDBY_BUCKET_ACTIVE`, `WORKING_SET`, `FREQUENT`, `RARE`, `RESTRICTED`), `isAppInactive(pkg)`, `queryUsageStats(intervalType, beginTime, endTime)`, `queryAndAggregateUsageStats(beginTime, endTime)`, `queryConfigurations(intervalType, beginTime, endTime)`, `queryEventStats(intervalType, beginTime, endTime)` (API 28+), `queryEvents(beginTime, endTime)`, `queryEventsForSelf(beginTime, endTime)` (API 28+), `queryEvents(UsageEventsQuery)` (API 35+).
- **`android.os.ProfilingManager` (4m remaining, API 35+) & `ProfilingResult` (1m / 2o):**
  - `requestProfiling(...)`, `registerForAllProfilingResults(...)`, `unregisterForAllProfilingResults(...)`, `addProfilingTriggers(List<ProfilingTrigger>)` (API 36), `removeProfilingTriggersByType(IntArray)` (API 36), `clearProfilingTriggers()` (API 36).
  - `ProfilingResult`: `getTriggerType()` (API 36), `ERROR_FAILED_INVALID_REQUEST`, `ERROR_UNKNOWN`.
- **`android.app.Person$Builder` (4m remaining, API 28+):**
  - `setName(CharSequence)`, `setIcon(Icon)`, `setUri(String)`, `setKey(String)`, `setBot(Boolean)`, `setImportant(Boolean)`, `build()`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.os.StrictMode` & `android.os.strictmode.*` (23 classes, API 28+ listeners/violations):**
   - `StrictMode`: `getThreadPolicy()`, `setThreadPolicy(ThreadPolicy)`, `getVmPolicy()`, `setVmPolicy(VmPolicy)`, `allowThreadDiskReads()`, `allowThreadDiskWrites()`, `noteSlowCall(String)`, `enableDefaults()`.
   - `StrictMode.ThreadPolicy.Builder`: `detectAll()`, `detectCustomSlowCalls()`, `detectDiskReads()`, `detectDiskWrites()`, `detectExplicitGc()` (API 34+), `detectNetwork()`, `detectResourceMismatches()`, `detectUnbufferedIo()` (API 26+), `penaltyLog()`, `penaltyDropBox()`, `penaltyDialog()`, `penaltyFlashScreen()`, `penaltyListener(Executor, OnThreadViolationListener)` (API 28+), `permitAll()`, `build()`.
   - `StrictMode.VmPolicy.Builder`: `detectAll()`, `detectActivityLeaks()`, `detectBlockedBackgroundActivityLaunch()` (API 36), `detectCleartextNetwork()`, `detectContentUriWithoutPermission()` (API 26+), `detectCredentialProtectedWhileLocked()` (API 29+), `detectFileUriExposure()`, `detectImplicitDirectBoot()` (API 29+), `detectIncorrectContextUse()` (API 31+), `detectLeakedClosableObjects()`, `detectLeakedRegistrationObjects()`, `detectLeakedSqlLiteObjects()`, `detectNonSdkApiUsage()` (API 28+), `detectUnsafeIntentLaunch()` (API 31+), `detectUntaggedSockets()`, `setClassInstanceLimit(Class, int)`, `penaltyLog()`, `penaltyDropBox()`, `penaltyListener(Executor, OnVmViolationListener)` (API 28+), `build()`.
   - `android.os.strictmode.Violation` subclasses (23 total): classify violations in `OnThreadViolationListener` / `OnVmViolationListener` using `when (violation)` across `CustomViolation`, `DiskReadViolation`, `DiskWriteViolation`, `ExplicitGcViolation`, `NetworkViolation`, `ResourceMismatchViolation`, `UnbufferedIoViolation`, `CleartextNetworkViolation`, `ContentUriWithoutPermissionViolation`, `CredentialProtectedWhileLockedViolation`, `FileUriExposedViolation`, `ImplicitDirectBootViolation`, `IncorrectContextUseViolation`, `InstanceCountViolation`, `IntentReceiverLeakedViolation`, `LeakedClosableViolation`, `NonSdkApiUsedViolation`, `ServiceConnectionLeakedViolation`, `SqliteObjectLeakedViolation`, `UnsafeIntentLaunchViolation`, `UntaggedSocketViolation`, `WebViewMethodCalledOnWrongThreadViolation`. (Trigger safe non-fatal violations like `StrictMode.noteSlowCall("...")` or temporary disk read on main thread only when penalty is `penaltyListener` + `penaltyLog`, never `penaltyDeath`!).
2. **`android.os.health.*` (8 classes, API 24+ / API 35–36 extensions):**
   - `SystemHealthManager` (`Context.SYSTEM_HEALTH_SERVICE`):
     - `takeMyUidSnapshot(): HealthStats`, `takeUidSnapshot(uid): HealthStats`, `takeUidSnapshots(uids): Array<HealthStats>`.
     - API 35+: `getSupportedPowerMonitors(Executor, Consumer<List<PowerMonitor>>)`, `getPowerMonitorReadings(List<PowerMonitor>, Executor, OutcomeReceiver<PowerMonitorReadings, RuntimeException>)`.
     - API 36: `getCpuHeadroom(CpuHeadroomParams)`, `getCpuHeadroomCalculationWindowRange()`, `getCpuHeadroomMinIntervalMillis()`, `getMaxCpuHeadroomTidsSize()`, `getGpuHeadroom(GpuHeadroomParams)`, `getGpuHeadroomCalculationWindowRange()`, `getGpuHeadroomMinIntervalMillis()`.
   - `HealthStats`: `getDataType()`, `hasMeasurement(key)` / `getMeasurement(key)`, `hasTimer(key)` / `getTimer(key)` (`TimerStat.getCount()`, `TimerStat.getTime()`), `hasMeasurements(key)` / `getMeasurements(key)`, `hasTimers(key)` / `getTimers(key)`, `hasStats(key)` / `getStats(key)`.
   - Key constants: `UidHealthStats` (`MEASUREMENT_USER_CPU_TIME_MS`, `MEASUREMENT_SYSTEM_CPU_TIME_MS`, `MEASUREMENT_WIFI_RX_BYTES`, `MEASUREMENT_WIFI_TX_BYTES`, `MEASUREMENT_MOBILE_RX_BYTES`, `MEASUREMENT_MOBILE_TX_BYTES`, `TIMERS_WAKELOCKS_PARTIAL`, `TIMERS_JOBS`, `TIMERS_SENSORS`, `TIMER_FOREGROUND_ACTIVITY`, `STATS_PACKAGES`, `STATS_PIDS`, `STATS_PROCESSES`), `PackageHealthStats`, `PidHealthStats`, `ProcessHealthStats`.
3. **`android.service.notification.*` (10 classes in API 36):**
   - `NotificationListenerService` (`AppNotificationListenerService : NotificationListenerService()`):
     - `onListenerConnected()`, `onListenerDisconnected()`, `onNotificationPosted(StatusBarNotification, RankingMap)`, `onNotificationRemoved(StatusBarNotification, RankingMap, reason: Int)`, `onNotificationRankingUpdate(RankingMap)`, `onInterruptionFilterChanged(int)`, `onListenerHintsChanged(int)`, `onNotificationChannelModified(...)`, `onNotificationChannelGroupModified(...)`.
     - Methods: `getActiveNotifications()`, `getSnoozedNotifications()`, `getCurrentRanking()`, `getCurrentInterruptionFilter()`, `getCurrentListenerHints()`, `cancelNotification(key)`, `snoozeNotification(key, durationMs)`, `requestInterruptionFilter(int)`, `requestRebind(ComponentName)`.
   - `StatusBarNotification`: `getKey()`, `getPackageName()`, `getId()`, `getTag()`, `getPostTime()`, `getGroupKey()`, `isOngoing()`, `isClearable()`, `getNotification()`.
   - `NotificationListenerService.Ranking` & `RankingMap`: `getOrderedKeys()`, `getRanking(key, Ranking)`, `getRank()`, `getImportance()`, `getImportanceExplanation()`, `canBubble()`, `isConversation()`, `getUserSentiment()`, `getSmartActions()`, `getSmartReplies()`.
   - `Condition` & `ConditionProviderService` (and `ZenPolicy.Builder`, `ZenDeviceEffects.Builder` on API 29+/35+): build/inspect `Condition(id, summary, state)` (`STATE_TRUE`, `STATE_FALSE`, `STATE_UNKNOWN`, `STATE_ERROR`) and check `NotificationManager.isNotificationListenerAccessGranted(componentName)`.
4. **`android.service.settings.preferences.*` (18 classes, API 36 / `@RequiresApi(36)`):**
   - `SettingsPreferenceServiceClient(context, packageName, executor, OutcomeReceiver<SettingsPreferenceServiceClient, Exception>)`:
     - `getAllPreferenceMetadata(MetadataRequest.Builder().build(), executor, OutcomeReceiver<MetadataResult, Exception>)`
     - `getPreferenceValue(GetValueRequest.Builder(screenKey, prefKey).build(), executor, OutcomeReceiver<GetValueResult, Exception>)`
     - `setPreferenceValue(SetValueRequest, executor, OutcomeReceiver<SetValueResult, Exception>)`, `close()`.
   - `SettingsPreferenceService`: abstract service exposing `onGetAllPreferenceMetadata`, `onGetPreferenceValue`, `onSetPreferenceValue`.
   - `MetadataResult` (`getResultCode()`, `getMetadataList()`), `GetValueResult` (`getResultCode()`, `getValue()`, `getMetadata()`), `SetValueResult` (`getResultCode()`).
5. **`android.app.sdksandbox.*` (API 33–34+ / `@RequiresApi(Build.VERSION_CODES.TIRAMISU)`):**
   - `SdkSandboxManager` (`Context.SDK_SANDBOX_SERVICE` or `getSystemService(SdkSandboxManager::class.java)`):
     - Static: `SdkSandboxManager.getSdkSandboxState()` (`SDK_SANDBOX_STATE_DISABLED`, `SDK_SANDBOX_STATE_ENABLED_PROCESS_ISOLATION`).
     - Instance: `getSandboxedSdks(): List<SandboxedSdk>`, `getAppOwnedSdkSandboxInterfaces(): List<AppOwnedSdkSandboxInterface>`, `getSyncedSharedPreferencesKeys(): Set<String>`, `addSyncedSharedPreferencesKeys(Set<String>)`, `removeSyncedSharedPreferencesKeys(Set<String>)`, `addSdkSandboxProcessDeathCallback(Executor, SdkSandboxProcessDeathCallback)`.

### 5. Exact Kotlin + Compose UI Plan
- **UI Changes (`ui/systempro/` — using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Surface all `OBJECT_GAPS` attributes (`PowerThermalSnapshot`, `PowerDiagnosticsSnapshot` in `SystemProPowerTab.kt`, `ProfilingResultRecord`, `AppStandbyBucketInfo`, `NotificationPolicySnapshot` in `SystemProExtendedTab.kt`, `ProcessExitRecord.subReason` in `SystemProProcessTab.kt`) via `LabKeyValueRow` / `LabBooleanRow`.
  - Add 2 new `LabTab` entries to `SystemProScreen.kt` (`DroidLabScaffold` handles `PrimaryScrollableTabRow` automatically):
    1. `"StrictMode & Health"` (`StrictModeAndHealthTab.kt`): `LabTabPage` with `LabSwitchRow` Thread/VmPolicy toggles, `LabActionRow` safe violation triggers, `LabLogConsole` live violation log, and `HealthStats` + PowerMonitor/Headroom `LabSectionCard`.
    2. `"Listener & Sandbox"` (`ListenerAndSandboxTab.kt`): `AppNotificationListenerService` access status (`LabBanner`), active notifications + `Ranking` inspector, `SdkSandboxManager` state & synced prefs, and `SettingsPreferenceServiceClient` (API 36) probe.
  - Wire new `ActivityManager` / `UsageStatsManager` / `ProfilingManager` methods into `SystemProProcessTab.kt` and `SystemProExtendedTab.kt`.

### 6. Manifest / Permission Notes & Self-Audit
- **Report to Coordinator (for `AndroidManifest.xml`):**
  ```xml
  <service
      android:name="com.example.droidsample.systempro.AppNotificationListenerService"
      android:exported="true"
      android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
      <intent-filter>
          <action android:name="android.service.notification.NotificationListenerService" />
      </intent-filter>
  </service>
  ```
  (Optional: `PACKAGE_USAGE_STATS` with `tools:ignore="ProtectedPermissions"` for `UsageStatsManager` system-wide queries.)
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain systempro
  python3 Analyzer/ast_helper.py docs --missing --domain systempro
  python3 Analyzer/ast_helper.py object-gaps --domain systempro
  python3 Analyzer/ast_helper.py api-gaps --domain systempro --no-write --top 30
  ```

---

## Subagent 2.3 — `storage` & `storagepro` Architect (`storage` + `storagepro` Domains)

### 1. Strict Boundary & Forbidden Files
- **Allowed Read/Write:**
  - `app-core/src/main/kotlin/com/example/droidsample/storage/**`
  - `app-core/src/main/kotlin/com/example/droidsample/storagepro/**`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/storage/**`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/storagepro/**`
- **Forbidden (Never Edit):** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, or any other domain/UI folder.

### 2. Existing Files, UI Gaps, KDocs & Parse Errors
- **Domain Files:**
  - `storage/`: `AppFileProviderHelper.kt`, `DeviceInfoProvider.kt`, `MediaStoreManager.kt`, `PermissionRoleManager.kt`, `SafHelper.kt`, `StorageHelper.kt`, `TestingFramework.kt`
  - `storagepro/`: `MediaStoreCrudEngine.kt`, `SafDocumentTreeEngine.kt`, `StorageProModels.kt`, `StorageVolumeAnalyzer.kt`
- **UI Files:**
  - `ui/storage/`: `ApiTestRunnerView.kt`, `DeviceInfoView.kt`, `MediaStoreBrowserView.kt`, `PermissionsRoleView.kt`, `StorageExplorerView.kt`, `StorageSecurityScreen.kt` (tabs: `Storage`, `MediaStore`, `Device Info`, `Permissions`, `Test Runner`)
  - `ui/storagepro/`: `MediaStoreCrudTab.kt`, `SafDocumentTreeTab.kt`, `StorageProScreen.kt`, `StorageVolumesTab.kt` (tabs: `MediaStore CRUD`, `SAF Document Tree`, `Volumes & StatFs`)
- **Current `ui-gaps`:** `storage` = `47/47 (100.0%, 0 unwired)`, `storagepro` = `21/21 (100.0%, 0 unwired)` — **both must remain 100.0%**.
- **Current `docs --missing`:** `storage` = `0 missing`, `storagepro` = `0 missing` — **both must remain 0 missing**.
- **`OBJECT_GAPS` to Close (8 classes, 10 unused attributes):**
  - `storage`: `PermissionItem` (`minSdk`, `maxSdk`), `StorageLocationInfo` (`freeBytes`, `isRemovable`), `BiometricStatus` (`canAuthenticateCode`), `DocumentMetadata` (`isDirectory`), `MediaItem` (`id`).
  - `storagepro`: `MediaMutationResult.Failure` (`throwable`), `SafDocumentNode` (`lastModifiedMs`), `MediaItemEntry` (`dateModifiedSec`).

### 3. Class-by-Class `API_GAPS` Breakdown (Actionable Non-Deprecated Classes)
- **`android.os.storage.StorageManager` (21m / 3o remaining):**
  - Quota & Allocation (API 26+): `getUuidForPath(File): UUID`, `getAllocatableBytes(UUID): Long`, `allocateBytes(UUID, long)`, `allocateBytes(FileDescriptor, long)`, `isAllocationSupported(FileDescriptor): Boolean`, `getCacheQuotaBytes(UUID): Long`, `getCacheSizeBytes(UUID): Long`, `setCacheBehaviorGroup(File, Boolean)`, `isCacheBehaviorGroup(File)`, `setCacheBehaviorTombstone(File, Boolean)`, `isCacheBehaviorTombstone(File)`.
  - Volumes & Proxy FD: `getPrimaryStorageVolume()`, `getStorageVolumes()`, `getRecentStorageVolumes()` (API 30+), `getStorageVolumesIncludingSharedProfiles()` (API 31+), `getStorageVolume(File)`, `getStorageVolume(Uri)` (API 29+), `openProxyFileDescriptor(mode, ProxyFileDescriptorCallback, Handler)` (API 26+), `isCheckpointSupported()` (API 29+), `isEncrypted(File)`, `registerStorageVolumeCallback(Executor, StorageVolumeCallback)` (API 30+), `unregisterStorageVolumeCallback(...)`, `getManageSpaceActivityIntent(pkg, requestCode)` (API 30+).
- **`android.os.storage.StorageVolume` (6m / 1o remaining):**
  - `getDirectory(): File?` (API 30+), `getMediaStoreVolumeName(): String?` (API 30+), `getStorageUuid(): UUID?` (API 31+), `getOwner(): UserHandle` (API 31+), `createOpenDocumentTreeIntent(): Intent` (API 29+), `isPrimary()`, `isEmulated()`, `isRemovable()`, `getState()`, `getDescription(Context)`, `getUuid()`.
- **`android.provider.DocumentsContract` (20m / 18o in `storagepro`, 27m / 18o in `storage`):**
  - Tree & Document URIs: `buildChildDocumentsUri(authority, parentDocId)`, `buildChildDocumentsUriUsingTree(treeUri, parentDocId)`, `buildDocumentUri(authority, docId)`, `buildDocumentUriUsingTree(treeUri, docId)`, `buildTreeDocumentUri(authority, docId)`, `buildRootsUri(authority)`, `buildRootUri(authority, rootId)`, `buildSearchDocumentsUri(authority, rootId, query)`.
  - CRUD & Inspection: `createDocument(ContentResolver, parentDocUri, mimeType, displayName)`, `renameDocument(ContentResolver, docUri, displayName)`, `copyDocument(ContentResolver, srcUri, targetParentUri)`, `moveDocument(ContentResolver, srcUri, srcParentUri, targetParentUri)`, `removeDocument(ContentResolver, docUri, parentDocUri)`, `deleteDocument(ContentResolver, docUri)`, `findDocumentPath(ContentResolver, treeUri)` (API 26+), `getDocumentMetadata(ContentResolver, docUri)` (API 29+), `getDocumentThumbnail(ContentResolver, docUri, Point, CancellationSignal)`, `isTreeUri(Uri)`, `isDocumentUri(Context, Uri)`, `isChildDocument(ContentResolver, parentUri, childUri)`, `createWebLinkIntent(ContentResolver, uri, Bundle)` (API 26+).
  - Query Args (API 29+): `QUERY_ARG_DISPLAY_NAME`, `QUERY_ARG_EXCLUDE_MEDIA`, `QUERY_ARG_FILE_SIZE_OVER`, `QUERY_ARG_LAST_MODIFIED_AFTER`, `QUERY_ARG_MIME_TYPES`.
- **`android.provider.MediaStore` (24m / 65o in `storagepro`, 27m / 64o in `storage`):**
  - Version & Volumes: `getVersion(Context)`, `getVersion(Context, volumeName)`, `getGeneration(Context, volumeName)` (API 30+), `getExternalVolumeNames(Context)` (API 29+), `getRecentExternalVolumeNames(Context)` (API 30+), `getVolumeName(Uri)` (API 29+), `getMediaUri(Context, docUri)` (API 29+), `getDocumentUri(Context, mediaUri)` (API 26+).
  - Scoped Storage & Batch Requests (API 30+): `canManageMedia(Context)` (API 31+), `createWriteRequest(ContentResolver, Collection<Uri>)`, `createTrashRequest(ContentResolver, Collection<Uri>, Boolean)`, `createDeleteRequest(ContentResolver, Collection<Uri>)`, `createFavoriteRequest(ContentResolver, Collection<Uri>, Boolean)`, `setIncludePending(Uri)` (API 29+), `setRequireOriginal(Uri)` (API 29+), `getRequireOriginal(Uri)` (API 29+), `getRedactedUri(ContentResolver, Uri)` (API 33+), `getPickImagesMaxLimit()` (API 33+).
- **`android.os.Environment` (9–11m / 11o) & `android.app.RecoverableSecurityException` (1–2m) & `android.os.StatFs` (8–10m):**
  - `Environment`: `isExternalStorageManager()` / `isExternalStorageManager(File)` (API 30+), `isExternalStorageEmulated()`, `isExternalStorageRemovable()`, `isExternalStorageLegacy()` (API 29+), `getStorageDirectory()` (API 30+), `getExternalStorageState()`, `getDataDirectory()`, `getRootDirectory()`.
  - `RecoverableSecurityException` (API 29+): `getUserAction()` (`RemoteAction.actionIntent.intentSender`), `getUserMessage()`.
  - `StatFs`: `getBlockSizeLong()`, `getBlockCountLong()`, `getAvailableBlocksLong()`, `getFreeBlocksLong()`, `getTotalBytes()`, `getAvailableBytes()`, `getFreeBytes()`, `restat(path)`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.mtp.*` (7 classes, API 12+ / API 24+ `MtpEvent` & `MtpObjectInfo`):**
   - `MtpDevice(UsbDevice)`: `open(UsbDeviceConnection)`, `close()`, `getDeviceId()`, `getDeviceName()`, `getDeviceInfo(): MtpDeviceInfo?`, `getStorageIds(): IntArray?`, `getStorageInfo(storageId): MtpStorageInfo?`, `getObjectHandles(storageId, format, objectHandle): IntArray?`, `getObjectInfo(objectHandle): MtpObjectInfo?`, `getThumbnail(objectHandle): ByteArray?`, `importFile(objectHandle, ParcelFileDescriptor)`, `sendObjectInfo(MtpObjectInfo)`, `sendObject(objectHandle, size, ParcelFileDescriptor)`, `deleteObject(objectHandle)`, `readEvent(CancellationSignal): MtpEvent` (API 24+).
   - `MtpDeviceInfo`: `getManufacturer()`, `getModel()`, `getVersion()`, `getSerialNumber()`, `getOperationsSupported()`, `getEventsSupported()`, `isOperationSupported(int)`, `isEventSupported(int)`.
   - `MtpStorageInfo`: `getStorageId()`, `getMaxCapacity()`, `getFreeSpace()`, `getDescription()`, `getVolumeIdentifier()`.
   - `MtpObjectInfo`: `getObjectHandle()`, `getStorageId()`, `getFormat()`, `getCompressedSizeLong()`, `getName()`, `getDateCreated()`, `getDateModified()`, `getProtectionStatus()`, `getParent()`.
   - `MtpConstants`: `isAbstractObject(format)`, `FORMAT_EXIF_JPEG`, `FORMAT_MP4_CONTAINER`, `FORMAT_ASSOCIATION`, `OPERATION_GET_DEVICE_INFO`, `PROTECTION_STATUS_NONE`.
   - `MtpEvent`: `getEventCode()`, `getObjectHandle()`, `getStorageId()`, `getTransactionId()`.

### 5. Exact Kotlin + Compose UI Plan
- **Updated/New Domain Files (`storagepro/` & `storage/`):**
  - `storagepro/StorageVolumeAnalyzer.kt`: Deepen with `StorageManager` (`getUuidForPath`, `getAllocatableBytes`, `isAllocationSupported`, `allocateBytes`, `getCacheQuotaBytes`, `getCacheSizeBytes`, `openProxyFileDescriptor` loopback test, `isCheckpointSupported`, `registerStorageVolumeCallback`), `StorageVolume` (`getDirectory`, `getMediaStoreVolumeName`, `getStorageUuid`, `isPrimary`, `isEmulated`, `isRemovable`), `Environment` (`isExternalStorageManager`, `isExternalStorageEmulated`, `isExternalStorageLegacy`, `getStorageDirectory`), and `StatFs` full `*Long()` / `*Bytes()` metrics.
  - `storagepro/SafDocumentTreeEngine.kt`: Deepen with `DocumentsContract` (`buildChildDocumentsUriUsingTree`, `buildDocumentUriUsingTree`, `createDocument`, `renameDocument`, `copyDocument`, `moveDocument`, `removeDocument`, `findDocumentPath`, `getDocumentMetadata`, `getDocumentThumbnail`, `isTreeUri`, `createWebLinkIntent`).
  - `storagepro/MediaStoreCrudEngine.kt`: Deepen with `MediaStore` (`getVersion`, `getGeneration`, `getExternalVolumeNames`, `canManageMedia`, `getMediaUri`, `getDocumentUri`, `setRequireOriginal`, `getRequireOriginal`, `createWriteRequest`, `createTrashRequest`, `createDeleteRequest`, `createFavoriteRequest`, `getPickImagesMaxLimit`), `RecoverableSecurityException` (`getUserAction`, `getUserMessage`) handling, and `ContentValues` full typed builders.
  - `storagepro/MtpStorageInspector.kt` (new file in `storagepro/`): `UsbManager` + `MtpDevice` / `MtpDeviceInfo` / `MtpStorageInfo` / `MtpObjectInfo` / `MtpConstants` / `MtpEvent` enumerator & safe probe when USB MTP devices are attached (graceful empty state when none attached).
  - `storage/StorageHelper.kt` & `storage/SafHelper.kt`: Align/expose any remaining `Environment` / `StatFs` helpers if needed and ensure all are wired in `ui/storage/`.
- **UI Changes (`ui/storage/` & `ui/storagepro/` — using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - Surface all `OBJECT_GAPS` attributes in `ui/storage/` (`PermissionsRoleView.kt`, `StorageExplorerView.kt`, `MediaStoreBrowserView.kt`) and `ui/storagepro/` (`StorageVolumesTab.kt`, `SafDocumentTreeTab.kt`, `MediaStoreCrudTab.kt`) using `LabKeyValueRow` / `LabBooleanRow` / `LabFormatters.formatTimestamp`.
  - `StorageVolumesTab.kt`: Wire new `StorageManager` quota/allocation/proxy-FD/checkpoint `LabSectionCard`s, `Environment` flags (`LabBooleanList`), `StatFs` detail rows, and add an **MTP / USB Storage (`MtpDevice`)** card (`LabEmptyState` when none attached) wired to `MtpStorageInspector`.
  - `SafDocumentTreeTab.kt`: Wire `createDocument`, `renameDocument`, `copyDocument`, `moveDocument`, `removeDocument`, `findDocumentPath`, `getDocumentMetadata`, `getDocumentThumbnail`.
  - `MediaStoreCrudTab.kt`: Wire `getVersion`, `getGeneration`, `canManageMedia`, `createWriteRequest` / `createTrashRequest` / `createDeleteRequest` / `createFavoriteRequest` launchers, `setRequireOriginal`, and `RecoverableSecurityException` recovery flow.

### 6. Manifest / Permission Notes & Self-Audit
- **Report to Coordinator:** Note if `MANAGE_EXTERNAL_STORAGE` (optional, for `Environment.isExternalStorageManager()` demo) or `android.hardware.usb.host` `<uses-feature android:required="false" />` is desired in `AndroidManifest.xml`.
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain storage
  python3 Analyzer/ast_helper.py ui-gaps --domain storagepro
  python3 Analyzer/ast_helper.py docs --missing --domain storage
  python3 Analyzer/ast_helper.py docs --missing --domain storagepro
  python3 Analyzer/ast_helper.py object-gaps --domain storage
  python3 Analyzer/ast_helper.py object-gaps --domain storagepro
  python3 Analyzer/ast_helper.py api-gaps --domain storagepro --no-write --top 30
  ```

---

## Subagent 2.4 — `surfaces` & `display` Architect (`surfaces` + `display` Domains)

### 1. Strict Boundary & Forbidden Files
- **Allowed Read/Write:**
  - `app-core/src/main/kotlin/com/example/droidsample/surfaces/**`
  - `app-core/src/main/kotlin/com/example/droidsample/display/**`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/surfaces/**`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/display/**`
- **Forbidden (Never Edit):** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, or any other domain/UI folder.

### 2. Existing Files, UI Gaps, KDocs & Parse Errors
- **Domain Files:**
  - `surfaces/`: `AppShortcutsManager.kt`, `DeviceStatusGlanceWidget.kt`, `QuickSettingsLabTileService.kt`, `ShareSheetAndDeepLinkBuilder.kt`, `SurfacesModels.kt`
  - `display/`: `DisplayCapabilitiesEngine.kt`, `DisplayWindowModels.kt`, `FoldablePostureTracker.kt`, `PipAndMultiWindowController.kt`
- **UI Files:**
  - `ui/surfaces/`: `AppShortcutsTab.kt`, `GlanceWidgetTab.kt`, `QuickSettingsTileTab.kt`, `ShareSheetAndLinksTab.kt`, `SurfacesWidgetScreen.kt` (tabs: `Glance Widget`, `Quick Settings`, `App Shortcuts`, `ShareSheet & Links`)
  - `ui/display/`: `DisplayCapabilitiesTab.kt`, `DisplayFoldablesScreen.kt`, `FoldablePostureTab.kt`, `PipMultiWindowTab.kt` (tabs: `Foldable & Metrics`, `Display Capabilities`, `PiP & Multi-Window`)
- **Current `ui-gaps`:** `surfaces` = `20/20 (100.0%, 0 unwired)`, `display` = `14/14 (100.0%, 0 unwired)` — **both must remain 100.0%**.
- **Current `docs --missing`:** `surfaces` = `0 missing`, `display` = `0 missing` — **both must remain 0 missing**.
- **`OBJECT_GAPS` to Close (1 class, 3 unused attributes):**
  - `surfaces`: `ShortcutInfoSummary` (`isDynamic`, `isPinned`, `isEnabled`) — render via `LabBooleanList` / `LabStatusBadge` in `AppShortcutsTab.kt`.
  - `display`: `0 unused` (`100%` covered).

### 3. Class-by-Class `API_GAPS` Breakdown (Actionable Non-Deprecated Classes)
- **`android.service.quicksettings.TileService` (8m / 4o) & `Tile` (8m / 1o) & `StatusBarManager` (1m / 6o):**
  - `TileService`: `isLocked()`, `isSecure()`, `getQsTile()`, `showDialog(Dialog)`, `unlockAndRun(Runnable)`, `startActivityAndCollapse(PendingIntent)` (API 34+), `TileService.requestListeningState(Context, ComponentName)`.
  - `Tile`: `setState(STATE_ACTIVE/INACTIVE/UNAVAILABLE)`, `getState()`, `setLabel(CharSequence)`, `setSubtitle(CharSequence)` (API 29+), `setContentDescription(CharSequence)`, `setStateDescription(CharSequence)` (API 30+), `setIcon(Icon)`, `setActivityLaunchForClick(PendingIntent)` (API 34+), `getActivityLaunchForClick()`, `updateTile()`.
  - `StatusBarManager`: `requestAddTileService(ComponentName, label, Icon, Executor, Consumer<Int>)` (API 33+), `canLaunchCaptureContentActivityForNote(Activity)` (API 34+).
- **`android.view.Display` (28m / 9o) & `Display$Mode` (5m) & `DisplayManager` (4m / 15o):**
  - `Display`: `getDisplayId()`, `getName()`, `getState()`, `getFlags()`, `isValid()`, `getMode()`, `getSupportedModes()`, `getRefreshRate()`, `getAppVsyncOffsetNanos()`, `getPresentationDeadlineNanos()`, `getCurrentSizeRange(Point, Point)`, `getCutout()` (API 29+), `getRoundedCorner(position)` (API 31+), `getShape()` (API 34+), `getDeviceProductInfo()` (API 31+), `getHdrCapabilities()`, `isHdr()`, `isHdrSdrRatioAvailable()` (API 34+), `getHdrSdrRatio()` (API 34+), `getHighestHdrSdrRatio()` (API 34+), `registerHdrSdrRatioChangedListener(...)` (API 34+), `isWideColorGamut()` (API 26+), `getPreferredWideGamutColorSpace()` (API 29+), `isMinimalPostProcessingSupported()` (API 30+), `hasArrSupport()` (API 36), `getSuggestedFrameRate(int)` (API 36), `getOverlaySupport()` (API 35+).
  - `Display.Mode`: `getModeId()`, `getPhysicalWidth()`, `getPhysicalHeight()`, `getRefreshRate()`, `getAlternativeRefreshRates()` (API 31+), `getSupportedHdrTypes()` (API 34+).
  - `DisplayManager`: `getDisplays()`, `getDisplays(DISPLAY_CATEGORY_PRESENTATION)`, `getDisplay(id)`, `getHdrConversionMode()` (API 34+), `getMatchContentFrameRateUserPreference()` (API 31+), `registerDisplayListener(Executor, eventFlags, DisplayListener)` (API 35+), `createVirtualDisplay(VirtualDisplayConfig)` (API 33+).
- **`android.app.PictureInPictureParams` (9m) & `PictureInPictureParams$Builder` (5m) & `RemoteAction` (8m) & `Rational` (13m / 4o):**
  - `PictureInPictureParams.Builder` (API 26–33+): `setAspectRatio(Rational)`, `setExpandedAspectRatio(Rational)` (API 33+), `setActions(List<RemoteAction>)`, `setCloseAction(RemoteAction)` (API 33+), `setSourceRectHint(Rect)`, `setAutoEnterEnabled(Boolean)` (API 31+), `setSeamlessResizeEnabled(Boolean)` (API 31+), `setTitle(CharSequence)` (API 33+), `setSubtitle(CharSequence)` (API 33+), `build()`.
  - `PictureInPictureParams` getters: `getAspectRatio()`, `getExpandedAspectRatio()`, `getActions()`, `getCloseAction()`, `getSourceRectHint()`, `isAutoEnterEnabled()`, `isSeamlessResizeEnabled()`, `getTitle()`, `getSubtitle()`.
  - `RemoteAction`: `RemoteAction(Icon, title, contentDescription, PendingIntent)`, `setEnabled(Boolean)`, `setShouldShowIcon(Boolean)`, `getTitle()`, `getContentDescription()`, `getIcon()`, `getActionIntent()`, `isEnabled()`, `shouldShowIcon()`.
  - `Rational`: `Rational(num, den)`, `getNumerator()`, `getDenominator()`, `floatValue()`, `doubleValue()`, `isFinite()`, `isInfinite()`, `isNaN()`, `isZero()`, `parseRational(String)`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.appwidget.*` (5 classes, API 3–35+):**
   - `AppWidgetManager`: `getInstance(Context)`, `getInstalledProviders(): List<AppWidgetProviderInfo>`, `getInstalledProvidersForPackage(pkg, UserHandle)` (API 26+), `getAppWidgetIds(ComponentName)`, `getAppWidgetInfo(appWidgetId)`, `getAppWidgetOptions(appWidgetId)`, `updateAppWidgetOptions(appWidgetId, Bundle)`, `isRequestPinAppWidgetSupported()` (API 26+), `requestPinAppWidget(ComponentName, Bundle, PendingIntent)` (API 26+), `setWidgetPreview(...)` (API 35+), `getWidgetPreview(...)` (API 35+), `removeWidgetPreview(...)` (API 35+).
   - `AppWidgetHost(Context, hostId: Int)`: `allocateAppWidgetId()`, `deleteAppWidgetId(id)`, `getAppWidgetIds()` (API 26+), `createView(Context, appWidgetId, AppWidgetProviderInfo): AppWidgetHostView`, `startListening()`, `stopListening()`, `deleteHost()`.
   - `AppWidgetHostView`: `getAppWidgetId()`, `getAppWidgetInfo()`, `updateAppWidget(RemoteViews)`, `updateAppWidgetSize(Bundle, List<SizeF>)` (API 31+).
   - `AppWidgetProviderInfo`: `provider`, `minWidth`, `minHeight`, `targetCellWidth`, `targetCellHeight`, `resizeMode`, `widgetCategory`, `widgetFeatures`, `loadLabel(PackageManager)`, `loadDescription(Context)` (API 31+), `loadPreviewImage(Context, density)`.
2. **`android.service.controls.*` (`templates.*`, `actions.*` — 18 classes, API 30+ / `@RequiresApi(Build.VERSION_CODES.R)`):**
   - `ControlsProviderService`:
     - `createPublisherForAllAvailable(): Flow.Publisher<Control>`
     - `createPublisherFor(controlIds: List<String>): Flow.Publisher<Control>`
     - `createPublisherForSuggested(): Flow.Publisher<Control>`
     - `performControlAction(controlId: String, action: ControlAction, consumer: Consumer<Int>)`
     - `ControlsProviderService.requestAddControl(Context, ComponentName, Control)`
   - `Control.StatelessBuilder(controlId, PendingIntent)` & `Control.StatefulBuilder(controlId, PendingIntent)`:
     - `setTitle`, `setSubtitle`, `setStructure`, `setZone`, `setDeviceType(DeviceTypes.TYPE_*)`, `setCustomIcon`, `setCustomColor`, `setStatus(Control.STATUS_OK / DISABLED / ERROR / NOT_FOUND / UNKNOWN)`, `setStatusText`, `setControlTemplate(ControlTemplate)`, `setAuthRequired(Boolean)`, `build()`.
   - `ControlTemplate` subtypes: `StatelessTemplate(id)`, `ToggleTemplate(id, ControlButton(isChecked, desc))`, `RangeTemplate(id, min, max, current, step, formatStr)`, `ToggleRangeTemplate(id, ControlButton, RangeTemplate)`, `TemperatureControlTemplate(id, template, currentMode, currentActiveMode, modesMask)`, `ThumbnailTemplate(id, active, icon, desc)`.
   - `ControlAction` subtypes: `BooleanAction(templateId, newState)`, `FloatAction(templateId, newValue)`, `CommandAction(templateId)`, `ModeAction(templateId, newMode)`; responses: `ControlAction.RESPONSE_OK`, `RESPONSE_FAIL`, `RESPONSE_CHALLENGE_PIN`.
3. **`android.view.displayhash.*` (4 classes, API 31+ / `@RequiresApi(Build.VERSION_CODES.S)`):**
   - `DisplayHashManager` (`Context.DISPLAY_HASH_SERVICE` / `getSystemService(DisplayHashManager::class.java)`):
     - `getSupportedHashAlgorithms(): Set<String>`
     - `verifyDisplayHash(DisplayHash): VerifiedDisplayHash?`
   - `View.generateDisplayHash(hashAlgorithm, bounds: Rect?, Executor, DisplayHashResultCallback)` (`onDisplayHashResult(DisplayHash)`, `onDisplayHashError(errorCode)`).
   - `VerifiedDisplayHash`: `getTimeMillis()`, `getBoundsInWindow()`, `getHashAlgorithm()`, `getImageHash()`.
4. **`android.service.dreams.*` (`DreamService`), `android.app.WallpaperManager` & `android.app.wallpaper.*` (`WallpaperDescription`, `WallpaperInstance`) & `android.service.wallpaper.WallpaperService`:**
   - `WallpaperManager`: `isWallpaperSupported()`, `isSetWallpaperAllowed()`, `getWallpaperId(FLAG_SYSTEM / FLAG_LOCK)`, `getWallpaperInfo()` / `getWallpaperInfo(FLAG_LOCK)` (API 34+), `getWallpaperColors(FLAG_SYSTEM / FLAG_LOCK)` (API 27+), `getDesiredMinimumWidth()`, `getDesiredMinimumHeight()`, `addOnColorsChangedListener(...)`.
   - `WallpaperDescription` (API 36) & `WallpaperInstance` (API 36): model/inspect `getId()`, `getTitle()`, `getDescription()`, `getThumbnail()`, `getComponent()`.
   - `DreamService` & `WallpaperService`: provide capability metadata & sample service class/inspector (no need to register an active live wallpaper/dream unless desired, or provide `AppDreamService` / `AppWallpaperService` metadata).

### 5. Exact Kotlin + Compose UI Plan
- **New Domain Files:**
  1. `surfaces/AppWidgetHostLab.kt`: `AppWidgetManager` provider inspector (`getInstalledProviders`, `isRequestPinAppWidgetSupported`, `getAppWidgetIds`) + in-app `AppWidgetHost` ID allocation/preview/cleanup helper.
  2. `surfaces/AppControlsProviderService.kt`: `AppControlsProviderService : ControlsProviderService()` (API 30+) publishing sample smart-home controls (`StatelessTemplate`, `ToggleTemplate`, `RangeTemplate`, `ToggleRangeTemplate`, `TemperatureControlTemplate`) + handling `BooleanAction` / `FloatAction` / `CommandAction` / `ModeAction` + in-app simulator state so users can test every template/action directly in UI.
  3. `display/DisplayHashAndWallpaperLab.kt`: `DisplayHashManager` (`getSupportedHashAlgorithms`, `generateDisplayHash` on a Compose `AndroidView`, `verifyDisplayHash`), `WallpaperManager` telemetry + `WallpaperDescription`/`WallpaperInstance` (API 36) inspector, and `DreamService` capability summary.
- **Updated Domain Files:**
  - `surfaces/QuickSettingsLabTileService.kt`: Deepen `TileService` (`isLocked`, `isSecure`, `startActivityAndCollapse(PendingIntent)`), `Tile` (`setSubtitle`, `setStateDescription`, `setActivityLaunchForClick`), and `StatusBarManager.requestAddTileService` / `canLaunchCaptureContentActivityForNote`.
  - `display/DisplayCapabilitiesEngine.kt`: Deepen `Display`, `Display.Mode`, and `DisplayManager` (HDR/SDR ratio, `hasArrSupport`, `getSuggestedFrameRate`, `getHdrConversionMode`, `getMatchContentFrameRateUserPreference`, `isMinimalPostProcessingSupported`, `getOverlaySupport`, `Display.Mode.getSupportedHdrTypes` & `getAlternativeRefreshRates`).
  - `display/PipAndMultiWindowController.kt`: Deepen `PictureInPictureParams.Builder` (`setAutoEnterEnabled`, `setSeamlessResizeEnabled`, `setExpandedAspectRatio`, `setCloseAction`, `setSourceRectHint`, `setTitle`, `setSubtitle`), `RemoteAction`, and `Rational`.
- **UI Changes (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - `ui/surfaces/`:
    - Surface `ShortcutInfoSummary.isDynamic`, `isPinned`, `isEnabled` in `AppShortcutsTab.kt`.
    - Add 5th `LabTab` `"Device Controls"` (`DeviceControlsTab.kt`) to `SurfacesWidgetScreen.kt` (`DroidLabScaffold` handles `PrimaryScrollableTabRow`) for `AppControlsProviderService` live state, template/action simulator, and `requestAddControl`.
    - Wire `AppWidgetHostLab` into `GlanceWidgetTab.kt` (installed providers list + in-app `AppWidgetHostView` previewer).
    - Wire new `TileService` / `StatusBarManager` methods into `QuickSettingsTileTab.kt`.
  - `ui/display/`:
    - Add 4th `LabTab` `"DisplayHash & Wallpaper"` (`DisplayHashWallpaperTab.kt`) to `DisplayFoldablesScreen.kt` for `DisplayHashManager` live view hashing + verification, `WallpaperManager` / `WallpaperDescription` / `DreamService` telemetry.
    - Wire new `Display` / `DisplayManager` / `PictureInPictureParams` / `RemoteAction` / `Rational` features into `DisplayCapabilitiesTab.kt` and `PipMultiWindowTab.kt`.

### 6. Manifest / Permission Notes & Self-Audit
- **Report to Coordinator (for `AndroidManifest.xml`):**
  ```xml
  <service
      android:name="com.example.droidsample.surfaces.AppControlsProviderService"
      android:exported="true"
      android:label="DroidSample Controls"
      android:permission="android.permission.BIND_CONTROLS">
      <intent-filter>
          <action android:name="android.service.controls.ControlsProviderService" />
      </intent-filter>
  </service>
  ```
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain surfaces
  python3 Analyzer/ast_helper.py ui-gaps --domain display
  python3 Analyzer/ast_helper.py docs --missing --domain surfaces
  python3 Analyzer/ast_helper.py docs --missing --domain display
  python3 Analyzer/ast_helper.py object-gaps --domain surfaces
  python3 Analyzer/ast_helper.py object-gaps --domain display
  python3 Analyzer/ast_helper.py api-gaps --domain surfaces --no-write --top 30
  python3 Analyzer/ast_helper.py api-gaps --domain display --no-write --top 30
  ```

---

## Subagent 2.5 — `enterprise` & `diagnostics` Architect (`enterprise` + `diagnostics` Domains)

### 1. Strict Boundary & Forbidden Files
- **Allowed Read/Write:**
  - `app-core/src/main/kotlin/com/example/droidsample/enterprise/**`
  - `app-core/src/main/kotlin/com/example/droidsample/diagnostics/**`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/enterprise/**`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/diagnostics/**`
- **Forbidden (Never Edit):** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, or any other domain/UI folder.

### 2. Existing Files, UI Gaps, KDocs & Parse Errors
- **Domain Files:**
  - `enterprise/`: `EnterpriseAndBackupLab.kt`, `ImsDiagnosticsLab.kt`
  - `diagnostics/`: `DeviceDnaReportManager.kt`
- **UI Files:**
  - `ui/enterprise/`: `DeviceAdminAndBackupTab.kt`, `EnterpriseBackupImsScreen.kt`, `ImsTelephonyTab.kt` (tabs: `DevicePolicy & Backup`, `IMS & VoWiFi / RCS`)
  - `ui/diagnostics/`: `DeviceDnaScreen.kt` (tabs: `Overview`, `Export & Raw`)
- **Current `ui-gaps`:** `enterprise` = `14/14 (100.0%, 0 unwired)`, `diagnostics` = `1/1 (100.0%, 0 unwired)` — **both must remain 100.0%**.
- **Current `docs --missing`:** `enterprise` = `0 missing`, `diagnostics` = `0 missing` — **both must remain 0 missing**.
- **`OBJECT_GAPS` to Close (2 classes, 2 unused attributes):**
  - `enterprise`: `ImsRcsSnapshot` (`supportedApiLevel`), `ImsMmTelSnapshot` (`supportedApiLevel`) — render via `LabKeyValueRow` in `ImsTelephonyTab.kt`.
  - `diagnostics`: `0 unused` (`100%` covered).

### 3. Class-by-Class `API_GAPS` Breakdown (Actionable Non-Deprecated Classes)
- **`android.app.admin.DevicePolicyManager` (273m / 175o remaining — focus on read-only & non-admin-privileged policy inspection):**
  - Ownership & Admin State: `getActiveAdmins()`, `isAdminActive(ComponentName)`, `isDeviceOwnerApp(pkg)`, `isProfileOwnerApp(pkg)`, `isManagedProfile(ComponentName)` (API 30+), `isOrganizationOwnedDeviceWithManagedProfile()` (API 30+), `isDeviceFinanced()` (API 34+), `isAffiliatedUser()` (API 28+), `getEnrollmentSpecificId()` (API 31+), `getDevicePolicyManagementRoleHolderPackage()` (API 33+), `isProvisioningAllowed(action)`.
  - Password & Security Posture: `getPasswordComplexity()` (API 29+), `getRequiredPasswordComplexity()` (API 31+), `isActivePasswordSufficient()`, `isActivePasswordSufficientForDeviceRequirement()` (API 31+), `getStorageEncryptionStatus()`, `getKeyguardDisabledFeatures(null)`, `getCameraDisabled(null)`, `getScreenCaptureDisabled(null)`, `isStatusBarDisabled()` (API 34+), `isUsbDataSignalingEnabled()` (API 31+), `isMtePolicyEnforced()` (API 34+), `getMtePolicy()` (API 34+), `getContentProtectionPolicy(null)` (API 35+), `getAppFunctionsPolicy()` (API 36), `getMinimumRequiredWifiSecurityLevel()` (API 33+).
  - Permitted Apps, Updates & Policies: `getPermittedAccessibilityServices(null)`, `getPermittedInputMethods(null)`, `getSystemUpdatePolicy()`, `getPendingSystemUpdate(null)` (API 26+), `getLockTaskFeatures(null)` (API 28+), `isLockTaskPermitted(pkg)`, `getAutoTimePolicy()` (API 36), `getAutoTimeZonePolicy()` (API 36), `getNearbyAppStreamingPolicy()` (API 33+), `getNearbyNotificationStreamingPolicy()` (API 33+), `getPreferentialNetworkServiceConfigs()` (API 33+), `isPreferentialNetworkServiceEnabled()` (API 33+), `getUserRestrictionsGlobally()` (API 35+), `isComplianceAcknowledgementRequired()` (API 31+), `isDeviceIdAttestationSupported()` (API 28+), `isUniqueDeviceAttestationSupported()` (API 30+).
- **`android.app.KeyguardManager` (10m remaining):**
  - `isKeyguardLocked()`, `isKeyguardSecure()`, `isDeviceLocked()`, `isDeviceSecure()`, `inKeyguardRestrictedInputMode()`, `addKeyguardLockedStateListener(Executor, KeyguardLockedStateListener)` (API 33+), `removeKeyguardLockedStateListener(...)`, `requestDismissKeyguard(Activity, KeyguardDismissCallback)` (API 26+), `createConfirmDeviceCredentialIntent(title, desc)` (guarded for < API 30).
- **`android.telephony.ims.ImsMmTelManager` (6m), `ImsRcsManager` (4m / 1o), `RegistrationManager` (2m):**
  - Wire `ImsDiagnosticsLab.buildWfcErrorIntentFilter()` into `ImsTelephonyTab.kt` (e.g., register/unregister a `BroadcastReceiver` with it or display its actions).
  - Ensure `registerImsRegistrationCallback`, `unregisterImsRegistrationCallback`, `registerImsStateCallback`, `registerMmTelCapabilityCallback` are cleanly surfaced in `ImsDiagnosticsLab` & `ImsTelephonyTab.kt`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.os.flagging.*` (API 36 / `@RequiresApi(36)`):**
   - `AconfigPackage`: `AconfigPackage.load(packageName: String): AconfigPackage`, `getBooleanFlagValue(flagName: String, defaultValue: Boolean): Boolean`.
   - `AconfigStorageReadException`: `getErrorCode()` (`ERROR_CANNOT_READ_STORAGE_FILE`, `ERROR_CONTAINER_NOT_FOUND`, `ERROR_GENERIC`, `ERROR_PACKAGE_NOT_FOUND`, `ERROR_STORAGE_SYSTEM_NOT_FOUND`), `getMessage()`.
2. **`android.service.restrictions.*` & `android.content.RestrictionsManager`:**
   - `RestrictionsManager` (`Context.RESTRICTIONS_SERVICE`): `getApplicationRestrictions(): Bundle`, `getApplicationRestrictionsPerAdmin(): List<Bundle>` (API 23+), `hasRestrictionsProvider(): Boolean`, `getManifestRestrictions(pkgName): List<RestrictionEntry>`, `createLocalApprovalIntent(): Intent?`.
   - `RestrictionsReceiver : BroadcastReceiver` (`onRequestPermission(context, packageName, requestType, requestId, request: PersistableBundle)`).
3. **`android.service.persistentdata.*`:**
   - `PersistentDataBlockManager` (`Context.PERSISTENT_DATA_BLOCK_SERVICE`, API 34+ public `isFactoryResetProtectionActive()`): `isFactoryResetProtectionActive(): Boolean` (catch `SecurityException` gracefully if app lacks privileged FRP permission).
4. **`android.app.backup.BackupManager` & `android.app.admin.DeviceAdminReceiver`:**
   - `BackupManager(context)`: `dataChanged()`, `BackupManager.dataChanged(pkg)`, `getUserForAncestralSerialNumber(long)` (API 29+).
   - `DeviceAdminReceiver`: inspect `DEVICE_ADMIN_META_DATA` & action constants (`ACTION_DEVICE_ADMIN_ENABLED`, `ACTION_PASSWORD_CHANGED`, etc.) or provide `AppDeviceAdminReceiver : DeviceAdminReceiver()`.

### 5. Exact Kotlin + Compose UI Plan
- **Updated/New Domain Files:**
  - `enterprise/EnterpriseAndBackupLab.kt`: Expand with comprehensive read-only `DevicePolicyManager` inspection (`getDevicePostureSummary`, `getSecurityPolicySnapshot`, `getUpdateAndLockTaskSnapshot`), `RestrictionsManager` (`getApplicationRestrictions`, `getApplicationRestrictionsPerAdmin`, `hasRestrictionsProvider`, `getManifestRestrictions`), `BackupManager` (`dataChanged`, `getUserForAncestralSerialNumber`), and `PersistentDataBlockManager.isFactoryResetProtectionActive()` (with `SecurityException` fallback).
  - `diagnostics/DeviceDnaReportManager.kt` (or new `diagnostics/PlatformFlagsAndSecurityLab.kt`): Add `KeyguardManager` live state + `KeyguardLockedStateListener` (API 33+) and `AconfigPackage.load(...)` / `AconfigStorageReadException` (API 36) probe.
- **UI Changes (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - `ui/enterprise/DeviceAdminAndBackupTab.kt`: Render the expanded `DevicePolicyManager` security posture, `RestrictionsManager` bundle/entries, `BackupManager` trigger/ancestral user, and `PersistentDataBlockManager` FRP status cards using `LabSectionCard` / `LabKeyValueRow` / `LabBooleanRow`.
  - `ui/enterprise/ImsTelephonyTab.kt`: Surface `ImsRcsSnapshot.supportedApiLevel` and `ImsMmTelSnapshot.supportedApiLevel`, and wire any new `ImsMmTelManager`/`ImsRcsManager` callbacks.
  - `ui/diagnostics/DeviceDnaScreen.kt`: Add a `"Flags & Keyguard"` `LabTab` (or `LabSectionCard` in `Overview`) wired to `KeyguardManager` live state/listener and `AconfigPackage` (API 36) flag reader.

### 6. Manifest / Permission Notes & Self-Audit
- **Report to Coordinator:** No mandatory new permissions required for read-only `DevicePolicyManager` / `RestrictionsManager` / `KeyguardManager` / `AconfigPackage` inspection (privileged calls catch `SecurityException` cleanly).
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain enterprise
  python3 Analyzer/ast_helper.py ui-gaps --domain diagnostics
  python3 Analyzer/ast_helper.py docs --missing --domain enterprise
  python3 Analyzer/ast_helper.py docs --missing --domain diagnostics
  python3 Analyzer/ast_helper.py object-gaps --domain enterprise
  python3 Analyzer/ast_helper.py object-gaps --domain diagnostics
  python3 Analyzer/ast_helper.py api-gaps --domain enterprise --no-write --top 30
  python3 Analyzer/ast_helper.py api-gaps --domain diagnostics --no-write --top 30
  ```
