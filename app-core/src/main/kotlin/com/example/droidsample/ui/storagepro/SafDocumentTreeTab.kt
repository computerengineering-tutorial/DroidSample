package com.example.droidsample.ui.storagepro

import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.droidsample.storagepro.SafDocumentDetails
import com.example.droidsample.storagepro.SafDocumentNode
import com.example.droidsample.storagepro.SafDocumentTreeEngine
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch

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
    val selectedDetails by engine.selectedDetails.collectAsState()
    val lastError by engine.lastError.collectAsState()

    var activeTreeUri by remember { mutableStateOf<Uri?>(null) }
    var folderStack by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renamingNode by remember { mutableStateOf<SafDocumentNode?>(null) }
    var copyMoveNode by remember { mutableStateOf<Pair<SafDocumentNode, Boolean>?>(null) }

    val currentParentDocId = folderStack.lastOrNull()?.first

    fun openTree(treeUri: Uri) {
        activeTreeUri = treeUri
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        folderStack = listOf(rootId to "Root")
        scope.launch { engine.listChildren(treeUri, rootId) }
    }

    fun <T> runTreeOp(treeUri: Uri, errFallback: String, op: suspend () -> Result<T>, onOk: (T) -> String) {
        scope.launch {
            op().fold(
                onSuccess = {
                    onShowMessage(onOk(it))
                    engine.listChildren(treeUri, currentParentDocId)
                },
                onFailure = { onShowMessage(it.message ?: errFallback) },
            )
        }
    }

    val webLinkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        onShowMessage("Web link intent closed")
    }

    val openTreeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) {
            onShowMessage("Document tree selection cancelled")
            return@rememberLauncherForActivityResult
        }
        engine.takePersistableUriPermission(uri, read = true, write = true).fold(
            onSuccess = { onShowMessage("Persisted URI permission for $uri"); openTree(uri) },
            onFailure = { onShowMessage("Permission warning: ${it.message}"); openTree(uri) },
        )
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(title = "SAF Document Tree", icon = Icons.Default.FolderOpen) {
                LabActionRow(
                    listOf(
                        LabAction("Open Tree", { openTreeLauncher.launch(null) }, Icons.Default.FolderOpen),
                        LabAction("Permissions", { engine.getPersistedUriPermissions(); onShowMessage("Refreshed persisted URI permissions") }, Icons.Default.Refresh, LabActionStyle.TONAL),
                    ),
                )
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Persisted Grants", persistedPermissions.size.toString(), tone = LabTone.PRIMARY),
                        LabMetric("Tree Items", if (activeTreeUri != null) children.size.toString() else "—", tone = LabTone.INFO),
                    ),
                    columns = 2,
                )
            }
        }

        lastError?.let { error -> item { LabBanner(message = error, tone = LabTone.ERROR) } }
        item { Text("Persisted URI Permissions (${persistedPermissions.size})", style = MaterialTheme.typography.titleMedium) }

        if (persistedPermissions.isEmpty()) {
            item { LabEmptyState(Icons.Default.FolderOpen, "No persisted SAF tree permissions yet", "Tap \"Open Tree\" to grant access to a directory.") }
        } else {
            items(persistedPermissions, key = { it.uri.toString() }) { perm ->
                PersistedPermissionCard(
                    permission = perm,
                    isActive = activeTreeUri == perm.uri,
                    onBrowse = { openTree(perm.uri) },
                    onRelease = {
                        engine.releasePersistableUriPermission(treeUri = perm.uri, read = perm.isReadPermission, write = perm.isWritePermission).fold(
                            onSuccess = {
                                if (activeTreeUri == perm.uri) { activeTreeUri = null; folderStack = emptyList() }
                                onShowMessage("Released permission for ${perm.uri}")
                            },
                            onFailure = { onShowMessage(it.message ?: "Release failed") },
                        )
                    },
                )
            }
        }

        activeTreeUri?.let { treeUri ->
            item {
                LabSectionCard(title = "Tree Browser", subtitle = "Path: ${folderStack.joinToString(" / ") { it.second }}", icon = Icons.Default.Folder) {
                    val actions = buildList {
                        if (folderStack.size > 1) {
                            add(LabAction("Up", {
                                val nextStack = folderStack.dropLast(1)
                                folderStack = nextStack
                                scope.launch { engine.listChildren(treeUri, nextStack.last().first) }
                                Unit
                            }, Icons.AutoMirrored.Filled.ArrowBack, LabActionStyle.OUTLINED))
                        }
                        add(LabAction("Create", { showCreateDialog = true }, Icons.Default.Add))
                        add(LabAction("Refresh", { scope.launch { engine.listChildren(treeUri, currentParentDocId) }; Unit }, Icons.Default.Refresh, LabActionStyle.TONAL))
                    }
                    LabActionRow(actions)
                }
            }

            if (children.isEmpty()) {
                item { LabEmptyState(Icons.Default.Folder, "This folder is empty", "Tap Create to add a new text file or subfolder.") }
            } else {
                val subDirectories = children.filter { it.isDirectory }
                val parentUri = currentParentDocId?.let { DocumentsContract.buildDocumentUriUsingTree(treeUri, it) }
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
                        onInspect = {
                            scope.launch {
                                engine.inspectDocumentDetails(node.uri).fold(
                                    onSuccess = {
                                        val isChild = parentUri?.let { p -> engine.isChildDocument(p, node.uri).getOrNull() }
                                        onShowMessage("Inspected ${node.name} (isChild=$isChild)")
                                    },
                                    onFailure = { onShowMessage("Inspect failed: ${it.message}") },
                                )
                            }
                        },
                        onWebLink = {
                            scope.launch {
                                engine.createWebLinkIntent(node.uri).fold(
                                    onSuccess = { sender -> webLinkLauncher.launch(IntentSenderRequest.Builder(sender).build()) },
                                    onFailure = { onShowMessage("Web link: ${it.message}") },
                                )
                            }
                        },
                        onRename = { renamingNode = node },
                        onCopy = { copyMoveNode = node to false },
                        onMove = { copyMoveNode = node to true },
                        onRemove = {
                            if (parentUri != null) {
                                runTreeOp(treeUri, "Remove failed", { engine.removeDocument(node.uri, parentUri) }) {
                                    if (it) "Removed ${node.name} from parent" else "Could not remove ${node.name}"
                                }
                            }
                        },
                        onDelete = { runTreeOp(treeUri, "Delete failed", { engine.deleteDocument(node.uri) }) { if (it) "Deleted ${node.name}" else "Could not delete ${node.name}" } },
                    )
                }
            }
        }

        selectedDetails?.let { details ->
            item { SafDocumentDetailsCard(details = details) }
        }
    }

    if (showCreateDialog && activeTreeUri != null && currentParentDocId != null) {
        CreateSafDocumentDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { displayName, mimeType ->
                showCreateDialog = false
                val treeUri = activeTreeUri ?: return@CreateSafDocumentDialog
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentParentDocId)
                runTreeOp(treeUri, "Create failed", { engine.createDocument(parentUri, mimeType, displayName) }) { "Created: $it" }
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
                runTreeOp(treeUri, "Rename failed", { engine.renameDocument(node.uri, newName) }) { "Renamed to $newName" }
            },
        )
    }

    copyMoveNode?.let { (node, isMove) ->
        val treeUri = activeTreeUri
        val parentDocId = currentParentDocId
        if (treeUri != null && parentDocId != null) {
            val targetOptions = buildList {
                if (folderStack.size > 1) {
                    val (upDocId, upName) = folderStack[folderStack.lastIndex - 1]
                    add("Parent: $upName" to DocumentsContract.buildDocumentUriUsingTree(treeUri, upDocId))
                }
                children.filter { it.isDirectory && it.uri != node.uri }.forEach { add("Folder: ${it.name}" to it.uri) }
            }
            CopyMoveSafDialog(
                node = node,
                isMove = isMove,
                targets = targetOptions,
                onDismiss = { copyMoveNode = null },
                onConfirm = { targetParentUri ->
                    copyMoveNode = null
                    val sourceParentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                    runTreeOp(
                        treeUri,
                        "Operation failed",
                        { if (isMove) engine.moveDocument(node.uri, sourceParentUri, targetParentUri) else engine.copyDocument(node.uri, targetParentUri) },
                    ) { if (isMove) "Moved ${node.name}" else "Copied ${node.name}" }
                },
            )
        }
    }
}

