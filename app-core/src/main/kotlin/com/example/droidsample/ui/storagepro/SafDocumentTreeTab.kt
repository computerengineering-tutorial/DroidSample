package com.example.droidsample.ui.storagepro

import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.droidsample.storagepro.PersistedTreePermission
import com.example.droidsample.storagepro.SafDocumentNode
import com.example.droidsample.storagepro.SafDocumentTreeEngine
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * Interactive Storage Access Framework (SAF) tab supporting [ActivityResultContracts.OpenDocumentTree],
 * persistable URI permission management, nested directory traversal, and document
 * create / rename / delete / copy / move operations.
 */
@Composable
fun SafDocumentTreeTab(
    engine: SafDocumentTreeEngine,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val children by engine.children.collectAsState()
    val persistedPermissions by engine.persistedPermissions.collectAsState()
    val lastError by engine.lastError.collectAsState()

    var activeTreeUri by remember { mutableStateOf<Uri?>(null) }
    // Stack of (documentId, displayName)
    var folderStack by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var renamingNode by remember { mutableStateOf<SafDocumentNode?>(null) }
    var copyMoveNode by remember { mutableStateOf<Pair<SafDocumentNode, Boolean>?>(null) } // node, isMove

    fun openTree(treeUri: Uri) {
        activeTreeUri = treeUri
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        folderStack = listOf(rootId to "Root")
        scope.launch {
            engine.listChildren(treeUri, rootId)
        }
    }

    val openTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) {
            onShowMessage("Document tree selection cancelled")
            return@rememberLauncherForActivityResult
        }
        engine.takePersistableUriPermission(uri, read = true, write = true).fold(
            onSuccess = {
                onShowMessage("Persisted URI permission for $uri")
                openTree(uri)
            },
            onFailure = { err ->
                onShowMessage("Permission warning: ${err.message}")
                openTree(uri)
            },
        )
    }

    val currentParentDocId = folderStack.lastOrNull()?.first

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Launcher & Refresh Controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = { openTreeLauncher.launch(null) }) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Tree")
                }
                FilledTonalButton(
                    onClick = {
                        engine.getPersistedUriPermissions()
                        onShowMessage("Refreshed persisted URI permissions")
                    },
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Permissions")
                }
            }
        }

        lastError?.let { error ->
            item {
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
        }

        // Persisted URI Permissions Section
        item {
            Text(
                text = "Persisted URI Permissions (${persistedPermissions.size})",
                style = MaterialTheme.typography.titleMedium,
            )
        }

        if (persistedPermissions.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No persisted SAF tree permissions yet. Tap \"Open Tree\" to grant access to a directory.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(persistedPermissions, key = { it.uri.toString() }) { perm ->
                PersistedPermissionCard(
                    permission = perm,
                    isActive = activeTreeUri == perm.uri,
                    onBrowse = { openTree(perm.uri) },
                    onRelease = {
                        engine.releasePersistableUriPermission(
                            treeUri = perm.uri,
                            read = perm.isReadPermission,
                            write = perm.isWritePermission,
                        ).fold(
                            onSuccess = {
                                if (activeTreeUri == perm.uri) {
                                    activeTreeUri = null
                                    folderStack = emptyList()
                                }
                                onShowMessage("Released permission for ${perm.uri}")
                            },
                            onFailure = { onShowMessage(it.message ?: "Release failed") },
                        )
                    },
                )
            }
        }

        // Active Tree Browser Section
        activeTreeUri?.let { treeUri ->
            item {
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
                        Text(
                            text = "Tree Browser",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Path: ${folderStack.joinToString(" / ") { it.second }}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (folderStack.size > 1) {
                                OutlinedButton(
                                    onClick = {
                                        val nextStack = folderStack.dropLast(1)
                                        folderStack = nextStack
                                        val parentId = nextStack.last().first
                                        scope.launch { engine.listChildren(treeUri, parentId) }
                                    },
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Up")
                                }
                            }
                            Button(onClick = { showCreateDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Create")
                            }
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        engine.listChildren(treeUri, currentParentDocId)
                                    }
                                },
                            ) {
                                Text("Refresh")
                            }
                        }
                    }
                }
            }

            if (children.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "This folder is empty.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                val subDirectories = children.filter { it.isDirectory }
                items(children, key = { it.uri.toString() }) { node ->
                    SafDocumentNodeCard(
                        node = node,
                        formattedSize = Formatter.formatFileSize(context, node.sizeBytes),
                        hasCopyMoveTargets = subDirectories.any { it.uri != node.uri } || folderStack.size > 1,
                        onOpenDir = {
                            if (node.isDirectory) {
                                val docId = DocumentsContract.getDocumentId(node.uri)
                                folderStack = folderStack + (docId to node.name)
                                scope.launch { engine.listChildren(treeUri, docId) }
                            }
                        },
                        onRename = { renamingNode = node },
                        onCopy = { copyMoveNode = node to false },
                        onMove = { copyMoveNode = node to true },
                        onDelete = {
                            scope.launch {
                                engine.deleteDocument(node.uri).fold(
                                    onSuccess = { deleted ->
                                        onShowMessage(
                                            if (deleted) "Deleted ${node.name}" else "Could not delete ${node.name}",
                                        )
                                        engine.listChildren(treeUri, currentParentDocId)
                                    },
                                    onFailure = { onShowMessage(it.message ?: "Delete failed") },
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (showCreateDialog && activeTreeUri != null && currentParentDocId != null) {
        CreateSafDocumentDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { displayName, mimeType ->
                showCreateDialog = false
                val treeUri = activeTreeUri ?: return@CreateSafDocumentDialog
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentParentDocId)
                scope.launch {
                    engine.createDocument(parentUri, mimeType, displayName).fold(
                        onSuccess = { createdUri ->
                            onShowMessage("Created: $createdUri")
                            engine.listChildren(treeUri, currentParentDocId)
                        },
                        onFailure = { onShowMessage(it.message ?: "Create failed") },
                    )
                }
            },
        )
    }

    renamingNode?.let { node ->
        RenameSafDocumentDialog(
            currentName = node.name,
            onDismiss = { renamingNode = null },
            onConfirm = { newName ->
                renamingNode = null
                val treeUri = activeTreeUri ?: return@RenameSafDocumentDialog
                scope.launch {
                    engine.renameDocument(node.uri, newName).fold(
                        onSuccess = {
                            onShowMessage("Renamed to $newName")
                            engine.listChildren(treeUri, currentParentDocId)
                        },
                        onFailure = { onShowMessage(it.message ?: "Rename failed") },
                    )
                }
            },
        )
    }

    copyMoveNode?.let { (node, isMove) ->
        val treeUri = activeTreeUri
        val parentDocId = currentParentDocId
        if (treeUri != null && parentDocId != null) {
            val targetOptions = buildList {
                if (folderStack.size > 1) {
                    val upDocId = folderStack[folderStack.lastIndex - 1].first
                    val upName = folderStack[folderStack.lastIndex - 1].second
                    add(
                        "Parent: $upName" to DocumentsContract.buildDocumentUriUsingTree(treeUri, upDocId),
                    )
                }
                children.filter { it.isDirectory && it.uri != node.uri }.forEach { dir ->
                    add("Folder: ${dir.name}" to dir.uri)
                }
            }

            CopyMoveSafDialog(
                node = node,
                isMove = isMove,
                targets = targetOptions,
                onDismiss = { copyMoveNode = null },
                onConfirm = { targetParentUri ->
                    copyMoveNode = null
                    val sourceParentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                    scope.launch {
                        val result = if (isMove) {
                            engine.moveDocument(node.uri, sourceParentUri, targetParentUri)
                        } else {
                            engine.copyDocument(node.uri, targetParentUri)
                        }
                        result.fold(
                            onSuccess = {
                                onShowMessage(if (isMove) "Moved ${node.name}" else "Copied ${node.name}")
                                engine.listChildren(treeUri, parentDocId)
                            },
                            onFailure = { onShowMessage(it.message ?: "Operation failed") },
                        )
                    }
                },
            )
        }
    }
}

/**
 * Card displaying a [PersistedTreePermission] with browse and release actions.
 */
@Composable
private fun PersistedPermissionCard(
    permission: PersistedTreePermission,
    isActive: Boolean,
    onBrowse: () -> Unit,
    onRelease: () -> Unit,
) {
    val formattedDate = remember(permission.persistedTimeMs) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(permission.persistedTimeMs))
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (isActive) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = permission.uri.toString(),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (permission.isReadPermission) {
                    AssistChip(onClick = {}, label = { Text("READ") })
                }
                if (permission.isWritePermission) {
                    AssistChip(onClick = {}, label = { Text("WRITE") })
                }
            }
            Text(
                text = "Persisted: $formattedDate",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onBrowse) {
                    Text(if (isActive) "Browsing" else "Browse")
                }
                OutlinedButton(onClick = onRelease) {
                    Text("Release")
                }
            }
        }
    }
}

