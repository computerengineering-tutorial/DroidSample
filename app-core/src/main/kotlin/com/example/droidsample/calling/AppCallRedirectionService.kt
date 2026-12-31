package com.example.droidsample.calling

import android.net.Uri
import android.os.Build
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Configuration rules for outgoing call redirection via [AppCallRedirectionService].
 */
data class CallRedirectionRules(
    val enabled: Boolean = true,
    val confirmFirst: Boolean = false,
    val redirectMap: Map<String, String> = mapOf(
        "8005550100" to "tel:+18005550199",
        "+18005550100" to "tel:+18005550199"
    ),
    val canceledPrefixes: Set<String> = setOf("900", "+1900")
)

/**
 * Outcome of evaluating an outgoing call against [CallRedirectionRules].
 */
sealed class CallRedirectionDecision {
    /**
     * Allow the outgoing call to proceed unmodified.
     */
    data class PlaceUnmodified(val reason: String) : CallRedirectionDecision()

    /**
     * Redirect the outgoing call to [targetUri] using [targetAccount].
     */
    data class Redirect(
        val targetUri: Uri,
        val targetAccount: PhoneAccountHandle,
        val confirmFirst: Boolean,
        val reason: String
    ) : CallRedirectionDecision()

    /**
     * Cancel the outgoing call before it is placed.
     */
    data class Cancel(val reason: String) : CallRedirectionDecision()
}

/**
 * Log entry recording an outgoing call handled or simulated by [AppCallRedirectionService].
 */
data class CallRedirectionLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val originalHandle: String,
    val action: String,
    val targetHandle: String?,
    val confirmFirst: Boolean,
    val reason: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Singleton repository storing [CallRedirectionRules] and outgoing call redirection logs.
 */
object CallRedirectionRepository {
    private val _rules = MutableStateFlow(CallRedirectionRules())

    /**
     * Observable flow of active [CallRedirectionRules].
     */
    val rules: StateFlow<CallRedirectionRules> = _rules.asStateFlow()

    private val _logs = MutableStateFlow<List<CallRedirectionLogEntry>>(emptyList())

    /**
     * Observable flow of recent [CallRedirectionLogEntry] records.
     */
    val logs: StateFlow<List<CallRedirectionLogEntry>> = _logs.asStateFlow()

    /**
     * Updates the current [CallRedirectionRules].
     */
    fun updateRules(transform: (CallRedirectionRules) -> CallRedirectionRules) {
        _rules.update(transform)
    }

    /**
     * Adds or updates a number-to-URI redirection rule.
     */
    fun addRedirectRule(sourceNumber: String, targetUri: String) {
        val cleanSource = sourceNumber.trim()
        val cleanTarget = targetUri.trim()
        if (cleanSource.isEmpty() || cleanTarget.isEmpty()) return
        _rules.update { current ->
            current.copy(redirectMap = current.redirectMap + (cleanSource to cleanTarget))
        }
    }

    /**
     * Removes a redirection rule by [sourceNumber].
     */
    fun removeRedirectRule(sourceNumber: String) {
        _rules.update { current ->
            current.copy(redirectMap = current.redirectMap - sourceNumber)
        }
    }

    /**
     * Adds a prefix to the outgoing call cancellation list.
     */
    fun addCanceledPrefix(prefix: String) {
        val clean = prefix.trim()
        if (clean.isEmpty()) return
        _rules.update { current ->
            current.copy(canceledPrefixes = current.canceledPrefixes + clean)
        }
    }

    /**
     * Removes a prefix from the outgoing call cancellation list.
     */
    fun removeCanceledPrefix(prefix: String) {
        _rules.update { current ->
            current.copy(canceledPrefixes = current.canceledPrefixes - prefix)
        }
    }

    /**
     * Records a redirection log entry, retaining the most recent 100 entries.
     */
    fun recordLog(entry: CallRedirectionLogEntry) {
        _logs.update { current -> listOf(entry) + current.take(99) }
    }

    /**
     * Clears all recorded redirection logs.
     */
    fun clearLogs() {
        _logs.value = emptyList()
    }

    /**
     * Evaluates an outgoing [handle] and [initialPhoneAccount] against [rules].
     */
    fun evaluateOutgoingCall(
        handle: Uri,
        initialPhoneAccount: PhoneAccountHandle,
        rules: CallRedirectionRules = _rules.value
    ): CallRedirectionDecision {
        if (!rules.enabled) {
            return CallRedirectionDecision.PlaceUnmodified("Redirection disabled")
        }
        val number = handle.schemeSpecificPart?.trim().orEmpty()
        if (number.isEmpty()) {
            return CallRedirectionDecision.PlaceUnmodified("Empty number — placed unmodified")
        }

        val canceledMatch = rules.canceledPrefixes.firstOrNull { prefix ->
            number.startsWith(prefix)
        }
        if (canceledMatch != null) {
            return CallRedirectionDecision.Cancel("Matched canceled prefix '$canceledMatch'")
        }

        val redirectTarget = rules.redirectMap[number]
            ?: rules.redirectMap.entries.firstOrNull { (key, _) -> number.endsWith(key) }?.value
        if (redirectTarget != null) {
            val normalizedUri = if (redirectTarget.contains(":")) {
                Uri.parse(redirectTarget)
            } else {
                Uri.fromParts("tel", redirectTarget, null)
            }
            return CallRedirectionDecision.Redirect(
                targetUri = normalizedUri,
                targetAccount = initialPhoneAccount,
                confirmFirst = rules.confirmFirst,
                reason = "Redirected '$number' -> '$normalizedUri'"
            )
        }

        return CallRedirectionDecision.PlaceUnmodified("No matching rule — placed unmodified")
    }

