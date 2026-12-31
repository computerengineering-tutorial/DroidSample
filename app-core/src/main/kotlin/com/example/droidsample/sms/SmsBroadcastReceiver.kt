package com.example.droidsample.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Data model for a received SMS broadcast event.
 */
data class ReceivedSms(
    val id: String = UUID.randomUUID().toString(),
    val sender: String,
    val body: String,
    val timestamp: Long,
    val subscriptionId: Int,
    val format: String,
    val pduCount: Int,
    val rawPduHexList: List<String>,
    val serviceCenterAddress: String? = null,
    val messageClass: String? = null,
    val protocolIdentifier: Int? = null,
    val isReplace: Boolean = false,
    val isReplyPathPresent: Boolean = false,
    val isStatusReport: Boolean = false,
    val isCphsMwi: Boolean = false,
    val mwiSet: Boolean = false,
    val mwiClear: Boolean = false,
    val mwiDontStore: Boolean = false,
    val isEmail: Boolean = false,
    val emailFrom: String? = null,
    val emailBody: String? = null,
    val pseudoSubject: String? = null,
    val recipientAddress: String? = null,
    val statusOnIcc: Int? = null,
    val indexOnIcc: Int? = null,
    val userDataSizeBytes: Int = 0
)

/**
 * BroadcastReceiver for handling android.provider.Telephony.SMS_RECEIVED broadcasts.
 * Extracts PDUs, decodes GSM/CDMA formats, concatenates multipart messages,
 * and emits them to reactive SharedFlow and StateFlow streams.
 */
class SmsBroadcastReceiver : BroadcastReceiver() {

    companion object {
        private val _receivedMessagesFlow = MutableSharedFlow<ReceivedSms>(extraBufferCapacity = 64)
        val receivedMessagesFlow: SharedFlow<ReceivedSms> = _receivedMessagesFlow.asSharedFlow()

        private val _receivedHistoryState = MutableStateFlow<List<ReceivedSms>>(emptyList())
        val receivedHistoryState: StateFlow<List<ReceivedSms>> = _receivedHistoryState.asStateFlow()

        private val scope = CoroutineScope(Dispatchers.Default)

        /**
         * Returns all [Telephony.Sms.Intents] broadcast action constants supported by this receiver helper.
         */
        fun getAllSmsIntentActions(): List<String> = listOf(
            Telephony.Sms.Intents.SMS_RECEIVED_ACTION,
            Telephony.Sms.Intents.ACTION_DEFAULT_SMS_PACKAGE_CHANGED,
            Telephony.Sms.Intents.ACTION_EXTERNAL_PROVIDER_CHANGE
        )

        /**
         * Clears the in-memory log of received broadcasts.
         */
        fun clearHistory() {
            _receivedHistoryState.value = emptyList()
        }

        /**
         * Simulates receiving an SMS message for testing or debug demonstrations.
         */
        fun simulateIncomingSms(
            sender: String,
            body: String,
            subscriptionId: Int = 1
        ) {
            val fakePduHex = body.toByteArray(Charsets.UTF_8).joinToString("") { "%02X".format(it) }
            val simulated = ReceivedSms(
                sender = sender,
                body = body,
                timestamp = System.currentTimeMillis(),
                subscriptionId = subscriptionId,
                format = "3gpp",
                pduCount = 1,
                rawPduHexList = listOf(fakePduHex),
                serviceCenterAddress = "+10000000000"
            )
            scope.launch {
                _receivedMessagesFlow.emit(simulated)
                _receivedHistoryState.value = listOf(simulated) + _receivedHistoryState.value
            }
        }

        /**
         * Helper to parse PDUs directly from intent extras.
         */
        @Suppress("DEPRECATION")
        fun parseSmsMessages(intent: Intent): List<SmsMessage> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                Telephony.Sms.Intents.getMessagesFromIntent(intent)?.toList() ?: emptyList()
            } else {
                val extras = intent.extras ?: return emptyList()
                val pdus = extras.get("pdus") as? Array<*> ?: return emptyList()
                val format = extras.getString("format")

                pdus.mapNotNull { pdu ->
                    val pduBytes = pdu as? ByteArray ?: return@mapNotNull null
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && format != null) {
                            SmsMessage.createFromPdu(pduBytes, format)
                        } else {
                            @Suppress("DEPRECATION")
                            SmsMessage.createFromPdu(pduBytes)
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            return
        }

        val messages = parseSmsMessages(intent)
        if (messages.isEmpty()) return

        val subscriptionId = intent.getIntExtra(
            "subscription",
            intent.getIntExtra(
                SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
                SubscriptionManager.getDefaultSmsSubscriptionId()
            )
        )

        val format = intent.getStringExtra("format")
            ?: SmsMessage.FORMAT_3GPP

        // Group PDUs by sender and timestamp to reconstruct multipart messages
        val firstMsg = messages.first()
        val sender = firstMsg.displayOriginatingAddress ?: firstMsg.originatingAddress ?: "Unknown"
        val timestamp = firstMsg.timestampMillis
        val serviceCenter = firstMsg.serviceCenterAddress
        val msgClass = firstMsg.messageClass?.name
        val protocolId = firstMsg.protocolIdentifier
        val isReplace = firstMsg.isReplace
        val isReplyPathPresent = firstMsg.isReplyPathPresent
        val isStatusReport = firstMsg.isStatusReportMessage
        val isCphsMwi = firstMsg.isCphsMwiMessage
        val mwiSet = firstMsg.isMWISetMessage
        val mwiClear = firstMsg.isMWIClearMessage
        val mwiDontStore = firstMsg.isMwiDontStore
        val isEmail = firstMsg.isEmail
        val emailFrom = firstMsg.emailFrom
        val emailBody = firstMsg.emailBody
        val pseudoSubject = firstMsg.pseudoSubject
        val recipientAddress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            firstMsg.recipientAddress
        } else {
            null
        }
        val statusOnIcc = firstMsg.statusOnIcc
        val indexOnIcc = firstMsg.indexOnIcc

