package com.example.droidsample.ui.surfaces

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.surfaces.AppShortcutsManager
import com.example.droidsample.surfaces.PinnedShortcutSpec
import com.example.droidsample.surfaces.ShortcutInfoSummary
import com.example.droidsample.surfaces.ShortcutInventoryState

/**
 * Interactive tab for inspecting shortcut capabilities, pushing dynamic shortcuts, and pinning shortcuts.
 */
@Composable
internal fun AppShortcutsTab(
    onShowMessage: (String) -> Unit,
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
        val cleanLong = longLabel.trim().ifEmpty { cleanShort }
        val cleanRoute = targetRoute.trim().ifEmpty { "surfaces" }
        if (cleanId.isEmpty() || cleanShort.isEmpty()) {
            onShowMessage("Shortcut ID and Short Label are required.")
            return null
        }
        return PinnedShortcutSpec(
            id = cleanId,
            shortLabel = cleanShort,
            longLabel = cleanLong,
            targetRoute = cleanRoute,
        )
    }

    fun launchRoute(route: String) {
        val intent = AppShortcutsManager.buildDeepLinkIntent(context, route)
        runCatching {
            context.startActivity(intent)
        }.onFailure { error ->
            onShowMessage("Could not launch route '$route': ${error.message ?: "No handler"}")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ShortcutCapabilitiesCard(
            inventory = inventory,
            onRefresh = {
                shortcutsManager.refresh()
                onShowMessage("Shortcut inventory refreshed.")
            },
        )

        ShortcutBuilderCard(
            shortcutId = shortcutId,
            shortLabel = shortLabel,
            longLabel = longLabel,
            targetRoute = targetRoute,
            isRequestPinSupported = inventory.isRequestPinSupported,
            onShortcutIdChange = { shortcutId = it },
            onShortLabelChange = { shortLabel = it },
            onLongLabelChange = { longLabel = it },
            onTargetRouteChange = { targetRoute = it },
            onSelectPreset = { id, shortLbl, longLbl, route ->
                shortcutId = id
                shortLabel = shortLbl
                longLabel = longLbl
                targetRoute = route
            },
            onPushDynamic = {
                val spec = buildSpec() ?: return@ShortcutBuilderCard
                shortcutsManager.pushDynamicShortcut(spec)
                    .onSuccess { pushed ->
                        onShowMessage(
                            if (pushed) {
                                "Pushed dynamic shortcut '${spec.id}'."
                            } else {
                                "Dynamic shortcut '${spec.id}' could not be pushed."
                            },
                        )
                    }
                    .onFailure { error ->
                        onShowMessage("Push failed: ${error.message ?: "Unknown error"}")
                    }
            },
            onRequestPin = {
                val spec = buildSpec() ?: return@ShortcutBuilderCard
                shortcutsManager.requestPinShortcut(spec)
                    .onSuccess { requested ->
                        onShowMessage(
                            if (requested) {
                                "Pin request sent for '${spec.shortLabel}'."
                            } else {
                                "Launcher does not support pinning shortcuts."
                            },
                        )
                    }
                    .onFailure { error ->
                        onShowMessage("Pin failed: ${error.message ?: "Unknown error"}")
                    }
            },
        )

        ShortcutListSection(
            title = "Dynamic Shortcuts (${inventory.dynamicShortcuts.size})",
            shortcuts = inventory.dynamicShortcuts,
            emptyText = "No dynamic shortcuts registered.",
            onLaunch = { route -> launchRoute(route) },
            onRemove = { id ->
                shortcutsManager.removeDynamicShortcuts(listOf(id))
                onShowMessage("Removed dynamic shortcut '$id'.")
            },
            trailingHeaderAction = if (inventory.dynamicShortcuts.isNotEmpty()) {
                {
                    OutlinedButton(
                        onClick = {
                            shortcutsManager.removeAllDynamicShortcuts()
                            onShowMessage("Cleared all dynamic shortcuts.")
                        },
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear All")
                    }
                }
            } else {
                null
            },
        )

        ShortcutListSection(
            title = "Pinned Shortcuts (${inventory.pinnedShortcuts.size})",
            shortcuts = inventory.pinnedShortcuts,
            emptyText = "No pinned shortcuts found on the launcher.",
            onLaunch = { route -> launchRoute(route) },
            onRemove = null,
            trailingHeaderAction = null,
        )
    }
}

