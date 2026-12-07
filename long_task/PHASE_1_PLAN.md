# Phase 1 Master Execution Plan — Flagship Android 15/16, Identity, Security, AppSearch & Documents

**Target:** `minSdk = 24`, `compileSdk = 36` (`/home/jenil-sheth/Android/Sdk/platforms/android-36/android.jar`)
**Goal:** Close all remaining non-deprecated public API 36 depth across both existing `API_GAPS` classes and unexplored `SDK_DISCOVERY` packages, close all `OBJECT_GAPS` unused attributes, and **preserve 100.0% Compose UI reachability (`ui-gaps` = 0 unwired)** + **100% KDoc coverage (`docs --missing` = 0)** across all 5 Phase 1 domains (`platform36`, `identity`, `security`, `appsearch`, `documents`).

> **Already Completed Baseline:** `UI_GAPS` (100.0%, 0 unwired) and `docs --missing` (0 missing) are already complete across all 5 Phase 1 domains. All new/updated UI MUST follow [COMMON_UI_GUIDE.md](COMMON_UI_GUIDE.md) (`ui/common`).

---

## Global Rules for All 5 Subagents

1. **Strict Disjoint Boundary:** Each subagent may ONLY read/write inside its assigned `app-core/src/main/kotlin/com/example/droidsample/<domain>/` and `app-core/src/main/kotlin/com/example/droidsample/ui/<domain>/` directories.
2. **Forbidden Files:** NEVER edit `app-core/src/main/AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `ui/common/`, `theme/`, `Analyzer/`, `build.gradle.kts`, or any other domain's files. Do NOT run Gradle builds inside subagents.
3. **API Level & Public SDK Discipline:**
   - Guard all API 26–36 calls with `@RequiresApi(Build.VERSION_CODES.*)` and runtime `Build.VERSION.SDK_INT >= ...` checks (note: `Build.VERSION_CODES.BAKLAVA` / `36`, `VANILLA_ICE_CREAM` / `35`, `UPSIDE_DOWN_CAKE` / `34`, `TIRAMISU` / `33`, `S` / `31`, `R` / `30`, `Q` / `29`, `P` / `28`, `O` / `26`).
   - Use ONLY public APIs present in `android-36/android.jar` (never `@hide` or `@SystemApi`).
4. **Common UI, `OBJECT_GAPS`, KDoc & UI Wiring Discipline:**
   - Read [COMMON_UI_GUIDE.md](COMMON_UI_GUIDE.md) first and use `DroidLabScaffold`, `LabTabPage`, `LabSectionCard`, `LabCollapsibleSection`, `LabKeyValueRow`, `LabBooleanRow`, `LabMetricGrid`, `LabLogConsole`, `LabCodeBlock`, `LabActionRow`, `LabPermissionBanner`, and `LabFormatters` instead of custom boilerplate.
   - Every new/modified public class, enum, data class, interface, property, and `@Composable` function must have a KDoc docstring.
   - Every new helper/engine method must be reachable from the domain's `*Screen.kt`, and every property on domain models/snapshots returned to UI must be rendered (`OBJECT_GAPS` = 0).

---

## Subagent 1.1 — `platform36` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/platform36/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/platform36/`
- **Forbidden:** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, all other domains.

### 2. Existing Files, `UI_GAPS` & `docs --missing`
- **Existing Core Files (`platform36/`):**
  - `DeviceConfigAndLocaleLab.kt` (`DeviceConfigAndLocaleLab`)
  - `EmbeddedPhotoPickerBridge.kt` (`VisualMediaFilter`, `PhotoPickerCapabilities`, `EmbeddedPhotoPickerBridge`)
  - `HealthConnectLab.kt` (`HealthConnectLab`)
  - `Platform36ExtendedLab.kt` (`ExtendedGrammaticalGender`, `Platform36ExtendedLab`)
  - `Platform36Models.kt`
  - `PredictiveBackStateModel.kt`
- **Existing UI Files (`ui/platform36/`):**
  - `Platform36HealthScreen.kt` (`Platform36HealthScreen`)
  - `HealthConnectTab.kt` (`HealthConnectTab`, `SdkStatusBadge`, `MetricActionRow`)
  - `LocaleAndStartInfoTab.kt` (`LocaleAndStartInfoTab`, `StartupDiagnosticsItem`, `SupportBadge`)
  - `PhotoPickerTab.kt` (`PhotoPickerTab`, `GranularityBadge`)
  - `Platform36ExtendedTab.kt` (`Platform36ExtendedTab`, `StartInfoCardContent`, `InfoRow`, `ExtendedSupportBadge`)
  - `PredictiveBackTab.kt` (`PredictiveBackTab`, `PhaseBadge`, `TelemetryRow`)
- **Baseline Status:** `ui-gaps` = **100.0% (0 unwired / 32 funcs)**, `docs --missing` = **0 missing** — **preserve at 100%**.
- **`OBJECT_GAPS` to Close (1 class, 1 unused attribute):**
  - `ExtendedLocaleSnapshot`: render `isLocaleManagerSupported` via `LabBooleanRow` in `Platform36ExtendedTab.kt` / `LocaleAndStartInfoTab.kt`.

### 3. Class-by-Class `API_GAPS` Breakdown
Close all actionable non-deprecated, non-boilerplate methods & constants on:
- **`android.provider.MediaStore` (26m / 66o, currently 1.1%):**
  - *Methods:* `canManageMedia`, `createDeleteRequest`, `createFavoriteRequest`, `createTrashRequest`, `createWriteRequest`, `getDocumentUri`, `getExternalVolumeNames`, `getGeneration`, `getMediaUri`, `getOriginalMediaFormatFileDescriptor`, `getRecentExternalVolumeNames`, `getRedactedUri`, `getRequireOriginal`, `getVersion`, `getVolumeName`, `isCurrentCloudMediaProviderAuthority`, `isCurrentSystemGallery`, `isSupportedCloudMediaProviderAuthority`, `markIsFavoriteStatus`, `setIncludePending`, `setRequireOriginal`, `openAssetFileDescriptor`, `openFileDescriptor`, `openTypedAssetFileDescriptor`.
  - *Key Constants:* `ACTION_PICK_IMAGES`, `ACTION_PICK_IMAGES_SETTINGS`, `EXTRA_PICK_IMAGES_MAX`, `EXTRA_PICK_IMAGES_ACCENT_COLOR`, `EXTRA_PICK_IMAGES_IN_ORDER`, `EXTRA_PICK_IMAGES_LAUNCH_TAB`, `EXTRA_PICKER_PRE_SELECTION_URIS`, `PICK_IMAGES_TAB_ALBUMS`, `PICK_IMAGES_TAB_IMAGES`, `VOLUME_EXTERNAL`, `VOLUME_EXTERNAL_PRIMARY`, `VOLUME_INTERNAL`, `QUERY_ARG_LATEST_SELECTION_ONLY`, `QUERY_ARG_MATCH_FAVORITE`, `QUERY_ARG_MATCH_PENDING`, `QUERY_ARG_MATCH_TRASHED`, `MATCH_DEFAULT`, `MATCH_EXCLUDE`, `MATCH_INCLUDE`, `MATCH_ONLY`.
- **`android.content.res.Configuration` (15m / 75o, currently 8.2%):**
  - *Methods:* `compareTo`, `diff`, `generateDelta`, `getLayoutDirection`, `isLayoutSizeAtLeast`, `isNightModeActive`, `isScreenHdr`, `isScreenRound`, `isScreenWideColorGamut`, `needNewResources`, `setLayoutDirection`, `setLocale`, `setToDefaults`, `updateFrom`.
  - *Key Constants:* `COLOR_MODE_HDR_MASK/NO/YES/UNDEFINED`, `COLOR_MODE_WIDE_COLOR_GAMUT_MASK/NO/YES/UNDEFINED`, `ORIENTATION_LANDSCAPE/PORTRAIT/SQUARE/UNDEFINED`, `UI_MODE_NIGHT_MASK/NO/YES/UNDEFINED`, `UI_MODE_TYPE_NORMAL/CAR/DESK/TELEVISION/WATCH/VR_HEADSET/APPLIANCE`, `SCREENLAYOUT_SIZE_SMALL/NORMAL/LARGE/XLARGE/MASK`, `SCREENLAYOUT_ROUND_MASK/NO/YES`, `SCREENLAYOUT_LONG_MASK/NO/YES`, `SCREENLAYOUT_LAYOUTDIR_LTR/RTL/MASK`, `KEYBOARD_12KEY/NOKEYS/QWERTY`, `TOUCHSCREEN_FINGER/NOTOUCH/STYLUS`, `DENSITY_DPI_UNDEFINED`, `FONT_WEIGHT_ADJUSTMENT_UNDEFINED`.
- **`android.app.ActivityManager` (35m / 9o, currently 12.0%):**
  - *Methods:* `addStartInfoTimestamp`, `getHistoricalProcessExitReasons`, `getMemoryInfo`, `getMyMemoryState`, `getProcessMemoryInfo`, `getProcessesInErrorState`, `getRunningAppProcesses`, `getRunningServices`, `getAppTasks`, `getAppTaskThumbnailSize`, `getDeviceConfigurationInfo`, `getLauncherLargeIconDensity`, `getLauncherLargeIconSize`, `getLockTaskModeState`, `isActivityStartAllowedOnDisplay`, `isBackgroundRestricted`, `isInLockTaskMode`, `isLowMemoryKillReportSupported`, `isRunningInUserTestHarness`, `isUserAMonkey`, `setProcessStateSummary`.
  - *Constants:* `LOCK_TASK_MODE_LOCKED`, `LOCK_TASK_MODE_NONE`, `LOCK_TASK_MODE_PINNED`, `ACTION_REPORT_HEAP_LIMIT`, `RECENT_IGNORE_UNAVAILABLE`, `RECENT_WITH_EXCLUDED`.
