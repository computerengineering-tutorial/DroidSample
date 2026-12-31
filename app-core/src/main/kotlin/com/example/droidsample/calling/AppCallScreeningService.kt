package com.example.droidsample.calling

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Configuration rule parameters for Call Screening.
 */
data class CallScreeningRules(
    val blockSpamNumbers: Boolean = true,
    val silenceUnknownNumbers: Boolean = false,
    val skipCallLogInSpam: Boolean = false,
    val skipNotificationInSpam: Boolean = true,
    val blockUnknownNumbersWithoutCallerId: Boolean = false,
    val blockFailedVerification: Boolean = false,
    val showCallComposerAttachments: Boolean = true,
    val blockedPatterns: List<String> = listOf("8005550100", "8885550199", "900.*"),
    val customBlacklist: Set<String> = setOf("+10000000000", "1234567890")
)

/**
 * Log entry recording the outcome of screening an incoming call.
 */
data class ScreenedCallLogEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val handle: String,
    val callerName: String?,
    val isBlocked: Boolean,
    val isSilenced: Boolean,
    val reason: String,
    val timestamp: Long = System.currentTimeMillis(),
    val callDirection: String = "INCOMING",
    val verificationStatus: String = "NOT_VERIFIED"
)

/**
 * Singleton repository holding screening rules and the log of screened incoming calls.
 */
object CallScreeningRepository {
    private val _rules = MutableStateFlow(CallScreeningRules())
    val rules: StateFlow<CallScreeningRules> = _rules.asStateFlow()

    private val _history = MutableStateFlow<List<ScreenedCallLogEntry>>(emptyList())
    val history: StateFlow<List<ScreenedCallLogEntry>> = _history.asStateFlow()

    @Volatile
    private var initializedFromPrefs = false

    /**
     * Hydrates in-memory screening rules from [CallScreeningPreferences] once per process.
     * Safe to call from both `Application`/`Activity` UI and `CallScreeningService.onCreate()`.
     */
    fun ensureLoaded(context: Context) {
        if (!initializedFromPrefs) {
            _rules.value = CallScreeningPreferences.load(context)
            initializedFromPrefs = true
        }
    }

    fun updateRules(context: Context? = null, transform: (CallScreeningRules) -> CallScreeningRules) {
        _rules.update { current ->
            transform(current).also { updated ->
                if (context != null) CallScreeningPreferences.save(context, updated)
            }
        }
    }

    fun addBlockedNumber(number: String, context: Context? = null) {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return
        updateRules(context) { current ->
            current.copy(customBlacklist = current.customBlacklist + cleaned)
        }
    }

    fun removeBlockedNumber(number: String, context: Context? = null) {
        val cleaned = number.trim()
        updateRules(context) { current ->
            current.copy(customBlacklist = current.customBlacklist - cleaned)
        }
    }

    fun resetRules(context: Context? = null) {
        val defaults = if (context != null) {
            CallScreeningPreferences.reset(context)
        } else {
            CallScreeningRules()
        }
        _rules.value = defaults
    }

    fun recordScreenedCall(entry: ScreenedCallLogEntry) {
        _history.update { current ->
            listOf(entry) + current.take(99) // Keep last 100 entries
        }
    }

    fun clearHistory() {
        _history.value = emptyList()
    }

