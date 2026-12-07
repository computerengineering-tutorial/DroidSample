package com.example.droidsample.nfc

import android.nfc.cardemulation.HostApduService
import android.nfc.cardemulation.PollingFrame
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.MessageDigest

/**
 * Shared singleton repository storing APDU command/response exchanges observed by [DroidHostApduService].
 */
object HceApduHistoryRepository {

    private const val MAX_LOG_ENTRIES = 200

    private val _logs = MutableStateFlow<List<ApduExchangeLog>>(emptyList())

    /** Observable list of recorded APDU command/response exchanges. */
    val logs: StateFlow<List<ApduExchangeLog>> = _logs.asStateFlow()

    private val _pollingFrames = MutableStateFlow<List<PollingFrameLog>>(emptyList())

    /** Observable list of recorded NFC polling loop frames (API 35+). */
    val pollingFrames: StateFlow<List<PollingFrameLog>> = _pollingFrames.asStateFlow()

    /** Appends an APDU exchange [log] entry to the history buffer. */
    fun recordExchange(log: ApduExchangeLog) {
        _logs.update { current ->
            (listOf(log) + current).take(MAX_LOG_ENTRIES)
        }
    }

    /** Appends a [PollingFrameLog] entry to the polling frame buffer. */
    fun recordPollingFrame(frame: PollingFrameLog) {
        _pollingFrames.update { current ->
            (listOf(frame) + current).take(MAX_LOG_ENTRIES)
        }
    }

    /** Clears all recorded APDU exchange logs. */
    fun clear() {
        _logs.value = emptyList()
    }

    /** Clears all recorded polling frame logs. */
    fun clearPollingFrames() {
        _pollingFrames.value = emptyList()
    }
}

/**
 * Host Card Emulation (HCE) service handling ISO 7816-4 `SELECT AID`, `READ BINARY`,
 * and custom DroidSample challenge-response APDUs.
 */
class DroidHostApduService : HostApduService() {

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (commandApdu == null || commandApdu.size < 4) {
            val response = SW_UNKNOWN
            logExchange(
                commandApdu = commandApdu ?: ByteArray(0),
                responseApdu = response,
                description = "Malformed APDU (< 4 bytes)"
            )
            return response
        }

        val cla = commandApdu[0].toInt() and 0xFF
        val ins = commandApdu[1].toInt() and 0xFF
        val p1 = commandApdu[2].toInt() and 0xFF
        val p2 = commandApdu[3].toInt() and 0xFF

        val (response, description) = when {
            cla == 0xFF && ins == 0xFF -> {
                notifyUnhandled()
                return ByteArray(0)
            }

            cla == 0x00 && ins == 0xA4 && p1 == 0x04 && p2 == 0x00 ->
                handleSelectAid(commandApdu)

            cla == 0x00 && ins == 0xB0 ->
                handleReadBinary(commandApdu, p1, p2)

            cla == 0x80 && ins == 0xCA && p1 == 0x00 && p2 == 0x00 ->
                handleChallengeResponse(commandApdu)

            else ->
                SW_UNKNOWN to "Unsupported APDU (CLA=%02X INS=%02X)".format(cla, ins)
        }

        logExchange(
            commandApdu = commandApdu,
            responseApdu = response,
            description = description
        )
        return response
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun processPollingFrames(frames: MutableList<PollingFrame>) {
        val nowMs = System.currentTimeMillis()
        frames.forEach { frame ->
            val typeLabel = when (frame.type) {
                PollingFrame.POLLING_LOOP_TYPE_A -> "TYPE_A"
                PollingFrame.POLLING_LOOP_TYPE_B -> "TYPE_B"
                PollingFrame.POLLING_LOOP_TYPE_F -> "TYPE_F"
                PollingFrame.POLLING_LOOP_TYPE_ON -> "FIELD_ON"
                PollingFrame.POLLING_LOOP_TYPE_OFF -> "FIELD_OFF"
                PollingFrame.POLLING_LOOP_TYPE_UNKNOWN -> "UNKNOWN"
                else -> "TYPE_${frame.type}"
            }
            HceApduHistoryRepository.recordPollingFrame(
                PollingFrameLog(
                    timestampMs = nowMs,
                    frameType = typeLabel,
                    dataHex = frame.data.toHexString(" "),
                    vendorSpecificGain = frame.vendorSpecificGain,
                    triggeredAutoTransact = frame.triggeredAutoTransact,
                    deviceTimestampNs = frame.timestamp,
                ),
            )
        }
    }

