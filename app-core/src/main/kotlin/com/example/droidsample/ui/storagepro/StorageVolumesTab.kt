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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import com.example.droidsample.storagepro.EnvironmentFlagsSnapshot
import com.example.droidsample.storagepro.MtpDeviceSnapshot
import com.example.droidsample.storagepro.MtpObjectSnapshot
import com.example.droidsample.storagepro.MtpStorageInspector
import com.example.droidsample.storagepro.MtpStorageSnapshot
import com.example.droidsample.storagepro.ObbStatusSnapshot
import com.example.droidsample.storagepro.StatFsSnapshot
import com.example.droidsample.storagepro.StorageManagerDiagnostics
import com.example.droidsample.storagepro.StorageVolumeAnalyzer
import com.example.droidsample.storagepro.StorageVolumeReport
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCollapsibleSection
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
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.launch
import java.io.File

/**
 * Interactive Storage Volumes & StatFs tab displaying mounted [android.os.storage.StorageVolume]
 * reports (including API 26+ cache quota & allocatable bytes), [android.os.Environment] flags,
 * [android.os.storage.StorageManager] diagnostics, internal/external [android.os.StatFs]
 * snapshots, custom path StatFs inspection, and USB/MTP [android.mtp.MtpDevice] enumeration.
 */
@Composable
fun StorageVolumesTab(
    analyzer: StorageVolumeAnalyzer,
    mtpInspector: MtpStorageInspector,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by analyzer.analysisState.collectAsState()
    val obbStatus by analyzer.obbStatus.collectAsState()
    val mtpState by mtpInspector.inspectionState.collectAsState()

    var customPath by remember(context) { mutableStateOf(context.cacheDir.absolutePath) }
    var customStatFs by remember { mutableStateOf<StatFsSnapshot?>(null) }
    var obbPath by remember(context) { mutableStateOf(File(context.obbDir, "sample.obb").absolutePath) }
    var obbKey by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { analyzer.analyzeAll() }

    LabTabPage(modifier = modifier) {
        item {
            val manageIntent = remember(analyzer) { analyzer.createManageStorageIntent() }
            val manageSpacePi = remember(analyzer) { analyzer.createManageSpacePendingIntent() }
            val volumeTreeIntent = remember(analyzer) { analyzer.createPrimaryVolumeTreeIntent() }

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
                        LabAction(
                            label = "Test Allocate",
                            icon = Icons.Default.Memory,
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                scope.launch {
                                    analyzer.testAllocateBytes().fold(
                                        onSuccess = { onShowMessage(it) },
                                        onFailure = { onShowMessage("Allocation test: ${it.message}") },
                                    )
                                }
                            },
                        ),
                        LabAction(
                            label = "Volume Tree",
                            icon = Icons.Default.FolderOpen,
                            style = LabActionStyle.OUTLINED,
                            enabled = volumeTreeIntent != null,
                            onClick = {
                                if (volumeTreeIntent != null) {
                                    runCatching { context.startActivity(volumeTreeIntent) }
                                        .onFailure { onShowMessage("Unable to open volume tree: ${it.message}") }
                                } else {
                                    onShowMessage("createOpenDocumentTreeIntent requires API 29+")
                                }
                            },
                        ),
                    ),
                )
                if (manageSpacePi != null) {
                    LabQuickActions(
                        "Launch ManageSpace PendingIntent" to {
                            runCatching { manageSpacePi.send() }
                                .onFailure { onShowMessage("ManageSpace PendingIntent failed: ${it.message}") }
                        },
                        style = LabActionStyle.TEXT,
                    )
                }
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

        state.environmentFlags?.let { env ->
            item { EnvironmentFlagsCard(env = env) }
        }

        state.managerDiagnostics?.let { diag ->
            item { StorageManagerDiagnosticsCard(diag = diag) }
        }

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

        item {
            LabSectionCard(
                title = "OBB Expansion Files (StorageManager)",
                subtitle = "mountObb • unmountObb • isObbMounted • getMountedObbPath",
                icon = Icons.Default.Storage,
            ) {
                LabTextField(
                    value = obbPath,
                    onValueChange = { obbPath = it },
                    label = "OBB File Path",
                    monospace = true,
                )
                LabTextField(
                    value = obbKey,
                    onValueChange = { obbKey = it },
                    label = "Encryption Key (optional)",
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Check Status",
                            style = LabActionStyle.TONAL,
                            enabled = obbPath.isNotBlank(),
                            onClick = {
                                val snap = analyzer.refreshObbStatus(obbPath)
                                onShowMessage(snap.lastMessage)
                            },
                        ),
                        LabAction(
                            label = "Mount OBB",
                            enabled = obbPath.isNotBlank(),
                            onClick = {
                                analyzer.mountObb(obbPath, obbKey).fold(
                                    onSuccess = { onShowMessage(it) },
                                    onFailure = { onShowMessage("mountObb failed: ${it.message}") },
                                )
                            },
                        ),
                        LabAction(
                            label = "Unmount OBB",
                            style = LabActionStyle.OUTLINED,
                            enabled = obbPath.isNotBlank(),
                            onClick = {
                                analyzer.unmountObb(obbPath, force = false).fold(
                                    onSuccess = { onShowMessage(it) },
                                    onFailure = { onShowMessage("unmountObb failed: ${it.message}") },
                                )
                            },
                        ),
                    ),
                )
                obbStatus?.let { status ->
                    ObbStatusSection(status = status)
                }
            }
        }

        item {
            LabSectionCard(
                title = "MTP / USB Storage (MtpDevice)",
                subtitle = mtpState.statusMessage,
                icon = Icons.Default.Usb,
                headerAction = {
                    if (mtpState.isScanning) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                },
            ) {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Scan MTP",
                            icon = Icons.Default.Usb,
                            enabled = !mtpState.isScanning,
                            onClick = { scope.launch { mtpInspector.scanMtpDevices() }; Unit },
                        ),
                        LabAction(
                            label = "Probe MtpEvent",
                            style = LabActionStyle.TONAL,
                            enabled = !mtpState.isScanning,
                            onClick = {
                                scope.launch { onShowMessage(mtpInspector.probeMtpEvent()) }
                            },
                        ),
                    ),
                )
                LabKeyValueList(
                    "MtpConstants" to mtpInspector.getMtpConstantsSummary(),
                    monospace = true,
                )
                if (mtpState.devices.isEmpty()) {
                    LabEmptyState(
                        icon = Icons.Default.Usb,
                        title = "No USB MTP devices attached",
                        subtitle = "Connect an MTP camera or storage device via USB OTG and tap Scan MTP.",
                    )
                } else {
                    mtpState.devices.forEach { device ->
                        MtpDeviceSection(device = device)
                    }
                }
            }
        }
    }
}

