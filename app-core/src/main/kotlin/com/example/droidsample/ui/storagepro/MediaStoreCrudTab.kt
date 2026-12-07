package com.example.droidsample.ui.storagepro

import android.app.Activity
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.droidsample.storagepro.ContentResolverMediaReport
import com.example.droidsample.storagepro.MediaCollection
import com.example.droidsample.storagepro.MediaItemEntry
import com.example.droidsample.storagepro.MediaMutationResult
import com.example.droidsample.storagepro.MediaStoreCapabilities
import com.example.droidsample.storagepro.MediaStoreCrudEngine
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

/**
 * Represents a pending MediaStore action waiting to resume after user consent.
 */
private sealed interface PendingConsentAction {
    data class RetryUpdate(val uri: Uri, val newDisplayName: String?, val newBytes: ByteArray?) : PendingConsentAction
    data class RetryDelete(val uri: Uri) : PendingConsentAction
    data class BatchConsentCompleted(val label: String) : PendingConsentAction
}

/**
 * Interactive MediaStore CRUD tab supporting collection filtering, pending-item creation,
 * single-item update/delete with [android.app.RecoverableSecurityException] consent recovery,
 * and API 30+ batch write/trash/delete consent requests.
 */
@Composable
fun MediaStoreCrudTab(
    engine: MediaStoreCrudEngine,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val mediaItems by engine.mediaItems.collectAsState()
    val capabilities by engine.capabilities.collectAsState()
    val isQuerying by engine.isQuerying.collectAsState()
    val lastError by engine.lastError.collectAsState()

    var selectedCollection by remember { mutableStateOf(MediaCollection.IMAGES) }
    var selectedUris by remember { mutableStateOf(setOf<Uri>()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MediaItemEntry?>(null) }
    var pendingConsent by remember { mutableStateOf<PendingConsentAction?>(null) }
    var uriInteropSummary by remember { mutableStateOf<String?>(null) }
    var resolverReport by remember { mutableStateOf<ContentResolverMediaReport?>(null) }
    var cloudAuthority by remember { mutableStateOf("com.example.droidsample.cloudmedia") }
    var cloudCollectionId by remember { mutableStateOf("collection_v1") }

    val applyResult: suspend (MediaMutationResult, String, (Uri) -> String, () -> Unit) -> MediaMutationResult.RecoverableSecurityRequired? =
        { res, actionName, successMsg, onSuccessExtra ->
            when (res) {
                is MediaMutationResult.Success -> {
                    onSuccessExtra()
                    onShowMessage(successMsg(res.uri))
                    engine.queryMedia(selectedCollection)
                    null
                }
                is MediaMutationResult.RecoverableSecurityRequired -> {
                    res.message?.takeIf { it.isNotBlank() }?.let { onShowMessage(it) }
                    res
                }
                is MediaMutationResult.Failure -> {
                    val cause = res.throwable?.let { " (${it.javaClass.simpleName})" }.orEmpty()
                    onShowMessage("$actionName failed: ${res.error}$cause")
                    null
                }
            }
        }

    val intentSenderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val action = pendingConsent
        pendingConsent = null
        if (result.resultCode != Activity.RESULT_OK) {
            onShowMessage("User consent cancelled")
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            when (action) {
                is PendingConsentAction.RetryUpdate -> applyResult(
                    engine.updateOrRecoverMedia(action.uri, action.newDisplayName, action.newBytes),
                    "Update",
                    { "Updated after consent: $it" },
                    {},
                )?.let { onShowMessage("Additional consent still required") }
                is PendingConsentAction.RetryDelete -> applyResult(
                    engine.deleteOrRecoverMedia(action.uri),
                    "Delete",
                    { "Deleted after consent" },
                    { selectedUris = selectedUris - action.uri },
                )?.let { onShowMessage("Additional consent still required") }
                is PendingConsentAction.BatchConsentCompleted -> {
                    selectedUris = emptySet()
                    onShowMessage("${action.label} consent granted")
                    engine.queryMedia(selectedCollection)
                }
                null -> engine.queryMedia(selectedCollection)
            }
        }
    }

    fun launchConsent(action: PendingConsentAction, sender: IntentSender) {
        pendingConsent = action
        intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    suspend fun handleMutation(
        res: MediaMutationResult,
        actionName: String,
        successMsg: (Uri) -> String,
        retryAction: PendingConsentAction,
        onSuccessExtra: () -> Unit = {},
    ) {
        applyResult(res, actionName, successMsg, onSuccessExtra)?.let { launchConsent(retryAction, it.intentSender) }
    }

    LaunchedEffect(Unit) {
        engine.refreshCapabilities()
    }

    LaunchedEffect(selectedCollection) {
        selectedUris = emptySet()
        engine.queryMedia(selectedCollection)
    }

    fun launchBatch(label: String, res: Result<IntentSender>, errMsg: String) {
        res.fold(
            onSuccess = { launchConsent(PendingConsentAction.BatchConsentCompleted(label), it) },
            onFailure = { onShowMessage(it.message ?: errMsg) },
        )
    }

    LabTabPage(modifier = modifier) {
        item {
            LabChipSelector(
                options = MediaCollection.entries,
                selected = selectedCollection,
                onSelect = { selectedCollection = it },
                labelProvider = { col ->
                    val supported = col != MediaCollection.DOWNLOADS || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    if (supported) col.name else "${col.name} (API 29+)"
                },
                scrollable = true,
            )
        }

        item {
            val activeCollectionUri = engine.collectionUri(selectedCollection)
            LabSectionCard(
                title = "MediaStore CRUD (${selectedCollection.name})",
                subtitle = "Collection URI: ${activeCollectionUri ?: "Unavailable on API ${Build.VERSION.SDK_INT}"}",
                headerAction = { if (isQuerying) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Create Pending", { showCreateDialog = true }, Icons.Default.Add, enabled = activeCollectionUri != null),
                        LabAction("Query", { scope.launch { engine.queryMedia(selectedCollection) }; Unit }, Icons.Default.Refresh, LabActionStyle.TONAL, !isQuerying),
                    ),
                )
            }
        }

        item {
            BatchConsentCard(
                selectedCount = selectedUris.size,
                totalCount = mediaItems.size,
                onSelectAll = {
                    selectedUris = if (selectedUris.size == mediaItems.size) emptySet() else mediaItems.map { it.contentUri }.toSet()
                },
                onWriteRequest = { launchBatch("Write", engine.createWriteRequest(selectedUris), "createWriteRequest failed") },
                onTrashRequest = {
                    val targetTrashed = !mediaItems.filter { it.contentUri in selectedUris }.all { it.isTrashed }
                    launchBatch(if (targetTrashed) "Trash" else "Untrash", engine.createTrashRequest(selectedUris, trashed = targetTrashed), "createTrashRequest failed")
                },
                onFavoriteRequest = {
                    launchBatch("Favorite", engine.createFavoriteRequest(selectedUris, favorite = true), "createFavoriteRequest failed")
                },
                onDeleteRequest = { launchBatch("Delete", engine.createDeleteRequest(selectedUris), "createDeleteRequest failed") },
            )
        }

        capabilities?.let { caps ->
            item { MediaStoreCapabilitiesCard(caps = caps) }
        }

        item {
            LabSectionCard(
                title = "Resolver, FD & Cloud Sync",
                subtitle = "ContentResolver & MediaStore FD/Favorite APIs",
                icon = Icons.Default.Info,
            ) {
                val probeTarget = selectedUris.firstOrNull()
                    ?: mediaItems.firstOrNull()?.contentUri
                    ?: engine.collectionUri(selectedCollection)
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Probe Resolver & FD",
                            icon = Icons.Default.Info,
                            enabled = probeTarget != null,
                            onClick = {
                                if (probeTarget != null) {
                                    scope.launch {
                                        resolverReport = engine.probeContentResolverAndMediaStoreFds(probeTarget)
                                        onShowMessage("Probed $probeTarget")
                                    }
                                }
                            },
                        ),
                        LabAction(
                            label = "Mark Favorite (36+)",
                            style = LabActionStyle.TONAL,
                            enabled = selectedUris.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    engine.markFavoriteStatus(selectedUris, favorite = true).fold(
                                        onSuccess = { onShowMessage(it) },
                                        onFailure = { onShowMessage("markIsFavoriteStatus: ${it.message}") },
                                    )
                                }
                            },
                        ),
                        LabAction(
                            label = "Unfavorite (36+)",
                            style = LabActionStyle.OUTLINED,
                            enabled = selectedUris.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    engine.markFavoriteStatus(selectedUris, favorite = false).fold(
                                        onSuccess = { onShowMessage(it) },
                                        onFailure = { onShowMessage("markIsFavoriteStatus: ${it.message}") },
                                    )
                                }
                            },
                        ),
                    ),
                )
                resolverReport?.let { report ->
                    ContentResolverMediaReportSection(report = report)
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "Cloud Media Provider Sync (API 33+)",
                subtitle = "MediaStore.notifyCloudMediaChangedEvent",
                initialExpanded = false,
            ) {
                LabTextField(
                    value = cloudAuthority,
                    onValueChange = { cloudAuthority = it },
                    label = "Cloud Provider Authority",
                    monospace = true,
                )
                LabTextField(
                    value = cloudCollectionId,
                    onValueChange = { cloudCollectionId = it },
                    label = "Media Collection ID",
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Notify Cloud Media Changed",
                            enabled = cloudAuthority.isNotBlank() && cloudCollectionId.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    engine.notifyCloudMediaChanged(cloudAuthority, cloudCollectionId).fold(
                                        onSuccess = { onShowMessage(it) },
                                        onFailure = { onShowMessage("Cloud notify: ${it.message}") },
                                    )
                                }
                            },
                        ),
                    ),
                )
            }
        }

        uriInteropSummary?.let { summary ->
            item { LabBanner(message = summary, title = "URI Interop", tone = LabTone.INFO) }
        }

        lastError?.let { error -> item { LabBanner(message = error, tone = LabTone.ERROR) } }

        if (mediaItems.isEmpty() && !isQuerying) {
            item {
                LabEmptyState(
                    icon = Icons.Default.PhotoLibrary,
                    title = "No items in ${selectedCollection.name}",
                    subtitle = "Tap \"Create Pending\" to insert a sample item or grant media permissions if prompted.",
                )
            }
        } else {
            items(mediaItems, key = { it.id }) { item ->
                MediaItemCard(
                    item = item,
                    isSelected = item.contentUri in selectedUris,
                    formattedSize = Formatter.formatFileSize(context, item.sizeBytes),
                    onToggleSelect = { checked -> selectedUris = if (checked) selectedUris + item.contentUri else selectedUris - item.contentUri },
                    onInspect = {
                        scope.launch {
                            uriInteropSummary = engine.inspectUriInterop(item.contentUri)
                            resolverReport = engine.probeContentResolverAndMediaStoreFds(item.contentUri)
                        }
                    },
                    onEdit = { editingItem = item },
                    onDelete = {
                        scope.launch {
                            val resolvedUri = engine.collectionUri(selectedCollection)?.let { engine.buildItemUri(it, item.id) } ?: item.contentUri
                            handleMutation(
                                engine.deleteOrRecoverMedia(resolvedUri),
                                "Delete",
                                { "Deleted ${item.displayName}" },
                                PendingConsentAction.RetryDelete(item.contentUri),
                            ) { selectedUris = selectedUris - item.contentUri }
                        }
                    },
                )
            }
        }
    }

    if (showCreateDialog) {
        CreatePendingMediaDialog(
            collection = selectedCollection,
            onDismiss = { showCreateDialog = false },
            onCreate = { displayName, mimeType, contentText, relativePath ->
                showCreateDialog = false
                scope.launch {
                    engine.createPendingMediaItem(
                        collection = selectedCollection,
                        displayName = displayName,
                        mimeType = mimeType,
                        bytes = contentText.toByteArray(),
                        relativePath = relativePath.takeIf { it.isNotBlank() },
                    ).fold(
                        onSuccess = { uri ->
                            onShowMessage("Created pending item: $uri")
                            engine.queryMedia(selectedCollection)
                        },
                        onFailure = { err -> onShowMessage("Create failed: ${err.message ?: err.javaClass.simpleName}") },
                    )
                }
            },
        )
    }

    editingItem?.let { item ->
        EditMediaItemDialog(
            item = item,
            onDismiss = { editingItem = null },
            onConfirm = { newName, newContent ->
                editingItem = null
                val nameArg = newName.takeIf { it.isNotBlank() && it != item.displayName }
                val bytesArg = newContent.takeIf { it.isNotEmpty() }?.toByteArray()
                scope.launch {
                    handleMutation(
                        engine.updateOrRecoverMedia(item.contentUri, nameArg, bytesArg),
                        "Update",
                        { "Updated $it" },
                        PendingConsentAction.RetryUpdate(item.contentUri, nameArg, bytesArg),
                    )
                }
            },
        )
    }
}

