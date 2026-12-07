package com.example.droidsample.ui.storagepro

import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.storagepro.StatFsSnapshot
import com.example.droidsample.storagepro.StorageVolumeAnalyzer
import com.example.droidsample.storagepro.StorageVolumeReport
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCommandCard
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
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

    LaunchedEffect(Unit) { analyzer.analyzeAll() }

    LabTabPage(modifier = modifier) {
        item {
            val manageIntent = remember(analyzer) { analyzer.createManageStorageIntent() }
            LabSectionCard(
                title = "Volume & StatFs Controls",
                icon = Icons.Default.Storage,
                headerAction = { if (state.isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Analyze", { scope.launch { analyzer.analyzeAll() }; Unit }, Icons.Default.Refresh, enabled = !state.isLoading),
                        LabAction(
                            label = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) "Manage Storage" else "Manage (API 25+)",
                            icon = Icons.Default.CleaningServices,
                            style = LabActionStyle.TONAL,
                            enabled = manageIntent != null,
                            onClick = {
                                if (manageIntent == null) {
                                    onShowMessage("ACTION_MANAGE_STORAGE requires API 25+")
                                } else {
                                    runCatching { context.startActivity(manageIntent) }
                                        .onFailure { onShowMessage("Unable to launch Manage Storage: ${it.message}") }
                                }
                            },
                        ),
                    ),
                )
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Volumes", state.volumes.size.toString(), tone = LabTone.PRIMARY),
                        LabMetric("Internal Free", state.internalStatFs?.let { LabFormatters.formatBytes(it.availableBytes) } ?: "N/A", tone = LabTone.INFO),
                        LabMetric("External Free", state.externalStatFs?.let { LabFormatters.formatBytes(it.availableBytes) } ?: "N/A", tone = LabTone.SUCCESS),
                    ),
                    columns = 3,
                )
            }
        }

        state.errorMessage?.let { error -> item { LabBanner(message = error, tone = LabTone.ERROR) } }

        item { Text("Storage Volumes (${state.volumes.size})", style = MaterialTheme.typography.titleMedium) }

        if (state.volumes.isEmpty() && !state.isLoading) {
            item {
                LabEmptyState(
                    icon = Icons.Default.Storage,
                    title = "No storage volumes reported",
                    subtitle = "Tap Analyze to query StorageManager for mounted volumes.",
                )
            }
        } else {
            items(state.volumes, key = { "${it.uuid}_${it.description}_${it.isPrimary}" }) { volume ->
                StorageVolumeCard(volume = volume)
            }
        }

        item { Text("App Storage StatFs", style = MaterialTheme.typography.titleMedium) }

        state.internalStatFs?.let { internalFs -> item { StatFsCard(title = "Internal (filesDir)", snapshot = internalFs) } }
        state.externalStatFs?.let { externalFs -> item { StatFsCard(title = "External (externalFilesDir)", snapshot = externalFs) } }

        item {
            LabCommandCard(
                title = "Custom Path StatFs Inspector",
                value = customPath,
                onValueChange = { customPath = it },
                fieldLabel = "Filesystem Path",
                buttonLabel = "Inspect",
                icon = Icons.Default.Search,
                monospace = true,
                enabled = customPath.isNotBlank(),
                onExecute = {
                    analyzer.inspectPath(File(customPath)).fold(
                        onSuccess = { snapshot ->
                            customStatFs = snapshot
                            onShowMessage("Inspected ${snapshot.path}")
                        },
                        onFailure = { err -> onShowMessage("StatFs failed: ${err.message}") },
                    )
                },
                extraContent = {
                    LabQuickActions(
                        "filesDir" to { customPath = context.filesDir.absolutePath },
                        "cacheDir" to { customPath = context.cacheDir.absolutePath },
                        style = LabActionStyle.OUTLINED,
                    )
                    customStatFs?.let { StatFsMetricsRows(snapshot = it) }
                },
            )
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
    val progress = if (volume.totalBytes > 0L) (usedBytes.toFloat() / volume.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val quotaText = volume.appCacheQuotaBytes?.let { Formatter.formatFileSize(context, it) }
        ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "Unavailable" else "API 26+ only"
    val allocatableText = volume.allocatableBytes?.let { Formatter.formatFileSize(context, it) }
        ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "Unavailable" else "API 26+ only"

    LabSectionCard(
        title = volume.description.ifBlank { "Storage Volume" },
        icon = Icons.Default.Storage,
        badge = {
            if (volume.state.isNotBlank()) LabStatusBadge(volume.state.uppercase(), LabTone.INFO)
        },
    ) {
        if (volume.isPrimary || volume.isRemovable) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (volume.isPrimary) LabStatusBadge("PRIMARY", LabTone.PRIMARY)
                if (volume.isRemovable) LabStatusBadge("REMOVABLE", LabTone.WARNING)
            }
        }
        if (volume.totalBytes > 0L) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        val rows = buildList {
            if (volume.totalBytes > 0L) {
                add("Capacity" to "${Formatter.formatFileSize(context, volume.availableBytes)} free / ${Formatter.formatFileSize(context, volume.totalBytes)}")
            }
            add("UUID" to (volume.uuid ?: "Default / None"))
            volume.mountPath?.let { add("Mount Path" to it) }
            add("App Cache Quota" to quotaText)
            add("Allocatable" to allocatableText)
            if (volume.blockSizeLong > 0L) {
                add("Free / Block Size" to "${Formatter.formatFileSize(context, volume.freeBytes)} • ${volume.blockSizeLong} B")
            }
        }
        LabKeyValueList(items = rows, monospace = true)
    }
}

/**
 * Card displaying a labeled storage usage progress bar and [StatFsSnapshot] metrics.
 */
@Composable
private fun StatFsCard(title: String, snapshot: StatFsSnapshot) {
    val usedBytes = (snapshot.totalBytes - snapshot.availableBytes).coerceAtLeast(0L)
    val progress = if (snapshot.totalBytes > 0L) (usedBytes.toFloat() / snapshot.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    LabSectionCard(title = title) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        StatFsMetricsRows(snapshot = snapshot)
    }
}

/**
 * Renders formatted path, total, and available size rows for [snapshot].
 */
@Composable
private fun StatFsMetricsRows(snapshot: StatFsSnapshot) {
    val context = LocalContext.current
    LabKeyValueList(
        "Path" to snapshot.path,
        "Total / Available" to "${Formatter.formatFileSize(context, snapshot.totalBytes)} / ${Formatter.formatFileSize(context, snapshot.availableBytes)}",
        "Free / Block Size" to "${Formatter.formatFileSize(context, snapshot.freeBytes)} • ${snapshot.blockSizeLong} B",
        monospace = true,
    )
}
