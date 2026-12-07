package com.example.droidsample.platform36

/**
 * Availability state of the Health Connect SDK on the current device.
 */
enum class HealthConnectSdkStatus {
    AVAILABLE,
    NOT_INSTALLED,
    UPDATE_REQUIRED,
    NOT_SUPPORTED
}

/**
 * Snapshot of Health Connect availability, permissions, and recent health metrics.
 */
data class HealthConnectStatus(
    val sdkStatus: HealthConnectSdkStatus = HealthConnectSdkStatus.NOT_SUPPORTED,
    val grantedPermissions: Set<String> = emptySet(),
    val todaySteps: Long? = null,
    val latestHeartRateBpm: Long? = null,
    val sleepMinutes: Long? = null,
    val errorMessage: String? = null
) {
    val isAvailable: Boolean
        get() = sdkStatus == HealthConnectSdkStatus.AVAILABLE
}

/**
 * Granularity of media library access granted to the application.
 */
enum class PhotoAccessGranularity {
    FULL,
    PARTIAL_USER_SELECTED,
    DENIED
}

/**
 * Diagnostics for the most recent (or historical) process start from Android 15+ [android.app.ApplicationStartInfo].
 */
data class AppStartupDiagnostics(
    val startReason: String = "UNAVAILABLE",
    val launchMode: String = "UNAVAILABLE",
    val wasForceStopped: Boolean = false,
    val startupTimestampsMs: Map<String, Long> = emptyMap(),
    val isSupported: Boolean = false
)

/**
 * Grammatical gender options supported by Android 14+ [android.app.GrammaticalInflectionManager].
 */
enum class GrammaticalGender {
    NOT_SPECIFIED,
    NEUTRAL,
    FEMININE,
    MASCULINE,
    UNSUPPORTED
}

/**
 * Snapshot of per-app locales, system locales, and grammatical gender configuration.
 */
data class LocaleAndGrammarState(
    val perAppLocales: List<String> = emptyList(),
    val systemLocales: List<String> = emptyList(),
    val grammaticalGender: GrammaticalGender = GrammaticalGender.UNSUPPORTED,
    val isPerAppLocaleSupported: Boolean = false,
    val isGrammaticalInflectionSupported: Boolean = false
)

/**
 * Snapshot of platform [android.health.connect.HealthConnectManager] (API 34–36) aggregations,
 * record reads, and incremental changelog state.
 */
data class PlatformHealthSummary(
    val isPlatformManagerSupported: Boolean = false,
    val isActivityIntensitySupported: Boolean = false,
    val aggregatedSteps: Long? = null,
    val averageHeartRateBpm: Long? = null,
    val maxHeartRateBpm: Long? = null,
    val minHeartRateBpm: Long? = null,
    val heartRateMeasurementCount: Long? = null,
    val activeCaloriesKcal: Double? = null,
    val activityIntensityMinutes: Long? = null,
    val moderateDurationMinutes: Long? = null,
    val vigorousDurationMinutes: Long? = null,
    val latestBloodGlucoseSummary: String? = null,
    val changeLogToken: String? = null,
    val upsertedRecordsCount: Int = 0,
    val deletedLogsCount: Int = 0,
    val hasMoreChangeLogPages: Boolean = false,
    val managePermissionsIntentAction: String = "",
    val healthPermissionsCategory: String = "",
    val lastOperationStatus: String = "Idle"
)

/**
 * Snapshot of grouped Health Connect aggregations, record updates, extended datatypes
 * (BloodPressure, BodyFat, BasalBodyTemperature, BasalMetabolicRate, SleepSession, ExerciseSession),
 * and Personal Health Records / FHIR (API 36) diagnostics.
 */
data class HealthGroupedAndExtendedSnapshot(
    val isGroupedAggregationSupported: Boolean = false,
    val isMedicalRecordsSupported: Boolean = false,
    val durationBucketCount: Int = 0,
    val durationBucketsSummary: String = "None",
    val periodBucketCount: Int = 0,
    val periodBucketsSummary: String = "None",
    val lastUpdatedRecordStatus: String = "Not updated",
    val bloodPressureSummary: String = "None",
    val bodyFatPercent: Double? = null,
    val basalTempCelsius: Double? = null,
    val basalMetabolicWatts: Double? = null,
    val sleepSessionMinutes: Long? = null,
    val exerciseSessionSummary: String = "None",
    val medicalDataSourceCount: Int = 0,
    val medicalResourceCount: Int = 0,
    val medicalFhirSummary: String = "Not probed",
    val lastOperationStatus: String = "Idle"
)

/**
 * Snapshot of ICU localization, formatting, transliteration, bidi, and math probes.
 *
 * @property localeTag Canonical BCP-47 tag resolved from [android.icu.util.ULocale.forLanguageTag].
 * @property displayLanguage Localized language name from [android.icu.util.ULocale.getDisplayLanguage].
 * @property script Script subtag from [android.icu.util.ULocale.getScript].
 * @property likelySubtagsTag Expanded tag from [android.icu.util.ULocale.addLikelySubtags].
 * @property minimizedSubtagsTag Minimized tag from [android.icu.util.ULocale.minimizeSubtags].
 * @property formattedCurrencyCompact Compact currency string from [android.icu.number.NumberFormatter] (API 30+).
 * @property numberFormatterSupported Whether [android.icu.number.NumberFormatter] is supported (API 30+).
 * @property relativeTimeText Relative date/time output from [android.icu.text.RelativeDateTimeFormatter].
 * @property transliteratedText Latin-ASCII transliteration from [android.icu.text.Transliterator] (API 29+).
 * @property transliteratorSupported Whether [android.icu.text.Transliterator] is supported (API 29+).
 * @property alphabeticBucketLabel Bucket label resolved by [android.icu.text.AlphabeticIndex].
 * @property bidiDirectionLabel Base direction resolved by [android.icu.text.Bidi].
 * @property uCharacterSummary Unicode category and directionality from [android.icu.lang.UCharacter].
 * @property icuBigDecimalResult High-precision division result from [android.icu.math.BigDecimal].
 */
data class IcuLocalizationProbeResult(
    val localeTag: String,
    val displayLanguage: String,
    val script: String,
    val likelySubtagsTag: String,
    val minimizedSubtagsTag: String,
    val formattedCurrencyCompact: String,
    val numberFormatterSupported: Boolean,
    val relativeTimeText: String,
    val transliteratedText: String,
    val transliteratorSupported: Boolean,
    val alphabeticBucketLabel: String,
    val bidiDirectionLabel: String,
    val uCharacterSummary: String,
    val icuBigDecimalResult: String,
)