/**
 * Card displaying a [PersistedTreePermission] with browse and release actions.
 */
@Composable
private fun PersistedPermissionCard(permission: PersistedTreePermission, isActive: Boolean, onBrowse: () -> Unit, onRelease: () -> Unit) {
    LabSectionCard(
        title = permission.uri.toString(),
        subtitle = "Persisted: ${LabFormatters.formatTimestamp(permission.persistedTimeMs, withDate = true)}",
        tone = if (isActive) LabTone.PRIMARY else LabTone.NEUTRAL,
        badge = { if (isActive) LabStatusBadge("Active", LabTone.SUCCESS) },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (permission.isReadPermission) LabStatusBadge("READ", LabTone.INFO)
            if (permission.isWritePermission) LabStatusBadge("WRITE", LabTone.PRIMARY)
        }
        LabActionRow(listOf(LabAction(if (isActive) "Browsing" else "Browse", onBrowse), LabAction("Release", onRelease, style = LabActionStyle.OUTLINED)))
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
    onInspect: () -> Unit,
    onWebLink: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onDelete: () -> Unit,
) {
    val modifiedText = LabFormatters.formatTimestamp(node.lastModifiedMs, withDate = true)
    Card(modifier = Modifier.fillMaxWidth().then(if (node.isDirectory) Modifier.clickable(onClick = onOpenDir) else Modifier)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (node.isDirectory) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                    contentDescription = null,
                    tint = if (node.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(node.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = if (node.isDirectory) "Directory • $modifiedText" else "${node.mimeType} • $formattedSize • $modifiedText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onInspect) { Icon(Icons.Default.Info, contentDescription = "Inspect") }
                IconButton(onClick = onRename) { Icon(Icons.Default.Edit, contentDescription = "Rename") }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
            }
            val quickActions = buildList {
                add("Web Link" to onWebLink)
                add("Remove" to onRemove)
                if (hasCopyMoveTargets) {
                    add("Copy To..." to onCopy)
                    add("Move To..." to onMove)
                }
            }
            LabQuickActions(*quickActions.toTypedArray(), style = LabActionStyle.TEXT)
        }
    }
}