    /**
     * Pure evaluator function for unit testability.
     */
    fun evaluateCall(
        handleSchemeSpecificPart: String?,
        displayName: String?,
        rules: CallScreeningRules,
        verificationStatus: Int = Connection.VERIFICATION_STATUS_NOT_VERIFIED
    ): ScreeningDecision {
        val number = handleSchemeSpecificPart?.trim().orEmpty()

        if (rules.blockFailedVerification &&
            verificationStatus == Connection.VERIFICATION_STATUS_FAILED
        ) {
            return ScreeningDecision(
                disallow = true,
                reject = true,
                silence = true,
                skipCallLog = rules.skipCallLogInSpam,
                skipNotification = rules.skipNotificationInSpam,
                reason = "Blocked: Caller number verification failed (STIR/SHAKEN)"
            )
        }

        if (number.isEmpty()) {
            return if (rules.blockUnknownNumbersWithoutCallerId) {
                ScreeningDecision(
                    disallow = true,
                    reject = true,
                    silence = true,
                    skipCallLog = rules.skipCallLogInSpam,
                    skipNotification = rules.skipNotificationInSpam,
                    reason = "Blocked: Empty/Hidden Caller ID"
                )
            } else {
                ScreeningDecision(
                    disallow = false,
                    reject = false,
                    silence = rules.silenceUnknownNumbers,
                    skipCallLog = false,
                    skipNotification = false,
                    reason = if (rules.silenceUnknownNumbers) "Silenced: Hidden caller" else "Allowed: Caller ID absent"
                )
            }
        }

        // Check custom exact blacklist
        if (rules.customBlacklist.contains(number)) {
            return ScreeningDecision(
                disallow = true,
                reject = true,
                silence = true,
                skipCallLog = rules.skipCallLogInSpam,
                skipNotification = rules.skipNotificationInSpam,
                reason = "Blocked: Exact blacklist match ($number)"
            )
        }

        // Check patterns (regex)
        if (rules.blockSpamNumbers) {
            val matchingPattern = rules.blockedPatterns.firstOrNull { pattern ->
                try {
                    number.matches(Regex(pattern)) || number.contains(pattern)
                } catch (_: Exception) {
                    false
                }
            }

            if (matchingPattern != null) {
                return ScreeningDecision(
                    disallow = true,
                    reject = true,
                    silence = true,
                    skipCallLog = rules.skipCallLogInSpam,
                    skipNotification = rules.skipNotificationInSpam,
                    reason = "Blocked: Spam pattern match '$matchingPattern'"
                )
            }
        }

        if (rules.silenceUnknownNumbers && displayName.isNullOrBlank()) {
            return ScreeningDecision(
                disallow = false,
                reject = false,
                silence = true,
                skipCallLog = false,
                skipNotification = false,
                reason = "Silenced: Unknown caller with no contacts display name"
            )
        }

        return ScreeningDecision(
            disallow = false,
            reject = false,
            silence = false,
            skipCallLog = false,
            skipNotification = false,
            reason = "Allowed: Normal incoming call"
        )
    }
}

/**
 * Result of evaluating an incoming call against [CallScreeningRules].
 */
data class ScreeningDecision(
    val disallow: Boolean,
    val reject: Boolean,
    val silence: Boolean,
    val skipCallLog: Boolean,
    val skipNotification: Boolean,
    val reason: String
)

/**
 * System CallScreeningService handling incoming call triage.
 * Manifest declared with BIND_SCREENING_SERVICE.
 */
class AppCallScreeningService : CallScreeningService() {

    override fun onCreate() {
        super.onCreate()
        CallScreeningRepository.ensureLoaded(applicationContext)
    }

    override fun onBind(intent: Intent): IBinder? {
        Log.d("CallScreening", "onBind: action=${intent.action}")
        return super.onBind(intent)
    }

    override fun onUnbind(intent: Intent): Boolean {
        Log.d("CallScreening", "onUnbind: action=${intent.action}")
        return super.onUnbind(intent)
    }

    override fun onScreenCall(callDetails: Call.Details) {
        val handleUri = callDetails.handle
        val rawNumber = handleUri?.schemeSpecificPart ?: ""
        val callerName = callDetails.callerDisplayName

        val verificationStatusInt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            callDetails.callerNumberVerificationStatus
        } else {
            Connection.VERIFICATION_STATUS_NOT_VERIFIED
        }

