package com.example.droidsample.identity

/**
 * Outcome of a Credential Manager passkey registration or sign-in flow.
 */
sealed interface CredentialResult {
    /**
     * A new WebAuthn/FIDO2 passkey was created and registered.
     */
    data class PasskeyCreated(
        val registrationResponseJson: String
    ) : CredentialResult

    /**
     * User authenticated with an existing passkey.
     */
    data class PasskeySignedIn(
        val authenticationResponseJson: String
    ) : CredentialResult

    /**
     * User authenticated with a saved username/password credential.
     */
    data class PasswordSignedIn(
        val username: String,
        val password: String
    ) : CredentialResult

    /**
     * The user dismissed or cancelled the credential prompt.
     */
    data class Cancelled(
        val reason: String? = null
    ) : CredentialResult

    /**
     * The credential operation failed.
     */
    data class Error(
        val message: String,
        val errorType: String? = null,
        val cause: Throwable? = null
    ) : CredentialResult
}

/**
 * Snapshot of the system Autofill framework state for the current application context.
 */
data class AutofillStatusReport(
    val isSupported: Boolean,
    val isEnabled: Boolean,
    val serviceComponentName: String?,
    val hasEnabledAutofillServices: Boolean
)

/**
 * Metadata and redacted preview of the current primary clipboard entry.
 */
data class ClipboardEntrySnapshot(
    val textPreview: String?,
    val mimeTypes: List<String>,
    val isSensitive: Boolean,
    val timestampMs: Long?
)