- **`android.app.ApplicationStartInfo` (6m / 10o, currently 69.8%):**
  - *Methods:* `getDefiningUid`, `getIntent`, `getPackageUid`, `getPid`, `getRealUid`, `getStartComponent`.
  - *Constants:* `START_COMPONENT_ACTIVITY`, `START_COMPONENT_BROADCAST`, `START_COMPONENT_CONTENT_PROVIDER`, `START_COMPONENT_OTHER`, `START_COMPONENT_SERVICE`, `START_TIMESTAMP_INITIAL_RENDERTHREAD_FRAME`, `START_TIMESTAMP_RESERVED_RANGE_DEVELOPER`, `START_TIMESTAMP_RESERVED_RANGE_DEVELOPER_START`, `START_TIMESTAMP_RESERVED_RANGE_SYSTEM`, `START_TYPE_UNSET`.
- **`android.os.LocaleList` (9m, currently 30.8%):**
  - *Methods:* `getAdjustedDefault`, `getDefault`, `getFirstMatch`, `indexOf`, `isEmpty`, `isPseudoLocale`, `matchesLanguageAndScript`, `setDefault`, `toLanguageTags`.
- **`android.app.LocaleConfig` (2m / 2o, currently 55.6%):**
  - *Methods:* `fromContextIgnoringOverride`, `getDefaultLocale`.
  - *Constants:* `TAG_LOCALE`, `TAG_LOCALE_CONFIG`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.health.connect.*` (`@RequiresApi(34)` / `Build.VERSION_CODES.UPSIDE_DOWN_CAKE`, `ActivityIntensityRecord` at `@RequiresApi(36)`):**
   - `HealthConnectManager`: `readRecords(ReadRecordsRequest<T>, Executor, OutcomeReceiver)`, `insertRecords(List<Record>, Executor, OutcomeReceiver<InsertRecordsResponse, HealthConnectException>)`, `updateRecords(...)`, `deleteRecords(Class<Record>, TimeRangeFilter, ...)`, `deleteRecords(List<RecordIdFilter>, ...)`, `aggregate(AggregateRecordsRequest<T>, Executor, OutcomeReceiver<AggregateRecordsResponse<T>, HealthConnectException>)`, `aggregateGroupByDuration(...)`, `aggregateGroupByPeriod(...)`, `getChangeLogToken(ChangeLogTokenRequest, ...)`, `getChangeLogs(ChangeLogsRequest, ...)`. Constants: `ACTION_MANAGE_HEALTH_PERMISSIONS`, `CATEGORY_HEALTH_PERMISSIONS`.
   - `ReadRecordsRequestUsingFilters$Builder<T>(Class<T>)`: `addDataOrigins(DataOrigin)`, `setAscending(boolean)`, `setPageSize(int)`, `setPageToken(long)`, `setTimeRangeFilter(TimeRangeFilter)`, `build()`.
   - `AggregateRecordsRequest$Builder<T>(TimeRangeFilter)`: `addAggregationType(AggregationType<T>)`, `addDataOriginsFilter(DataOrigin)`, `build()`.
   - `TimeInstantRangeFilter$Builder()`: `setStartTime(Instant)`, `setEndTime(Instant)`, `build()`.
   - `ChangeLogTokenRequest$Builder()`: `addDataOriginFilter(DataOrigin)`, `addRecordType(Class<Record>)`, `build()`.
   - `ChangeLogsRequest$Builder(String token)`: `setPageSize(int)`, `build()`. `ChangeLogsResponse`: `getDeletedLogs()`, `getNextChangesToken()`, `getUpsertedRecords()`, `hasMorePages()`.
   - Datatypes & Units: `StepsRecord` (`STEPS_COUNT_TOTAL`, `getCount()`), `HeartRateRecord` (`BPM_AVG`, `BPM_MAX`, `BPM_MIN`, `HEART_MEASUREMENTS_COUNT`, `getSamples()`), `ActiveCaloriesBurnedRecord` (`ACTIVE_CALORIES_TOTAL`, `getEnergy()`), `ActivityIntensityRecord` (`ACTIVITY_INTENSITY_TYPE_MODERATE`, `ACTIVITY_INTENSITY_TYPE_VIGOROUS`, `DURATION_TOTAL`, `INTENSITY_MINUTES_TOTAL`, `MODERATE_DURATION_TOTAL`, `VIGOROUS_DURATION_TOTAL`, `getActivityIntensityType()`), `BloodGlucoseRecord` (`getLevel()`, `getMealType()`, `getRelationToMeal()`, `getSpecimenSource()`), `Energy` (`fromCalories(double)`, `getInCalories()`).
2. **`android.window.*` (`@RequiresApi(33)` / `34` / `36`):**
   - `OnBackInvokedDispatcher`: `PRIORITY_DEFAULT`, `PRIORITY_OVERLAY`, `PRIORITY_SYSTEM_NAVIGATION_OBSERVER`, `registerOnBackInvokedCallback(int, OnBackInvokedCallback)`, `unregisterOnBackInvokedCallback(OnBackInvokedCallback)`.
   - `OnBackInvokedCallback`: `onBackInvoked()`.
   - `OnBackAnimationCallback` (`@RequiresApi(34)`): `onBackStarted(BackEvent)`, `onBackProgressed(BackEvent)`, `onBackCancelled()`.
   - `BackEvent`: `EDGE_LEFT`, `EDGE_NONE`, `EDGE_RIGHT`, `getProgress()`, `getTouchX()`, `getTouchY()`, `getSwipeEdge()`, `getFrameTimeMillis()`.
   - `SystemOnBackInvokedCallbacks` (`@RequiresApi(36)`): `finishAndRemoveTaskCallback(Activity)`, `moveTaskToBackCallback(Activity)`.
   - `InputTransferToken` (`@RequiresApi(35)`): Parcelable token inspection.
3. **`android.widget.photopicker.*` (`@RequiresApi(35)` / `36`):**
   - `EmbeddedPhotoPickerProviderFactory.create(Context): EmbeddedPhotoPickerProvider`.
   - `EmbeddedPhotoPickerProvider.openSession(IBinder hostToken, int displayId, int width, int height, EmbeddedPhotoPickerFeatureInfo, Executor, EmbeddedPhotoPickerClient)`.
   - `EmbeddedPhotoPickerFeatureInfo$Builder`: `setAccentColor(long)`, `setMaxSelectionLimit(int)`, `setMimeTypes(List<String>)`, `setOrderedSelection(boolean)`, `setPreSelectedUris(List<Uri>)`, `setThemeNightMode(int)`, `build()`.
   - `EmbeddedPhotoPickerClient`: `onSessionOpened(EmbeddedPhotoPickerSession)`, `onSessionError(Throwable)`, `onUriPermissionGranted(List<Uri>)`, `onUriPermissionRevoked(List<Uri>)`, `onSelectionComplete()`.
   - `EmbeddedPhotoPickerSession`: `getSurfacePackage()`, `notifyResized(int, int)`, `notifyVisibilityChanged(boolean)`, `notifyConfigurationChanged(Configuration)`, `notifyPhotoPickerExpanded(boolean)`, `requestRevokeUriPermission(List<Uri>)`, `close()`.
4. **`android.app.jank.*` (`@RequiresApi(36)`):**
   - `AppJankStats(int uid, String widgetId, String navigationComponent, String widgetCategory, String widgetState, long totalFrameCount, long jankyFrameCount, RelativeFrameTimeHistogram)`: getters `getJankyFrameCount()`, `getTotalFrameCount()`, `getNavigationComponent()`, `getRelativeFrameTimeHistogram()`, `getUid()`, `getWidgetCategory()`, `getWidgetId()`, `getWidgetState()`.
   - Constants: `WIDGET_CATEGORY_ANIMATION/KEYBOARD/MEDIA/NAVIGATION/OTHER/SCROLL/UNSPECIFIED`, `WIDGET_STATE_ANIMATING/DRAGGING/FLINGING/NONE/PLAYBACK/PREDICTIVE_BACK/SCROLLING/SWIPING/TAPPING/UNSPECIFIED/ZOOMING`.
   - `RelativeFrameTimeHistogram()`: `addRelativeFrameTimeMillis(int)`, `getBucketCounters()`, `getBucketEndpointsMillis()`.

### 5. Exact Kotlin + Compose UI Plan
- **Core Files to Modify/Create:**
  - Modify `HealthConnectLab.kt`: Add platform `HealthConnectManager` (API 34+) methods for reading/inserting/aggregating `StepsRecord`, `HeartRateRecord`, `ActiveCaloriesBurnedRecord`, `ActivityIntensityRecord`, `BloodGlucoseRecord`, plus changelog token & incremental changelog polling.
  - Modify `PredictiveBackStateModel.kt`: Integrate `OnBackInvokedDispatcher`, `OnBackAnimationCallback`, `BackEvent` telemetry, `SystemOnBackInvokedCallbacks` (API 36), and `InputTransferToken` summary.
  - Modify `EmbeddedPhotoPickerBridge.kt`: Add `EmbeddedPhotoPickerProviderFactory`, `EmbeddedPhotoPickerFeatureInfo.Builder`, `EmbeddedPhotoPickerClient`/`Session` lifecycle controller, plus `MediaStore` volume/capabilities/request builders.
  - Modify `DeviceConfigAndLocaleLab.kt` & `Platform36ExtendedLab.kt`: Add `Configuration` deep delta/flags inspector, `LocaleList` match/pseudo-locale inspector, `LocaleConfig.fromContextIgnoringOverride`, `ActivityManager` process exit/memory/lock-task inspector, `ApplicationStartInfo` full getters + `addStartInfoTimestamp`, and new `AppJankStats` + `RelativeFrameTimeHistogram` tracker (`JankStatsLab.kt` or inside `Platform36ExtendedLab.kt`).
- **UI Files to Modify (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - `Platform36ExtendedTab.kt`: Surface `ExtendedLocaleSnapshot.isLocaleManagerSupported` (`LabBooleanRow`), and add interactive `LabSectionCard` / `LabCollapsibleSection` panels for **AppJankStats & Frame Histogram (API 36)**, **Configuration & LocaleList Deep Inspector**, and **ActivityManager Process/StartInfo Diagnostics** using `LabKeyValueRow`, `LabMetricGrid`, and `LabActionRow`.
  - `HealthConnectTab.kt`: Add **Platform HealthConnectManager (API 34–36)** section (aggregate steps/calories/intensity, changelog token/sync).
  - `PredictiveBackTab.kt`: Add `OnBackAnimationCallback` live `BackEvent` (`progress`, `touchX`, `touchY`, `swipeEdge`, `frameTimeMillis`) & `SystemOnBackInvokedCallbacks` controls.
  - `PhotoPickerTab.kt`: Add **Embedded Photo Picker (API 35+)** `EmbeddedPhotoPickerFeatureInfo` builder & `MediaStore` volume/query diagnostics card.

### 6. Manifest / Permission Notes & Self-Audit Commands
- **Coordinator Manifest Notes:** Add `<uses-permission android:name="android.permission.health.READ_STEPS" />`, `WRITE_STEPS`, `READ_HEART_RATE`, `READ_ACTIVE_CALORIES_BURNED`, `READ_BLOOD_GLUCOSE`, `READ_ACTIVITY_INTENSITY` (API 36), plus `<intent>` query for `android.health.connect.action.ACTION_MANAGE_HEALTH_PERMISSIONS` if needed.
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain platform36
  python3 Analyzer/ast_helper.py docs --missing --domain platform36
  python3 Analyzer/ast_helper.py object-gaps --domain platform36
  python3 Analyzer/ast_helper.py api-gaps --domain platform36 --no-write --top 50
  ```

