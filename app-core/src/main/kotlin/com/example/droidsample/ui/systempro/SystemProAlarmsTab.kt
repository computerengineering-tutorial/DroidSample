package com.example.droidsample.ui.systempro

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.ExactAlarmScheduler
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlin.math.roundToInt

private const val REQ_EXACT_ALARM = 5201
private const val REQ_ALARM_CLOCK = 5202
private const val REQ_SHOW_ALARM_CLOCK = 5203

/**
 * Interactive tab for checking `AlarmManager.canScheduleExactAlarms()`, requesting exact-alarm
 * permission on API 31+, and scheduling/cancelling exact and alarm-clock triggers.
 */
@Composable
internal fun ExactAlarmsTab(
    scheduler: ExactAlarmScheduler,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val status by scheduler.status.collectAsStateWithLifecycle()

    var delaySeconds by remember { mutableFloatStateOf(30f) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val exactPendingIntent = remember(context) {
        buildAlarmBroadcastPendingIntent(context, REQ_EXACT_ALARM, "com.example.droidsample.ACTION_SYSTEM_PRO_EXACT_ALARM")
    }
    val alarmClockPendingIntent = remember(context) {
        buildAlarmBroadcastPendingIntent(context, REQ_ALARM_CLOCK, "com.example.droidsample.ACTION_SYSTEM_PRO_ALARM_CLOCK")
    }
    val showIntent = remember(context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setClassName(context.packageName, "com.example.droidsample.MainActivity")
        PendingIntent.getActivity(
            context,
            REQ_SHOW_ALARM_CLOCK,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    val delayInt = delaySeconds.roundToInt().coerceIn(5, 300)

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Exact Alarm Capability & Next Alarm",
                badge = {
                    LabStatusBadge(
                        text = if (status.canScheduleExactAlarms) "GRANTED" else "DENIED",
                        tone = if (status.canScheduleExactAlarms) LabTone.SUCCESS else LabTone.ERROR,
                    )
                },
            ) {
                LabKeyValueList(
                    "canScheduleExactAlarms()" to status.canScheduleExactAlarms.toString(),
                    "Requires Permission Prompt" to status.requiresPermissionPrompt.toString(),
                    "Next Alarm Clock Trigger" to (status.nextAlarmTriggerAtMs?.let { LabFormatters.formatTimestamp(it, withDate = true) } ?: "None"),
                    "Next Alarm Show Package" to (status.nextAlarmShowIntentPackage ?: "N/A"),
                )
                LabActionRow(
                    actions = buildList {
                        add(LabAction("Refresh Status", {
                            scheduler.refreshStatus()
                            feedback = "Alarm status refreshed"
                        }, style = LabActionStyle.OUTLINED))
                        if (status.requiresPermissionPrompt) {
                            add(LabAction("Grant Permission", {
                                val intent = scheduler.createRequestExactAlarmPermissionIntent()
                                if (intent != null) {
                                    runCatching {
                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    }.onFailure { error ->
                                        feedback = "Unable to open Settings: ${error.message}"
                                    }
                                }
                            }))
                        }
                    },
                )
            }
        }

        item {
            LabSectionCard(title = "Schedule & Cancel Alarms") {
                LabLabeledSlider(
                    label = "Trigger Delay (from now)",
                    value = delaySeconds,
                    onValueChange = { delaySeconds = it },
                    valueText = "${delayInt}s",
                    valueRange = 5f..300f,
                )
                LabQuickActions(
                    "Set Exact (Idle)" to {
                        val triggerAt = System.currentTimeMillis() + delayInt * 1_000L
                        feedback = scheduler.setExactAndAllowWhileIdle(
                            triggerAtMillis = triggerAt,
                            operation = exactPendingIntent,
                        ).fold(
                            onSuccess = { "Scheduled exact alarm for ${LabFormatters.formatTimestamp(triggerAt, withDate = true)}" },
                            onFailure = { "Exact alarm failed: ${it.message}" },
                        )
                    },
                    "Set Alarm Clock" to {
                        val triggerAt = System.currentTimeMillis() + delayInt * 1_000L
                        feedback = scheduler.setAlarmClock(
                            triggerAtMillis = triggerAt,
                            showIntent = showIntent,
                            operation = alarmClockPendingIntent,
                        ).fold(
                            onSuccess = { "Scheduled AlarmClock for ${LabFormatters.formatTimestamp(triggerAt, withDate = true)}" },
                            onFailure = { "AlarmClock failed: ${it.message}" },
                        )
                    },
                    style = LabActionStyle.FILLED,
                )
                LabQuickActions(
                    "Cancel Exact" to {
                        feedback = scheduler.cancel(exactPendingIntent).fold(
                            onSuccess = { "Cancelled exact alarm" },
                            onFailure = { "Cancel failed: ${it.message}" },
                        )
                    },
                    "Cancel Clock" to {
                        feedback = scheduler.cancel(alarmClockPendingIntent).fold(
                            onSuccess = { "Cancelled AlarmClock" },
                            onFailure = { "Cancel failed: ${it.message}" },
                        )
                    },
                    style = LabActionStyle.OUTLINED,
                )
                feedback?.let { LabBanner(message = it, tone = LabTone.INFO) }
            }
        }
    }
}

/**
 * Builds an immutable broadcast [PendingIntent] targeting this package for [action] and [requestCode].
 */
private fun buildAlarmBroadcastPendingIntent(
    context: Context,
    requestCode: Int,
    action: String,
): PendingIntent {
    val intent = Intent(action).setPackage(context.packageName)
    return PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
