package com.example.droidsample.ui.surfaces

import android.app.StatusBarManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.surfaces.QuickSettingsLabTileService
import com.example.droidsample.surfaces.QuickSettingsTileSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Interactive tab for previewing and controlling the Quick Settings tile service.
 */
@Composable
internal fun QuickSettingsTileTab(
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val tileSnapshot by QuickSettingsLabTileService.tileState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        QuickSettingsLabTileService.refreshSnapshot(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TilePreviewCard(snapshot = tileSnapshot)

        TileControlsCard(
            snapshot = tileSnapshot,
            onToggleActive = { active ->
                QuickSettingsLabTileService.setLabActive(context, active)
                onShowMessage("Lab tile set to ${if (active) "Active" else "Standby"}.")
            },
            onRefreshSnapshot = {
                val refreshed = QuickSettingsLabTileService.refreshSnapshot(context)
                onShowMessage("Snapshot refreshed (${refreshed.subtitle}).")
            },
            onRequestListening = {
                QuickSettingsLabTileService.requestListening(context)
                onShowMessage("Requested Quick Settings tile listening update.")
            },
            onRequestAddTile = {
                QuickSettingsLabTileService.requestAddTile(
                    context = context,
                    onResult = { resultCode ->
                        onShowMessage(describeAddTileResult(resultCode))
                    },
                ).onSuccess { supported ->
                    if (!supported) {
                        onShowMessage(
                            "System add-tile prompt requires Android 13+ (API 33+).",
                        )
                    }
                }.onFailure { error ->
                    onShowMessage("Add tile request failed: ${error.message ?: "Unknown error"}")
                }
            },
        )
    }
}

/**
 * Elevated card rendering a visual preview of the Quick Settings tile from [snapshot].
 */
@Composable
private fun TilePreviewCard(snapshot: QuickSettingsTileSnapshot) {
    val tileContainerColor = if (snapshot.isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val tileContentColor = if (snapshot.isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quick Settings Tile Preview",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (snapshot.isTileAdded) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = if (snapshot.isTileAdded) "Added to QS" else "Not Added",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (snapshot.isTileAdded) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = tileContainerColor,
                contentColor = tileContentColor,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = snapshot.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = snapshot.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            val updatedLabel = if (snapshot.lastUpdatedEpochMs > 0L) {
                SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    .format(Date(snapshot.lastUpdatedEpochMs))
            } else {
                "Never"
            }
            Text(
                text = "Last updated: $updatedLabel",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Card providing controls to toggle tile state, refresh its snapshot, request listening, or add the tile.
 */
@Composable
private fun TileControlsCard(
    snapshot: QuickSettingsTileSnapshot,
    onToggleActive: (Boolean) -> Unit,
    onRefreshSnapshot: () -> Unit,
    onRequestListening: () -> Unit,
    onRequestAddTile: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lab Tile Active State",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "Syncs persisted preference and requests TileService refresh",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = snapshot.isActive,
                    onCheckedChange = onToggleActive,
                )
            }

            HorizontalDivider()

            Button(
                onClick = onRequestAddTile,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Filled.AddToHomeScreen, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Request Add Tile to Quick Settings")
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Text(
                    text = "System add-tile prompt requires Android 13 (API 33+). Older versions can add the tile manually from the Quick Settings editor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilledTonalButton(
                onClick = onRequestListening,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Request Listening State")
            }

            OutlinedButton(
                onClick = onRefreshSnapshot,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Refresh Snapshot from Prefs")
            }
        }
    }
}

/**
 * Maps a `StatusBarManager` add-tile [resultCode] to a human-readable status message.
 */
private fun describeAddTileResult(resultCode: Int): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return "Add-tile result code: $resultCode"
    }
    return when (resultCode) {
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
            "Tile added to Quick Settings."
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
            "Tile is already in Quick Settings."
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED ->
            "User declined or tile was not added."
        else -> "Quick Settings add-tile result code: $resultCode"
    }
}
