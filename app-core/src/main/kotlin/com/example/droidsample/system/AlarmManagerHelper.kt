package com.example.droidsample.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.annotation.RequiresApi

/**
 * Summary of the next scheduled system alarm clock from [AlarmManager.getNextAlarmClock].
 *
 * @property hasNextAlarm Whether a next alarm clock is scheduled on the device.
 * @property triggerTimeMillis Epoch timestamp of the next alarm clock (`0L` if none).
 * @property showIntentCreator Package name of the [PendingIntent] creator or `"None"`.
 */
data class NextAlarmClockSummary(
    val hasNextAlarm: Boolean,
    val triggerTimeMillis: Long,
    val showIntentCreator: String,
)

/**
 * Handles scheduling of exact and inexact alarms via AlarmManager.
 * Complies with Android 12+ (API 31+) SCHEDULE_EXACT_ALARM restrictions.
 */
object AlarmManagerHelper {

    const val ACTION_ALARM_TRIGGERED = "com.example.droidsample.action.ALARM_TRIGGERED"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"

    /**
     * Checks if the app has permission to schedule exact alarms (Android 12+).
     */
    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            alarmManager?.canScheduleExactAlarms() ?: false
        } else {
            true
        }
    }

    /**
     * Intent to open system settings for exact alarm permission.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun createRequestExactAlarmPermissionIntent(context: Context): Intent {
        return Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    /**
     * Schedules an exact alarm that fires even in Doze / Idle mode.
     */
    fun scheduleExactAlarm(
        context: Context,
        triggerAfterSeconds: Long,
        alarmId: Int = 101,
        label: String = "Exact Alarm Test"
    ): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            return false
        }

        val triggerAtMillis = System.currentTimeMillis() + (triggerAfterSeconds * 1000)
        val pendingIntent = createAlarmPendingIntent(context, alarmId, label)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setExact(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
            return true
        } catch (e: SecurityException) {
            e.printStackTrace()
            return false
        }
    }

    /**
     * Schedules an inexact battery-friendly alarm.
     */
    fun scheduleInexactAlarm(
        context: Context,
        triggerAfterSeconds: Long,
        alarmId: Int = 102,
        label: String = "Inexact Alarm Test"
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMillis = SystemClock.elapsedRealtime() + (triggerAfterSeconds * 1000)
        val pendingIntent = createAlarmPendingIntent(context, alarmId, label)

        alarmManager.set(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    /**
     * Cancels an existing scheduled alarm.
     */
    fun cancelAlarm(context: Context, alarmId: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = createAlarmPendingIntent(context, alarmId, "cancel")
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    /**
     * Queries [AlarmManager.getNextAlarmClock] for the next user-visible alarm clock.
     */
    fun getNextAlarmClockSummary(context: Context): NextAlarmClockSummary {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return NextAlarmClockSummary(false, 0L, "Unavailable")
        val info = alarmManager.nextAlarmClock
            ?: return NextAlarmClockSummary(false, 0L, "None")
        return NextAlarmClockSummary(
            hasNextAlarm = true,
            triggerTimeMillis = info.triggerTime,
            showIntentCreator = info.showIntent?.creatorPackage ?: "Unknown",
        )
    }

    /**
     * Schedules a user-visible [AlarmManager.AlarmClockInfo] alarm via `setAlarmClock`.
     */
    fun scheduleAlarmClock(
        context: Context,
        triggerAfterSeconds: Long,
        alarmId: Int = 103,
        label: String = "AlarmClock Info",
    ): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            return false
        }
        val triggerAtMillis = System.currentTimeMillis() + (triggerAfterSeconds * 1000)
        val pendingIntent = createAlarmPendingIntent(context, alarmId, label)
        val showIntent = PendingIntent.getBroadcast(
            context,
            alarmId + 1000,
            Intent(ACTION_ALARM_TRIGGERED).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), pendingIntent)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Schedules a windowed alarm using [AlarmManager.OnAlarmListener] on API 31+ (or
     * [PendingIntent] fallback on older releases).
     */
    fun scheduleWindowAlarm(
        context: Context,
        windowStartSeconds: Long = 3L,
        windowLengthSeconds: Long = 5L,
        tag: String = "droidsample_window_alarm",
        onFired: (String) -> Unit = {},
    ): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val startMillis = SystemClock.elapsedRealtime() + (windowStartSeconds * 1000)
        val lengthMillis = windowLengthSeconds * 1000
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = AlarmManager.OnAlarmListener {
                onFired("Window alarm '$tag' fired at ${SystemClock.elapsedRealtime()}ms")
            }
            alarmManager.setWindow(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                startMillis,
                lengthMillis,
                tag,
                context.mainExecutor,
                listener,
            )
            true
        } else {
            val pendingIntent = createAlarmPendingIntent(context, 104, tag)
            alarmManager.setWindow(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                startMillis,
                lengthMillis,
                pendingIntent,
            )
            true
        }
    }

    /**
     * Cancels all alarms registered by this app using `AlarmManager.cancelAll()` (API 34+)
     * or individual known IDs on older releases.
     */
    fun cancelAllAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            alarmManager.cancelAll()
        } else {
            cancelAlarm(context, 101)
            cancelAlarm(context, 102)
            cancelAlarm(context, 103)
            cancelAlarm(context, 104)
            cancelAlarm(context, 105)
            cancelAlarm(context, 106)
            cancelAlarm(context, 107)
        }
        return true
    }

    /**
     * Schedules an alarm using [AlarmManager.setAndAllowWhileIdle] that fires even in Doze mode.
     */
    fun scheduleIdleAllowingAlarm(
        context: Context,
        triggerAfterSeconds: Long = 10L,
        alarmId: Int = 105,
        label: String = "Doze-Allowing Alarm",
    ): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val triggerAtMillis = SystemClock.elapsedRealtime() + (triggerAfterSeconds * 1000)
        val pendingIntent = createAlarmPendingIntent(context, alarmId, label)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtMillis,
            pendingIntent,
        )
        return true
    }

    /**
     * Schedules an inexact repeating alarm via [AlarmManager.setInexactRepeating].
     */
    fun scheduleInexactRepeatingDemo(
        context: Context,
        intervalMillis: Long = AlarmManager.INTERVAL_FIFTEEN_MINUTES,
        alarmId: Int = 106,
        label: String = "Inexact Repeating Alarm",
    ): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val triggerAtMillis = SystemClock.elapsedRealtime() + 15_000L
        val pendingIntent = createAlarmPendingIntent(context, alarmId, label)
        alarmManager.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtMillis,
            intervalMillis,
            pendingIntent,
        )
        return true
    }

    /**
     * Schedules a repeating alarm via [AlarmManager.setRepeating].
     */
    fun scheduleRepeatingDemo(
        context: Context,
        intervalMillis: Long = 60_000L,
        alarmId: Int = 107,
        label: String = "Repeating Alarm",
    ): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val triggerAtMillis = SystemClock.elapsedRealtime() + 15_000L
        val pendingIntent = createAlarmPendingIntent(context, alarmId, label)
        alarmManager.setRepeating(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtMillis,
            intervalMillis,
            pendingIntent,
        )
        return true
    }

    /**
     * Returns a concise summary of [AlarmManager.canScheduleExactAlarms] (API 31+) and
     * whether a user-visible [AlarmManager.getNextAlarmClock] is registered.
     */
    fun getExactAlarmStateSummary(context: Context): String {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return "AlarmManager unavailable"
        val exactStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) "EXACT_ALLOWED" else "EXACT_DENIED"
        } else {
            "PRE_S_ALLOWED"
        }
        val next = alarmManager.nextAlarmClock
        val nextLabel = if (next != null) "nextAlarm=${next.triggerTime}" else "nextAlarm=none"
        return "$exactStatus | $nextLabel"
    }

    private fun createAlarmPendingIntent(context: Context, alarmId: Int, label: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGERED
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_LABEL, label)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/**
 * BroadcastReceiver triggered by AlarmManager.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val alarmId = intent?.getIntExtra(AlarmManagerHelper.EXTRA_ALARM_ID, -1) ?: -1
        val label = intent?.getStringExtra(AlarmManagerHelper.EXTRA_ALARM_LABEL) ?: "Scheduled Alarm"

        // Log to SystemBroadcastReceiver
        SystemBroadcastReceiver.recordEvent(
            SystemBroadcastEvent(
                id = System.currentTimeMillis(),
                timestamp = System.currentTimeMillis(),
                action = AlarmManagerHelper.ACTION_ALARM_TRIGGERED,
                summary = "Alarm #$alarmId triggered: $label",
                category = EventCategory.ALARM,
                extras = mapOf("alarmId" to alarmId.toString(), "label" to label)
            )
        )

        // Show a high priority notification
        NotificationHelper.postStandardNotification(
            context = context,
            title = "Alarm Alert: $label",
            message = "Scheduled alarm #$alarmId fired at ${System.currentTimeMillis()}",
            channelId = NotificationHelper.CHANNEL_ID_HIGH
        )
    }
}