    /**
     * Simulates an outgoing call evaluation and records the resulting [CallRedirectionLogEntry].
     */
    fun simulateEvaluation(
        number: String,
        initialPhoneAccount: PhoneAccountHandle
    ): CallRedirectionDecision {
        val uri = Uri.fromParts("tel", number.trim(), null)
        val decision = evaluateOutgoingCall(uri, initialPhoneAccount)
        val entry = when (decision) {
            is CallRedirectionDecision.PlaceUnmodified -> CallRedirectionLogEntry(
                originalHandle = uri.toString(),
                action = "PLACE_UNMODIFIED (sim)",
                targetHandle = null,
                confirmFirst = false,
                reason = decision.reason
            )

            is CallRedirectionDecision.Redirect -> CallRedirectionLogEntry(
                originalHandle = uri.toString(),
                action = "REDIRECT (sim)",
                targetHandle = decision.targetUri.toString(),
                confirmFirst = decision.confirmFirst,
                reason = decision.reason
            )

            is CallRedirectionDecision.Cancel -> CallRedirectionLogEntry(
                originalHandle = uri.toString(),
                action = "CANCEL (sim)",
                targetHandle = null,
                confirmFirst = false,
                reason = decision.reason
            )
        }
        recordLog(entry)
        return decision
    }
}

/**
 * System [CallRedirectionService] (API 29+) that intercepts outgoing calls to redirect,
 * cancel, or place them unmodified according to [CallRedirectionRepository].
 */
@RequiresApi(Build.VERSION_CODES.Q)
class AppCallRedirectionService : CallRedirectionService() {

    override fun onPlaceCall(
        handle: Uri,
        initialPhoneAccount: PhoneAccountHandle,
        allowInteractiveResponse: Boolean
    ) {
        val rules = CallRedirectionRepository.rules.value
        when (val decision = CallRedirectionRepository.evaluateOutgoingCall(handle, initialPhoneAccount, rules)) {
            is CallRedirectionDecision.Redirect -> {
                val confirm = decision.confirmFirst && allowInteractiveResponse
                redirectCall(decision.targetUri, decision.targetAccount, confirm)
                CallRedirectionRepository.recordLog(
                    CallRedirectionLogEntry(
                        originalHandle = handle.toString(),
                        action = "REDIRECT",
                        targetHandle = decision.targetUri.toString(),
                        confirmFirst = confirm,
                        reason = decision.reason
                    )
                )
                Log.i(TAG, "Redirected $handle -> ${decision.targetUri} (confirm=$confirm)")
            }

            is CallRedirectionDecision.Cancel -> {
                cancelCall()
                CallRedirectionRepository.recordLog(
                    CallRedirectionLogEntry(
                        originalHandle = handle.toString(),
                        action = "CANCEL",
                        targetHandle = null,
                        confirmFirst = false,
                        reason = decision.reason
                    )
                )
                Log.i(TAG, "Canceled $handle: ${decision.reason}")
            }

            is CallRedirectionDecision.PlaceUnmodified -> {
                placeCallUnmodified()
                CallRedirectionRepository.recordLog(
                    CallRedirectionLogEntry(
                        originalHandle = handle.toString(),
                        action = "PLACE_UNMODIFIED",
                        targetHandle = null,
                        confirmFirst = false,
                        reason = decision.reason
                    )
                )
                Log.d(TAG, "Placed unmodified $handle")
            }
        }
    }

    override fun onRedirectionTimeout() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            super.onRedirectionTimeout()
        }
        Log.w(TAG, "Call redirection timed out")
        CallRedirectionRepository.recordLog(
            CallRedirectionLogEntry(
                originalHandle = "unknown",
                action = "TIMEOUT",
                targetHandle = null,
                confirmFirst = false,
                reason = "System call redirection timeout"
            )
        )
    }

    /**
     * Exercises all `<= API 34` [CallRedirectionService] methods (API 29+) in a guarded diagnostic pass.
     */
    fun exerciseAllRedirectionServiceMethods(
        targetHandle: Uri,
        accountHandle: PhoneAccountHandle,
        confirmFirst: Boolean
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "CallRedirectionService requires API 29+"
        }
        val results = mutableListOf<String>()

        try {
            cancelCall()
            results += "cancelCall=ok"
        } catch (e: SecurityException) {
            results += "cancelCall=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "cancelCall=IllegalStateException(${e.message})"
        }

        try {
            placeCallUnmodified()
            results += "placeCallUnmodified=ok"
        } catch (e: SecurityException) {
            results += "placeCallUnmodified=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "placeCallUnmodified=IllegalStateException(${e.message})"
        }

        try {
            redirectCall(targetHandle, accountHandle, confirmFirst)
            results += "redirectCall=ok"
        } catch (e: SecurityException) {
            results += "redirectCall=SecurityException(${e.message})"
        } catch (e: IllegalStateException) {
            results += "redirectCall=IllegalStateException(${e.message})"
        }

        return results.joinToString(", ")
    }

    companion object {
        private const val TAG = "AppCallRedirection"

        /**
         * Standard [CallRedirectionService] intent action for AndroidManifest declaration.
         */
        const val REDIRECTION_SERVICE_ACTION: String = SERVICE_INTERFACE
    }
}
