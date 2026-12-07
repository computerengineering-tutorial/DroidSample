package com.example.droidsample.ui.storage

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.storage.AppFileProviderHelper
import com.example.droidsample.storage.DocumentMetadata
import com.example.droidsample.storage.SafHelper
import com.example.droidsample.storage.StorageHelper
import com.example.droidsample.storage.StorageLocationInfo
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Date

/**
 * Displays storage locations, internal files, and interactive SAF, Photo Picker, and FileProvider
 * actions.
 */
@Composable
fun StorageExplorerView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val storageHelper = remember { StorageHelper(context) }
    val safHelper = remember { SafHelper(context) }
    val fileProviderHelper = remember { AppFileProviderHelper(context) }

    var storageLocations by remember { mutableStateOf(storageHelper.getStorageLocations()) }
    var internalFiles by remember { mutableStateOf(storageHelper.listInternalFiles()) }
    var internalDirUsage by remember { mutableStateOf(storageHelper.calculateDirectoryUsage(context.filesDir)) }
    var selectedDocMetadata by remember { mutableStateOf<DocumentMetadata?>(null) }
    var docContentPreview by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val refreshStorage = {
        internalFiles = storageHelper.listInternalFiles()
        storageLocations = storageHelper.getStorageLocations()
        internalDirUsage = storageHelper.calculateDirectoryUsage(context.filesDir)
    }

    fun inspectUri(uri: Uri, takePersist: Boolean, buildStatus: (DocumentMetadata, Boolean) -> Pair<String, String>) {
        val persisted = if (takePersist) safHelper.takePersistablePermissions(uri) else false
        val meta = safHelper.getDocumentMetadata(uri)
        selectedDocMetadata = meta
        val (preview, status) = buildStatus(meta, persisted)
        docContentPreview = preview
        statusMessage = status
    }

    val openDocIntentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = if (res.resultCode == Activity.RESULT_OK) res.data?.data else null
        uri?.let {
            inspectUri(it, takePersist = true) { meta, persisted ->
                val text = try { safHelper.readTextFromUri(it).take(500) } catch (_: Exception) { "[Binary or Non-text content]" }
                text to "Opened: ${meta.displayName} (Persisted=$persisted)"
            }
        }
    }

    val createDocIntentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = if (res.resultCode == Activity.RESULT_OK) res.data?.data else null
        uri?.let {
            val success = safHelper.writeTextToUri(it, "Created by DroidSample SAF on ${Date()}")
            statusMessage = if (success) "Created & wrote to document successfully!" else "Failed writing to document."
        }
    }

    val openTreeIntentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = if (res.resultCode == Activity.RESULT_OK) res.data?.data else null
        uri?.let {
            inspectUri(it, takePersist = true) { meta, persisted ->
                "Tree URI: $it\nPersistable Grant: $persisted" to "Selected folder: ${meta.displayName}"
            }
        }
    }

    val pickMediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            inspectUri(it, takePersist = false) { meta, _ ->
                "Photo Picker Selected: ${meta.displayName} (${meta.mimeType})" to "Picked media: ${meta.displayName}"
            }
        }
    }

    LabTabPage(modifier = modifier) {
        statusMessage?.let { msg -> item { LabBanner(message = msg, tone = LabTone.INFO) } }
        item { Text("Application Storage Directory Stats", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(storageLocations, key = { it.path }) { StorageLocationCard(location = it) }

        item {
            LabSectionCard("Cache Management", subtitle = "Clear temporary files inside context.cacheDir and context.externalCacheDir.", icon = Icons.Default.Delete) {
                LabActionRow(listOf(LabAction("Clean Cache", {
                    val freed = storageHelper.clearCache()
                    refreshStorage()
                    statusMessage = "Freed ${StorageHelper.formatFileSize(freed)} from cache."
                }, Icons.Default.Delete, LabActionStyle.DESTRUCTIVE)))
            }
        }

        item {
            LabSectionCard(
                title = "App-Internal Storage Operations",
                subtitle = "filesDir: ${internalDirUsage.first} (${StorageHelper.formatFileSize(internalDirUsage.second)})",
                icon = Icons.Default.Storage,
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Create Internal", {
                            val ts = System.currentTimeMillis()
                            storageHelper.writeInternalSampleFile("sample_$ts.txt", "Sample diagnostic log written at $ts")
                            refreshStorage()
                            statusMessage = "Created sample_$ts.txt in filesDir"
                        }, Icons.Default.Add, LabActionStyle.TONAL),
                        LabAction("Write External", {
                            val ts = System.currentTimeMillis()
                            val extFile = storageHelper.writeExternalSampleFile("ext_sample_$ts.txt", "External app-specific document written at $ts")
                            refreshStorage()
                            statusMessage = "Created ${extFile.name} in External Documents"
                        }, Icons.AutoMirrored.Filled.NoteAdd, LabActionStyle.TONAL),
                        LabAction("Share Sample via FileProvider URI", {
                            try {
                                val (_, uri) = fileProviderHelper.createShareableSampleFile()
                                context.startActivity(Intent.createChooser(fileProviderHelper.createShareIntent(uri), "Share Test File"))
                            } catch (e: Exception) {
                                Toast.makeText(context, "Share error: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }, Icons.Default.Share, LabActionStyle.OUTLINED),
                    ),
                )
                internalFiles.take(5).forEach { file ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("• ${file.name} (${StorageHelper.formatFileSize(file.length())})", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        Row {
                            IconButton(
                                onClick = {
                                    statusMessage = try {
                                        val text = storageHelper.readInternalSampleFile(file.name)
                                        docContentPreview = text.take(500)
                                        "Read ${file.name} (${text.length} chars)"
                                    } catch (e: Exception) {
                                        "Read failed: ${e.message}"
                                    }
                                },
                                modifier = Modifier.size(32.dp),
                            ) { Icon(Icons.Default.Visibility, contentDescription = "Read File", modifier = Modifier.size(16.dp)) }
                            IconButton(
                                onClick = {
                                    try {
                                        val (_, uri) = fileProviderHelper.createShareableSampleFile(fileName = file.name, content = storageHelper.readInternalSampleFile(file.name))
                                        context.startActivity(fileProviderHelper.createViewIntent(uri, "text/plain"))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "No viewer or error: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.size(32.dp),
                            ) { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "View Externally", modifier = Modifier.size(16.dp)) }
                            IconButton(
                                onClick = {
                                    val deleted = storageHelper.deleteInternalFile(file.name)
                                    refreshStorage()
                                    statusMessage = if (deleted) "Deleted ${file.name}" else "Failed to delete ${file.name}"
                                },
                                modifier = Modifier.size(32.dp),
                            ) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete File", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "Storage Access Framework & Photo Picker",
                subtitle = "Interact with system file provider without requesting broad storage permissions.",
                icon = Icons.Default.FolderOpen,
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Open Document", { openDocIntentLauncher.launch(safHelper.createOpenDocumentIntent()) }),
                        LabAction("Create Document", { createDocIntentLauncher.launch(safHelper.createCreateDocumentIntent("DroidSample_Note.txt")) }),
                        LabAction("Open Folder (Document Tree)", { openTreeIntentLauncher.launch(safHelper.createOpenDocumentTreeIntent()) }, Icons.Default.FolderOpen, LabActionStyle.OUTLINED),
                        LabAction("Pick Visual Media (Photo Picker)", { pickMediaLauncher.launch(SafHelper.imageAndVideoRequest()) }, Icons.Default.Image, LabActionStyle.OUTLINED),
                        LabAction("Image Only", { pickMediaLauncher.launch(SafHelper.imageOnlyRequest()) }, Icons.Default.Image, LabActionStyle.OUTLINED),
                        LabAction("Video Only", { pickMediaLauncher.launch(SafHelper.videoOnlyRequest()) }, Icons.Default.Videocam, LabActionStyle.OUTLINED),
                    ),
                )
                selectedDocMetadata?.let { meta ->
                    HorizontalDivider()
                    LabKeyValueList(
                        "Name" to meta.displayName,
                        "Size" to StorageHelper.formatFileSize(meta.size),
                        "MIME" to (meta.mimeType ?: "Unknown"),
                        "Directory" to if (meta.isDirectory) "Yes" else "No",
                        "URI" to meta.uri.toString(),
                        monospace = true,
                    )
                    docContentPreview?.let { LabCodeBlock(text = it, title = "Preview") }
                }
            }
        }
    }
}

/**
 * Displays a summary card for a [StorageLocationInfo] including its type, path,
 * file count, and usage progress bar.
 */
@Composable
private fun StorageLocationCard(location: StorageLocationInfo) {
    LabSectionCard(
        title = location.name,
        subtitle = location.path,
        badge = { LabStatusBadge(if (location.isExternal) "External" else "Internal", if (location.isExternal) LabTone.INFO else LabTone.PRIMARY) },
    ) {
        LabKeyValueList(
            "Files" to location.fileCount.toString(),
            "Used" to StorageHelper.formatFileSize(location.usedBytes),
            "Free" to StorageHelper.formatFileSize(location.freeBytes),
        )
        LabBooleanRow(label = "Removable", enabled = location.isRemovable, trueLabel = "Yes", falseLabel = "No")
        if (location.totalBytes > 0) {
            LinearProgressIndicator(progress = { (location.usedBytes.toFloat() / location.totalBytes.toFloat()).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        }
    }
}
