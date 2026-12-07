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
