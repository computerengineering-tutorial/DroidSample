package com.example.droidsample.ui.storagepro

import android.app.Activity
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.droidsample.storagepro.MediaCollection
import com.example.droidsample.storagepro.MediaItemEntry
import com.example.droidsample.storagepro.MediaMutationResult
import com.example.droidsample.storagepro.MediaStoreCrudEngine
import kotlinx.coroutines.launch

/**
 * Represents a pending MediaStore action waiting to resume after user consent.
 */
private sealed interface PendingConsentAction {
    data class RetryUpdate(
        val uri: Uri,
        val newDisplayName: String?,
        val newBytes: ByteArray?,
    ) : PendingConsentAction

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
    val isQuerying by engine.isQuerying.collectAsState()
    val lastError by engine.lastError.collectAsState()

    var selectedCollection by remember { mutableStateOf(MediaCollection.IMAGES) }
    var selectedUris by remember { mutableStateOf(setOf<Uri>()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MediaItemEntry?>(null) }
    var pendingConsent by remember { mutableStateOf<PendingConsentAction?>(null) }

    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val action = pendingConsent
        pendingConsent = null
        if (result.resultCode != Activity.RESULT_OK) {
            onShowMessage("User consent cancelled")
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            when (action) {
                is PendingConsentAction.RetryUpdate -> {
                    when (val retry = engine.updateOrRecoverMedia(action.uri, action.newDisplayName, action.newBytes)) {
                        is MediaMutationResult.Success -> {
                            onShowMessage("Updated after consent: ${retry.uri}")
                            engine.queryMedia(selectedCollection)
                        }
                        is MediaMutationResult.RecoverableSecurityRequired -> {
                            onShowMessage("Additional consent still required")
                        }
                        is MediaMutationResult.Failure -> {
                            onShowMessage("Update failed: ${retry.error}")
                        }
                    }
                }
                is PendingConsentAction.RetryDelete -> {
                    when (val retry = engine.deleteOrRecoverMedia(action.uri)) {
                        is MediaMutationResult.Success -> {
                            selectedUris = selectedUris - action.uri
                            onShowMessage("Deleted after consent")
                            engine.queryMedia(selectedCollection)
                        }
                        is MediaMutationResult.RecoverableSecurityRequired -> {
                            onShowMessage("Additional consent still required")
                        }
                        is MediaMutationResult.Failure -> {
                            onShowMessage("Delete failed: ${retry.error}")
                        }
                    }
                }
                is PendingConsentAction.BatchConsentCompleted -> {
                    selectedUris = emptySet()
                    onShowMessage("${action.label} consent granted")
                    engine.queryMedia(selectedCollection)
                }
                null -> {
                    engine.queryMedia(selectedCollection)
                }
            }
        }
    }

    LaunchedEffect(selectedCollection) {
        selectedUris = emptySet()
        engine.queryMedia(selectedCollection)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Collection Filter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaCollection.entries.forEach { collection ->
                val enabled = collection != MediaCollection.DOWNLOADS ||
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                FilterChip(
                    selected = selectedCollection == collection,
                    onClick = { selectedCollection = collection },
                    label = {
                        Text(
                            if (enabled) collection.name else "${collection.name} (API 29+)",
                        )
                    },
                )
            }
        }

        // Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { showCreateDialog = true },
                enabled = engine.collectionUri(selectedCollection) != null,
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create Pending")
            }

            FilledTonalButton(
                onClick = { scope.launch { engine.queryMedia(selectedCollection) } },
                enabled = !isQuerying,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Query")
            }

            if (isQuerying) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }

        // Collection URI & Batch Consent Controls (API 30+)
        val activeCollectionUri = engine.collectionUri(selectedCollection)
        Text(
            text = "Collection URI: ${activeCollectionUri ?: "Unavailable on API ${Build.VERSION.SDK_INT}"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        BatchConsentCard(
            selectedCount = selectedUris.size,
            totalCount = mediaItems.size,
            onSelectAll = {
                selectedUris = if (selectedUris.size == mediaItems.size) {
                    emptySet()
                } else {
                    mediaItems.map { it.contentUri }.toSet()
                }
            },
            onWriteRequest = {
                engine.createWriteRequest(selectedUris).fold(
                    onSuccess = { sender ->
                        pendingConsent = PendingConsentAction.BatchConsentCompleted("Write")
                        intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    },
                    onFailure = { onShowMessage(it.message ?: "createWriteRequest failed") },
                )
            },
            onTrashRequest = {
                val allTrashed = mediaItems
                    .filter { it.contentUri in selectedUris }
                    .all { it.isTrashed }
                val targetTrashed = !allTrashed
                engine.createTrashRequest(selectedUris, trashed = targetTrashed).fold(
                    onSuccess = { sender ->
                        val label = if (targetTrashed) "Trash" else "Untrash"
                        pendingConsent = PendingConsentAction.BatchConsentCompleted(label)
                        intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    },
                    onFailure = { onShowMessage(it.message ?: "createTrashRequest failed") },
                )
            },
            onDeleteRequest = {
                engine.createDeleteRequest(selectedUris).fold(
                    onSuccess = { sender ->
                        pendingConsent = PendingConsentAction.BatchConsentCompleted("Delete")
                        intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    },
                    onFailure = { onShowMessage(it.message ?: "createDeleteRequest failed") },
                )
            },
        )

        lastError?.let { error ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (mediaItems.isEmpty() && !isQuerying) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No items found in ${selectedCollection.name}. Tap \"Create Pending\" to insert a sample item or grant media permissions if prompted.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(mediaItems, key = { it.id }) { item ->
                    MediaItemCard(
                        item = item,
                        isSelected = item.contentUri in selectedUris,
                        formattedSize = Formatter.formatFileSize(context, item.sizeBytes),
                        onToggleSelect = { checked ->
                            selectedUris = if (checked) {
                                selectedUris + item.contentUri
                            } else {
                                selectedUris - item.contentUri
                            }
                        },
                        onEdit = { editingItem = item },
                        onDelete = {
                            scope.launch {
                                val resolvedUri = engine.collectionUri(selectedCollection)?.let {
                                    engine.buildItemUri(it, item.id)
                                } ?: item.contentUri
                                when (val res = engine.deleteOrRecoverMedia(resolvedUri)) {
                                    is MediaMutationResult.Success -> {
                                        selectedUris = selectedUris - item.contentUri
                                        onShowMessage("Deleted ${item.displayName}")
                                        engine.queryMedia(selectedCollection)
                                    }
                                    is MediaMutationResult.RecoverableSecurityRequired -> {
                                        pendingConsent = PendingConsentAction.RetryDelete(item.contentUri)
                                        intentSenderLauncher.launch(
                                            IntentSenderRequest.Builder(res.intentSender).build(),
                                        )
                                    }
                                    is MediaMutationResult.Failure -> {
                                        onShowMessage("Delete failed: ${res.error}")
                                    }
                                }
                            }
                        },
                    )
                }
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
                        onFailure = { err ->
                            onShowMessage("Create failed: ${err.message ?: err.javaClass.simpleName}")
                        },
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
                    when (val res = engine.updateOrRecoverMedia(item.contentUri, nameArg, bytesArg)) {
                        is MediaMutationResult.Success -> {
                            onShowMessage("Updated ${res.uri}")
                            engine.queryMedia(selectedCollection)
                        }
                        is MediaMutationResult.RecoverableSecurityRequired -> {
                            pendingConsent = PendingConsentAction.RetryUpdate(
                                uri = item.contentUri,
                                newDisplayName = nameArg,
                                newBytes = bytesArg,
                            )
                            intentSenderLauncher.launch(
                                IntentSenderRequest.Builder(res.intentSender).build(),
                            )
                        }
                        is MediaMutationResult.Failure -> {
                            onShowMessage("Update failed: ${res.error}")
                        }
                    }
                }
            },
        )
    }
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
    onDeleteRequest: () -> Unit,
) {
    val api30Supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Batch Requests (API 30+): $selectedCount selected",
                    style = MaterialTheme.typography.labelLarge,
                )
                if (totalCount > 0) {
                    TextButton(onClick = onSelectAll) {
                        Text(if (selectedCount == totalCount) "Clear" else "Select All")
                    }
                }
            }
            if (!api30Supported) {
                Text(
                    text = "createWriteRequest / createTrashRequest / createDeleteRequest require Android 11 (API 30+).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onWriteRequest,
                    enabled = api30Supported && selectedCount > 0,
                ) {
                    Text("Write Req")
                }
                OutlinedButton(
                    onClick = onTrashRequest,
                    enabled = api30Supported && selectedCount > 0,
                ) {
                    Text("Trash Req")
                }
                OutlinedButton(
                    onClick = onDeleteRequest,
                    enabled = api30Supported && selectedCount > 0,
                ) {
                    Text("Delete Req")
                }
            }
        }
    }
}

