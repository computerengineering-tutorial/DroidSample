package com.example.droidsample.ui.speech

import android.content.ActivityNotFoundException
import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.speech.MediaControllerSnapshot
import com.example.droidsample.speech.MediaSessionInspector
import com.example.droidsample.speech.MediaSessionInspectorState
import com.example.droidsample.speech.MediaTransportAction
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab showcasing [android.media.session.MediaSessionManager],
 * [android.media.session.MediaController], and [android.media.browse.MediaBrowser].
 */
@Composable
fun MediaSessionTab(
    inspector: MediaSessionInspector,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by inspector.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(state.lastActionMessage) {
        state.lastActionMessage?.let(onShowMessage)
    }

    LabTabPage(modifier = modifier) {
        item(key = "overview") {
            MediaSessionOverviewCard(
                state = state,
                onRefresh = inspector::refresh,
            )
        }

        if (!state.hasAccess) {
            item(key = "permission_prompt") {
                NotificationListenerPromptCard(
                    errorMessage = state.accessError,
                    onOpenSettings = {
                        try {
                            context.startActivity(inspector.createNotificationListenerSettingsIntent())
                        } catch (_: ActivityNotFoundException) {
                            onShowMessage("Notification Listener Settings unavailable on this device")
                        }
                    },
                    onRetry = inspector::refresh,
                )
            }
        } else if (state.activeSessions.isEmpty()) {
            item(key = "empty") {
                LabEmptyState(
                    icon = Icons.Default.MusicNote,
                    title = "No Active Media Sessions",
                    subtitle = "Start playback in any media app and tap Refresh to inspect its MediaController.",
                    actionLabel = "Refresh",
                    onAction = inspector::refresh,
                )
            }
        } else {
            items(state.activeSessions, key = { it.packageName }) { session ->
                MediaControllerCard(
                    session = session,
                    onTransportAction = { action ->
                        inspector.sendTransportAction(session.packageName, action)
                    },
                    onAdjustVolume = { direction ->
                        inspector.adjustSessionVolume(session.packageName, direction)
                    },
                    onSetVolume = { vol ->
                        inspector.setSessionVolume(session.packageName, vol)
                    },
                    onSeekRelative = { delta ->
                        inspector.seekRelative(session.packageName, delta)
                    },
                    onSetSpeed = { speed ->
                        inspector.setPlaybackSpeed(session.packageName, speed)
                    },
                    onSendCustomAction = { action ->
                        inspector.sendCustomAction(session.packageName, action)
                    },
                    onSendCommand = { cmd ->
                        inspector.sendControllerCommand(session.packageName, cmd)
                    },
                    onDispatchPlayPauseKey = {
                        inspector.dispatchPlayPauseKeyEvent(session.packageName)
                    },
                )
            }
        }

        item(key = "media_browser") {
            MediaBrowserProbeCard(
                state = state,
                onConnect = inspector::connectMediaBrowser,
                onDisconnect = inspector::disconnectMediaBrowser,
            )
        }

        item(key = "media_logs") {
            LabCollapsibleSection(
                title = "MediaSession & Browser Event Log",
                subtitle = "${state.mediaEventLog.size} events",
                initialExpanded = false,
            ) {
                LabLogConsole(
                    title = "Events",
                    logs = state.mediaEventLog,
                    onClear = inspector::clearMediaEventLog,
                )
            }
        }
    }
}

/** Overview card showing `MediaSessionManager` state, media key session, trust, and active controller count. */
@Composable
private fun MediaSessionOverviewCard(
    state: MediaSessionInspectorState,
    onRefresh: () -> Unit,
) {
    val mediaKeyText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        state.mediaKeyEventPackageName ?: "None"
    } else {
        "Requires API 31+"
    }
    val session2Text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        "${state.session2TokensCount} (${state.session2TokenPackages.ifEmpty { listOf("none") }.joinToString()})"
    } else {
        "Requires API 29+"
    }

    LabSectionCard(
        title = "MediaSessionManager",
        icon = Icons.Default.MusicNote,
        badge = {
            LabStatusBadge(
                text = "${state.activeSessions.size} Active",
                tone = if (state.activeSessions.isNotEmpty()) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
        headerAction = {
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh sessions",
                )
            }
        },
    ) {
        LabKeyValueRow(
            label = "Media Key Session",
            value = mediaKeyText,
            monospace = true,
            copyable = state.mediaKeyEventPackageName != null,
        )
        LabBooleanRow(
            label = "Media Key Token Active",
            enabled = state.mediaKeyEventSessionActive,
            trueLabel = "Active",
            falseLabel = "None",
        )
        LabBooleanRow(
            label = "Trusted For Media Control",
            enabled = state.isTrustedSelf,
            trueLabel = "Trusted",
            falseLabel = "Not Trusted",
        )
        LabKeyValueRow(
            label = "Session2Tokens",
            value = session2Text,
        )
        LabKeyValueRow(
            label = "Active Controllers",
            value = state.activeSessions.size.toString(),
            monospace = true,
        )
    }
}

