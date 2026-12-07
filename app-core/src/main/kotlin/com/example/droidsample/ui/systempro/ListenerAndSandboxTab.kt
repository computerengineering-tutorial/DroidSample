package com.example.droidsample.ui.systempro

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.ActiveNotificationRecord
import com.example.droidsample.systempro.NotificationListenerController
import com.example.droidsample.systempro.SandboxAndPreferencesLab
import com.example.droidsample.systempro.SettingsPreferenceSnapshot
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for `AppNotificationListenerService` (`StatusBarNotification` + `Ranking` inspector),
 * `SdkSandboxManager` (API 34+), and `SettingsPreferenceServiceClient` (API 36+).
 */
@Composable
internal fun ListenerAndSandboxTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val listenerController = remember(appContext) { NotificationListenerController(appContext) }
    val sandboxLab = remember(appContext) { SandboxAndPreferencesLab(appContext) }

    val listenerStatus by listenerController.status.collectAsStateWithLifecycle()
    val activeNotifications by listenerController.activeNotifications.collectAsStateWithLifecycle()
    val snoozedCount by listenerController.snoozedCount.collectAsStateWithLifecycle()
    var accessGranted by remember { mutableStateOf(listenerController.isAccessGranted()) }

    var sandboxSnapshot by remember { mutableStateOf(sandboxLab.readSdkSandboxSnapshot()) }
    var syncedPrefKeyInput by remember { mutableStateOf("droidsample_sync_key") }

    var prefPackageInput by remember { mutableStateOf("com.android.settings") }
    var prefScreenInput by remember { mutableStateOf("") }
    var prefKeyInput by remember { mutableStateOf("") }
    var prefWriteValue by remember { mutableStateOf(false) }
    var prefSnapshot by remember { mutableStateOf<SettingsPreferenceSnapshot?>(null) }

    LabTabPage(modifier = modifier) {
        item {
            if (!accessGranted) {
                LabBanner(
                    title = "Notification Listener Access Required",
                    message = "Grant Notification Access for AppNotificationListenerService to inspect live StatusBarNotifications and Rankings.",
                    tone = LabTone.WARNING,
                    actionLabel = "Open Settings",
                    onAction = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                )
            }
        }

        item {
            LabSectionCard(
                title = "AppNotificationListenerService",
                badge = {
                    LabStatusBadge(
                        text = if (listenerStatus.isConnected) "CONNECTED" else "DISCONNECTED",
                        tone = if (listenerStatus.isConnected) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabBooleanRow("Listener Access Granted", accessGranted || listenerStatus.accessGranted, trueLabel = "Granted", falseLabel = "Denied")
                LabKeyValueList(
                    "Interruption Filter" to listenerStatus.interruptionFilterLabel,
                    "Listener Hints" to listenerStatus.listenerHints.toString(),
                    "Active / Snoozed" to "${activeNotifications.size} / $snoozedCount",
                    "Last Event" to listenerStatus.lastEvent,
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Refresh Access", {
                            accessGranted = listenerController.isAccessGranted()
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Request Rebind", {
                            val msg = listenerController.requestRebind().fold(
                                onSuccess = { "Requested NotificationListenerService rebind" },
                                onFailure = { "Rebind failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        }),
                        LabAction("Filter: ALL", {
                            val ok = listenerController.requestInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                            onShowMessage(if (ok) "Requested INTERRUPTION_FILTER_ALL" else "Listener not connected")
                        }, style = LabActionStyle.TONAL),
                    ),
                )
            }
        }

        items(activeNotifications.take(10), key = { it.key }) { record ->
            ActiveNotificationCard(
                record = record,
                onCancel = {
                    val ok = listenerController.cancelNotification(record.key)
                    onShowMessage(if (ok) "Cancelled ${record.packageName}" else "Cancel failed")
                },
                onSnooze = {
                    val ok = listenerController.snoozeNotification(record.key, 60_000L)
                    onShowMessage(if (ok) "Snoozed ${record.packageName} for 60s" else "Snooze failed")
                },
            )
        }

        item {
            LabSectionCard(
                title = "SdkSandboxManager (API 34+)",
                badge = {
                    LabStatusBadge(
                        text = sandboxSnapshot.sandboxStateLabel,
                        tone = if (sandboxSnapshot.supported) LabTone.INFO else LabTone.WARNING,
                    )
                },
            ) {
                sandboxSnapshot.error?.let { LabBanner(message = it, tone = LabTone.INFO) }
                LabBooleanRow("SdkSandbox Supported", sandboxSnapshot.supported)
                LabBooleanRow("Death Callback Registered", sandboxSnapshot.deathCallbackRegistered, trueLabel = "Registered", falseLabel = "None")
                LabKeyValueList(
                    "Loaded Sandboxed SDKs" to sandboxSnapshot.loadedSdksCount.toString(),
                    "App-Owned Interfaces" to sandboxSnapshot.appOwnedInterfacesCount.toString(),
                    "Synced Prefs Keys" to (sandboxSnapshot.syncedPrefsKeys.takeIf { it.isNotEmpty() }?.joinToString() ?: "None"),
                )
                LabTextField(
                    value = syncedPrefKeyInput,
                    onValueChange = { syncedPrefKeyInput = it },
                    label = "Synced SharedPreferences Key",
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Add Key", {
                            val msg = sandboxLab.addSyncedPrefKey(syncedPrefKeyInput).fold(
                                onSuccess = {
                                    sandboxSnapshot = sandboxLab.readSdkSandboxSnapshot()
                                    "Added synced pref key"
                                },
                                onFailure = { "Add failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        }),
                        LabAction("Remove Key", {
                            val msg = sandboxLab.removeSyncedPrefKey(syncedPrefKeyInput).fold(
                                onSuccess = {
                                    sandboxSnapshot = sandboxLab.readSdkSandboxSnapshot()
                                    "Removed synced pref key"
                                },
                                onFailure = { "Remove failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Toggle Death CB", {
                            val msg = sandboxLab.toggleDeathCallback { event ->
                                onShowMessage(event)
                            }.fold(
                                onSuccess = { active ->
                                    sandboxSnapshot = sandboxLab.readSdkSandboxSnapshot()
                                    if (active) "Registered death callback" else "Unregistered death callback"
                                },
                                onFailure = { "Toggle failed: ${it.message}" },
                            )
                            onShowMessage(msg)
                        }, style = LabActionStyle.TONAL),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "SettingsPreferenceServiceClient (API 36+)",
                subtitle = "Query external SettingsPreferenceService metadata & values",
            ) {
                LabTextField(
                    value = prefPackageInput,
                    onValueChange = { prefPackageInput = it },
                    label = "Target Package",
                )
                LabTextField(
                    value = prefScreenInput,
                    onValueChange = { prefScreenInput = it },
                    label = "Screen Key (optional)",
                )
                LabTextField(
                    value = prefKeyInput,
                    onValueChange = { prefKeyInput = it },
                    label = "Preference Key (optional)",
                )
                LabSwitchRow(
                    title = "Boolean Value for setPreferenceValue",
                    checked = prefWriteValue,
                    onCheckedChange = { prefWriteValue = it },
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Probe Metadata & Value", {
                            sandboxLab.probeSettingsPreferences(
                                targetPackage = prefPackageInput,
                                screenKey = prefScreenInput,
                                prefKey = prefKeyInput,
                            ) { result ->
                                prefSnapshot = result
                            }
                        }),
                        LabAction("Set Boolean Value", {
                            sandboxLab.setBooleanPreference(
                                targetPackage = prefPackageInput,
                                screenKey = prefScreenInput,
                                prefKey = prefKeyInput,
                                value = prefWriteValue,
                            ) { msg ->
                                onShowMessage(msg)
                            }
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
                prefSnapshot?.let { snap ->
                    snap.error?.let { LabBanner(message = it, tone = LabTone.INFO) }
                    LabBooleanRow("SettingsPreference Supported", snap.supported)
                    LabKeyValueList(
                        "Target Package" to snap.targetPackage,
                        "Metadata Result / Count" to "${snap.metadataResultLabel} (${snap.metadataCount})",
                        "Sample Pref Title" to (snap.samplePrefTitle ?: "N/A"),
                        "Value Result / Summary" to "${snap.valueResultLabel} (${snap.valueSummary ?: "N/A"})",
                    )
                }
            }
        }
    }
}

/**
 * Card displaying an active [ActiveNotificationRecord] with ranking metadata and cancel/snooze actions.
 */
@Composable
private fun ActiveNotificationCard(
    record: ActiveNotificationRecord,
    onCancel: () -> Unit,
    onSnooze: () -> Unit,
) {
    LabSectionCard(
        title = "${record.packageName} (#${record.id})",
        subtitle = "Key: ${record.key} • Group: ${record.groupKey}",
        tone = LabTone.NEUTRAL,
        badge = { LabStatusBadge("Rank ${record.rank} • Imp ${record.importance}", tone = LabTone.INFO) },
    ) {
        LabKeyValueList(
            "Tag / Posted" to "${record.tag ?: "none"} / ${LabFormatters.formatTimestamp(record.postTimeMs)}",
            "Ongoing / Clearable" to "${record.isOngoing} / ${record.isClearable}",
            "Bubble / Conversation" to "${record.canBubble} / ${record.isConversation}",
            "Sentiment / Actions / Replies" to "${record.userSentimentLabel} / ${record.smartActionsCount} / ${record.smartRepliesCount}",
            "Importance Explanation" to record.importanceExplanation.ifBlank { "N/A" },
        )
        LabActionRow(
            actions = listOf(
                LabAction("Snooze 60s", onSnooze, style = LabActionStyle.TONAL),
                LabAction("Cancel", onCancel, style = LabActionStyle.DESTRUCTIVE, enabled = record.isClearable),
            ),
        )
    }
}
