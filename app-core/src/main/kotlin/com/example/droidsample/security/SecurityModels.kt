package com.example.droidsample.security

import androidx.biometric.BiometricPrompt

/**
 * Supported key algorithms managed by [AndroidKeystoreEngine].
 */
enum class KeyAlgorithm(val displayName: String) {
    AES_256_GCM("AES-256-GCM"),
    ECDSA_P256("ECDSA P-256"),
    RSA_2048("RSA-2048"),
}

/**
 * Advanced `KeyGenParameterSpec.Builder` configuration options exposed by [AndroidKeystoreEngine].
 */
data class KeyGenAdvancedOptions(
    val invalidateOnBiometricEnrollment: Boolean = true,
    val validWhileOnBody: Boolean = false,
    val randomizedEncryptionRequired: Boolean = true,
    val unlockedDeviceRequired: Boolean = false,
    val userConfirmationRequired: Boolean = false,
    val userPresenceRequired: Boolean = false,
    val maxUsageCount: Int = 0,
    val includeDevicePropertiesAttestation: Boolean = false,
    val attestKeyAlias: String = "",
    val enableValidityWindow: Boolean = false,
    val validityDays: Int = 30,
    val useMgf1Sha256: Boolean = false,
)

/**
 * Summary of all properties inspected from a constructed `KeyGenParameterSpec`.
 */
data class KeyGenSpecSummary(
    val keystoreAlias: String,
    val algorithmSpecName: String,
    val attestKeyAlias: String?,
    val hasAttestationChallenge: Boolean,
    val blockModes: List<String>,
    val digests: List<String>,
    val digestsSpecified: Boolean,
    val mgf1Digests: List<String>,
    val mgf1DigestsSpecified: Boolean,
    val encryptionPaddings: List<String>,
    val signaturePaddings: List<String>,
    val certificateSubject: String,
    val certificateSerial: String,
    val certificateNotBeforeMs: Long,
    val certificateNotAfterMs: Long,
    val validityStartMs: Long?,
    val validityOriginationEndMs: Long?,
    val validityConsumptionEndMs: Long?,
    val maxUsageCount: Int,
    val userAuthType: Int,
    val isStrongBoxBacked: Boolean,
    val isDevicePropertiesAttestationIncluded: Boolean,
    val isInvalidatedByBiometricEnrollment: Boolean,
    val isRandomizedEncryptionRequired: Boolean,
    val isUnlockedDeviceRequired: Boolean,
    val isUserAuthValidWhileOnBody: Boolean,
    val isUserConfirmationRequired: Boolean,
    val isUserPresenceRequired: Boolean,
)

/**
 * Immutable metadata describing a key stored in AndroidKeyStore.
 */
data class KeystoreKeyMetadata(
    val alias: String,
    val algorithm: String,
    val keySizeBits: Int,
    val isInsideSecureHardware: Boolean,
    val securityLevelString: String,
    val requiresUserAuth: Boolean,
    val authValiditySeconds: Int,
    val purposes: List<String>,
    val originLabel: String = "UNKNOWN",
    val remainingUsageCount: Int = -1,
    val userAuthTypeLabel: String = "NONE",
    val blockModes: List<String> = emptyList(),
    val digests: List<String> = emptyList(),
    val encryptionPaddings: List<String> = emptyList(),
    val signaturePaddings: List<String> = emptyList(),
    val keyValidityStartMs: Long? = null,
    val keyValidityOriginationEndMs: Long? = null,
    val keyValidityConsumptionEndMs: Long? = null,
    val isInvalidatedByBiometricEnrollment: Boolean = false,
    val isUserAuthValidWhileOnBody: Boolean = false,
    val isTrustedUserPresenceRequired: Boolean = false,
    val isUserConfirmationRequired: Boolean = false,
    val isAuthEnforcedBySecureHardware: Boolean = false,
)

/**
 * Immutable container for an authenticated symmetric encryption result.
 */
