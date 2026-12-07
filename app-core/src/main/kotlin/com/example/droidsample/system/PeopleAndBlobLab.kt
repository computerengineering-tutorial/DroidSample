package com.example.droidsample.system

import android.app.blob.BlobHandle
import android.app.blob.BlobStoreManager
import android.app.people.ConversationStatus
import android.app.people.PeopleManager
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * UI-ready summary of a [ConversationStatus] registered with [PeopleManager] (API 31+).
 *
 * @property statusId Unique identifier for the conversation status.
 * @property activityLabel Human-readable activity name (e.g. `"Audio"`, `"Game"`).
 * @property availabilityLabel Human-readable availability state (e.g. `"Available"`).
 * @property description Descriptive status text.
 * @property startTimeMillis Epoch timestamp when the status started.
 * @property endTimeMillis Epoch timestamp when the status expires.
 */
data class ConversationStatusItem(
    val statusId: String,
    val activityLabel: String,
    val availabilityLabel: String,
    val description: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
)

/**
 * UI-ready metadata for a leased [BlobHandle] managed by [BlobStoreManager] (API 30+).
 *
 * @property label Human-readable label attached to the blob.
 * @property tag Application tag identifying the blob.
 * @property sha256Hex Hex-encoded SHA-256 digest of the blob payload.
 * @property expiryTimeMillis Epoch timestamp when the blob lease expires (`0` if non-expiring).
 */
data class LeasedBlobInfo(
    val label: String,
    val tag: String,
    val sha256Hex: String,
    val expiryTimeMillis: Long,
)

/**
 * Demonstrates `android.app.people.*` ([PeopleManager], [ConversationStatus]) on API 31+
 * and `android.app.blob.*` ([BlobStoreManager], [BlobStoreManager.Session], [BlobHandle]) on API 30+.
 */
object PeopleAndBlobLab {

    const val DEFAULT_CONVERSATION_ID = "conv_system_ops"