/**
 * Card displaying a [MediaItemEntry] with selection toggle, edit, and delete actions.
 */
@Composable
private fun MediaItemCard(
    item: MediaItemEntry,
    isSelected: Boolean,
    formattedSize: String,
    onToggleSelect: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = onToggleSelect,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.displayName.ifBlank { "(unnamed #${item.id})" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.mimeType.ifBlank { "unknown" }} • $formattedSize",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                item.relativePath?.let { rel ->
                    Text(
                        text = "Path: $rel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.isPending || item.isTrashed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (item.isPending) {
                            AssistChip(onClick = {}, label = { Text("PENDING") })
                        }
                        if (item.isTrashed) {
                            AssistChip(onClick = {}, label = { Text("TRASHED") })
                        }
                    }
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Rename or update")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete")
            }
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
    val defaultName = when (collection) {
        MediaCollection.IMAGES -> "droidsample_${System.currentTimeMillis()}.png"
        MediaCollection.VIDEO -> "droidsample_${System.currentTimeMillis()}.mp4"
        MediaCollection.AUDIO -> "droidsample_${System.currentTimeMillis()}.mp3"
        MediaCollection.DOWNLOADS -> "droidsample_${System.currentTimeMillis()}.txt"
    }
    val defaultMime = when (collection) {
        MediaCollection.IMAGES -> "image/png"
        MediaCollection.VIDEO -> "video/mp4"
        MediaCollection.AUDIO -> "audio/mpeg"
        MediaCollection.DOWNLOADS -> "text/plain"
    }
    val defaultPath = when (collection) {
        MediaCollection.IMAGES -> "Pictures/DroidSample"
        MediaCollection.VIDEO -> "Movies/DroidSample"
        MediaCollection.AUDIO -> "Music/DroidSample"
        MediaCollection.DOWNLOADS -> "Download/DroidSample"
    }

    var displayName by remember { mutableStateOf(defaultName) }
    var mimeType by remember { mutableStateOf(defaultMime) }
    var content by remember { mutableStateOf("DroidSample pending MediaStore write test.") }
    var relativePath by remember { mutableStateOf(defaultPath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Pending ${collection.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = mimeType,
                    onValueChange = { mimeType = it },
                    label = { Text("MIME Type") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = relativePath,
                    onValueChange = { relativePath = it },
                    label = { Text("Relative Path (API 29+)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Payload Bytes (UTF-8)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(displayName, mimeType, content, relativePath) },
                enabled = displayName.isNotBlank() && mimeType.isNotBlank(),
            ) {
                Text("Insert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

/**
 * Dialog for updating the display name and content of an existing [MediaItemEntry].
 */
@Composable
private fun EditMediaItemDialog(
    item: MediaItemEntry,
    onDismiss: () -> Unit,
    onConfirm: (newName: String, newContent: String) -> Unit,
) {
    var newName by remember { mutableStateOf(item.displayName) }
    var newContent by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Media Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newContent,
                    onValueChange = { newContent = it },
                    label = { Text("Overwrite Content (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(newName, newContent) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