/**
 * Renders all properties of [ContentResolverMediaReport] inside the Resolver & FD section.
 */
@Composable
private fun ContentResolverMediaReportSection(report: ContentResolverMediaReport) {
    LabBooleanRow(
        label = "Refresh Supported (API 26+)",
        enabled = report.refreshSupported == true,
        trueLabel = "True",
        falseLabel = if (report.refreshSupported == null) "N/A" else "False",
    )
    LabBooleanRow(
        label = "Unstable Provider Client",
        enabled = report.unstableClientAcquired,
        trueLabel = "Acquired",
        falseLabel = "Unavailable",
    )
    LabKeyValueList(
        "Source URI" to report.sourceUri.toString(),
        "Canonical URI" to (report.canonicalUri?.toString() ?: "null"),
        "Uncanonicalized URI" to (report.uncanonicalizedUri?.toString() ?: "null"),
        "openFileDescriptor Size" to (report.openFdSizeBytes?.let { "$it B" } ?: "N/A"),
        "Original Format FD (31+)" to (report.originalFormatFdBytes?.let { "$it B" } ?: "N/A"),
        "Typed Asset FD Length" to (report.typedAssetLength?.let { "$it B" } ?: "N/A"),
        "Note" to report.diagnosticNote,
        monospace = true,
        copyable = true,
    )
}