---

## Subagent 1.2 — `identity` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/identity/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/identity/`
- **Forbidden:** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, all other domains.

### 2. Existing Files, `UI_GAPS` & `docs --missing`
- **Existing Core Files (`identity/`):**
  - `AutofillDiagnosticsHelper.kt` (`AutofillDiagnosticsHelper`)
  - `ClipboardSecurityManager.kt` (`ClipboardSecurityManager`)
  - `IdentityModels.kt` (`CredentialResult`, `AutofillStatusReport`, `ClipboardEntrySnapshot`)
  - `PasskeyCredentialEngine.kt` (`PasskeyCredentialEngine`)
- **Existing UI Files (`ui/identity/`):**
  - `IdentityPasskeysScreen.kt` (`IdentityTab`, `IdentityPasskeysScreen`, `StatusRow`)
  - `PasskeysTab.kt` (`PasskeysTab`, `CredentialResultCard`)
  - `AutofillTab.kt` (`AutofillTab`, `AutofillSupportedContent`)
  - `ClipboardTab.kt` (`ClipboardTab`, `ClipboardSnapshotCard`)
- **UI Gaps:** Currently `100.0% (0 unwired)` — **must remain 100.0%**.
- **Missing KDocs:** Currently `0 missing` — **must remain 0 missing**.
- **`OBJECT_GAPS`:** Currently `0 unused` (`100%` covered) — **must remain 0 unused**.

### 3. Class-by-Class `API_GAPS` Breakdown
- **`android.view.autofill.AutofillManager` (17m / 5o, currently 24.1%):**
  - *Methods:* `disableAutofillServices`, `getAvailableFieldClassificationAlgorithms`, `getDefaultFieldClassificationAlgorithm`, `getNextAutofillId`, `getUserData`, `getUserDataId`, `isFieldClassificationEnabled`, `notifyValueChanged`, `notifyViewClicked`, `notifyViewEntered`, `notifyViewExited`, `notifyViewVisibilityChanged`, `notifyVirtualViewsReady`, `registerCallback`, `setUserData`, `showAutofillDialog`, `unregisterCallback`.
  - *Constants:* `EXTRA_ASSIST_STRUCTURE`, `EXTRA_AUTHENTICATION_RESULT`, `EXTRA_AUTHENTICATION_RESULT_EPHEMERAL_DATASET`, `EXTRA_CLIENT_STATE`, `EXTRA_INLINE_SUGGESTIONS_REQUEST`.
- **`android.content.ClipDescription` (7m / 9o, currently 27.3%):**
  - *Methods:* `compareMimeTypes`, `filterMimeTypes`, `getClassificationStatus`, `getConfidenceScore`, `getLabel`, `hasMimeType`, `isStyledText`.
  - *Constants:* `CLASSIFICATION_COMPLETE`, `CLASSIFICATION_NOT_COMPLETE`, `CLASSIFICATION_NOT_PERFORMED`, `EXTRA_IS_REMOTE_DEVICE`, `MIMETYPE_TEXT_HTML`, `MIMETYPE_TEXT_INTENT`, `MIMETYPE_TEXT_PLAIN`, `MIMETYPE_TEXT_URILIST`, `MIMETYPE_UNKNOWN`.
- **`android.content.ClipData` (4m, currently 55.6%):**
  - *Methods:* `addItem`, `newHtmlText`, `newIntent`, `newRawUri`.