    override fun onDeactivated(reason: Int) {
        val reasonLabel = when (reason) {
            DEACTIVATION_LINK_LOSS -> "HCE deactivated: Link lost"
            DEACTIVATION_DESELECTED -> "HCE deactivated: Deselected"
            else -> "HCE deactivated (reason=$reason)"
        }
        HceApduHistoryRepository.recordExchange(
            ApduExchangeLog(
                timestampMs = System.currentTimeMillis(),
                commandHex = "",
                responseHex = "",
                statusWord = "",
                description = reasonLabel
            )
        )
    }

    private fun handleSelectAid(commandApdu: ByteArray): Pair<ByteArray, String> {
        if (commandApdu.size < 5) {
            return SW_FILE_NOT_FOUND to "SELECT AID missing Lc"
        }
        val lc = commandApdu[4].toInt() and 0xFF
        if (lc == 0 || commandApdu.size < 5 + lc) {
            return SW_FILE_NOT_FOUND to "SELECT AID invalid length (Lc=$lc)"
        }
        val aid = commandApdu.copyOfRange(5, 5 + lc)
        val aidHex = aid.toHexString()

        return if (SUPPORTED_AIDS.contains(aidHex)) {
            SW_OK to "SELECT AID matched ($aidHex)"
        } else {
            SW_FILE_NOT_FOUND to "SELECT AID not found ($aidHex)"
        }
    }

    private fun handleReadBinary(
        commandApdu: ByteArray,
        p1: Int,
        p2: Int
    ): Pair<ByteArray, String> {
        val offset = ((p1 and 0x7F) shl 8) or p2
        if (offset >= VIRTUAL_FILE_DATA.size) {
            return SW_FILE_NOT_FOUND to "READ BINARY offset out of bounds ($offset)"
        }

        val requestedLength = if (commandApdu.size >= 5) {
            val le = commandApdu[4].toInt() and 0xFF
            if (le == 0) 256 else le
        } else {
            VIRTUAL_FILE_DATA.size - offset
        }

        val end = minOf(offset + requestedLength, VIRTUAL_FILE_DATA.size)
        val slice = VIRTUAL_FILE_DATA.copyOfRange(offset, end)
        return (slice + SW_OK) to "READ BINARY offset=$offset, len=${slice.size}"
    }

    private fun handleChallengeResponse(commandApdu: ByteArray): Pair<ByteArray, String> {
        val challenge = if (commandApdu.size >= 5) {
            val lc = commandApdu[4].toInt() and 0xFF
            if (lc > 0 && commandApdu.size >= 5 + lc) {
                commandApdu.copyOfRange(5, 5 + lc)
            } else {
                ByteArray(0)
            }
        } else {
            ByteArray(0)
        }

        val digest = MessageDigest.getInstance("SHA-256").apply {
            update(CHALLENGE_DOMAIN_PREFIX)
            update(challenge)
        }.digest()

        val truncated = digest.copyOfRange(0, 16)
        return (truncated + SW_OK) to "DroidSample challenge-response (${challenge.size}B challenge)"
    }

    private fun logExchange(
        commandApdu: ByteArray,
        responseApdu: ByteArray,
        description: String
    ) {
        val sw = if (responseApdu.size >= 2) {
            responseApdu.copyOfRange(responseApdu.size - 2, responseApdu.size).toHexString(" ")
        } else {
            ""
        }
        HceApduHistoryRepository.recordExchange(
            ApduExchangeLog(
                timestampMs = System.currentTimeMillis(),
                commandHex = commandApdu.toHexString(" "),
                responseHex = responseApdu.toHexString(" "),
                statusWord = sw,
                description = description
            )
        )
    }

    companion object {
        const val DEFAULT_AID_HEX = "F0010203040506"
        const val NDEF_AID_HEX = "D2760000850101"

        private val SUPPORTED_AIDS = setOf(DEFAULT_AID_HEX, NDEF_AID_HEX)
        private val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        private val SW_FILE_NOT_FOUND = byteArrayOf(0x6A.toByte(), 0x82.toByte())
        private val SW_UNKNOWN = byteArrayOf(0x6F.toByte(), 0x00)

        private val CHALLENGE_DOMAIN_PREFIX = "DroidSample-HCE-Challenge:".toByteArray(Charsets.UTF_8)
        private val VIRTUAL_FILE_DATA =
            "DroidSample HCE Virtual Binary Payload v1.0".toByteArray(Charsets.UTF_8)
    }
}