/**
 * Renders all properties of [ObbStatusSnapshot] for OBB mount inspection.
 */
@Composable
private fun ObbStatusSection(status: ObbStatusSnapshot) {
    LabBooleanRow(
        label = "isObbMounted",
        enabled = status.isMounted,
        trueLabel = "Mounted",
        falseLabel = "Unmounted",
    )
    LabKeyValueList(
        "OBB Path" to status.obbPath,
        "Mounted Path" to (status.mountedPath ?: "N/A"),
        "Callback State" to status.lastCallbackState,
        "Last Message" to status.lastMessage,
        monospace = true,
        copyable = true,
    )
}

/**
 * Card displaying [EnvironmentFlagsSnapshot] flags and system directory paths.
 */
@Composable
private fun EnvironmentFlagsCard(env: EnvironmentFlagsSnapshot) {
    LabCollapsibleSection(
        title = "Environment Flags & Paths",
        subtitle = "External State: ${env.externalStorageState}",
        initialExpanded = false,
        badge = { LabStatusBadge(env.externalStorageState.uppercase(), LabTone.INFO) },
    ) {
        LabBooleanList(
            "External Emulated" to env.isExternalStorageEmulated,
            "External Removable" to env.isExternalStorageRemovable,
            "Legacy Storage (API 29+)" to (env.isExternalStorageLegacy ?: false),
            "All-Files Manager (API 30+)" to (env.isExternalStorageManager ?: false),
            trueLabel = "Yes",
            falseLabel = "No",
        )
        LabKeyValueList(
            "Storage Dir (API 30+)" to (env.storageDirectoryPath ?: "API 30+ only"),
            "Data Dir" to env.dataDirectoryPath,
            "Root Dir" to env.rootDirectoryPath,
            monospace = true,
        )
    }
}

/**
 * Card displaying [StorageManagerDiagnostics] capability, quota, and proxy FD metrics.
 */
