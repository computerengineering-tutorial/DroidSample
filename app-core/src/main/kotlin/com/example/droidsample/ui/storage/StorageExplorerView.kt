package com.example.droidsample.ui.storage

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

    // SAF Open Document Launcher (via SafHelper.createOpenDocumentIntent)
    val openDocIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri: Uri? = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (uri != null) {
            val persisted = safHelper.takePersistablePermissions(uri)
            val meta = safHelper.getDocumentMetadata(uri)
            selectedDocMetadata = meta
            docContentPreview = try {
                safHelper.readTextFromUri(uri).take(500)
            } catch (_: Exception) {
                "[Binary or Non-text content]"
            }
            statusMessage = "Opened: ${meta.displayName} (Persisted=$persisted)"
        }
    }

    // SAF Create Document Launcher (via SafHelper.createCreateDocumentIntent)
    val createDocIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri: Uri? = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (uri != null) {
            val content = "Created by DroidSample SAF on ${java.util.Date()}"
            val success = safHelper.writeTextToUri(uri, content)
            statusMessage = if (success) {
                "Created & wrote to document successfully!"
            } else {
                "Failed writing to document."
            }
        }
    }

    // SAF Open Document Tree Launcher (via SafHelper.createOpenDocumentTreeIntent)
    val openTreeIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri: Uri? = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (uri != null) {
            val persisted = safHelper.takePersistablePermissions(uri)
            val meta = safHelper.getDocumentMetadata(uri)
            selectedDocMetadata = meta
            docContentPreview = "Tree URI: $uri\nPersistable Grant: $persisted"
            statusMessage = "Selected folder: ${meta.displayName}"
        }
    }

    // Android 13+ Photo Picker Launcher
    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val meta = safHelper.getDocumentMetadata(uri)
            selectedDocMetadata = meta
            docContentPreview = "Photo Picker Selected: ${meta.displayName} (${meta.mimeType})"
            statusMessage = "Picked media: ${meta.displayName}"
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Status Alert / Feedback
        statusMessage?.let { msg ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = msg, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Storage Locations Summary Card
        item {
            Text(
                text = "Application Storage Directory Stats",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        items(storageLocations) { location: StorageLocationInfo ->
            StorageLocationCard(location = location)
        }

        // Cache Management Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Cache Management",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Clear temporary files inside context.cacheDir and context.externalCacheDir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val freed = storageHelper.clearCache()
                            refreshStorage()
                            statusMessage = "Freed ${StorageHelper.formatFileSize(freed)} from cache."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clean Cache")
                    }
                }
            }
        }

        // Internal Files I/O Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "App-Internal Storage Operations",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val ts = System.currentTimeMillis()
                                storageHelper.writeInternalSampleFile(
                                    "sample_$ts.txt",
                                    "Sample diagnostic log written at $ts"
                                )
                                refreshStorage()
                                statusMessage = "Created sample_$ts.txt in filesDir"
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Create Internal")
                        }

                        FilledTonalButton(
                            onClick = {
                                val ts = System.currentTimeMillis()
                                val extFile = storageHelper.writeExternalSampleFile(
                                    "ext_sample_$ts.txt",
                                    "External app-specific document written at $ts"
                                )
                                refreshStorage()
                                statusMessage = "Created ${extFile.name} in External Documents"
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Write External")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            try {
                                val (_, uri) = fileProviderHelper.createShareableSampleFile()
                                val shareIntent = fileProviderHelper.createShareIntent(uri)
                                context.startActivity(Intent.createChooser(shareIntent, "Share Test File"))
                            } catch (e: Exception) {
                                Toast.makeText(context, "Share error: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share Sample via FileProvider URI")
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Files in filesDir: ${internalDirUsage.first} (${StorageHelper.formatFileSize(internalDirUsage.second)})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    internalFiles.take(5).forEach { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "• ${file.name} (${StorageHelper.formatFileSize(file.length())})",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        try {
                                            val text = storageHelper.readInternalSampleFile(file.name)
                                            docContentPreview = text.take(500)
                                            statusMessage = "Read ${file.name} (${text.length} chars)"
                                        } catch (e: Exception) {
                                            statusMessage = "Read failed: ${e.message}"
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = "Read File", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = {
                                        try {
                                            val (_, uri) = fileProviderHelper.createShareableSampleFile(
                                                fileName = file.name,
                                                content = storageHelper.readInternalSampleFile(file.name)
                                            )
                                            val viewIntent = fileProviderHelper.createViewIntent(uri, "text/plain")
                                            context.startActivity(viewIntent)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "No viewer or error: ${e.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "View Externally", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = {
                                        val deleted = storageHelper.deleteInternalFile(file.name)
                                        refreshStorage()
                                        statusMessage = if (deleted) "Deleted ${file.name}" else "Failed to delete ${file.name}"
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete File",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Storage Access Framework (SAF) & Photo Picker Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Storage Access Framework & Photo Picker",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Interact with system file provider without requesting broad storage permissions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { openDocIntentLauncher.launch(safHelper.createOpenDocumentIntent()) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Open Document")
                        }

                        Button(
                            onClick = { createDocIntentLauncher.launch(safHelper.createCreateDocumentIntent("DroidSample_Note.txt")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Create Document")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { openTreeIntentLauncher.launch(safHelper.createOpenDocumentTreeIntent()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Folder (Document Tree)")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            pickMediaLauncher.launch(SafHelper.imageAndVideoRequest())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick Visual Media (Photo Picker)")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                pickMediaLauncher.launch(SafHelper.imageOnlyRequest())
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Image Only")
                        }

                        OutlinedButton(
                            onClick = {
                                pickMediaLauncher.launch(SafHelper.videoOnlyRequest())
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Video Only")
                        }
                    }

                    selectedDocMetadata?.let { meta ->
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Selected Document:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(text = "Name: ${meta.displayName}", style = MaterialTheme.typography.bodySmall)
                        Text(text = "Size: ${StorageHelper.formatFileSize(meta.size)}", style = MaterialTheme.typography.bodySmall)
                        Text(text = "MIME: ${meta.mimeType ?: "Unknown"}", style = MaterialTheme.typography.bodySmall)
                        Text(text = "URI: ${meta.uri}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)

                        docContentPreview?.let { preview ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = preview,
                                    modifier = Modifier.padding(8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Displays an outlined card summarizing a [StorageLocationInfo] including its type, path,
 * file count, and usage progress bar.
 */
@Composable
private fun StorageLocationCard(location: StorageLocationInfo) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = location.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                AssistChip(
                    onClick = {},
                    label = { Text(if (location.isExternal) "External" else "Internal") }
                )
            }
            Text(
                text = location.path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Files: ${location.fileCount}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Used: ${StorageHelper.formatFileSize(location.usedBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
            if (location.totalBytes > 0) {
                val progress = (location.usedBytes.toFloat() / location.totalBytes.toFloat()).coerceIn(0f, 1f)
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