/**
 * Card displaying multi-selection counts and API 30+ batch write, trash, and delete actions.
 */
@Composable
private fun BatchConsentCard(
    selectedCount: Int,
    totalCount: Int,
    onSelectAll: () -> Unit,
    onWriteRequest: () -> Unit,
    onTrashRequest: () -> Unit,
    onFavoriteRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val api30Supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val batchEnabled = api30Supported && selectedCount > 0
    LabSectionCard(
        title = "Batch Requests (API 30+)",
        badge = { LabStatusBadge("$selectedCount selected", if (selectedCount > 0) LabTone.PRIMARY else LabTone.NEUTRAL) },
        headerAction = { if (totalCount > 0) TextButton(onClick = onSelectAll) { Text(if (selectedCount == totalCount) "Clear" else "Select All") } },
    ) {
        if (!api30Supported) {
            LabBanner(message = "createWriteRequest / createTrashRequest / createFavoriteRequest / createDeleteRequest require Android 11 (API 30+).", tone = LabTone.WARNING)
        }
        LabActionRow(
            listOf(
                LabAction("Write Req", onWriteRequest, style = LabActionStyle.OUTLINED, enabled = batchEnabled),
                LabAction("Trash Req", onTrashRequest, style = LabActionStyle.OUTLINED, enabled = batchEnabled),
                LabAction("Favorite Req", onFavoriteRequest, style = LabActionStyle.OUTLINED, enabled = batchEnabled),
                LabAction("Delete Req", onDeleteRequest, style = LabActionStyle.DESTRUCTIVE, enabled = batchEnabled),
            ),
        )
    }
}

