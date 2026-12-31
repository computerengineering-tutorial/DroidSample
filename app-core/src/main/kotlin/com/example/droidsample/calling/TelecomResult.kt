package com.example.droidsample.calling

/**
 * Typed outcome wrapper for Telecom and Calling operations.
 *
 * Replaces ambiguous booleans or generic exceptions with explicit failure states
 * so callers and UI layers can react precisely (e.g. prompt for permission vs.
 * register a `PhoneAccount` vs. show an API-level notice).
 */
sealed interface TelecomResult<out T> {
    /** Operation succeeded with [value]. */
    data class Success<T>(val value: T) : TelecomResult<T>

    /** Caller lacks a required runtime or special permission. */
    data class PermissionMissing(
        val permission: String,
        val rationale: String,
    ) : TelecomResult<Nothing>

    /** Self-managed VoIP [android.telecom.PhoneAccount] is not registered or enabled. */
    data class AccountNotRegistered(
        val accountId: String,
        val message: String = "PhoneAccount '$accountId' must be registered and enabled first.",
    ) : TelecomResult<Nothing>

    /** Device API level does not support the requested Telecom capability. */
    data class ApiUnsupported(
        val requiredApi: Int,
        val feature: String,
    ) : TelecomResult<Nothing>

    /** Unexpected platform or runtime failure. */
    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : TelecomResult<Nothing>
}