        val callDirectionLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (callDetails.callDirection) {
                Call.Details.DIRECTION_INCOMING -> "INCOMING"
                Call.Details.DIRECTION_OUTGOING -> "OUTGOING"
                else -> "UNKNOWN"
            }
        } else {
            "INCOMING"
        }

        val verificationLabel = when (verificationStatusInt) {
            Connection.VERIFICATION_STATUS_PASSED -> "PASSED"
            Connection.VERIFICATION_STATUS_FAILED -> "FAILED"
            else -> "NOT_VERIFIED"
        }

        val currentRules = CallScreeningRepository.rules.value
        val decision = CallScreeningRepository.evaluateCall(
            handleSchemeSpecificPart = rawNumber,
            displayName = callerName,
            rules = currentRules,
            verificationStatus = verificationStatusInt
        )

        val attachmentsMask = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !decision.disallow) {
            if (currentRules.showCallComposerAttachments) {
                CallResponse.CALL_COMPOSER_ATTACHMENT_PICTURE or
                    CallResponse.CALL_COMPOSER_ATTACHMENT_LOCATION or
                    CallResponse.CALL_COMPOSER_ATTACHMENT_SUBJECT or
                    CallResponse.CALL_COMPOSER_ATTACHMENT_PRIORITY
            } else {
                0
            }
        } else {
            null
        }

        val response = buildCallResponse(decision, attachmentsMask)
        respondToCallSafely(callDetails, response)

        CallScreeningRepository.recordScreenedCall(
            ScreenedCallLogEntry(
                handle = rawNumber.ifEmpty { "Private/Restricted" },
                callerName = callerName,
                isBlocked = decision.disallow,
                isSilenced = decision.silence,
                reason = decision.reason,
                callDirection = callDirectionLabel,
                verificationStatus = verificationLabel
            )
        )

        Log.i("CallScreening", "Screened $callDirectionLabel call from $rawNumber (verified=$verificationLabel) -> ${decision.reason}")
    }

    /**
     * Invokes [respondToCall] with [SecurityException] and [IllegalStateException] guards.
     */
    fun respondToCallSafely(callDetails: Call.Details, response: CallResponse): Boolean {
        return try {
            respondToCall(callDetails, response)
            true
        } catch (e: SecurityException) {
            Log.w("CallScreening", "respondToCall SecurityException: ${e.message}")
            false
        } catch (e: IllegalStateException) {
            Log.w("CallScreening", "respondToCall IllegalStateException: ${e.message}")
            false
        }
    }

    companion object {
        /**
         * Standard [CallScreeningService] intent action declared in the AndroidManifest.
         */
        const val SCREENING_SERVICE_ACTION: String = SERVICE_INTERFACE

        /**
         * Builds a [CallResponse] from a [ScreeningDecision], guarding API 29+ silence
         * and API 31+ call composer attachment options.
         */
        fun buildCallResponse(
            decision: ScreeningDecision,
            callComposerAttachmentsToShow: Int? = null
        ): CallResponse {
            val responseBuilder = CallResponse.Builder()
                .setDisallowCall(decision.disallow)
                .setRejectCall(decision.reject)
                .setSkipCallLog(decision.skipCallLog)
                .setSkipNotification(decision.skipNotification)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                responseBuilder.setSilenceCall(decision.silence)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && callComposerAttachmentsToShow != null) {
                responseBuilder.setCallComposerAttachmentsToShow(callComposerAttachmentsToShow)
            }

            return responseBuilder.build()
        }

        /**
         * Summarizes all fields exposed on a [CallResponse] instance.
         */
        fun describeCallResponse(response: CallResponse): String {
            val silence = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                response.silenceCall.toString()
            } else {
                "N/A (API 29+)"
            }
            val attachments = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                response.callComposerAttachmentsToShow.toString()
            } else {
                "N/A (API 31+)"
            }
            return "disallow=${response.disallowCall}, reject=${response.rejectCall}, " +
                "skipCallLog=${response.skipCallLog}, skipNotification=${response.skipNotification}, " +
                "silence=$silence, attachments=$attachments"
        }
    }
}