/** Prompt card shown when Notification Listener access is required to inspect media sessions. */
@Composable
private fun NotificationListenerPromptCard(
    errorMessage: String?,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
) {
    LabSectionCard(
        title = "Notification Listener Access",
        tone = LabTone.ERROR,
    ) {
        LabBanner(
            title = "Notification Listener Access Required",
            message = errorMessage
                ?: "MediaSessionManager.getActiveSessions() requires Notification Listener access or MEDIA_CONTENT_CONTROL.",
            tone = LabTone.ERROR,
        )
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Open Listener Settings",
                    onClick = onOpenSettings,
                    style = LabActionStyle.FILLED,
                ),
                LabAction(
                    label = "Retry",
                    onClick = onRetry,
                    icon = Icons.Default.Refresh,
                    style = LabActionStyle.OUTLINED,
                ),
            ),
        )
    }
}

/** Card displaying metadata, playback state, transport controls, and volume actions for a [MediaControllerSnapshot]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaControllerCard(
    session: MediaControllerSnapshot,
    onTransportAction: (MediaTransportAction) -> Unit,
    onAdjustVolume: (Int) -> Unit,
    onSetVolume: (Int) -> Unit,
    onSeekRelative: (Long) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSendCustomAction: (String) -> Unit,
    onSendCommand: (String) -> Unit,
    onDispatchPlayPauseKey: () -> Unit,
) {
    val subtitle = listOfNotNull(session.artist, session.album)
        .filter { it.isNotBlank() }
        .joinToString(" • ")
        .ifBlank { null }

    LabSectionCard(
        title = session.title ?: "Untitled Media",
        subtitle = subtitle ?: session.packageName,
        badge = {
            LabStatusBadge(
                text = session.playbackStateLabel,
                tone = LabTone.PRIMARY,
            )
        },
    ) {
        LabKeyValueRow(
            label = "Package",
            value = session.packageName,
            monospace = true,
            copyable = true,
        )
        LabKeyValueRow(
            label = "Playback State Code",
            value = "${session.playbackStateCode} (${session.playbackStateLabel})",
            monospace = true,
        )
        LabBooleanRow(
            label = "Playback Active (31+)",
            enabled = session.isPlaybackActive,
            trueLabel = "Active",
            falseLabel = "Inactive",
        )
        LabKeyValueRow(
            label = "Position / Buffered / Dur",
            value = "${session.positionMs} / ${session.bufferedPositionMs} / ${session.durationMs} ms",
            monospace = true,
        )
        LabKeyValueRow(
            label = "Speed",
            value = "${session.playbackSpeed}x",
            monospace = true,
        )
        LabKeyValueRow(
            label = "Queue",
            value = "${session.queueTitle ?: "None"} (items=${session.queueSize}, activeId=${session.activeQueueItemId})",
        )
        LabKeyValueRow(
            label = "Tag / RatingType / Flags",
            value = "${session.sessionTag ?: "—"} / ${session.ratingType} / 0x${session.flags.toString(16)}",
            monospace = true,
        )
        LabBooleanRow(
            label = "Has Session Activity",
            enabled = session.hasSessionActivity,
            trueLabel = "Present",
            falseLabel = "None",
        )
        LabKeyValueRow(
            label = "Session Info / Extras",
            value = session.sessionInfoSummary ?: "None",
        )
        LabKeyValueRow(
            label = "Metadata Keys / Desc",
            value = "${session.metadataKeysCount} keys (${session.metadataDescription ?: "—"})",
        )
        LabKeyValueRow(
            label = "Bitmap Dim Limit (31+)",
            value = session.bitmapDimensionLimit?.toString() ?: "N/A",
            monospace = true,
        )
        session.playbackErrorMessage?.let { err ->
            LabKeyValueRow(
                label = "Playback Error",
                value = err,
                tone = LabTone.ERROR,
            )
        }
        if (session.customActions.isNotEmpty()) {
            LabKeyValueRow(
                label = "Custom Actions",
                value = session.customActions.joinToString(),
                maxLines = 3,
            )
        }

        HorizontalDivider()

        LabKeyValueRow(
            label = "Volume (${session.playbackTypeLabel})",
            value = "${session.currentVolume} / ${session.maxVolume}",
            monospace = true,
        )
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Vol -",
                    onClick = { onAdjustVolume(AudioManager.ADJUST_LOWER) },
                    icon = Icons.AutoMirrored.Filled.VolumeDown,
                    style = LabActionStyle.OUTLINED,
                ),
                LabAction(
                    label = "Vol +",
                    onClick = { onAdjustVolume(AudioManager.ADJUST_RAISE) },
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    style = LabActionStyle.OUTLINED,
                ),
                LabAction(
                    label = "Mid Vol",
                    onClick = { onSetVolume((session.maxVolume / 2).coerceAtLeast(1)) },
                    style = LabActionStyle.TONAL,
                ),
                LabAction(
                    label = "Play/Pause Key",
                    onClick = onDispatchPlayPauseKey,
                    style = LabActionStyle.OUTLINED,
                ),
            ),
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            MediaTransportAction.entries.forEach { action ->
                AssistChip(
                    onClick = { onTransportAction(action) },
                    label = { Text(action.label) },
                )
            }
        }

        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Seek +10s",
                    onClick = { onSeekRelative(10_000L) },
                    style = LabActionStyle.OUTLINED,
                ),
                LabAction(
                    label = "1.0x",
                    onClick = { onSetSpeed(1.0f) },
                    style = LabActionStyle.TONAL,
                ),
                LabAction(
                    label = "1.5x",
                    onClick = { onSetSpeed(1.5f) },
                    style = LabActionStyle.TONAL,
                ),
                LabAction(
                    label = "Custom Action",
                    onClick = { onSendCustomAction("com.example.droidsample.ACTION_PING") },
                    style = LabActionStyle.OUTLINED,
                ),
                LabAction(
                    label = "Send Command",
                    onClick = { onSendCommand("com.example.droidsample.CMD_PROBE") },
                    style = LabActionStyle.OUTLINED,
                ),
            ),
        )
    }
}

/** Interactive card for probing a [android.media.browse.MediaBrowser] service. */
@Composable
private fun MediaBrowserProbeCard(
    state: MediaSessionInspectorState,
    onConnect: (String, String) -> Unit,
    onDisconnect: () -> Unit,
) {
    var packageInput by rememberSaveable { mutableStateOf("com.example.droidsample") }
    var serviceInput by rememberSaveable { mutableStateOf("com.example.droidsample.media.AppMediaBrowserService") }

    LabSectionCard(
        title = "MediaBrowser Client Probe",
        subtitle = "android.media.browse.MediaBrowser",
        icon = Icons.Default.LibraryMusic,
        badge = {
            LabStatusBadge(
                text = if (state.browserRootId != null) "Connected" else "Idle",
                tone = if (state.browserRootId != null) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        LabTextField(
            value = packageInput,
            onValueChange = { packageInput = it },
            label = "Target Package",
            monospace = true,
        )
        LabTextField(
            value = serviceInput,
            onValueChange = { serviceInput = it },
            label = "MediaBrowserService Class",
            monospace = true,
        )
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Connect & Subscribe",
                    onClick = { onConnect(packageInput, serviceInput) },
                    style = LabActionStyle.FILLED,
                ),
                LabAction(
                    label = "Disconnect",
                    onClick = onDisconnect,
                    style = LabActionStyle.OUTLINED,
                    enabled = state.browserRootId != null,
                ),
            ),
        )
        LabKeyValueRow(label = "Browser Status", value = state.browserStatus)
        state.browserRootId?.let { root ->
            LabKeyValueRow(label = "Root Media ID", value = root, monospace = true)
        }
        if (state.browserItems.isNotEmpty()) {
            state.browserItems.forEach { item ->
                LabKeyValueRow(
                    label = item.title,
                    value = "${item.mediaId} (${item.subtitle ?: "—"} | browsable=${item.isBrowsable}, playable=${item.isPlayable})",
                    maxLines = 2,
                )
            }
        }
    }
}