- **`android.content.ClipboardManager` (2m, currently 80.0%):**
  - *Methods:* `hasPrimaryClip`, `hasText`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.credentials.*` (`@RequiresApi(34)` / `Build.VERSION_CODES.UPSIDE_DOWN_CAKE`):**
   - `CredentialManager`: `createCredential(Context, CreateCredentialRequest, CancellationSignal, Executor, OutcomeReceiver<CreateCredentialResponse, CreateCredentialException>)`, `getCredential(Context, GetCredentialRequest, ...)`, `getCredential(Context, PrepareGetCredentialResponse.PendingGetCredentialHandle, ...)`, `prepareGetCredential(GetCredentialRequest, CancellationSignal, Executor, OutcomeReceiver<PrepareGetCredentialResponse, GetCredentialException>)`, `clearCredentialState(ClearCredentialStateRequest, ...)`, `isEnabledCredentialProviderService(ComponentName)`, `registerCredentialDescription(RegisterCredentialDescriptionRequest)`, `unregisterCredentialDescription(UnregisterCredentialDescriptionRequest)`.
   - `CreateCredentialRequest$Builder(String type, Bundle credentialData, Bundle candidateQueryData)`: `setAlwaysSendAppInfoToProvider(boolean)`, `setIsSystemProviderRequired(boolean)`, `setOrigin(String)`, `build()`.
   - `GetCredentialRequest$Builder(Bundle data)`: `addCredentialOption(CredentialOption)`, `setAlwaysSendAppInfoToProvider(boolean)`, `setCredentialOptions(List<CredentialOption>)`, `setOrigin(String)`, `build()`.
   - `CredentialOption$Builder(String type, Bundle retrievalData, Bundle candidateQueryData)`: `addAllowedProvider(ComponentName)`, `setAllowedProviders(Set<ComponentName>)`, `setIsSystemProviderRequired(boolean)`, `build()`.
   - `PrepareGetCredentialResponse`: `getPendingGetCredentialHandle()`, `hasAuthenticationResults()`, `hasCredentialResults(String)`, `hasRemoteResults()`.
   - `ClearCredentialStateRequest(Bundle)`, `Credential(String type, Bundle data)` (`TYPE_PASSWORD_CREDENTIAL`).
2. **`android.service.credentials.*` (`@RequiresApi(34)`):**
   - `CredentialProviderService`: `onBeginCreateCredential(BeginCreateCredentialRequest, CancellationSignal, OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>)`, `onBeginGetCredential(BeginGetCredentialRequest, CancellationSignal, OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>)`, `onClearCredentialState(ClearCredentialStateRequest, CancellationSignal, OutcomeReceiver<Void, ClearCredentialStateException>)`. Constants: `SERVICE_INTERFACE`, `SERVICE_META_DATA`.
   - `BeginCreateCredentialRequest` (`getCallingAppInfo()`, `getData()`, `getType()`), `BeginGetCredentialRequest` (`getBeginGetCredentialOptions()`, `getCallingAppInfo()`), `BeginGetCredentialOption(String id, String type, Bundle candidateQueryData)`, `Action(Slice)`, `CreateEntry(Slice)`, `CredentialEntry(BeginGetCredentialOption, Slice)`.
3. **`android.service.autofill.*` & `android.widget.inline.*` (`@RequiresApi(26)` / `30` / `33`):**
   - `AutofillService`: `onFillRequest(FillRequest, CancellationSignal, FillCallback)`, `onSaveRequest(SaveRequest, SaveCallback)`, `onConnected()`, `onDisconnected()`, `getFillEventHistory()`, `onSavedDatasetsInfoRequest(SavedDatasetsInfoCallback)`, `onSessionDestroyed(FillEventHistory)`.
   - `FillRequest`: `FLAG_COMPATIBILITY_MODE_REQUEST`, `FLAG_MANUAL_REQUEST`, `FLAG_SUPPORTS_FILL_DIALOG`, `getClientState()`, `getFillContexts()`, `getFlags()`, `getHints()`, `getId()`, `getInlineSuggestionsRequest()`.
   - `FillResponse$Builder`: `addDataset(Dataset)`, `setSaveInfo(SaveInfo)`, `setClientState(Bundle)`, `setFlags(int)`, `setIgnoredIds(AutofillId...)`, `setFieldClassificationIds(AutofillId...)`, `setFillDialogTriggerIds(AutofillId...)`, `setUserData(UserData)`, `build()`.
   - `Dataset$Builder`: `setField(AutofillId, Field)`, `setValue(AutofillId, AutofillValue, RemoteViews, InlinePresentation)`, `setId(String)`, `setInlinePresentation(InlinePresentation)`, `build()`.
   - `SaveInfo$Builder(int type, AutofillId[] requiredIds)`: `setDescription(CharSequence)`, `setCustomDescription(CustomDescription)`, `setFlags(int)`, `setOptionalIds(AutofillId[])`, `setNegativeAction(int, IntentSender)`, `setPositiveAction(int)`, `setTriggerId(AutofillId)`, `build()`.
   - `InlinePresentation(Slice, InlinePresentationSpec, boolean isPinned)`, `InlinePresentationSpec$Builder(Size minSize, Size maxSize)` (`setStyle(Bundle)`, `build()`), `InlineContentView` (`getSurfaceControl()`, `isZOrderedOnTop()`, `setZOrderedOnTop(boolean)`, `setClipBounds(Rect)`).
4. **`android.accounts.*` (API 24+):**
   - `AccountManager.get(Context)`: `getAccounts()`, `getAccountsByType(String)`, `getAuthenticatorTypes()`, `getAccountsByTypeForPackage(String, String)`, `getAccountVisibility(Account, String)`, `peekAuthToken(Account, String)`, `addOnAccountsUpdatedListener(...)`, `removeOnAccountsUpdatedListener(...)`, `newChooseAccountIntent(...)`.
   - `Account(String name, String type)`, `AuthenticatorDescription` (`type`, `packageName`, `labelId`, `iconId`, `customTokens`).

### 5. Exact Kotlin + Compose UI Plan
- **Core Files to Modify/Create:**
  - Modify `PasskeyCredentialEngine.kt`: Add platform `android.credentials.CredentialManager` (API 34+) `prepareGetCredential`, `createCredential`, `getCredential`, `clearCredentialState`, and `isEnabledCredentialProviderService` flows alongside Jetpack `androidx.credentials`.
  - Create `AppCredentialProviderService.kt` (`@RequiresApi(34)`): Concrete `CredentialProviderService` subclass + request/response inspector helper.
  - Modify `AutofillDiagnosticsHelper.kt`: Close all 17 missing methods / 5 options on `AutofillManager` (`registerCallback`/`unregisterCallback`, `getNextAutofillId`, `getAvailableFieldClassificationAlgorithms`, `getDefaultFieldClassificationAlgorithm`, `isFieldClassificationEnabled`, `notifyViewEntered/Exited/Clicked/ValueChanged`, `showAutofillDialog`, `disableAutofillServices`).
  - Create `AppAutofillService.kt` (`@RequiresApi(26)`): Concrete `AutofillService` implementing `onFillRequest` (with `Dataset`, `SaveInfo`, `InlinePresentation`/`InlinePresentationSpec` on API 30+) and `onSaveRequest`.
  - Modify `ClipboardSecurityManager.kt`: Add `ClipDescription.getClassificationStatus`, `getConfidenceScore`, `isStyledText`, `filterMimeTypes`, `compareMimeTypes`, `hasMimeType`, `ClipData.newHtmlText`, `newIntent`, `newRawUri`, `addItem`, `ClipboardManager.hasPrimaryClip`, `hasText`.
  - Create `AccountDirectoryLab.kt`: Wraps `AccountManager`, `Account`, `AuthenticatorDescription` inspection & account picker intent builder.
- **UI Files to Modify/Create (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - `IdentityPasskeysScreen.kt`: Add `ACCOUNTS` tab to `IdentityTab` enum (4 tabs total: Passkeys, Autofill, Clipboard, Accounts) using `DroidLabScaffold`.
  - `PasskeysTab.kt`: Add **Platform `android.credentials.CredentialManager` (API 34+)** `LabSectionCard` (`prepareGetCredential` pre-flight check, `clearCredentialState`, `CredentialProviderService` status).
  - `AutofillTab.kt`: Wire all new `AutofillManager` diagnostics (`AutofillCallback` live events via `LabLogConsole`, field classification algorithms, `showAutofillDialog`, `getNextAutofillId`, `AppAutofillService` status).
  - `ClipboardTab.kt`: Add `ClipData` format builders (HTML/Intent/RawUri) and `ClipDescription` classification/confidence/MIME filter inspector using `LabKeyValueRow` / `LabActionRow`.
  - Create `AccountsTab.kt`: Interactive `LabTabPage` UI for `AccountDirectoryLab` (authenticators list, accounts by type, visibility, choose-account intent).

### 6. Manifest / Permission Notes & Self-Audit Commands
- **Coordinator Manifest Notes:**
  - Register `AppAutofillService` (`android.permission.BIND_AUTOFILL_SERVICE`, intent-filter `android.service.autofill.AutofillService`).
  - Register `AppCredentialProviderService` (`android.permission.BIND_CREDENTIAL_PROVIDER_SERVICE`, intent-filter `android.service.credentials.CredentialProviderService`).
  - Add `<uses-permission android:name="android.permission.GET_ACCOUNTS" />` if needed for legacy account listing.
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain identity
  python3 Analyzer/ast_helper.py docs --missing --domain identity
  python3 Analyzer/ast_helper.py object-gaps --domain identity
  python3 Analyzer/ast_helper.py api-gaps --domain identity --no-write --top 50
  ```

---

## Subagent 1.3 — `security` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/security/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/security/`
- **Forbidden:** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, all other domains.

### 2. Existing Files, `UI_GAPS` & `docs --missing`
- **Existing Core Files (`security/`):**
  - `AndroidKeystoreEngine.kt` (`AndroidKeystoreEngine`)
  - `BiometricCryptoEngine.kt` (`BiometricCryptoEngine`)
  - `SecureDigestAndCipherLab.kt` (`SecureDigestAndCipherLab`)
  - `SecurityModels.kt` (`KeyAlgorithm`, `KeystoreKeyMetadata`, `EncryptedPayload`, `BiometricAuthOutcome`, `BiometricAvailability`, `AttestationCertificateInfo`)
- **Existing UI Files (`ui/security/`):**
  - `SecurityKeystoreScreen.kt` (`SecurityTab`, `SecurityKeystoreScreen`)
  - `KeystoreTab.kt` (`KeystoreTab`, `KeyInfoRow`)
  - `BiometricCryptoTab.kt` (`BiometricCryptoTab`)
  - `DigestAttestationTab.kt` (`DigestAttestationTab`, `AttestationCertCard`)
- **UI Gaps:** Currently `100.0% (0 unwired)` — **must remain 100.0%**.
- **Missing KDocs:** Currently `0 missing` — **must remain 0 missing**.
- **`OBJECT_GAPS` to Close (1 class, 1 unused attribute):**
  - `BiometricAvailability`: render `authenticators` via `LabKeyValueRow` in `BiometricCryptoTab.kt`.

### 3. Class-by-Class `API_GAPS` Breakdown
- **`android.security.keystore.KeyGenParameterSpec` (28m, currently 12.5%):**
  - *Methods:* `getAlgorithmParameterSpec`, `getAttestKeyAlias`, `getAttestationChallenge`, `getBlockModes`, `getCertificateNotAfter`, `getCertificateNotBefore`, `getCertificateSerialNumber`, `getCertificateSubject`, `getDigests`, `getEncryptionPaddings`, `getKeyValidityForConsumptionEnd`, `getKeyValidityForOriginationEnd`, `getKeyValidityStart`, `getKeystoreAlias`, `getMaxUsageCount`, `getMgf1Digests`, `getSignaturePaddings`, `getUserAuthenticationType`, `isDevicePropertiesAttestationIncluded`, `isDigestsSpecified`, `isInvalidatedByBiometricEnrollment`, `isMgf1DigestsSpecified`, `isRandomizedEncryptionRequired`, `isStrongBoxBacked`, `isUnlockedDeviceRequired`, `isUserAuthenticationValidWhileOnBody`, `isUserConfirmationRequired`, `isUserPresenceRequired`.
- **`android.security.keystore.KeyGenParameterSpec$Builder` (18m, currently 40.0%):**
  - *Methods:* `setAttestKeyAlias`, `setCertificateNotAfter`, `setCertificateNotBefore`, `setCertificateSerialNumber`, `setCertificateSubject`, `setDevicePropertiesAttestationIncluded`, `setInvalidatedByBiometricEnrollment`, `setKeyValidityEnd`, `setKeyValidityForConsumptionEnd`, `setKeyValidityForOriginationEnd`, `setKeyValidityStart`, `setMaxUsageCount`, `setMgf1Digests`, `setRandomizedEncryptionRequired`, `setUnlockedDeviceRequired`, `setUserAuthenticationValidWhileOnBody`, `setUserConfirmationRequired`, `setUserPresenceRequired`.
