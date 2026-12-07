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
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.RSAKeyGenParameterSpec
import java.util.Date
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.security.auth.x500.X500Principal

/**
 * Hardware-backed cryptography engine built on top of `AndroidKeyStore`.
 *
 * Supports AES-256-GCM symmetric keys, ECDSA P-256 and RSA-2048 asymmetric keypairs,
 * optional StrongBox backing (API 28+ with TEE fallback), key attestation challenges,
 * full `KeyGenParameterSpec` inspection, and `KeyInfo` hardware-backing inspection.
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

    private val _lastSpecSummary = MutableStateFlow<KeyGenSpecSummary?>(null)

    /** Summary of the most recently constructed [KeyGenParameterSpec]. */
    val lastSpecSummary: StateFlow<KeyGenSpecSummary?> = _lastSpecSummary.asStateFlow()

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
     * Returns a reference catalog of `KeyProperties` constants supported by Android Keystore.
     */
    fun getKeyPropertiesCatalog(): Map<String, List<String>> {
        return mapOf(
            "Block Modes" to listOf(
                KeyProperties.BLOCK_MODE_GCM,
                KeyProperties.BLOCK_MODE_CBC,
                KeyProperties.BLOCK_MODE_CTR,
                KeyProperties.BLOCK_MODE_ECB,
            ),
            "Digests" to listOf(
                KeyProperties.DIGEST_NONE,
                KeyProperties.DIGEST_MD5,
                KeyProperties.DIGEST_SHA1,
                KeyProperties.DIGEST_SHA224,
                KeyProperties.DIGEST_SHA256,
                KeyProperties.DIGEST_SHA384,
                KeyProperties.DIGEST_SHA512,
            ),
            "Encryption Paddings" to listOf(
                KeyProperties.ENCRYPTION_PADDING_NONE,
                KeyProperties.ENCRYPTION_PADDING_PKCS7,
                KeyProperties.ENCRYPTION_PADDING_RSA_OAEP,
                KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1,
            ),
            "Symmetric & HMAC Algorithms" to listOf(
                KeyProperties.KEY_ALGORITHM_AES,
                @Suppress("DEPRECATION") KeyProperties.KEY_ALGORITHM_3DES,
                KeyProperties.KEY_ALGORITHM_HMAC_SHA1,
                KeyProperties.KEY_ALGORITHM_HMAC_SHA224,
                KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
                KeyProperties.KEY_ALGORITHM_HMAC_SHA384,
                KeyProperties.KEY_ALGORITHM_HMAC_SHA512,
            ),
            "Origins & Usage" to listOf(
                "GENERATED=${KeyProperties.ORIGIN_GENERATED}",
                "IMPORTED=${KeyProperties.ORIGIN_IMPORTED}",
                "SECURELY_IMPORTED=${KeyProperties.ORIGIN_SECURELY_IMPORTED}",
                "UNKNOWN=${KeyProperties.ORIGIN_UNKNOWN}",
                "UNRESTRICTED_USAGE=${KeyProperties.UNRESTRICTED_USAGE_COUNT}",
            ),
        )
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
        advancedOptions: KeyGenAdvancedOptions = KeyGenAdvancedOptions(),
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
                    advancedOptions = advancedOptions,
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
                        advancedOptions = advancedOptions,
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
        advancedOptions: KeyGenAdvancedOptions = KeyGenAdvancedOptions(),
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
                configureCertificateParams(alias)
                configureAuthAndHardware(
                    builder = this,
                    useStrongBox = strongBox,
                    requireUserAuth = requireUserAuth,
                    authValiditySeconds = authValiditySeconds,
                    allowDeviceCredential = allowDeviceCredential,
                    attestationChallenge = attestationChallenge,
                    advancedOptions = advancedOptions,
                )
            }.build().also { _lastSpecSummary.value = inspectKeyGenParameterSpec(it) }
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
        advancedOptions: KeyGenAdvancedOptions = KeyGenAdvancedOptions(),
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
                if (advancedOptions.useMgf1Sha256 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    setMgf1DigestsApi35(this)
                }
                configureCertificateParams(alias)
                configureAuthAndHardware(
                    builder = this,
                    useStrongBox = strongBox,
                    requireUserAuth = requireUserAuth,
                    authValiditySeconds = authValiditySeconds,
                    allowDeviceCredential = allowDeviceCredential,
                    attestationChallenge = attestationChallenge,
                    advancedOptions = advancedOptions,
                )
            }.build().also { _lastSpecSummary.value = inspectKeyGenParameterSpec(it) }
        }
    }

    /**
     * Extracts all properties from a [KeyGenParameterSpec] into a [KeyGenSpecSummary].
     */
    fun inspectKeyGenParameterSpec(spec: KeyGenParameterSpec): KeyGenSpecSummary {
        val isStrongBox = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) spec.isStrongBoxBacked else false
        val unlockedRequired = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) spec.isUnlockedDeviceRequired else false
        val userConfirmRequired = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) spec.isUserConfirmationRequired else false
        val userPresenceRequired = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) spec.isUserPresenceRequired else false
        val userAuthType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) spec.userAuthenticationType else 0
        val attestKeyAlias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) spec.attestKeyAlias else null
        val maxUsage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            spec.maxUsageCount
        } else {
            KeyProperties.UNRESTRICTED_USAGE_COUNT
        }
        val deviceProps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            spec.isDevicePropertiesAttestationIncluded
        } else {
            false
        }
        val mgf1Specified = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            spec.isMgf1DigestsSpecified
        } else {
            false
        }
        val mgf1Digests = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && mgf1Specified) {
            spec.mgf1Digests.toList().sorted()
        } else {
            emptyList()
        }
        val digestsSpecified = spec.isDigestsSpecified
        val digests = if (digestsSpecified) spec.digests.toList() else emptyList()

        return KeyGenSpecSummary(
            keystoreAlias = spec.keystoreAlias,
            algorithmSpecName = spec.algorithmParameterSpec?.javaClass?.simpleName ?: "None",
            attestKeyAlias = attestKeyAlias,
            hasAttestationChallenge = spec.attestationChallenge != null,
            blockModes = spec.blockModes.toList(),
            digests = digests,
            digestsSpecified = digestsSpecified,
            mgf1Digests = mgf1Digests,
            mgf1DigestsSpecified = mgf1Specified,
            encryptionPaddings = spec.encryptionPaddings.toList(),
            signaturePaddings = spec.signaturePaddings.toList(),
            certificateSubject = spec.certificateSubject.name,
            certificateSerial = spec.certificateSerialNumber.toString(),
            certificateNotBeforeMs = spec.certificateNotBefore.time,
            certificateNotAfterMs = spec.certificateNotAfter.time,
            validityStartMs = spec.keyValidityStart?.time,
            validityOriginationEndMs = spec.keyValidityForOriginationEnd?.time,
            validityConsumptionEndMs = spec.keyValidityForConsumptionEnd?.time,
            maxUsageCount = maxUsage,
            userAuthType = userAuthType,
            isStrongBoxBacked = isStrongBox,
            isDevicePropertiesAttestationIncluded = deviceProps,
            isInvalidatedByBiometricEnrollment = spec.isInvalidatedByBiometricEnrollment,
            isRandomizedEncryptionRequired = spec.isRandomizedEncryptionRequired,
            isUnlockedDeviceRequired = unlockedRequired,
            isUserAuthValidWhileOnBody = spec.isUserAuthenticationValidWhileOnBody,
            isUserConfirmationRequired = userConfirmRequired,
            isUserPresenceRequired = userPresenceRequired,
        )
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

            val remainingUsage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                keyInfo.remainingUsageCount
            } else {
                KeyProperties.UNRESTRICTED_USAGE_COUNT
            }
            val authTypeLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                decodeAuthType(keyInfo.userAuthenticationType)
            } else {
                if (keyInfo.isUserAuthenticationRequired) "BIOMETRIC_OR_CREDENTIAL" else "NONE"
            }
            val trustedPresence = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                keyInfo.isTrustedUserPresenceRequired
            } else {
                false
            }
            val userConfirmation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                keyInfo.isUserConfirmationRequired
            } else {
                false
            }
            @Suppress("DEPRECATION")
            val authEnforcedByHw = keyInfo.isUserAuthenticationRequirementEnforcedBySecureHardware

            KeystoreKeyMetadata(
                alias = keyInfo.keystoreAlias.ifEmpty { alias },
                algorithm = algorithmName,
                keySizeBits = keyInfo.keySize,
                isInsideSecureHardware = insideSecureHw,
                securityLevelString = securityLevelLabel,
                requiresUserAuth = keyInfo.isUserAuthenticationRequired,
                authValiditySeconds = validitySeconds,
                purposes = decodePurposes(keyInfo.purposes),
                originLabel = decodeOrigin(keyInfo.origin),
                remainingUsageCount = remainingUsage,
                userAuthTypeLabel = authTypeLabel,
                blockModes = keyInfo.blockModes.toList(),
                digests = keyInfo.digests.toList(),
                encryptionPaddings = keyInfo.encryptionPaddings.toList(),
                signaturePaddings = keyInfo.signaturePaddings.toList(),
                keyValidityStartMs = keyInfo.keyValidityStart?.time,
                keyValidityOriginationEndMs = keyInfo.keyValidityForOriginationEnd?.time,
                keyValidityConsumptionEndMs = keyInfo.keyValidityForConsumptionEnd?.time,
                isInvalidatedByBiometricEnrollment = keyInfo.isInvalidatedByBiometricEnrollment,
                isUserAuthValidWhileOnBody = keyInfo.isUserAuthenticationValidWhileOnBody,
                isTrustedUserPresenceRequired = trustedPresence,
                isUserConfirmationRequired = userConfirmation,
                isAuthEnforcedBySecureHardware = authEnforcedByHw,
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
        advancedOptions: KeyGenAdvancedOptions,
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
                advancedOptions = advancedOptions,
            )
        }.build().also { _lastSpecSummary.value = inspectKeyGenParameterSpec(it) }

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

    private fun KeyGenParameterSpec.Builder.configureCertificateParams(alias: String) {
        val now = Date()
        val oneYearLater = Date(now.time + 365L * 24L * 60L * 60L * 1000L)
        setCertificateSubject(X500Principal("CN=$alias, O=DroidSample"))
        setCertificateSerialNumber(BigInteger.valueOf(now.time))
        setCertificateNotBefore(now)
        setCertificateNotAfter(oneYearLater)
    }

    private fun configureAuthAndHardware(
        builder: KeyGenParameterSpec.Builder,
        useStrongBox: Boolean,
        requireUserAuth: Boolean,
        authValiditySeconds: Int,
        allowDeviceCredential: Boolean,
        attestationChallenge: ByteArray?,
        advancedOptions: KeyGenAdvancedOptions,
    ) {
        builder.setRandomizedEncryptionRequired(advancedOptions.randomizedEncryptionRequired)
        builder.setInvalidatedByBiometricEnrollment(advancedOptions.invalidateOnBiometricEnrollment)
        builder.setUserAuthenticationValidWhileOnBody(advancedOptions.validWhileOnBody)

        if (advancedOptions.enableValidityWindow) {
            val now = Date()
            val end = Date(now.time + advancedOptions.validityDays.coerceAtLeast(1) * 24L * 60L * 60L * 1000L)
            builder.setKeyValidityStart(now)
            @Suppress("DEPRECATION")
            builder.setKeyValidityEnd(end)
            builder.setKeyValidityForOriginationEnd(end)
            builder.setKeyValidityForConsumptionEnd(end)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (useStrongBox) {
                setStrongBoxBackedApi28(builder, true)
            }
            configureAuthAndHardwareApi28(builder, advancedOptions)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            configureAuthAndHardwareApi31(builder, advancedOptions)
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

    @RequiresApi(Build.VERSION_CODES.P)
    private fun configureAuthAndHardwareApi28(
        builder: KeyGenParameterSpec.Builder,
        options: KeyGenAdvancedOptions,
    ) {
        builder.setUnlockedDeviceRequired(options.unlockedDeviceRequired)
        builder.setUserConfirmationRequired(options.userConfirmationRequired)
        builder.setUserPresenceRequired(options.userPresenceRequired)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun configureAuthAndHardwareApi31(
        builder: KeyGenParameterSpec.Builder,
        options: KeyGenAdvancedOptions,
    ) {
        if (options.maxUsageCount > 0) {
            builder.setMaxUsageCount(options.maxUsageCount)
        }
        builder.setDevicePropertiesAttestationIncluded(options.includeDevicePropertiesAttestation)
        if (options.attestKeyAlias.isNotBlank()) {
            builder.setAttestKeyAlias(options.attestKeyAlias.trim())
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun setMgf1DigestsApi35(builder: KeyGenParameterSpec.Builder) {
        builder.setMgf1Digests(KeyProperties.DIGEST_SHA256)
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
            KeyProperties.SECURITY_LEVEL_UNKNOWN -> "UNKNOWN"
            else -> "UNKNOWN"
        }
    }

    private fun decodeOrigin(origin: Int): String {
        return when (origin) {
            KeyProperties.ORIGIN_GENERATED -> "GENERATED"
            KeyProperties.ORIGIN_IMPORTED -> "IMPORTED"
            KeyProperties.ORIGIN_SECURELY_IMPORTED -> "SECURELY_IMPORTED"
            KeyProperties.ORIGIN_UNKNOWN -> "UNKNOWN"
            else -> "ORIGIN_$origin"
        }
    }

    private fun decodeAuthType(authType: Int): String {
        if (authType == 0) return "NONE"
        val parts = mutableListOf<String>()
        if (authType and KeyProperties.AUTH_BIOMETRIC_STRONG != 0) parts.add("BIOMETRIC_STRONG")
        if (authType and KeyProperties.AUTH_DEVICE_CREDENTIAL != 0) parts.add("DEVICE_CREDENTIAL")
        return if (parts.isEmpty()) "TYPE_$authType" else parts.joinToString(" | ")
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
