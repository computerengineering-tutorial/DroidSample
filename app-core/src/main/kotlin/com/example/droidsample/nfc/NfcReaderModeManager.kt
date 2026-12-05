package com.example.droidsample.nfc

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.nfc.FormatException
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.nfc.tech.NfcA
import android.nfc.tech.NfcB
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Manages [NfcAdapter] ReaderMode lifecycle, multi-technology tag inspection, and NDEF tag writing.
 */
class NfcReaderModeManager(context: Context) {

    private val appContext: Context = context.applicationContext
    private val nfcAdapter: NfcAdapter? = runCatching {
        NfcAdapter.getDefaultAdapter(appContext)
    }.getOrNull()

    private val _hardwareStatus = MutableStateFlow(readHardwareStatus(readerModeActive = false))
    val hardwareStatus: StateFlow<NfcHardwareStatus> = _hardwareStatus.asStateFlow()

    private val _scannedTag = MutableStateFlow<ScannedNfcTagInfo?>(null)
    val scannedTag: StateFlow<ScannedNfcTagInfo?> = _scannedTag.asStateFlow()

    private val _writeResult = MutableStateFlow<NfcWriteResult?>(null)
    val writeResult: StateFlow<NfcWriteResult?> = _writeResult.asStateFlow()

    @Volatile
    private var pendingWriteMessage: NdefMessage? = null

    @Volatile
    private var activeConfig: NfcReaderModeConfig = NfcReaderModeConfig()

    /**
     * Refreshes [hardwareStatus] from the system [NfcAdapter] and [PackageManager].
     */
    fun refreshHardwareStatus(): NfcHardwareStatus {
        val updated = readHardwareStatus(readerModeActive = _hardwareStatus.value.readerModeActive)
        _hardwareStatus.value = updated
        return updated
    }

    /**
     * Enables NFC ReaderMode on [activity] with the requested [config] flags.
     */
    fun enableReaderMode(
        activity: Activity,
        config: NfcReaderModeConfig = NfcReaderModeConfig()
    ): Result<Unit> {
        val adapter = nfcAdapter
            ?: return failWithStatus("NFC hardware is not available on this device.")
        if (!adapter.isEnabled) {
            return failWithStatus("NFC is currently disabled in system settings.")
        }

        val flags = buildReaderFlags(config)
        if (flags == 0) {
            return failWithStatus("At least one NFC technology flag must be enabled.")
        }

        val extras = config.presenceCheckDelayMs?.let { delay ->
            Bundle().apply {
                putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, delay)
            }
        }