data class EncryptedPayload(
    val ivBase64: String,
    val ciphertextBase64: String,
    val algorithm: String = "AES/GCM/NoPadding",
)

/**
 * Outcome emitted by [BiometricCryptoEngine] during biometric authentication.
 */
sealed interface BiometricAuthOutcome {
    /** Authentication succeeded and optionally unlocked [cryptoObject]. */
    data class Success(
        val cryptoObject: BiometricPrompt.CryptoObject?,
        val authenticationType: Int,
    ) : BiometricAuthOutcome

    /** Terminal authentication error with [errorCode] and [message]. */
    data class Error(
        val errorCode: Int,
        val message: String,
    ) : BiometricAuthOutcome

    /** Non-terminal failed biometric attempt (user can retry). */
    data object Failed : BiometricAuthOutcome

    /** Biometric hardware is unavailable or unconfigured. */
    data class HardwareUnavailable(
        val reason: String,
        val statusCode: Int = -1,
    ) : BiometricAuthOutcome
}

/**
 * Summary of device biometric / credential capability for a given authenticator bitmask.
 */
data class BiometricAvailability(
    val authenticators: Int,
    val statusCode: Int,
    val isAvailable: Boolean,
    val statusLabel: String,
)

/**
 * Snapshot of platform `android.hardware.biometrics.BiometricManager` capabilities (API 29-36).
 */
data class PlatformBiometricStatus(
    val canAuthenticateStatus: Int,
    val canAuthenticateLabel: String,
    val lastAuthTimeMs: Long,
    val buttonLabel: String?,
    val promptMessage: String?,
    val settingName: String?,
    val supportsContentViewApi35: Boolean,
    val maxListItemsApi35: Int,
    val maxItemCharsApi35: Int,
)

/**
 * Parsed X.509 certificate metadata used for inspecting Keystore attestation chains.
 */
data class AttestationCertificateInfo(
    val subjectDn: String,
    val issuerDn: String,
    val serialNumberHex: String,
    val sigAlgName: String,
    val notBeforeMillis: Long,
    val notAfterMillis: Long,
    val hasKeyAttestationExtension: Boolean,
)

/**
 * Snapshot of `DeviceLockManager` (API 34+) state.
 */
data class DeviceLockStatus(
    val isSupported: Boolean,
    val isLocked: Boolean?,
    val deviceId: String?,
    val deviceIdType: String?,
    val kioskAppsSummary: String,
    val error: String? = null,
)

/**
 * Outcome emitted by `ConfirmationPrompt` (API 28+).
 */
sealed interface ConfirmationOutcome {
    /** User confirmed the prompt with signed [dataThatWasConfirmed]. */
    data class Confirmed(val dataThatWasConfirmed: ByteArray) : ConfirmationOutcome

    /** User dismissed the prompt. */
    data object Dismissed : ConfirmationOutcome

    /** Prompt was canceled programmatically. */
    data object Canceled : ConfirmationOutcome

    /** Prompt failed with [message]. */
    data class Error(val message: String) : ConfirmationOutcome
}

/**
 * Snapshot of `FileIntegrityManager` (API 30+) capabilities.
 */
data class FileIntegrityStatus(
    val isSupported: Boolean,
    val apkVeritySupported: Boolean,
    val sampleCertTrusted: Boolean?,
    val note: String,
)

/**
 * Snapshot of `IdentityCredentialStore` (API 30+) capabilities and sample request builders.
 */
data class IdentityStoreStatus(
    val isSupported: Boolean,
    val defaultStoreAvailable: Boolean,
    val directAccessStoreAvailable: Boolean,
    val supportedDocTypes: List<String>,
    val sampleProfileUserAuthRequired: Boolean,
    val sampleRequestEntriesCount: Int,
    val note: String,
)

/**
 * Summary of an `AttestedKeyPair` (API 28+) inspection.
 */
