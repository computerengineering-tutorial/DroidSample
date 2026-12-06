package com.example.droidsample.ui.speech

import android.content.ActivityNotFoundException
import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.speech.MediaControllerSnapshot
import com.example.droidsample.speech.MediaSessionInspector
import com.example.droidsample.speech.MediaSessionInspectorState
import com.example.droidsample.speech.MediaTransportAction

/**
 * Tab showcasing [android.media.session.MediaSessionManager] and
 * [android.media.session.MediaController].
 */
@Composable
fun MediaSessionTab(
    inspector: MediaSessionInspector,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by inspector.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(state.lastActionMessage) {
        state.lastActionMessage?.let(onShowMessage)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        MediaSessionOverviewCard(
            state = state,
            onRefresh = inspector::refresh
        )

        if (!state.hasAccess) {
            NotificationListenerPromptCard(
                errorMessage = state.accessError,
                onOpenSettings = {
                    try {
                        context.startActivity(inspector.createNotificationListenerSettingsIntent())
                    } catch (_: ActivityNotFoundException) {
                        onShowMessage("Notification Listener Settings unavailable on this device")
                    }
                },
                onRetry = inspector::refresh
            )
        } else if (state.activeSessions.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No Active Media Sessions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Start playback in any media app and tap Refresh to inspect its MediaController.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            state.activeSessions.forEach { session ->
                MediaControllerCard(
                    session = session,
                    onTransportAction = { action ->
                        inspector.sendTransportAction(session.packageName, action)
                    },
                    onAdjustVolume = { direction ->
                        inspector.adjustSessionVolume(session.packageName, direction)
                    }
                )
            }
        }
    }
}

/** Overview card showing `MediaSessionManager` state, media key session, and active controller count. */
@Composable
private fun MediaSessionOverviewCard(
    state: MediaSessionInspectorState,
    onRefresh: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MediaSessionManager",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(onClick = onRefresh) {
                    Text("Refresh")
                }
            }

            val mediaKeyText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                state.mediaKeyEventPackageName ?: "None"
            } else {
                "Requires API 31+"
            }
            Text(
                text = "Media Key Event Session Package: $mediaKeyText",
                style = MaterialTheme.typography.bodyMedium
            )

            val session2Text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${state.session2TokensCount} (${state.session2TokenPackages.ifEmpty { listOf("none") }.joinToString()})"
            } else {
                "Requires API 29+"
            }
            Text(
                text = "Session2Tokens: $session2Text",
                style = MaterialTheme.typography.bodyMedium
            )

            Text(
                text = "Active Controllers: ${state.activeSessions.size}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** Prompt card shown when Notification Listener access is required to inspect media sessions. */
@Composable
private fun NotificationListenerPromptCard(
    errorMessage: String?,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Notification Listener Access Required",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = errorMessage
                    ?: "MediaSessionManager.getActiveSessions() requires Notification Listener access or MEDIA_CONTENT_CONTROL.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenSettings) {
                    Text("Open Listener Settings")
                }
                OutlinedButton(onClick = onRetry) {
                    Text("Retry")
                }
            }
        }
    }
}

/** Card displaying metadata, playback state, transport controls, and volume actions for a [MediaControllerSnapshot]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaControllerCard(
    session: MediaControllerSnapshot,
    onTransportAction: (MediaTransportAction) -> Unit,
    onAdjustVolume: (Int) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = session.packageName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = session.playbackStateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = session.title ?: "Untitled Media",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (!session.artist.isNullOrBlank() || !session.album.isNullOrBlank()) {
                Text(
                    text = listOfNotNull(session.artist, session.album)
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "Position: ${session.positionMs} ms / ${session.durationMs} ms | Speed: ${session.playbackSpeed}x",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "Queue: ${session.queueTitle ?: "None"} | Flags: 0x${session.flags.toString(16)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Volume (${session.playbackTypeLabel}): ${session.currentVolume}/${session.maxVolume}",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onAdjustVolume(AudioManager.ADJUST_LOWER) }) {
                        Text("Vol -")
                    }
                    OutlinedButton(onClick = { onAdjustVolume(AudioManager.ADJUST_RAISE) }) {
                        Text("Vol +")
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MediaTransportAction.entries.forEach { action ->
                    AssistChip(
                        onClick = { onTransportAction(action) },
                        label = { Text(action.label) }
                    )
                }
            }
        }
    }
}
