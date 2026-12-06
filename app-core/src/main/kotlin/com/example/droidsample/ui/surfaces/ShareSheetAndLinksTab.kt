package com.example.droidsample.ui.surfaces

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
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.Switch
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
import com.example.droidsample.surfaces.AppShortcutsManager
import com.example.droidsample.surfaces.DomainLinkState
import com.example.droidsample.surfaces.DomainVerificationEntry
import com.example.droidsample.surfaces.DomainVerificationReport
import com.example.droidsample.surfaces.ShareSheetAndDeepLinkBuilder

/**
 * Interactive tab for composing Android ShareSheets, inspecting App Links verification, and testing deep links.
 */
@Composable
internal fun ShareSheetAndLinksTab(
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current

    var chooserTitle by rememberSaveable { mutableStateOf("Share via DroidSample") }
    var shareSubject by rememberSaveable { mutableStateOf("DroidSample Telemetry") }
    var shareText by rememberSaveable {
        mutableStateOf("Inspecting DroidSample surfaces: droidsample://route/surfaces")
    }
    var includeCustomActions by rememberSaveable {
        mutableStateOf(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    }
    var includeInitialIntent by rememberSaveable { mutableStateOf(false) }
    var customActionLabel by rememberSaveable { mutableStateOf("Open Surfaces Lab") }
    var customActionRoute by rememberSaveable { mutableStateOf("surfaces") }
    var testDeepLinkRoute by rememberSaveable { mutableStateOf("surfaces") }

    var domainReport by remember {
        mutableStateOf(ShareSheetAndDeepLinkBuilder.inspectDomainVerification(context))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ShareSheetComposerCard(
            chooserTitle = chooserTitle,
            shareSubject = shareSubject,
            shareText = shareText,
            includeCustomActions = includeCustomActions,
            includeInitialIntent = includeInitialIntent,
            customActionLabel = customActionLabel,
            customActionRoute = customActionRoute,
            onChooserTitleChange = { chooserTitle = it },
            onShareSubjectChange = { shareSubject = it },
            onShareTextChange = { shareText = it },
            onIncludeCustomActionsChange = { includeCustomActions = it },
            onIncludeInitialIntentChange = { includeInitialIntent = it },
            onCustomActionLabelChange = { customActionLabel = it },
            onCustomActionRouteChange = { customActionRoute = it },
            onOpenShareSheet = {
                val customActions = if (includeCustomActions) {
                    listOf(
                        ShareSheetAndDeepLinkBuilder.createDeepLinkCustomAction(
                            context = context,
                            label = customActionLabel.trim().ifEmpty { "Open Surfaces Lab" },
                            targetRoute = customActionRoute.trim().ifEmpty { "surfaces" },
                        ),
                    )
                } else {
                    emptyList()
                }
                val initialIntents = if (includeInitialIntent) {
                    listOf(
                        AppShortcutsManager.buildDeepLinkIntent(
                            context = context,
                            targetRoute = customActionRoute.trim().ifEmpty { "surfaces" },
                        ),
                    )
                } else {
                    emptyList()
                }
                val chooserIntent = ShareSheetAndDeepLinkBuilder.buildShareSheetIntent(
                    context = context,
                    text = shareText,
                    subject = shareSubject.takeIf { it.isNotBlank() },
                    chooserTitle = chooserTitle.trim().ifEmpty { "Share via DroidSample" },
                    customActions = customActions,
                    initialIntents = initialIntents,
                )
                runCatching {
                    context.startActivity(chooserIntent)
                }.onFailure { error ->
                    onShowMessage("Failed to open ShareSheet: ${error.message ?: "Unknown error"}")
                }
            },
        )

        DomainVerificationCard(
            report = domainReport,
            onRefresh = {
                domainReport = ShareSheetAndDeepLinkBuilder.inspectDomainVerification(context)
                onShowMessage("Domain verification report refreshed.")
            },
            onOpenAppLinksSettings = {
                val settingsIntent = ShareSheetAndDeepLinkBuilder.buildAppLinksSettingsIntent(context)
                runCatching {
                    context.startActivity(settingsIntent)
                }.onFailure { error ->
                    onShowMessage("Could not open settings: ${error.message ?: "Unknown error"}")
                }
            },
        )

        DeepLinkTesterCard(
            route = testDeepLinkRoute,
            onRouteChange = { testDeepLinkRoute = it },
            onLaunchDeepLink = {
                val cleanRoute = testDeepLinkRoute.trim().ifEmpty { "surfaces" }
                val intent = AppShortcutsManager.buildDeepLinkIntent(context, cleanRoute)
                runCatching {
                    context.startActivity(intent)
                }.onFailure { error ->
                    onShowMessage("No handler for '$cleanRoute': ${error.message ?: "Error"}")
                }
            },
        )
    }
}

/**
 * Card form for configuring ShareSheet title, subject, text, custom actions, and initial intent options.
 */
@Composable
private fun ShareSheetComposerCard(
    chooserTitle: String,
    shareSubject: String,
    shareText: String,
    includeCustomActions: Boolean,
    includeInitialIntent: Boolean,
    customActionLabel: String,
    customActionRoute: String,
    onChooserTitleChange: (String) -> Unit,
    onShareSubjectChange: (String) -> Unit,
    onShareTextChange: (String) -> Unit,
    onIncludeCustomActionsChange: (Boolean) -> Unit,
    onIncludeInitialIntentChange: (Boolean) -> Unit,
    onCustomActionLabelChange: (String) -> Unit,
    onCustomActionRouteChange: (String) -> Unit,
    onOpenShareSheet: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "System ShareSheet Composer",
                style = MaterialTheme.typography.titleMedium,
            )

            OutlinedTextField(
                value = chooserTitle,
                onValueChange = onChooserTitleChange,
                label = { Text("Chooser Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = shareSubject,
                onValueChange = onShareSubjectChange,
                label = { Text("Subject (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = shareText,
                onValueChange = onShareTextChange,
                label = { Text("Share Text") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Android 14+ ChooserAction",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            "Attaches EXTRA_CHOOSER_CUSTOM_ACTIONS"
                        } else {
                            "Requires API 34+ (ignored on API ${Build.VERSION.SDK_INT})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = includeCustomActions,
                    onCheckedChange = onIncludeCustomActionsChange,
                )
            }

            if (includeCustomActions || includeInitialIntent) {
                OutlinedTextField(
                    value = customActionLabel,
                    onValueChange = onCustomActionLabelChange,
                    label = { Text("Custom Action Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customActionRoute,
                    onValueChange = onCustomActionRouteChange,
                    label = { Text("Action Target Route") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Include EXTRA_INITIAL_INTENTS",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "Prepends deep-link intent to chooser targets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = includeInitialIntent,
                    onCheckedChange = onIncludeInitialIntentChange,
                )
            }

            Button(
                onClick = onOpenShareSheet,
                enabled = shareText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open System ShareSheet")
            }
        }
    }
}

/**
 * Card displaying [DomainVerificationReport] status entries with refresh and App Links settings actions.
 */
@Composable
private fun DomainVerificationCard(
    report: DomainVerificationReport,
    onRefresh: () -> Unit,
    onOpenAppLinksSettings: () -> Unit,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "App Links Domain Verification",
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh domain verification")
                }
            }

            Text(
                text = "Package: ${report.packageName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusBadge(
                    label = if (report.isSupported) "API Supported" else "Unsupported",
                    highlighted = report.isSupported,
                )
                StatusBadge(
                    label = if (report.isLinkHandlingAllowed) "Link Handling Allowed" else "Link Handling Disabled",
                    highlighted = report.isLinkHandlingAllowed,
                )
            }

            if (!report.errorMessage.isNullOrBlank()) {
                Text(
                    text = report.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (report.domains.isEmpty()) {
                Text(
                    text = "No App Links domains declared in manifest or returned by DomainVerificationManager.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HorizontalDivider()
                report.domains.forEach { entry ->
                    DomainEntryRow(entry = entry)
                }
            }

            FilledTonalButton(
                onClick = onOpenAppLinksSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Open \"Open by default\" Settings"
                    } else {
                        "Open App Details Settings"
                    },
                )
            }
        }
    }
}

/**
 * Row displaying a [DomainVerificationEntry] host and its verification state badge.
 */
@Composable
private fun DomainEntryRow(entry: DomainVerificationEntry) {
    val (badgeColor, textColor) = when (entry.state) {
        DomainLinkState.VERIFIED ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        DomainLinkState.SELECTED ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        DomainLinkState.NONE ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = entry.domain,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = MaterialTheme.shapes.small,
            color = badgeColor,
        ) {
            Text(
                text = entry.state.name,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Pill badge displaying [label] with container styling determined by [highlighted].
 */
@Composable
private fun StatusBadge(
    label: String,
    highlighted: Boolean,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (highlighted) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * Card for editing and launching a deep-link [route] to test app routing.
 */
@Composable
private fun DeepLinkTesterCard(
    route: String,
    onRouteChange: (String) -> Unit,
    onLaunchDeepLink: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Link, contentDescription = null)
                Text(
                    text = "In-App Deep Link Tester",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            OutlinedTextField(
                value = route,
                onValueChange = onRouteChange,
                label = { Text("Route (droidsample://route/<route>)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedButton(
                onClick = onLaunchDeepLink,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Launch Deep Link")
            }
        }
    }
}
