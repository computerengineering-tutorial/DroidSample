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
 * Result of a platform `android.credentials.CredentialManager.prepareGetCredential` pre-flight check (API 34+).
 */
data class PlatformCredentialPrepReport(
    /** Whether the device runs API 34+ and supports platform `android.credentials.CredentialManager`. */
    val isApiSupported: Boolean,
    /** Whether a [android.credentials.PrepareGetCredentialResponse.PendingGetCredentialHandle] was returned. */
    val hasPendingHandle: Boolean,
    /** Whether authentication actions are available from credential providers. */
    val hasAuthenticationResults: Boolean,
    /** Whether remote (cross-device) credential results are available. */
    val hasRemoteResults: Boolean,
    /** Whether public-key passkey results are available. */
    val hasPasskeyResults: Boolean,
    /** Whether saved password results are available. */
    val hasPasswordResults: Boolean,
    /** Human-readable status summary of the pre-flight check. */
    val summary: String,
)

/**
 * Snapshot of the system Autofill framework state for the current application context.
 */
data class AutofillStatusReport(
    /** Whether the device supports the Android Autofill Framework. */
    val isSupported: Boolean,
    /** Whether Autofill is currently enabled for the user/app. */
    val isEnabled: Boolean,
    /** Short component name of the active AutofillService (API 28+). */
    val serviceComponentName: String?,
    /** Whether the user has any Autofill service enabled in system settings. */
    val hasEnabledAutofillServices: Boolean,
    /** Whether field classification is enabled for the active Autofill service (API 28+). */
    val isFieldClassificationEnabled: Boolean = false,
    /** Default field classification algorithm name (API 28+). */
    val defaultClassificationAlgorithm: String? = null,
    /** All available field classification algorithms (API 28+). */
    val availableClassificationAlgorithms: List<String> = emptyList(),
    /** Identifier of the currently configured `UserData` object (API 28+). */
    val userDataId: String? = null,
    /** Next available `AutofillId` allocated by `AutofillManager` (API 28+). */
    val nextAutofillId: String? = null,
)

/**
 * Metadata and redacted preview of the current primary clipboard entry.
 */
data class ClipboardEntrySnapshot(
    /** Redacted or truncated preview of the first clipboard item. */
    val textPreview: String?,
    /** All MIME types declared on the primary clip description. */
    val mimeTypes: List<String>,
    /** Whether `ClipDescription.EXTRA_IS_SENSITIVE` is set (API 33+). */
    val isSensitive: Boolean,
    /** Timestamp when the clip was placed on the clipboard (API 26+). */
    val timestampMs: Long?,
    /** Human-readable label of the primary clip description. */
    val label: String? = null,
    /** Whether the primary clip contains styled text spans (API 28+). */
    val isStyledText: Boolean = false,
    /** Whether the clip originated from a remote device (API 34+). */
    val isRemoteDevice: Boolean = false,
    /** Text classification status code from `ClipDescription.getClassificationStatus()` (API 31+). */
    val classificationStatus: Int? = null,
    /** Confidence score for `TextClassifier.TYPE_EMAIL` on the clip (API 31+). */
    val confidenceScoreEmail: Float? = null,
    /** Whether `ClipboardManager.hasPrimaryClip()` reports an active clip. */
    val hasPrimaryClip: Boolean = false,
    /** Whether `ClipboardManager.hasText()` reports text content. */
    val hasText: Boolean = false,
)

/**
 * Snapshot of a registered Android account and its package visibility.
 */
data class AccountEntry(
    /** Account name (typically email or username). */
    val name: String,
    /** Account type identifier (e.g. `com.google`). */
    val type: String,
    /** Visibility constant from `AccountManager.getAccountVisibility` (API 26+). */
    val visibility: Int,
    /** Whether `peekAuthToken` returned a non-null cached token. */
    val hasAuthToken: Boolean,
)

/**
 * Metadata describing a registered `AccountManager` authenticator.
 */
