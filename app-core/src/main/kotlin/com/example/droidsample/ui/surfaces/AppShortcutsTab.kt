package com.example.droidsample.ui.surfaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.surfaces.AppShortcutsManager
import com.example.droidsample.surfaces.PinnedShortcutSpec
import com.example.droidsample.surfaces.ShortcutInfoSummary
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for inspecting shortcut capabilities, pushing dynamic shortcuts, and pinning shortcuts.
 */
@Composable
internal fun AppShortcutsTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shortcutsManager = remember(context) { AppShortcutsManager(context) }
    val inventory by shortcutsManager.inventory.collectAsStateWithLifecycle()

    var shortcutId by rememberSaveable { mutableStateOf("surfaces_lab") }
    var shortLabel by rememberSaveable { mutableStateOf("Surfaces Lab") }
    var longLabel by rememberSaveable { mutableStateOf("Open Surfaces & Widgets") }
    var targetRoute by rememberSaveable { mutableStateOf("surfaces") }

    fun buildSpec(): PinnedShortcutSpec? {
        val cleanId = shortcutId.trim()
        val cleanShort = shortLabel.trim()
        if (cleanId.isEmpty() || cleanShort.isEmpty()) {
            onShowMessage("Shortcut ID and Short Label are required.")
            return null
        }
        return PinnedShortcutSpec(
            id = cleanId,
            shortLabel = cleanShort,
            longLabel = longLabel.trim().ifEmpty { cleanShort },
            targetRoute = targetRoute.trim().ifEmpty { "surfaces" },
        )
    }

    fun applyPreset(id: String, shortLbl: String, longLbl: String, route: String) {
        shortcutId = id; shortLabel = shortLbl; longLabel = longLbl; targetRoute = route
    }

    fun launchRoute(route: String) {
        val intent = AppShortcutsManager.buildDeepLinkIntent(context, route)
        runCatching { context.startActivity(intent) }
            .onFailure { onShowMessage("Could not launch route '$route': ${it.message ?: "No handler"}") }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "ShortcutManagerCompat Inventory",
                columns = 2,
                headerAction = {
                    IconButton(onClick = {
                        shortcutsManager.refresh()
                        onShowMessage("Shortcut inventory refreshed.")
                    }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh shortcuts") }
                },
                metrics = listOf(
                    LabMetric("Max / Activity", "${inventory.maxShortcutsPerActivity}", Icons.Default.Apps, LabTone.PRIMARY),
                    LabMetric("Pinning", if (inventory.isRequestPinSupported) "Supported" else "Unsupported", Icons.Default.PushPin, if (inventory.isRequestPinSupported) LabTone.SUCCESS else LabTone.ERROR),
                    LabMetric("Dynamic", "${inventory.dynamicShortcuts.size}", Icons.Default.Bolt, LabTone.INFO),
                    LabMetric("Pinned", "${inventory.pinnedShortcuts.size}", Icons.Default.PushPin, LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabSectionCard(title = "Create or Pin Shortcut", icon = Icons.Default.Add) {
                LabQuickActions(
                    "Surfaces" to { applyPreset("surfaces_lab", "Surfaces Lab", "Open Surfaces & Widgets", "surfaces") },
                    "Home" to { applyPreset("home_catalog", "Catalog", "Open DroidSample Catalog", "home") },
                    "Media" to { applyPreset("media_lab", "Media Lab", "Open Media3 Playback Lab", "media") },
                    style = LabActionStyle.OUTLINED,
                )
                LabTextField(shortcutId, { shortcutId = it }, "Shortcut ID", monospace = true)
                LabTextField(shortLabel, { shortLabel = it }, "Short Label")
                LabTextField(longLabel, { longLabel = it }, "Long Label")
                LabTextField(targetRoute, { targetRoute = it }, "Target Route (droidsample://route/<route>)", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Push Dynamic Shortcut",
                            icon = Icons.Default.Add,
                            onClick = {
                                val spec = buildSpec()
                                if (spec != null) {
                                    shortcutsManager.pushDynamicShortcut(spec = spec)
                                        .onSuccess { pushed -> onShowMessage(if (pushed) "Pushed dynamic shortcut '${spec.id}'." else "Dynamic shortcut '${spec.id}' could not be pushed.") }
                                        .onFailure { onShowMessage("Push failed: ${it.message ?: "Unknown error"}") }
                                }
                            },
                        ),
                        LabAction(
                            label = if (inventory.isRequestPinSupported) "Request Pin Shortcut" else "Pinning Unsupported by Launcher",
                            icon = Icons.Default.PushPin,
                            style = LabActionStyle.TONAL,
                            enabled = inventory.isRequestPinSupported,
                            onClick = {
                                val spec = buildSpec()
                                if (spec != null) {
                                    shortcutsManager.requestPinShortcut(spec = spec)
                                        .onSuccess { requested -> onShowMessage(if (requested) "Pin request sent for '${spec.shortLabel}'." else "Launcher does not support pinning shortcuts.") }
                                        .onFailure { onShowMessage("Pin failed: ${it.message ?: "Unknown error"}") }
                                }
                            },
                        ),
                    ),
                )
            }
        }

        item {
            ShortcutListSection(
                title = "Dynamic Shortcuts (${inventory.dynamicShortcuts.size})",
                shortcuts = inventory.dynamicShortcuts,
                emptyText = "No dynamic shortcuts registered.",
                onLaunch = ::launchRoute,
                onRemove = { id ->
                    shortcutsManager.removeDynamicShortcuts(listOf(id))
                    onShowMessage("Removed dynamic shortcut '$id'.")
                },
                onClearAll = if (inventory.dynamicShortcuts.isNotEmpty()) {
                    {
                        shortcutsManager.removeAllDynamicShortcuts()
                        onShowMessage("Cleared all dynamic shortcuts.")
                    }
                } else null,
            )
        }

        item {
            ShortcutListSection(
                title = "Pinned Shortcuts (${inventory.pinnedShortcuts.size})",
                shortcuts = inventory.pinnedShortcuts,
                emptyText = "No pinned shortcuts found on the launcher.",
                onLaunch = ::launchRoute,
                onRemove = null,
            )
        }
    }
}

