package com.example.droidsample.nfc

import android.os.Build

/**
 * Spatial coordinates of a single NFC antenna on the device chassis (API 34+).
 *
 * @property locationX Horizontal offset in millimeters from the device origin.
 * @property locationY Vertical offset in millimeters from the device origin.
 */
data class NfcAntennaPoint(
    val locationX: Int,
    val locationY: Int,
)

/**
 * Snapshot of [android.nfc.NfcAntennaInfo] describing physical device dimensions and antenna positions.
 *
 * @property deviceWidthMm Device width in millimeters.
 * @property deviceHeightMm Device height in millimeters.
 * @property isFoldable Whether the device is foldable.
 * @property antennas List of available NFC antenna coordinates.
 */
data class NfcAntennaSnapshot(
    val deviceWidthMm: Int,
    val deviceHeightMm: Int,
    val isFoldable: Boolean,
    val antennas: List<NfcAntennaPoint> = emptyList(),
)

/**
 * Current state of the device's NFC hardware and active reader/HCE capabilities.
 *
 * @property supported Whether NFC hardware is present.
 * @property enabled Whether the NFC adapter is currently enabled.
 * @property readerModeActive Whether ReaderMode polling is currently active.
 * @property hceSupported Whether ISO-DEP Host Card Emulation is supported.
 * @property secureNfcSupported Whether Secure NFC (screen-unlocked requirement) is supported (API 29+).
 * @property secureNfcEnabled Whether Secure NFC is currently enabled (API 29+).
 * @property readerOptionSupported Whether the NFC Reader Option toggle is supported (API 34+).
 * @property readerOptionEnabled Whether the NFC Reader Option is currently enabled (API 34+).
 * @property observeModeSupported Whether HCE Observe Mode is supported (API 35+).
 * @property observeModeEnabled Whether HCE Observe Mode is currently enabled (API 35+).
 * @property tagIntentAppPreferenceSupported Whether per-app tag intent preference is supported (API 35+).
 * @property tagIntentAllowed Whether tag intents are currently allowed for this app (API 35+).
 * @property antennaInfo Physical NFC antenna geometry snapshot if available (API 34+).
 * @property nfcFCardEmulationSupported Whether NFC-F (FeliCa) HCE is supported.
 * @property nfcFSystemCode Registered NFC-F system code for [DroidHostApduService], if any.
 * @property nfcFNfcid2 Registered NFC-F NFCID2 for [DroidHostApduService], if any.
 * @property discoveryTechActive Whether custom discovery technology override is active (API 35+).
 * @property lastError Most recent error message, if any.
 */
data class NfcHardwareStatus(
    val supported: Boolean = false,
    val enabled: Boolean = false,
    val readerModeActive: Boolean = false,
    val hceSupported: Boolean = false,
    val secureNfcSupported: Boolean = false,
    val secureNfcEnabled: Boolean = false,
    val readerOptionSupported: Boolean = false,
    val readerOptionEnabled: Boolean = false,
    val observeModeSupported: Boolean = false,
    val observeModeEnabled: Boolean = false,
    val tagIntentAppPreferenceSupported: Boolean = false,
    val tagIntentAllowed: Boolean = false,
    val antennaInfo: NfcAntennaSnapshot? = null,
    val nfcFCardEmulationSupported: Boolean = false,
    val nfcFSystemCode: String? = null,
    val nfcFNfcid2: String? = null,
    val discoveryTechActive: Boolean = false,
    val lastError: String? = null,
)

/**
 * Snapshot of a discovered NFC tag and its inspected technologies and NDEF records.
 *
 * @property uidHex Colon-separated hexadecimal tag UID.
 * @property techList Short names of technologies advertised by the tag.
 * @property tagType Human-readable tag classification.
 * @property maxSizeBytes Maximum NDEF payload capacity in bytes, if applicable.
 * @property isWritable Whether the tag is writable or NDEF-formatable.
 * @property ndefRecords Parsed NDEF records read from the tag.
 * @property techDetails Per-technology diagnostic parameter strings.
 * @property scannedAtMs Epoch timestamp in milliseconds when the tag was discovered.
 */
