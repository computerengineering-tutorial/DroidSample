package com.example.droidsample.nfc

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.nfc.FormatException
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.cardemulation.NfcFCardEmulation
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
import androidx.annotation.RequiresApi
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
    /** Observable NFC hardware, antenna, and capability state. */
    val hardwareStatus: StateFlow<NfcHardwareStatus> = _hardwareStatus.asStateFlow()

    private val _scannedTag = MutableStateFlow<ScannedNfcTagInfo?>(null)

    /** Most recently discovered and inspected NFC tag snapshot. */
    val scannedTag: StateFlow<ScannedNfcTagInfo?> = _scannedTag.asStateFlow()

    private val _writeResult = MutableStateFlow<NfcWriteResult?>(null)

    /** Outcome of the latest NDEF write attempt. */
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

    /** Clears the most recently scanned tag snapshot. */
    fun clearScannedTag() {
        _scannedTag.value = null
    }

    /** Clears the latest NDEF write result banner state. */
    fun clearWriteResult() {
        _writeResult.value = null
    }

    /**
     * Toggles HCE Observe Mode on [NfcAdapter] (API 35+) and refreshes [hardwareStatus].
     */
    fun setObserveModeEnabled(enabled: Boolean): Result<Boolean> {
        val adapter = nfcAdapter
            ?: return failWithStatus("NFC hardware is not available.").let { Result.failure(it.exceptionOrNull()!!) }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("Observe Mode requires Android 15 (API 35+)."))
        }
        return setObserveModeInternal(adapter, enabled)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun setObserveModeInternal(adapter: NfcAdapter, enabled: Boolean): Result<Boolean> {
        return runCatching {
            val changed = adapter.setObserveModeEnabled(enabled)
            _hardwareStatus.value = readHardwareStatus(readerModeActive = _hardwareStatus.value.readerModeActive)
            changed
        }.onFailure { err ->
            _hardwareStatus.update { it.copy(lastError = "Observe Mode failed: ${err.message}") }
        }
    }

    /**
     * Applies custom [pollTech] and [listenTech] discovery technology flags on [activity] (API 35+).
     */
    fun applyDiscoveryTechnology(activity: Activity, pollTech: Int, listenTech: Int): Result<Unit> {
        val adapter = nfcAdapter
            ?: return Result.failure(IllegalStateException("NFC hardware is not available."))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("setDiscoveryTechnology requires API 35+."))
        }
        return applyDiscoveryTechInternal(adapter, activity, pollTech, listenTech)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun applyDiscoveryTechInternal(
        adapter: NfcAdapter,
        activity: Activity,
        pollTech: Int,
        listenTech: Int,
    ): Result<Unit> {
        return runCatching {
            adapter.setDiscoveryTechnology(activity, pollTech, listenTech)
            _hardwareStatus.value = readHardwareStatus(readerModeActive = _hardwareStatus.value.readerModeActive)
                .copy(discoveryTechActive = true)
        }.onFailure { err ->
            _hardwareStatus.update { it.copy(lastError = "Discovery tech override failed: ${err.message}") }
        }
    }

    /**
     * Resets any custom discovery technology override on [activity] (API 35+).
     */
    fun resetDiscoveryTechnology(activity: Activity): Result<Unit> {
        val adapter = nfcAdapter
            ?: return Result.failure(IllegalStateException("NFC hardware is not available."))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("resetDiscoveryTechnology requires API 35+."))
        }
        return resetDiscoveryTechInternal(adapter, activity)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun resetDiscoveryTechInternal(adapter: NfcAdapter, activity: Activity): Result<Unit> {
        return runCatching {
            adapter.resetDiscoveryTechnology(activity)
            _hardwareStatus.value = readHardwareStatus(readerModeActive = _hardwareStatus.value.readerModeActive)
                .copy(discoveryTechActive = false)
        }.onFailure { err ->
            _hardwareStatus.update { it.copy(lastError = "Reset discovery tech failed: ${err.message}") }
        }
    }

    /**
     * Returns the list of [NfcAdapter] broadcast and intent actions monitored/supported by Android NFC.
     */
    fun getAdapterBroadcastActions(): List<String> = buildList {
        add(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
        add(NfcAdapter.ACTION_NDEF_DISCOVERED)
        add(NfcAdapter.ACTION_TECH_DISCOVERED)
        add(NfcAdapter.ACTION_TAG_DISCOVERED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(NfcAdapter.ACTION_PREFERRED_PAYMENT_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            add(NfcAdapter.ACTION_TRANSACTION_DETECTED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            add(NfcAdapter.ACTION_CHANGE_TAG_INTENT_PREFERENCE)
        }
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
            val canMakeRo = runCatching { ndef.canMakeReadOnly() }.getOrDefault(false)

            val cached = ndef.cachedNdefMessage
            val resolvedMessage = if (cached != null) {
                cached
            } else if (!skipNdefCheck) {
                readNdefMessageSafely(ndef)
            } else {
                null
            }
            val msgLen = resolvedMessage?.byteArrayLength ?: 0
            techDetails["Ndef"] =
                "type=${ndef.type}, maxSize=${ndef.maxSize}, writable=${ndef.isWritable}, canMakeReadOnly=$canMakeRo, msgBytes=$msgLen, connected=${ndef.isConnected}"
            ndefRecords = NdefPayloadCodec.parseMessage(resolvedMessage)
        }

        if (Ndef.get(tag) == null && NdefFormatable.get(tag) != null) {
            val formatable = NdefFormatable.get(tag)
            isWritable = true
            techDetails["NdefFormatable"] =
                "Unformatted tag can be formatted to NDEF (connected=${formatable?.isConnected == true}, hasTag=${formatable?.tag != null})"
        }

        IsoDep.get(tag)?.let { isoDep ->
            val hist = isoDep.historicalBytes?.toHexString(" ")?.ifEmpty { "none" } ?: "none"
            val hiLayer = isoDep.hiLayerResponse?.toHexString(" ")?.ifEmpty { "none" } ?: "none"
            val timeoutMs = runCatching { isoDep.timeout }.getOrDefault(-1)
            techDetails["IsoDep"] =
                "maxTransceive=${isoDep.maxTransceiveLength}, extApdu=${isoDep.isExtendedLengthApduSupported}, timeout=${timeoutMs}ms, connected=${isoDep.isConnected}, hist=$hist, hiLayer=$hiLayer"
            if (Ndef.get(tag) == null) tagType = "ISO-DEP (ISO 14443-4)"
        }

        NfcA.get(tag)?.let { nfcA ->
            val atqa = nfcA.atqa?.toHexString(" ") ?: ""
            val sak = "%04X".format(nfcA.sak.toInt() and 0xFFFF)
            val timeoutMs = runCatching { nfcA.timeout }.getOrDefault(-1)
            techDetails["NfcA"] =
                "ATQA=$atqa, SAK=$sak, maxTransceive=${nfcA.maxTransceiveLength}, timeout=${timeoutMs}ms, connected=${nfcA.isConnected}"
        }

        NfcB.get(tag)?.let { nfcB ->
            val appData = nfcB.applicationData?.toHexString(" ") ?: ""
            val proto = nfcB.protocolInfo?.toHexString(" ") ?: ""
            techDetails["NfcB"] =
                "appData=$appData, proto=$proto, maxTransceive=${nfcB.maxTransceiveLength}, connected=${nfcB.isConnected}"
        }

        NfcF.get(tag)?.let { nfcF ->
            val mfg = nfcF.manufacturer?.toHexString(" ") ?: ""
            val sys = nfcF.systemCode?.toHexString(" ") ?: ""
            val timeoutMs = runCatching { nfcF.timeout }.getOrDefault(-1)
            techDetails["NfcF"] =
                "manufacturer=$mfg, systemCode=$sys, maxTransceive=${nfcF.maxTransceiveLength}, timeout=${timeoutMs}ms, connected=${nfcF.isConnected}"
        }

        NfcV.get(tag)?.let { nfcV ->
            techDetails["NfcV"] =
                "dsfId=%02X, respFlags=%02X, maxTransceive=${nfcV.maxTransceiveLength}, connected=${nfcV.isConnected}".format(
                    nfcV.dsfId.toInt() and 0xFF,
                    nfcV.responseFlags.toInt() and 0xFF,
                )
        }

        MifareClassic.get(tag)?.let { mifare ->
            val mifareType = when (mifare.type) {
                MifareClassic.TYPE_CLASSIC -> "Classic"
                MifareClassic.TYPE_PLUS -> "Plus"
                MifareClassic.TYPE_PRO -> "Pro"
                MifareClassic.TYPE_UNKNOWN -> "Unknown"
                else -> "Unknown"
            }
            val sizeLabel = when (mifare.size) {
                MifareClassic.SIZE_MINI -> "Mini (320B)"
                MifareClassic.SIZE_1K -> "1K"
                MifareClassic.SIZE_2K -> "2K"
                MifareClassic.SIZE_4K -> "4K"
                else -> "${mifare.size}B"
            }
            val sector0Blocks = runCatching { mifare.getBlockCountInSector(0) }.getOrDefault(0)
            val firstBlock = runCatching { mifare.sectorToBlock(0) }.getOrDefault(0)
            val block0Hex = readMifareSector0Block0Safely(mifare)
            techDetails["MifareClassic"] =
                "type=$mifareType, size=$sizeLabel, blockSize=${MifareClassic.BLOCK_SIZE}B, sectors=${mifare.sectorCount}, blocks=${mifare.blockCount}, s0Blocks=$sector0Blocks (start=$firstBlock), block0=${block0Hex ?: "locked"}"
            if (Ndef.get(tag) == null) tagType = "MIFARE $mifareType"
        }

        MifareUltralight.get(tag)?.let { ultralight ->
            val ulType = when (ultralight.type) {
                MifareUltralight.TYPE_ULTRALIGHT -> "Ultralight"
                MifareUltralight.TYPE_ULTRALIGHT_C -> "Ultralight C"
                MifareUltralight.TYPE_UNKNOWN -> "Unknown"
                else -> "Unknown"
            }
            val pages0to3 = readUltralightPage0Safely(ultralight)
            techDetails["MifareUltralight"] =
                "type=$ulType, pageSize=${MifareUltralight.PAGE_SIZE}B, maxTransceive=${ultralight.maxTransceiveLength}, pages0_3=${pages0to3 ?: "unreadable"}"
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

    private fun readMifareSector0Block0Safely(mifare: MifareClassic): String? {
        return try {
            mifare.connect()
            val sector = mifare.blockToSector(0)
            val authed = mifare.authenticateSectorWithKeyA(sector, MifareClassic.KEY_DEFAULT) ||
                mifare.authenticateSectorWithKeyA(sector, MifareClassic.KEY_NFC_FORUM) ||
                mifare.authenticateSectorWithKeyA(sector, MifareClassic.KEY_MIFARE_APPLICATION_DIRECTORY) ||
                mifare.authenticateSectorWithKeyB(sector, MifareClassic.KEY_DEFAULT)
            if (authed) mifare.readBlock(0).toHexString(" ") else null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { mifare.close() }
        }
    }

    private fun readUltralightPage0Safely(ultralight: MifareUltralight): String? {
        return try {
            ultralight.connect()
            ultralight.readPages(0).toHexString(" ")
        } catch (_: Exception) {
            null
        } finally {
            runCatching { ultralight.close() }
        }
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
        if (config.includeNfcBarcode) flags = flags or NfcAdapter.FLAG_READER_NFC_BARCODE
        if (config.skipNdefCheck) flags = flags or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        if (config.noPlatformSounds) flags = flags or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        return flags
    }

    private fun readHardwareStatus(
        readerModeActive: Boolean,
        discoveryTechActive: Boolean = false,
    ): NfcHardwareStatus {
        val pm = appContext.packageManager
        val hasNfcFeature = pm.hasSystemFeature(PackageManager.FEATURE_NFC)
        val hasHceFeature = pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
        val hasNfcFFeature = pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION_NFCF)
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

        val readerOptionSupported = if (adapter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { adapter.isReaderOptionSupported }.getOrDefault(false)
        } else {
            false
        }
        val readerOptionEnabled = if (readerOptionSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { adapter?.isReaderOptionEnabled ?: false }.getOrDefault(false)
        } else {
            false
        }

        val antennaInfo = if (adapter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                adapter.nfcAntennaInfo?.let { info ->
                    NfcAntennaSnapshot(
                        deviceWidthMm = info.deviceWidth,
                        deviceHeightMm = info.deviceHeight,
                        isFoldable = info.isDeviceFoldable,
                        antennas = info.availableNfcAntennas.map {
                            NfcAntennaPoint(locationX = it.locationX, locationY = it.locationY)
                        },
                    )
                }
            }.getOrNull()
        } else {
            null
        }

        val observeSupported = if (adapter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { adapter.isObserveModeSupported }.getOrDefault(false)
        } else {
            false
        }
        val observeEnabled = if (observeSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { adapter?.isObserveModeEnabled ?: false }.getOrDefault(false)
        } else {
            false
        }

        val tagIntentPrefSupported = if (adapter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { adapter.isTagIntentAppPreferenceSupported }.getOrDefault(false)
        } else {
            false
        }
        val tagIntentAllowed = if (tagIntentPrefSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { adapter?.isTagIntentAllowed ?: false }.getOrDefault(false)
        } else {
            false
        }

        var nfcFSystemCode: String? = null
        var nfcFNfcid2: String? = null
        if (adapter != null && hasNfcFFeature) {
            runCatching {
                val nfcF = NfcFCardEmulation.getInstance(adapter)
                val comp = ComponentName(appContext, DroidHostApduService::class.java)
                nfcFSystemCode = nfcF?.getSystemCodeForService(comp)
                nfcFNfcid2 = nfcF?.getNfcid2ForService(comp)
            }
        }

        return NfcHardwareStatus(
            supported = hasNfcFeature || adapter != null,
            enabled = adapter?.isEnabled == true,
            readerModeActive = readerModeActive && adapter?.isEnabled == true,
            hceSupported = hasHceFeature,
            secureNfcSupported = secureSupported,
            secureNfcEnabled = secureEnabled,
            readerOptionSupported = readerOptionSupported,
            readerOptionEnabled = readerOptionEnabled,
            observeModeSupported = observeSupported,
            observeModeEnabled = observeEnabled,
            tagIntentAppPreferenceSupported = tagIntentPrefSupported,
            tagIntentAllowed = tagIntentAllowed,
            antennaInfo = antennaInfo,
            nfcFCardEmulationSupported = hasNfcFFeature,
            nfcFSystemCode = nfcFSystemCode,
            nfcFNfcid2 = nfcFNfcid2,
            discoveryTechActive = discoveryTechActive,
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
