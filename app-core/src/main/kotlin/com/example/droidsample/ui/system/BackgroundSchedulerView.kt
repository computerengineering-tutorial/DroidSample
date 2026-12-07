package com.example.droidsample.ui.system

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.NetworkType
import com.example.droidsample.system.AlarmManagerHelper
import com.example.droidsample.system.AlarmReceiver
import com.example.droidsample.system.SampleBackgroundWorker
import com.example.droidsample.system.WorkSchedulerConstraints
import com.example.droidsample.system.WorkSchedulerHelper
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTone

/**
 * Control dashboard to configure and enqueue one-time and periodic WorkManager jobs
 * with network, battery, and idle constraints, plus AlarmManager exact/inexact alarms.
 */
@Composable
fun BackgroundSchedulerView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var selectedNetworkType by remember { mutableStateOf(NetworkType.CONNECTED) }
    var requiresCharging by remember { mutableStateOf(false) }
    var requiresBatteryNotLow by remember { mutableStateOf(true) }
    var requiresDeviceIdle by remember { mutableStateOf(false) }
    var requiresStorageNotLow by remember { mutableStateOf(false) }
    var initialDelaySeconds by remember { mutableFloatStateOf(0f) }

    var alarmDelaySeconds by remember { mutableFloatStateOf(5f) }
    var canScheduleExact by remember { mutableStateOf(AlarmManagerHelper.canScheduleExactAlarms(context)) }
    var nextAlarmSummary by remember { mutableStateOf(AlarmManagerHelper.getNextAlarmClockSummary(context)) }
    var exactAlarmState by remember { mutableStateOf(AlarmManagerHelper.getExactAlarmStateSummary(context)) }
    var windowAlarmStatus by remember { mutableStateOf("No windowed alarm triggered yet") }

    val oneTimeWorkInfos by WorkSchedulerHelper.getWorkInfosByTagFlow(
        context,
        WorkSchedulerHelper.TAG_ONE_TIME_SYNC,
    ).collectAsStateWithLifecycle(initialValue = emptyList())
    val periodicWorkInfos by WorkSchedulerHelper.getWorkInfosByTagFlow(
        context,
        WorkSchedulerHelper.TAG_PERIODIC_SYNC,
    ).collectAsStateWithLifecycle(initialValue = emptyList())
    val combinedWorkInfos = remember(oneTimeWorkInfos, periodicWorkInfos) {
        (oneTimeWorkInfos + periodicWorkInfos).distinctBy { it.id }
    }

    val networkTypes = remember {
        listOf(
            NetworkType.CONNECTED to "Any Connected",
            NetworkType.UNMETERED to "Unmetered (Wi-Fi)",
            NetworkType.NOT_ROAMING to "Not Roaming",
            NetworkType.NOT_REQUIRED to "None",
        )
    }

    val activeConstraints = remember(
        selectedNetworkType,
        requiresCharging,
        requiresBatteryNotLow,
        requiresDeviceIdle,
        requiresStorageNotLow,
    ) {
        WorkSchedulerConstraints(
            networkType = selectedNetworkType,
            requiresCharging = requiresCharging,
            requiresBatteryNotLow = requiresBatteryNotLow,
            requiresDeviceIdle = requiresDeviceIdle,
            requiresStorageNotLow = requiresStorageNotLow,
        )
    }

    fun buildConstraints() = activeConstraints

    LabScrollPage(modifier = modifier) {
        LabSectionCard(title = "1. WorkManager Task Constraints", icon = Icons.Default.Schedule) {
            Text("Required Network Type", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LabChipSelector(
                options = networkTypes.map { it.first },
                selected = selectedNetworkType,
                onSelect = { selectedNetworkType = it },
                labelProvider = { type -> networkTypes.first { it.first == type }.second },
            )
            LabSwitchList(
                Triple("Requires Charging", requiresCharging) { requiresCharging = it },
                Triple("Requires Battery Not Low", requiresBatteryNotLow) { requiresBatteryNotLow = it },
                Triple("Requires Device Idle (Doze friendly)", requiresDeviceIdle) { requiresDeviceIdle = it },
                Triple("Requires Storage Not Low", requiresStorageNotLow) { requiresStorageNotLow = it },
            )
            LabKeyValueList(
                "Constraint Network" to activeConstraints.networkType.name,
                monospace = true,
            )
            LabBooleanList(
                "Profile Charging" to activeConstraints.requiresCharging,
                "Profile Battery Not Low" to activeConstraints.requiresBatteryNotLow,
                "Profile Device Idle" to activeConstraints.requiresDeviceIdle,
                "Profile Storage Not Low" to activeConstraints.requiresStorageNotLow,
                trueLabel = "YES",
                falseLabel = "NO",
            )
            LabLabeledSlider(
                label = "Initial Delay",
                value = initialDelaySeconds,
                onValueChange = { initialDelaySeconds = it },
                valueText = "${initialDelaySeconds.toInt()}s",
                valueRange = 0f..60f,
                steps = 5,
            )
            LabQuickActions(
                "Enqueue One-Time" to {
                    WorkSchedulerHelper.enqueueOneTimeWork(
                        context = context,
                        taskName = "Manual Sync (${selectedNetworkType.name})",
                        constraints = buildConstraints(),
                        initialDelaySeconds = initialDelaySeconds.toLong(),
                    )
                    Toast.makeText(context, "One-Time Work enqueued", Toast.LENGTH_SHORT).show()
                },
                "Enqueue Periodic" to {
                    WorkSchedulerHelper.enqueuePeriodicWork(
                        context = context,
                        taskName = "Recurring Health Sync",
                        intervalMinutes = 15,
                        constraints = buildConstraints(),
                    )
                    Toast.makeText(context, "Periodic Work enqueued (15m interval)", Toast.LENGTH_SHORT).show()
                },
                style = LabActionStyle.FILLED,
            )
            LabActionRow(
                actions = listOf(
                    LabAction("Cancel One-Time", {
                        WorkSchedulerHelper.cancelWorkByTag(context, WorkSchedulerHelper.TAG_ONE_TIME_SYNC)
                        Toast.makeText(context, "One-time work canceled by tag", Toast.LENGTH_SHORT).show()
                    }, style = LabActionStyle.OUTLINED),
                    LabAction("Cancel Periodic", {
                        WorkSchedulerHelper.cancelPeriodicWork(context)
                        Toast.makeText(context, "Periodic work canceled", Toast.LENGTH_SHORT).show()
                    }, style = LabActionStyle.OUTLINED),
                    LabAction("Cancel All Work", {
                        WorkSchedulerHelper.cancelAll(context)
                        Toast.makeText(context, "All Work canceled", Toast.LENGTH_SHORT).show()
                    }, Icons.Default.Cancel, style = LabActionStyle.DESTRUCTIVE),
                ),
            )
        }

        LabSectionCard(
            title = "Active Workers (${SampleBackgroundWorker::class.java.simpleName})",
            subtitle = "One-Time: ${oneTimeWorkInfos.size} • Periodic: ${periodicWorkInfos.size}",
        ) {
            if (combinedWorkInfos.isEmpty()) {
                Text("No workers currently tracked.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                combinedWorkInfos.take(5).forEach { info ->
                    val progress = info.progress.getInt(SampleBackgroundWorker.KEY_PROGRESS, 0)
                    val outputResult = info.outputData.getString(SampleBackgroundWorker.KEY_OUTPUT_RESULT)
                    val tone = when (info.state.name) {
                        "SUCCEEDED" -> LabTone.SUCCESS
                        "RUNNING" -> LabTone.INFO
                        "FAILED" -> LabTone.ERROR
                        else -> LabTone.NEUTRAL
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("ID: ${info.id.toString().take(8)}... (Attempt ${info.runAttemptCount})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                LabStatusBadge(text = info.state.name, tone = tone)
                            }
                            if (progress > 0 && info.state.name == "RUNNING") {
                                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                            }
                            if (!outputResult.isNullOrBlank()) {
                                Text(outputResult, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        LabSectionCard(title = "2. AlarmManager (Exact & Inexact)", icon = Icons.Default.Alarm) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                LabBooleanRow("SCHEDULE_EXACT_ALARM Permission", canScheduleExact, trueLabel = "Allowed", falseLabel = "Denied")
                if (!canScheduleExact) {
                    LabQuickActions(
                        "Open Settings" to {
                            context.startActivity(AlarmManagerHelper.createRequestExactAlarmPermissionIntent(context))
                            canScheduleExact = AlarmManagerHelper.canScheduleExactAlarms(context)
                        },
                        style = LabActionStyle.OUTLINED,
                    )
                }
            }
            LabLabeledSlider(
                label = "Trigger Delay",
                value = alarmDelaySeconds,
                onValueChange = { alarmDelaySeconds = it },
                valueText = "${alarmDelaySeconds.toInt()}s",
                valueRange = 3f..60f,
                steps = 18,
            )
            LabQuickActions(
                "Set Exact Alarm" to {
                    val ok = AlarmManagerHelper.scheduleExactAlarm(
                        context = context,
                        triggerAfterSeconds = alarmDelaySeconds.toLong(),
                        alarmId = 101,
                        label = "Exact Alarm (${alarmDelaySeconds.toInt()}s)",
                    )
                    val msg = if (ok) "Exact Alarm scheduled for +${alarmDelaySeconds.toInt()}s" else "Failed to schedule exact alarm (Permission required)"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                "Set Inexact Alarm" to {
                    AlarmManagerHelper.scheduleInexactAlarm(
                        context = context,
                        triggerAfterSeconds = alarmDelaySeconds.toLong(),
                        alarmId = 102,
                        label = "Inexact Alarm (${alarmDelaySeconds.toInt()}s)",
                    )
                    Toast.makeText(context, "Inexact Alarm scheduled", Toast.LENGTH_SHORT).show()
                },
                "Set AlarmClock" to {
                    val ok = AlarmManagerHelper.scheduleAlarmClock(
                        context = context,
                        triggerAfterSeconds = alarmDelaySeconds.toLong(),
                    )
                    nextAlarmSummary = AlarmManagerHelper.getNextAlarmClockSummary(context)
                    Toast.makeText(context, if (ok) "AlarmClock scheduled" else "Permission required", Toast.LENGTH_SHORT).show()
                },
                "Set Window Alarm" to {
                    AlarmManagerHelper.scheduleWindowAlarm(
                        context = context,
                        windowStartSeconds = alarmDelaySeconds.toLong(),
                        windowLengthSeconds = 5L,
                    ) { msg -> windowAlarmStatus = msg }
                    Toast.makeText(context, "Window alarm scheduled", Toast.LENGTH_SHORT).show()
                },
                "Set Idle-Allowing" to {
                    val ok = AlarmManagerHelper.scheduleIdleAllowingAlarm(
                        context = context,
                        triggerAfterSeconds = alarmDelaySeconds.toLong(),
                    )
                    Toast.makeText(context, if (ok) "Idle-allowing alarm scheduled" else "Unavailable", Toast.LENGTH_SHORT).show()
                },
                "Set Inexact Repeating" to {
                    val ok = AlarmManagerHelper.scheduleInexactRepeatingDemo(context)
                    Toast.makeText(context, if (ok) "Inexact repeating alarm scheduled" else "Unavailable", Toast.LENGTH_SHORT).show()
                },
                "Set Repeating" to {
                    val ok = AlarmManagerHelper.scheduleRepeatingDemo(context)
                    Toast.makeText(context, if (ok) "Repeating alarm scheduled" else "Unavailable", Toast.LENGTH_SHORT).show()
                },
                style = LabActionStyle.FILLED,
            )
            LabBooleanRow(
                label = "Next AlarmClock Scheduled",
                enabled = nextAlarmSummary.hasNextAlarm,
                trueLabel = "YES",
                falseLabel = "NONE",
            )
            LabKeyValueList(
                "Exact Alarm State" to exactAlarmState,
                "Next Trigger" to LabFormatters.formatTimestamp(nextAlarmSummary.triggerTimeMillis, withDate = true),
                "Show Intent Creator" to nextAlarmSummary.showIntentCreator,
                "Window Listener" to windowAlarmStatus,
                monospace = true,
            )
            LabActionRow(
                actions = listOf(
                    LabAction("Refresh Next Alarm", {
                        nextAlarmSummary = AlarmManagerHelper.getNextAlarmClockSummary(context)
                        exactAlarmState = AlarmManagerHelper.getExactAlarmStateSummary(context)
                        canScheduleExact = AlarmManagerHelper.canScheduleExactAlarms(context)
                    }, style = LabActionStyle.OUTLINED),
                    LabAction("Cancel Alarms", {
                        AlarmManagerHelper.cancelAlarm(context, 101)
                        AlarmManagerHelper.cancelAlarm(context, 102)
                        AlarmManagerHelper.cancelAlarm(context, 105)
                        AlarmManagerHelper.cancelAlarm(context, 106)
                        AlarmManagerHelper.cancelAlarm(context, 107)
                        AlarmManagerHelper.cancelAllAlarms(context)
                        nextAlarmSummary = AlarmManagerHelper.getNextAlarmClockSummary(context)
                        exactAlarmState = AlarmManagerHelper.getExactAlarmStateSummary(context)
                        Toast.makeText(context, "Alarms canceled", Toast.LENGTH_SHORT).show()
                    }, Icons.Default.AlarmOff, style = LabActionStyle.OUTLINED),
                    LabAction("Trigger ${AlarmReceiver::class.java.simpleName} Now", {
                        val receiverIntent = Intent(context, AlarmReceiver::class.java).apply {
                            action = AlarmManagerHelper.ACTION_ALARM_TRIGGERED
                            putExtra(AlarmManagerHelper.EXTRA_ALARM_ID, 999)
                            putExtra(AlarmManagerHelper.EXTRA_ALARM_LABEL, "Manual AlarmReceiver Test")
                        }
                        context.sendBroadcast(receiverIntent)
                        Toast.makeText(context, "Dispatched test broadcast to ${AlarmReceiver::class.java.simpleName}", Toast.LENGTH_SHORT).show()
                    }, Icons.Default.PlayArrow, style = LabActionStyle.TONAL),
                ),
            )
        }
    }
}
