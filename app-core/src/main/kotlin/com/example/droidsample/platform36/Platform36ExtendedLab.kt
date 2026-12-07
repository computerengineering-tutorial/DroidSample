package com.example.droidsample.platform36

import android.app.ActivityManager
import android.app.ApplicationStartInfo
import android.app.GrammaticalInflectionManager
import android.app.LocaleConfig
import android.app.LocaleManager
import android.app.jank.AppJankStats
import android.app.jank.RelativeFrameTimeHistogram
import android.content.AttributionSource
import android.content.Context
import android.content.Intent
import android.content.pm.ApkChecksum
import android.content.pm.Capability
import android.content.pm.CapabilityParams
import android.content.pm.Checksum
import android.content.pm.CrossProfileApps
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.FontScaleConverter
import android.icu.util.ULocale
import android.os.Build
import android.os.Handler
import android.os.LocaleList
import android.os.Process
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import java.util.concurrent.Executor
import java.util.function.Consumer
import kotlin.coroutines.resume

/**
 * Enumerates grammatical gender values from [Configuration].
 */
enum class ExtendedGrammaticalGender(val value: Int, val label: String) {
    NOT_SPECIFIED(Configuration.GRAMMATICAL_GENDER_NOT_SPECIFIED, "Not Specified"),
    NEUTRAL(Configuration.GRAMMATICAL_GENDER_NEUTRAL, "Neutral"),
    FEMININE(Configuration.GRAMMATICAL_GENDER_FEMININE, "Feminine"),
    MASCULINE(Configuration.GRAMMATICAL_GENDER_MASCULINE, "Masculine");

    companion object {
        fun fromInt(value: Int): ExtendedGrammaticalGender =
            entries.firstOrNull { it.value == value } ?: NOT_SPECIFIED
    }
}

/**
 * Snapshot of [LocaleManager] per-app, system, and override [LocaleConfig] state.
 */
data class ExtendedLocaleSnapshot(
    val isLocaleManagerSupported: Boolean,
    val isOverrideConfigSupported: Boolean,
    val applicationLocales: List<String>,
    val systemLocales: List<String>,
    val overrideConfigLocales: List<String>,
    val overrideConfigStatus: String
)

/**
 * Snapshot of [GrammaticalInflectionManager] app and system grammatical gender state.
 */
data class ExtendedGrammarSnapshot(
    val isAppGenderSupported: Boolean,
    val isSystemGenderSupported: Boolean,
    val appGender: ExtendedGrammaticalGender,
    val systemGender: ExtendedGrammaticalGender
)

/**
 * Snapshot of [ActivityManager] memory class and [ApplicationStartInfo] history (API 35+).
 */
data class ActivityManagerStartupSnapshot(
    val isLowRamDevice: Boolean,
    val memoryClassMb: Int,
    val largeMemoryClassMb: Int,
    val isStartInfoSupported: Boolean,
    val historicalStarts: List<StartInfoRecord>,
    val completionListenerRegistered: Boolean,
    val latestCompletionStart: StartInfoRecord? = null
)

/**
 * Parsed summary of an [ApplicationStartInfo] entry (API 35+).
 */
data class StartInfoRecord(
    val processName: String,
    val reasonLabel: String,
    val startTypeLabel: String,
    val launchModeLabel: String,
    val startupStateLabel: String,
    val wasForceStopped: Boolean,
    val timestampsMs: Map<String, Long>,
    val pid: Int = 0,
    val realUid: Int = 0,
    val packageUid: Int = 0,
    val definingUid: Int = 0,
    val startComponentLabel: String = "OTHER",
    val intentSummary: String = "None"
)

/**
 * Snapshot of Android 16 (API 36) [AppJankStats] and [RelativeFrameTimeHistogram] telemetry.
 */
data class JankStatsSnapshot(
    val isJankStatsSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA,
    val widgetId: String = "platform36_feed",
    val navigationComponent: String = "Platform36HealthScreen",
    val widgetCategory: String = "SCROLL",
    val widgetState: String = "SCROLLING",
    val totalFrameCount: Long = 0L,
    val jankyFrameCount: Long = 0L,
    val bucketSummary: String = "No frames recorded"
)

/**
 * Deep inspector snapshot for [Configuration], [LocaleList], and [LocaleConfig].
 */
data class ConfigurationLocaleDeepSnapshot(
    val orientationLabel: String = "UNDEFINED",
    val nightModeActive: Boolean = false,
    val layoutDirectionLabel: String = "LTR",
    val screenSizeLabel: String = "NORMAL",
    val isScreenHdr: Boolean = false,
    val isScreenRound: Boolean = false,
    val isScreenWideColorGamut: Boolean = false,
    val keyboardTouchSummary: String = "",
    val deltaDiffFlags: Int = 0,
    val needNewResources: Boolean = false,
    val defaultLocaleListTags: String = "",
    val adjustedDefaultTags: String = "",
    val firstMatchTag: String = "",
    val pseudoLocaleCheck: Boolean = false,
    val languageScriptMatch: Boolean = false,
    val ignoringOverrideLocales: List<String> = emptyList(),
    val localeConfigDefaultLocale: String = "API 36+",
    val localeConfigTagNames: String = ""
)

/**
 * Deep inspector snapshot for [ActivityManager] process, memory, lock-task, and exit reasons.
 */
data class ActivityManagerDeepSnapshot(
    val lockTaskModeLabel: String = "NONE",
    val isInLockTaskMode: Boolean = false,
    val isBackgroundRestricted: Boolean = false,
    val isLowMemoryKillReportSupported: Boolean = false,
    val isUserAMonkey: Boolean = false,
    val isRunningInUserTestHarness: Boolean = false,
    val availMemoryMb: Long = 0L,
    val totalMemoryMb: Long = 0L,
    val lowMemory: Boolean = false,
    val myImportance: Int = 0,
    val myPssKb: Int = 0,
    val runningProcessesCount: Int = 0,
    val appTasksCount: Int = 0,
    val thumbnailSize: String = "0x0",
    val launcherIconSpec: String = "",
    val exitReasonsCount: Int = 0,
    val latestExitReason: String = "None",
    val activityStartAllowedOnDefaultDisplay: Boolean = true,
    val lastCustomTimestampAdded: String = "None"
)

