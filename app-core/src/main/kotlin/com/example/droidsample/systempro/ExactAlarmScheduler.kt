package com.example.droidsample.systempro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wrapper around `AlarmManager` for exact-alarm capability checks, scheduling exact/alarm-clock
 * triggers, inspecting `nextAlarmClock`, and cancelling alarms.
 */
class ExactAlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private val _status = MutableStateFlow(readStatus())
    val status: StateFlow<ExactAlarmStatus> = _status.asStateFlow()

    /**
     * Returns `AlarmManager.canScheduleExactAlarms()` on API 31+, or `true` on earlier API levels.
     */
    fun canScheduleExactAlarms(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = alarmManager ?: return false
        return canScheduleExactAlarmsApi31(am)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun canScheduleExactAlarmsApi31(am: AlarmManager): Boolean =
        am.canScheduleExactAlarms()

    /**
     * Returns an `Intent` to request `SCHEDULE_EXACT_ALARM` permission on API 31+, or `null` otherwise.
     */
    fun createRequestExactAlarmPermissionIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    /**
     * Schedules an exact alarm allowed during Doze via `AlarmManager.setExactAndAllowWhileIdle`.
     */
    fun setExactAndAllowWhileIdle(
        triggerAtMillis: Long,
        operation: PendingIntent,
        alarmType: Int = AlarmManager.RTC_WAKEUP
    ): Result<Unit> {
        val am = alarmManager
            ?: return Result.failure(IllegalStateException("AlarmManager unavailable"))
        if (!canScheduleExactAlarms()) {
            return Result.failure(SecurityException("Exact alarm permission not granted"))
        }
        return runCatching {
            am.setExactAndAllowWhileIdle(alarmType, triggerAtMillis, operation)
            refreshStatus()
        }
    }

    /**
     * Schedules a user-visible alarm clock via `AlarmManager.setAlarmClock`.
     */
    fun setAlarmClock(
        triggerAtMillis: Long,
        showIntent: PendingIntent,
        operation: PendingIntent
    ): Result<Unit> {
        val am = alarmManager
            ?: return Result.failure(IllegalStateException("AlarmManager unavailable"))
        if (!canScheduleExactAlarms()) {
            return Result.failure(SecurityException("Exact alarm permission not granted"))
        }
        return runCatching {
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            am.setAlarmClock(info, operation)
            refreshStatus()
        }
    }

    /**
     * Returns the next scheduled `AlarmManager.AlarmClockInfo`, or `null` if none is set.
     */
    fun getNextAlarmClock(): AlarmManager.AlarmClockInfo? = alarmManager?.nextAlarmClock

    /**
     * Cancels a previously scheduled alarm matching [operation].
     */
    fun cancel(operation: PendingIntent): Result<Unit> {
        val am = alarmManager
            ?: return Result.failure(IllegalStateException("AlarmManager unavailable"))
        return runCatching {
            am.cancel(operation)
            refreshStatus()
        }
    }

    /**
     * Refreshes and emits the current [ExactAlarmStatus].
     */
    fun refreshStatus(): ExactAlarmStatus {
        val current = readStatus()
        _status.value = current
        return current
    }

    private fun readStatus(): ExactAlarmStatus {
        val canSchedule = canScheduleExactAlarms()
        val next = getNextAlarmClock()
        return ExactAlarmStatus(
            canScheduleExactAlarms = canSchedule,
            nextAlarmTriggerAtMs = next?.triggerTime,
            nextAlarmShowIntentPackage = next?.showIntent?.creatorPackage,
            requiresPermissionPrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canSchedule
        )
    }
}