- **`android.security.keystore.KeyInfo` (16m, currently 27.3%):**
  - *Methods:* `getBlockModes`, `getDigests`, `getEncryptionPaddings`, `getKeyValidityForConsumptionEnd`, `getKeyValidityForOriginationEnd`, `getKeyValidityStart`, `getKeystoreAlias`, `getOrigin`, `getRemainingUsageCount`, `getSignaturePaddings`, `getUserAuthenticationType`, `isInvalidatedByBiometricEnrollment`, `isTrustedUserPresenceRequired`, `isUserAuthenticationRequirementEnforcedBySecureHardware`, `isUserAuthenticationValidWhileOnBody`, `isUserConfirmationRequired`.
- **`android.security.keystore.KeyProperties` (0m / 21o, currently 53.3%):**
  - *Constants:* `BLOCK_MODE_CBC`, `BLOCK_MODE_CTR`, `BLOCK_MODE_ECB`, `DIGEST_MD5`, `DIGEST_NONE`, `DIGEST_SHA1`, `DIGEST_SHA224`, `DIGEST_SHA384`, `ENCRYPTION_PADDING_PKCS7`, `KEY_ALGORITHM_3DES`, `KEY_ALGORITHM_HMAC_SHA1/224/256/384/512`, `ORIGIN_GENERATED/IMPORTED/SECURELY_IMPORTED/UNKNOWN`, `SECURITY_LEVEL_UNKNOWN`, `UNRESTRICTED_USAGE_COUNT`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.hardware.biometrics.*` (`@RequiresApi(29)` / `35` / `36`):**
   - `BiometricManager`: `canAuthenticate()`, `canAuthenticate(int)`, `getLastAuthenticationTime(int)` (API 35), `getStrings(int)` (API 31). Constants: `BIOMETRIC_SUCCESS`, `BIOMETRIC_ERROR_HW_UNAVAILABLE`, `BIOMETRIC_ERROR_IDENTITY_CHECK_NOT_ACTIVE` (API 36), `BIOMETRIC_ERROR_NONE_ENROLLED`, `BIOMETRIC_ERROR_NOT_ENABLED_FOR_APPS`, `BIOMETRIC_ERROR_NO_HARDWARE`, `BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED`, `BIOMETRIC_NO_AUTHENTICATION`.
   - `BiometricPrompt$Builder(Context)`: `setAllowedAuthenticators(int)`, `setConfirmationRequired(boolean)`, `setContentView(PromptContentView)` (API 35), `setDescription(CharSequence)`, `setLogoBitmap(Bitmap)`, `setLogoDescription(String)`, `setLogoRes(int)` (API 35), `setNegativeButton(CharSequence, Executor, OnClickListener)`, `setSubtitle(CharSequence)`, `setTitle(CharSequence)`, `build()`.
   - `PromptContentItemBulletedText(String)`, `PromptContentItemPlainText(String)` (API 35).
   - `PromptVerticalListContentView$Builder()` (`@RequiresApi(35)`): `addListItem(PromptContentItem)`, `addListItem(PromptContentItem, int)`, `setDescription(String)`, `build()`, plus `getMaxEachItemCharacterNumber()`, `getMaxItemCount()`.
   - `PromptContentViewWithMoreOptionsButton$Builder()` (`@RequiresApi(35)`): `setDescription(String)`, `setMoreOptionsButtonListener(Executor, OnClickListener)`, `build()`.
2. **`android.security.advancedprotection.*` (`@RequiresApi(36)`):**
   - `AdvancedProtectionManager`: `isAdvancedProtectionEnabled()`, `registerAdvancedProtectionCallback(Executor, AdvancedProtectionManager.Callback)`, `unregisterAdvancedProtectionCallback(AdvancedProtectionManager.Callback)`.
   - `AdvancedProtectionManager$Callback`: `onAdvancedProtectionChanged(boolean)`.
3. **`android.devicelock.*` (`@RequiresApi(34)`):**
   - `DeviceLockManager`: `getDeviceId(Executor, OutcomeReceiver<DeviceId, Exception>)`, `getKioskApps(Executor, OutcomeReceiver<Map<Integer, String>, Exception>)`, `isDeviceLocked(Executor, OutcomeReceiver<Boolean, Exception>)`, `lockDevice(...)`, `unlockDevice(...)`. Constant: `DEVICE_LOCK_ROLE_FINANCING`.
   - `DeviceId`: `DEVICE_ID_TYPE_IMEI`, `DEVICE_ID_TYPE_MEID`, `getId()`, `getType()`.
4. **`android.security.*` (`@RequiresApi(28)` / `30`):**
   - `ConfirmationPrompt$Builder(Context)` (`@RequiresApi(28)`): `setPromptText(CharSequence)`, `setExtraData(byte[])`, `build()`. `ConfirmationPrompt.isSupported(Context)`, `presentPrompt(Executor, ConfirmationCallback)`, `cancelPrompt()`.
   - `ConfirmationCallback`: `onConfirmed(byte[])`, `onDismissed()`, `onCanceled()`, `onError(Throwable)`.
   - `AttestedKeyPair(KeyPair, List<Certificate>)` (`@RequiresApi(28)`): `getAttestationRecord()`, `getKeyPair()`.
   - `FileIntegrityManager` (`@RequiresApi(30)`): `isApkVeritySupported()`, `isAppSourceCertificateTrusted(X509Certificate)`.
5. **`android.security.identity.*` (`@RequiresApi(30)`):**
   - `IdentityCredentialStore`: `getInstance(Context)`, `getDirectAccessInstance(Context)`, `getSupportedDocTypes()`, `createCredential(String, String)`, `getCredentialByName(String, int)`, `deleteCredentialByName(String)`, `createPresentationSession(int)`. Constant: `CIPHERSUITE_ECDHE_HKDF_ECDSA_WITH_AES_256_GCM_SHA256`.
   - `AccessControlProfile$Builder(AccessControlProfileId)`: `setReaderCertificate(X509Certificate)`, `setUserAuthenticationRequired(boolean)`, `setUserAuthenticationTimeout(long)`, `build()`.
   - `CredentialDataRequest$Builder()`: `setDeviceSignedEntriesToRequest(...)`, `setIssuerSignedEntriesToRequest(...)`, `setRequestMessage(byte[])`, `setReaderSignature(byte[])`, `setAllowUsingExhaustedKeys(boolean)`, `setAllowUsingExpiredKeys(boolean)`, `setIncrementUseCount(boolean)`, `build()`.
6. **`android.service.quickaccesswallet.*` (`@RequiresApi(30)`):**
   - `QuickAccessWalletService`: `onWalletCardsRequested(GetWalletCardsRequest, GetWalletCardsCallback)`, `onWalletCardSelected(SelectWalletCardRequest)`, `onWalletDismissed()`, `sendWalletServiceEvent(WalletServiceEvent)`, `getTargetActivityPendingIntent()`, `getGestureTargetActivityPendingIntent()`.
   - `WalletCard$Builder(String cardId, int cardType, Icon cardImage, CharSequence contentDesc, PendingIntent)`: `setCardIcon(Icon)`, `setCardLabel(CharSequence)`, `setCardLocations(List<Location>)`, `setNonPaymentCardSecondaryImage(Icon)`, `build()`. Constants: `CARD_TYPE_PAYMENT`, `CARD_TYPE_NON_PAYMENT`, `CARD_TYPE_UNKNOWN`.
7. **`android.crypto.hpke.*` (`@RequiresApi(35)`):**
   - `HpkeSpi`: `engineInitSender(...)`, `engineInitSenderWithSeed(...)`, `engineInitRecipient(...)`, `engineSeal(byte[], byte[])`, `engineOpen(byte[], byte[])`, `engineExport(int, byte[])`, `getEncapsulated()`.
   - `XdhKeySpec(byte[])`: `getFormat()`, `getKey()`.

### 5. Exact Kotlin + Compose UI Plan
- **Core Files to Modify/Create:**
  - Modify `AndroidKeystoreEngine.kt` & `SecurityModels.kt`: Expose all remaining `KeyGenParameterSpec` / `$Builder`, `KeyInfo`, and `KeyProperties` options (usage counts, validity dates, MGF1 digests, unlocked-device-required, user confirmation/presence, device properties attestation).
  - Modify `BiometricCryptoEngine.kt`: Add platform `android.hardware.biometrics.BiometricManager` (`getLastAuthenticationTime`, `getStrings`, `BIOMETRIC_ERROR_IDENTITY_CHECK_NOT_ACTIVE`) and `BiometricPrompt` with `PromptVerticalListContentView` / `PromptContentViewWithMoreOptionsButton` (API 35+).
  - Create `PlatformSecurityLab.kt`: Covers `AdvancedProtectionManager` (API 36), `DeviceLockManager` (API 34+), `ConfirmationPrompt` (API 28+), `FileIntegrityManager` (API 30+), `IdentityCredentialStore` (API 30+), and `HpkeSpi` / `XdhKeySpec` (API 35+) probe.
  - Create `AppQuickAccessWalletService.kt` (`@RequiresApi(30)`): `QuickAccessWalletService` implementation + `WalletCard` preview builder.
- **UI Files to Modify/Create (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - `SecurityKeystoreScreen.kt`: Add `PLATFORM_SECURITY` tab to `SecurityTab` enum (4 tabs: Keystore, Biometric, Digest/Attestation, Platform Security) using `DroidLabScaffold`.
  - `KeystoreTab.kt`: Expand key generator options & `KeyInfo` inspection rows using `LabSwitchRow` / `LabKeyValueRow` / `LabBooleanRow` to display all new `KeyGenParameterSpec` / `KeyInfo` fields.
  - `BiometricCryptoTab.kt`: Surface `BiometricAvailability.authenticators`, and add platform `BiometricPrompt` with `PromptContentView` (bulleted/plain items, more-options button) & `getLastAuthenticationTime` `LabStatusBadge`.
  - Create `PlatformSecurityTab.kt`: `LabTabPage` with `LabSectionCard`s for **Advanced Protection (API 36)**, **Device Lock (API 34+)**, **Protected ConfirmationPrompt (API 28+)**, **IdentityCredentialStore & FileIntegrity**, **QuickAccessWallet Card Builder**, and **HPKE (API 35+) Probe**.

### 6. Manifest / Permission Notes & Self-Audit Commands
- **Coordinator Manifest Notes:**
  - Register `AppQuickAccessWalletService` (`android.permission.BIND_QUICK_ACCESS_WALLET_SERVICE`, intent-filter `android.service.quickaccesswallet.QuickAccessWalletService`).
  - Add `<uses-permission android:name="android.permission.QUERY_ADVANCED_PROTECTION_MODE" />` (if required on API 36).
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain security
  python3 Analyzer/ast_helper.py docs --missing --domain security
  python3 Analyzer/ast_helper.py object-gaps --domain security
  python3 Analyzer/ast_helper.py api-gaps --domain security --no-write --top 50
  ```

