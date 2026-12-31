package com.example.droidsample.sms

import android.os.Build
import android.telecom.PhoneAccountHandle
import android.telephony.VisualVoicemailService
import android.telephony.VisualVoicemailSms
import android.telephony.VisualVoicemailSmsFilterSettings
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Snapshot of a received [VisualVoicemailSms] payload.
 */
data class VisualVoicemailSmsRecord(
    val prefix: String?,
    val messageBody: String?,
    val fields: Map<String, String>,
    val phoneAccountId: String?,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Visual Voicemail service implementation (API 26+) handling carrier cell-service events,
 * incoming visual voicemail SMS payloads, SIM removal notifications, and task cancellation.
 */
@RequiresApi(Build.VERSION_CODES.O)
class AppVisualVoicemailService : VisualVoicemailService() {

    companion object {
        private val _lastEvent = MutableStateFlow<String?>(null)
        val lastEvent: StateFlow<String?> = _lastEvent.asStateFlow()

        private val _receivedSmsHistory = MutableStateFlow<List<VisualVoicemailSmsRecord>>(emptyList())
        val receivedSmsHistory: StateFlow<List<VisualVoicemailSmsRecord>> = _receivedSmsHistory.asStateFlow()

        /**
         * Builds a [VisualVoicemailSmsFilterSettings] configuration for filtering carrier
         * visual voicemail SMS messages.
         */
        fun buildSmsFilterSettings(
            clientPrefix: String = "//VZWVVM",
            originatingNumbers: List<String> = emptyList(),
            destinationPort: Int = VisualVoicemailSmsFilterSettings.DESTINATION_PORT_ANY
        ): VisualVoicemailSmsFilterSettings {
            return VisualVoicemailSmsFilterSettings.Builder()
                .setClientPrefix(clientPrefix)
                .setOriginatingNumbers(originatingNumbers)
                .setDestinationPort(destinationPort)
                .build()
        }

        /**
         * Clears the in-memory log of received visual voicemail SMS messages.
         */
        fun clearHistory() {
            _receivedSmsHistory.value = emptyList()
        }
    }

    override fun onCellServiceConnected(
        task: VisualVoicemailTask,
        phoneAccountHandle: PhoneAccountHandle
    ) {
        try {
            _lastEvent.value = "Cell service connected: ${phoneAccountHandle.id}"
        } finally {
            try {
                task.finish()
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
    }

    override fun onSmsReceived(
        task: VisualVoicemailTask,
        sms: VisualVoicemailSms
    ) {
        try {
            val fieldsMap = buildMap<String, String> {
                val bundle = sms.fields
                if (bundle != null) {
                    for (key in bundle.keySet()) {
                        put(key, bundle.getString(key).orEmpty())
                    }
                }
            }
            val record = VisualVoicemailSmsRecord(
                prefix = sms.prefix,
                messageBody = sms.messageBody,
                fields = fieldsMap,
                phoneAccountId = sms.phoneAccountHandle?.id
            )
            _receivedSmsHistory.value = listOf(record) + _receivedSmsHistory.value
            _lastEvent.value = "VVM SMS received (prefix=${sms.prefix})"
        } catch (_: SecurityException) {
            _lastEvent.value = "VVM SMS access denied"
        } finally {
            try {
                task.finish()
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
    }

    override fun onSimRemoved(
        task: VisualVoicemailTask,
        phoneAccountHandle: PhoneAccountHandle
    ) {
        try {
            _lastEvent.value = "SIM removed: ${phoneAccountHandle.id}"
        } finally {
            try {
                task.finish()
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
    }

    override fun onStopped(task: VisualVoicemailTask) {
        _lastEvent.value = "VVM task stopped"
        try {
            task.finish()
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }
}