/**
 * Collapsible card displaying [MediaStoreCapabilities] platform metadata.
 */
@Composable
private fun MediaStoreCapabilitiesCard(caps: MediaStoreCapabilities) {
    LabCollapsibleSection(
        title = "MediaStore Capabilities",
        subtitle = "Version: ${caps.version}",
        initialExpanded = false,
    ) {
        LabBooleanRow(
            label = "canManageMedia (API 31+)",
            enabled = caps.canManageMedia ?: false,
            trueLabel = "Granted",
            falseLabel = "No",
        )
        LabKeyValueList(
            "Version" to caps.version,
            "Primary Vol Version" to (caps.collectionVersion ?: "N/A"),
            "Generation (API 30+)" to (caps.generation?.toString() ?: "N/A"),
            "External Vols (API 29+)" to if (caps.externalVolumes.isEmpty()) "None" else caps.externalVolumes.joinToString(", "),
            "Recent Vols (API 30+)" to if (caps.recentExternalVolumes.isEmpty()) "None" else caps.recentExternalVolumes.joinToString(", "),
            "PickImagesMax (API 33+)" to (caps.pickImagesMaxLimit?.toString() ?: "N/A"),
            monospace = true,
        )
    }
}

/**
 * Card displaying a [MediaItemEntry] with selection toggle, inspect, edit, and delete actions.
 */