        // Concatenate all parts for this incoming batch
        val fullBodyBuilder = StringBuilder()
        val hexList = mutableListOf<String>()
        var totalUserDataBytes = 0

        for (msg in messages) {
            val bodyPart = msg.displayMessageBody ?: msg.messageBody
            if (bodyPart != null) {
                fullBodyBuilder.append(bodyPart)
            }
            totalUserDataBytes += msg.userData?.size ?: 0
            // Capture raw PDU bytes as hex if available
            msg.pdu?.let { pduBytes ->
                val hex = pduBytes.joinToString("") { "%02X".format(it) }
                hexList.add(hex)
            }
        }

        val receivedSms = ReceivedSms(
            sender = sender,
            body = fullBodyBuilder.toString(),
            timestamp = timestamp,
            subscriptionId = subscriptionId,
            format = format,
            pduCount = messages.size,
            rawPduHexList = hexList,
            serviceCenterAddress = serviceCenter,
            messageClass = msgClass,
            protocolIdentifier = protocolId,
            isReplace = isReplace,
            isReplyPathPresent = isReplyPathPresent,
            isStatusReport = isStatusReport,
            isCphsMwi = isCphsMwi,
            mwiSet = mwiSet,
            mwiClear = mwiClear,
            mwiDontStore = mwiDontStore,
            isEmail = isEmail,
            emailFrom = emailFrom,
            emailBody = emailBody,
            pseudoSubject = pseudoSubject,
            recipientAddress = recipientAddress,
            statusOnIcc = statusOnIcc,
            indexOnIcc = indexOnIcc,
            userDataSizeBytes = totalUserDataBytes
        )

        scope.launch {
            _receivedMessagesFlow.emit(receivedSms)
            _receivedHistoryState.value = listOf(receivedSms) + _receivedHistoryState.value
        }
    }
}
