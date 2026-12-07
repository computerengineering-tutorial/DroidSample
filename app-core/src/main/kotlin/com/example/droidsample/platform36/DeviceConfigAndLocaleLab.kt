package com.example.droidsample.platform36

import android.app.ActivityManager
import android.app.ApplicationStartInfo
import android.app.GrammaticalInflectionManager
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.icu.lang.UCharacter
import android.icu.math.BigDecimal as IcuBigDecimal
import android.icu.number.Notation
import android.icu.number.NumberFormatter
import android.icu.text.AlphabeticIndex
import android.icu.text.Bidi
import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.Transliterator
import android.icu.util.Currency
import android.icu.util.ULocale
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Facade for Android 13/14/15 device configuration, per-app locales ([LocaleManager]),
 * grammatical inflection ([GrammaticalInflectionManager]), and process startup diagnostics
 * ([ActivityManager.getHistoricalProcessStartReasons] / [ApplicationStartInfo]).
 */
class DeviceConfigAndLocaleLab(
    private val context: Context
) {
    private val appContext: Context = context.applicationContext

    private val _localeAndGrammarState = MutableStateFlow(readLocaleAndGrammarState())

    /** Observable state of per-app locales, system locales, and grammatical gender. */
    val localeAndGrammarState: StateFlow<LocaleAndGrammarState> = _localeAndGrammarState.asStateFlow()

    private val _startupDiagnostics = MutableStateFlow(readHistoricalStartReasons())

    /** Observable list of recent process start diagnostics (API 35+, empty on older versions). */
    val startupDiagnostics: StateFlow<List<AppStartupDiagnostics>> = _startupDiagnostics.asStateFlow()

    /**
     * Re-reads locale, grammatical gender, and process start diagnostics into their respective flows.
     */
    fun refreshAll() {
        _localeAndGrammarState.value = readLocaleAndGrammarState()
        _startupDiagnostics.value = readHistoricalStartReasons()
    }

    /**
     * Reads current per-app locales, system locales, and grammatical gender.
     */
    fun readLocaleAndGrammarState(): LocaleAndGrammarState {
        val perAppSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val grammarSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

        val perAppLocales = if (perAppSupported) {
            getApplicationLocalesApi33()
        } else {
            emptyList()
        }

        val systemLocales = if (perAppSupported) {
            getSystemLocalesApi33()
        } else {
            localeListToTags(appContext.resources.configuration.locales)
        }

        val gender = if (grammarSupported) {
            getGrammaticalGenderApi34()
        } else {
            GrammaticalGender.UNSUPPORTED
        }

        return LocaleAndGrammarState(
            perAppLocales = perAppLocales,
            systemLocales = systemLocales,
            grammaticalGender = gender,
            isPerAppLocaleSupported = perAppSupported,
            isGrammaticalInflectionSupported = grammarSupported
        )
    }

    /**
     * Sets per-app locales via [LocaleManager] (API 33+).
     * Pass an empty string (`""`) to clear per-app overrides and follow system locales.
     */
    fun setApplicationLocales(languageTags: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(
                UnsupportedOperationException("LocaleManager requires Android 13 (API 33+)")
            )
        }
        return runCatching {
            setApplicationLocalesApi33(languageTags)
            _localeAndGrammarState.value = readLocaleAndGrammarState()
        }
    }

    /**
     * Sets the requested application grammatical gender via [GrammaticalInflectionManager] (API 34+).
     */
    fun setGrammaticalGender(gender: GrammaticalGender): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(
                UnsupportedOperationException(
                    "GrammaticalInflectionManager requires Android 14 (API 34+)"
                )
            )
        }
        if (gender == GrammaticalGender.UNSUPPORTED) {
            return Result.failure(IllegalArgumentException("Cannot apply UNSUPPORTED gender"))
        }
        return runCatching {
            setGrammaticalGenderApi34(gender)
            _localeAndGrammarState.value = readLocaleAndGrammarState()
        }
    }

    /**
     * Queries [ActivityManager.getHistoricalProcessStartReasons] (API 35+) and maps each
     * [ApplicationStartInfo] entry into [AppStartupDiagnostics].
     */
    fun readHistoricalStartReasons(maxNum: Int = DEFAULT_MAX_START_REASONS): List<AppStartupDiagnostics> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return emptyList()
        }
        return readHistoricalStartReasonsApi35(maxNum.coerceAtLeast(1))
    }

    /**
     * Returns the most recent [AppStartupDiagnostics] entry, or an unsupported placeholder on API < 35.
     */
    fun getLatestStartupDiagnostics(): AppStartupDiagnostics {
        return readHistoricalStartReasons(maxNum = 1).firstOrNull()
            ?: AppStartupDiagnostics(
                isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
            )
    }

    /**
     * Exercises ICU localization, formatting, transliteration, indexing, bidi, character properties,
     * and high-precision math (`ULocale`, `NumberFormatter`, `RelativeDateTimeFormatter`, `Transliterator`,
     * `AlphabeticIndex`, `Bidi`, `UCharacter`, and `android.icu.math.BigDecimal`).
     */
    fun probeIcuLocalization(
        languageTag: String = "en-IN",
        sampleText: String = "Café 東京 2026",
        amount: Double = 1_234_567.0,
        currencyCode: String = "INR",
    ): IcuLocalizationProbeResult {
        val safeTag = languageTag.trim().ifBlank { "en-IN" }
        val safeText = sampleText.ifBlank { "Android 16" }
        val safeCurrency = currencyCode.trim().uppercase().ifBlank { "INR" }

        val uLocale = ULocale.forLanguageTag(safeTag)
        val likely = ULocale.addLikelySubtags(uLocale)
        val minimized = ULocale.minimizeSubtags(likely)

        val numberSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val compactCurrency = if (numberSupported) {
            formatCompactCurrencyApi30(uLocale, amount, safeCurrency)
        } else {
            "API 30+ required"
        }

        val relativeTime = runCatching {
            RelativeDateTimeFormatter.getInstance(uLocale).format(
                2.0,
                RelativeDateTimeFormatter.Direction.NEXT,
                RelativeDateTimeFormatter.RelativeUnit.DAYS,
            )
        }.getOrElse { "Unavailable (${it.message})" }

        val transliteratorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val transliterated = if (transliteratorSupported) {
            transliterateApi29(safeText)
        } else {
            "API 29+ required"
        }

        val bucketLabel = runCatching {
            val index = AlphabeticIndex<String>(uLocale).addLabels(uLocale).buildImmutableIndex()
            val bucketIdx = index.getBucketIndex(safeText)
            index.getBucket(bucketIdx)?.label ?: "#"
        }.getOrElse { "?" }

        val bidiDirection = runCatching {
            val bidi = Bidi(safeText, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
            when (bidi.direction) {
                Bidi.LTR -> "LTR"
                Bidi.RTL -> "RTL"
                Bidi.MIXED -> "MIXED"
                else -> "OTHER(${bidi.direction})"
            }
        }.getOrElse { "ERR" }

        val firstCp = safeText.codePointAt(0)
        val charType = UCharacter.getType(firstCp)
        val charDir = UCharacter.getDirection(firstCp)
        val uCharSummary = "U+%04X (type=$charType, dir=$charDir)".format(firstCp)

        val bigDecimalResult = runCatching {
            val decAmount = IcuBigDecimal.valueOf(amount)
            val divisor = IcuBigDecimal.valueOf(3L)
            decAmount.divide(divisor, 4, IcuBigDecimal.ROUND_HALF_UP).toString()
        }.getOrElse { "ERR" }

        return IcuLocalizationProbeResult(
            localeTag = uLocale.toLanguageTag(),
            displayLanguage = uLocale.displayLanguage.ifBlank { "—" },
            script = uLocale.script.ifBlank { "—" },
            likelySubtagsTag = likely.toLanguageTag(),
            minimizedSubtagsTag = minimized.toLanguageTag(),
            formattedCurrencyCompact = compactCurrency,
            numberFormatterSupported = numberSupported,
            relativeTimeText = relativeTime,
            transliteratedText = transliterated,
            transliteratorSupported = transliteratorSupported,
            alphabeticBucketLabel = bucketLabel,
            bidiDirectionLabel = bidiDirection,
            uCharacterSummary = uCharSummary,
            icuBigDecimalResult = "$amount / 3 = $bigDecimalResult",
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun formatCompactCurrencyApi30(
        uLocale: ULocale,
        amount: Double,
        currencyCode: String,
    ): String = runCatching {
        val currency = Currency.getInstance(currencyCode)
        NumberFormatter.withLocale(uLocale)
            .notation(Notation.compactShort())
            .unit(currency)
            .format(amount)
            .toString()
    }.getOrElse { "Error: ${it.message}" }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun transliterateApi29(text: String): String = runCatching {
        Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(text)
    }.getOrElse { "Error: ${it.message}" }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun getApplicationLocalesApi33(): List<String> {
        val manager = appContext.getSystemService(LocaleManager::class.java) ?: return emptyList()
        return localeListToTags(manager.applicationLocales)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun getSystemLocalesApi33(): List<String> {
        val manager = appContext.getSystemService(LocaleManager::class.java) ?: return emptyList()
        return localeListToTags(manager.systemLocales)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun setApplicationLocalesApi33(languageTags: String) {
        val manager = appContext.getSystemService(LocaleManager::class.java)
            ?: throw IllegalStateException("LocaleManager system service unavailable")
        val locales = if (languageTags.isBlank()) {
            LocaleList.getEmptyLocaleList()
        } else {
            LocaleList.forLanguageTags(languageTags)
        }
        manager.applicationLocales = locales
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun getGrammaticalGenderApi34(): GrammaticalGender {
        val manager = appContext.getSystemService(GrammaticalInflectionManager::class.java)
            ?: return GrammaticalGender.UNSUPPORTED
        return when (manager.applicationGrammaticalGender) {
            Configuration.GRAMMATICAL_GENDER_NEUTRAL -> GrammaticalGender.NEUTRAL
            Configuration.GRAMMATICAL_GENDER_FEMININE -> GrammaticalGender.FEMININE
            Configuration.GRAMMATICAL_GENDER_MASCULINE -> GrammaticalGender.MASCULINE
            Configuration.GRAMMATICAL_GENDER_NOT_SPECIFIED -> GrammaticalGender.NOT_SPECIFIED
            else -> GrammaticalGender.NOT_SPECIFIED
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun setGrammaticalGenderApi34(gender: GrammaticalGender) {
        val manager = appContext.getSystemService(GrammaticalInflectionManager::class.java)
            ?: throw IllegalStateException("GrammaticalInflectionManager system service unavailable")
        val platformGender = when (gender) {
            GrammaticalGender.NOT_SPECIFIED -> Configuration.GRAMMATICAL_GENDER_NOT_SPECIFIED
            GrammaticalGender.NEUTRAL -> Configuration.GRAMMATICAL_GENDER_NEUTRAL
            GrammaticalGender.FEMININE -> Configuration.GRAMMATICAL_GENDER_FEMININE
            GrammaticalGender.MASCULINE -> Configuration.GRAMMATICAL_GENDER_MASCULINE
            GrammaticalGender.UNSUPPORTED -> Configuration.GRAMMATICAL_GENDER_NOT_SPECIFIED
        }
        manager.setRequestedApplicationGrammaticalGender(platformGender)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun readHistoricalStartReasonsApi35(maxNum: Int): List<AppStartupDiagnostics> {
        val activityManager = appContext.getSystemService(ActivityManager::class.java)
            ?: return emptyList()
        return runCatching {
            activityManager.getHistoricalProcessStartReasons(maxNum).map { info ->
                AppStartupDiagnostics(
                    startReason = mapStartReason(info.reason),
                    launchMode = mapLaunchMode(info.launchMode),
                    wasForceStopped = info.wasForceStopped(),
                    startupTimestampsMs = info.startupTimestamps.entries.associate { (key, nanos) ->
                        mapTimestampKey(key) to (nanos / NANOS_PER_MILLI)
                    },
                    isSupported = true
                )
            }
        }.getOrDefault(emptyList())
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
        ApplicationStartInfo.START_REASON_OTHER -> "OTHER"
        ApplicationStartInfo.START_REASON_PUSH -> "PUSH"
        ApplicationStartInfo.START_REASON_SERVICE -> "SERVICE"
        ApplicationStartInfo.START_REASON_START_ACTIVITY -> "START_ACTIVITY"
        else -> "UNKNOWN($reason)"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun mapLaunchMode(launchMode: Int): String = when (launchMode) {
        ApplicationStartInfo.LAUNCH_MODE_STANDARD -> "STANDARD"
        ApplicationStartInfo.LAUNCH_MODE_SINGLE_INSTANCE -> "SINGLE_INSTANCE"
        ApplicationStartInfo.LAUNCH_MODE_SINGLE_TASK -> "SINGLE_TASK"
        ApplicationStartInfo.LAUNCH_MODE_SINGLE_TOP -> "SINGLE_TOP"
        ApplicationStartInfo.LAUNCH_MODE_SINGLE_INSTANCE_PER_TASK -> "SINGLE_INSTANCE_PER_TASK"
        else -> "UNKNOWN($launchMode)"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun mapTimestampKey(key: Int): String = when (key) {
        ApplicationStartInfo.START_TIMESTAMP_LAUNCH -> "LAUNCH"
        ApplicationStartInfo.START_TIMESTAMP_FORK -> "FORK"
        ApplicationStartInfo.START_TIMESTAMP_BIND_APPLICATION -> "BIND_APPLICATION"
        ApplicationStartInfo.START_TIMESTAMP_APPLICATION_ONCREATE -> "APPLICATION_ONCREATE"
        ApplicationStartInfo.START_TIMESTAMP_FIRST_FRAME -> "FIRST_FRAME"
        ApplicationStartInfo.START_TIMESTAMP_FULLY_DRAWN -> "FULLY_DRAWN"
        else -> "TIMESTAMP_$key"
    }

    private fun localeListToTags(localeList: LocaleList): List<String> =
        List(localeList.size()) { index -> localeList[index].toLanguageTag() }

    companion object {
        private const val DEFAULT_MAX_START_REASONS = 10
        private const val NANOS_PER_MILLI = 1_000_000L
    }
}
