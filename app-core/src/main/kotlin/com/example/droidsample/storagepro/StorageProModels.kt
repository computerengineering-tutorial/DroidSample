package com.example.droidsample.storagepro

import android.content.IntentSender
import android.net.Uri

/**
 * Supported MediaStore collections queried by [MediaStoreCrudEngine].
 */
enum class MediaCollection {
    IMAGES,
    VIDEO,
    AUDIO,
    DOWNLOADS,
}

/**
 * Immutable snapshot of a single MediaStore item.
 *
 * @property id Unique MediaStore row `_ID`.
 * @property contentUri Resolved content [Uri] for the item.
 * @property displayName User-visible file name.
 * @property mimeType MIME type string.
 * @property sizeBytes Size in bytes.
 * @property dateModifiedSec Last modification timestamp in epoch seconds.
 * @property relativePath Scoped-storage relative path (API 29+).
 * @property isPending Whether the item is currently marked `IS_PENDING` (API 29+).
 * @property isTrashed Whether the item is currently in the trash (API 30+).
 */
data class MediaItemEntry(
    val id: Long,
    val contentUri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val relativePath: String?,
    val isPending: Boolean,
    val isTrashed: Boolean,
)

/**
 * Result of a MediaStore write, update, or delete operation that may require user consent.
 */
sealed interface MediaMutationResult {
    /**
     * Mutation succeeded for [uri].
     *
     * @property uri Target item [Uri].
     */
    data class Success(val uri: Uri) : MediaMutationResult

    /**
     * Mutation requires user consent via [intentSender] (e.g. [android.app.RecoverableSecurityException]).
     *
     * @property uri Target item [Uri].
     * @property intentSender System consent [IntentSender].
     * @property message Optional system prompt message.
     */
    data class RecoverableSecurityRequired(
        val uri: Uri,
        val intentSender: IntentSender,
        val message: String?,
    ) : MediaMutationResult

    /**
     * Mutation failed with [error] and optional [throwable].
     *
     * @property error Human-readable error message.
     * @property throwable Optional underlying exception.
     */
    data class Failure(
        val error: String,
        val throwable: Throwable? = null,
    ) : MediaMutationResult
}

/**
 * Immutable representation of a document or directory inside a Storage Access Framework (SAF) tree.
 *
 * @property uri Document [Uri] within the tree.
 * @property name Display name of the document.
 * @property mimeType Document MIME type.
 * @property isDirectory Whether this node represents a directory.
 * @property sizeBytes File size in bytes.
 * @property lastModifiedMs Last modified timestamp in epoch milliseconds.
 */
