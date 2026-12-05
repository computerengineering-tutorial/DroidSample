package com.example.droidsample.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.Signature
import javax.crypto.Cipher

/**
 * Coordinates [BiometricManager] capability checks and [BiometricPrompt.CryptoObject]
 * authentication backed by user-auth-bound keys from [AndroidKeystoreEngine].
 */
class BiometricCryptoEngine(
    private val context: Context,
    private val keystoreEngine: AndroidKeystoreEngine,
) {
    /**
     * Checks device biometric / credential availability for [authenticators].
     * Defaults to `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`.
     */
    fun checkBiometricAvailability(
        authenticators: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL,
    ): BiometricAvailability {
        val manager = BiometricManager.from(context)
        val statusCode = manager.canAuthenticate(authenticators)
        val label = when (statusCode) {
            BiometricManager.BIOMETRIC_SUCCESS -> "AVAILABLE"
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "NO_HARDWARE"
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "HARDWARE_UNAVAILABLE"
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "NONE_ENROLLED"
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> "SECURITY_UPDATE_REQUIRED"
            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> "UNSUPPORTED"
            BiometricManager.BIOMETRIC_STATUS_UNKNOWN -> "UNKNOWN"
            else -> "STATUS_$statusCode"
        }
        return BiometricAvailability(
            authenticators = authenticators,
            statusCode = statusCode,
            isAvailable = statusCode == BiometricManager.BIOMETRIC_SUCCESS,
            statusLabel = label,
        )
    }

    /**
     * Ensures a user-authentication-required AES-256-GCM key exists under [alias].
     */
    fun ensureAuthBoundAesKey(
        alias: String,
        useStrongBox: Boolean = false,
        authValiditySeconds: Int = 0,
    ): Result<KeystoreKeyMetadata> {
        val existing = keystoreEngine.getKeyMetadata(alias)
        if (existing.isSuccess && existing.getOrNull()?.requiresUserAuth == true) {
            return existing
        }
        return keystoreEngine.generateAes256GcmKey(
            alias = alias,
            useStrongBox = useStrongBox,
            requireUserAuth = true,
            authValiditySeconds = authValiditySeconds,
            allowDeviceCredential = false,
        )
    }

    /**
     * Ensures a user-authentication-required ECDSA P-256 keypair exists under [alias].
     */
    fun ensureAuthBoundEcdsaKey(
        alias: String,
        useStrongBox: Boolean = false,
        authValiditySeconds: Int = 0,
    ): Result<KeystoreKeyMetadata> {
        val existing = keystoreEngine.getKeyMetadata(alias)
        if (existing.isSuccess && existing.getOrNull()?.requiresUserAuth == true) {
            return existing
        }
        return keystoreEngine.generateEcdsaP256KeyPair(
            alias = alias,
            useStrongBox = useStrongBox,
            requireUserAuth = true,
            authValiditySeconds = authValiditySeconds,
            allowDeviceCredential = false,
        )
    }

    /**
     * Builds a [BiometricPrompt.CryptoObject] wrapping an AES-GCM [Cipher] for [alias].
     * When [iv] is `null`, the cipher is initialized for encryption; otherwise decryption.
     */
    fun createCipherCryptoObject(
        alias: String,
        iv: ByteArray? = null,
    ): Result<BiometricPrompt.CryptoObject> {
        val cipherResult = if (iv == null) {
            keystoreEngine.createAesEncryptCipher(alias)
        } else {
            keystoreEngine.createAesDecryptCipher(alias, iv)
        }
        return cipherResult.map { BiometricPrompt.CryptoObject(it) }
    }

    /**
     * Builds a [BiometricPrompt.CryptoObject] wrapping an ECDSA [Signature] for [alias].
     */
    fun createSignatureCryptoObject(alias: String): Result<BiometricPrompt.CryptoObject> {
        return keystoreEngine.createEcdsaSignSignature(alias)
            .map { BiometricPrompt.CryptoObject(it) }
    }

    /**
     * Streams [BiometricAuthOutcome] events while authenticating [cipher] with [BiometricPrompt].
     * Intermediate failed attempts emit [BiometricAuthOutcome.Failed] until a terminal outcome occurs.
     */
    fun authenticateWithCipherFlow(
        activity: FragmentActivity,
        cipher: Cipher,
        title: String,
        subtitle: String? = null,
        description: String? = null,
        negativeButtonText: String = "Cancel",
        allowedAuthenticators: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
    ): Flow<BiometricAuthOutcome> {
        return authenticateWithCryptoObjectFlow(
            activity = activity,
            cryptoObject = BiometricPrompt.CryptoObject(cipher),
            title = title,
            subtitle = subtitle,
            description = description,
            negativeButtonText = negativeButtonText,
            allowedAuthenticators = allowedAuthenticators,
        )
    }

    /**
     * Streams [BiometricAuthOutcome] events while authenticating [signature] with [BiometricPrompt].
     */
    fun authenticateWithSignatureFlow(
        activity: FragmentActivity,
        signature: Signature,
        title: String,
        subtitle: String? = null,
        description: String? = null,
        negativeButtonText: String = "Cancel",
        allowedAuthenticators: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
    ): Flow<BiometricAuthOutcome> {
        return authenticateWithCryptoObjectFlow(
            activity = activity,
            cryptoObject = BiometricPrompt.CryptoObject(signature),
            title = title,
            subtitle = subtitle,
            description = description,
            negativeButtonText = negativeButtonText,
            allowedAuthenticators = allowedAuthenticators,
        )
    }

    /**
     * Suspends until biometric authentication with [cipher] reaches a terminal outcome
     * ([BiometricAuthOutcome.Success], [BiometricAuthOutcome.Error], or
     * [BiometricAuthOutcome.HardwareUnavailable]).
     */
    suspend fun authenticateWithCipher(
        activity: FragmentActivity,
        cipher: Cipher,
        title: String,
        subtitle: String? = null,
        description: String? = null,
        negativeButtonText: String = "Cancel",
        allowedAuthenticators: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
    ): BiometricAuthOutcome {
        return authenticateWithCipherFlow(
            activity = activity,
            cipher = cipher,
            title = title,
            subtitle = subtitle,
            description = description,
            negativeButtonText = negativeButtonText,
            allowedAuthenticators = allowedAuthenticators,
        ).first { it !is BiometricAuthOutcome.Failed }
    }

    /**
     * Suspends until biometric authentication with [signature] reaches a terminal outcome.
     */
    suspend fun authenticateWithSignature(
        activity: FragmentActivity,
        signature: Signature,
        title: String,
        subtitle: String? = null,
        description: String? = null,
        negativeButtonText: String = "Cancel",
        allowedAuthenticators: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG,
    ): BiometricAuthOutcome {
        return authenticateWithSignatureFlow(
            activity = activity,
            signature = signature,
            title = title,
            subtitle = subtitle,
            description = description,
            negativeButtonText = negativeButtonText,
            allowedAuthenticators = allowedAuthenticators,
        ).first { it !is BiometricAuthOutcome.Failed }
    }

    private fun authenticateWithCryptoObjectFlow(
        activity: FragmentActivity,
        cryptoObject: BiometricPrompt.CryptoObject,
        title: String,
        subtitle: String?,
        description: String?,
        negativeButtonText: String,
        allowedAuthenticators: Int,
    ): Flow<BiometricAuthOutcome> = callbackFlow {
        val availability = checkBiometricAvailability(allowedAuthenticators)
        if (!availability.isAvailable) {
            trySend(
                BiometricAuthOutcome.HardwareUnavailable(
                    reason = "Biometric authentication unavailable: ${availability.statusLabel}",
                    statusCode = availability.statusCode,
                ),
            )
            close()
            return@callbackFlow
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            (allowedAuthenticators and BiometricManager.Authenticators.DEVICE_CREDENTIAL) != 0
        ) {
            trySend(
                BiometricAuthOutcome.Error(
                    errorCode = BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
                    message = "DEVICE_CREDENTIAL cannot be combined with CryptoObject below Android 11 (API 30).",
                ),
            )
            close()
            return@callbackFlow
        }

        var prompt: BiometricPrompt? = null
        withContext(Dispatchers.Main.immediate) {
            runCatching {
                val executor = ContextCompat.getMainExecutor(activity)
                val callback = object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        trySend(
                            BiometricAuthOutcome.Success(
                                cryptoObject = result.cryptoObject,
                                authenticationType = result.authenticationType,
                            ),
                        )
                        close()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        val outcome = if (
                            errorCode == BiometricPrompt.ERROR_HW_UNAVAILABLE ||
                            errorCode == BiometricPrompt.ERROR_HW_NOT_PRESENT
                        ) {
                            BiometricAuthOutcome.HardwareUnavailable(
                                reason = errString.toString(),
                                statusCode = errorCode,
                            )
                        } else {
                            BiometricAuthOutcome.Error(
                                errorCode = errorCode,
                                message = errString.toString(),
                            )
                        }
                        trySend(outcome)
                        close()
                    }

                    override fun onAuthenticationFailed() {
                        trySend(BiometricAuthOutcome.Failed)
                    }
                }

                val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setAllowedAuthenticators(allowedAuthenticators)
                    .apply {
                        if (!subtitle.isNullOrBlank()) setSubtitle(subtitle)
                        if (!description.isNullOrBlank()) setDescription(description)
                        val allowsDeviceCredential =
                            (allowedAuthenticators and BiometricManager.Authenticators.DEVICE_CREDENTIAL) != 0
                        if (!allowsDeviceCredential) {
                            setNegativeButtonText(negativeButtonText)
                        }
                    }

                prompt = BiometricPrompt(activity, executor, callback).also {
                    it.authenticate(promptInfoBuilder.build(), cryptoObject)
                }
            }.onFailure { throwable ->
                trySend(
                    BiometricAuthOutcome.Error(
                        errorCode = BiometricPrompt.ERROR_UNABLE_TO_PROCESS,
                        message = throwable.message ?: "Failed to start biometric prompt",
                    ),
                )
                close()
            }
        }

        awaitClose {
            runCatching { prompt?.cancelAuthentication() }
        }
    }
}
