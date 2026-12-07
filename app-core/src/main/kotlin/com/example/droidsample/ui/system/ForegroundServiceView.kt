package com.example.droidsample.ui.system

import android.app.Notification
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.system.AppForegroundService
import com.example.droidsample.system.NotificationHelper
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone

/** Descriptor for an Android 14+ foreground service type option. */
private data class ForegroundTypeOption(val flag: Int, val label: String, val icon: ImageVector)

/**
 * Control interface for Android 14+ typed foreground services supporting Data Sync,
 * Location, Camera, Microphone, and Media Playback combinations.
 */
@Composable
fun ForegroundServiceView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val serviceStatus: AppForegroundService.ForegroundServiceStatus by AppForegroundService.serviceState.collectAsStateWithLifecycle()
    var selectedTypesMask by remember { mutableIntStateOf(AppForegroundService.TYPE_DATA_SYNC) }

    val typeOptions = remember {
        listOf(
            ForegroundTypeOption(AppForegroundService.TYPE_DATA_SYNC, "Data Sync (Background downloads/uploads)", Icons.Default.Sync),
            ForegroundTypeOption(AppForegroundService.TYPE_LOCATION, "Location (GPS tracking & navigation)", Icons.Default.LocationOn),
            ForegroundTypeOption(AppForegroundService.TYPE_CAMERA, "Camera (Streaming & photo capture)", Icons.Default.CameraAlt),
            ForegroundTypeOption(AppForegroundService.TYPE_MICROPHONE, "Microphone (Voice recording & calls)", Icons.Default.Mic),
            ForegroundTypeOption(AppForegroundService.TYPE_MEDIA_PLAYBACK, "Media Playback (Audio & video players)", Icons.Default.PlayArrow),
        )
    }

    val uptime = if (serviceStatus.isRunning) {
        "%02d:%02d".format(serviceStatus.elapsedSeconds / 60, serviceStatus.elapsedSeconds % 60)
    } else {
        "00:00"
    }

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = "Service Lifecycle Status",
            metrics = listOf(
                LabMetric("State", if (serviceStatus.isRunning) "RUNNING" else "STOPPED", tone = if (serviceStatus.isRunning) LabTone.SUCCESS else LabTone.NEUTRAL),
                LabMetric("Uptime", uptime, tone = if (serviceStatus.isRunning) LabTone.INFO else LabTone.NEUTRAL),
            ),
            badge = {
                LabStatusBadge(
                    text = if (serviceStatus.isRunning) "RUNNING" else "STOPPED",
                    tone = if (serviceStatus.isRunning) LabTone.SUCCESS else LabTone.NEUTRAL,
                )
            },
        )

        LabSectionCard(
            title = "Foreground Service Types (Android 14+)",
            subtitle = "Select one or more declared types to start with.",
        ) {
            LabBooleanRow(
                label = "Service Running",
                enabled = serviceStatus.isRunning,
                trueLabel = "ACTIVE",
                falseLabel = "STOPPED",
            )
            LabKeyValueList(
                "Active Types" to serviceStatus.typeDescription,
                "Type Bitmask" to "0x${serviceStatus.serviceTypeMask.toString(16)}",
                "Started At" to LabFormatters.formatTimestamp(serviceStatus.startedAt),
                "Elapsed" to LabFormatters.formatDurationMs(serviceStatus.elapsedSeconds * 1000L),
                monospace = true,
            )
            typeOptions.forEach { option ->
                val checked = (selectedTypesMask and option.flag) != 0
                val enabled = !serviceStatus.isRunning
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = checked,
                        enabled = enabled,
                        onCheckedChange = { isChecked ->
                            selectedTypesMask = if (isChecked) selectedTypesMask or option.flag
                            else selectedTypesMask and option.flag.inv()
                        },
                    )
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    )
                }
            }
            LabActionRow(
                actions = listOf(
                    LabAction("Start Service", {
                        val types = if (selectedTypesMask != 0) selectedTypesMask else AppForegroundService.TYPE_DATA_SYNC
                        AppForegroundService.start(context, types)
                    }, Icons.Default.PlayArrow, enabled = !serviceStatus.isRunning),
                    LabAction("Stop Service", { AppForegroundService.stop(context) }, Icons.Default.Stop, style = LabActionStyle.DESTRUCTIVE, enabled = serviceStatus.isRunning),
                ),
            )
        }

        ForegroundNotificationPreviewCard(selectedTypesMask = selectedTypesMask)

        LabCollapsibleSection(
            title = "Android 14 (API 34) Foreground Rules",
            icon = Icons.Default.Info,
            initialExpanded = false,
        ) {
            Text(
                text = """
                    1. Each foreground service type must be explicitly listed in AndroidManifest.xml.
                    2. Service must pass valid bitwise flags to startForeground(id, notification, type).
                    3. Corresponding FOREGROUND_SERVICE_* permission must be held.
                    4. If camera/mic/location types are used, runtime permissions must also be granted.
                """.trimIndent(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Preview card that builds the persistent foreground notification via
 * [NotificationHelper.createForegroundServiceNotification] for the selected service types.
 */
@Composable
private fun ForegroundNotificationPreviewCard(selectedTypesMask: Int) {
    val context = LocalContext.current
    val activeTypeDescription = remember(selectedTypesMask) {
        AppForegroundService.describeServiceTypes(selectedTypesMask)
    }
    var previewNotification by remember(selectedTypesMask) {
        mutableStateOf(
            NotificationHelper.createForegroundServiceNotification(
                context = context,
                serviceTypeTitle = "Foreground Service Active",
                description = "Active types: $activeTypeDescription",
            ),
        )
    }

    val title = previewNotification.extras.getString(Notification.EXTRA_TITLE) ?: "Foreground Service Active"
    val text = previewNotification.extras.getString(Notification.EXTRA_TEXT) ?: activeTypeDescription
    val actionCount = previewNotification.actions?.size ?: 0
    val isOngoing = (previewNotification.flags and Notification.FLAG_ONGOING_EVENT) != 0

    LabSectionCard(
        title = "Persistent Notification Preview",
        headerAction = {
            LabQuickActions(
                "Rebuild" to {
                    previewNotification = NotificationHelper.createForegroundServiceNotification(
                        context = context,
                        serviceTypeTitle = "Foreground Service Active",
                        description = "Active types: $activeTypeDescription",
                    )
                },
                style = LabActionStyle.OUTLINED,
            )
        },
    ) {
        LabKeyValueList(
            "Title" to title,
            "Body" to text,
            "Channel" to NotificationHelper.CHANNEL_ID_SERVICE,
            "Ongoing" to isOngoing.toString(),
            "Actions" to actionCount.toString(),
        )
    }
}
