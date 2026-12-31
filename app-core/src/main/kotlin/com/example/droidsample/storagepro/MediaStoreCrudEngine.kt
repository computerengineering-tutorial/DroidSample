package com.example.droidsample.storagepro

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Provides MediaStore CRUD operations, pending-item atomic writes,
 * [RecoverableSecurityException] handling (API 29+), scoped-storage batch
 * consent requests (API 30+ `createWriteRequest` / `createTrashRequest` /
 * `createDeleteRequest` / `createFavoriteRequest`), and platform capability
 * inspection (`getVersion`, `getGeneration`, `getExternalVolumeNames`,
 * `canManageMedia`, `getPickImagesMaxLimit`, `setRequireOriginal`, `getDocumentUri`).
 */
class MediaStoreCrudEngine(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    private val _mediaItems = MutableStateFlow<List<MediaItemEntry>>(emptyList())

    /** Observable list of queried [MediaItemEntry] items. */
    val mediaItems: StateFlow<List<MediaItemEntry>> = _mediaItems.asStateFlow()

    private val _capabilities = MutableStateFlow<MediaStoreCapabilities?>(null)

    /** Observable [MediaStoreCapabilities] snapshot for the current device/API level. */
    val capabilities: StateFlow<MediaStoreCapabilities?> = _capabilities.asStateFlow()

    private val _isQuerying = MutableStateFlow(false)

    /** Whether a MediaStore query is currently in flight. */
    val isQuerying: StateFlow<Boolean> = _isQuerying.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)

    /** Observable last error message, if any operation failed. */
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /**
     * Collects [MediaStore] version, generation (API 30+), external volume names (API 29+/30+),
     * `canManageMedia` (API 31+), and `getPickImagesMaxLimit` (API 33+), updating [capabilities].
     */
    suspend fun refreshCapabilities(): MediaStoreCapabilities = withContext(Dispatchers.IO) {
        val version = runCatching { MediaStore.getVersion(appContext) }.getOrDefault("unknown")
        val primaryVolume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.VOLUME_EXTERNAL_PRIMARY
        } else {
            "external"
        }
        val collectionVersion = runCatching {
            MediaStore.getVersion(appContext, primaryVolume)
        }.getOrNull()

        val generation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { MediaStore.getGeneration(appContext, primaryVolume) }.getOrNull()
        } else {
            null
        }

        val externalVolumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.getExternalVolumeNames(appContext).sorted() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val recentVolumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { MediaStore.getRecentExternalVolumeNames(appContext).sorted() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val canManage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { MediaStore.canManageMedia(appContext) }.getOrNull()
        } else {
            null
        }

        val pickMax = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { MediaStore.getPickImagesMaxLimit() }.getOrNull()
        } else {
            null
        }

        val caps = MediaStoreCapabilities(
            version = version,
            collectionVersion = collectionVersion,
            generation = generation,
            externalVolumes = externalVolumes,
            recentExternalVolumes = recentVolumes,
            canManageMedia = canManage,
            pickImagesMaxLimit = pickMax,
        )
        _capabilities.value = caps
        caps
    }

    /**
     * Resolves the external MediaStore collection [Uri] for [collection].
     * Returns `null` for [MediaCollection.DOWNLOADS] on API levels below 29.
     */
    fun collectionUri(collection: MediaCollection): Uri? = when (collection) {
        MediaCollection.IMAGES -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
        }
        MediaCollection.VIDEO -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
        }
        MediaCollection.AUDIO -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
        }
        MediaCollection.DOWNLOADS -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                null
            }
        }
    }

    /**
     * Builds an item [Uri] from [collectionUri] and [id] using [ContentUris.withAppendedId].
     */
    fun buildItemUri(collectionUri: Uri, id: Long): Uri =
        ContentUris.withAppendedId(collectionUri, id)

    /**
     * Inspects URI interoperability for [mediaUri] using `getVolumeName` (API 29+),
     * `setRequireOriginal`/`getRequireOriginal` (API 29+), `getDocumentUri` (API 26+),
     * `getMediaUri` (API 29+), and `getRedactedUri` (API 33+).
     */
    suspend fun inspectUriInterop(mediaUri: Uri): String = withContext(Dispatchers.IO) {
        buildString {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val vol = runCatching { MediaStore.getVolumeName(mediaUri) }.getOrNull()
                append("volume=${vol ?: "N/A"}")
                val reqOrigUri = runCatching { MediaStore.setRequireOriginal(mediaUri) }.getOrNull()
                val reqOrigFlag = reqOrigUri?.let {
                    runCatching { MediaStore.getRequireOriginal(it) }.getOrNull()
                }
                append(" • requireOriginal=$reqOrigFlag")
                @Suppress("DEPRECATION")
                val includePending = runCatching { MediaStore.setIncludePending(mediaUri) }.getOrNull()
                append(" • pendingUri=${includePending != null}")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val docUri = runCatching { MediaStore.getDocumentUri(appContext, mediaUri) }.getOrNull()
                append(" • docUri=${docUri ?: "none"}")
                if (docUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val roundTrip = runCatching { MediaStore.getMediaUri(appContext, docUri) }.getOrNull()
                    append(" • roundTrip=${roundTrip != null}")
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val redacted = runCatching {
                    MediaStore.getRedactedUri(contentResolver, mediaUri)
                }.getOrNull()
                append(" • redacted=${redacted ?: "none"}")
            }
        }.ifBlank { "URI interop requires API 26+" }
    }

    /**
     * Queries [collection] via [ContentResolver.query] and updates [mediaItems].
     */
    suspend fun queryMedia(
        collection: MediaCollection,
        limit: Int = 100,
    ): Result<List<MediaItemEntry>> = withContext(Dispatchers.IO) {
        val baseUri = collectionUri(collection)
            ?: return@withContext Result.failure<List<MediaItemEntry>>(
                UnsupportedOperationException("MediaStore.Downloads requires API 29+"),
            ).also {
                _lastError.value = "MediaStore.Downloads requires API 29+"
            }

        _isQuerying.value = true
        _lastError.value = null
        try {
            val projection = buildProjection()
            val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            val entries = mutableListOf<MediaItemEntry>()

            contentResolver.query(baseUri, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)

                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    -1
                }
                val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                } else {
                    -1
                }
                val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                } else {
                    -1
                }

                while (cursor.moveToNext() && entries.size < limit) {
                    val id = cursor.getLong(idCol)
                    val itemUri = ContentUris.withAppendedId(baseUri, id)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val dateModifiedSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                    val isPending = if (pendingCol >= 0) cursor.getInt(pendingCol) == 1 else false
                    val isTrashed = if (trashedCol >= 0) cursor.getInt(trashedCol) == 1 else false

                    entries += MediaItemEntry(
                        id = id,
                        contentUri = itemUri,
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        dateModifiedSec = dateModifiedSec,
                        relativePath = relativePath,
                        isPending = isPending,
                        isTrashed = isTrashed,
                    )
                }
            }

            _mediaItems.value = entries
            Result.success(entries)
        } catch (t: Throwable) {
            _lastError.value = t.message ?: "MediaStore query failed"
            Result.failure(t)
        } finally {
            _isQuerying.value = false
        }
    }

    /**
     * Atomically creates a MediaStore entry: inserts with `IS_PENDING = 1` (API 29+),
     * writes [bytes] to its output stream, and clears `IS_PENDING = 0`.
     */
    suspend fun createPendingMediaItem(
        collection: MediaCollection,
        displayName: String,
        mimeType: String,
        bytes: ByteArray,
        relativePath: String? = null,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val baseUri = collectionUri(collection)
            ?: return@withContext Result.failure(
                UnsupportedOperationException("Collection $collection is not available on API ${Build.VERSION.SDK_INT}"),
            )

        val insertValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.IS_PENDING, 1)
                if (!relativePath.isNullOrBlank()) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                }
            }
        }

        val itemUri = try {
            contentResolver.insert(baseUri, insertValues)
        } catch (t: Throwable) {
            return@withContext Result.failure(t)
        } ?: return@withContext Result.failure(
            IllegalStateException("ContentResolver.insert returned null for $baseUri"),
        )

        try {
            val stream = contentResolver.openOutputStream(itemUri)
                ?: throw IllegalStateException("Unable to open OutputStream for $itemUri")
            stream.use { it.write(bytes) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val clearPending = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                contentResolver.update(itemUri, clearPending, null, null)
            }
            Result.success(itemUri)
        } catch (t: Throwable) {
            runCatching { contentResolver.delete(itemUri, null, null) }
            Result.failure(t)
        }
    }

    /**
     * Updates [uri] metadata and/or content bytes. On API 29+, catches
     * [RecoverableSecurityException] and returns [MediaMutationResult.RecoverableSecurityRequired]
     * with the system [IntentSender] so the UI can prompt the user for consent.
     */
    suspend fun updateOrRecoverMedia(
        uri: Uri,
        newDisplayName: String? = null,
        newBytes: ByteArray? = null,
    ): MediaMutationResult = withContext(Dispatchers.IO) {
        try {
            if (newDisplayName != null) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
                }
                contentResolver.update(uri, values, null, null)
            }
            if (newBytes != null) {
                val stream = contentResolver.openOutputStream(uri, "wt")
                    ?: return@withContext MediaMutationResult.Failure("Unable to open OutputStream for $uri")
                stream.use { it.write(newBytes) }
            }
            MediaMutationResult.Success(uri)
        } catch (e: SecurityException) {
            handleSecurityException(uri, e)
        } catch (t: Throwable) {
            MediaMutationResult.Failure(t.message ?: "Media update failed", t)
        }
    }

    /**
     * Deletes [uri] or returns [MediaMutationResult.RecoverableSecurityRequired] on API 29+
     * if user consent is required.
     */
    suspend fun deleteOrRecoverMedia(uri: Uri): MediaMutationResult = withContext(Dispatchers.IO) {
        try {
            val deleted = contentResolver.delete(uri, null, null)
            if (deleted > 0) {
                MediaMutationResult.Success(uri)
            } else {
                MediaMutationResult.Failure("No rows deleted for $uri")
            }
        } catch (e: SecurityException) {
            handleSecurityException(uri, e)
        } catch (t: Throwable) {
            MediaMutationResult.Failure(t.message ?: "Media delete failed", t)
        }
    }

    /**
     * Creates a batch write-consent [IntentSender] via [MediaStore.createWriteRequest] (API 30+).
     */
    fun createWriteRequest(uris: Collection<Uri>): Result<IntentSender> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("createWriteRequest requires API 30+"))
        }
        return createWriteRequestApi30(uris)
    }

    /**
     * Creates a batch trash-consent [IntentSender] via [MediaStore.createTrashRequest] (API 30+).
     */
    fun createTrashRequest(uris: Collection<Uri>, trashed: Boolean = true): Result<IntentSender> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("createTrashRequest requires API 30+"))
        }
        return createTrashRequestApi30(uris, trashed)
    }

    /**
     * Creates a batch favorite-consent [IntentSender] via [MediaStore.createFavoriteRequest] (API 30+).
     */
    fun createFavoriteRequest(uris: Collection<Uri>, favorite: Boolean = true): Result<IntentSender> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("createFavoriteRequest requires API 30+"))
        }
        return createFavoriteRequestApi30(uris, favorite)
    }

    /**
     * Creates a batch delete-consent [IntentSender] via [MediaStore.createDeleteRequest] (API 30+).
     */
    fun createDeleteRequest(uris: Collection<Uri>): Result<IntentSender> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("createDeleteRequest requires API 30+"))
        }
        return createDeleteRequestApi30(uris)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun createWriteRequestApi30(uris: Collection<Uri>): Result<IntentSender> = runCatching {
        MediaStore.createWriteRequest(contentResolver, uris).intentSender
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun createTrashRequestApi30(
        uris: Collection<Uri>,
        trashed: Boolean,
    ): Result<IntentSender> = runCatching {
        MediaStore.createTrashRequest(contentResolver, uris, trashed).intentSender
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun createFavoriteRequestApi30(
        uris: Collection<Uri>,
        favorite: Boolean,
    ): Result<IntentSender> = runCatching {
        MediaStore.createFavoriteRequest(contentResolver, uris, favorite).intentSender
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun createDeleteRequestApi30(uris: Collection<Uri>): Result<IntentSender> = runCatching {
        MediaStore.createDeleteRequest(contentResolver, uris).intentSender
    }

    /**
     * Probes [ContentResolver] (`canonicalize`, `uncanonicalize`, `refresh` on API 26+,
     * `acquireUnstableContentProviderClient`) and [MediaStore] file descriptor APIs
     * (`openFileDescriptor` / `openTypedAssetFileDescriptor` on API 36+ with [ContentResolver]
     * fallback, plus `getOriginalMediaFormatFileDescriptor` on API 31+) for [mediaUri].
     */
    suspend fun probeContentResolverAndMediaStoreFds(mediaUri: Uri): ContentResolverMediaReport =
        withContext(Dispatchers.IO) {
            val notes = mutableListOf<String>()
            val canonical = runCatching { contentResolver.canonicalize(mediaUri) }
                .onFailure { notes += "canonicalize: ${it.message}" }
                .getOrNull()
            val uncanonicalized = canonical?.let { uri ->
                runCatching { contentResolver.uncanonicalize(uri) }
                    .onFailure { notes += "uncanonicalize: ${it.message}" }
                    .getOrNull()
            }
            val refreshed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { refreshUriApi26(mediaUri) }
                    .onFailure { notes += "refresh: ${it.message}" }
                    .getOrNull()
            } else {
                null
            }
            val unstableClientAcquired = runCatching {
                contentResolver.acquireUnstableContentProviderClient(mediaUri)?.use { true } ?: false
            }.onFailure { notes += "unstableClient: ${it.message}" }.getOrDefault(false)

            var openFdSize: Long? = null
            var originalFormatFdSize: Long? = null
            runCatching {
                openMediaFd(mediaUri)?.use { pfd ->
                    openFdSize = pfd.statSize
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching {
                            getOriginalMediaFormatFdApi31(pfd).use { origPfd ->
                                originalFormatFdSize = origPfd.statSize
                            }
                        }.onFailure { notes += "originalFormatFd: ${it.message}" }
                    }
                }
            }.onFailure { notes += "openFd: ${it.message}" }

            val typedAssetLength = runCatching {
                openTypedMediaAssetFd(mediaUri)?.use { afd -> afd.length }
            }.onFailure { notes += "typedAssetFd: ${it.message}" }.getOrNull()

            ContentResolverMediaReport(
                sourceUri = mediaUri,
                canonicalUri = canonical,
                uncanonicalizedUri = uncanonicalized,
                refreshSupported = refreshed,
                unstableClientAcquired = unstableClientAcquired,
                openFdSizeBytes = openFdSize,
                originalFormatFdBytes = originalFormatFdSize,
                typedAssetLength = typedAssetLength,
                diagnosticNote = if (notes.isEmpty()) "All ContentResolver & MediaStore FD probes succeeded" else notes.joinToString("; "),
            )
        }

    /**
     * Marks favorite status for [uris] via [MediaStore.markIsFavoriteStatus] (API 36+).
     */
    suspend fun markFavoriteStatus(uris: Collection<Uri>, favorite: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
                return@withContext Result.failure(
                    UnsupportedOperationException("MediaStore.markIsFavoriteStatus requires API 36+"),
                )
            }
            if (uris.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Select at least one media item"))
            }
            runCatching {
                markIsFavoriteStatusApi36(uris, favorite)
                "Marked ${uris.size} item(s) favorite=$favorite"
            }
        }

    /**
     * Notifies the system of a Cloud Media Provider change via
     * [MediaStore.notifyCloudMediaChangedEvent] (API 33+).
     */
    suspend fun notifyCloudMediaChanged(
        authority: String,
        currentMediaCollectionId: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return@withContext Result.failure(
                UnsupportedOperationException("notifyCloudMediaChangedEvent requires API 33+"),
            )
        }
        runCatching {
            notifyCloudMediaChangedEventApi33(authority, currentMediaCollectionId)
            "Notified cloud media change for $authority ($currentMediaCollectionId)"
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun refreshUriApi26(uri: Uri): Boolean =
        contentResolver.refresh(uri, Bundle(), CancellationSignal())

    private fun openMediaFd(uri: Uri): ParcelFileDescriptor? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            openMediaFdApi36(uri)
        } else {
            contentResolver.openFileDescriptor(uri, "r", CancellationSignal())
        }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun openMediaFdApi36(uri: Uri): ParcelFileDescriptor? =
        MediaStore.openFileDescriptor(contentResolver, uri, "r", CancellationSignal())

    @RequiresApi(Build.VERSION_CODES.S)
    private fun getOriginalMediaFormatFdApi31(pfd: ParcelFileDescriptor): ParcelFileDescriptor =
        MediaStore.getOriginalMediaFormatFileDescriptor(appContext, pfd)

    private fun openTypedMediaAssetFd(uri: Uri): AssetFileDescriptor? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            openTypedMediaAssetFdApi36(uri)
        } else {
            contentResolver.openTypedAssetFileDescriptor(uri, "*/*", null, CancellationSignal())
        }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun openTypedMediaAssetFdApi36(uri: Uri): AssetFileDescriptor? =
        MediaStore.openTypedAssetFileDescriptor(contentResolver, uri, "*/*", null, CancellationSignal())

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun markIsFavoriteStatusApi36(uris: Collection<Uri>, favorite: Boolean) {
        MediaStore.markIsFavoriteStatus(contentResolver, uris, favorite)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun notifyCloudMediaChangedEventApi33(
        authority: String,
        currentMediaCollectionId: String,
    ) {
        MediaStore.notifyCloudMediaChangedEvent(contentResolver, authority, currentMediaCollectionId)
    }

    private fun handleSecurityException(uri: Uri, e: SecurityException): MediaMutationResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
            return MediaMutationResult.RecoverableSecurityRequired(
                uri = uri,
                intentSender = e.userAction.actionIntent.intentSender,
                message = e.userMessage.toString(),
            )
        }
        return MediaMutationResult.Failure(e.message ?: "SecurityException", e)
    }

    private fun buildProjection(): Array<String> {
        val columns = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            columns += MediaStore.MediaColumns.RELATIVE_PATH
            columns += MediaStore.MediaColumns.IS_PENDING
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            columns += MediaStore.MediaColumns.IS_TRASHED
        }
        return columns.toTypedArray()
    }
}