/**
 * Snapshot of [PackageManager] install/query capability, [ApkChecksum] SHA-256 verification (API 31+),
 * and [android.content.pm.ArchivedPackageInfo] / [android.content.pm.ArchivedActivityInfo] introspection (API 35+).
 */
data class PackageIntegritySnapshot(
    val canRequestPackageInstalls: Boolean = false,
    val canPackageQuerySelf: Boolean = false,
    val isChecksumsSupported: Boolean = false,
    val isArchivedPackageSupported: Boolean = false,
    val apkChecksumCount: Int = 0,
    val primarySha256Hex: String = "Pending",
    val checksumTypesSummary: String = "None",
    val archivedPackageSummary: String = "Not probed",
    val archivedActivityCount: Int = 0,
    val lastProbeStatus: String = "Idle"
)

/**
 * Snapshot of `PackageInfo.attributions` (`Attribution.getTag()`, `Attribution.getLabel()`),
 * `Context.attributionTag`, `AttributionSource`, and `Capability` / `CapabilityParams` (API 31+).
 */
data class AttributionAndCapabilityReport(
    /** Whether `AttributionSource`, `PackageInfo.attributions`, and `Capability` APIs (API 31+) are supported. */
    val isAttributionApiSupported: Boolean = false,
    /** Current `Context.attributionTag` value (API 30+), or `"None"` if unset. */
    val contextAttributionTag: String = "None",
    /** Number of `Attribution` entries declared in `PackageInfo.attributions` (API 31+). */
    val packageAttributionCount: Int = 0,
    /** Formatted summary of `Attribution.getTag()` and `Attribution.getLabel()` entries. */
    val packageAttributionsSummary: String = "None",
    /** Package name from `AttributionSource.myAttributionSource()` (API 31+). */
    val attributionSourcePackage: String = "Unavailable",
    /** UID from `AttributionSource.myAttributionSource()` (API 31+). */
    val attributionSourceUid: Int = -1,
    /** Attribution tag from `AttributionSource.myAttributionSource()` (API 31+). */
    val attributionSourceTag: String = "None",
    /** Summary of `Capability` and `CapabilityParams` (API 31+) constructed for diagnostics. */
    val capabilitySummary: String = "Unavailable",
    /** Status message from the most recent attribution & capability probe. */
    val lastProbeStatus: String = "Idle",
)

/**
 * Snapshot of [CrossProfileApps] (API 28+/30+), [android.content.pm.ChangedPackages] (API 26+),
 * and [FontScaleConverter] (API 34+) diagnostics.
 */
data class CrossProfileChangedAndFontReport(
    /** Whether [CrossProfileApps] (API 28+) is available on this OS level. */
    val isCrossProfileSupported: Boolean = false,
    /** Number of target user profiles returned by `CrossProfileApps.getTargetUserProfiles()`. */
    val targetProfileCount: Int = 0,
    /** Whether `CrossProfileApps.canInteractAcrossProfiles()` (API 30+) is true. */
    val canInteractAcrossProfiles: Boolean = false,
    /** Whether `CrossProfileApps.canRequestInteractAcrossProfiles()` (API 30+) is true. */
    val canRequestInteractAcrossProfiles: Boolean = false,
    /** Summary of `CrossProfileApps.createRequestInteractAcrossProfilesIntent()` (API 30+). */
    val crossProfileIntentSummary: String = "Unavailable",
    /** Sequence number from `ChangedPackages.getSequenceNumber()` (API 26+), or `-1` if none. */
    val changedPackagesSeqNum: Int = -1,
    /** Count of packages in `ChangedPackages.getPackageNames()` (API 26+). */
    val changedPackagesCount: Int = 0,
    /** Preview of changed package names returned by `PackageManager.getChangedPackages(seqNum)`. */
    val changedPackagesPreview: String = "None",
    /** Font scale probed with [FontScaleConverter] (API 34+). */
    val probedFontScale: Float = 1.5f,
    /** Whether `FontScaleConverter.isNonLinearFontScalingActive(scale)` (API 34+) is true. */
    val isNonLinearFontScalingActive: Boolean = false,
    /** Converted `16sp` in `dp` via `FontScaleConverter.forScale(scale)?.convertSpToDp(16f)`. */
    val converted16SpToDp: String = "API 34+ required",
    /** Status message from the most recent probe. */
    val lastProbeStatus: String = "Idle",
)

/**
 * Extended platform lab covering [LocaleManager] (API 33+/34+),
 * [GrammaticalInflectionManager] (API 34+/35+), and [ActivityManager] startup & memory APIs.
 */
class Platform36ExtendedLab(context: Context) {

    private val appContext = context.applicationContext
    private val activityManager = appContext.getSystemService(ActivityManager::class.java)
    private val mainExecutor: Executor = Executor { runnable ->
        Handler(appContext.mainLooper).post(runnable)
    }

    private val _localeSnapshot = MutableStateFlow(readLocaleSnapshot())
    val localeSnapshot: StateFlow<ExtendedLocaleSnapshot> = _localeSnapshot.asStateFlow()

    private val _grammarSnapshot = MutableStateFlow(readGrammarSnapshot())
    val grammarSnapshot: StateFlow<ExtendedGrammarSnapshot> = _grammarSnapshot.asStateFlow()

    private val _startupSnapshot = MutableStateFlow(readStartupSnapshot())
    val startupSnapshot: StateFlow<ActivityManagerStartupSnapshot> = _startupSnapshot.asStateFlow()

    private val _jankSnapshot = MutableStateFlow(JankStatsSnapshot())

    /** Observable [AppJankStats] and [RelativeFrameTimeHistogram] snapshot (API 36+). */
    val jankSnapshot: StateFlow<JankStatsSnapshot> = _jankSnapshot.asStateFlow()

    private val _configLocaleDeep = MutableStateFlow(inspectConfigurationAndLocales())

    /** Observable deep [Configuration], [LocaleList], and [LocaleConfig] inspector snapshot. */
    val configLocaleDeep: StateFlow<ConfigurationLocaleDeepSnapshot> = _configLocaleDeep.asStateFlow()

