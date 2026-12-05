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
    data class Success(val uri: Uri) : MediaMutationResult

    data class RecoverableSecurityRequired(
        val uri: Uri,
        val intentSender: IntentSender,
        val message: String?,
    ) : MediaMutationResult

    data class Failure(
        val error: String,
        val throwable: Throwable? = null,
    ) : MediaMutationResult
}

/**
 * Immutable representation of a document or directory inside a Storage Access Framework (SAF) tree.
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
 * Persisted SAF URI permission granted to this application.
 */
data class PersistedTreePermission(
    val uri: Uri,
    val isReadPermission: Boolean,
    val isWritePermission: Boolean,
    val persistedTimeMs: Long,
)

/**
 * Low-level [android.os.StatFs] metrics for a filesystem path.
 */
data class StatFsSnapshot(
    val path: String,
    val totalBytes: Long,
    val availableBytes: Long,
    val freeBytes: Long,
    val blockSizeLong: Long,
)

/**
 * Combined [android.os.storage.StorageVolume], [android.os.storage.StorageManager],
 * and [android.os.StatFs] report for a storage volume.
 */
data class StorageVolumeReport(
    val uuid: String?,
    val description: String,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val totalBytes: Long,
    val availableBytes: Long,
    val appCacheQuotaBytes: Long?,
    val freeBytes: Long = 0L,
    val blockSizeLong: Long = 0L,
    val allocatableBytes: Long? = null,
    val state: String = "",
    val mountPath: String? = null,
)

/**
 * Observable state emitted by [StorageVolumeAnalyzer] for UI binding.
 */
data class StorageAnalysisState(
    val volumes: List<StorageVolumeReport> = emptyList(),
    val internalStatFs: StatFsSnapshot? = null,
    val externalStatFs: StatFsSnapshot? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)