@Composable
private fun MediaItemCard(
    item: MediaItemEntry,
    isSelected: Boolean,
    formattedSize: String,
    onToggleSelect: (Boolean) -> Unit,
    onInspect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val modifiedText = LabFormatters.formatTimestamp(item.dateModifiedSec * 1000L, withDate = true)
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isSelected, onCheckedChange = onToggleSelect)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.displayName.ifBlank { "(unnamed #${item.id})" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${item.mimeType.ifBlank { "unknown" }} • $formattedSize • $modifiedText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                item.relativePath?.let { Text("Path: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (item.isPending || item.isTrashed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (item.isPending) LabStatusBadge("PENDING", LabTone.WARNING)
                        if (item.isTrashed) LabStatusBadge("TRASHED", LabTone.ERROR)
                    }
                }
            }
            IconButton(onClick = onInspect) { Icon(Icons.Default.Info, contentDescription = "Inspect URI interop") }
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Rename or update") }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        }
    }
}

/**
 * Dialog for creating a new pending MediaStore entry in the selected [MediaCollection].
 */
@Composable
private fun CreatePendingMediaDialog(
    collection: MediaCollection,
    onDismiss: () -> Unit,
    onCreate: (displayName: String, mimeType: String, content: String, relativePath: String) -> Unit,
) {
    val (ext, defaultMime, defaultPath) = when (collection) {
        MediaCollection.IMAGES -> Triple("png", "image/png", "Pictures/DroidSample")
        MediaCollection.VIDEO -> Triple("mp4", "video/mp4", "Movies/DroidSample")
        MediaCollection.AUDIO -> Triple("mp3", "audio/mpeg", "Music/DroidSample")
        MediaCollection.DOWNLOADS -> Triple("txt", "text/plain", "Download/DroidSample")
    }
    var displayName by remember { mutableStateOf("droidsample_${System.currentTimeMillis()}.$ext") }
    var mimeType by remember { mutableStateOf(defaultMime) }
    var content by remember { mutableStateOf("DroidSample pending MediaStore write test.") }
    var relativePath by remember { mutableStateOf(defaultPath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Pending ${collection.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabTextField(value = displayName, onValueChange = { displayName = it }, label = "Display Name")
                LabTextField(value = mimeType, onValueChange = { mimeType = it }, label = "MIME Type")
                LabTextField(value = relativePath, onValueChange = { relativePath = it }, label = "Relative Path (API 29+)")
                LabTextField(value = content, onValueChange = { content = it }, label = "Payload Bytes (UTF-8)", singleLine = false)
            }
        },
        confirmButton = { Button(onClick = { onCreate(displayName, mimeType, content, relativePath) }, enabled = displayName.isNotBlank() && mimeType.isNotBlank()) { Text("Insert") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Dialog for updating the display name and content of an existing [MediaItemEntry].
 */
@Composable
private fun EditMediaItemDialog(item: MediaItemEntry, onDismiss: () -> Unit, onConfirm: (newName: String, newContent: String) -> Unit) {
    var newName by remember { mutableStateOf(item.displayName) }
    var newContent by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Media Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabTextField(value = newName, onValueChange = { newName = it }, label = "New Display Name")
                LabTextField(value = newContent, onValueChange = { newContent = it }, label = "Overwrite Content (optional)", singleLine = false)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(newName, newContent) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
