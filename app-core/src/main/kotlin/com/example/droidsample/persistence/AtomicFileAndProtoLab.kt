package com.example.droidsample.persistence

import android.content.Context
import android.os.Build
import android.util.AtomicFile
import android.util.proto.ProtoOutputStream
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Snapshot of an [AtomicFile] crash-safe write/read/rollback or delete operation.
 *
 * @property filePath Absolute path to the base file managed by [AtomicFile].
 * @property fileExists Whether the base file currently exists on disk after the operation.
 * @property byteCount Number of bytes read back from the committed file (`0` if deleted/absent).
 * @property contentPreview UTF-8 text read back via `AtomicFile.readFully()` and `AtomicFile.openRead()`.
 * @property openReadVerified Whether `AtomicFile.openRead()` stream length matched `readFully()`.
 * @property lastModifiedMs Last modified timestamp in milliseconds (`0` if absent).
 * @property statusNote Human-readable summary of the [AtomicFile] operation.
 */
data class AtomicFileSnapshot(
    val filePath: String,
    val fileExists: Boolean,
    val byteCount: Int,
    val contentPreview: String,
    val openReadVerified: Boolean,
    val lastModifiedMs: Long,
    val statusNote: String,
)

/**
 * Snapshot of encoding a sample protobuf wire message with [ProtoOutputStream] (API 30+).
 *
 * @property protoStreamSupported Whether `android.util.proto.ProtoOutputStream` (API 30+) is supported.
 * @property byteCount Total encoded byte length returned by `getBytes()`.
 * @property rawSize Raw buffer size reported by `ProtoOutputStream.getRawSize()`.
 * @property hexDump Space-separated hexadecimal wire dump of the encoded protobuf payload.
 * @property summary Human-readable summary of the encoded fields.
 */
data class ProtoStreamSnapshot(
    val protoStreamSupported: Boolean,
    val byteCount: Int,
    val rawSize: Int,
    val hexDump: String,
    val summary: String,
)

/**
 * Interactive laboratory for crash-safe file persistence via [AtomicFile] and
 * binary protobuf wire encoding via [ProtoOutputStream] (API 30+).
 */
class AtomicFileAndProtoLab(context: Context) {

    private val baseFile = File(context.applicationContext.filesDir, "droidsample_atomic_state.txt")
    private val atomicFile = AtomicFile(baseFile)

    /**
     * Atomically writes [payload] using `AtomicFile.startWrite()` / `finishWrite()`,
     * then reads it back with `readFully()` and verifies `openRead()`.
     */
    suspend fun writeAndReadAtomic(payload: String): Result<AtomicFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitized = payload.ifBlank { "droidsample_atomic_default_payload" }
            val bytes = sanitized.toByteArray(StandardCharsets.UTF_8)
            var fos: FileOutputStream? = null
            try {
                fos = atomicFile.startWrite()
                fos.write(bytes)
                atomicFile.finishWrite(fos)
                fos = null
            } catch (t: Throwable) {
                if (fos != null) {
                    atomicFile.failWrite(fos)
                }
                throw t
            }
            readSnapshot("Committed ${bytes.size} bytes via AtomicFile.startWrite() + finishWrite()")
        }
    }

    /**
     * Ensures a committed baseline exists, starts a new write with [corruptDraft], and calls
     * `AtomicFile.failWrite()` to prove the previous committed file remains intact.
     */
    suspend fun simulateFailedWrite(corruptDraft: String): Result<AtomicFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            if (!baseFile.exists()) {
                val baseline = "baseline_committed_before_failWrite".toByteArray(StandardCharsets.UTF_8)
                val initFos = atomicFile.startWrite()
                initFos.write(baseline)
                atomicFile.finishWrite(initFos)
            }

            val fos = atomicFile.startWrite()
            fos.write(corruptDraft.toByteArray(StandardCharsets.UTF_8))
            atomicFile.failWrite(fos)

            readSnapshot("Called failWrite() on uncommitted draft; committed content preserved")
        }
    }

    /**
     * Deletes the [AtomicFile] backing file via `AtomicFile.delete()`.
     */
    suspend fun deleteAtomicFile(): Result<AtomicFileSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            atomicFile.delete()
            AtomicFileSnapshot(
                filePath = baseFile.absolutePath,
                fileExists = baseFile.exists(),
                byteCount = 0,
                contentPreview = "<deleted>",
                openReadVerified = false,
                lastModifiedMs = 0L,
                statusNote = "Deleted file via AtomicFile.delete()",
            )
        }
    }

    /**
     * Encodes a 3-field protobuf wire message (`label`, `count`, `timestampMs`) using
     * `android.util.proto.ProtoOutputStream` on API 30+, or returns an API-gated fallback below API 30.
     */
    suspend fun encodeProtoSample(
        label: String,
        count: Int,
        timestampMs: Long,
    ): Result<ProtoStreamSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanLabel = label.ifBlank { "droidsample_proto" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                encodeProtoApi30(cleanLabel, count, timestampMs)
            } else {
                ProtoStreamSnapshot(
                    protoStreamSupported = false,
                    byteCount = 0,
                    rawSize = 0,
                    hexDump = "",
                    summary = "ProtoOutputStream requires API 30+ (current API ${Build.VERSION.SDK_INT})",
                )
            }
        }
    }

    private fun readSnapshot(statusNote: String): AtomicFileSnapshot {
        val readBytes = atomicFile.readFully()
        val openReadBytes = atomicFile.openRead().use { it.readBytes() }
        val lastModified = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            readLastModifiedApi29()
        } else {
            baseFile.lastModified()
        }
        return AtomicFileSnapshot(
            filePath = baseFile.absolutePath,
            fileExists = baseFile.exists(),
            byteCount = readBytes.size,
            contentPreview = String(readBytes, StandardCharsets.UTF_8),
            openReadVerified = readBytes.contentEquals(openReadBytes),
            lastModifiedMs = lastModified,
            statusNote = statusNote,
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun readLastModifiedApi29(): Long = atomicFile.lastModifiedTime

    @RequiresApi(Build.VERSION_CODES.R)
    private fun encodeProtoApi30(
        label: String,
        count: Int,
        timestampMs: Long,
    ): ProtoStreamSnapshot {
        val proto = ProtoOutputStream()
        val labelFieldId = ProtoOutputStream.makeFieldId(
            1,
            ProtoOutputStream.FIELD_COUNT_SINGLE or ProtoOutputStream.FIELD_TYPE_STRING,
        )
        val countFieldId = ProtoOutputStream.makeFieldId(
            2,
            ProtoOutputStream.FIELD_COUNT_SINGLE or ProtoOutputStream.FIELD_TYPE_INT32,
        )
        val timestampFieldId = ProtoOutputStream.makeFieldId(
            3,
            ProtoOutputStream.FIELD_COUNT_SINGLE or ProtoOutputStream.FIELD_TYPE_INT64,
        )
        proto.write(labelFieldId, label)
        proto.write(countFieldId, count)
        proto.write(timestampFieldId, timestampMs)
        proto.flush()

        val bytes = proto.bytes
        val hex = bytes.joinToString(" ") { b -> "%02X".format(b.toInt() and 0xFF) }
        return ProtoStreamSnapshot(
            protoStreamSupported = true,
            byteCount = bytes.size,
            rawSize = proto.rawSize,
            hexDump = hex,
            summary = "Encoded field#1='$label', field#2=$count, field#3=$timestampMs (${bytes.size} bytes)",
        )
    }
}
