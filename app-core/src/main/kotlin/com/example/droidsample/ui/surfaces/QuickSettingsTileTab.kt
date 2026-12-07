package com.example.droidsample.ui.surfaces

import android.app.Activity
import android.app.StatusBarManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.surfaces.QuickSettingsLabTileService
import com.example.droidsample.surfaces.QuickSettingsTileSnapshot
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for previewing and controlling the Quick Settings tile service.
 */
@Composable
internal fun QuickSettingsTileTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val tileSnapshot by QuickSettingsLabTileService.tileState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { QuickSettingsLabTileService.refreshSnapshot(context, activity) }

    val updatedText = if (tileSnapshot.lastUpdatedEpochMs > 0L) {
        LabFormatters.formatTimestamp(tileSnapshot.lastUpdatedEpochMs)
    } else {
        "Never"
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Quick Settings Tile Status",
                columns = 3,
                metrics = listOf(
                    LabMetric("State", if (tileSnapshot.isActive) "Active" else "Standby", Icons.Default.Tune, if (tileSnapshot.isActive) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Placement", if (tileSnapshot.isTileAdded) "Added" else "Not Added", Icons.AutoMirrored.Filled.AddToHomeScreen, if (tileSnapshot.isTileAdded) LabTone.PRIMARY else LabTone.NEUTRAL),
                    LabMetric("Updated", updatedText, Icons.Default.Refresh, LabTone.INFO),
                ),
            )
        }

        item { TilePreviewCard(snapshot = tileSnapshot, updatedLabel = updatedText) }

        item {
            LabSectionCard(title = "Tile Controls", icon = Icons.Default.Tune) {
                LabSwitchRow(
                    title = "Lab Tile Active State",
                    subtitle = "Syncs persisted preference and requests TileService refresh",
                    checked = tileSnapshot.isActive,
                    onCheckedChange = { active ->
                        QuickSettingsLabTileService.setLabActive(context, active)
                        onShowMessage("Lab tile set to ${if (active) "Active" else "Standby"}.")
                    },
                )
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    LabBanner(
                        message = "System add-tile prompt requires Android 13 (API 33+). Older versions can add the tile manually from the Quick Settings editor.",
                        tone = LabTone.INFO,
                    )
                }
                LabActionRow(
                    listOf(
                        LabAction("Request Add Tile", {
                            QuickSettingsLabTileService.requestAddTile(
                                context = context,
                                onResult = { onShowMessage(describeAddTileResult(it)) },
                            ).onSuccess { supported ->
                                if (!supported) onShowMessage("System add-tile prompt requires Android 13+ (API 33+).")
                            }.onFailure { onShowMessage("Add tile request failed: ${it.message ?: "Unknown error"}") }
                        }, Icons.AutoMirrored.Filled.AddToHomeScreen),
                        LabAction("Request Listening State", {
                            QuickSettingsLabTileService.requestListening(context)
                            onShowMessage("Requested Quick Settings tile listening update.")
                        }, Icons.Default.NotificationsActive, LabActionStyle.TONAL),
                        LabAction("Refresh Snapshot", {
                            val refreshed = QuickSettingsLabTileService.refreshSnapshot(context, activity)
                            onShowMessage("Snapshot refreshed (${refreshed.subtitle}).")
                        }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                        LabAction("Check Capture Note", {
                            val supported = QuickSettingsLabTileService.canLaunchCaptureContentForNote(context, activity)
                            QuickSettingsLabTileService.refreshSnapshot(context, activity)
                            onShowMessage(
                                if (supported) "Capture content for note is allowed (API 34+)."
                                else "Capture content for note is unavailable or requires API 34+.",
                            )
                        }, Icons.Default.Security, LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "TileService & StatusBarManager Telemetry", icon = Icons.Default.Security) {
                LabKeyValueList(
                    "State Description" to tileSnapshot.stateDescription,
                    "Content Description" to tileSnapshot.contentDescription,
                    monospace = true,
                )
                LabBooleanList(
                    "Device Locked (isLocked)" to tileSnapshot.isLocked,
                    "Secure Lockscreen (isSecure)" to tileSnapshot.isSecure,
                    "Click Launch Intent (API 34+)" to tileSnapshot.hasActivityLaunchForClick,
                    "Capture Note Allowed (API 34+)" to tileSnapshot.canLaunchCaptureNote,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
            }
        }
    }
}

/**
 * Card rendering a visual preview of the Quick Settings tile from [snapshot].
 */
@Composable
private fun TilePreviewCard(
    snapshot: QuickSettingsTileSnapshot,
    updatedLabel: String,
) {
    val containerColor = if (snapshot.isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (snapshot.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    LabSectionCard(
        title = "Quick Settings Tile Preview",
        badge = {
            LabStatusBadge(
                text = if (snapshot.isTileAdded) "Added to QS" else "Not Added",
                tone = if (snapshot.isTileAdded) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = DroidSpacing.lg, vertical = DroidSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DroidSpacing.md),
            ) {
                Icon(imageVector = Icons.Default.Tune, contentDescription = null)
                Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs / 2)) {
                    Text(text = snapshot.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(text = snapshot.subtitle, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        LabKeyValueList(
            "Last Updated" to updatedLabel,
            monospace = true,
        )
    }
}

/**
 * Maps a `StatusBarManager` add-tile [resultCode] to a human-readable status message.
 */
private fun describeAddTileResult(resultCode: Int): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return "Add-tile result code: $resultCode"
    return when (resultCode) {
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Tile added to Quick Settings."
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Tile is already in Quick Settings."
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "User declined or tile was not added."
        else -> "Quick Settings add-tile result code: $resultCode"
    }
}

/**
 * Unwraps this [Context] chain to find the hosting [Activity], or returns `null`.
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
