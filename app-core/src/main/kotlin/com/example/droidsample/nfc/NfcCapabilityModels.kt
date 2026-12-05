package com.example.droidsample.nfc

/**
 * Current state of the device's NFC hardware and active reader/HCE capabilities.
 */
data class NfcHardwareStatus(
    val supported: Boolean = false,
    val enabled: Boolean = false,
    val readerModeActive: Boolean = false,
    val hceSupported: Boolean = false,
    val secureNfcSupported: Boolean = false,
    val secureNfcEnabled: Boolean = false,
    val lastError: String? = null
)

/**
 * Snapshot of a discovered NFC tag and its inspected technologies and NDEF records.
 */
data class ScannedNfcTagInfo(
    val uidHex: String,
    val techList: List<String>,
    val tagType: String,
    val maxSizeBytes: Int? = null,
    val isWritable: Boolean = false,
    val ndefRecords: List<ParsedNdefRecord> = emptyList(),
    val techDetails: Map<String, String> = emptyMap(),
    val scannedAtMs: Long = System.currentTimeMillis()
)

/**
 * Decoded representation of a single [android.nfc.NdefRecord].
 */
data class ParsedNdefRecord(
    val tnf: Short,
    val typeName: String,
    val payloadText: String? = null,
    val uri: String? = null,
    val mimeType: String? = null,
    val rawHex: String = ""
)

/**
 * Record of a single APDU command/response exchange handled by [DroidHostApduService].
 */
data class ApduExchangeLog(
    val timestampMs: Long,
    val commandHex: String,
    val responseHex: String,
    val statusWord: String,
    val description: String
)

/**
 * Configuration flags for [NfcReaderModeManager.enableReaderMode].
 */
data class NfcReaderModeConfig(
    val includeNfcA: Boolean = true,
    val includeNfcB: Boolean = true,
    val includeNfcF: Boolean = true,
    val includeNfcV: Boolean = true,
    val skipNdefCheck: Boolean = false,
    val noPlatformSounds: Boolean = false,
    val presenceCheckDelayMs: Int? = null
)

/**
 * Outcome of an NDEF write attempt against a discovered tag.
 */
sealed interface NfcWriteResult {
    data class Success(val uidHex: String, val bytesWritten: Int) : NfcWriteResult
    data class Failure(val reason: String, val cause: Throwable? = null) : NfcWriteResult
}