/**
 * Card listing [shortcuts] under [title] with optional launch, remove, and clear-all actions.
 */
@Composable
private fun ShortcutListSection(
    title: String,
    shortcuts: List<ShortcutInfoSummary>,
    emptyText: String,
    onLaunch: (String) -> Unit,
    onRemove: ((String) -> Unit)?,
    onClearAll: (() -> Unit)? = null,
) {
    LabSectionCard(
        title = title,
        headerAction = onClearAll?.let { clearAction ->
            { LabActionRow(listOf(LabAction("Clear All", clearAction, Icons.Default.DeleteSweep, LabActionStyle.OUTLINED))) }
        },
    ) {
        if (shortcuts.isEmpty()) {
            Text(text = emptyText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            shortcuts.forEachIndexed { index, shortcut ->
                if (index > 0) HorizontalDivider()
                ShortcutRow(shortcut = shortcut, onLaunch = onLaunch, onRemove = onRemove)
            }
        }
    }
}

/**
 * Row displaying a [ShortcutInfoSummary] with launch and optional remove actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutRow(
    shortcut: ShortcutInfoSummary,
    onLaunch: (String) -> Unit,
    onRemove: ((String) -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
            Text(text = shortcut.shortLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (shortcut.longLabel.isNotBlank()) {
                Text(text = shortcut.longLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
            ) {
                LabStatusBadge("id: ${shortcut.id}", LabTone.NEUTRAL)
                LabStatusBadge(
                    text = if (shortcut.isDynamic) "Dynamic" else "Static",
                    tone = if (shortcut.isDynamic) LabTone.INFO else LabTone.NEUTRAL,
                )
                LabStatusBadge(
                    text = if (shortcut.isPinned) "Pinned" else "Unpinned",
                    tone = if (shortcut.isPinned) LabTone.PRIMARY else LabTone.NEUTRAL,
                )
                LabStatusBadge(
                    text = if (shortcut.isEnabled) "Enabled" else "Disabled",
                    tone = if (shortcut.isEnabled) LabTone.SUCCESS else LabTone.WARNING,
                )
                if (!shortcut.targetRoute.isNullOrBlank()) LabStatusBadge("route: ${shortcut.targetRoute}", LabTone.INFO)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val route = shortcut.targetRoute
            if (!route.isNullOrBlank()) {
                IconButton(onClick = { onLaunch(route) }) {
                    Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = "Launch shortcut route")
                }
            }
            if (onRemove != null) {
                IconButton(onClick = { onRemove(shortcut.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove dynamic shortcut", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