data class SafDocumentNode(
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

/**
 * Detailed SAF document inspection results from [android.provider.DocumentsContract].
 *
 * @property documentUri Target document [Uri].
 * @property isTreeUri Whether [android.provider.DocumentsContract.isTreeUri] returns true.
 * @property isDocumentUri Whether [android.provider.DocumentsContract.isDocumentUri] returns true.
 * @property rootId Root identifier returned by `findDocumentPath` (API 26+), if available.
 * @property pathSegments Path segments returned by `findDocumentPath` (API 26+).
 * @property metadataKeys Keys present in `getDocumentMetadata` (API 29+) bundle.
 * @property hasThumbnail Whether `getDocumentThumbnail` returned a bitmap.
 * @property thumbnailWidth Width of the decoded thumbnail in pixels.
 * @property thumbnailHeight Height of the decoded thumbnail in pixels.
 */
data class SafDocumentDetails(
    val documentUri: Uri,
    val isTreeUri: Boolean,
    val isDocumentUri: Boolean,
    val rootId: String?,
    val pathSegments: List<String>,
    val metadataKeys: List<String>,
    val hasThumbnail: Boolean,
    val thumbnailWidth: Int,
    val thumbnailHeight: Int,
)

/**
 * Persisted SAF URI permission granted to this application.
 *
 * @property uri Persisted tree [Uri].
 * @property isReadPermission Whether read access is granted.
 * @property isWritePermission Whether write access is granted.
 * @property persistedTimeMs Timestamp when the permission was persisted.
 */
data class PersistedTreePermission(
    val uri: Uri,
    val isReadPermission: Boolean,
    val isWritePermission: Boolean,
    val persistedTimeMs: Long,
)

/**
 * Low-level [android.os.StatFs] metrics for a filesystem path.
 *
 * @property path Inspected filesystem path.
 * @property totalBytes Total capacity in bytes.
 * @property availableBytes Bytes available to non-privileged apps.
 * @property freeBytes Total free bytes including reserved blocks.
 * @property blockSizeLong Filesystem block size in bytes.
 * @property blockCountLong Total number of blocks on the filesystem.
 * @property availableBlocksLong Number of blocks available to apps.
 * @property freeBlocksLong Total number of free blocks.
 */
data class StatFsSnapshot(
    val path: String,
    val totalBytes: Long,
    val availableBytes: Long,
    val freeBytes: Long,
    val blockSizeLong: Long,
    val blockCountLong: Long = 0L,
    val availableBlocksLong: Long = 0L,
    val freeBlocksLong: Long = 0L,
)

/**
 * Snapshot of [android.os.Environment] storage flags and system directories.
 *
 * @property externalStorageState Current state from [android.os.Environment.getExternalStorageState].
 * @property isExternalStorageEmulated Whether primary external storage is emulated.
 * @property isExternalStorageRemovable Whether primary external storage is removable.
 * @property isExternalStorageLegacy Whether app is running in legacy storage mode (API 29+).
 * @property isExternalStorageManager Whether app holds all-files access (API 30+).
 * @property storageDirectoryPath Path from [android.os.Environment.getStorageDirectory] (API 30+).
 * @property dataDirectoryPath Path from [android.os.Environment.getDataDirectory].
 * @property rootDirectoryPath Path from [android.os.Environment.getRootDirectory].
 */
data class EnvironmentFlagsSnapshot(
    val externalStorageState: String,
    val isExternalStorageEmulated: Boolean,
    val isExternalStorageRemovable: Boolean,
    val isExternalStorageLegacy: Boolean?,
    val isExternalStorageManager: Boolean?,
    val storageDirectoryPath: String?,
    val dataDirectoryPath: String,
    val rootDirectoryPath: String,
)

/**
 * Diagnostics collected from [android.os.storage.StorageManager] APIs.
 *
 * @property isCheckpointSupported Whether filesystem checkpointing is supported (API 29+).
 * @property isAppFilesEncrypted Whether `filesDir` is on encrypted storage.
 * @property isCacheBehaviorGroup Whether cache dir uses group behavior (API 26+).
 * @property isCacheBehaviorTombstone Whether cache dir uses tombstone behavior (API 26+).
 * @property cacheSizeBytes Current app cache size on default volume (API 26+).
 * @property isAllocationSupported Whether `allocateBytes` is supported on app cache FD (API 26+).
 * @property recentVolumeCount Number of recent volumes (API 30+).
 * @property sharedProfileVolumeCount Number of volumes including shared profiles (API 31+).
 * @property proxyFdLoopbackBytes Bytes read from `openProxyFileDescriptor` loopback test (API 26+).
 * @property volumeCallbackStatus Status of `StorageVolumeCallback` registration (API 30+).
 */
data class StorageManagerDiagnostics(
    val isCheckpointSupported: Boolean?,
    val isAppFilesEncrypted: Boolean,
    val isCacheBehaviorGroup: Boolean?,
    val isCacheBehaviorTombstone: Boolean?,
    val cacheSizeBytes: Long?,
    val isAllocationSupported: Boolean?,
    val recentVolumeCount: Int,
    val sharedProfileVolumeCount: Int,
    val proxyFdLoopbackBytes: Int?,
    val volumeCallbackStatus: String,
)

/**
 * Combined [android.os.storage.StorageVolume], [android.os.storage.StorageManager],
 * and [android.os.StatFs] report for a storage volume.
 *
 * @property uuid Volume UUID string, if available.
 * @property description Localized volume description.
 * @property isPrimary Whether this is the primary shared storage volume.
 * @property isRemovable Whether the volume is physically removable.
 * @property isEmulated Whether the volume is emulated.
 * @property totalBytes Total capacity in bytes.
 * @property availableBytes Available bytes for apps.
 * @property appCacheQuotaBytes App cache quota in bytes (API 26+).
 * @property freeBytes Free bytes reported by [android.os.StatFs].
 * @property blockSizeLong Filesystem block size in bytes.
 * @property allocatableBytes Allocatable bytes via `StorageManager.getAllocatableBytes` (API 26+).
 * @property state Mount state string.
 * @property mountPath Resolved mount directory path, if available.
 * @property mediaStoreVolumeName MediaStore volume name (API 30+).
 * @property storageUuid Volume [java.util.UUID] string (API 31+).
 * @property hasOwner Whether a `UserHandle` owner is reported (API 31+).
 */
data class StorageVolumeReport(
    val uuid: String?,
    val description: String,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val isEmulated: Boolean = false,
    val totalBytes: Long,
    val availableBytes: Long,
    val appCacheQuotaBytes: Long?,
    val freeBytes: Long = 0L,
    val blockSizeLong: Long = 0L,
    val allocatableBytes: Long? = null,
    val state: String = "",
    val mountPath: String? = null,
    val mediaStoreVolumeName: String? = null,
    val storageUuid: String? = null,
    val hasOwner: Boolean = false,
)

/**
 * Observable state emitted by [StorageVolumeAnalyzer] for UI binding.
 *
 * @property volumes List of analyzed storage volume reports.
 * @property internalStatFs StatFs snapshot for app internal `filesDir`.
 * @property externalStatFs StatFs snapshot for app external files directory.
 * @property environmentFlags Environment flags and directory paths.
 * @property managerDiagnostics StorageManager capability and quota diagnostics.
 * @property isLoading Whether analysis is currently running.
 * @property errorMessage Optional error message if analysis failed.
 */
data class StorageAnalysisState(
    val volumes: List<StorageVolumeReport> = emptyList(),
    val internalStatFs: StatFsSnapshot? = null,
    val externalStatFs: StatFsSnapshot? = null,
    val environmentFlags: EnvironmentFlagsSnapshot? = null,
    val managerDiagnostics: StorageManagerDiagnostics? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * MediaStore platform capabilities and volume metadata.
 *
 * @property version Overall MediaStore version string.
 * @property collectionVersion Version string for the external primary volume.
 * @property generation Current MediaStore generation counter (API 30+).
 * @property externalVolumes Available external volume names (API 29+).
 * @property recentExternalVolumes Recently mounted external volume names (API 30+).
 * @property canManageMedia Whether app holds `MANAGE_MEDIA` capability (API 31+).
 * @property pickImagesMaxLimit Maximum Photo Picker selection limit (API 33+).
 */
data class MediaStoreCapabilities(
    val version: String,
    val collectionVersion: String?,
    val generation: Long?,
    val externalVolumes: List<String>,
    val recentExternalVolumes: List<String>,
    val canManageMedia: Boolean?,
    val pickImagesMaxLimit: Int?,
)

/**
 * Snapshot of an MTP storage partition exposed by [android.mtp.MtpStorageInfo].
 *
 * @property storageId MTP storage identifier.
 * @property description Storage partition description.
 * @property volumeIdentifier Volume identifier string.
 * @property maxCapacityBytes Maximum capacity in bytes.
 * @property freeSpaceBytes Free space in bytes.
 * @property objectCount Number of objects in root handle.
 * @property sampleObjects Sample objects enumerated from this storage.
 */
data class MtpStorageSnapshot(
    val storageId: Int,
    val description: String,
    val volumeIdentifier: String,
    val maxCapacityBytes: Long,
    val freeSpaceBytes: Long,
    val objectCount: Int,
    val sampleObjects: List<MtpObjectSnapshot>,
)

/**
 * Snapshot of an MTP object exposed by [android.mtp.MtpObjectInfo].
 *
 * @property objectHandle Unique MTP object handle.
 * @property storageId Parent storage identifier.
 * @property name Object filename.
 * @property format MTP format code.
 * @property isAbstractObject Whether [android.mtp.MtpConstants.isAbstractObject] is true.
 * @property compressedSizeBytes Object size in bytes.
 * @property dateCreatedSec Creation timestamp.
 * @property dateModifiedSec Modification timestamp.
 * @property protectionStatus MTP protection status code.
 * @property parentHandle Parent object handle.
 * @property hasThumbnail Whether a thumbnail byte array was retrieved.
 */
data class MtpObjectSnapshot(
    val objectHandle: Int,
    val storageId: Int,
    val name: String,
    val format: Int,
    val isAbstractObject: Boolean,
    val compressedSizeBytes: Long,
    val dateCreatedSec: Long,
    val dateModifiedSec: Long,
    val protectionStatus: Int,
    val parentHandle: Int,
    val hasThumbnail: Boolean,
)

/**
 * Snapshot of an attached USB/MTP device inspected via [android.mtp.MtpDevice].
 *
 * @property deviceId USB device ID.
 * @property deviceName USB device path/name.
 * @property hasUsbPermission Whether USB host permission is granted for this device.
 * @property manufacturer Manufacturer string from [android.mtp.MtpDeviceInfo].
 * @property model Model string from [android.mtp.MtpDeviceInfo].
 * @property version Firmware version from [android.mtp.MtpDeviceInfo].
 * @property serialNumber Serial number from [android.mtp.MtpDeviceInfo].
 * @property supportsGetDeviceInfo Whether `OPERATION_GET_DEVICE_INFO` is supported.
 * @property supportsObjectAddedEvent Whether `EVENT_OBJECT_ADDED` is supported.
 * @property supportedOperationsCount Count of supported MTP operations.
 * @property supportedEventsCount Count of supported MTP events.
 * @property storages Enumerated MTP storage partitions.
 */
data class MtpDeviceSnapshot(
    val deviceId: Int,
    val deviceName: String,
    val hasUsbPermission: Boolean,
    val manufacturer: String,
    val model: String,
    val version: String,
    val serialNumber: String,
    val supportsGetDeviceInfo: Boolean,
    val supportsObjectAddedEvent: Boolean,
    val supportedOperationsCount: Int,
    val supportedEventsCount: Int,
    val storages: List<MtpStorageSnapshot>,
)

/**
 * Observable state emitted by [MtpStorageInspector].
 *
 * @property devices List of detected USB/MTP devices.
 * @property isScanning Whether an MTP scan is currently active.
 * @property statusMessage Human-readable scan or event status.
 */
data class MtpInspectionState(
    val devices: List<MtpDeviceSnapshot> = emptyList(),
    val isScanning: Boolean = false,
    val statusMessage: String = "Tap Scan MTP to enumerate attached USB MTP devices.",
)

/**
 * Diagnostic report from [android.content.ContentResolver] URI resolution, unstable provider
 * client acquisition, and [android.provider.MediaStore] file descriptor probes.
 *
 * @property sourceUri The input media [Uri] that was probed.
 * @property canonicalUri Result of `ContentResolver.canonicalize`, or null if unsupported.
 * @property uncanonicalizedUri Result of `ContentResolver.uncanonicalize`, or null.
 * @property refreshSupported Result of `ContentResolver.refresh` (API 26+), or null on older APIs.
 * @property unstableClientAcquired Whether `acquireUnstableContentProviderClient` succeeded.
 * @property openFdSizeBytes `statSize` via `MediaStore.openFileDescriptor` (API 36+) or `ContentResolver`.
 * @property originalFormatFdBytes `statSize` from `MediaStore.getOriginalMediaFormatFileDescriptor` (API 31+), or null.
 * @property typedAssetLength Length reported by `MediaStore.openTypedAssetFileDescriptor` (API 36+) or `ContentResolver`.
 * @property diagnosticNote Summary or error note from the probe.
 */
data class ContentResolverMediaReport(
    val sourceUri: Uri,
    val canonicalUri: Uri?,
    val uncanonicalizedUri: Uri?,
    val refreshSupported: Boolean?,
    val unstableClientAcquired: Boolean,
    val openFdSizeBytes: Long?,
    val originalFormatFdBytes: Long?,
    val typedAssetLength: Long?,
    val diagnosticNote: String,
)

/**
 * Snapshot of [android.os.storage.StorageManager] OBB expansion file mount state.
 *
 * @property obbPath Filesystem path of the target `.obb` file.
 * @property isMounted Whether `StorageManager.isObbMounted` reports the OBB as mounted.
 * @property mountedPath Resolved mount path from `StorageManager.getMountedObbPath`, if mounted.
 * @property lastCallbackState Last state label received from `OnObbStateChangeListener`.
 * @property lastMessage Human-readable status or error message from the last OBB operation.
 */
data class ObbStatusSnapshot(
    val obbPath: String,
    val isMounted: Boolean,
    val mountedPath: String?,
    val lastCallbackState: String,
    val lastMessage: String,
)