/**
 * Elevated card displaying launcher shortcut capabilities from [inventory] with a refresh action.
 */
@Composable
private fun ShortcutCapabilitiesCard(
    inventory: ShortcutInventoryState,
    onRefresh: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "ShortcutManagerCompat Inventory",
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh shortcuts")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Max per activity: ${inventory.maxShortcutsPerActivity}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Pinning: ${if (inventory.isRequestPinSupported) "Supported" else "Unsupported"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (inventory.isRequestPinSupported) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }

            Text(
                text = "Dynamic: ${inventory.dynamicShortcuts.size} • Pinned: ${inventory.pinnedShortcuts.size}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Card form for configuring shortcut metadata, selecting presets, pushing dynamic shortcuts, and requesting pins.
 */
@Composable
private fun ShortcutBuilderCard(
    shortcutId: String,
    shortLabel: String,
    longLabel: String,
    targetRoute: String,
    isRequestPinSupported: Boolean,
    onShortcutIdChange: (String) -> Unit,
    onShortLabelChange: (String) -> Unit,
    onLongLabelChange: (String) -> Unit,
    onTargetRouteChange: (String) -> Unit,
    onSelectPreset: (id: String, shortLbl: String, longLbl: String, route: String) -> Unit,
    onPushDynamic: () -> Unit,
    onRequestPin: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Create or Pin Shortcut",
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = {
                        onSelectPreset("surfaces_lab", "Surfaces Lab", "Open Surfaces & Widgets", "surfaces")
                    },
                    label = { Text("Surfaces") },
                )
                AssistChip(
                    onClick = {
                        onSelectPreset("home_catalog", "Catalog", "Open DroidSample Catalog", "home")
                    },
                    label = { Text("Home") },
                )
                AssistChip(
                    onClick = {
                        onSelectPreset("media_lab", "Media Lab", "Open Media3 Playback Lab", "media")
                    },
                    label = { Text("Media") },
                )
            }

            OutlinedTextField(
                value = shortcutId,
                onValueChange = onShortcutIdChange,
                label = { Text("Shortcut ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = shortLabel,
                onValueChange = onShortLabelChange,
                label = { Text("Short Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = longLabel,
                onValueChange = onLongLabelChange,
                label = { Text("Long Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = targetRoute,
                onValueChange = onTargetRouteChange,
                label = { Text("Target Route (droidsample://route/<route>)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = onPushDynamic,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Push Dynamic Shortcut")
            }

            FilledTonalButton(
                onClick = onRequestPin,
                enabled = isRequestPinSupported,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.PushPin, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (isRequestPinSupported) {
                        "Request Pin Shortcut"
                    } else {
                        "Pinning Unsupported by Launcher"
                    },
                )
            }
        }
    }
}

/**
 * Card listing [shortcuts] under [title] with optional launch, remove, and header actions.
 */
@Composable
private fun ShortcutListSection(
    title: String,
    shortcuts: List<ShortcutInfoSummary>,
    emptyText: String,
    onLaunch: (String) -> Unit,
    onRemove: ((String) -> Unit)?,
    trailingHeaderAction: (@Composable () -> Unit)?,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
                trailingHeaderAction?.invoke()
            }

            if (shortcuts.isEmpty()) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                shortcuts.forEachIndexed { index, shortcut ->
                    if (index > 0) {
                        HorizontalDivider()
                    }
                    ShortcutRow(
                        shortcut = shortcut,
                        onLaunch = onLaunch,
                        onRemove = onRemove,
                    )
                }
            }
        }
    }
}

/**
 * Row displaying a [ShortcutInfoSummary] with launch and optional remove actions.
 */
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
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = shortcut.shortLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (shortcut.longLabel.isNotBlank()) {
                Text(
                    text = shortcut.longLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "id: ${shortcut.id}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (!shortcut.targetRoute.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = "route: ${shortcut.targetRoute}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            val route = shortcut.targetRoute
            if (!route.isNullOrBlank()) {
                IconButton(onClick = { onLaunch(route) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Launch,
                        contentDescription = "Launch shortcut route",
                    )
                }
            }
            if (onRemove != null) {
                IconButton(onClick = { onRemove(shortcut.id) }) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Remove dynamic shortcut",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