/**
 * Card displaying a [SafDocumentNode] with directory navigation and rename, copy, move, and delete actions.
 */
@Composable
private fun SafDocumentNodeCard(
    node: SafDocumentNode,
    formattedSize: String,
    hasCopyMoveTargets: Boolean,
    onOpenDir: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (node.isDirectory) Modifier.clickable(onClick = onOpenDir) else Modifier),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (node.isDirectory) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                    contentDescription = null,
                    tint = if (node.isDirectory) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (node.isDirectory) "Directory" else "${node.mimeType} • $formattedSize",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRename) {
                    Icon(Icons.Default.Edit, contentDescription = "Rename")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                }
            }
            if (hasCopyMoveTargets) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onCopy) { Text("Copy To...") }
                    TextButton(onClick = onMove) { Text("Move To...") }
                }
            }
        }
    }
}

/**
 * Dialog for creating a new SAF file or folder with a chosen display name and MIME type.
 */
@Composable
private fun CreateSafDocumentDialog(
    onDismiss: () -> Unit,
    onCreate: (displayName: String, mimeType: String) -> Unit,
) {
    var displayName by remember { mutableStateOf("droidsample_doc.txt") }
    var isFolder by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create SAF Document") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !isFolder, onClick = {
                        isFolder = false
                        if (displayName == "NewFolder") displayName = "droidsample_doc.txt"
                    })
                    Text("Text File")
                    Spacer(Modifier.width(12.dp))
                    RadioButton(selected = isFolder, onClick = {
                        isFolder = true
                        if (displayName == "droidsample_doc.txt") displayName = "NewFolder"
                    })
                    Text("Folder")
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mime = if (isFolder) DocumentsContract.Document.MIME_TYPE_DIR else "text/plain"
                    onCreate(displayName, mime)
                },
                enabled = displayName.isNotBlank(),
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Dialog for renaming a SAF document starting from [currentName].
 */
@Composable
private fun RenameSafDocumentDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var newName by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Document") },
        text = {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("New Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(newName) },
                enabled = newName.isNotBlank() && newName != currentName,
            ) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Dialog for selecting a target directory URI to copy or move [node].
 */
@Composable
private fun CopyMoveSafDialog(
    node: SafDocumentNode,
    isMove: Boolean,
    targets: List<Pair<String, Uri>>,
    onDismiss: () -> Unit,
    onConfirm: (Uri) -> Unit,
) {
    var selectedTarget by remember(targets) { mutableStateOf(targets.firstOrNull()?.second) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isMove) "Move ${node.name}" else "Copy ${node.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (targets.isEmpty()) {
                    Text("No target directories available in current view.")
                } else {
                    targets.forEach { (label, uri) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTarget = uri },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selectedTarget == uri,
                                onClick = { selectedTarget = uri },
                            )
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedTarget?.let(onConfirm) },
                enabled = selectedTarget != null,
            ) {
                Text(if (isMove) "Move" else "Copy")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
