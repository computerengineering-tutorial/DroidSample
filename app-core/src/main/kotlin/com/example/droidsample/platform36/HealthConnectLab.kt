package com.example.droidsample.platform36

import android.content.Context
import android.os.Build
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
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
}
