package com.example.droidsample.nfc

import android.net.Uri
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import java.nio.charset.Charset

/**
 * Codec for building [NdefMessage] / [NdefRecord] instances and safely decoding incoming
 * NDEF payloads into [ParsedNdefRecord] models.
 */
object NdefPayloadCodec {

    private val URI_PREFIX_MAP = arrayOf(
        "",                          // 0x00
        "http://www.",               // 0x01
        "https://www.",              // 0x02
        "http://",                   // 0x03
        "https://",                  // 0x04
        "tel:",                      // 0x05
        "mailto:",                   // 0x06
        "ftp://anonymous:anonymous@",// 0x07
        "ftp://ftp.",                // 0x08
        "ftps://",                   // 0x09
        "sftp://",                   // 0x0A
        "smb://",                    // 0x0B
        "nfs://",                    // 0x0C
        "ftp://",                    // 0x0D
        "dav://",                    // 0x0E
        "news:",                     // 0x0F
        "telnet://",                 // 0x10
        "imap:",                     // 0x11
        "rtsp://",                   // 0x12
        "urn:",                      // 0x13
        "pop:",                      // 0x14
        "sip:",                      // 0x15
        "sips:",                     // 0x16
        "tftp:",                     // 0x17
        "btspp://",                  // 0x18
        "btl2cap://",                // 0x19
        "btgoep://",                 // 0x1A
        "tcpobex://",                // 0x1B
        "irdaobex://",               // 0x1C
        "file://",                   // 0x1D
        "urn:epc:id:",               // 0x1E
        "urn:epc:tag:",              // 0x1F
        "urn:epc:pat:",              // 0x20
        "urn:epc:raw:",              // 0x21
        "urn:epc:",                  // 0x22
        "urn:nfc:"                   // 0x23
    )

    /**
     * Builds an NDEF Well-Known Text record (`RTD_TEXT`).
     */
    fun createTextRecord(text: String, languageCode: String = "en"): NdefRecord {
        val safeLang = languageCode.ifBlank { "en" }
        return NdefRecord.createTextRecord(safeLang, text)
    }

    /**
     * Builds an NDEF URI record (`RTD_URI`) from a string.
     */
    fun createUri(uriString: String): NdefRecord =
        NdefRecord.createUri(uriString)

    /**
     * Builds an NDEF URI record (`RTD_URI`) from an Android [Uri].
     */
    fun createUri(uri: Uri): NdefRecord =
        NdefRecord.createUri(uri)

    /**
     * Builds an NDEF MIME Media record (`TNF_MIME_MEDIA`).
     */
    fun createMime(mimeType: String, mimeData: ByteArray): NdefRecord =
        NdefRecord.createMime(mimeType, mimeData)

    /**
     * Builds an Android Application Record (AAR) for [packageName].
     */
    fun createApplicationRecord(packageName: String): NdefRecord =
        NdefRecord.createApplicationRecord(packageName)

    /**
     * Wraps one or more [NdefRecord]s into an [NdefMessage].
     */
    fun buildMessage(vararg records: NdefRecord): NdefMessage {
        require(records.isNotEmpty()) { "NdefMessage requires at least one NdefRecord." }
        return NdefMessage(records)
    }

    /**
     * Wraps a non-empty list of [NdefRecord]s into an [NdefMessage].
     */
    fun buildMessage(records: List<NdefRecord>): NdefMessage {
        require(records.isNotEmpty()) { "NdefMessage requires at least one NdefRecord." }
        return NdefMessage(records.toTypedArray())
    }

    /**
     * Parses all records in [message], returning an empty list if [message] is null.
     */
    fun parseMessage(message: NdefMessage?): List<ParsedNdefRecord> {
        if (message == null) return emptyList()
        return message.records.map { parseRecord(it) }
    }

