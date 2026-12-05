package com.example.droidsample.storagepro

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Analyzes internal, external, and removable storage volumes using [StorageManager]
 * (API 24+ `storageVolumes`, API 26+ `getAllocatableBytes` / `getCacheQuotaBytes`,
 * API 25+ `ACTION_MANAGE_STORAGE`) and [StatFs] (`totalBytes`, `availableBytes`,
 * `freeBytes`, `blockSizeLong`).
 */
class StorageVolumeAnalyzer(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val storageManager: StorageManager? =
        appContext.getSystemService(StorageManager::class.java)

    private val _analysisState = MutableStateFlow(StorageAnalysisState())
    val analysisState: StateFlow<StorageAnalysisState> = _analysisState.asStateFlow()

    /**
     * Inspects all mounted [StorageVolume]s plus internal and primary external [StatFs]
     * snapshots, updating [analysisState].
     */
    suspend fun analyzeAll(): StorageAnalysisState = withContext(Dispatchers.IO) {
        _analysisState.value = _analysisState.value.copy(isLoading = true, errorMessage = null)

        val internalStat = inspectPath(appContext.filesDir).getOrNull()
        val externalDir = appContext.getExternalFilesDir(null)
        val externalStat = externalDir?.let { inspectPath(it).getOrNull() }

        val manager = storageManager
        if (manager == null) {
            val state = StorageAnalysisState(
                volumes = emptyList(),
                internalStatFs = internalStat,
                externalStatFs = externalStat,
                isLoading = false,
                errorMessage = "StorageManager system service unavailable",
            )
            _analysisState.value = state
            return@withContext state
        }

        val reports = runCatching {
            manager.storageVolumes.map { volume ->
                buildVolumeReport(manager, volume)
            }
        }.getOrElse { throwable ->
            val state = StorageAnalysisState(
                volumes = emptyList(),
                internalStatFs = internalStat,
                externalStatFs = externalStat,
                isLoading = false,
                errorMessage = throwable.message ?: "Failed to query storage volumes",
            )
            _analysisState.value = state
            return@withContext state
        }

        val state = StorageAnalysisState(
            volumes = reports,
            internalStatFs = internalStat,
            externalStatFs = externalStat,
            isLoading = false,
            errorMessage = null,
        )
        _analysisState.value = state
        state
    }

    /**
     * Collects [StatFs] metrics for [path].
     */
    fun inspectPath(path: File): Result<StatFsSnapshot> = runCatching {
        val statFs = StatFs(path.absolutePath)
        StatFsSnapshot(
            path = path.absolutePath,
            totalBytes = statFs.totalBytes,
            availableBytes = statFs.availableBytes,
            freeBytes = statFs.freeBytes,
            blockSizeLong = statFs.blockSizeLong,
        )
    }

    /**
     * Builds an [Intent] for [StorageManager.ACTION_MANAGE_STORAGE] (API 25+),
     * or returns `null` on API 24 where the action does not exist.
     */
    fun createManageStorageIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            return null
        }
        return Intent(StorageManager.ACTION_MANAGE_STORAGE)
    }

    private fun buildVolumeReport(
        manager: StorageManager,
        volume: StorageVolume,
    ): StorageVolumeReport {
        val uuidString = volume.uuid
        val description = volume.getDescription(appContext).orEmpty()
        val isPrimary = volume.isPrimary
        val isRemovable = volume.isRemovable
        val volumeState = volume.state

        val mountDir = resolveVolumeDirectory(volume, isPrimary)
        val statFs = mountDir?.let { inspectPath(it).getOrNull() }

        val storageUuid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            resolveStorageUuidApi26(manager, uuidString, isPrimary, mountDir)
        } else {
            null
        }

        val cacheQuotaBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && storageUuid != null) {
            getCacheQuotaBytesApi26(manager, storageUuid)
        } else {
            null
        }

        val allocatableBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && storageUuid != null) {
            getAllocatableBytesApi26(manager, storageUuid)
        } else {
            null
        }

        return StorageVolumeReport(
            uuid = uuidString,
            description = description,
            isPrimary = isPrimary,
            isRemovable = isRemovable,
            totalBytes = statFs?.totalBytes ?: 0L,
            availableBytes = statFs?.availableBytes ?: 0L,
            appCacheQuotaBytes = cacheQuotaBytes,
            freeBytes = statFs?.freeBytes ?: 0L,
            blockSizeLong = statFs?.blockSizeLong ?: 0L,
            allocatableBytes = allocatableBytes,
            state = volumeState,
            mountPath = mountDir?.absolutePath,
        )
    }

    private fun resolveVolumeDirectory(volume: StorageVolume, isPrimary: Boolean): File? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            volume.directory?.let { return it }
        }
        if (isPrimary) {
            return appContext.getExternalFilesDir(null) ?: Environment.getDataDirectory()
        }
        return null
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun resolveStorageUuidApi26(
        manager: StorageManager,
        uuidString: String?,
        isPrimary: Boolean,
        mountDir: File?,
    ): UUID? {
        if (uuidString != null) {
            runCatching { UUID.fromString(uuidString) }.getOrNull()?.let { return it }
        }
        if (isPrimary) {
            return StorageManager.UUID_DEFAULT
        }
        if (mountDir != null) {
            return runCatching { manager.getUuidForPath(mountDir) }.getOrNull()
        }
        return null
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun getCacheQuotaBytesApi26(
        manager: StorageManager,
        uuid: UUID,
    ): Long? = runCatching {
        manager.getCacheQuotaBytes(uuid)
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.O)
    private fun getAllocatableBytesApi26(
        manager: StorageManager,
        uuid: UUID,
    ): Long? = runCatching {
        manager.getAllocatableBytes(uuid)
    }.getOrNull()
}
