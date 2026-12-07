package com.example.droidsample.ui.platform36

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.platform36.EmbeddedPhotoPickerBridge
import com.example.droidsample.platform36.PhotoAccessGranularity
import com.example.droidsample.platform36.VisualMediaFilter
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for configuring and launching the Photo Picker and inspecting media access granularity.
 */
@Composable
internal fun PhotoPickerTab(
    bridge: EmbeddedPhotoPickerBridge,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val capabilities by bridge.capabilities.collectAsStateWithLifecycle()
    val embeddedState by bridge.embeddedState.collectAsStateWithLifecycle()
    val mediaDiagnostics by bridge.mediaStoreDiagnostics.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    var includeVideo by rememberSaveable { mutableStateOf(true) }
    var selectedFilter by rememberSaveable { mutableStateOf(VisualMediaFilter.IMAGE_AND_VIDEO) }
    var mimeTypeInput by rememberSaveable { mutableStateOf("image/gif") }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var lastPermissionSummary by rememberSaveable { mutableStateOf<String?>(null) }
    var orderedSelection by rememberSaveable { mutableStateOf(true) }
    var embeddedMaxLimit by rememberSaveable { mutableIntStateOf(5) }

    DisposableEffect(bridge) {
        onDispose { bridge.closeEmbeddedSession() }
    }

    val requiredPermissions = remember(includeVideo, capabilities) {
        bridge.getRequiredMediaPermissions(includeVideo = includeVideo)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val updated = bridge.refreshCapabilities()
        val summary = "Granted ${results.values.count { it }}/${results.size} • Granularity: ${updated.accessGranularity.name}"
        lastPermissionSummary = summary
        onShowMessage(summary)
    }

    val singlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            selectedUris = listOf(uri)
            onShowMessage("Selected 1 media item")
        } else {
            onShowMessage("Photo Picker dismissed without selection")
        }
    }

    val maxMultiItems = remember(capabilities.maxPickImagesLimit) {
        capabilities.maxPickImagesLimit.coerceIn(2, 10)
    }
    val multiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxMultiItems),
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris = uris
            onShowMessage("Selected ${uris.size} media item(s)")
        } else {
            onShowMessage("Multi-select Photo Picker dismissed")
        }
    }

    val granularityTone = when (capabilities.accessGranularity) {
        PhotoAccessGranularity.FULL -> LabTone.SUCCESS
        PhotoAccessGranularity.PARTIAL_USER_SELECTED -> LabTone.WARNING
        PhotoAccessGranularity.DENIED -> LabTone.ERROR
    }

    fun launchRequest(errorPrefix: String, action: () -> Unit) {
        runCatching(action).onFailure { onShowMessage("$errorPrefix: ${it.message}") }
    }

    LabScrollPage(modifier = modifier) {
        LabMetricCard(
            title = "Media Access & Capabilities",
            icon = Icons.Default.PhotoLibrary,
            badge = { LabStatusBadge(text = capabilities.accessGranularity.name, tone = granularityTone) },
            metrics = listOf(
                LabMetric("System Picker", if (capabilities.isSystemPhotoPickerAvailable) "Available" else "Fallback", Icons.Default.PhotoLibrary, if (capabilities.isSystemPhotoPickerAvailable) LabTone.SUCCESS else LabTone.WARNING),
                LabMetric("Max Pick Limit", "${capabilities.maxPickImagesLimit} (API ${Build.VERSION.SDK_INT})", Icons.Default.Collections, LabTone.PRIMARY),
                LabMetric("Partial Access", if (capabilities.supportsPartialAccess) "Supported" else "API < 34", Icons.Default.Lock, if (capabilities.supportsPartialAccess) LabTone.SUCCESS else LabTone.NEUTRAL),
                LabMetric("Selected URIs", "${selectedUris.size}", Icons.Default.CheckCircle, LabTone.INFO),
            ),
        )

        if (!capabilities.isSystemPhotoPickerAvailable) {
            LabBanner("System Photo Picker is unavailable on this device; requests may fall back to standard document/gallery intents.", tone = LabTone.ERROR)
        }

        LabQuickActions(
            "Refresh Capabilities" to {
                val updated = bridge.refreshCapabilities()
                onShowMessage("Access: ${updated.accessGranularity.name}, Max: ${updated.maxPickImagesLimit}")
            },
            style = LabActionStyle.OUTLINED,
        )

        LabSectionCard(title = "Granular Media Permissions", icon = Icons.Default.Lock) {
            LabSwitchRow("Include video permissions", checked = includeVideo, onCheckedChange = { includeVideo = it })
            LabKeyValueList("Required (API ${Build.VERSION.SDK_INT})" to requiredPermissions.joinToString(", ") { it.substringAfterLast('.') }, monospace = true)
            lastPermissionSummary?.let { LabBanner(it, tone = LabTone.INFO) }
            LabQuickActions(
                "Request Media Permissions" to {
                    launchRequest("Permission request failed") { permissionsLauncher.launch(requiredPermissions) }
                },
            )
        }

        LabSectionCard(title = "System Photo Picker", icon = Icons.Default.Collections) {
            LabChipSelector(VisualMediaFilter.entries, selectedFilter, { selectedFilter = it }, { it.name.replace('_', ' ') })
            LabActionRow(
                listOf(
                    LabAction("Pick Single", { launchRequest("Photo Picker launch failed") { singlePickerLauncher.launch(bridge.buildPickVisualMediaRequest(selectedFilter)) } }, style = LabActionStyle.FILLED),
                    LabAction("Pick Multiple (≤$maxMultiItems)", { launchRequest("Multi Photo Picker failed") { multiPickerLauncher.launch(bridge.buildPickVisualMediaRequest(selectedFilter)) } }, style = LabActionStyle.TONAL),
                ),
            )
            HorizontalDivider()
            LabChipSelector(listOf("image/gif", "image/png", "video/mp4"), mimeTypeInput, { mimeTypeInput = it }, { it })
            LabTextField(value = mimeTypeInput, onValueChange = { mimeTypeInput = it }, label = "MIME type", monospace = true)
            LabQuickActions(
                "Pick by MIME Type" to {
                    val trimmed = mimeTypeInput.trim()
                    if (trimmed.isEmpty()) onShowMessage("Enter a valid MIME type (e.g. image/gif)")
                    else launchRequest("MIME picker failed") { singlePickerLauncher.launch(bridge.buildSingleMimeTypeRequest(trimmed)) }
                },
                style = LabActionStyle.OUTLINED,
            )
        }

        if (selectedUris.isEmpty()) {
            LabEmptyState(Icons.Default.PhotoLibrary, "No media URIs selected yet", "Use Pick Single, Pick Multiple, or MIME-filtered requests above.")
        } else {
            LabSectionCard("Selected Media (${selectedUris.size})", headerAction = { TextButton(onClick = { selectedUris = emptyList() }) { Text("Clear") } }) {
                LabCodeBlock(selectedUris.mapIndexed { index, uri -> "${index + 1}. $uri" }.joinToString("\n"), title = "Selected URIs")
                LabActionRow(
                    listOf(
                        LabAction("Inspect First URI", {
                            val d = bridge.inspectMediaStoreDiagnostics(selectedUris.firstOrNull())
                            onShowMessage(d.lastUriInspection)
                        }, style = LabActionStyle.TONAL),
                        LabAction("Build MediaStore Requests", {
                            val summary = bridge.buildMediaStoreRequestSummary(selectedUris)
                            onShowMessage(summary)
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        LabSectionCard(
            title = "Embedded Photo Picker (API 35+)",
            subtitle = "EmbeddedPhotoPickerProviderFactory, FeatureInfo.Builder & Session",
            icon = Icons.Default.Collections,
            badge = { SupportStatusBadge(embeddedState.isEmbeddedPickerSupported) },
        ) {
            LabBooleanList(
                "Embedded Picker Supported (API 35+)" to embeddedState.isEmbeddedPickerSupported,
                "Provider Created" to embeddedState.providerCreated,
                "SurfacePackage Available" to embeddedState.surfacePackageAvailable,
                trueLabel = "Yes",
                falseLabel = "No",
            )
            LabKeyValueList(
                "Session State" to embeddedState.sessionStateLabel,
                "FeatureInfo" to embeddedState.featureInfoSummary,
                "URI Grants / Revokes" to "${embeddedState.grantedUrisCount} / ${embeddedState.revokedUrisCount}",
                "Selection Complete Count" to embeddedState.selectionCompleteCount.toString(),
                "Last Error" to (embeddedState.lastError ?: "None"),
                monospace = true,
            )
            LabSwitchRow(
                title = "Ordered selection",
                checked = orderedSelection,
                onCheckedChange = { orderedSelection = it },
            )
            LabChipSelector(
                options = listOf(1, 3, 5, 10),
                selected = embeddedMaxLimit,
                onSelect = { embeddedMaxLimit = it },
                labelProvider = { "Max $it" },
            )
            LabActionRow(
                listOf(
                    LabAction("Build FeatureInfo", {
                        val summary = bridge.buildEmbeddedFeatureInfoSummary(
                            maxLimit = embeddedMaxLimit,
                            ordered = orderedSelection,
                            mimeTypes = listOf(mimeTypeInput.ifBlank { "image/*" }),
                            preSelectedUris = selectedUris,
                        )
                        onShowMessage("FeatureInfo: $summary")
                    }, style = LabActionStyle.TONAL, enabled = embeddedState.isEmbeddedPickerSupported),
                    LabAction("Open Session", {
                        val displayId = view.display?.displayId ?: 0
                        bridge.openEmbeddedPickerSession(
                            hostToken = view.windowToken,
                            displayId = displayId,
                            width = view.width.coerceAtLeast(400),
                            height = 600,
                            maxLimit = embeddedMaxLimit,
                            ordered = orderedSelection,
                            preSelectedUris = selectedUris,
                        ).onSuccess { onShowMessage(it) }
                            .onFailure { onShowMessage("Open session failed: ${it.message}") }
                    }, style = LabActionStyle.FILLED, enabled = embeddedState.isEmbeddedPickerSupported),
                    LabAction("Notify Resize/Expand", {
                        bridge.notifyEmbeddedSession(
                            width = view.width.coerceAtLeast(400),
                            height = 800,
                            visible = true,
                            expanded = true,
                            config = context.resources.configuration,
                        ).onSuccess { onShowMessage("Notified EmbeddedPhotoPickerSession") }
                            .onFailure { onShowMessage("Notify failed: ${it.message}") }
                    }, style = LabActionStyle.OUTLINED, enabled = embeddedState.sessionStateLabel == "OPENED"),
                    LabAction("Close Session", {
                        bridge.closeEmbeddedSession(selectedUris)
                        onShowMessage("Closed EmbeddedPhotoPickerSession")
                    }, style = LabActionStyle.DESTRUCTIVE, enabled = embeddedState.sessionStateLabel == "OPENED"),
                ),
            )
        }

        LabCollapsibleSection(
            title = "MediaStore Volumes & Query Diagnostics",
            subtitle = "MediaStore volumes, cloud provider, pick intents & match args",
            icon = Icons.Default.PhotoLibrary,
        ) {
            LabBooleanList(
                "Can Manage Media" to mediaDiagnostics.canManageMedia,
                "Current System Gallery" to mediaDiagnostics.isCurrentSystemGallery,
                "Cloud Provider Supported" to mediaDiagnostics.cloudProviderSupported,
                "Cloud Provider Current" to mediaDiagnostics.cloudProviderIsCurrent,
                trueLabel = "Yes",
                falseLabel = "No",
            )
            LabKeyValueList(
                "MediaStore Version" to mediaDiagnostics.mediaStoreVersion,
                "Primary Volume Generation" to mediaDiagnostics.primaryVolumeGeneration.toString(),
                "External Volumes" to mediaDiagnostics.externalVolumeNames.ifEmpty { listOf("None") }.joinToString(", "),
                "Recent Volumes" to mediaDiagnostics.recentExternalVolumeNames.ifEmpty { listOf("None") }.joinToString(", "),
                "Query Match Args" to mediaDiagnostics.matchConstantsSummary,
                "Last URI Inspection" to mediaDiagnostics.lastUriInspection,
                monospace = true,
            )
            LabActionRow(
                listOf(
                    LabAction("Refresh MediaStore", {
                        bridge.inspectMediaStoreDiagnostics(selectedUris.firstOrNull())
                        onShowMessage("Refreshed MediaStore diagnostics")
                    }, style = LabActionStyle.OUTLINED),
                    LabAction("Launch ACTION_PICK_IMAGES", {
                        val intent = bridge.buildMediaStorePickIntent(
                            maxItems = embeddedMaxLimit,
                            ordered = orderedSelection,
                            launchAlbumsTab = false,
                        )
                        if (intent != null) {
                            launchRequest("ACTION_PICK_IMAGES failed") { context.startActivity(intent) }
                        } else {
                            onShowMessage("ACTION_PICK_IMAGES requires API 33+")
                        }
                    }, style = LabActionStyle.TONAL),
                    LabAction("Pick Images Settings", {
                        val intent = bridge.buildPickImagesSettingsIntent()
                        if (intent != null) {
                            launchRequest("Settings intent failed") { context.startActivity(intent) }
                        } else {
                            onShowMessage("ACTION_PICK_IMAGES_SETTINGS requires API 33+")
                        }
                    }, style = LabActionStyle.TEXT),
                ),
            )
        }
    }
}
