package com.example.droidsample.ui.system

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.system.NotificationHelper
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState

/**
 * Interactive Notification Lab for testing channels, notification styles,
 * expandable layouts, action buttons, and dynamic progress notifications.
 */
@Composable
fun NotificationLabView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberLabPermissionState(listOf(Manifest.permission.POST_NOTIFICATIONS))
    } else {
        null
    }
    var notificationsEnabled by remember { mutableStateOf(NotificationHelper.areNotificationsEnabled(context)) }
    var selectedChannel by remember { mutableStateOf(NotificationHelper.CHANNEL_ID_DEFAULT) }
    var isSelectedChannelEnabled by remember(selectedChannel) {
        mutableStateOf(NotificationHelper.isChannelEnabled(context, selectedChannel))
    }
    var progressValue by remember { mutableFloatStateOf(45f) }
    var isIndeterminateProgress by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { NotificationHelper.initChannels(context) }

    val channels = remember {
        listOf(
            NotificationHelper.CHANNEL_ID_HIGH to "High (Heads-Up)",
            NotificationHelper.CHANNEL_ID_DEFAULT to "Default",
            NotificationHelper.CHANNEL_ID_LOW to "Low (Silent)",
            NotificationHelper.CHANNEL_ID_MIN to "Min (Collapsed)",
        )
    }
    val cancelTargets = remember {
        listOf(
            "Standard" to NotificationHelper.NOTIFICATION_ID_STANDARD,
            "BigText" to NotificationHelper.NOTIFICATION_ID_BIG_TEXT,
            "BigPicture" to NotificationHelper.NOTIFICATION_ID_BIG_PICTURE,
            "Inbox" to NotificationHelper.NOTIFICATION_ID_INBOX,
            "Messaging" to NotificationHelper.NOTIFICATION_ID_MESSAGING,
            "Progress" to NotificationHelper.NOTIFICATION_ID_PROGRESS,
            "Group Summary" to NotificationHelper.NOTIFICATION_ID_GROUP_SUMMARY,
        )
    }

    LabScrollPage(modifier = modifier) {
        if (permState != null) {
            LabPermissionBanner(
                state = permState,
                title = "Notification Permission Required",
                description = "Android 13+ requires explicit runtime permission to show notifications on the lockscreen and status bar.",
            )
        } else if (!notificationsEnabled) {
            LabBanner(
                title = "Notifications Disabled",
                message = "System notifications are disabled for this app in Settings.",
                tone = LabTone.WARNING,
                actionLabel = "Recheck",
                onAction = { notificationsEnabled = NotificationHelper.areNotificationsEnabled(context) },
            )
        }

        LabSectionCard(
            title = "1. Target Notification Channel",
            subtitle = "Channels define importance, vibration, sound, and heads-up behavior.",
            badge = {
                LabStatusBadge(
                    text = if (isSelectedChannelEnabled) "Enabled" else "Blocked",
                    tone = if (isSelectedChannelEnabled) LabTone.SUCCESS else LabTone.ERROR,
                )
            },
            headerAction = {
                LabQuickActions(
                    "Recheck" to {
                        isSelectedChannelEnabled = NotificationHelper.isChannelEnabled(context, selectedChannel)
                    },
                    style = LabActionStyle.OUTLINED,
                )
            },
        ) {
            LabChipSelector(
                options = channels.map { it.first },
                selected = selectedChannel,
                onSelect = { selectedChannel = it },
                labelProvider = { id -> channels.first { it.first == id }.second },
            )
        }

        LabSectionCard(title = "2. Notification Styles Lab") {
            LabActionRow(
                actions = listOf(
                    LabAction("Standard", {
                        NotificationHelper.postStandardNotification(
                            context = context,
                            title = "System Notification",
                            message = "Standard priority notification with action buttons",
                            channelId = selectedChannel,
                        )
                    }, Icons.Default.Notifications),
                    LabAction("BigTextStyle", { NotificationHelper.postBigTextNotification(context = context) }, Icons.AutoMirrored.Filled.Send),
                    LabAction("BigPictureStyle", { NotificationHelper.postBigPictureNotification(context = context) }),
                    LabAction("InboxStyle", { NotificationHelper.postInboxNotification(context = context) }),
                    LabAction("MessagingStyle", { NotificationHelper.postMessagingNotification(context = context) }),
                    LabAction("Grouped (3 + Summary)", { NotificationHelper.postGroupedNotifications(context = context) }),
                ),
            )
        }

        LabSectionCard(title = "3. Dynamic Progress Notification") {
            LabSwitchRow("Indeterminate Progress", isIndeterminateProgress, { isIndeterminateProgress = it })
            if (!isIndeterminateProgress) {
                LabLabeledSlider(
                    label = "Progress",
                    value = progressValue,
                    onValueChange = { progressValue = it },
                    valueText = "${progressValue.toInt()}%",
                    valueRange = 0f..100f,
                )
                LinearProgressIndicator(progress = { progressValue / 100f }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            LabActionRow(
                actions = listOf(
                    LabAction("Update Progress Bar", {
                        NotificationHelper.updateProgressNotification(
                            context = context,
                            progress = progressValue.toInt(),
                            max = 100,
                            indeterminate = isIndeterminateProgress,
                        )
                    }, Icons.Default.NotificationsActive),
                ),
            )
        }

        LabSectionCard(
            title = "4. Cancel Specific Notification",
            subtitle = "Dismiss an individual notification by ID without clearing all others.",
        ) {
            LabQuickActions(
                *cancelTargets.map { (label, id) ->
                    "Cancel $label" to { NotificationHelper.cancelNotification(context, id) }
                }.toTypedArray(),
                style = LabActionStyle.OUTLINED,
            )
            LabActionRow(
                actions = listOf(
                    LabAction("Cancel All Notifications", { NotificationHelper.cancelAll(context) }, Icons.Default.DeleteSweep, style = LabActionStyle.DESTRUCTIVE),
                ),
            )
        }
    }
}