    /**
     * Adds or updates a [ConversationStatus] for [conversationId] via [PeopleManager] (API 31+).
     */
    fun addOrUpdateConversationStatus(
        context: Context,
        conversationId: String = DEFAULT_CONVERSATION_ID,
        statusId: String = "status_live",
        activity: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ConversationStatus.ACTIVITY_AUDIO else 0,
        availability: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ConversationStatus.AVAILABILITY_AVAILABLE else 0,
        description: String = "System diagnostics call active",
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("PeopleManager requires API 31+ (Android 12)"))
        }
        return addOrUpdateStatusApi31(context, conversationId, statusId, activity, availability, description)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun addOrUpdateStatusApi31(
        context: Context,
        conversationId: String,
        statusId: String,
        activity: Int,
        availability: Int,
        description: String,
    ): Result<String> {
        val peopleManager = context.getSystemService(Context.PEOPLE_SERVICE) as? PeopleManager
            ?: return Result.failure(IllegalStateException("PeopleManager service unavailable"))
        return try {
            val now = System.currentTimeMillis()
            val status = ConversationStatus.Builder(statusId, activity)
                .setAvailability(availability)
                .setDescription(description)
                .setIcon(Icon.createWithResource(context, android.R.drawable.stat_notify_chat))
                .setStartTimeMillis(now)
                .setEndTimeMillis(now + TimeUnit.MINUTES.toMillis(30))
                .build()
            peopleManager.addOrUpdateStatus(conversationId, status)
            Result.success("Updated status '$statusId' on $conversationId")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Retrieves all active [ConversationStatus] entries for [conversationId] (API 31+).
     */
    fun getConversationStatuses(
        context: Context,
        conversationId: String = DEFAULT_CONVERSATION_ID,
    ): List<ConversationStatusItem> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
        val peopleManager = context.getSystemService(Context.PEOPLE_SERVICE) as? PeopleManager ?: return emptyList()
        return try {
            peopleManager.getStatuses(conversationId).map { status ->
                ConversationStatusItem(
                    statusId = status.id,
                    activityLabel = describeActivity(status.activity),
                    availabilityLabel = describeAvailability(status.availability),
                    description = status.description?.toString().orEmpty(),
                    startTimeMillis = status.startTimeMillis,
                    endTimeMillis = status.endTimeMillis,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Clears a single [statusId] for [conversationId] via [PeopleManager.clearStatus] (API 31+).
     */
    fun clearConversationStatus(
        context: Context,
        conversationId: String = DEFAULT_CONVERSATION_ID,
        statusId: String = "status_live",
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val peopleManager = context.getSystemService(Context.PEOPLE_SERVICE) as? PeopleManager ?: return false
        return try {
            peopleManager.clearStatus(conversationId, statusId)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Clears all statuses for [conversationId] via [PeopleManager.clearStatuses] (API 31+).
     */
    fun clearAllConversationStatuses(
        context: Context,
        conversationId: String = DEFAULT_CONVERSATION_ID,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val peopleManager = context.getSystemService(Context.PEOPLE_SERVICE) as? PeopleManager ?: return false
        return try {
            peopleManager.clearStatuses(conversationId)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Writes [payloadText] into a [BlobStoreManager.Session], commits it, and acquires a lease
     * on the resulting [BlobHandle] (API 30+).
     */
    fun writeAndLeaseBlob(
        context: Context,
        label: String = "System Diagnostic Blob",
        tag: String = "droidsample_blob",
        payloadText: String = "DroidSample BlobStore payload @ ${System.currentTimeMillis()}",
    ): Result<LeasedBlobInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("BlobStoreManager requires API 30+ (Android 11)"))
        }
        return writeAndLeaseBlobApi30(context, label, tag, payloadText)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun writeAndLeaseBlobApi30(
        context: Context,
        label: String,
        tag: String,
        payloadText: String,
    ): Result<LeasedBlobInfo> {
        val blobManager = context.getSystemService(Context.BLOB_STORE_SERVICE) as? BlobStoreManager
            ?: return Result.failure(IllegalStateException("BlobStoreManager service unavailable"))
        return try {
            val bytes = payloadText.toByteArray(Charsets.UTF_8)
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val expiryMs = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(2)
            val handle = BlobHandle.createWithSha256(digest, label, expiryMs, tag)

            val sessionId = blobManager.createSession(handle)
            blobManager.openSession(sessionId).use { session ->
                session.openWrite(0L, bytes.size.toLong()).use { pfd ->
                    FileOutputStream(pfd.fileDescriptor).use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                }
                session.allowSameSignatureAccess()
                val commitFuture = CompletableFuture<Int>()
                session.commit(context.mainExecutor) { resultCode ->
                    commitFuture.complete(resultCode)
                }
                val commitCode = commitFuture.get(5, TimeUnit.SECONDS)
                if (commitCode != 0) {
                    return Result.failure(IllegalStateException("Blob commit failed with code $commitCode"))
                }
            }

            blobManager.acquireLease(handle, "DroidSample diagnostic lease", expiryMs)
            Result.success(handle.toLeasedInfo())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Reads back the UTF-8 contents of a leased [BlobHandle] identified by [blobInfo] (API 30+).
     */
    fun readLeasedBlob(context: Context, blobInfo: LeasedBlobInfo): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("BlobStoreManager requires API 30+"))
        }
        val blobManager = context.getSystemService(Context.BLOB_STORE_SERVICE) as? BlobStoreManager
            ?: return Result.failure(IllegalStateException("BlobStoreManager service unavailable"))
        return try {
            val handle = blobManager.leasedBlobs.firstOrNull {
                it.sha256Digest.toHexString() == blobInfo.sha256Hex
            } ?: return Result.failure(IllegalStateException("Matching leased BlobHandle not found"))

            val pfd: ParcelFileDescriptor = blobManager.openBlob(handle)
            pfd.use {
                FileInputStream(it.fileDescriptor).use { input ->
                    Result.success(input.readBytes().toString(Charsets.UTF_8))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Lists all currently leased blobs via [BlobStoreManager.getLeasedBlobs] (API 30+).
     */
    fun getLeasedBlobsInfo(context: Context): List<LeasedBlobInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val blobManager = context.getSystemService(Context.BLOB_STORE_SERVICE) as? BlobStoreManager ?: return emptyList()
        return try {
            blobManager.leasedBlobs.map { it.toLeasedInfo() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Releases the lease on the blob matching [blobInfo] via [BlobStoreManager.releaseLease] (API 30+).
     */
    fun releaseBlobLease(context: Context, blobInfo: LeasedBlobInfo): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val blobManager = context.getSystemService(Context.BLOB_STORE_SERVICE) as? BlobStoreManager ?: return false
        return try {
            val handle = blobManager.leasedBlobs.firstOrNull {
                it.sha256Digest.toHexString() == blobInfo.sha256Hex
            } ?: return false
            blobManager.releaseLease(handle)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns remaining blob lease quota in bytes (API 30+), or `-1L` if unavailable.
     */
    fun getRemainingLeaseQuotaBytes(context: Context): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return -1L
        val blobManager = context.getSystemService(Context.BLOB_STORE_SERVICE) as? BlobStoreManager ?: return -1L
        return try {
            blobManager.remainingLeaseQuotaBytes
        } catch (_: Exception) {
            -1L
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun BlobHandle.toLeasedInfo(): LeasedBlobInfo = LeasedBlobInfo(
        label = label.toString(),
        tag = tag,
        sha256Hex = sha256Digest.toHexString(),
        expiryTimeMillis = expiryTimeMillis,
    )

    private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun describeActivity(activity: Int): String = when (activity) {
        ConversationStatus.ACTIVITY_ANNIVERSARY -> "Anniversary"
        ConversationStatus.ACTIVITY_AUDIO -> "Audio"
        ConversationStatus.ACTIVITY_BIRTHDAY -> "Birthday"
        ConversationStatus.ACTIVITY_GAME -> "Game"
        ConversationStatus.ACTIVITY_LOCATION -> "Location"
        ConversationStatus.ACTIVITY_NEW_STORY -> "New Story"
        ConversationStatus.ACTIVITY_UPCOMING_BIRTHDAY -> "Upcoming Birthday"
        ConversationStatus.ACTIVITY_VIDEO -> "Video"
        else -> "Other ($activity)"
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun describeAvailability(availability: Int): String = when (availability) {
        ConversationStatus.AVAILABILITY_AVAILABLE -> "Available"
        ConversationStatus.AVAILABILITY_BUSY -> "Busy"
        ConversationStatus.AVAILABILITY_OFFLINE -> "Offline"
        else -> "Unknown ($availability)"
    }
}
