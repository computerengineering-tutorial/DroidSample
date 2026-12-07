package com.example.droidsample.ui.surfaces

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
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
import com.example.droidsample.surfaces.AppShortcutsManager
import com.example.droidsample.surfaces.DomainLinkState
import com.example.droidsample.surfaces.DomainVerificationEntry
import com.example.droidsample.surfaces.ShareSheetAndDeepLinkBuilder
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCommandCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for composing Android ShareSheets, inspecting App Links verification, and testing deep links.
 */
@Composable
internal fun ShareSheetAndLinksTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    var chooserTitle by rememberSaveable { mutableStateOf("Share via DroidSample") }
    var shareSubject by rememberSaveable { mutableStateOf("DroidSample Telemetry") }
    var shareText by rememberSaveable { mutableStateOf("Inspecting DroidSample surfaces: droidsample://route/surfaces") }
    var includeCustomActions by rememberSaveable { mutableStateOf(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) }
    var includeInitialIntent by rememberSaveable { mutableStateOf(false) }
    var customActionLabel by rememberSaveable { mutableStateOf("Open Surfaces Lab") }
    var customActionRoute by rememberSaveable { mutableStateOf("surfaces") }
    var testDeepLinkRoute by rememberSaveable { mutableStateOf("surfaces") }
    var domainReport by remember { mutableStateOf(ShareSheetAndDeepLinkBuilder.inspectDomainVerification(context)) }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(title = "System ShareSheet Composer", icon = Icons.Default.Share) {
                LabTextField(chooserTitle, { chooserTitle = it }, "Chooser Title")
                LabTextField(shareSubject, { shareSubject = it }, "Subject (Optional)")
                LabTextField(shareText, { shareText = it }, "Share Text", singleLine = false)

                LabSwitchRow(
                    title = "Android 14+ ChooserAction",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) "Attaches EXTRA_CHOOSER_CUSTOM_ACTIONS" else "Requires API 34+ (ignored on API ${Build.VERSION.SDK_INT})",
                    checked = includeCustomActions,
                    onCheckedChange = { includeCustomActions = it },
                )
                if (includeCustomActions || includeInitialIntent) {
                    LabTextField(customActionLabel, { customActionLabel = it }, "Custom Action Label")
                    LabTextField(customActionRoute, { customActionRoute = it }, "Action Target Route", monospace = true)
                }
                LabSwitchRow(
                    title = "Include EXTRA_INITIAL_INTENTS",
                    subtitle = "Prepends deep-link intent to chooser targets",
                    checked = includeInitialIntent,
                    onCheckedChange = { includeInitialIntent = it },
                )

                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Open System ShareSheet",
                            icon = Icons.Default.Share,
                            enabled = shareText.isNotBlank(),
                            onClick = {
                                val route = customActionRoute.trim().ifEmpty { "surfaces" }
                                val customActions = if (includeCustomActions) {
                                    listOf(
                                        ShareSheetAndDeepLinkBuilder.createDeepLinkCustomAction(
                                            context = context,
                                            label = customActionLabel.trim().ifEmpty { "Open Surfaces Lab" },
                                            targetRoute = route,
                                        ),
                                    )
                                } else emptyList()
                                val initialIntents = if (includeInitialIntent) {
                                    listOf(AppShortcutsManager.buildDeepLinkIntent(context, route))
                                } else emptyList()
                                val chooserIntent = ShareSheetAndDeepLinkBuilder.buildShareSheetIntent(
                                    context = context,
                                    text = shareText,
                                    subject = shareSubject.takeIf { it.isNotBlank() },
                                    chooserTitle = chooserTitle.trim().ifEmpty { "Share via DroidSample" },
                                    customActions = customActions,
                                    initialIntents = initialIntents,
                                )
                                runCatching { context.startActivity(chooserIntent) }
                                    .onFailure { onShowMessage("Failed to open ShareSheet: ${it.message ?: "Unknown error"}") }
                            },
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "App Links Domain Verification",
                subtitle = "Package: ${domainReport.packageName}",
                icon = Icons.Default.Link,
                headerAction = {
                    IconButton(onClick = {
                        domainReport = ShareSheetAndDeepLinkBuilder.inspectDomainVerification(context)
                        onShowMessage("Domain verification report refreshed.")
                    }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh domain verification") }
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabStatusBadge(if (domainReport.isSupported) "API Supported" else "Unsupported", if (domainReport.isSupported) LabTone.SUCCESS else LabTone.NEUTRAL)
                    LabStatusBadge(if (domainReport.isLinkHandlingAllowed) "Link Handling Allowed" else "Link Handling Disabled", if (domainReport.isLinkHandlingAllowed) LabTone.PRIMARY else LabTone.NEUTRAL)
                }
                if (!domainReport.errorMessage.isNullOrBlank()) {
                    LabBanner(message = domainReport.errorMessage.orEmpty(), tone = LabTone.ERROR)
                }
                if (domainReport.domains.isEmpty()) {
                    Text(
                        text = "No App Links domains declared in manifest or returned by DomainVerificationManager.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    HorizontalDivider()
                    domainReport.domains.forEach { entry -> DomainEntryRow(entry = entry) }
                }
                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Open \"Open by default\" Settings" else "Open App Details Settings",
                            icon = Icons.Default.Settings,
                            style = LabActionStyle.TONAL,
                            onClick = {
                                val settingsIntent = ShareSheetAndDeepLinkBuilder.buildAppLinksSettingsIntent(context)
                                runCatching { context.startActivity(settingsIntent) }
                                    .onFailure { onShowMessage("Could not open settings: ${it.message ?: "Unknown error"}") }
                            },
                        ),
                    ),
                )
            }
        }

        item {
            LabCommandCard(
                title = "In-App Deep Link Tester",
                value = testDeepLinkRoute,
                onValueChange = { testDeepLinkRoute = it },
                fieldLabel = "Route (droidsample://route/<route>)",
                buttonLabel = "Launch Deep Link",
                icon = Icons.AutoMirrored.Filled.Launch,
                monospace = true,
                onExecute = {
                    val cleanRoute = testDeepLinkRoute.trim().ifEmpty { "surfaces" }
                    val intent = AppShortcutsManager.buildDeepLinkIntent(context, cleanRoute)
                    runCatching { context.startActivity(intent) }
                        .onFailure { onShowMessage("No handler for '$cleanRoute': ${it.message ?: "Error"}") }
                },
            )
        }
    }
}

/**
 * Row displaying a [DomainVerificationEntry] host and its verification state badge.
 */
@Composable
private fun DomainEntryRow(entry: DomainVerificationEntry) {
    val tone = when (entry.state) {
        DomainLinkState.VERIFIED -> LabTone.SUCCESS
        DomainLinkState.SELECTED -> LabTone.INFO
        DomainLinkState.NONE -> LabTone.NEUTRAL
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
        LabStatusBadge(text = entry.state.name, tone = tone)
    }
}