data class ScannedNfcTagInfo(
    val uidHex: String,
    val techList: List<String>,
    val tagType: String,
    val maxSizeBytes: Int? = null,
    val isWritable: Boolean = false,
    val ndefRecords: List<ParsedNdefRecord> = emptyList(),
    val techDetails: Map<String, String> = emptyMap(),
    val scannedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Decoded representation of a single [android.nfc.NdefRecord].
 *
 * @property tnf Type Name Format code.
 * @property typeName Human-readable record type name.
 * @property payloadText Decoded UTF-8/UTF-16 text payload, if applicable.
 * @property uri Decoded URI string, if applicable.
 * @property mimeType MIME media type string, if applicable.
 * @property rawHex Space-separated hexadecimal payload bytes.
 */
data class ParsedNdefRecord(
    val tnf: Short,
    val typeName: String,
    val payloadText: String? = null,
    val uri: String? = null,
    val mimeType: String? = null,
    val rawHex: String = "",
)

/**
 * Record of a single APDU command/response exchange handled by [DroidHostApduService].
 *
 * @property timestampMs Epoch timestamp in milliseconds when the exchange occurred.
 * @property commandHex Command APDU bytes formatted as hex.
 * @property responseHex Response APDU bytes formatted as hex.
 * @property statusWord Two-byte ISO 7816-4 status word hex.
 * @property description Human-readable summary of the command or deactivation event.
 */
data class ApduExchangeLog(
    val timestampMs: Long,
    val commandHex: String,
    val responseHex: String,
    val statusWord: String,
    val description: String,
)

/**
 * Log entry representing an NFC polling loop frame observed via [android.nfc.cardemulation.PollingFrame] (API 35+).
 *
 * @property timestampMs Wall-clock epoch timestamp in milliseconds when the frame was recorded.
 * @property frameType Polling frame type label (A, B, F, ON, OFF, UNKNOWN).
 * @property dataHex Raw polling frame payload bytes in hex.
 * @property vendorSpecificGain Vendor-specific field gain measurement.
 * @property triggeredAutoTransact Whether this frame triggered an automatic transaction.
 * @property deviceTimestampNs Monotonic device timestamp in nanoseconds from [android.nfc.cardemulation.PollingFrame.getTimestamp].
 */
data class PollingFrameLog(
    val timestampMs: Long,
    val frameType: String,
    val dataHex: String,
    val vendorSpecificGain: Int,
    val triggeredAutoTransact: Boolean,
    val deviceTimestampNs: Long,
)

/**
 * Configuration flags for [NfcReaderModeManager.enableReaderMode].
 *
 * @property includeNfcA Poll for ISO 14443-3A tags.
 * @property includeNfcB Poll for ISO 14443-3B tags.
 * @property includeNfcF Poll for JIS 6319-4 (FeliCa) tags.
 * @property includeNfcV Poll for ISO 15693 tags.
 * @property includeNfcBarcode Poll for NFC Barcode tags.
 * @property skipNdefCheck Skip automatic NDEF read on tag discovery.
 * @property noPlatformSounds Suppress system discovery sound.
 * @property presenceCheckDelayMs Optional presence check interval in milliseconds.
 */
data class NfcReaderModeConfig(
    val includeNfcA: Boolean = true,
    val includeNfcB: Boolean = true,
    val includeNfcF: Boolean = true,
    val includeNfcV: Boolean = true,
    val includeNfcBarcode: Boolean = false,
    val skipNdefCheck: Boolean = false,
    val noPlatformSounds: Boolean = false,
    val presenceCheckDelayMs: Int? = null,
)

/**
 * Outcome of an NDEF write attempt against a discovered tag.
 */
sealed interface NfcWriteResult {
    /**
     * NDEF write succeeded.
     *
     * @property uidHex UID of the target tag.
     * @property bytesWritten Total NDEF message byte length written.
     */
    data class Success(val uidHex: String, val bytesWritten: Int) : NfcWriteResult

    /**
     * NDEF write failed.
     *
     * @property reason Human-readable failure summary.
     * @property cause Underlying exception, if any.
     */
    data class Failure(val reason: String, val cause: Throwable? = null) : NfcWriteResult
}

/**
 * Snapshot of a single OMAPI Secure Element [android.se.omapi.Reader] (API 28+).
 *
 * @property name Reader name (e.g., `eSE1`, `SIM1`, `SIM2`, `SD`).
 * @property secureElementPresent Whether a Secure Element is currently inserted/present.
 * @property atrHex Answer-To-Reset (ATR) bytes in hex if a session could be opened.
 * @property error Error message encountered while inspecting this reader, if any.
 */
data class OmapiReaderSnapshot(
    val name: String,
    val secureElementPresent: Boolean,
    val atrHex: String? = null,
    val error: String? = null,
)

/**
 * Result of an OMAPI APDU probe against a [android.se.omapi.Channel].
 *
 * @property readerName Target OMAPI reader name.
 * @property channelType Channel kind (`Logical` or `Basic`).
 * @property selectResponseHex Select response bytes from `Channel.getSelectResponse()`, if any.
 * @property responseHex Transmit response APDU bytes in hex.
 * @property success Whether the APDU transmission succeeded.
 * @property message Human-readable status or error message.
 */
data class OmapiApduProbeResult(
    val readerName: String,
    val channelType: String,
    val selectResponseHex: String? = null,
    val responseHex: String = "",
    val success: Boolean,
    val message: String,
)

/**
 * Aggregated state of [OmapiInspector] for `android.se.omapi.*` diagnostics.
 *
 * @property supported Whether OMAPI is supported on this Android version (API 28+).
 * @property connected Whether [android.se.omapi.SEService] is currently connected.
 * @property serviceVersion OMAPI service version string.
 * @property readers Discovered Secure Element readers and their ATR snapshots.
 * @property lastProbe Outcome of the most recent APDU probe, if any.
 * @property statusMessage Status or diagnostic message for the OMAPI session.
 */
data class OmapiState(
    val supported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
    val connected: Boolean = false,
    val serviceVersion: String? = null,
    val readers: List<OmapiReaderSnapshot> = emptyList(),
    val lastProbe: OmapiApduProbeResult? = null,
    val statusMessage: String? = null,
)
