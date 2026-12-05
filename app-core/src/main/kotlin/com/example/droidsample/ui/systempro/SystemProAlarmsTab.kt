package com.example.droidsample.ui.systempro

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.ExactAlarmScheduler
import kotlin.math.roundToInt

private const val REQ_EXACT_ALARM = 5201
private const val REQ_ALARM_CLOCK = 5202
private const val REQ_SHOW_ALARM_CLOCK = 5203

/**
 * Interactive tab for checking `AlarmManager.canScheduleExactAlarms()`, requesting exact-alarm
 * permission on API 31+, and scheduling/cancelling exact & alarm-clock triggers.
 */
@Composable
internal fun ExactAlarmsTab(
    scheduler: ExactAlarmScheduler,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val status by scheduler.status.collectAsStateWithLifecycle()

    var delaySeconds by remember { mutableFloatStateOf(30f) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val exactPendingIntent = remember(context) {
        buildAlarmBroadcastPendingIntent(
            context = context,
            requestCode = REQ_EXACT_ALARM,
            action = "com.example.droidsample.ACTION_SYSTEM_PRO_EXACT_ALARM"
        )
    }
    val alarmClockPendingIntent = remember(context) {
        buildAlarmBroadcastPendingIntent(
            context = context,
            requestCode = REQ_ALARM_CLOCK,
            action = "com.example.droidsample.ACTION_SYSTEM_PRO_ALARM_CLOCK"
        )
    }
    val showIntent = remember(context) {
        val launch = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?: Intent().setClassName(context.packageName, "com.example.droidsample.MainActivity")
        PendingIntent.getActivity(
            context,
            REQ_SHOW_ALARM_CLOCK,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SystemProSectionCard(
                title = "Exact Alarm Capability & Next Alarm",
                trailing = {
                    SystemProStatusChip(
                        text = if (status.canScheduleExactAlarms) "GRANTED" else "DENIED",
                        containerColor = if (status.canScheduleExactAlarms) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        contentColor = if (status.canScheduleExactAlarms) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                }
            ) {
                SystemProKeyValueRow(
                    label = "canScheduleExactAlarms()",
                    value = status.canScheduleExactAlarms.toString()
                )
                SystemProKeyValueRow(
                    label = "Requires Permission Prompt",
                    value = status.requiresPermissionPrompt.toString()
                )
                SystemProKeyValueRow(
                    label = "Next Alarm Clock Trigger",
                    value = status.nextAlarmTriggerAtMs?.let { formatSystemProTimestamp(it) } ?: "None"
                )
                SystemProKeyValueRow(
                    label = "Next Alarm Show Package",
                    value = status.nextAlarmShowIntentPackage ?: "N/A"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scheduler.refreshStatus()
                            feedback = "Alarm status refreshed"
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Refresh Status")
                    }
                    if (status.requiresPermissionPrompt) {
                        Button(
                            onClick = {
                                val intent = scheduler.createRequestExactAlarmPermissionIntent()
                                if (intent != null) {
                                    runCatching {
                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    }.onFailure { error ->
                                        feedback = "Unable to open Settings: ${error.message}"
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Grant Permission")
                        }
                    }
                }
            }
        }

        item {
            SystemProSectionCard(title = "Schedule & Cancel Alarms") {
                val delayInt = delaySeconds.roundToInt().coerceIn(5, 300)
                Text(
                    text = "Trigger Delay: ${delayInt}s from now",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = delaySeconds,
                    onValueChange = { delaySeconds = it },
                    valueRange = 5f..300f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val triggerAt = System.currentTimeMillis() + delayInt * 1_000L
                            val result = scheduler.setExactAndAllowWhileIdle(
                                triggerAtMillis = triggerAt,
                                operation = exactPendingIntent
                            )
                            feedback = result.fold(
                                onSuccess = {
                                    "Scheduled exact alarm for ${formatSystemProTimestamp(triggerAt)}"
                                },
                                onFailure = { "Exact alarm failed: ${it.message}" }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Set Exact (Idle)")
                    }
                    OutlinedButton(
                        onClick = {
                            val result = scheduler.cancel(exactPendingIntent)
                            feedback = result.fold(
                                onSuccess = { "Cancelled exact alarm" },
                                onFailure = { "Cancel failed: ${it.message}" }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel Exact")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val triggerAt = System.currentTimeMillis() + delayInt * 1_000L
                            val result = scheduler.setAlarmClock(
                                triggerAtMillis = triggerAt,
                                showIntent = showIntent,
                                operation = alarmClockPendingIntent
                            )
                            feedback = result.fold(
                                onSuccess = {
                                    "Scheduled AlarmClock for ${formatSystemProTimestamp(triggerAt)}"
                                },
                                onFailure = { "AlarmClock failed: ${it.message}" }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Set Alarm Clock")
                    }
                    OutlinedButton(
                        onClick = {
                            val result = scheduler.cancel(alarmClockPendingIntent)
                            feedback = result.fold(
                                onSuccess = { "Cancelled AlarmClock" },
                                onFailure = { "Cancel failed: ${it.message}" }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel Clock")
                    }
                }

                if (feedback != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = feedback!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Builds an immutable broadcast [PendingIntent] targeting this package for the given [action] and [requestCode]. */
private fun buildAlarmBroadcastPendingIntent(
    context: Context,
    requestCode: Int,
    action: String
): PendingIntent {
    val intent = Intent(action).setPackage(context.packageName)
    return PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}