    /**
     * Safely decodes a single [NdefRecord] without throwing on malformed payloads.
     */
    fun parseRecord(record: NdefRecord): ParsedNdefRecord {
        val payload = record.payload ?: ByteArray(0)
        val rawHex = payload.toHexString(separator = " ")
        val typeBytes = record.type ?: ByteArray(0)

        return when (record.tnf) {
            NdefRecord.TNF_EMPTY -> ParsedNdefRecord(
                tnf = record.tnf,
                typeName = "Empty",
                rawHex = rawHex
            )

            NdefRecord.TNF_WELL_KNOWN -> parseWellKnownRecord(record, typeBytes, payload, rawHex)

            NdefRecord.TNF_MIME_MEDIA -> {
                val mime = String(typeBytes, Charsets.US_ASCII).ifBlank { "application/octet-stream" }
                val text = if (isTextualMime(mime)) {
                    decodeSafely(payload, Charsets.UTF_8)
                } else {
                    null
                }
                ParsedNdefRecord(
                    tnf = record.tnf,
                    typeName = "MIME",
                    payloadText = text,
                    mimeType = mime,
                    rawHex = rawHex
                )
            }

            NdefRecord.TNF_ABSOLUTE_URI -> {
                val uriStr = runCatching {
                    String(typeBytes, Charsets.UTF_8).ifBlank { record.toUri()?.toString() }
                }.getOrNull()
                ParsedNdefRecord(
                    tnf = record.tnf,
                    typeName = "Absolute URI",
                    uri = uriStr,
                    rawHex = rawHex
                )
            }

            NdefRecord.TNF_EXTERNAL_TYPE -> {
                val extType = decodeSafely(typeBytes, Charsets.UTF_8) ?: "unknown"
                val isAar = extType == "android.com:pkg"
                val text = decodeSafely(payload, Charsets.UTF_8)
                ParsedNdefRecord(
                    tnf = record.tnf,
                    typeName = if (isAar) "Android Application Record" else "External ($extType)",
                    payloadText = text,
                    rawHex = rawHex
                )
            }

            NdefRecord.TNF_UNCHANGED -> ParsedNdefRecord(
                tnf = record.tnf,
                typeName = "Unchanged Chunk",
                rawHex = rawHex
            )

            else -> ParsedNdefRecord(
                tnf = record.tnf,
                typeName = "Unknown (TNF=${record.tnf})",
                rawHex = rawHex
            )
        }
    }

    private fun parseWellKnownRecord(
        record: NdefRecord,
        typeBytes: ByteArray,
        payload: ByteArray,
        rawHex: String
    ): ParsedNdefRecord {
        return when {
            typeBytes.contentEquals(NdefRecord.RTD_TEXT) -> ParsedNdefRecord(
                tnf = record.tnf,
                typeName = "Text",
                payloadText = decodeTextPayload(payload),
                rawHex = rawHex
            )

            typeBytes.contentEquals(NdefRecord.RTD_URI) -> ParsedNdefRecord(
                tnf = record.tnf,
                typeName = "URI",
                uri = decodeUriPayload(record, payload),
                rawHex = rawHex
            )

            typeBytes.contentEquals(NdefRecord.RTD_SMART_POSTER) -> {
                val embeddedSummary = runCatching {
                    val nested = NdefMessage(payload)
                    parseMessage(nested).joinToString(" | ") { item ->
                        item.uri ?: item.payloadText ?: item.typeName
                    }
                }.getOrNull()
                ParsedNdefRecord(
                    tnf = record.tnf,
                    typeName = "Smart Poster",
                    payloadText = embeddedSummary,
                    rawHex = rawHex
                )
            }

            else -> {
                val typeLabel = decodeSafely(typeBytes, Charsets.US_ASCII) ?: "Well-Known"
                ParsedNdefRecord(
                    tnf = record.tnf,
                    typeName = "Well-Known ($typeLabel)",
                    payloadText = decodeSafely(payload, Charsets.UTF_8),
                    rawHex = rawHex
                )
            }
        }
    }

    private fun decodeTextPayload(payload: ByteArray): String? {
        if (payload.isEmpty()) return null
        val status = payload[0].toInt() and 0xFF
        val isUtf16 = (status and 0x80) != 0
        val languageCodeLength = status and 0x3F
        val textOffset = 1 + languageCodeLength
        if (textOffset > payload.size) return null
        if (textOffset == payload.size) return ""

        val charset = if (isUtf16) Charsets.UTF_16 else Charsets.UTF_8
        return runCatching {
            String(payload, textOffset, payload.size - textOffset, charset)
        }.getOrNull()
    }

    private fun decodeUriPayload(record: NdefRecord, payload: ByteArray): String? {
        if (payload.isEmpty()) {
            return runCatching { record.toUri()?.toString() }.getOrNull()
        }
        val prefixCode = payload[0].toInt() and 0xFF
        val prefix = if (prefixCode in URI_PREFIX_MAP.indices) URI_PREFIX_MAP[prefixCode] else ""
        val suffix = runCatching {
            String(payload, 1, payload.size - 1, Charsets.UTF_8)
        }.getOrNull() ?: return null
        return prefix + suffix
    }

    private fun isTextualMime(mimeType: String): Boolean {
        val normalized = mimeType.lowercase()
        return normalized.startsWith("text/") ||
            normalized == "application/json" ||
            normalized == "application/xml" ||
            normalized.endsWith("+json") ||
            normalized.endsWith("+xml")
    }

    private fun decodeSafely(bytes: ByteArray, charset: Charset): String? {
        if (bytes.isEmpty()) return null
        return runCatching { String(bytes, charset) }.getOrNull()
    }
}

/**
 * Formats this byte array as an uppercase hexadecimal string joined by [separator].
 */
internal fun ByteArray.toHexString(separator: String = ""): String {
    if (isEmpty()) return ""
    return joinToString(separator) { byte -> "%02X".format(byte.toInt() and 0xFF) }
}