---

## Subagent 1.4 — `appsearch` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/appsearch/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/appsearch/`
- **Forbidden:** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, all other domains.

### 2. Existing Files, `UI_GAPS` & `docs --missing`
- **Existing Core Files (`appsearch/`):**
  - `AppSearchAiManager.kt` (`TermMatchOption`, `RankingStrategyOption`, `SortOrderOption`, `GroupingOption`, `IndexedNoteItem`, `AppSearchStorageSnapshot`, `AppFunctionStateSnapshot`, `ContentCaptureSnapshot`, `AppSearchAiManager`)
- **Existing UI Files (`ui/appsearch/`):**
  - `AppSearchAiScreen.kt` (`AppSearchAiTab`, `AppSearchAiScreen`)
  - `AppSearchTab.kt` (`AppSearchTab`)
  - `AppFunctionsAndCaptureTab.kt` (`AppFunctionsAndCaptureTab`, `ContentCaptureDetails`)
- **Baseline Status:** `ui-gaps` = **100.0% (0 unwired / 21 funcs)**, `docs --missing` = **0 missing** — **preserve at 100%**.
- **`OBJECT_GAPS` to Close (1 class, 2 unused attributes):**
  - `AppFunctionStateSnapshot`: render `stateCode` and `lastExecutionResult` via `LabKeyValueRow` / `LabCodeBlock` in `AppFunctionsAndCaptureTab.kt`.

### 3. Class-by-Class `API_GAPS` Breakdown
- **`android.app.appsearch.SearchSpec` & `SearchSpec$Builder` (31m/7o + 33m):**
  - *Builder Methods:* `addEmbeddingParameters`, `addFilterDocumentIds`, `addFilterPackageNames`, `addFilterProperties`, `addFilterPropertyPaths`, `addInformationalRankingExpressions`, `addProjection`, `addProjectionPaths`, `addSearchStringParameters`, `clear*`, `setDefaultEmbeddingSearchMetricType`, `setJoinSpec`, `setListFilterHasPropertyFunctionEnabled`, `setListFilterMatchScoreExpressionFunctionEnabled`, `setListFilterQueryLanguageEnabled`, `setNumericSearchEnabled`, `setPropertyWeightPaths`, `setPropertyWeights`, `setScorablePropertyRankingEnabled`, `setSearchSourceLogTag`, `setVerbatimSearchEnabled`.
  - *Constants:* `EMBEDDING_SEARCH_METRIC_TYPE_DEFAULT`, `PROJECTION_SCHEMA_TYPE_WILDCARD`, `RANKING_STRATEGY_ADVANCED_RANKING_EXPRESSION`, `RANKING_STRATEGY_JOIN_AGGREGATE_SCORE`, `RANKING_STRATEGY_SYSTEM_USAGE_COUNT`, `RANKING_STRATEGY_SYSTEM_USAGE_LAST_USED_TIMESTAMP`, `SCHEMA_TYPE_WILDCARD`.
  - *Getters:* All corresponding `get*` and `is*` inspection methods on `SearchSpec`.
- **`android.app.appsearch.GenericDocument` & `$Builder` (18m + 8m):**
  - *Methods:* `getMaxIndexedProperties`, `getProperty`, `getPropertyBlobHandle`, `getPropertyBlobHandleArray`, `getPropertyBoolean`, `getPropertyBooleanArray`, `getPropertyBytes`, `getPropertyBytesArray`, `getPropertyDocument`, `getPropertyDocumentArray`, `getPropertyDouble`, `getPropertyDoubleArray`, `getPropertyEmbedding`, `getPropertyEmbeddingArray`, `getPropertyLong`, `getPropertyLongArray`, `getPropertyStringArray`, `getTtlMillis`.
  - *Builder:* `clearProperty`, `setPropertyBlobHandle`, `setPropertyBoolean`, `setPropertyBytes`, `setPropertyDocument`, `setPropertyDouble`, `setPropertyEmbedding`, `setTtlMillis`.
- **`android.app.appsearch.SetSchemaRequest` & `$Builder` (7m/6o + 11m), `GetSchemaResponse` & `$Builder` (5m + 12m):**
  - *Methods:* `getMigrators`, `getPubliclyVisibleSchemas`, `getRequiredPermissionsForSchemaTypeVisibility`, `getSchemasNotDisplayedBySystem`, `getSchemasVisibleToConfigs`, `getSchemasVisibleToPackages`, `isForceOverride`, `setMigrator`, `setPubliclyVisibleSchema`, `setSchemaTypeDisplayedBySystem`, `setSchemaTypeVisibilityForPackage`, `addRequiredPermissionsForSchemaTypeVisibility`, `addSchemaTypeVisibleToConfig`.
  - *Constants:* `READ_ASSISTANT_APP_SEARCH_DATA`, `READ_CALENDAR`, `READ_CONTACTS`, `READ_EXTERNAL_STORAGE`, `READ_HOME_APP_SEARCH_DATA`, `READ_SMS`.
- **`android.app.appsearch.SearchSuggestionSpec` & `$Builder` (7m/3o + 4m):**
  - *Methods:* `addFilterDocumentIds`, `addFilterProperties`, `addFilterPropertyPaths`, `addSearchStringParameters`, `getFilterDocumentIds`, `getFilterNamespaces`, `getFilterProperties`, `getFilterSchemas`, `getMaximumResultCount`, `getRankingStrategy`, `getSearchStringParameters`.
  - *Constants:* `SUGGESTION_RANKING_STRATEGY_DOCUMENT_COUNT`, `SUGGESTION_RANKING_STRATEGY_NONE`, `SUGGESTION_RANKING_STRATEGY_TERM_FREQUENCY`.
- **`android.app.appsearch.AppSearchSession` (5m), `GlobalSearchSession` (4m), `StorageInfo` (2m), `SearchResult` (5m):**
  - *Blob APIs (API 36):* `commitBlob`, `openBlobForRead`, `openBlobForWrite`, `removeBlob`, `setBlobVisibility`, `StorageInfo.getBlobsCount()`, `getBlobsSizeBytes()`.
  - *GlobalSearchSession:* `openBlobForRead`, `registerObserverCallback`, `unregisterObserverCallback`, `reportSystemUsage`.
  - *SearchResult:* `getDatabaseName`, `getInformationalRankingSignals`, `getJoinedResults`, `getPackageName`, `getParentTypeMap`.
- **`android.app.appsearch.AppSearchManager` (1m):** `createEnterpriseGlobalSearchSession`.
- **`android.app.appfunctions.*` (`AppFunctionException` 2m/12o, `ExecuteAppFunctionRequest` 4m, `ExecuteAppFunctionResponse` 1m/1o):**
  - `getErrorCategory()`, `getExtras()`, `ERROR_CATEGORY_*`, `ERROR_*`, `getFunctionIdentifier()`, `getParameters()`, `getTargetPackageName()`, `PROPERTY_RETURN_VALUE`.
