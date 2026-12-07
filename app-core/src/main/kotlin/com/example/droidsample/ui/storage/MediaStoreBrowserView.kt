package com.example.droidsample.ui.storage

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.storage.MediaItem
import com.example.droidsample.storage.MediaStoreManager
import com.example.droidsample.storage.MediaType
import com.example.droidsample.storage.StorageHelper
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTabBar
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Displays a tabbed browser for querying, inserting, inspecting, and deleting MediaStore
 * images, audio, and video items.
 */
@Composable
fun MediaStoreBrowserView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mediaStoreManager = remember { MediaStoreManager(context) }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = remember {
        listOf(
            LabTab("Images", Icons.Default.Image),
            LabTab("Audio", Icons.Default.MusicNote),
            LabTab("Videos", Icons.Default.VideoLibrary),
        )
    }

    var mediaItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var selectedItemForDetail by remember { mutableStateOf<MediaItem?>(null) }
    var isInserting by remember { mutableStateOf(false) }

    val reloadCurrentTab = {
        mediaItems = when (selectedTab) {
            0 -> mediaStoreManager.queryImages(60)
            1 -> mediaStoreManager.queryAudio(60)
            2 -> mediaStoreManager.queryVideos(60)
            else -> emptyList()
        }
    }

    LaunchedEffect(selectedTab) { reloadCurrentTab() }

    fun insertDemo(action: () -> Any?, successMsg: String) {
        isInserting = true
        try {
            if (action() != null) {
                Toast.makeText(context, successMsg, Toast.LENGTH_SHORT).show()
                reloadCurrentTab()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Insert failed: ${e.message}", Toast.LENGTH_LONG).show()
        } finally {
            isInserting = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LabTabBar(tabs = tabs, selectedTabIndex = selectedTab, onSelectTab = { selectedTab = it })

        LabTabPage(modifier = Modifier.weight(1f)) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LabStatusBadge("${mediaItems.size} items found", LabTone.INFO)
                    IconButton(onClick = reloadCurrentTab) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
                if (selectedTab == 0 || selectedTab == 1) {
                    val demoAction = if (selectedTab == 0) {
                        LabAction("Add Demo Photo", { insertDemo({ mediaStoreManager.insertSampleImage() }, "Sample image inserted!") }, Icons.Default.AddPhotoAlternate, LabActionStyle.TONAL, !isInserting)
                    } else {
                        LabAction("Add Demo Audio", { insertDemo({ mediaStoreManager.insertSampleAudio() }, "Sample 440Hz chime inserted!") }, Icons.Default.Add, LabActionStyle.TONAL, !isInserting)
                    }
                    LabActionRow(listOf(demoAction))
                }
            }

            if (mediaItems.isEmpty()) {
                item {
                    LabEmptyState(
                        icon = Icons.Default.FolderOpen,
                        title = "No ${tabs[selectedTab].title.lowercase()} found in MediaStore",
                        subtitle = "Ensure Storage/Media permissions are granted in the Permissions tab.",
                        actionLabel = "Refresh",
                        onAction = reloadCurrentTab,
                    )
                }
            } else {
                items(mediaItems, key = { it.uri.toString() }) { item ->
                    MediaItemRow(
                        item = item,
                        onClick = { selectedItemForDetail = item },
                        onDelete = {
                            val success = mediaStoreManager.deleteMediaItem(item.uri)
                            val msg = if (success) "Deleted item" else "Delete blocked by scoped storage permissions"
                            Toast.makeText(context, msg, if (success) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
                            if (success) reloadCurrentTab()
                        },
                    )
                }
            }
        }
    }

    selectedItemForDetail?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedItemForDetail = null },
            title = { Text(item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val rows = buildList {
                        add("Media ID" to item.id.toString())
                        add("Type" to item.mediaType.name)
                        add("MIME" to item.mimeType)
                        add("Size" to StorageHelper.formatFileSize(item.size))
                        item.durationMs?.let { add("Duration" to formatDuration(it)) }
                        item.resolution?.let { add("Resolution" to it) }
                        item.artist?.let { add("Artist" to it) }
                        item.album?.let { add("Album" to it) }
                        add("Date Added" to LabFormatters.formatTimestamp(item.dateAdded * 1000L, withDate = true))
                    }
                    LabKeyValueList(items = rows)
                    LabCodeBlock(text = item.uri.toString(), title = "URI")
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedItemForDetail = null }) { Text("Close") }
            },
        )
    }
}

/**
 * Displays a card row for a [MediaItem] with its type icon, metadata summary, click action,
 * and delete button.
 */
@Composable
private fun MediaItemRow(item: MediaItem, onClick: () -> Unit, onDelete: () -> Unit) {
    val icon = when (item.mediaType) {
        MediaType.IMAGE -> Icons.Default.Image
        MediaType.AUDIO -> Icons.Default.MusicNote
        MediaType.VIDEO -> Icons.Default.Videocam
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, fontWeight = FontWeight.SemiBold)
                val subText = buildList {
                    add(StorageHelper.formatFileSize(item.size))
                    item.durationMs?.takeIf { it > 0 }?.let { add(formatDuration(it)) }
                    item.resolution?.let { add(it) }
                }.joinToString(" • ")
                Text(text = subText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/**
 * Formats a duration in milliseconds [ms] as a `MM:SS` string.
 */
private fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    return String.format(Locale.getDefault(), "%02d:%02d", totalSec / 60, totalSec % 60)
}
