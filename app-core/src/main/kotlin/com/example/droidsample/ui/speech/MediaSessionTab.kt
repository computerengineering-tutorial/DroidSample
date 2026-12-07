package com.example.droidsample.ui.speech

import android.content.ActivityNotFoundException
import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Tab showcasing [android.media.session.MediaSessionManager] and
 * [android.media.session.MediaController].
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
                )
            }
        }
    }
}

/** Overview card showing `MediaSessionManager` state, media key session, and active controller count. */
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
            label = "Position / Duration",
            value = "${session.positionMs} ms / ${session.durationMs} ms",
            monospace = true,
        )
        LabKeyValueRow(
            label = "Speed",
            value = "${session.playbackSpeed}x",
            monospace = true,
        )
        LabKeyValueRow(
            label = "Queue",
            value = session.queueTitle ?: "None",
        )
        LabKeyValueRow(
            label = "Flags",
            value = "0x${session.flags.toString(16)}",
            monospace = true,
        )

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
    }
}