data class AttestedKeyPairSummary(
    val alias: String,
    val publicKeyAlgorithm: String,
    val attestationChainSize: Int,
    val leafSubject: String,
)

/**
 * Result of probing `HpkeSpi` and `XdhKeySpec` (API 35+).
 */
data class HpkeProbeResult(
    val isSupported: Boolean,
    val xdhFormat: String?,
    val xdhKeyLengthBytes: Int,
    val hpkeSpiProviders: List<String>,
    val note: String,
)

/**
 * Preview model of a `WalletCard` built via `WalletCard.Builder` (API 30+).
 */
data class WalletCardPreview(
    val isSupported: Boolean,
    val cardId: String,
    val cardTypeLabel: String,
    val cardLabel: String,
    val contentDescription: String,
    val locationCount: Int,
    val hasSecondaryImage: Boolean,
)

/**
 * Result of an end-to-end RFC 9180 HPKE sender/recipient round-trip via `HpkeSpi` and `XdhKeySpec` (API 35+).
 */
data class HpkeRoundTripResult(
    val isSupported: Boolean,
    val usedSeededInit: Boolean,
    val suiteName: String,
    val providerName: String,
    val xdhPublicKeyBytes: Int,
    val encapsulatedHex: String,
    val ciphertextHex: String,
    val decryptedPlaintext: String,
    val exportedSecretHex: String,
    val roundTripVerified: Boolean,
    val exportMatchVerified: Boolean,
    val statusNote: String,
)

/**
 * Snapshot of `NetworkSecurityPolicy` and `KeyChain` algorithm/credential-management capabilities.
 */
data class NetworkAndKeyChainStatus(
    val hostname: String,
    val globalCleartextPermitted: Boolean,
    val hostCleartextPermitted: Boolean,
    val certTransparencyRequired: Boolean,
    val algorithmChecked: String,
    val keyAlgorithmSupported: Boolean,
    val boundKeyAlgorithm: Boolean,
    val isCredentialManagementApp: Boolean,
    val hasCredentialManagementPolicy: Boolean,
    val installIntentAction: String,
    val note: String,
)

/**
 * Preview of an `AppUriAuthenticationPolicy` (API 31+) and `KeyChain.createManageCredentialsIntent` output.
 */
data class AppUriAuthPolicyPreview(
    val isSupported: Boolean,
    val packageCount: Int,
    val manageIntentAction: String,
    val policySummary: String,
)

/**
 * Outcome of `KeyChain.choosePrivateKeyAlias` and subsequent `getCertificateChain` / `getPrivateKey` lookup.
 */
data class KeyChainAliasLookupResult(
    val alias: String?,
    val certChainLength: Int,
    val leafSubject: String,
    val privateKeyAlgorithm: String,
    val statusNote: String,
)

/**
 * Diagnostics for `KeyStoreManager` (API 36+), `KeyProtection.Builder`, and `WrappedKeyEntry` (API 28+).
 */
data class KeyStoreManagerProbeResult(
    val keyStoreManagerSupported: Boolean,
    val moduleHashBytes: Int,
    val moduleHashNote: String,
    val keyProtectionBuilt: Boolean,
    val keyProtectionPurposes: Int,
    val keyProtectionUnlockedDeviceRequired: Boolean,
    val keyProtectionStrongBoxRequested: Boolean,
    val wrappedKeySupported: Boolean,
    val wrappedKeyAlias: String,
    val wrappedKeyTransformation: String,
    val wrappedKeyByteLength: Int,
    val exceptionDiagnostics: String,
)

/**
 * Result of exercising `KeyStoreManager.grantKeyAccess`, `getGrantedCertificateChainFromId`, and `revokeKeyAccess` (API 36+).
 */
data class KeyStoreManagerGrantResult(
    val alias: String,
    val targetUid: Int,
    val grantedId: Long?,
    val grantedCertChainSize: Int,
    val revoked: Boolean,
    val statusNote: String,
)