        return runCatching {
            activeConfig = config
            adapter.enableReaderMode(
                activity,
                { tag -> onTagDiscovered(tag) },
                flags,
                extras
            )
            _hardwareStatus.value = readHardwareStatus(readerModeActive = true)
        }.onFailure { error ->
            _hardwareStatus.update {
                it.copy(
                    readerModeActive = false,
                    lastError = error.message ?: "Failed to enable NFC ReaderMode"
                )
            }
        }
    }

    /**
     * Disables NFC ReaderMode on [activity].
     */
    fun disableReaderMode(activity: Activity) {
        runCatching {
            nfcAdapter?.disableReaderMode(activity)
        }
        _hardwareStatus.value = readHardwareStatus(readerModeActive = false)
    }

    /**
     * Queues an [NdefMessage] to be written automatically on the next discovered tag,
     * or clears the pending write when null is passed.
     */
    fun setPendingWriteMessage(message: NdefMessage?) {
        pendingWriteMessage = message
        if (message == null) {
            _writeResult.value = null
        }
    }

    fun clearScannedTag() {
        _scannedTag.value = null
    }

    fun clearWriteResult() {
        _writeResult.value = null
    }

    /**
     * Writes [message] to a writable [Ndef] or [NdefFormatable] [tag] on [Dispatchers.IO].
     */
    suspend fun writeNdefMessage(tag: Tag, message: NdefMessage): Result<Unit> =
        withContext(Dispatchers.IO) {
            writeNdefBlocking(tag, message)
        }

    private fun onTagDiscovered(tag: Tag) {
        val pending = pendingWriteMessage
        if (pending != null) {
            val uidHex = tag.id?.toHexString(separator = ":") ?: ""
            val result = writeNdefBlocking(tag, pending)
            _writeResult.value = result.fold(
                onSuccess = {
                    pendingWriteMessage = null
                    NfcWriteResult.Success(
                        uidHex = uidHex,
                        bytesWritten = pending.toByteArray().size
                    )
                },
                onFailure = { error ->
                    NfcWriteResult.Failure(
                        reason = error.message ?: "Failed to write NDEF message",
                        cause = error
                    )
                }
            )
        }

        val info = inspectTag(tag, skipNdefCheck = activeConfig.skipNdefCheck)
        _scannedTag.value = info
    }

    private fun inspectTag(tag: Tag, skipNdefCheck: Boolean): ScannedNfcTagInfo {
        val uidHex = tag.id?.toHexString(separator = ":") ?: ""
        val rawTechs = tag.techList?.toList().orEmpty()
        val shortTechs = rawTechs.map { it.substringAfterLast('.') }
        val techDetails = linkedMapOf<String, String>()

        var tagType = shortTechs.firstOrNull() ?: "Unknown"
        var maxSizeBytes: Int? = null
        var isWritable = false
        var ndefRecords: List<ParsedNdefRecord> = emptyList()

        Ndef.get(tag)?.let { ndef ->
            tagType = formatNdefType(ndef.type)
            maxSizeBytes = ndef.maxSize
            isWritable = ndef.isWritable
            techDetails["Ndef"] = "type=${ndef.type}, maxSize=${ndef.maxSize}, writable=${ndef.isWritable}"

            val cached = ndef.cachedNdefMessage
            val resolvedMessage = if (cached != null) {
                cached
            } else if (!skipNdefCheck) {
                readNdefMessageSafely(ndef)
            } else {
                null
            }
            ndefRecords = NdefPayloadCodec.parseMessage(resolvedMessage)
        }

        if (Ndef.get(tag) == null && NdefFormatable.get(tag) != null) {
            isWritable = true
            techDetails["NdefFormatable"] = "Unformatted tag can be formatted to NDEF"
        }

        IsoDep.get(tag)?.let { isoDep ->
            val hist = isoDep.historicalBytes?.toHexString(" ")?.ifEmpty { "none" } ?: "none"
            val hiLayer = isoDep.hiLayerResponse?.toHexString(" ")?.ifEmpty { "none" } ?: "none"
            techDetails["IsoDep"] =
                "maxTransceive=${isoDep.maxTransceiveLength}, extApdu=${isoDep.isExtendedLengthApduSupported}, hist=$hist, hiLayer=$hiLayer"
            if (Ndef.get(tag) == null) tagType = "ISO-DEP (ISO 14443-4)"
        }

        NfcA.get(tag)?.let { nfcA ->
            val atqa = nfcA.atqa?.toHexString(" ") ?: ""
            val sak = "%04X".format(nfcA.sak.toInt() and 0xFFFF)
            techDetails["NfcA"] = "ATQA=$atqa, SAK=$sak, maxTransceive=${nfcA.maxTransceiveLength}"
        }

        NfcB.get(tag)?.let { nfcB ->
            val appData = nfcB.applicationData?.toHexString(" ") ?: ""
            val proto = nfcB.protocolInfo?.toHexString(" ") ?: ""
            techDetails["NfcB"] = "appData=$appData, proto=$proto, maxTransceive=${nfcB.maxTransceiveLength}"
        }

        NfcF.get(tag)?.let { nfcF ->
            val mfg = nfcF.manufacturer?.toHexString(" ") ?: ""
            val sys = nfcF.systemCode?.toHexString(" ") ?: ""
            techDetails["NfcF"] = "manufacturer=$mfg, systemCode=$sys, maxTransceive=${nfcF.maxTransceiveLength}"
        }

        NfcV.get(tag)?.let { nfcV ->
            techDetails["NfcV"] =
                "dsfId=%02X, respFlags=%02X, maxTransceive=${nfcV.maxTransceiveLength}".format(
                    nfcV.dsfId.toInt() and 0xFF,
                    nfcV.responseFlags.toInt() and 0xFF
                )
        }

        MifareClassic.get(tag)?.let { mifare ->
            val mifareType = when (mifare.type) {
                MifareClassic.TYPE_CLASSIC -> "Classic"
                MifareClassic.TYPE_PLUS -> "Plus"
                MifareClassic.TYPE_PRO -> "Pro"
                else -> "Unknown"
            }
            techDetails["MifareClassic"] =
                "type=$mifareType, size=${mifare.size}, sectors=${mifare.sectorCount}, blocks=${mifare.blockCount}"
            if (Ndef.get(tag) == null) tagType = "MIFARE $mifareType"
        }

        MifareUltralight.get(tag)?.let { ultralight ->
            val ulType = when (ultralight.type) {
                MifareUltralight.TYPE_ULTRALIGHT -> "Ultralight"
                MifareUltralight.TYPE_ULTRALIGHT_C -> "Ultralight C"
                else -> "Unknown"
            }
            techDetails["MifareUltralight"] =
                "type=$ulType, maxTransceive=${ultralight.maxTransceiveLength}"
            if (Ndef.get(tag) == null) tagType = "MIFARE $ulType"
        }

        return ScannedNfcTagInfo(
            uidHex = uidHex,
            techList = shortTechs,
            tagType = tagType,
            maxSizeBytes = maxSizeBytes,
            isWritable = isWritable,
            ndefRecords = ndefRecords,
            techDetails = techDetails
        )
    }

    private fun readNdefMessageSafely(ndef: Ndef): NdefMessage? {
        return try {
            ndef.connect()
            ndef.ndefMessage
        } catch (_: IOException) {
            null
        } catch (_: FormatException) {
            null
        } catch (_: SecurityException) {
            null
        } finally {
            runCatching { ndef.close() }
        }
    }

    private fun writeNdefBlocking(tag: Tag, message: NdefMessage): Result<Unit> {
        val payloadSize = message.toByteArray().size

        Ndef.get(tag)?.let { ndef ->
            return try {
                ndef.connect()
                if (!ndef.isWritable) {
                    return Result.failure(IllegalStateException("Tag is read-only."))
                }
                if (payloadSize > ndef.maxSize) {
                    return Result.failure(
                        IllegalArgumentException(
                            "NDEF message ($payloadSize bytes) exceeds tag capacity (${ndef.maxSize} bytes)."
                        )
                    )
                }
                ndef.writeNdefMessage(message)
                Result.success(Unit)
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: FormatException) {
                Result.failure(e)
            } catch (e: SecurityException) {
                Result.failure(e)
            } finally {
                runCatching { ndef.close() }
            }
        }

        NdefFormatable.get(tag)?.let { formatable ->
            return try {
                formatable.connect()
                formatable.format(message)
                Result.success(Unit)
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: FormatException) {
                Result.failure(e)
            } catch (e: SecurityException) {
                Result.failure(e)
            } finally {
                runCatching { formatable.close() }
            }
        }

        return Result.failure(
            IllegalStateException("Tag does not support NDEF or NdefFormatable.")
        )
    }

    private fun buildReaderFlags(config: NfcReaderModeConfig): Int {
        var flags = 0
        if (config.includeNfcA) flags = flags or NfcAdapter.FLAG_READER_NFC_A
        if (config.includeNfcB) flags = flags or NfcAdapter.FLAG_READER_NFC_B
        if (config.includeNfcF) flags = flags or NfcAdapter.FLAG_READER_NFC_F
        if (config.includeNfcV) flags = flags or NfcAdapter.FLAG_READER_NFC_V
        if (config.skipNdefCheck) flags = flags or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        if (config.noPlatformSounds) flags = flags or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        return flags
    }

    private fun readHardwareStatus(readerModeActive: Boolean): NfcHardwareStatus {
        val pm = appContext.packageManager
        val hasNfcFeature = pm.hasSystemFeature(PackageManager.FEATURE_NFC)
        val hasHceFeature = pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
        val adapter = nfcAdapter

        val secureSupported = if (adapter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { adapter.isSecureNfcSupported }.getOrDefault(false)
        } else {
            false
        }
        val secureEnabled = if (secureSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { adapter?.isSecureNfcEnabled ?: false }.getOrDefault(false)
        } else {
            false
        }

        return NfcHardwareStatus(
            supported = hasNfcFeature || adapter != null,
            enabled = adapter?.isEnabled == true,
            readerModeActive = readerModeActive && adapter?.isEnabled == true,
            hceSupported = hasHceFeature,
            secureNfcSupported = secureSupported,
            secureNfcEnabled = secureEnabled
        )
    }

    private fun failWithStatus(message: String): Result<Unit> {
        _hardwareStatus.value = readHardwareStatus(readerModeActive = false).copy(lastError = message)
        return Result.failure(IllegalStateException(message))
    }

    private fun formatNdefType(type: String): String = when (type) {
        Ndef.NFC_FORUM_TYPE_1 -> "NFC Forum Type 1"
        Ndef.NFC_FORUM_TYPE_2 -> "NFC Forum Type 2"
        Ndef.NFC_FORUM_TYPE_3 -> "NFC Forum Type 3"
        Ndef.NFC_FORUM_TYPE_4 -> "NFC Forum Type 4"
        Ndef.MIFARE_CLASSIC -> "MIFARE Classic (NDEF)"
        else -> type.ifBlank { "NDEF" }
    }
}