- **`android.view.contentcapture.*` (`ContentCaptureManager` 1m, `DataRemovalRequest` 3m/1o):**
  - `ContentCaptureManager.shareData`, `DataRemovalRequest.getLocusIdRequests()`, `getPackageName()`, `isForEverything()`, `FLAG_IS_PREFIX`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.app.appsearch.observer.*` (`@RequiresApi(33)`):**
   - `ObserverCallback`: `onDocumentChanged(DocumentChangeInfo)`, `onSchemaChanged(SchemaChangeInfo)`.
   - `ObserverSpec$Builder()`: `addFilterSchemas(String...)`, `addFilterSchemas(Collection<String>)`, `build()`. `ObserverSpec.getFilterSchemas()`.
   - `DocumentChangeInfo`: `getChangedDocumentIds()`, `getDatabaseName()`, `getNamespace()`, `getPackageName()`, `getSchemaName()`.
   - `SchemaChangeInfo`: `getChangedSchemaNames()`, `getDatabaseName()`, `getPackageName()`.
2. **`android.app.appsearch.util.*` (`@RequiresApi(33)`):**
   - `DocumentIdUtil`: `createQualifiedId(String packageName, String databaseName, GenericDocument)`, `createQualifiedId(String packageName, String databaseName, String namespace, String id)`.
3. **`android.app.appsearch.exceptions.*` (`@RequiresApi(31)`):**
   - `AppSearchException(int resultCode, String message, Throwable)`: `getResultCode()`, `toAppSearchResult()`.
4. **New `android.app.appsearch.*` Classes (`@RequiresApi(34)` / `35` / `36`):**
   - `EmbeddingVector(float[] values, String modelSignature)` (`getValues()`, `getModelSignature()`) + `AppSearchSchema$EmbeddingPropertyConfig$Builder(String)` (`setCardinality`, `setIndexingType(INDEXING_TYPE_SIMILARITY)`, `setQuantizationType(QUANTIZATION_TYPE_8_BIT)`, `build()`).
   - `JoinSpec$Builder(String childPropertyExpression)`: `setAggregationScoringStrategy(AGGREGATION_SCORING_*)`, `setMaxJoinedResultCount(int)`, `setNestedSearch(String, SearchSpec)`, `build()`.
   - `AppSearchBlobHandle.createWithSha256(byte[], String packageName, String dbName, String namespace)` (`@RequiresApi(36)`).
   - `Migrator`: `shouldMigrate(int, int)`, `onUpgrade(int, int, GenericDocument)`, `onDowngrade(int, int, GenericDocument)`.
   - `SchemaVisibilityConfig$Builder` (`@RequiresApi(35)`): `addAllowedPackage(PackageIdentifier)`, `addRequiredPermissions(Set<Integer>)`, `setPubliclyVisibleTargetPackage(PackageIdentifier)`, `build()`.
   - `EnterpriseGlobalSearchSession` (`@RequiresApi(35)`): `search(String, SearchSpec)`, `getSchema(...)`, `openBlobForRead(...)`.

### 5. Exact Kotlin + Compose UI Plan
- **Core Files to Modify/Create:**
  - Modify `AppSearchAiManager.kt` (or split into `AppSearchAdvancedLab.kt` + `AppSearchAiManager.kt`):
    - Close all `SearchSpec` / `SearchSpec.Builder` features (advanced ranking expression, property weights, projections, numeric/verbatim search, `JoinSpec`, `EmbeddingVector` semantic search).
    - Close `GenericDocument` typed getters/setters (`Boolean`, `Double`, `Bytes`, `Document`, `Embedding`, `BlobHandle`, `TTL`, `clearProperty`).
    - Add `Migrator` & `SchemaVisibilityConfig` in `SetSchemaRequest`, `SearchSuggestionSpec` options, `DocumentIdUtil.createQualifiedId`, `AppSearchException` result code mapper, `AppSearchBlobHandle` write/commit/read (API 36), `GlobalSearchSession` `registerObserverCallback` / `unregisterObserverCallback` with `ObserverSpec`, and `EnterpriseGlobalSearchSession` probe.
    - Close `AppFunctionException` error category mapping & `DataRemovalRequest` / `shareData` in `ContentCaptureManager`.
- **UI Files to Modify (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - `AppSearchAiScreen.kt`: Optionally add a 3rd `LabTab` (`ADVANCED_SEARCH`) to `AppSearchAiTab` or expand `AppSearchTab.kt`.
  - `AppSearchTab.kt`: Add **Advanced SearchSpec & Embeddings/Joins** `LabSectionCard`, **Schema Migration & Visibility** card, **Live ObserverCallback Log** (`LabLogConsole`), and **Blob Handle (API 36)** `LabActionRow`.
  - `AppFunctionsAndCaptureTab.kt`: Surface `AppFunctionStateSnapshot.stateCode` and `lastExecutionResult`, and display `AppFunctionException` category/extras + `ContentCaptureManager.shareData` trigger.

### 6. Manifest / Permission Notes & Self-Audit Commands
- **Coordinator Manifest Notes:** None required for local AppSearch/Observer; `READ_GLOBAL_APP_SEARCH_DATA` is privileged/system-only so `GlobalSearchSession` should gracefully handle `SecurityException` on non-system apps.
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain appsearch
  python3 Analyzer/ast_helper.py docs --missing --domain appsearch
  python3 Analyzer/ast_helper.py object-gaps --domain appsearch
  python3 Analyzer/ast_helper.py api-gaps --domain appsearch --no-write --top 50
  ```

---

## Subagent 1.5 — `documents` Architect

### 1. Boundary & Forbidden Files
- **Allowed Write Paths:**
  - `app-core/src/main/kotlin/com/example/droidsample/documents/`
  - `app-core/src/main/kotlin/com/example/droidsample/ui/documents/`
- **Forbidden:** `AndroidManifest.xml`, `Navigation.kt`, `NavigationKeys.kt`, `FeatureCatalog.kt`, `Analyzer/`, all other domains.

### 2. Existing Files, `UI_GAPS` & `docs --missing`
- **Existing Core Files (`documents/`):**
  - `DocumentsModels.kt`
  - `PdfEngine.kt` (`PdfEngine`)
  - `PrintPipelineAdapter.kt` (`PrintPipelineAdapter`)
  - `WebViewBridgeEngine.kt` (`WebViewBridgeEngine`)
  - `WebViewExtendedController.kt` (`WebViewExtendedController`)
- **Existing UI Files (`ui/documents/`):**
  - `DocumentsWebScreen.kt` (`DocumentsTab`, `DocumentsWebScreen`)
  - `PdfEngineTab.kt` (`PdfEngineTab`)
  - `PrintPipelineTab.kt` (`PrintPipelineTab`, `PrintJobStateCard`, `PrintStateUi`)
  - `WebViewBridgeTab.kt` (`WebViewBridgeTab`, `WebViewTelemetryCard`, `BridgeEventRow`)
  - `WebViewExtendedControlsSection.kt` (`ExtendedApiCategory`, `WebViewExtendedControlsSection`, `NavigationAndContentControls`, `FindZoomAndScrollControls`, `LifecycleAndMessagingControls`, `SecurityAndProcessControls`, `EventsAndAutofillControls`, `ActionChip`)
- **UI Gaps:** Currently `100.0% (0 unwired / 136 funcs)` — **must remain 100.0%**.
- **Missing KDocs:** Currently `0 missing` — **must remain 0 missing**.
- **`OBJECT_GAPS` to Close (1 class, 2 unused attributes):**
  - `PdfDocumentMetadata`: render `fileName` and `currentPageIndex` via `LabKeyValueRow` in `PdfEngineTab.kt`.

### 3. Class-by-Class `API_GAPS` Breakdown
- **`android.graphics.pdf.PdfRenderer` (4m / 6o, currently 23.1%):**
  - *Methods:* `getDocumentLinearizationType`, `getPdfFormType`, `shouldScaleForPrinting`, `write`.
  - *Constants:* `DOCUMENT_LINEARIZED_TYPE_LINEARIZED`, `DOCUMENT_LINEARIZED_TYPE_NON_LINEARIZED`, `PDF_FORM_TYPE_ACRO_FORM`, `PDF_FORM_TYPE_NONE`, `PDF_FORM_TYPE_XFA_FOREGROUND`, `PDF_FORM_TYPE_XFA_FULL`.
- **`android.graphics.pdf.PdfDocument` (1m, currently 80.0%):** `getPages`.
- **`android.print.*` (`PrintAttributes` 5m/5o, `PrintAttributes$Builder` 5m, `PrintDocumentInfo` 3m/2o, `PrintJob` 8m, `PrintManager` 2m, `PageRange` 2m, `PrintDocumentAdapter` 1m/1o):**
  - `PrintAttributes`: `getColorMode`, `getDuplexMode`, `getMediaSize`, `getMinMargins`, `getResolution`, constants `COLOR_MODE_*`, `DUPLEX_MODE_*`.
  - `PrintAttributes$Builder`: `setColorMode`, `setDuplexMode`, `setMediaSize`, `setMinMargins`, `setResolution`.
  - `PrintJob`: `cancel`, `isBlocked`, `isCancelled`, `isCompleted`, `isFailed`, `isQueued`, `isStarted`, `restart`.
  - `PrintManager`: `getPrintJobs`, `isPrintServiceEnabled`.
  - `PrintDocumentInfo`: `getContentType`, `getDataSize`, `getPageCount`. `PageRange`: `getStart`, `getEnd`.
