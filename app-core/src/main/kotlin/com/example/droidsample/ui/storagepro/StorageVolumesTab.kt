package com.example.droidsample.ui.storagepro

import android.os.Build
import android.text.format.Formatter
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
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.droidsample.storagepro.StatFsSnapshot
import com.example.droidsample.storagepro.StorageVolumeAnalyzer
import com.example.droidsample.storagepro.StorageVolumeReport
import kotlinx.coroutines.launch
import java.io.File

/**
 * Interactive Storage Volumes & StatFs tab displaying mounted [android.os.storage.StorageVolume]
 * reports (including API 26+ cache quota & allocatable bytes), internal/external [android.os.StatFs]
 * snapshots, custom path StatFs inspection, and [android.os.storage.StorageManager.ACTION_MANAGE_STORAGE].
 */
@Composable
fun StorageVolumesTab(
    analyzer: StorageVolumeAnalyzer,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by analyzer.analysisState.collectAsState()

    var customPath by remember(context) { mutableStateOf(context.cacheDir.absolutePath) }
    var customStatFs by remember { mutableStateOf<StatFsSnapshot?>(null) }

    LaunchedEffect(Unit) {
        analyzer.analyzeAll()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top Action Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { scope.launch { analyzer.analyzeAll() } },
                    enabled = !state.isLoading,
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Analyze")
                }

                val manageIntent = remember(analyzer) { analyzer.createManageStorageIntent() }
                FilledTonalButton(
                    onClick = {
                        if (manageIntent == null) {
                            onShowMessage("ACTION_MANAGE_STORAGE requires API 25+")
                        } else {
                            runCatching { context.startActivity(manageIntent) }
                                .onFailure { err ->
                                    onShowMessage("Unable to launch Manage Storage: ${err.message}")
                                }
                        }
                    },
                    enabled = manageIntent != null,
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                            "Manage Storage"
                        } else {
                            "Manage (API 25+)"
                        },
                    )
                }

                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }
        }

        state.errorMessage?.let { error ->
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

        // StorageVolume Reports
        item {
            Text(
                text = "Storage Volumes (${state.volumes.size})",
                style = MaterialTheme.typography.titleMedium,
            )
        }

        if (state.volumes.isEmpty() && !state.isLoading) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No storage volumes reported.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(state.volumes, key = { "${it.uuid}_${it.description}_${it.isPrimary}" }) { volume ->
                StorageVolumeCard(volume = volume)
            }
        }

        // Internal & External StatFs Snapshots
        item {
            Text(
                text = "App Storage StatFs",
                style = MaterialTheme.typography.titleMedium,
            )
        }

        state.internalStatFs?.let { internal ->
            item {
                StatFsCard(title = "Internal (filesDir)", snapshot = internal)
            }
        }

        state.externalStatFs?.let { external ->
            item {
                StatFsCard(title = "External (externalFilesDir)", snapshot = external)
            }
        }

        // Custom Path StatFs Inspector
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Custom Path StatFs Inspector",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    OutlinedTextField(
                        value = customPath,
                        onValueChange = { customPath = it },
                        label = { Text("Filesystem Path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { customPath = context.filesDir.absolutePath }) {
                            Text("filesDir")
                        }
                        OutlinedButton(onClick = { customPath = context.cacheDir.absolutePath }) {
                            Text("cacheDir")
                        }
                        Button(
                            onClick = {
                                analyzer.inspectPath(File(customPath)).fold(
                                    onSuccess = { snapshot ->
                                        customStatFs = snapshot
                                        onShowMessage("Inspected ${snapshot.path}")
                                    },
                                    onFailure = { err ->
                                        onShowMessage("StatFs failed: ${err.message}")
                                    },
                                )
                            },
                            enabled = customPath.isNotBlank(),
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Inspect")
                        }
                    }
                    customStatFs?.let { snapshot ->
                        StatFsMetricsRows(snapshot = snapshot)
                    }
                }
            }
        }
    }
}

/**
 * Card displaying capacity usage and details for a [StorageVolumeReport].
 */
@Composable
private fun StorageVolumeCard(volume: StorageVolumeReport) {
    val context = LocalContext.current
    val usedBytes = (volume.totalBytes - volume.availableBytes).coerceAtLeast(0L)
    val progress = if (volume.totalBytes > 0L) {
        (usedBytes.toFloat() / volume.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = volume.description.ifBlank { "Storage Volume" },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (volume.isPrimary) {
                    AssistChip(onClick = {}, label = { Text("PRIMARY") })
                }
                if (volume.isRemovable) {
                    AssistChip(onClick = {}, label = { Text("REMOVABLE") })
                }
                if (volume.state.isNotBlank()) {
                    AssistChip(onClick = {}, label = { Text(volume.state.uppercase()) })
                }
            }

            if (volume.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "${Formatter.formatFileSize(context, volume.availableBytes)} available of ${Formatter.formatFileSize(context, volume.totalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text(
                text = "UUID: ${volume.uuid ?: "Default / None"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            volume.mountPath?.let { path ->
                Text(
                    text = "Mount Path: $path",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val quotaText = volume.appCacheQuotaBytes?.let { Formatter.formatFileSize(context, it) }
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "Unavailable" else "API 26+ only"
            val allocatableText = volume.allocatableBytes?.let { Formatter.formatFileSize(context, it) }
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "Unavailable" else "API 26+ only"

            Text(
                text = "App Cache Quota: $quotaText • Allocatable: $allocatableText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (volume.blockSizeLong > 0L) {
                Text(
                    text = "Free: ${Formatter.formatFileSize(context, volume.freeBytes)} • Block Size: ${volume.blockSizeLong} B",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Card displaying a labeled storage usage progress bar and [StatFsSnapshot] metrics.
 */
@Composable
private fun StatFsCard(
    title: String,
    snapshot: StatFsSnapshot,
) {
    val usedBytes = (snapshot.totalBytes - snapshot.availableBytes).coerceAtLeast(0L)
    val progress = if (snapshot.totalBytes > 0L) {
        (usedBytes.toFloat() / snapshot.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
            )
            StatFsMetricsRows(snapshot = snapshot)
        }
    }
}

/**
 * Renders formatted path, total, and available size rows for [snapshot].
 */
@Composable
private fun StatFsMetricsRows(snapshot: StatFsSnapshot) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "Path: ${snapshot.path}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "Total: ${Formatter.formatFileSize(context, snapshot.totalBytes)} • Available: ${Formatter.formatFileSize(context, snapshot.availableBytes)}",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            text = "Free: ${Formatter.formatFileSize(context, snapshot.freeBytes)} • Block Size: ${snapshot.blockSizeLong} B",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
