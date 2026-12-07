package com.example.droidsample.storagepro

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Point
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.DocumentsContract
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Wraps [DocumentsContract] tree traversal, document CRUD, copy/move/remove (API 24+),
 * path/metadata/thumbnail inspection (`findDocumentPath`, `getDocumentMetadata`,
 * `getDocumentThumbnail`, `createWebLinkIntent`), and persistable SAF URI permission management.
 */
class SafDocumentTreeEngine(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    private val _children = MutableStateFlow<List<SafDocumentNode>>(emptyList())

    /** Observable list of child documents in the currently browsed SAF folder. */
    val children: StateFlow<List<SafDocumentNode>> = _children.asStateFlow()

    private val _persistedPermissions = MutableStateFlow(readPersistedPermissions())

    /** Observable list of persisted SAF URI permissions held by the app. */
    val persistedPermissions: StateFlow<List<PersistedTreePermission>> =
        _persistedPermissions.asStateFlow()

    private val _selectedDetails = MutableStateFlow<SafDocumentDetails?>(null)

    /** Observable detailed inspection snapshot for the last inspected SAF document. */
    val selectedDetails: StateFlow<SafDocumentDetails?> = _selectedDetails.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)

    /** Observable last error message, if any operation failed. */
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /**
     * Queries child documents under [treeUri] (or [parentDocumentId] within that tree)
     * using [DocumentsContract.buildChildDocumentsUriUsingTree] and updates [children].
     */
    suspend fun listChildren(
        treeUri: Uri,
        parentDocumentId: String? = null,
    ): Result<List<SafDocumentNode>> = withContext(Dispatchers.IO) {
        _lastError.value = null
        try {
            val resolvedParentId = parentDocumentId ?: DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                resolvedParentId,
            )
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )

            val nodes = mutableListOf<SafDocumentNode>()
            contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idCol)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else docId
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val sizeBytes = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val lastModifiedMs =
                        if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) else 0L

                    nodes += SafDocumentNode(
                        uri = docUri,
                        name = name,
                        mimeType = mimeType,
                        isDirectory = mimeType == DocumentsContract.Document.MIME_TYPE_DIR,
                        sizeBytes = sizeBytes,
                        lastModifiedMs = lastModifiedMs,
                    )
                }
            }

            val sorted = nodes.sortedWith(
                compareByDescending<SafDocumentNode> { it.isDirectory }.thenBy { it.name.lowercase() },
            )
            _children.value = sorted
            Result.success(sorted)
        } catch (t: Throwable) {
            _lastError.value = t.message ?: "Failed to list SAF children"
            Result.failure(t)
        }
    }

    /**
     * Creates a new document or directory (`DocumentsContract.Document.MIME_TYPE_DIR`)
     * under [parentDocumentUri] via [DocumentsContract.createDocument].
     */
    suspend fun createDocument(
        parentDocumentUri: Uri,
        mimeType: String,
        displayName: String,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.createDocument(contentResolver, parentDocumentUri, mimeType, displayName)
                ?: throw IllegalStateException("DocumentsContract.createDocument returned null")
        }.onFailure { _lastError.value = it.message }
    }

    /**
     * Renames [documentUri] to [newDisplayName] via [DocumentsContract.renameDocument].
     */
    suspend fun renameDocument(
        documentUri: Uri,
        newDisplayName: String,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.renameDocument(contentResolver, documentUri, newDisplayName)
                ?: throw IllegalStateException("DocumentsContract.renameDocument returned null")
        }.onFailure { _lastError.value = it.message }
    }

    /**
     * Deletes [documentUri] via [DocumentsContract.deleteDocument].
     */
    suspend fun deleteDocument(documentUri: Uri): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.deleteDocument(contentResolver, documentUri)
        }.onFailure { _lastError.value = it.message }
    }

    /**
     * Removes [documentUri] from [parentDocumentUri] via [DocumentsContract.removeDocument] (API 24+).
     */
    suspend fun removeDocument(
        documentUri: Uri,
        parentDocumentUri: Uri,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.removeDocument(contentResolver, documentUri, parentDocumentUri)
        }.onFailure { _lastError.value = it.message }
    }

    /**
     * Copies [sourceDocumentUri] into [targetParentDocumentUri] via
     * [DocumentsContract.copyDocument] (API 24+).
     */
    suspend fun copyDocument(
        sourceDocumentUri: Uri,
        targetParentDocumentUri: Uri,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.copyDocument(
                contentResolver,
                sourceDocumentUri,
                targetParentDocumentUri,
            ) ?: throw IllegalStateException("DocumentsContract.copyDocument returned null")
        }.onFailure { _lastError.value = it.message }
    }

    /**
     * Moves [sourceDocumentUri] from [sourceParentDocumentUri] into [targetParentDocumentUri]
     * via [DocumentsContract.moveDocument] (API 24+).
     */
    suspend fun moveDocument(
        sourceDocumentUri: Uri,
        sourceParentDocumentUri: Uri,
        targetParentDocumentUri: Uri,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.moveDocument(
                contentResolver,
                sourceDocumentUri,
                sourceParentDocumentUri,
                targetParentDocumentUri,
            ) ?: throw IllegalStateException("DocumentsContract.moveDocument returned null")
        }.onFailure { _lastError.value = it.message }
    }

    /**
     * Inspects [documentUri] using [DocumentsContract.isTreeUri],
     * [DocumentsContract.isDocumentUri], `findDocumentPath` (API 26+),
     * `getDocumentMetadata` (API 29+), and `getDocumentThumbnail`, updating [selectedDetails].
     */
    suspend fun inspectDocumentDetails(documentUri: Uri): Result<SafDocumentDetails> =
        withContext(Dispatchers.IO) {
            runCatching {
                val isTree = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    DocumentsContract.isTreeUri(documentUri)
                } else {
                    false
                }
                val isDoc = DocumentsContract.isDocumentUri(appContext, documentUri)

                val pathObj = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    findDocumentPathApi26(documentUri)
                } else {
                    null
                }

                val metadataKeys = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    getDocumentMetadataKeysApi29(documentUri)
                } else {
                    emptyList()
                }

                val thumb = runCatching {
                    DocumentsContract.getDocumentThumbnail(
                        contentResolver,
                        documentUri,
                        Point(128, 128),
                        CancellationSignal(),
                    )
                }.getOrNull()

                val details = SafDocumentDetails(
                    documentUri = documentUri,
                    isTreeUri = isTree,
                    isDocumentUri = isDoc,
                    rootId = pathObj?.rootId,
                    pathSegments = pathObj?.path.orEmpty(),
                    metadataKeys = metadataKeys,
                    hasThumbnail = thumb != null,
                    thumbnailWidth = thumb?.width ?: 0,
                    thumbnailHeight = thumb?.height ?: 0,
                )
                thumb?.recycle()
                _selectedDetails.value = details
                details
            }.onFailure { _lastError.value = it.message }
        }

    /**
     * Checks whether [childUri] is a descendant of [parentUri] via
     * [DocumentsContract.isChildDocument] (API 24+).
     */
    suspend fun isChildDocument(parentUri: Uri, childUri: Uri): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                DocumentsContract.isChildDocument(contentResolver, parentUri, childUri)
            }.onFailure { _lastError.value = it.message }
        }

    /**
     * Creates a web link [IntentSender] for [documentUri] via
     * [DocumentsContract.createWebLinkIntent] (API 26+).
     */
    suspend fun createWebLinkIntent(documentUri: Uri): Result<IntentSender> =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                return@withContext Result.failure(
                    UnsupportedOperationException("createWebLinkIntent requires API 26+"),
                )
            }
            createWebLinkIntentApi26(documentUri)
        }

    /**
     * Persists read and/or write URI permissions for [treeUri] across device restarts
     * and refreshes [persistedPermissions].
     */
    fun takePersistableUriPermission(
        treeUri: Uri,
        read: Boolean = true,
        write: Boolean = true,
    ): Result<Unit> = runCatching {
        val flags = buildPermissionFlags(read = read, write = write)
        contentResolver.takePersistableUriPermission(treeUri, flags)
        _persistedPermissions.value = readPersistedPermissions()
    }.onFailure { _lastError.value = it.message }

    /**
     * Releases persisted read and/or write URI permissions for [treeUri]
     * and refreshes [persistedPermissions].
     */
    fun releasePersistableUriPermission(
        treeUri: Uri,
        read: Boolean = true,
        write: Boolean = true,
    ): Result<Unit> = runCatching {
        val flags = buildPermissionFlags(read = read, write = write)
        contentResolver.releasePersistableUriPermission(treeUri, flags)
        _persistedPermissions.value = readPersistedPermissions()
    }.onFailure { _lastError.value = it.message }

    /**
     * Returns the current list of persisted URI permissions from [ContentResolver.getPersistedUriPermissions].
     */
    fun getPersistedUriPermissions(): List<PersistedTreePermission> {
        val current = readPersistedPermissions()
        _persistedPermissions.value = current
        return current
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun findDocumentPathApi26(documentUri: Uri): DocumentsContract.Path? = runCatching {
        DocumentsContract.findDocumentPath(contentResolver, documentUri)
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun getDocumentMetadataKeysApi29(documentUri: Uri): List<String> = runCatching {
        val bundle: Bundle? = DocumentsContract.getDocumentMetadata(contentResolver, documentUri)
        bundle?.keySet()?.sorted().orEmpty()
    }.getOrDefault(emptyList())

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createWebLinkIntentApi26(documentUri: Uri): Result<IntentSender> = runCatching {
        DocumentsContract.createWebLinkIntent(contentResolver, documentUri, Bundle())
            ?: throw IllegalStateException("createWebLinkIntent returned null (provider may not support web links)")
    }

    private fun readPersistedPermissions(): List<PersistedTreePermission> =
        contentResolver.persistedUriPermissions.map { permission ->
            PersistedTreePermission(
                uri = permission.uri,
                isReadPermission = permission.isReadPermission,
                isWritePermission = permission.isWritePermission,
                persistedTimeMs = permission.persistedTime,
            )
        }

    private fun buildPermissionFlags(read: Boolean, write: Boolean): Int {
        var flags = 0
        if (read) flags = flags or Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (write) flags = flags or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        require(flags != 0) { "At least one of read or write permission flag must be true" }
        return flags
    }
}