    private val _amDeep = MutableStateFlow(inspectActivityManagerDeep())

    /** Observable deep [ActivityManager] process, memory, and exit reason diagnostics. */
    val amDeep: StateFlow<ActivityManagerDeepSnapshot> = _amDeep.asStateFlow()

    private val _packageIntegrity = MutableStateFlow(inspectPackageIntegrity())

    /** Observable [PackageManager] integrity, [ApkChecksum], and [android.content.pm.ArchivedPackageInfo] snapshot. */
    val packageIntegrity: StateFlow<PackageIntegritySnapshot> = _packageIntegrity.asStateFlow()

    private val _attributionReport = MutableStateFlow(buildAttributionReport())

    /** Observable [AttributionAndCapabilityReport] for `PackageInfo.attributions`, `AttributionSource`, and `Capability`. */
    val attributionReport: StateFlow<AttributionAndCapabilityReport> = _attributionReport.asStateFlow()

    private val _crossProfileChangedFont =
        MutableStateFlow(buildCrossProfileChangedAndFontReport(seqNum = 0, fontScale = 1.5f))

    /** Observable [CrossProfileChangedAndFontReport] for [CrossProfileApps], [android.content.pm.ChangedPackages], and [FontScaleConverter]. */
    val crossProfileChangedFont: StateFlow<CrossProfileChangedAndFontReport> = _crossProfileChangedFont.asStateFlow()

    private var completionListener: Any? = null
    private var jankHistogram: Any? = null
    private var jankTotalFrames: Long = 0L
    private var jankBadFrames: Long = 0L

    /**
     * Refreshes locale, grammatical inflection, and ActivityManager startup snapshots.
     */
    fun refreshAll() {
        _localeSnapshot.value = readLocaleSnapshot()
        _grammarSnapshot.value = readGrammarSnapshot()
        _startupSnapshot.value = readStartupSnapshot(
            latestCompletion = _startupSnapshot.value.latestCompletionStart
        )
        _configLocaleDeep.value = inspectConfigurationAndLocales()
        _amDeep.value = inspectActivityManagerDeep()
        _packageIntegrity.value = inspectPackageIntegrity()
    }

