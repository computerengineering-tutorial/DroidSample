package com.example.droidsample.security

import android.content.Context
import android.graphics.Bitmap
import android.hardware.biometrics.BiometricManager as PlatformBiometricManager
import android.hardware.biometrics.BiometricPrompt as PlatformBiometricPrompt
import android.hardware.biometrics.PromptContentItemBulletedText
import android.hardware.biometrics.PromptContentItemPlainText
import android.hardware.biometrics.PromptContentViewWithMoreOptionsButton
import android.hardware.biometrics.PromptVerticalListContentView
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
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
     * Queries platform `android.hardware.biometrics.BiometricManager` (API 29-36) for capability,
     * localized UI strings (API 31+), last authentication timestamp (API 35+), and
     * `PromptVerticalListContentView` limits (API 35+).
     */
    fun checkPlatformBiometricStatus(
        authenticators: Int = PlatformBiometricManager.Authenticators.BIOMETRIC_STRONG,
    ): PlatformBiometricStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return PlatformBiometricStatus(
                canAuthenticateStatus = -1,
                canAuthenticateLabel = "REQUIRES_API_29",
                lastAuthTimeMs = -1L,
                buttonLabel = null,
                promptMessage = null,
                settingName = null,
                supportsContentViewApi35 = false,
                maxListItemsApi35 = 0,
                maxItemCharsApi35 = 0,
            )
        }
        return checkPlatformBiometricStatusApi29(authenticators)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun checkPlatformBiometricStatusApi29(authenticators: Int): PlatformBiometricStatus {
        val manager = context.getSystemService(PlatformBiometricManager::class.java)
            ?: return PlatformBiometricStatus(
                canAuthenticateStatus = -1,
                canAuthenticateLabel = "SERVICE_UNAVAILABLE",
                lastAuthTimeMs = -1L,
                buttonLabel = null,
                promptMessage = null,
                settingName = null,
                supportsContentViewApi35 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
                maxListItemsApi35 = 0,
                maxItemCharsApi35 = 0,
            )

        val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.canAuthenticate(authenticators)
        } else {
            @Suppress("DEPRECATION")
            manager.canAuthenticate()
        }

        val label = decodePlatformBiometricStatus(status)
        val strings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { manager.getStrings(authenticators) }.getOrNull()
        } else {
            null
        }
        val lastAuthTime = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { manager.getLastAuthenticationTime(authenticators) }
                .getOrDefault(PlatformBiometricManager.BIOMETRIC_NO_AUTHENTICATION)
        } else {
            -1L
        }
        val maxItems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            PromptVerticalListContentView.getMaxItemCount()
        } else {
            0
        }
        val maxChars = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            PromptVerticalListContentView.getMaxEachItemCharacterNumber()
        } else {
            0
        }

        return PlatformBiometricStatus(
            canAuthenticateStatus = status,
            canAuthenticateLabel = label,
            lastAuthTimeMs = lastAuthTime,
            buttonLabel = strings?.buttonLabel?.toString(),
            promptMessage = strings?.promptMessage?.toString(),
            settingName = strings?.settingName?.toString(),
            supportsContentViewApi35 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
            maxListItemsApi35 = maxItems,
            maxItemCharsApi35 = maxChars,
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun decodePlatformBiometricStatus(status: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
            status == PlatformBiometricManager.BIOMETRIC_ERROR_IDENTITY_CHECK_NOT_ACTIVE
        ) {
            return "IDENTITY_CHECK_NOT_ACTIVE"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
            status == PlatformBiometricManager.BIOMETRIC_ERROR_NOT_ENABLED_FOR_APPS
        ) {
            return "NOT_ENABLED_FOR_APPS"
        }
        return when (status) {
            PlatformBiometricManager.BIOMETRIC_SUCCESS -> "BIOMETRIC_SUCCESS"
            PlatformBiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "HW_UNAVAILABLE"
            PlatformBiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "NONE_ENROLLED"
            PlatformBiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "NO_HARDWARE"
            PlatformBiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> "SECURITY_UPDATE_REQUIRED"
            else -> "STATUS_$status"
        }
    }

    /**
     * Launches the platform `android.hardware.biometrics.BiometricPrompt` (API 29+) with optional
     * Android 15 (API 35+) `PromptVerticalListContentView` or `PromptContentViewWithMoreOptionsButton`
     * and custom logo metadata.
     */
    fun authenticateWithPlatformPromptFlow(
        title: String,
        subtitle: String,
        description: String,
        useMoreOptionsContentView: Boolean = false,
        bulletedItems: List<String> = listOf("Hardware-backed KeyMint session", "Per-use biometric verification"),
        plainItems: List<String> = listOf("Audit ID: DROID-35-SEC"),
        useLogoBitmap: Boolean = false,
        allowedAuthenticators: Int = PlatformBiometricManager.Authenticators.BIOMETRIC_STRONG,
        onMoreOptionsClicked: () -> Unit = {},
    ): Flow<BiometricAuthOutcome> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            trySend(
                BiometricAuthOutcome.HardwareUnavailable(
                    reason = "Platform BiometricPrompt requires API 28+.",
                ),
            )
            close()
            return@callbackFlow
        }

        val cancellationSignal = CancellationSignal()
        val executor = ContextCompat.getMainExecutor(context)
        val callback = object : PlatformBiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: PlatformBiometricPrompt.AuthenticationResult) {
                val authType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    result.authenticationType
                } else {
                    0
                }
                trySend(
                    BiometricAuthOutcome.Success(
                        cryptoObject = null,
                        authenticationType = authType,
                    ),
                )
                close()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                trySend(
                    BiometricAuthOutcome.Error(
                        errorCode = errorCode,
                        message = errString.toString(),
                    ),
                )
                close()
            }

            override fun onAuthenticationFailed() {
                trySend(BiometricAuthOutcome.Failed)
            }
        }

        runCatching {
            val builder = PlatformBiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setDescription(description)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setConfirmationRequired(true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(allowedAuthenticators)
            }
            val allowsDeviceCredential = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                (allowedAuthenticators and PlatformBiometricManager.Authenticators.DEVICE_CREDENTIAL) != 0
            if (!allowsDeviceCredential) {
                builder.setNegativeButton("Cancel", executor) { _, _ ->
                    cancellationSignal.cancel()
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                configurePlatformPromptApi35(
                    builder = builder,
                    executor = executor,
                    useMoreOptionsContentView = useMoreOptionsContentView,
                    bulletedItems = bulletedItems,
                    plainItems = plainItems,
                    useLogoBitmap = useLogoBitmap,
                    onMoreOptionsClicked = onMoreOptionsClicked,
                )
            }

            builder.build().authenticate(cancellationSignal, executor, callback)
        }.onFailure { throwable ->
            trySend(
                BiometricAuthOutcome.Error(
                    errorCode = -1,
                    message = throwable.message ?: "Platform BiometricPrompt failed",
                ),
            )
            close()
        }

        awaitClose {
            runCatching { cancellationSignal.cancel() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun configurePlatformPromptApi35(
        builder: PlatformBiometricPrompt.Builder,
        executor: java.util.concurrent.Executor,
        useMoreOptionsContentView: Boolean,
        bulletedItems: List<String>,
        plainItems: List<String>,
        useLogoBitmap: Boolean,
        onMoreOptionsClicked: () -> Unit,
    ) {
        builder.setLogoDescription("DroidSample Security")
        if (useLogoBitmap) {
            val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            builder.setLogoBitmap(bmp)
        } else {
            builder.setLogoRes(android.R.drawable.ic_lock_lock)
        }

        val contentView = if (useMoreOptionsContentView) {
            PromptContentViewWithMoreOptionsButton.Builder()
                .setDescription("Additional security details are available.")
                .setMoreOptionsButtonListener(executor) { _, _ -> onMoreOptionsClicked() }
                .build()
        } else {
            PromptVerticalListContentView.Builder()
                .setDescription("Verified security context")
                .apply {
                    bulletedItems.forEachIndexed { idx, text ->
                        if (idx == 0) {
                            addListItem(PromptContentItemBulletedText(text))
                        } else {
                            addListItem(PromptContentItemBulletedText(text), idx)
                        }
                    }
                    plainItems.forEach { text ->
                        addListItem(PromptContentItemPlainText(text))
                    }
                }
                .build()
        }
        builder.setContentView(contentView)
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