data class AuthenticatorEntry(
    /** Account type handled by this authenticator. */
    val type: String,
    /** Package name providing the authenticator. */
    val packageName: String,
    /** Resource ID of the authenticator's user-visible label. */
    val labelId: Int,
    /** Resource ID of the authenticator's icon. */
    val iconId: Int,
    /** Whether the authenticator uses custom auth tokens. */
    val customTokens: Boolean,
)

/**
 * Aggregated directory snapshot from `AccountManager`.
 */
data class AccountDirectorySnapshot(
    /** All accounts visible to the calling app. */
    val accounts: List<AccountEntry>,
    /** All registered authenticator descriptions on the device. */
    val authenticators: List<AuthenticatorEntry>,
    /** Whether an `OnAccountsUpdateListener` is currently registered. */
    val isObserving: Boolean,
    /** Timestamp of the most recent directory refresh in epoch milliseconds. */
    val lastUpdatedMs: Long?,
)

/**
 * Result of probing [android.accounts.AccountManager] visibility, feature filtering,
 * explicit account creation, or credential confirmation.
 */
data class AccountProbeReport(
    /** Name of the probed `AccountManager` operation. */
    val operation: String,
    /** Whether the probe completed without error. */
    val succeeded: Boolean,
    /** Concise one-line summary of the probe outcome. */
    val summary: String,
    /** Detailed multi-line output from the probe. */
    val details: String,
)

/**
 * Diagnostic summary of `android.service.autofill` transformations, batch updates,
 * and `android.service.assist.classification.FieldClassification` (API 27–34+).
 */
data class AutofillTransformationDiagnostics(
    /** Summary of `DateTransformation` (API 27+) builder/instance. */
    val dateTransformationSummary: String,
    /** Summary of `CharSequenceTransformation` (API 27+) builder/instance. */
    val charSequenceTransformationSummary: String,
    /** Summary of `BatchUpdates` (API 28+) builder/instance. */
    val batchUpdatesSummary: String,
    /** Summary of `android.service.assist.classification.FieldClassification` (API 34+) instance. */
    val fieldClassificationSummary: String,
)

/**
 * Diagnostic summary of `android.service.autofill` validators, sanitizers, and `SaveInfo`
 * configuration (API 27–28+).
 */
data class AutofillValidatorsSnapshot(
    /** Whether `LuhnChecksumValidator`, `RegexValidator`, and `SaveInfo.Builder.setValidator` (API 27+) are supported. */
    val isValidatorsSupported: Boolean,
    /** Whether `DateValueSanitizer` and `SaveInfo.Builder.addSanitizer` (API 28+) are supported. */
    val isSanitizersSupported: Boolean,
    /** Summary of `LuhnChecksumValidator` (API 27+) instance. */
    val luhnValidatorSummary: String,
    /** Summary of `RegexValidator` (API 27+) instance. */
    val regexValidatorSummary: String,
    /** Summary of `DateValueSanitizer` (API 28+) instance. */
    val dateSanitizerSummary: String,
    /** Summary of `SaveInfo.Builder` configured with validator and sanitizer. */
    val saveInfoSummary: String,
)

/**
 * Diagnostic snapshot of `android.app.ActivityOptions` (launch bounds, lock task, splash screen style)
 * and `android.provider.BlockedNumberContract` (`canCurrentUserBlockNumbers`, `isBlocked`).
 */
data class ActivityOptionsAndBlockedReport(
    /** Summary of `ActivityOptions.makeBasic()`, `setLaunchBounds`, `setLockTaskEnabled`, `setSplashScreenStyle`, and `toBundle()`. */
    val activityOptionsSummary: String,
    /** Number of extras in the `Bundle` returned by `ActivityOptions.toBundle()`. */
    val activityOptionsBundleKeysCount: Int,
    /** Whether `BlockedNumberContract.canCurrentUserBlockNumbers(context)` returned `true`. */
    val canCurrentUserBlockNumbers: Boolean,
    /** Phone number checked via `BlockedNumberContract.isBlocked(context, number)`. */
    val checkedNumber: String,
    /** Result or security-gated status from `BlockedNumberContract.isBlocked(context, number)`. */
    val isNumberBlockedStatus: String,
)