- **`android.webkit.*` (`WebChromeClient` 21m, `WebViewClient` 13m/21o, `WebResourceResponse` 9m, `WebResourceRequest` 4m, `WebMessagePort` 3m, `WebBackForwardList` 3m, `SafeBrowsingResponse` 2m, `SslCertificate` 7m, `SslError` 3m/7o, `SslErrorHandler` 1m, `WebViewRenderProcess` 1m, `DownloadListener` 1m, `WebView` 2m/5o):**
  - `WebChromeClient`: `onProgressChanged`, `onReceivedTitle`, `onReceivedIcon`, `onJsAlert`, `onJsConfirm`, `onJsPrompt`, `onJsBeforeUnload`, `onGeolocationPermissionsShowPrompt`, `onGeolocationPermissionsHidePrompt`, `onPermissionRequest`, `onPermissionRequestCanceled`, `onShowFileChooser`, `onShowCustomView`, `onHideCustomView`, `onCreateWindow`, `onCloseWindow`, `getVisitedHistory`, `getDefaultVideoPoster`, `getVideoLoadingProgressView`.
  - `WebViewClient`: `shouldOverrideUrlLoading`, `onPageCommitVisible`, `onLoadResource`, `doUpdateVisitedHistory`, `onReceivedHttpAuthRequest`, `onReceivedClientCertRequest`, `onRenderProcessGone`, `onScaleChanged`, `onFormResubmission`, `ERROR_*`, `SAFE_BROWSING_THREAT_*`.
  - `WebView`: `getTitle()`, `getHandler()`, `RENDERER_PRIORITY_BOUND`, `RENDERER_PRIORITY_WAIVED`, `SCHEME_GEO`, `SCHEME_MAILTO`, `SCHEME_TEL`.
  - `WebMessagePort`: `postMessage`, `setWebMessageCallback`, `close`. `WebBackForwardList`: `getCurrentIndex`, `getCurrentItem`, `getItemAtIndex`. `SafeBrowsingResponse`: `proceed`, `showInterstitial`. `WebViewRenderProcess.terminate()`.

### 4. Package-by-Package New SDK Classes Breakdown (Verified from `android-36/android.jar`)
1. **`android.graphics.pdf.content.*`, `models.*`, `models.selection.*` (`@RequiresApi(35)`):**
   - `PdfRenderer$Page` (API 35+): `getTextContents(): List<PdfPageTextContent>`, `getLinkContents(): List<PdfPageLinkContent>`, `getGotoLinks(): List<PdfPageGotoLinkContent>`, `getImageContents(): List<PdfPageImageContent>`, `searchText(String): List<PageMatchBounds>`, `selectContent(SelectionBoundary, SelectionBoundary): PageSelection`, `getFormWidgetInfos()`, `getFormWidgetInfoAtIndex(int)`, `getFormWidgetInfoAtPosition(int, int)`, `applyEdit(FormEditRecord): List<Rect>`, `render(Bitmap, Rect, Matrix, RenderParams)`.
   - `LoadParams$Builder` (`setPassword(String)`, `build()`), `RenderParams$Builder(int renderMode)` (`setRenderFlags(int)`, `FLAG_RENDER_HIGHLIGHT_ANNOTATIONS`, `FLAG_RENDER_TEXT_ANNOTATIONS`, `build()`).
   - `PdfRendererPreV` (`@RequiresApi(35)` for API < 35 compatibility via SDK extension): `getDocumentLinearizationType()`, `getPageCount()`, `getPdfFormType()`, `openPage(int)`, `write(ParcelFileDescriptor, boolean)`.
   - `PdfPageTextContent` (`getText()`, `getBounds()`), `PdfPageLinkContent` (`getUri()`, `getBounds()`), `PdfPageGotoLinkContent` (`getDestination()`, `getBounds()`), `PdfPageImageContent` (`getAltText()`).
   - `FormWidgetInfo`: `WIDGET_TYPE_CHECKBOX/COMBOBOX/LISTBOX/PUSHBUTTON/RADIOBUTTON/SIGNATURE/TEXTFIELD/UNKNOWN`, `getWidgetIndex()`, `getWidgetType()`, `getWidgetRect()`, `getTextValue()`, `getAccessibilityLabel()`, `getListItems()`, `isEditableText()`, `isReadOnly()`.
   - `FormEditRecord$Builder(int pageNumber, int widgetIndex, int type)`: `EDIT_TYPE_CLICK`, `EDIT_TYPE_SET_INDICES`, `EDIT_TYPE_SET_TEXT`, `setClickPoint(Point)`, `setSelectedIndices(int[])`, `setText(String)`, `build()`.
   - `PageSelection(int page, SelectionBoundary start, SelectionBoundary stop, List<PdfPageTextContent>)`, `SelectionBoundary(Point)` / `SelectionBoundary(int)`.
2. **`android.print.pdf.PrintedPdfDocument` (API 24+):**
   - `PrintedPdfDocument(Context, PrintAttributes)`: `startPage(int pageNumber)`, `getPageContentRect()`, `getPageWidth()`, `getPageHeight()`.
3. **`android.text.style.*` & `android.text.util.Linkify` (API 24+):**
   - `Linkify`: `ALL`, `EMAIL_ADDRESSES`, `MAP_ADDRESSES`, `PHONE_NUMBERS`, `WEB_URLS`, `addLinks(Spannable, int)`, `addLinks(Spannable, Pattern, String)`.
   - Rich `SpannableStringBuilder` spans: `StyleSpan`, `ForegroundColorSpan`, `BackgroundColorSpan`, `RelativeSizeSpan`, `URLSpan`, `UnderlineSpan`, `StrikethroughSpan`, `BulletSpan`, `QuoteSpan`.
4. **`android.view.textservice.*` (API 24+):**
   - `TextServicesManager`: `isSpellCheckerEnabled()`, `getCurrentSpellCheckerInfo()`, `getEnabledSpellCheckerInfos()`, `newSpellCheckerSession(Bundle, Locale, SpellCheckerSessionListener, boolean)`.
   - `SpellCheckerSession`: `getSuggestions(TextInfo, int)`, `getSentenceSuggestions(TextInfo[], int)`, `getSpellChecker()`, `isSessionDisconnected()`, `cancel()`, `close()`.
   - `SpellCheckerSession$SpellCheckerSessionListener`: `onGetSuggestions(SuggestionsInfo[])`, `onGetSentenceSuggestions(SentenceSuggestionsInfo[])`.
   - `TextInfo(String)`, `SuggestionsInfo` (`RESULT_ATTR_IN_THE_DICTIONARY`, `RESULT_ATTR_LOOKS_LIKE_TYPO`, `RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS`, `getSuggestionsCount()`, `getSuggestionAt(int)`), `SentenceSuggestionsInfo`.
5. **`android.webkit.CookieManager` (API 24+):**
   - `CookieManager.getInstance()`: `setAcceptCookie`, `acceptCookie`, `setAcceptThirdPartyCookies`, `acceptThirdPartyCookies`, `setCookie`, `getCookie`, `hasCookies`, `flush`, `removeSessionCookies`, `removeAllCookies`.

### 5. Exact Kotlin + Compose UI Plan
- **Core Files to Modify/Create:**
  - Modify `PdfEngine.kt`: Add `PdfRenderer` API 35+ content extraction (`getTextContents`, `getLinkContents`, `getGotoLinks`, `getImageContents`, `searchText`, `selectContent`), form widget inspection & editing (`getFormWidgetInfos`, `applyEdit` with `FormEditRecord.Builder`), `RenderParams` / `LoadParams`, `PdfRenderer.getDocumentLinearizationType` / `getPdfFormType` / `shouldScaleForPrinting` / `write`, and `PdfDocument.getPages()`.
  - Modify `PrintPipelineAdapter.kt`: Add `PrintedPdfDocument` export, `PrintAttributes.Builder` configuration (color mode, duplex mode, media size, margins, resolution), and `PrintManager.getPrintJobs()` / `PrintJob` lifecycle controls (`cancel`, `restart`, status flags).
  - Modify `WebViewBridgeEngine.kt` & `WebViewExtendedController.kt`: Expand `WebChromeClient` & `WebViewClient` callbacks, `CookieManager` inspector/actions, `WebMessagePort` messaging, `WebBackForwardList` history inspection, `WebViewRenderProcess.terminate()`, and `SafeBrowsingResponse` handling.
  - Create `RichTextAndSpellCheckLab.kt`: Covers `Linkify` + `android.text.style.*` `SpannableStringBuilder` builder and `TextServicesManager` / `SpellCheckerSession` live diagnostics.
- **UI Files to Modify/Create (using `ui/common` per `COMMON_UI_GUIDE.md`):**
  - `WebViewExtendedControlsSection.kt`: Add `CookieManager` & `WebMessagePort` / `WebBackForwardList` controls using `LabSectionCard` / `LabQuickActions` / `LabKeyValueRow`.
  - `PdfEngineTab.kt`: Surface `PdfDocumentMetadata.fileName` and `currentPageIndex`, and add interactive **PDF Content, Search, Selection & Forms (API 35+)** `LabSectionCard`.
  - `PrintPipelineTab.kt`: Add `PrintAttributes.Builder` configurator (`LabChipSelector` / `LabDropdownSelector`), `PrintedPdfDocument` export button, and active `PrintJob` list with `LabActionRow` (`cancel`/`restart`).
  - `DocumentsWebScreen.kt`: Add `RICH_TEXT_SPELLCHECK` `LabTab` to `DocumentsTab` enum + create `RichTextSpellCheckTab.kt` (`LabTabPage`) wired to `RichTextAndSpellCheckLab`.

### 6. Manifest / Permission Notes & Self-Audit Commands
- **Coordinator Manifest Notes:** `INTERNET` is already declared. No additional manifest permissions required for `PdfRenderer`, `PrintedPdfDocument`, `Linkify`, or `TextServicesManager`.
- **Self-Audit Commands:**
  ```bash
  python3 Analyzer/ast_helper.py ui-gaps --domain documents
  python3 Analyzer/ast_helper.py docs --missing --domain documents
  python3 Analyzer/ast_helper.py object-gaps --domain documents
  python3 Analyzer/ast_helper.py api-gaps --domain documents --no-write --top 50
  ```
