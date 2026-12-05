package com.example.droidsample.platform36

import android.app.ActivityManager
import android.app.ApplicationStartInfo
import android.app.GrammaticalInflectionManager
import android.app.LocaleConfig
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.LocaleList
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor
import java.util.function.Consumer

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
    val timestampsMs: Map<String, Long>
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

    private var completionListener: Any? = null

    /**
     * Refreshes locale, grammatical inflection, and ActivityManager startup snapshots.
     */
    fun refreshAll() {
        _localeSnapshot.value = readLocaleSnapshot()
        _grammarSnapshot.value = readGrammarSnapshot()
        _startupSnapshot.value = readStartupSnapshot(
            latestCompletion = _startupSnapshot.value.latestCompletionStart
        )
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

        return StartInfoRecord(
            processName = info.processName,
            reasonLabel = reasonLabel,
            startTypeLabel = startTypeLabel,
            launchModeLabel = launchModeLabel,
            startupStateLabel = startupStateLabel,
            wasForceStopped = info.wasForceStopped(),
            timestampsMs = timestamps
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
        else -> "STAGE_$key"
    }

    private fun LocaleList.toLanguageTagList(): List<String> =
        (0 until size()).map { idx -> get(idx).toLanguageTag() }
}
