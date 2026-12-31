package com.example.droidsample.calling

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight [SharedPreferences] persistence layer for [CallScreeningRules].
 *
 * Ensures blacklist entries, spam blocking toggles, and caller-ID verification rules
 * survive process death and device restarts (critical because `CallScreeningService`
 * is typically bound by the OS when the app UI is not running).
 */
object CallScreeningPreferences {

    private const val PREFS_NAME = "droidsample_call_screening_prefs"
    private const val KEY_BLOCK_SPAM = "block_spam_numbers"
    private const val KEY_SILENCE_UNKNOWN = "silence_unknown_numbers"
    private const val KEY_SKIP_CALL_LOG = "skip_call_log_in_spam"
    private const val KEY_SKIP_NOTIFICATION = "skip_notification_in_spam"
    private const val KEY_BLOCK_HIDDEN = "block_hidden_caller_id"
    private const val KEY_BLOCK_FAILED_VERIFICATION = "block_failed_verification"
    private const val KEY_SHOW_COMPOSER = "show_call_composer_attachments"
    private const val KEY_BLOCKED_PATTERNS = "blocked_patterns"
    private const val KEY_CUSTOM_BLACKLIST = "custom_blacklist"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Loads persisted [CallScreeningRules], falling back to defaults for any unset keys.
     */
    fun load(context: Context): CallScreeningRules {
        val sp = prefs(context)
        val defaults = CallScreeningRules()
        return CallScreeningRules(
            blockSpamNumbers = sp.getBoolean(KEY_BLOCK_SPAM, defaults.blockSpamNumbers),
            silenceUnknownNumbers = sp.getBoolean(KEY_SILENCE_UNKNOWN, defaults.silenceUnknownNumbers),
            skipCallLogInSpam = sp.getBoolean(KEY_SKIP_CALL_LOG, defaults.skipCallLogInSpam),
            skipNotificationInSpam = sp.getBoolean(KEY_SKIP_NOTIFICATION, defaults.skipNotificationInSpam),
            blockUnknownNumbersWithoutCallerId = sp.getBoolean(KEY_BLOCK_HIDDEN, defaults.blockUnknownNumbersWithoutCallerId),
            blockFailedVerification = sp.getBoolean(KEY_BLOCK_FAILED_VERIFICATION, defaults.blockFailedVerification),
            showCallComposerAttachments = sp.getBoolean(KEY_SHOW_COMPOSER, defaults.showCallComposerAttachments),
            blockedPatterns = sp.getStringSet(KEY_BLOCKED_PATTERNS, null)?.toList()?.sorted() ?: defaults.blockedPatterns,
            customBlacklist = sp.getStringSet(KEY_CUSTOM_BLACKLIST, null)?.toSet() ?: defaults.customBlacklist,
        )
    }

    /**
     * Persists [rules] asynchronously via [SharedPreferences.Editor.apply].
     */
    fun save(context: Context, rules: CallScreeningRules) {
        prefs(context).edit()
            .putBoolean(KEY_BLOCK_SPAM, rules.blockSpamNumbers)
            .putBoolean(KEY_SILENCE_UNKNOWN, rules.silenceUnknownNumbers)
            .putBoolean(KEY_SKIP_CALL_LOG, rules.skipCallLogInSpam)
            .putBoolean(KEY_SKIP_NOTIFICATION, rules.skipNotificationInSpam)
            .putBoolean(KEY_BLOCK_HIDDEN, rules.blockUnknownNumbersWithoutCallerId)
            .putBoolean(KEY_BLOCK_FAILED_VERIFICATION, rules.blockFailedVerification)
            .putBoolean(KEY_SHOW_COMPOSER, rules.showCallComposerAttachments)
            .putStringSet(KEY_BLOCKED_PATTERNS, rules.blockedPatterns.toSet())
            .putStringSet(KEY_CUSTOM_BLACKLIST, rules.customBlacklist)
            .apply()
    }

    /**
     * Clears persisted rules and resets them to [CallScreeningRules] defaults.
     */
    fun reset(context: Context): CallScreeningRules {
        val defaults = CallScreeningRules()
        save(context, defaults)
        return defaults
    }
}