@Composable
private fun StorageManagerDiagnosticsCard(diag: StorageManagerDiagnostics) {
    LabCollapsibleSection(
        title = "StorageManager Diagnostics",
        subtitle = "Checkpoint, ProxyFD & Cache Behavior",
        initialExpanded = false,
    ) {
        LabBooleanList(
            "Checkpoint Supported (API 29+)" to (diag.isCheckpointSupported ?: false),
            "App Files Encrypted" to diag.isAppFilesEncrypted,
            "Cache Behavior Group (API 26+)" to (diag.isCacheBehaviorGroup ?: false),
            "Cache Behavior Tombstone (API 26+)" to (diag.isCacheBehaviorTombstone ?: false),
            "Allocation Supported (API 26+)" to (diag.isAllocationSupported ?: false),
            trueLabel = "Yes",
            falseLabel = "No",
        )
        LabKeyValueList(
            "Cache Size (API 26+)" to (diag.cacheSizeBytes?.let { LabFormatters.formatBytes(it) } ?: "N/A"),
            "Recent Volumes (API 30+)" to diag.recentVolumeCount.toString(),
            "Shared Profile Vols (API 31+)" to diag.sharedProfileVolumeCount.toString(),
            "ProxyFD Loopback (API 26+)" to (diag.proxyFdLoopbackBytes?.let { "$it B read" } ?: "N/A"),
            "Volume Callback (API 30+)" to diag.volumeCallbackStatus,
            monospace = true,
        )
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
        if (volume.isPrimary || volume.isRemovable || volume.isEmulated || volume.hasOwner) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (volume.isPrimary) LabStatusBadge("PRIMARY", LabTone.PRIMARY)
                if (volume.isRemovable) LabStatusBadge("REMOVABLE", LabTone.WARNING)
                if (volume.isEmulated) LabStatusBadge("EMULATED", LabTone.NEUTRAL)
                if (volume.hasOwner) LabStatusBadge("OWNED", LabTone.INFO)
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
            volume.storageUuid?.let { add("Storage UUID (API 31+)" to it) }
            volume.mediaStoreVolumeName?.let { add("MediaStore Vol (API 30+)" to it) }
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
 * Renders formatted path, total, available, and block-level metrics for [snapshot].
 */
@Composable
private fun StatFsMetricsRows(snapshot: StatFsSnapshot) {
    val context = LocalContext.current
    LabKeyValueList(
        "Path" to snapshot.path,
        "Total / Available" to "${Formatter.formatFileSize(context, snapshot.totalBytes)} / ${Formatter.formatFileSize(context, snapshot.availableBytes)}",
        "Free / Block Size" to "${Formatter.formatFileSize(context, snapshot.freeBytes)} • ${snapshot.blockSizeLong} B",
        "Blocks (Total/Avail/Free)" to "${snapshot.blockCountLong} / ${snapshot.availableBlocksLong} / ${snapshot.freeBlocksLong}",
        monospace = true,
    )
}

/**
 * Renders details for an attached [MtpDeviceSnapshot], its storages, and sample objects.
 */
@Composable
private fun MtpDeviceSection(device: MtpDeviceSnapshot) {
    HorizontalDivider()
    LabKeyValueList(
        "Device" to "${device.deviceName} (#${device.deviceId})",
        "Model / Mfr" to "${device.model.ifBlank { "Unknown" }} • ${device.manufacturer.ifBlank { "Unknown" }}",
        "Version / Serial" to "${device.version.ifBlank { "N/A" }} • ${device.serialNumber.ifBlank { "N/A" }}",
        "Ops / Events" to "${device.supportedOperationsCount} ops • ${device.supportedEventsCount} events",
        monospace = true,
    )
    LabBooleanList(
        "USB Permission" to device.hasUsbPermission,
        "GET_DEVICE_INFO" to device.supportsGetDeviceInfo,
        "EVENT_OBJECT_ADDED" to device.supportsObjectAddedEvent,
        trueLabel = "Yes",
        falseLabel = "No",
    )
    device.storages.forEach { storage ->
        MtpStorageSection(storage = storage)
    }
}

/**
 * Renders an [MtpStorageSnapshot] partition and its sampled [MtpObjectSnapshot] entries.
 */
@Composable
private fun MtpStorageSection(storage: MtpStorageSnapshot) {
    LabKeyValueList(
        "MTP Storage #${storage.storageId}" to "${storage.description} (${storage.volumeIdentifier})",
        "Free / Max" to "${LabFormatters.formatBytes(storage.freeSpaceBytes)} / ${LabFormatters.formatBytes(storage.maxCapacityBytes)}",
        "Root Objects" to storage.objectCount.toString(),
        monospace = true,
    )
    storage.sampleObjects.forEach { obj ->
        MtpObjectRow(obj = obj)
    }
}

/**
 * Renders metadata for a single [MtpObjectSnapshot].
 */
@Composable
private fun MtpObjectRow(obj: MtpObjectSnapshot) {
    val created = LabFormatters.formatTimestamp(obj.dateCreatedSec * 1000L, withDate = true)
    val modified = LabFormatters.formatTimestamp(obj.dateModifiedSec * 1000L, withDate = true)
    LabKeyValueList(
        "Object #${obj.objectHandle} (st=${obj.storageId}, p=${obj.parentHandle})" to obj.name.ifBlank { "(unnamed)" },
        "Format / Size" to "0x${obj.format.toString(16)} (abs=${obj.isAbstractObject}) • ${LabFormatters.formatBytes(obj.compressedSizeBytes)}",
        "Prot / Thumb" to "status=${obj.protectionStatus} • thumb=${obj.hasThumbnail}",
        "Created / Modified" to "$created • $modified",
        monospace = true,
    )
}
