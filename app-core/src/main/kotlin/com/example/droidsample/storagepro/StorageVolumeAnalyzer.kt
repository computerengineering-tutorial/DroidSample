package com.example.droidsample.storagepro

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.StatFs
import android.os.storage.OnObbStateChangeListener
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Analyzes internal, external, and removable storage volumes using [StorageManager]
 * (API 24+ `storageVolumes`, API 26+ `getAllocatableBytes` / `getCacheQuotaBytes` /
 * `getCacheSizeBytes` / `openProxyFileDescriptor` / `isAllocationSupported` /
 * `isCacheBehaviorGroup` / `isCacheBehaviorTombstone`, API 29+ `isCheckpointSupported`,
 * API 30+ `getRecentStorageVolumes` / `registerStorageVolumeCallback`, API 31+
 * `getStorageVolumesIncludingSharedProfiles`), [Environment], and [StatFs].
 */
class StorageVolumeAnalyzer(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val storageManager: StorageManager? =
        appContext.getSystemService(StorageManager::class.java)

    private val _analysisState = MutableStateFlow(StorageAnalysisState())

    /** Observable [StorageAnalysisState] for UI binding. */
    val analysisState: StateFlow<StorageAnalysisState> = _analysisState.asStateFlow()

    private val _obbStatus = MutableStateFlow<ObbStatusSnapshot?>(null)

    /** Observable [ObbStatusSnapshot] for OBB expansion file mount operations. */
    val obbStatus: StateFlow<ObbStatusSnapshot?> = _obbStatus.asStateFlow()

    private val obbListener = object : OnObbStateChangeListener() {
        override fun onObbStateChange(path: String?, state: Int) {
            val targetPath = path ?: _obbStatus.value?.obbPath.orEmpty()
            val manager = storageManager
            val mounted = if (manager != null && targetPath.isNotBlank()) {
                runCatching { manager.isObbMounted(targetPath) }.getOrDefault(false)
            } else {
                false
            }
            val mountedPath = if (mounted && manager != null) {
                runCatching { manager.getMountedObbPath(targetPath) }.getOrNull()
            } else {
                null
            }
            val stateLabel = obbStateLabel(state)
            _obbStatus.value = ObbStatusSnapshot(
                obbPath = targetPath,
                isMounted = mounted,
                mountedPath = mountedPath,
                lastCallbackState = stateLabel,
                lastMessage = "OnObbStateChangeListener: $stateLabel ($state)",
            )
        }
    }

    /**
     * Inspects all mounted [StorageVolume]s, [Environment] flags, [StorageManager]
     * diagnostics, and internal/external [StatFs] snapshots, updating [analysisState].
     */
    suspend fun analyzeAll(): StorageAnalysisState = withContext(Dispatchers.IO) {
        _analysisState.value = _analysisState.value.copy(isLoading = true, errorMessage = null)

        val internalStat = inspectPath(appContext.filesDir).getOrNull()
        val externalDir = appContext.getExternalFilesDir(null)
        val externalStat = externalDir?.let { inspectPath(it).getOrNull() }
        val envFlags = collectEnvironmentFlags()

        val manager = storageManager
        if (manager == null) {
            val state = StorageAnalysisState(
                volumes = emptyList(),
                internalStatFs = internalStat,
                externalStatFs = externalStat,
                environmentFlags = envFlags,
                managerDiagnostics = null,
                isLoading = false,
                errorMessage = "StorageManager system service unavailable",
            )
            _analysisState.value = state
            return@withContext state
        }

        val diagnostics = collectManagerDiagnostics(manager)
        val reports = runCatching {
            val volumes = manager.storageVolumes
            if (volumes.isEmpty()) {
                listOf(manager.primaryStorageVolume)
            } else {
                volumes
            }.map { volume ->
                buildVolumeReport(manager, volume)
            }
        }.getOrElse { throwable ->
            val state = StorageAnalysisState(
                volumes = emptyList(),
                internalStatFs = internalStat,
                externalStatFs = externalStat,
                environmentFlags = envFlags,
                managerDiagnostics = diagnostics,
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
            environmentFlags = envFlags,
            managerDiagnostics = diagnostics,
            isLoading = false,
            errorMessage = null,
        )
        _analysisState.value = state
        state
    }

    /**
     * Collects [StatFs] metrics for [path] using `*Long()` and `*Bytes()` APIs.
     */
    fun inspectPath(path: File): Result<StatFsSnapshot> = runCatching {
        val statFs = StatFs(path.absolutePath)
        statFs.restat(path.absolutePath)
        StatFsSnapshot(
            path = path.absolutePath,
            totalBytes = statFs.totalBytes,
            availableBytes = statFs.availableBytes,
            freeBytes = statFs.freeBytes,
            blockSizeLong = statFs.blockSizeLong,
            blockCountLong = statFs.blockCountLong,
            availableBlocksLong = statFs.availableBlocksLong,
            freeBlocksLong = statFs.freeBlocksLong,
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

    /**
     * Returns a [PendingIntent] for [StorageManager.getManageSpaceActivityIntent] (API 30+),
     * or `null` if unavailable.
     */
    fun createManageSpacePendingIntent(): PendingIntent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val manager = storageManager ?: return null
        return runCatching {
            createManageSpacePendingIntentApi30(manager)
        }.getOrNull()
    }

    /**
     * Builds an [Intent] to open the primary [StorageVolume] in SAF via
     * [StorageVolume.createOpenDocumentTreeIntent] (API 29+).
     */
    fun createPrimaryVolumeTreeIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val manager = storageManager ?: return null
        return runCatching {
            createOpenDocumentTreeIntentApi29(manager.primaryStorageVolume)
        }.getOrNull()
    }

    /**
     * Runs a temporary file allocation check using [StorageManager.isAllocationSupported]
     * and [StorageManager.allocateBytes] (API 26+) inside `cacheDir`, cleaning up immediately.
     */
    suspend fun testAllocateBytes(requestedBytes: Long = 4096L): Result<String> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return@withContext Result.failure(UnsupportedOperationException("allocateBytes requires API 26+"))
        }
        val manager = storageManager
            ?: return@withContext Result.failure(IllegalStateException("StorageManager unavailable"))
        allocateBytesApi26(manager, requestedBytes)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun allocateBytesApi26(manager: StorageManager, requestedBytes: Long): Result<String> = runCatching {
        val tempFile = File.createTempFile("droidsample_alloc_", ".tmp", appContext.cacheDir)
        try {
            FileOutputStream(tempFile).use { fos ->
                val supported = manager.isAllocationSupported(fos.fd)
                if (supported) {
                    manager.allocateBytes(fos.fd, requestedBytes)
                    "Allocated $requestedBytes B via FileDescriptor"
                } else {
                    "isAllocationSupported returned false for cacheDir FD"
                }
            }
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Queries [StorageManager.isObbMounted] and [StorageManager.getMountedObbPath] for [obbPath],
     * updating [obbStatus].
     */
    fun refreshObbStatus(obbPath: String): ObbStatusSnapshot {
        val manager = storageManager
        val mounted = if (manager != null && obbPath.isNotBlank()) {
            runCatching { manager.isObbMounted(obbPath) }.getOrDefault(false)
        } else {
            false
        }
        val mountedPath = if (manager != null && mounted) {
            runCatching { manager.getMountedObbPath(obbPath) }.getOrNull()
        } else {
            null
        }
        val snapshot = ObbStatusSnapshot(
            obbPath = obbPath,
            isMounted = mounted,
            mountedPath = mountedPath,
            lastCallbackState = _obbStatus.value?.lastCallbackState ?: "Queried",
            lastMessage = if (manager == null) {
                "StorageManager unavailable"
            } else if (mounted) {
                "OBB mounted at ${mountedPath ?: "unknown"}"
            } else {
                "OBB is not mounted"
            },
        )
        _obbStatus.value = snapshot
        return snapshot
    }

    /**
     * Enqueues mounting of the `.obb` expansion file at [obbPath] via [StorageManager.mountObb].
     */
    fun mountObb(obbPath: String, key: String? = null): Result<String> = runCatching {
        val manager = storageManager ?: error("StorageManager unavailable")
        require(obbPath.isNotBlank()) { "OBB path cannot be blank" }
        val enqueued = manager.mountObb(obbPath, key?.takeIf { it.isNotBlank() }, obbListener)
        val snapshot = refreshObbStatus(obbPath).copy(
            lastMessage = if (enqueued) "mountObb enqueued for $obbPath" else "mountObb returned false for $obbPath",
        )
        _obbStatus.value = snapshot
        snapshot.lastMessage
    }.onFailure { err ->
        _obbStatus.value = ObbStatusSnapshot(
            obbPath = obbPath,
            isMounted = false,
            mountedPath = null,
            lastCallbackState = "Error",
            lastMessage = "mountObb failed: ${err.message ?: err.javaClass.simpleName}",
        )
    }

    /**
     * Enqueues unmounting of the `.obb` expansion file at [obbPath] via [StorageManager.unmountObb].
     */
    fun unmountObb(obbPath: String, force: Boolean = false): Result<String> = runCatching {
        val manager = storageManager ?: error("StorageManager unavailable")
        require(obbPath.isNotBlank()) { "OBB path cannot be blank" }
        val enqueued = manager.unmountObb(obbPath, force, obbListener)
        val snapshot = refreshObbStatus(obbPath).copy(
            lastMessage = if (enqueued) "unmountObb enqueued for $obbPath" else "unmountObb returned false for $obbPath",
        )
        _obbStatus.value = snapshot
        snapshot.lastMessage
    }.onFailure { err ->
        _obbStatus.value = ObbStatusSnapshot(
            obbPath = obbPath,
            isMounted = false,
            mountedPath = null,
            lastCallbackState = "Error",
            lastMessage = "unmountObb failed: ${err.message ?: err.javaClass.simpleName}",
        )
    }

    private fun obbStateLabel(state: Int): String = when (state) {
        OnObbStateChangeListener.MOUNTED -> "MOUNTED"
        OnObbStateChangeListener.UNMOUNTED -> "UNMOUNTED"
        OnObbStateChangeListener.ERROR_ALREADY_MOUNTED -> "ERROR_ALREADY_MOUNTED"
        OnObbStateChangeListener.ERROR_COULD_NOT_MOUNT -> "ERROR_COULD_NOT_MOUNT"
        OnObbStateChangeListener.ERROR_COULD_NOT_UNMOUNT -> "ERROR_COULD_NOT_UNMOUNT"
        OnObbStateChangeListener.ERROR_INTERNAL -> "ERROR_INTERNAL"
        OnObbStateChangeListener.ERROR_NOT_MOUNTED -> "ERROR_NOT_MOUNTED"
        OnObbStateChangeListener.ERROR_PERMISSION_DENIED -> "ERROR_PERMISSION_DENIED"
        else -> "STATE_$state"
    }

    private fun collectEnvironmentFlags(): EnvironmentFlagsSnapshot = EnvironmentFlagsSnapshot(
        externalStorageState = Environment.getExternalStorageState(),
        isExternalStorageEmulated = Environment.isExternalStorageEmulated(),
        isExternalStorageRemovable = Environment.isExternalStorageRemovable(),
        isExternalStorageLegacy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { Environment.isExternalStorageLegacy() }.getOrNull()
        } else {
            null
        },
        isExternalStorageManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrNull()
        } else {
            null
        },
        storageDirectoryPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.getStorageDirectory().absolutePath }.getOrNull()
        } else {
            null
        },
        dataDirectoryPath = Environment.getDataDirectory().absolutePath,
        rootDirectoryPath = Environment.getRootDirectory().absolutePath,
    )

    private fun collectManagerDiagnostics(manager: StorageManager): StorageManagerDiagnostics {
        val checkpointSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { manager.isCheckpointSupported }.getOrNull()
        } else {
            null
        }
        val isEncrypted = runCatching { manager.isEncrypted(appContext.filesDir) }.getOrDefault(false)

        val cacheGroup: Boolean?
        val cacheTombstone: Boolean?
        val cacheSize: Long?
        val allocSupported: Boolean?
        val proxyBytes: Int?
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            cacheGroup = probeCacheBehaviorGroupApi26(manager)
            cacheTombstone = probeCacheBehaviorTombstoneApi26(manager)
            cacheSize = runCatching { manager.getCacheSizeBytes(StorageManager.UUID_DEFAULT) }.getOrNull()
            allocSupported = probeAllocationSupportedApi26(manager)
            proxyBytes = runProxyFdLoopbackTestApi26(manager)
        } else {
            cacheGroup = null
            cacheTombstone = null
            cacheSize = null
            allocSupported = null
            proxyBytes = null
        }

        val recentCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { manager.recentStorageVolumes.size }.getOrDefault(0)
        } else {
            0
        }
        val sharedProfileCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { manager.storageVolumesIncludingSharedProfiles.size }.getOrDefault(0)
        } else {
            0
        }
        val callbackStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            probeStorageVolumeCallbackApi30(manager)
        } else {
            "API 30+ required"
        }

        return StorageManagerDiagnostics(
            isCheckpointSupported = checkpointSupported,
            isAppFilesEncrypted = isEncrypted,
            isCacheBehaviorGroup = cacheGroup,
            isCacheBehaviorTombstone = cacheTombstone,
            cacheSizeBytes = cacheSize,
            isAllocationSupported = allocSupported,
            recentVolumeCount = recentCount,
            sharedProfileVolumeCount = sharedProfileCount,
            proxyFdLoopbackBytes = proxyBytes,
            volumeCallbackStatus = callbackStatus,
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun probeCacheBehaviorGroupApi26(manager: StorageManager): Boolean? = runCatching {
        val probeDir = File(appContext.cacheDir, "behavior_probe").apply { mkdirs() }
        manager.setCacheBehaviorGroup(probeDir, false)
        manager.isCacheBehaviorGroup(probeDir)
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.O)
    private fun probeCacheBehaviorTombstoneApi26(manager: StorageManager): Boolean? = runCatching {
        val probeDir = File(appContext.cacheDir, "behavior_probe").apply { mkdirs() }
        manager.setCacheBehaviorTombstone(probeDir, false)
        manager.isCacheBehaviorTombstone(probeDir)
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.O)
    private fun probeAllocationSupportedApi26(manager: StorageManager): Boolean? = runCatching {
        val tempFile = File.createTempFile("droidsample_probe_", ".tmp", appContext.cacheDir)
        try {
            FileOutputStream(tempFile).use { fos -> manager.isAllocationSupported(fos.fd) }
        } finally {
            tempFile.delete()
        }
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.O)
    private fun runProxyFdLoopbackTestApi26(manager: StorageManager): Int? = runCatching {
        val payload = "DroidSampleProxyFD".toByteArray()
        val thread = HandlerThread("ProxyFdLoopback").apply { start() }
        try {
            val handler = Handler(thread.looper)
            val callback = object : ProxyFileDescriptorCallback() {
                override fun onGetSize(): Long = payload.size.toLong()
                override fun onRead(offset: Long, size: Int, data: ByteArray): Int {
                    if (offset >= payload.size) return 0
                    val avail = minOf(size, payload.size - offset.toInt())
                    System.arraycopy(payload, offset.toInt(), data, 0, avail)
                    return avail
                }

                override fun onRelease() = Unit
            }
            manager.openProxyFileDescriptor(
                ParcelFileDescriptor.MODE_READ_ONLY,
                callback,
                handler,
            ).use { pfd ->
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                    input.readBytes().size
                }
            }
        } finally {
            thread.quitSafely()
        }
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.R)
    private fun probeStorageVolumeCallbackApi30(manager: StorageManager): String = runCatching {
        val callback = object : StorageManager.StorageVolumeCallback() {
            override fun onStateChanged(volume: StorageVolume) = Unit
        }
        manager.registerStorageVolumeCallback(appContext.mainExecutor, callback)
        manager.unregisterStorageVolumeCallback(callback)
        "Registered & verified"
    }.getOrElse { err -> "Failed: ${err.javaClass.simpleName}" }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun createOpenDocumentTreeIntentApi29(volume: StorageVolume): Intent =
        volume.createOpenDocumentTreeIntent()

    @RequiresApi(Build.VERSION_CODES.R)
    private fun createManageSpacePendingIntentApi30(manager: StorageManager): PendingIntent? =
        manager.getManageSpaceActivityIntent(appContext.packageName, 0)

    private fun buildVolumeReport(
        manager: StorageManager,
        volume: StorageVolume,
    ): StorageVolumeReport {
        val uuidString = volume.uuid
        val description = volume.getDescription(appContext).orEmpty()
        val isPrimary = volume.isPrimary
        val isRemovable = volume.isRemovable
        val isEmulated = volume.isEmulated
        val volumeState = volume.state

        val mountDir = resolveVolumeDirectory(volume, isPrimary)
        val statFs = mountDir?.let { inspectPath(it).getOrNull() }
        mountDir?.let { runCatching { manager.getStorageVolume(it) } }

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

        val mediaStoreName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { volume.mediaStoreVolumeName }.getOrNull()
        } else {
            null
        }

        val volumeStorageUuid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { volume.storageUuid?.toString() }.getOrNull()
        } else {
            null
        }

        val hasOwner = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { volume.owner }.isSuccess
        } else {
            false
        }

        return StorageVolumeReport(
            uuid = uuidString,
            description = description,
            isPrimary = isPrimary,
            isRemovable = isRemovable,
            isEmulated = isEmulated,
            totalBytes = statFs?.totalBytes ?: 0L,
            availableBytes = statFs?.availableBytes ?: 0L,
            appCacheQuotaBytes = cacheQuotaBytes,
            freeBytes = statFs?.freeBytes ?: 0L,
            blockSizeLong = statFs?.blockSizeLong ?: 0L,
            allocatableBytes = allocatableBytes,
            state = volumeState,
            mountPath = mountDir?.absolutePath,
            mediaStoreVolumeName = mediaStoreName,
            storageUuid = volumeStorageUuid,
            hasOwner = hasOwner,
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
