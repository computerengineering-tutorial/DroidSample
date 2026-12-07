package com.example.droidsample.platform36

import android.content.Context
import android.content.Intent
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.ReadRecordsRequestUsingFilters
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.changelog.ChangeLogTokenRequest
import android.health.connect.changelog.ChangeLogsRequest
import android.health.connect.datatypes.ActiveCaloriesBurnedRecord
import android.health.connect.datatypes.ActivityIntensityRecord
import android.health.connect.datatypes.BloodGlucoseRecord
import android.health.connect.datatypes.DataOrigin
import android.health.connect.datatypes.HeartRateRecord as PlatformHeartRateRecord
import android.health.connect.datatypes.Metadata as PlatformMetadata
import android.health.connect.datatypes.StepsRecord as PlatformStepsRecord
import android.health.connect.datatypes.units.Energy
import android.os.Build
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Facade around [HealthConnectClient] for checking SDK availability, managing permissions,
 * and reading/writing steps, heart rate, and sleep session data.
 */
class HealthConnectLab(
    private val context: Context
) {
    private val appContext: Context = context.applicationContext

    private val _status = MutableStateFlow(
        HealthConnectStatus(sdkStatus = getSdkStatus())
    )

    /** Observable snapshot of Health Connect availability, permissions, and metrics. */
    val status: StateFlow<HealthConnectStatus> = _status.asStateFlow()

    private val _platformSummary = MutableStateFlow(createInitialPlatformSummary())

    /** Observable snapshot of platform [HealthConnectManager] (API 34–36) metrics and changelogs. */
    val platformSummary: StateFlow<PlatformHealthSummary> = _platformSummary.asStateFlow()

    private val directExecutor: Executor = Executor { runnable -> runnable.run() }

    /**
     * Full set of Health Connect permissions required by this lab:
     * read/write [StepsRecord], read [HeartRateRecord], and read [SleepSessionRecord].
     */
    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class)
    )

    /**
     * Checks whether Health Connect is available, requires an update, or is unsupported.
     */
    fun getSdkStatus(): HealthConnectSdkStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return HealthConnectSdkStatus.NOT_SUPPORTED
        }
        return when (HealthConnectClient.getSdkStatus(appContext)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectSdkStatus.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectSdkStatus.UPDATE_REQUIRED
            HealthConnectClient.SDK_UNAVAILABLE -> HealthConnectSdkStatus.NOT_INSTALLED
            else -> HealthConnectSdkStatus.NOT_SUPPORTED
        }
    }

    /**
     * Returns the set of currently granted Health Connect permissions, or empty if unavailable.
     */
    suspend fun getGrantedPermissions(): Set<String> {
        val client = getClientOrNull() ?: return emptySet()
        return runCatching {
            client.permissionController.getGrantedPermissions()
        }.getOrDefault(emptySet())
    }

    /**
     * Refreshes SDK status, granted permissions, and available health metrics into [status].
     */
    suspend fun refreshStatus(): HealthConnectStatus {
        val sdkStatus = getSdkStatus()
        if (sdkStatus != HealthConnectSdkStatus.AVAILABLE) {
            val unavailable = HealthConnectStatus(sdkStatus = sdkStatus)
            _status.value = unavailable
            return unavailable
        }

        val granted = getGrantedPermissions()
        val steps = if (HealthPermission.getReadPermission(StepsRecord::class) in granted) {
            readTodaySteps().getOrNull()
        } else {
            null
        }
        val heartRate = if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) {
            readLatestHeartRate().getOrNull()
        } else {
            null
        }
        val sleepMinutes = if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) {
            readRecentSleepMinutes().getOrNull()
        } else {
            null
        }

        val updated = HealthConnectStatus(
            sdkStatus = sdkStatus,
            grantedPermissions = granted,
            todaySteps = steps,
            latestHeartRateBpm = heartRate,
            sleepMinutes = sleepMinutes
        )
        _status.value = updated
        return updated
    }

    /**
     * Aggregates total step count from local midnight until now.
     */
    suspend fun readTodaySteps(): Result<Long> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Health Connect requires API 26+"))
        }
        val client = getClientOrNull()
            ?: return Result.failure(IllegalStateException("Health Connect SDK is not available"))
        return readTodayStepsApi26(client)
    }

    /**
     * Reads the most recent heart rate sample (in BPM) from the past 7 days, or null if none exist.
     */
    suspend fun readLatestHeartRate(): Result<Long?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Health Connect requires API 26+"))
        }
        val client = getClientOrNull()
            ?: return Result.failure(IllegalStateException("Health Connect SDK is not available"))
        return readLatestHeartRateApi26(client)
    }

    /**
     * Reads total sleep duration in minutes from [SleepSessionRecord]s over the past 24 hours.
     */
    suspend fun readRecentSleepMinutes(): Result<Long> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Health Connect requires API 26+"))
        }
        val client = getClientOrNull()
            ?: return Result.failure(IllegalStateException("Health Connect SDK is not available"))
        return readRecentSleepMinutesApi26(client)
    }

    /**
     * Inserts a manual [StepsRecord] for [count] steps over the last 15 minutes.
     */
    suspend fun insertSampleSteps(count: Long): Result<Unit> {
        if (count <= 0L) {
            return Result.failure(IllegalArgumentException("Step count must be positive"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Health Connect requires API 26+"))
        }
        val client = getClientOrNull()
            ?: return Result.failure(IllegalStateException("Health Connect SDK is not available"))
        return insertSampleStepsApi26(client, count)
    }

    private fun getClientOrNull(): HealthConnectClient? {
        if (getSdkStatus() != HealthConnectSdkStatus.AVAILABLE) return null
        return runCatching { HealthConnectClient.getOrCreate(appContext) }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun readTodayStepsApi26(client: HealthConnectClient): Result<Long> =
        runCatching {
            val zone = ZoneId.systemDefault()
            val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant()
            val now = Instant.now()
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startOfDay, now)
                )
            )
            response[StepsRecord.COUNT_TOTAL] ?: 0L
        }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun readLatestHeartRateApi26(client: HealthConnectClient): Result<Long?> =
        runCatching {
            val now = Instant.now()
            val weekAgo = now.minus(Duration.ofDays(7))
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(weekAgo, now),
                    ascendingOrder = false,
                    pageSize = 10
                )
            )
            response.records
                .flatMap { it.samples }
                .maxByOrNull { it.time }
                ?.beatsPerMinute
        }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun readRecentSleepMinutesApi26(client: HealthConnectClient): Result<Long> =
        runCatching {
            val now = Instant.now()
            val dayAgo = now.minus(Duration.ofHours(24))
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = SleepSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(dayAgo, now)
                )
            )
            response.records.sumOf { record ->
                Duration.between(record.startTime, record.endTime).toMinutes().coerceAtLeast(0L)
            }
        }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun insertSampleStepsApi26(
        client: HealthConnectClient,
        count: Long
    ): Result<Unit> = runCatching {
        val end = Instant.now()
        val start = end.minus(Duration.ofMinutes(15))
        val offset = ZoneId.systemDefault().rules.getOffset(end)
        val record = StepsRecord(
            count = count,
            startTime = start,
            endTime = end,
            startZoneOffset = offset,
            endZoneOffset = offset,
            metadata = Metadata.manualEntry()
        )
        client.insertRecords(listOf(record))
        Unit
    }

    /**
     * Builds an [Intent] to open the system Health Connect permissions management screen (API 34+).
     */
    fun buildManageHealthPermissionsIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        return Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS).apply {
            addCategory(HealthConnectManager.CATEGORY_HEALTH_PERMISSIONS)
            putExtra(Intent.EXTRA_PACKAGE_NAME, appContext.packageName)
        }
    }

    /**
     * Aggregates steps, heart rate, active calories, blood glucose, and (on API 36+) activity
     * intensity via the platform [HealthConnectManager] (API 34+).
     */
    suspend fun refreshPlatformHealthSummary(filterBySelfOrigin: Boolean = false): Result<PlatformHealthSummary> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Platform HealthConnectManager requires API 34+"))
        }
        return refreshPlatformHealthSummaryApi34(filterBySelfOrigin)
    }

    /**
     * Inserts a sample [android.health.connect.datatypes.StepsRecord] directly via platform [HealthConnectManager] (API 34+).
     */
    suspend fun insertPlatformSteps(count: Long): Result<Int> {
        if (count <= 0L) {
            return Result.failure(IllegalArgumentException("Step count must be positive"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Platform HealthConnectManager requires API 34+"))
        }
        return insertPlatformStepsApi34(count)
    }

    /**
     * Deletes today's [android.health.connect.datatypes.StepsRecord] entries via platform [HealthConnectManager] (API 34+).
     */
    suspend fun deletePlatformStepsToday(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Platform HealthConnectManager requires API 34+"))
        }
        return deletePlatformStepsTodayApi34()
    }

    /**
     * Requests a new incremental changelog token for steps, heart rate, and calories via [HealthConnectManager] (API 34+).
     */
    suspend fun requestChangeLogToken(): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("ChangeLogToken requires API 34+"))
        }
        return requestChangeLogTokenApi34()
    }

    /**
     * Polls incremental upserted records and deleted logs using the current or provided [token] (API 34+).
     */
    suspend fun pollChangeLogs(token: String? = _platformSummary.value.changeLogToken): Result<PlatformHealthSummary> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("ChangeLogs require API 34+"))
        }
        val activeToken = token?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Request a changelog token first"))
        return pollChangeLogsApi34(activeToken)
    }

    private fun createInitialPlatformSummary(): PlatformHealthSummary {
        val supported34 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        val supported36 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA
        return PlatformHealthSummary(
            isPlatformManagerSupported = supported34,
            isActivityIntensitySupported = supported36,
            managePermissionsIntentAction = if (supported34) HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS else "API 34+",
            healthPermissionsCategory = if (supported34) HealthConnectManager.CATEGORY_HEALTH_PERMISSIONS else "API 34+"
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun refreshPlatformHealthSummaryApi34(
        filterBySelfOrigin: Boolean
    ): Result<PlatformHealthSummary> = runCatching {
        val manager = appContext.getSystemService(HealthConnectManager::class.java)
            ?: error("HealthConnectManager unavailable")
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant()
        val weekAgo = now.minus(Duration.ofDays(7))
        val dayFilter = TimeInstantRangeFilter.Builder().setStartTime(startOfDay).setEndTime(now).build()
        val weekFilter = TimeInstantRangeFilter.Builder().setStartTime(weekAgo).setEndTime(now).build()
        val selfOrigin = DataOrigin.Builder().setPackageName(appContext.packageName).build()

        val stepsAgg = runCatching {
            val req = AggregateRecordsRequest.Builder<Long>(dayFilter)
                .addAggregationType(PlatformStepsRecord.STEPS_COUNT_TOTAL)
                .apply { if (filterBySelfOrigin) addDataOriginsFilter(selfOrigin) }
                .build()
            awaitOutcome<AggregateRecordsResponse<Long>> { r -> manager.aggregate(req, directExecutor, r) }
                .get(PlatformStepsRecord.STEPS_COUNT_TOTAL)
        }.getOrNull()

        val hrAgg = runCatching {
            val req = AggregateRecordsRequest.Builder<Long>(weekFilter)
                .addAggregationType(PlatformHeartRateRecord.BPM_AVG)
                .addAggregationType(PlatformHeartRateRecord.BPM_MAX)
                .addAggregationType(PlatformHeartRateRecord.BPM_MIN)
                .addAggregationType(PlatformHeartRateRecord.HEART_MEASUREMENTS_COUNT)
                .build()
            awaitOutcome<AggregateRecordsResponse<Long>> { r -> manager.aggregate(req, directExecutor, r) }
        }.getOrNull()

        val caloriesKcal = runCatching {
            val req = AggregateRecordsRequest.Builder<Energy>(dayFilter)
                .addAggregationType(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                .build()
            val energy = awaitOutcome<AggregateRecordsResponse<Energy>> { r ->
                manager.aggregate(req, directExecutor, r)
            }.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            // Exercise Energy.fromCalories & getInCalories; 1 kcal = 1000 cal
            val normalized = energy ?: Energy.fromCalories(0.0)
            normalized.inCalories / 1000.0
        }.getOrNull()

        val glucoseSummary = runCatching {
            val req = ReadRecordsRequestUsingFilters.Builder(BloodGlucoseRecord::class.java)
                .setTimeRangeFilter(weekFilter)
                .setAscending(false)
                .setPageSize(5)
                .build()
            val resp = awaitOutcome { r -> manager.readRecords(req, directExecutor, r) }
            resp.records.firstOrNull()?.let { rec ->
                "${rec.level} (meal=${rec.mealType}, rel=${rec.relationToMeal}, src=${rec.specimenSource})"
            }
        }.getOrNull()

        val stepsReadCount = runCatching {
            val req = ReadRecordsRequestUsingFilters.Builder(PlatformStepsRecord::class.java)
                .setTimeRangeFilter(dayFilter)
                .setAscending(false)
                .setPageSize(10)
                .apply { if (filterBySelfOrigin) addDataOrigins(selfOrigin) }
                .build()
            val resp = awaitOutcome { r -> manager.readRecords(req, directExecutor, r) }
            resp.records.sumOf { it.count }
        }.getOrNull()

        val hrReadLatest = runCatching {
            val req = ReadRecordsRequestUsingFilters.Builder(PlatformHeartRateRecord::class.java)
                .setTimeRangeFilter(weekFilter)
                .setAscending(false)
                .setPageSize(5)
                .build()
            awaitOutcome { r -> manager.readRecords(req, directExecutor, r) }
                .records.firstOrNull()?.samples?.lastOrNull()?.beatsPerMinute
        }.getOrNull()

        val caloriesReadFallback = runCatching {
            val req = ReadRecordsRequestUsingFilters.Builder(ActiveCaloriesBurnedRecord::class.java)
                .setTimeRangeFilter(dayFilter)
                .setPageSize(10)
                .build()
            awaitOutcome { r -> manager.readRecords(req, directExecutor, r) }
                .records.sumOf { it.energy.inCalories / 1000.0 }
        }.getOrNull()

        var intensityMinutes: Long? = null
        var moderateMinutes: Long? = null
        var vigorousMinutes: Long? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val intensity = readActivityIntensityApi36(manager, weekFilter)
            intensityMinutes = intensity.first
            moderateMinutes = intensity.second
            vigorousMinutes = intensity.third
        }

        val current = _platformSummary.value
        val updated = current.copy(
            isPlatformManagerSupported = true,
            isActivityIntensitySupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA,
            aggregatedSteps = stepsAgg ?: stepsReadCount,
            averageHeartRateBpm = hrAgg?.get(PlatformHeartRateRecord.BPM_AVG) ?: hrReadLatest,
            maxHeartRateBpm = hrAgg?.get(PlatformHeartRateRecord.BPM_MAX),
            minHeartRateBpm = hrAgg?.get(PlatformHeartRateRecord.BPM_MIN),
            heartRateMeasurementCount = hrAgg?.get(PlatformHeartRateRecord.HEART_MEASUREMENTS_COUNT),
            activeCaloriesKcal = caloriesKcal ?: caloriesReadFallback,
            activityIntensityMinutes = intensityMinutes,
            moderateDurationMinutes = moderateMinutes,
            vigorousDurationMinutes = vigorousMinutes,
            latestBloodGlucoseSummary = glucoseSummary ?: "No recent BloodGlucoseRecord",
            lastOperationStatus = "Aggregated platform HealthConnectManager (${Instant.now()})"
        )
        _platformSummary.value = updated
        updated
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private suspend fun readActivityIntensityApi36(
        manager: HealthConnectManager,
        filter: TimeInstantRangeFilter
    ): Triple<Long?, Long?, Long?> {
        val totalMinutes = runCatching {
            val req = AggregateRecordsRequest.Builder<Long>(filter)
                .addAggregationType(ActivityIntensityRecord.INTENSITY_MINUTES_TOTAL)
                .build()
            awaitOutcome { r -> manager.aggregate(req, directExecutor, r) }
                .get(ActivityIntensityRecord.INTENSITY_MINUTES_TOTAL)
        }.getOrNull()

        val modDuration = runCatching {
            val req = AggregateRecordsRequest.Builder<Duration>(filter)
                .addAggregationType(ActivityIntensityRecord.MODERATE_DURATION_TOTAL)
                .addAggregationType(ActivityIntensityRecord.VIGOROUS_DURATION_TOTAL)
                .addAggregationType(ActivityIntensityRecord.DURATION_TOTAL)
                .build()
            val resp = awaitOutcome { r -> manager.aggregate(req, directExecutor, r) }
            val mod = resp.get(ActivityIntensityRecord.MODERATE_DURATION_TOTAL)?.toMinutes()
            val vig = resp.get(ActivityIntensityRecord.VIGOROUS_DURATION_TOTAL)?.toMinutes()
            mod to vig
        }.getOrDefault(null to null)

        val readFallback = runCatching {
            val req = ReadRecordsRequestUsingFilters.Builder(ActivityIntensityRecord::class.java)
                .setTimeRangeFilter(filter)
                .setPageSize(10)
                .build()
            val records = awaitOutcome { r -> manager.readRecords(req, directExecutor, r) }.records
            val modCount = records.count { it.activityIntensityType == ActivityIntensityRecord.ACTIVITY_INTENSITY_TYPE_MODERATE }
            val vigCount = records.count { it.activityIntensityType == ActivityIntensityRecord.ACTIVITY_INTENSITY_TYPE_VIGOROUS }
            (modCount + vigCount).toLong()
        }.getOrNull()

        return Triple(totalMinutes ?: readFallback, modDuration.first, modDuration.second)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun insertPlatformStepsApi34(count: Long): Result<Int> = runCatching {
        val manager = appContext.getSystemService(HealthConnectManager::class.java)
            ?: error("HealthConnectManager unavailable")
        val end = Instant.now()
        val start = end.minus(Duration.ofMinutes(10))
        val metadata = PlatformMetadata.Builder().build()
        val record = PlatformStepsRecord.Builder(metadata, start, end, count).build()
        val response = awaitOutcome { r -> manager.insertRecords(listOf(record), directExecutor, r) }
        val insertedCount = response.records.size
        _platformSummary.value = _platformSummary.value.copy(
            lastOperationStatus = "Inserted $insertedCount platform StepsRecord(s)"
        )
        insertedCount
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun deletePlatformStepsTodayApi34(): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(HealthConnectManager::class.java)
            ?: error("HealthConnectManager unavailable")
        val zone = ZoneId.systemDefault()
        val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant()
        val filter = TimeInstantRangeFilter.Builder().setStartTime(startOfDay).setEndTime(Instant.now()).build()
        awaitOutcome { r -> manager.deleteRecords(PlatformStepsRecord::class.java, filter, directExecutor, r) }
        _platformSummary.value = _platformSummary.value.copy(
            lastOperationStatus = "Deleted today's platform StepsRecord entries"
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun requestChangeLogTokenApi34(): Result<String> = runCatching {
        val manager = appContext.getSystemService(HealthConnectManager::class.java)
            ?: error("HealthConnectManager unavailable")
        val origin = DataOrigin.Builder().setPackageName(appContext.packageName).build()
        val req = ChangeLogTokenRequest.Builder()
            .addRecordType(PlatformStepsRecord::class.java)
            .addRecordType(PlatformHeartRateRecord::class.java)
            .addRecordType(ActiveCaloriesBurnedRecord::class.java)
            .addDataOriginFilter(origin)
            .build()
        val token = awaitOutcome { r -> manager.getChangeLogToken(req, directExecutor, r) }.token
        _platformSummary.value = _platformSummary.value.copy(
            changeLogToken = token,
            lastOperationStatus = "Acquired changelog token"
        )
        token
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun pollChangeLogsApi34(token: String): Result<PlatformHealthSummary> = runCatching {
        val manager = appContext.getSystemService(HealthConnectManager::class.java)
            ?: error("HealthConnectManager unavailable")
        val req = ChangeLogsRequest.Builder(token).setPageSize(20).build()
        val resp = awaitOutcome { r -> manager.getChangeLogs(req, directExecutor, r) }
        val updated = _platformSummary.value.copy(
            changeLogToken = resp.nextChangesToken,
            upsertedRecordsCount = resp.upsertedRecords.size,
            deletedLogsCount = resp.deletedLogs.size,
            hasMoreChangeLogPages = resp.hasMorePages(),
            lastOperationStatus = "Polled changelogs: ${resp.upsertedRecords.size} upserted, ${resp.deletedLogs.size} deleted"
        )
        _platformSummary.value = updated
        updated
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun <T> awaitOutcome(
        block: (OutcomeReceiver<T, HealthConnectException>) -> Unit
    ): T = suspendCancellableCoroutine { cont ->
        block(object : OutcomeReceiver<T, HealthConnectException> {
            override fun onResult(result: T) {
                if (cont.isActive) cont.resume(result)
            }

            override fun onError(error: HealthConnectException) {
                if (cont.isActive) cont.resumeWithException(error)
            }
        })
    }
}
