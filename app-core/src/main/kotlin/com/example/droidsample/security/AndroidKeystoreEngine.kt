package com.example.droidsample.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Base64
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.RSAKeyGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed cryptography engine built on top of `AndroidKeyStore`.
 *
 * Supports AES-256-GCM symmetric keys, ECDSA P-256 and RSA-2048 asymmetric keypairs,
 * optional StrongBox backing (API 28+ with TEE fallback), key attestation challenges,
 * and `KeyInfo` hardware-backing inspection.
 */
class AndroidKeystoreEngine(
    private val context: Context,
) {
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply {
        load(null)
    }

    private val _aliases = MutableStateFlow<List<String>>(emptyList())

    /** Live list of key aliases currently stored in `AndroidKeyStore`. */
    val aliases: StateFlow<List<String>> = _aliases.asStateFlow()

    init {
        refreshAliases()
    }

    /**
     * Returns `true` if the device advertises StrongBox Keymaster/KeyMint hardware (API 28+).
     */
    fun isStrongBoxSupported(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
    }

    /**
     * Lists all key aliases currently present in `AndroidKeyStore` and updates [aliases].
     */
    fun listAliases(): List<String> {
        val list = runCatching {
            keyStore.load(null)
            keyStore.aliases().toList().sorted()
        }.getOrDefault(emptyList())
        _aliases.value = list
        return list
    }

    /**
     * Deletes the key entry for [alias] if it exists.
     */
    fun deleteKey(alias: String): Boolean {
        return runCatching {
            if (keyStore.containsAlias(alias)) {
                keyStore.deleteEntry(alias)
                refreshAliases()
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Generates an AES-256-GCM [SecretKey] under [alias].
     */
    fun generateAes256GcmKey(
        alias: String,
        useStrongBox: Boolean = false,
        fallbackToTeeOnStrongBoxFailure: Boolean = true,
        requireUserAuth: Boolean = false,
        authValiditySeconds: Int = 0,
        allowDeviceCredential: Boolean = false,
        attestationChallenge: ByteArray? = null,
    ): Result<KeystoreKeyMetadata> {
        val tryStrongBox = useStrongBox && isStrongBoxSupported()
        return runCatching {
            try {
                generateAesKeyInternal(
                    alias = alias,
                    useStrongBox = tryStrongBox,
                    requireUserAuth = requireUserAuth,
                    authValiditySeconds = authValiditySeconds,
                    allowDeviceCredential = allowDeviceCredential,
                    attestationChallenge = attestationChallenge,
                )
            } catch (e: Exception) {
                if (tryStrongBox && fallbackToTeeOnStrongBoxFailure && isStrongBoxUnavailable(e)) {
                    generateAesKeyInternal(
                        alias = alias,
                        useStrongBox = false,
                        requireUserAuth = requireUserAuth,
                        authValiditySeconds = authValiditySeconds,
                        allowDeviceCredential = allowDeviceCredential,
                        attestationChallenge = attestationChallenge,
                    )
                } else {
                    throw e
                }
            }
            refreshAliases()
            getKeyMetadata(alias).getOrThrow()
        }
    }

    /**
     * Generates an ECDSA P-256 (`secp256r1`) keypair under [alias].
     */
    fun generateEcdsaP256KeyPair(
        alias: String,
        useStrongBox: Boolean = false,
        fallbackToTeeOnStrongBoxFailure: Boolean = true,
        requireUserAuth: Boolean = false,
        authValiditySeconds: Int = 0,
        allowDeviceCredential: Boolean = false,
        attestationChallenge: ByteArray? = null,
    ): Result<KeystoreKeyMetadata> {
        return generateKeyPairWithFallback(
            alias = alias,
            algorithm = KeyProperties.KEY_ALGORITHM_EC,
            useStrongBox = useStrongBox,
            fallbackToTeeOnStrongBoxFailure = fallbackToTeeOnStrongBoxFailure,
        ) { strongBox ->
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
            ).apply {
                setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                configureAuthAndHardware(
                    builder = this,
                    useStrongBox = strongBox,
                    requireUserAuth = requireUserAuth,
                    authValiditySeconds = authValiditySeconds,
                    allowDeviceCredential = allowDeviceCredential,
                    attestationChallenge = attestationChallenge,
                )
            }.build()
        }
    }

    /**
     * Generates an RSA-2048 keypair under [alias] for signing/verification and encryption/decryption.
     */
    fun generateRsa2048KeyPair(
        alias: String,
        useStrongBox: Boolean = false,
        fallbackToTeeOnStrongBoxFailure: Boolean = true,
        requireUserAuth: Boolean = false,
        authValiditySeconds: Int = 0,
        allowDeviceCredential: Boolean = false,
        attestationChallenge: ByteArray? = null,
    ): Result<KeystoreKeyMetadata> {
        return generateKeyPairWithFallback(
            alias = alias,
            algorithm = KeyProperties.KEY_ALGORITHM_RSA,
            useStrongBox = useStrongBox,
            fallbackToTeeOnStrongBoxFailure = fallbackToTeeOnStrongBoxFailure,
        ) { strongBox ->
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_SIGN or
                    KeyProperties.PURPOSE_VERIFY or
                    KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT,
            ).apply {
                setKeySize(RSA_KEY_SIZE_BITS)
                setAlgorithmParameterSpec(RSAKeyGenParameterSpec(RSA_KEY_SIZE_BITS, RSAKeyGenParameterSpec.F4))
                setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PSS, KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP, KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                configureAuthAndHardware(
                    builder = this,
                    useStrongBox = strongBox,
                    requireUserAuth = requireUserAuth,
                    authValiditySeconds = authValiditySeconds,
                    allowDeviceCredential = allowDeviceCredential,
                    attestationChallenge = attestationChallenge,
                )
            }.build()
        }
    }

    /**
     * Inspects [alias] using `KeyInfo` to determine hardware backing, security level, and auth rules.
     */
    fun getKeyMetadata(alias: String): Result<KeystoreKeyMetadata> {
        return runCatching {
            keyStore.load(null)
            val entry = keyStore.getEntry(alias, null)
                ?: throw IllegalArgumentException("Key alias '$alias' not found in AndroidKeyStore")

            val keyInfo: KeyInfo
            val algorithmName: String

            when (entry) {
                is KeyStore.SecretKeyEntry -> {
                    val secretKey = entry.secretKey
                    algorithmName = secretKey.algorithm
                    val factory = SecretKeyFactory.getInstance(secretKey.algorithm, ANDROID_KEYSTORE_PROVIDER)
                    keyInfo = factory.getKeySpec(secretKey, KeyInfo::class.java) as KeyInfo
                }
                is KeyStore.PrivateKeyEntry -> {
                    val privateKey = entry.privateKey
                    algorithmName = privateKey.algorithm
                    val factory = KeyFactory.getInstance(privateKey.algorithm, ANDROID_KEYSTORE_PROVIDER)
                    keyInfo = factory.getKeySpec(privateKey, KeyInfo::class.java)
                }
                else -> throw IllegalStateException("Unsupported KeyStore entry type for '$alias'")
            }

            @Suppress("DEPRECATION")
            val insideSecureHw = keyInfo.isInsideSecureHardware
            val securityLevelLabel = resolveSecurityLevelString(keyInfo, insideSecureHw)

            @Suppress("DEPRECATION")
            val validitySeconds = keyInfo.userAuthenticationValidityDurationSeconds

            KeystoreKeyMetadata(
                alias = alias,
                algorithm = algorithmName,
                keySizeBits = keyInfo.keySize,
                isInsideSecureHardware = insideSecureHw,
                securityLevelString = securityLevelLabel,
                requiresUserAuth = keyInfo.isUserAuthenticationRequired,
                authValiditySeconds = validitySeconds,
                purposes = decodePurposes(keyInfo.purposes),
            )
        }
    }

    /**
     * Returns the X.509 certificate chain for an asymmetric keypair (used for attestation inspection).
     */
    fun getCertificateChain(alias: String): Result<List<Certificate>> {
        return runCatching {
            keyStore.load(null)
            val chain = keyStore.getCertificateChain(alias)
                ?: throw IllegalArgumentException("No certificate chain found for alias '$alias'")
            chain.toList()
        }
    }

    /**
     * Encrypts [plaintext] using the AES-256-GCM key stored at [alias].
     */
    fun encryptAesGcm(alias: String, plaintext: ByteArray): Result<EncryptedPayload> {
        return runCatching {
            val cipher = createAesEncryptCipher(alias).getOrThrow()
            val ciphertext = cipher.doFinal(plaintext)
            EncryptedPayload(
                ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
                ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
                algorithm = AES_GCM_TRANSFORMATION,
            )
        }
    }

    /**
     * Decrypts [payload] using the AES-256-GCM key stored at [alias].
     */
    fun decryptAesGcm(alias: String, payload: EncryptedPayload): Result<ByteArray> {
        return runCatching {
            val iv = Base64.decode(payload.ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(payload.ciphertextBase64, Base64.NO_WRAP)
            val cipher = createAesDecryptCipher(alias, iv).getOrThrow()
            cipher.doFinal(ciphertext)
        }
    }

    /**
     * Signs [data] using the ECDSA P-256 private key stored at [alias].
     */
    fun signEcdsa(alias: String, data: ByteArray): Result<ByteArray> {
        return runCatching {
            val signature = createEcdsaSignSignature(alias).getOrThrow()
            signature.update(data)
            signature.sign()
        }
    }

    /**
     * Verifies [signatureBytes] against [data] using the ECDSA public key stored at [alias].
     */
    fun verifyEcdsa(alias: String, data: ByteArray, signatureBytes: ByteArray): Result<Boolean> {
        return runCatching {
            keyStore.load(null)
            val certificate = keyStore.getCertificate(alias)
                ?: throw IllegalArgumentException("No certificate found for alias '$alias'")
            val signature = Signature.getInstance(ECDSA_SHA256_ALGORITHM).apply {
                initVerify(certificate.publicKey)
                update(data)
            }
            signature.verify(signatureBytes)
        }
    }

    /**
     * Creates an initialized [Cipher] in `ENCRYPT_MODE` for [alias] (suitable for `CryptoObject`).
     */
    fun createAesEncryptCipher(alias: String): Result<Cipher> {
        return runCatching {
            val secretKey = getSecretKey(alias)
            Cipher.getInstance(AES_GCM_TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, secretKey)
            }
        }
    }

    /**
     * Creates an initialized [Cipher] in `DECRYPT_MODE` for [alias] and [iv] (suitable for `CryptoObject`).
     */
    fun createAesDecryptCipher(alias: String, iv: ByteArray): Result<Cipher> {
        return runCatching {
            val secretKey = getSecretKey(alias)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            Cipher.getInstance(AES_GCM_TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, secretKey, spec)
            }
        }
    }

    /**
     * Creates an initialized [Signature] (`SHA256withECDSA`) for [alias] (suitable for `CryptoObject`).
     */
    fun createEcdsaSignSignature(alias: String): Result<Signature> {
        return runCatching {
            val privateKey = getPrivateKey(alias)
            Signature.getInstance(ECDSA_SHA256_ALGORITHM).apply {
                initSign(privateKey)
            }
        }
    }

    private fun generateAesKeyInternal(
        alias: String,
        useStrongBox: Boolean,
        requireUserAuth: Boolean,
        authValiditySeconds: Int,
        allowDeviceCredential: Boolean,
        attestationChallenge: ByteArray?,
    ): SecretKey {
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        ).apply {
            setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            setKeySize(AES_KEY_SIZE_BITS)
            configureAuthAndHardware(
                builder = this,
                useStrongBox = useStrongBox,
                requireUserAuth = requireUserAuth,
                authValiditySeconds = authValiditySeconds,
                allowDeviceCredential = allowDeviceCredential,
                attestationChallenge = attestationChallenge,
            )
        }.build()

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE_PROVIDER,
        )
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun generateKeyPairWithFallback(
        alias: String,
        algorithm: String,
        useStrongBox: Boolean,
        fallbackToTeeOnStrongBoxFailure: Boolean,
        specFactory: (strongBox: Boolean) -> KeyGenParameterSpec,
    ): Result<KeystoreKeyMetadata> {
        val tryStrongBox = useStrongBox && isStrongBoxSupported()
        return runCatching {
            try {
                generateKeyPairInternal(algorithm, specFactory(tryStrongBox))
            } catch (e: Exception) {
                if (tryStrongBox && fallbackToTeeOnStrongBoxFailure && isStrongBoxUnavailable(e)) {
                    generateKeyPairInternal(algorithm, specFactory(false))
                } else {
                    throw e
                }
            }
            refreshAliases()
            getKeyMetadata(alias).getOrThrow()
        }
    }

    private fun generateKeyPairInternal(
        algorithm: String,
        spec: KeyGenParameterSpec,
    ): KeyPair {
        val generator = KeyPairGenerator.getInstance(algorithm, ANDROID_KEYSTORE_PROVIDER)
        generator.initialize(spec)
        return generator.generateKeyPair()
    }

    private fun configureAuthAndHardware(
        builder: KeyGenParameterSpec.Builder,
        useStrongBox: Boolean,
        requireUserAuth: Boolean,
        authValiditySeconds: Int,
        allowDeviceCredential: Boolean,
        attestationChallenge: ByteArray?,
    ) {
        if (useStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            setStrongBoxBackedApi28(builder, true)
        }
        if (attestationChallenge != null && attestationChallenge.isNotEmpty()) {
            builder.setAttestationChallenge(attestationChallenge)
        }
        if (requireUserAuth) {
            builder.setUserAuthenticationRequired(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setUserAuthParametersApi30(builder, authValiditySeconds, allowDeviceCredential)
            } else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(
                    if (authValiditySeconds > 0) authValiditySeconds else -1,
                )
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun setStrongBoxBackedApi28(builder: KeyGenParameterSpec.Builder, backed: Boolean) {
        builder.setIsStrongBoxBacked(backed)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun setUserAuthParametersApi30(
        builder: KeyGenParameterSpec.Builder,
        authValiditySeconds: Int,
        allowDeviceCredential: Boolean,
    ) {
        val timeout = authValiditySeconds.coerceAtLeast(0)
        val authTypes = if (allowDeviceCredential) {
            KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
        } else {
            KeyProperties.AUTH_BIOMETRIC_STRONG
        }
        builder.setUserAuthenticationParameters(timeout, authTypes)
    }

    private fun isStrongBoxUnavailable(error: Throwable): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            isStrongBoxUnavailableApi28(error)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun isStrongBoxUnavailableApi28(error: Throwable): Boolean {
        return error is StrongBoxUnavailableException ||
            error.cause is StrongBoxUnavailableException
    }

    private fun resolveSecurityLevelString(
        keyInfo: KeyInfo,
        insideSecureHardware: Boolean,
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return resolveSecurityLevelApi31(keyInfo)
        }
        return if (insideSecureHardware) "SECURE_HARDWARE" else "SOFTWARE"
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun resolveSecurityLevelApi31(keyInfo: KeyInfo): String {
        return when (keyInfo.securityLevel) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> "STRONGBOX"
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TRUSTED_ENVIRONMENT"
            KeyProperties.SECURITY_LEVEL_SOFTWARE -> "SOFTWARE"
            KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> "UNKNOWN_SECURE"
            else -> "UNKNOWN"
        }
    }

    private fun decodePurposes(purposes: Int): List<String> {
        val result = mutableListOf<String>()
        if (purposes and KeyProperties.PURPOSE_ENCRYPT != 0) result.add("ENCRYPT")
        if (purposes and KeyProperties.PURPOSE_DECRYPT != 0) result.add("DECRYPT")
        if (purposes and KeyProperties.PURPOSE_SIGN != 0) result.add("SIGN")
        if (purposes and KeyProperties.PURPOSE_VERIFY != 0) result.add("VERIFY")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            purposes and KeyProperties.PURPOSE_WRAP_KEY != 0
        ) {
            result.add("WRAP_KEY")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (purposes and KeyProperties.PURPOSE_AGREE_KEY != 0) result.add("AGREE_KEY")
            if (purposes and KeyProperties.PURPOSE_ATTEST_KEY != 0) result.add("ATTEST_KEY")
        }
        return result
    }

    private fun getSecretKey(alias: String): SecretKey {
        keyStore.load(null)
        val entry = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
            ?: throw IllegalArgumentException("SecretKey not found for alias '$alias'")
        return entry.secretKey
    }

    private fun getPrivateKey(alias: String): PrivateKey {
        keyStore.load(null)
        val entry = keyStore.getEntry(alias, null) as? KeyStore.PrivateKeyEntry
            ?: throw IllegalArgumentException("PrivateKey not found for alias '$alias'")
        return entry.privateKey
    }

    private fun refreshAliases() {
        listAliases()
    }

    companion object {
        const val ANDROID_KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        const val ECDSA_SHA256_ALGORITHM = "SHA256withECDSA"
        const val AES_KEY_SIZE_BITS = 256
        const val RSA_KEY_SIZE_BITS = 2048
        const val GCM_TAG_LENGTH_BITS = 128
    }
}
