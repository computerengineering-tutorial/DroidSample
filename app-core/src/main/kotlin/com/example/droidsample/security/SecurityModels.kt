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
    data class Success(
        val cryptoObject: BiometricPrompt.CryptoObject?,
        val authenticationType: Int,
    ) : BiometricAuthOutcome

    data class Error(
        val errorCode: Int,
        val message: String,
    ) : BiometricAuthOutcome

    data object Failed : BiometricAuthOutcome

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