    /**
     * Updates per-app locales via [LocaleManager.setApplicationLocales] (API 33+).
     */
    fun setApplicationLocales(languageTags: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("LocaleManager requires API 33+"))
        }
        return runCatching {
            val manager = appContext.getSystemService(LocaleManager::class.java)
                ?: error("LocaleManager unavailable")
            val list = if (languageTags.isBlank()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(languageTags.trim())
            }
            manager.applicationLocales = list
            _localeSnapshot.value = readLocaleSnapshot()
        }
    }

    /**
     * Updates or clears the dynamic [LocaleConfig] override via [LocaleManager.setOverrideLocaleConfig] (API 34+).
     * Pass blank [languageTags] to clear the override.
     */
    fun setOverrideLocaleConfig(languageTags: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Override LocaleConfig requires API 34+"))
        }
        return setOverrideLocaleConfigApi34(languageTags)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun setOverrideLocaleConfigApi34(languageTags: String): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(LocaleManager::class.java)
            ?: error("LocaleManager unavailable")
        val config = if (languageTags.isBlank()) {
            null
        } else {
            LocaleConfig(LocaleList.forLanguageTags(languageTags.trim()))
        }
        manager.overrideLocaleConfig = config
        _localeSnapshot.value = readLocaleSnapshot()
    }

    /**
     * Sets the requested application grammatical gender via [GrammaticalInflectionManager] (API 34+).
     */
    fun setApplicationGrammaticalGender(gender: ExtendedGrammaticalGender): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(
                UnsupportedOperationException("GrammaticalInflectionManager requires API 34+")
            )
        }
        return setApplicationGrammaticalGenderApi34(gender)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun setApplicationGrammaticalGenderApi34(
        gender: ExtendedGrammaticalGender
    ): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(GrammaticalInflectionManager::class.java)
            ?: error("GrammaticalInflectionManager unavailable")
        manager.setRequestedApplicationGrammaticalGender(gender.value)
        _grammarSnapshot.value = readGrammarSnapshot()
    }

    /**
     * Registers a one-shot [ActivityManager.addApplicationStartInfoCompletionListener] callback (API 35+).
     */
    fun registerStartInfoCompletionListener(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(
                UnsupportedOperationException("ApplicationStartInfo listener requires API 35+")
            )
        }
        return registerStartInfoCompletionListenerApi35()
    }

    /**
     * Unregisters any previously registered [ApplicationStartInfo] completion listener (API 35+).
     */
    fun unregisterStartInfoCompletionListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            unregisterStartInfoCompletionListenerApi35()
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun registerStartInfoCompletionListenerApi35(): Result<Unit> = runCatching {
        val am = activityManager ?: error("ActivityManager unavailable")
        if (completionListener == null) {
            val listener = Consumer<ApplicationStartInfo> { info ->
                val record = parseStartInfo(info)
                _startupSnapshot.value = readStartupSnapshot(latestCompletion = record)
            }
            am.addApplicationStartInfoCompletionListener(mainExecutor, listener)
            completionListener = listener
            _startupSnapshot.value = _startupSnapshot.value.copy(completionListenerRegistered = true)
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun unregisterStartInfoCompletionListenerApi35() {
        val existing = completionListener ?: return
        @Suppress("UNCHECKED_CAST")
        val consumer = existing as Consumer<ApplicationStartInfo>
        activityManager?.removeApplicationStartInfoCompletionListener(consumer)
        completionListener = null
        _startupSnapshot.value = _startupSnapshot.value.copy(completionListenerRegistered = false)
    }

    private fun readLocaleSnapshot(): ExtendedLocaleSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return ExtendedLocaleSnapshot(
                isLocaleManagerSupported = false,
                isOverrideConfigSupported = false,
                applicationLocales = emptyList(),
                systemLocales = emptyList(),
                overrideConfigLocales = emptyList(),
                overrideConfigStatus = "API 33+"
            )
        }
        val manager = appContext.getSystemService(LocaleManager::class.java)
            ?: return ExtendedLocaleSnapshot(
                isLocaleManagerSupported = true,
                isOverrideConfigSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                applicationLocales = emptyList(),
                systemLocales = emptyList(),
                overrideConfigLocales = emptyList(),
                overrideConfigStatus = "Service unavailable"
            )

        val appLocales = manager.applicationLocales.toLanguageTagList()
        val sysLocales = manager.systemLocales.toLanguageTagList()

        val (overrideLocales, overrideStatus) =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                readOverrideLocaleConfigApi34(manager)
            } else {
                emptyList<String>() to "API 34+"
            }

        return ExtendedLocaleSnapshot(
            isLocaleManagerSupported = true,
            isOverrideConfigSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            applicationLocales = appLocales,
            systemLocales = sysLocales,
            overrideConfigLocales = overrideLocales,
            overrideConfigStatus = overrideStatus
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun readOverrideLocaleConfigApi34(manager: LocaleManager): Pair<List<String>, String> {
        val config = manager.overrideLocaleConfig ?: return emptyList<String>() to "None (Not Overridden)"
        val locales = config.supportedLocales?.toLanguageTagList().orEmpty()
        val statusLabel = when (config.status) {
            LocaleConfig.STATUS_SUCCESS -> "STATUS_SUCCESS"
            LocaleConfig.STATUS_NOT_SPECIFIED -> "STATUS_NOT_SPECIFIED"
            LocaleConfig.STATUS_PARSING_FAILED -> "STATUS_PARSING_FAILED"
            else -> "STATUS_${config.status}"
        }
        return locales to statusLabel
    }

    private fun readGrammarSnapshot(): ExtendedGrammarSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return ExtendedGrammarSnapshot(
                isAppGenderSupported = false,
                isSystemGenderSupported = false,
                appGender = ExtendedGrammaticalGender.NOT_SPECIFIED,
                systemGender = ExtendedGrammaticalGender.NOT_SPECIFIED
            )
        }
        val manager = appContext.getSystemService(GrammaticalInflectionManager::class.java)
            ?: return ExtendedGrammarSnapshot(
                isAppGenderSupported = true,
                isSystemGenderSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
                appGender = ExtendedGrammaticalGender.NOT_SPECIFIED,
                systemGender = ExtendedGrammaticalGender.NOT_SPECIFIED
            )

        val appGender = ExtendedGrammaticalGender.fromInt(manager.applicationGrammaticalGender)
        val systemGender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            ExtendedGrammaticalGender.fromInt(manager.systemGrammaticalGender)
        } else {
            ExtendedGrammaticalGender.NOT_SPECIFIED
        }

        return ExtendedGrammarSnapshot(
            isAppGenderSupported = true,
            isSystemGenderSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
            appGender = appGender,
            systemGender = systemGender
        )
    }

    private fun readStartupSnapshot(
        latestCompletion: StartInfoRecord? = null
    ): ActivityManagerStartupSnapshot {
        val am = activityManager
        val isLowRam = am?.isLowRamDevice ?: false
        val memClass = am?.memoryClass ?: 0
        val largeMemClass = am?.largeMemoryClass ?: 0

        val historical = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && am != null) {
            readHistoricalStartReasonsApi35(am)
        } else {
            emptyList()
        }

        return ActivityManagerStartupSnapshot(
            isLowRamDevice = isLowRam,
            memoryClassMb = memClass,
            largeMemoryClassMb = largeMemClass,
            isStartInfoSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
            historicalStarts = historical,
            completionListenerRegistered = completionListener != null,
            latestCompletionStart = latestCompletion
        )
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun readHistoricalStartReasonsApi35(am: ActivityManager): List<StartInfoRecord> =
        runCatching {
            am.getHistoricalProcessStartReasons(10).map { parseStartInfo(it) }
        }.getOrDefault(emptyList())

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun parseStartInfo(info: ApplicationStartInfo): StartInfoRecord {
        val reasonLabel = when (info.reason) {
            ApplicationStartInfo.START_REASON_LAUNCHER -> "LAUNCHER"
            ApplicationStartInfo.START_REASON_LAUNCHER_RECENTS -> "LAUNCHER_RECENTS"
            ApplicationStartInfo.START_REASON_SERVICE -> "SERVICE"
            ApplicationStartInfo.START_REASON_BROADCAST -> "BROADCAST"
            ApplicationStartInfo.START_REASON_CONTENT_PROVIDER -> "CONTENT_PROVIDER"
            ApplicationStartInfo.START_REASON_ALARM -> "ALARM"
            ApplicationStartInfo.START_REASON_JOB -> "JOB"
            ApplicationStartInfo.START_REASON_PUSH -> "PUSH"
            ApplicationStartInfo.START_REASON_START_ACTIVITY -> "START_ACTIVITY"
            ApplicationStartInfo.START_REASON_BACKUP -> "BACKUP"
            ApplicationStartInfo.START_REASON_BOOT_COMPLETE -> "BOOT_COMPLETE"
            else -> "REASON_${info.reason}"
        }
        val startTypeLabel = when (info.startType) {
            ApplicationStartInfo.START_TYPE_COLD -> "COLD"
            ApplicationStartInfo.START_TYPE_WARM -> "WARM"
            ApplicationStartInfo.START_TYPE_HOT -> "HOT"
            else -> "UNSET"
        }
        val launchModeLabel = when (info.launchMode) {
            ApplicationStartInfo.LAUNCH_MODE_STANDARD -> "STANDARD"
            ApplicationStartInfo.LAUNCH_MODE_SINGLE_TOP -> "SINGLE_TOP"
            ApplicationStartInfo.LAUNCH_MODE_SINGLE_TASK -> "SINGLE_TASK"
            ApplicationStartInfo.LAUNCH_MODE_SINGLE_INSTANCE -> "SINGLE_INSTANCE"
            ApplicationStartInfo.LAUNCH_MODE_SINGLE_INSTANCE_PER_TASK -> "SINGLE_INSTANCE_PER_TASK"
            else -> "MODE_${info.launchMode}"
        }
        val startupStateLabel = when (info.startupState) {
            ApplicationStartInfo.STARTUP_STATE_STARTED -> "STARTED"
            ApplicationStartInfo.STARTUP_STATE_FIRST_FRAME_DRAWN -> "FIRST_FRAME_DRAWN"
            ApplicationStartInfo.STARTUP_STATE_ERROR -> "ERROR"
            else -> "STATE_${info.startupState}"
        }
        val timestamps = info.startupTimestamps.map { (key, nanos) ->
            timestampStageLabel(key) to (nanos / 1_000_000L)
        }.toMap()

        val startComponentLabel = when (info.startComponent) {
            ApplicationStartInfo.START_COMPONENT_ACTIVITY -> "ACTIVITY"
            ApplicationStartInfo.START_COMPONENT_BROADCAST -> "BROADCAST"
            ApplicationStartInfo.START_COMPONENT_CONTENT_PROVIDER -> "CONTENT_PROVIDER"
            ApplicationStartInfo.START_COMPONENT_SERVICE -> "SERVICE"
            ApplicationStartInfo.START_COMPONENT_OTHER -> "OTHER"
            else -> "COMPONENT_${info.startComponent}"
        }
        val intentSummary = info.intent?.let { "${it.action ?: "no-action"} -> ${it.component?.shortClassName ?: "implicit"}" } ?: "None"

        return StartInfoRecord(
            processName = info.processName,
            reasonLabel = reasonLabel,
            startTypeLabel = startTypeLabel,
            launchModeLabel = launchModeLabel,
            startupStateLabel = startupStateLabel,
            wasForceStopped = info.wasForceStopped(),
            timestampsMs = timestamps,
            pid = info.pid,
            realUid = info.realUid,
            packageUid = info.packageUid,
            definingUid = info.definingUid,
            startComponentLabel = startComponentLabel,
            intentSummary = intentSummary
        )
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun timestampStageLabel(key: Int): String = when (key) {
        ApplicationStartInfo.START_TIMESTAMP_LAUNCH -> "LAUNCH"
        ApplicationStartInfo.START_TIMESTAMP_FORK -> "FORK"
        ApplicationStartInfo.START_TIMESTAMP_APPLICATION_ONCREATE -> "APP_ONCREATE"
        ApplicationStartInfo.START_TIMESTAMP_BIND_APPLICATION -> "BIND_APP"
        ApplicationStartInfo.START_TIMESTAMP_FIRST_FRAME -> "FIRST_FRAME"
        ApplicationStartInfo.START_TIMESTAMP_FULLY_DRAWN -> "FULLY_DRAWN"
        ApplicationStartInfo.START_TIMESTAMP_SURFACEFLINGER_COMPOSITION_COMPLETE -> "SF_COMPOSITION"
        ApplicationStartInfo.START_TIMESTAMP_INITIAL_RENDERTHREAD_FRAME -> "INITIAL_RENDERTHREAD"
        ApplicationStartInfo.START_TIMESTAMP_RESERVED_RANGE_DEVELOPER_START -> "DEV_START"
        ApplicationStartInfo.START_TIMESTAMP_RESERVED_RANGE_DEVELOPER -> "DEV_RANGE"
        ApplicationStartInfo.START_TIMESTAMP_RESERVED_RANGE_SYSTEM -> "SYS_RANGE"
        else -> "STAGE_$key"
    }

    /**
     * Records a sample frame duration (in ms) into [RelativeFrameTimeHistogram] and builds an [AppJankStats]
     * snapshot (API 36+).
     */
    fun recordSampleFrame(
        frameDurationMs: Int,
        categoryIndex: Int = 0,
        stateIndex: Int = 0
    ): JankStatsSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            jankTotalFrames++
            if (frameDurationMs > 16) jankBadFrames++
            val fallback = JankStatsSnapshot(
                isJankStatsSupported = false,
                totalFrameCount = jankTotalFrames,
                jankyFrameCount = jankBadFrames,
                bucketSummary = "API 36+ required for AppJankStats (simulated frame=${frameDurationMs}ms)"
            )
            _jankSnapshot.value = fallback
            return fallback
        }
        return recordSampleFrameApi36(frameDurationMs, categoryIndex, stateIndex)
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun recordSampleFrameApi36(
        frameDurationMs: Int,
        categoryIndex: Int,
        stateIndex: Int
    ): JankStatsSnapshot {
        val histogram = (jankHistogram as? RelativeFrameTimeHistogram)
            ?: RelativeFrameTimeHistogram().also { jankHistogram = it }
        histogram.addRelativeFrameTimeMillis(frameDurationMs.coerceAtLeast(1))
        jankTotalFrames++
        if (frameDurationMs > 16) jankBadFrames++

        val categories = listOf(
            AppJankStats.WIDGET_CATEGORY_SCROLL,
            AppJankStats.WIDGET_CATEGORY_ANIMATION,
            AppJankStats.WIDGET_CATEGORY_NAVIGATION,
            AppJankStats.WIDGET_CATEGORY_MEDIA,
            AppJankStats.WIDGET_CATEGORY_KEYBOARD,
            AppJankStats.WIDGET_CATEGORY_OTHER,
            AppJankStats.WIDGET_CATEGORY_UNSPECIFIED
        )
        val states = listOf(
            AppJankStats.WIDGET_STATE_SCROLLING,
            AppJankStats.WIDGET_STATE_ANIMATING,
            AppJankStats.WIDGET_STATE_PREDICTIVE_BACK,
            AppJankStats.WIDGET_STATE_FLINGING,
            AppJankStats.WIDGET_STATE_DRAGGING,
            AppJankStats.WIDGET_STATE_SWIPING,
            AppJankStats.WIDGET_STATE_TAPPING,
            AppJankStats.WIDGET_STATE_ZOOMING,
            AppJankStats.WIDGET_STATE_PLAYBACK,
            AppJankStats.WIDGET_STATE_NONE,
            AppJankStats.WIDGET_STATE_UNSPECIFIED
        )
        val category = categories[categoryIndex.coerceIn(categories.indices)]
        val state = states[stateIndex.coerceIn(states.indices)]
        val stats = AppJankStats(
            Process.myUid(),
            "platform36_feed",
            "Platform36HealthScreen",
            category,
            state,
            jankTotalFrames,
            jankBadFrames,
            histogram
        )
        val counters = stats.relativeFrameTimeHistogram.bucketCounters
        val endpoints = stats.relativeFrameTimeHistogram.bucketEndpointsMillis
        val bucketSummary = endpoints.indices
            .filter { it < counters.size && counters[it] > 0 }
            .joinToString(", ") { idx -> "${endpoints[idx]}ms:${counters[idx]}" }
            .ifEmpty { "0 non-empty buckets" }

        val snapshot = JankStatsSnapshot(
            isJankStatsSupported = true,
            widgetId = stats.widgetId,
            navigationComponent = stats.navigationComponent ?: "none",
            widgetCategory = stats.widgetCategory,
            widgetState = stats.widgetState,
            totalFrameCount = stats.totalFrameCount,
            jankyFrameCount = stats.jankyFrameCount,
            bucketSummary = bucketSummary
        )
        _jankSnapshot.value = snapshot
        return snapshot
    }

    /**
     * Inspects [Configuration], [LocaleList], and [LocaleConfig] in depth.
     */
    fun inspectConfigurationAndLocales(): ConfigurationLocaleDeepSnapshot {
        val current = appContext.resources.configuration
        val baseline = Configuration().apply { setToDefaults() }
        val delta = Configuration.generateDelta(baseline, current)
        val diffFlags = baseline.diff(current)
        val compareScore = current.compareTo(baseline)
        val needNew = Configuration.needNewResources(diffFlags, android.content.pm.ActivityInfo.CONFIG_LOCALE)
        val scratch = Configuration(current).apply {
            setLocale(Locale.US)
            setLayoutDirection(Locale.US)
            updateFrom(current)
        }

        val orientationLabel = when (current.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> "LANDSCAPE"
            Configuration.ORIENTATION_PORTRAIT -> "PORTRAIT"
            Configuration.ORIENTATION_SQUARE -> "SQUARE"
            else -> "UNDEFINED"
        }
        val nightActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            current.isNightModeActive
        } else {
            (current.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val layoutDir = if (current.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) "RTL" else "LTR"
        val screenSize = when (current.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) {
            Configuration.SCREENLAYOUT_SIZE_XLARGE -> "XLARGE"
            Configuration.SCREENLAYOUT_SIZE_LARGE -> "LARGE"
            Configuration.SCREENLAYOUT_SIZE_NORMAL -> "NORMAL"
            Configuration.SCREENLAYOUT_SIZE_SMALL -> "SMALL"
            else -> "UNDEFINED"
        }
        val isHdr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) current.isScreenHdr else false
        val isRound = current.isScreenRound
        val isWideGamut = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) current.isScreenWideColorGamut else false
        val kbTouch = "kb=${current.keyboard}, touch=${current.touchscreen}, cmp=$compareScore, " +
            "size>=normal=${scratch.isLayoutSizeAtLeast(Configuration.SCREENLAYOUT_SIZE_NORMAL)}, " +
            "deltaDpi=${delta.densityDpi == Configuration.DENSITY_DPI_UNDEFINED}"

        val defaultList = LocaleList.getDefault()
        val adjustedDefault = LocaleList.getAdjustedDefault()
        val firstMatch = defaultList.getFirstMatch(arrayOf("en-US", "es-ES", "ja-JP"))?.toLanguageTag() ?: "none"
        val isPseudo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LocaleList.isPseudoLocale(ULocale.forLocale(Locale.US))
        } else {
            false
        }
        val langScriptMatch = LocaleList.matchesLanguageAndScript(Locale.US, Locale("en", "GB"))
        // Exercise indexOf & isEmpty
        val hasUs = !defaultList.isEmpty && defaultList.indexOf(Locale.US) >= 0

        val ignoringOverrideLocales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                LocaleConfig.fromContextIgnoringOverride(appContext).supportedLocales?.toLanguageTagList()
            }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        val defaultLocaleStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            runCatching { LocaleConfig(appContext).defaultLocale?.toLanguageTag() }.getOrNull() ?: "Unspecified"
        } else {
            "API 36+"
        }
        val tagNames = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            "<${LocaleConfig.TAG_LOCALE_CONFIG}>/<${LocaleConfig.TAG_LOCALE}>"
        } else {
            "API 33+"
        }

        val snapshot = ConfigurationLocaleDeepSnapshot(
            orientationLabel = orientationLabel,
            nightModeActive = nightActive,
            layoutDirectionLabel = layoutDir,
            screenSizeLabel = screenSize,
            isScreenHdr = isHdr,
            isScreenRound = isRound,
            isScreenWideColorGamut = isWideGamut,
            keyboardTouchSummary = "$kbTouch, hasUS=$hasUs",
            deltaDiffFlags = diffFlags,
            needNewResources = needNew,
            defaultLocaleListTags = defaultList.toLanguageTags(),
            adjustedDefaultTags = adjustedDefault.toLanguageTags(),
            firstMatchTag = firstMatch,
            pseudoLocaleCheck = isPseudo,
            languageScriptMatch = langScriptMatch,
            ignoringOverrideLocales = ignoringOverrideLocales,
            localeConfigDefaultLocale = defaultLocaleStr,
            localeConfigTagNames = tagNames
        )
        _configLocaleDeep.value = snapshot
        return snapshot
    }

    /**
     * Inspects [ActivityManager] memory info, lock-task state, running processes, tasks, and exit reasons.
     */
    fun inspectActivityManagerDeep(): ActivityManagerDeepSnapshot {
        val am = activityManager ?: return ActivityManagerDeepSnapshot()
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val myState = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(myState)
        val pssInfo = runCatching { am.getProcessMemoryInfo(intArrayOf(Process.myPid())) }.getOrNull()
        val myPssKb = pssInfo?.firstOrNull()?.totalPss ?: 0

        val lockMode = when (am.lockTaskModeState) {
            ActivityManager.LOCK_TASK_MODE_LOCKED -> "LOCKED"
            ActivityManager.LOCK_TASK_MODE_PINNED -> "PINNED"
            else -> "NONE"
        }
        val bgRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            am.isBackgroundRestricted
        } else {
            false
        }
        val lowMemKillSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ActivityManager.isLowMemoryKillReportSupported()
        } else {
            false
        }
        val exitReasons = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { am.getHistoricalProcessExitReasons(appContext.packageName, 0, 5) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val latestExit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            exitReasons.firstOrNull()?.let { "${it.reason}:${it.description ?: "no-desc"}" } ?: "None"
        } else {
            "API 30+"
        }
        val startAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                am.isActivityStartAllowedOnDisplay(
                    appContext,
                    android.view.Display.DEFAULT_DISPLAY,
                    Intent(Intent.ACTION_MAIN)
                )
            }.getOrDefault(true)
        } else {
            true
        }
        val thumb = runCatching { am.appTaskThumbnailSize }.getOrNull()
        val runningProcs = runCatching { am.runningAppProcesses?.size ?: 0 }.getOrDefault(0)
        val appTasksCount = runCatching { am.appTasks.size }.getOrDefault(0)

        val snapshot = ActivityManagerDeepSnapshot(
            lockTaskModeLabel = lockMode,
            isInLockTaskMode = am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE,
            isBackgroundRestricted = bgRestricted,
            isLowMemoryKillReportSupported = lowMemKillSupported,
            isUserAMonkey = ActivityManager.isUserAMonkey(),
            isRunningInUserTestHarness = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ActivityManager.isRunningInUserTestHarness()
            } else {
                false
            },
            availMemoryMb = memInfo.availMem / (1024L * 1024L),
            totalMemoryMb = memInfo.totalMem / (1024L * 1024L),
            lowMemory = memInfo.lowMemory,
            myImportance = myState.importance,
            myPssKb = myPssKb,
            runningProcessesCount = runningProcs,
            appTasksCount = appTasksCount,
            thumbnailSize = if (thumb != null) "${thumb.width}x${thumb.height}" else "0x0",
            launcherIconSpec = "${am.launcherLargeIconSize}px @ ${am.launcherLargeIconDensity}dpi",
            exitReasonsCount = exitReasons.size,
            latestExitReason = latestExit,
            activityStartAllowedOnDefaultDisplay = startAllowed,
            lastCustomTimestampAdded = _amDeep.value.lastCustomTimestampAdded
        )
        _amDeep.value = snapshot
        return snapshot
    }

    /**
     * Appends a developer-range custom startup timestamp via [ActivityManager.addStartInfoTimestamp] (API 35+).
     */
    fun addCustomStartInfoTimestamp(): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("addStartInfoTimestamp requires API 35+"))
        }
        val am = activityManager ?: return Result.failure(IllegalStateException("ActivityManager unavailable"))
        return runCatching {
            val key = ApplicationStartInfo.START_TIMESTAMP_RESERVED_RANGE_DEVELOPER_START
            val nowNs = android.os.SystemClock.elapsedRealtimeNanos()
            am.addStartInfoTimestamp(key, nowNs)
            val msg = "Added key=$key @ ${nowNs / 1_000_000L}ms"
            _amDeep.value = _amDeep.value.copy(lastCustomTimestampAdded = msg)
            msg
        }
    }

    /**
     * Inspects [PackageManager.canRequestPackageInstalls], [PackageManager.canPackageQuery] (API 33+),
     * and [PackageManager.getArchivedPackage] / [android.content.pm.ArchivedPackageInfo] (API 35+).
     */
    fun inspectPackageIntegrity(): PackageIntegritySnapshot {
        val pm = appContext.packageManager
        val canInstall = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { pm.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            false
        }
        val canQuerySelf = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { pm.canPackageQuery(appContext.packageName, appContext.packageName) }.getOrDefault(false)
        } else {
            false
        }
        var archivedSummary = "API 35+ required"
        var archivedActivityCount = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val archivedResult = runCatching { pm.getArchivedPackage(appContext.packageName) }
            val archivedInfo = archivedResult.getOrNull()
            if (archivedInfo != null) {
                archivedActivityCount = archivedInfo.launcherActivities.size
                val firstAct = archivedInfo.launcherActivities.firstOrNull()?.componentName?.className ?: "none"
                archivedSummary = "pkg=${archivedInfo.packageName}, v=${archivedInfo.versionCode}, target=${archivedInfo.targetSdkVersion}, act=$firstAct"
            } else {
                val err = archivedResult.exceptionOrNull()
                archivedSummary = err?.let { "Not archived (${it.javaClass.simpleName})" }
                    ?: "Not archived (active install)"
            }
        }
        val current = _packageIntegrity.value
        val updated = current.copy(
            canRequestPackageInstalls = canInstall,
            canPackageQuerySelf = canQuerySelf,
            isChecksumsSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            isArchivedPackageSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
            archivedPackageSummary = archivedSummary,
            archivedActivityCount = archivedActivityCount,
            lastProbeStatus = "Inspected PackageManager capabilities"
        )
        _packageIntegrity.value = updated
        return updated
    }

    /**
     * Requests APK checksums via [PackageManager.requestChecksums] (API 31+) and extracts
     * SHA-256 / SHA-512 [ApkChecksum] digests for the running application.
     */
    suspend fun requestSelfApkChecksums(): Result<PackageIntegritySnapshot> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("requestChecksums requires API 31+"))
        }
        return requestSelfApkChecksumsApi31()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun requestSelfApkChecksumsApi31(): Result<PackageIntegritySnapshot> = runCatching {
        val pm = appContext.packageManager
        val checksums: List<ApkChecksum> = suspendCancellableCoroutine { cont ->
            pm.requestChecksums(
                appContext.packageName,
                true,
                Checksum.TYPE_WHOLE_SHA256 or Checksum.TYPE_WHOLE_SHA512,
                emptyList()
            ) { list ->
                if (cont.isActive) cont.resume(list)
            }
        }
        val sha256Hex = checksums.firstOrNull { it.type == Checksum.TYPE_WHOLE_SHA256 }
            ?.value
            ?.joinToString("") { "%02x".format(it) }
            ?: checksums.firstOrNull()?.value?.joinToString("") { "%02x".format(it) }
            ?: "None"
        val typesSummary = checksums.joinToString(", ") { cs ->
            val split = cs.splitName ?: "base"
            "$split:type=${cs.type}"
        }.ifEmpty { "None" }
        val updated = inspectPackageIntegrity().copy(
            apkChecksumCount = checksums.size,
            primarySha256Hex = sha256Hex,
            checksumTypesSummary = typesSummary,
            lastProbeStatus = "Resolved ${checksums.size} ApkChecksum(s)"
        )
        _packageIntegrity.value = updated
        updated
    }

    /**
     * Inspects `PackageInfo.attributions` (`Attribution.getTag()`, `Attribution.getLabel()`) via
     * [PackageManager.GET_ATTRIBUTIONS], `Context.attributionTag`, [AttributionSource], and
     * [Capability] / [CapabilityParams] (API 31+), updating [attributionReport].
     */
    fun inspectAttributionAndCapabilities(): AttributionAndCapabilityReport =
        buildAttributionReport().also { _attributionReport.value = it }

    private fun buildAttributionReport(): AttributionAndCapabilityReport {
        val contextTag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            appContext.attributionTag ?: "None"
        } else {
            "API 30+ required"
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return AttributionAndCapabilityReport(
                isAttributionApiSupported = false,
                contextAttributionTag = contextTag,
                lastProbeStatus = "AttributionSource & Capability require API 31+",
            )
        }
        return buildAttributionReportApi31(contextTag)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildAttributionReportApi31(contextTag: String): AttributionAndCapabilityReport {
        val pm = appContext.packageManager
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_ATTRIBUTIONS_LONG),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(appContext.packageName, PackageManager.GET_ATTRIBUTIONS)
            }
        }.getOrNull()

        val attributions = pkgInfo?.attributions.orEmpty()
        val attrSummary = if (attributions.isEmpty()) {
            "None declared"
        } else {
            attributions.joinToString("; ") { attr ->
                "tag=${attr.tag}, labelRes=${attr.label}"
            }
        }

        val source = AttributionSource.myAttributionSource()
        val sourcePkg = source.packageName ?: "null"
        val sourceUid = source.uid
        val sourceTag = source.attributionTag ?: "None"

        val capability = Capability.Builder("actions.intent.OPEN_APP_FEATURE").build()
        val capParams = CapabilityParams.Builder("feature", "diagnostics")
            .addAlias("platform36")
            .build()
        val capSummary = "cap=${capability.name}, param=${capParams.name}=${capParams.value}, aliases=${capParams.aliases.joinToString()}"

        return AttributionAndCapabilityReport(
            isAttributionApiSupported = true,
            contextAttributionTag = contextTag,
            packageAttributionCount = attributions.size,
            packageAttributionsSummary = attrSummary,
            attributionSourcePackage = sourcePkg,
            attributionSourceUid = sourceUid,
            attributionSourceTag = sourceTag,
            capabilitySummary = capSummary,
            lastProbeStatus = "Inspected AttributionSource, ${attributions.size} PackageInfo attribution(s), & Capability",
        )
    }

    /**
     * Inspects [CrossProfileApps] (API 28+/30+), [PackageManager.getChangedPackages] (API 26+),
     * and [FontScaleConverter] (API 34+) for [seqNum] and [fontScale], updating [crossProfileChangedFont].
     */
    fun inspectCrossProfileChangedAndFont(
        seqNum: Int = 0,
        fontScale: Float = 1.5f,
    ): CrossProfileChangedAndFontReport =
        buildCrossProfileChangedAndFontReport(seqNum, fontScale).also {
            _crossProfileChangedFont.value = it
        }

    private fun buildCrossProfileChangedAndFontReport(
        seqNum: Int,
        fontScale: Float,
    ): CrossProfileChangedAndFontReport {
        var crossProfileSupported = false
        var targetProfiles = 0
        var canInteract = false
        var canRequest = false
        var intentSummary = "API 30+ required"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            crossProfileSupported = true
            val cpa = appContext.getSystemService(CrossProfileApps::class.java)
            if (cpa != null) {
                targetProfiles = runCatching { cpa.targetUserProfiles.size }.getOrDefault(0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    canInteract = runCatching { cpa.canInteractAcrossProfiles() }.getOrDefault(false)
                    canRequest = runCatching { cpa.canRequestInteractAcrossProfiles() }.getOrDefault(false)
                    intentSummary = runCatching {
                        val intent = cpa.createRequestInteractAcrossProfilesIntent()
                        intent.action ?: intent.toString()
                    }.getOrElse { "Gated (${it.javaClass.simpleName})" }
                }
            } else {
                intentSummary = "CrossProfileApps service unavailable"
            }
        }

        var changedSeq = -1
        var changedCount = 0
        var changedPreview = "API 26+ required"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val changed = runCatching { appContext.packageManager.getChangedPackages(seqNum) }.getOrNull()
            if (changed != null) {
                changedSeq = changed.sequenceNumber
                changedCount = changed.packageNames.size
                changedPreview = changed.packageNames.take(5).joinToString(", ").ifEmpty { "None" }
            } else {
                changedPreview = "No changes since seq=$seqNum"
            }
        }

        var nonLinearActive = false
        var convertedDp = "API 34+ required"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nonLinearActive = FontScaleConverter.isNonLinearFontScalingActive(fontScale)
            val dp = FontScaleConverter.forScale(fontScale)?.convertSpToDp(16f)
            convertedDp = dp?.let { "${"%.2f".format(it)} dp" } ?: "Linear (no converter)"
        }

        return CrossProfileChangedAndFontReport(
            isCrossProfileSupported = crossProfileSupported,
            targetProfileCount = targetProfiles,
            canInteractAcrossProfiles = canInteract,
            canRequestInteractAcrossProfiles = canRequest,
            crossProfileIntentSummary = intentSummary,
            changedPackagesSeqNum = changedSeq,
            changedPackagesCount = changedCount,
            changedPackagesPreview = changedPreview,
            probedFontScale = fontScale,
            isNonLinearFontScalingActive = nonLinearActive,
            converted16SpToDp = convertedDp,
            lastProbeStatus = "Probed CrossProfileApps, ChangedPackages(seq=$seqNum), & FontScaleConverter(${fontScale}x)",
        )
    }

    private fun LocaleList.toLanguageTagList(): List<String> =
        (0 until size()).map { idx -> get(idx).toLanguageTag() }
}