/**
 * Card displaying [SafDocumentDetails] returned by [DocumentsContract] inspection APIs.
 */
@Composable
private fun SafDocumentDetailsCard(details: SafDocumentDetails) {
    LabSectionCard(
        title = "Document Details",
        subtitle = details.documentUri.toString(),
        icon = Icons.Default.Info,
    ) {
        LabBooleanList(
            "isTreeUri" to details.isTreeUri,
            "isDocumentUri" to details.isDocumentUri,
            "Has Thumbnail" to details.hasThumbnail,
            trueLabel = "Yes",
            falseLabel = "No",
        )
        LabKeyValueList(
            "Root ID (API 26+)" to (details.rootId ?: "N/A"),
            "Path Segments" to if (details.pathSegments.isEmpty()) "N/A" else details.pathSegments.joinToString(" / "),
            "Metadata Keys (API 29+)" to if (details.metadataKeys.isEmpty()) "None" else details.metadataKeys.joinToString(", "),
            "Thumbnail Size" to if (details.hasThumbnail) "${details.thumbnailWidth}x${details.thumbnailHeight}" else "None",
            monospace = true,
        )
    }
}

/**
 * Dialog for creating a new SAF file or folder with a chosen display name and MIME type.
 */
@Composable
private fun CreateSafDocumentDialog(onDismiss: () -> Unit, onCreate: (displayName: String, mimeType: String) -> Unit) {
    var displayName by remember { mutableStateOf("droidsample_doc.txt") }
    var isFolder by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create SAF Document") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !isFolder, onClick = { isFolder = false; if (displayName == "NewFolder") displayName = "droidsample_doc.txt" })
                    Text("Text File")
                    Spacer(Modifier.width(12.dp))
                    RadioButton(selected = isFolder, onClick = { isFolder = true; if (displayName == "droidsample_doc.txt") displayName = "NewFolder" })
                    Text("Folder")
                }
                LabTextField(value = displayName, onValueChange = { displayName = it }, label = "Display Name")
            }
        },
        confirmButton = { Button(onClick = { onCreate(displayName, if (isFolder) DocumentsContract.Document.MIME_TYPE_DIR else "text/plain") }, enabled = displayName.isNotBlank()) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Dialog for renaming a SAF document starting from [currentName].
 */
@Composable
private fun RenameSafDocumentDialog(currentName: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var newName by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Document") },
        text = { LabTextField(value = newName, onValueChange = { newName = it }, label = "New Name") },
        confirmButton = { Button(onClick = { onConfirm(newName) }, enabled = newName.isNotBlank() && newName != currentName) { Text("Rename") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Dialog for selecting a target directory URI to copy or move [node].
 */
@Composable
private fun CopyMoveSafDialog(node: SafDocumentNode, isMove: Boolean, targets: List<Pair<String, Uri>>, onDismiss: () -> Unit, onConfirm: (Uri) -> Unit) {
    var selectedTarget by remember(targets) { mutableStateOf(targets.firstOrNull()?.second) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isMove) "Move ${node.name}" else "Copy ${node.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (targets.isEmpty()) Text("No target directories available in current view.")
                else targets.forEach { (label, uri) ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { selectedTarget = uri }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedTarget == uri, onClick = { selectedTarget = uri })
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { selectedTarget?.let(onConfirm) }, enabled = selectedTarget != null) { Text(if (isMove) "Move" else "Copy") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
