package com.example.droidsample.security

import android.os.Build
import android.util.Base64
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM/Android cryptographic utilities for hashing, HMAC, PBKDF2 key derivation,
 * and X.509 certificate chain / Keystore attestation inspection.
 */
object SecureDigestAndCipherLab {

    /** Android Key Attestation X.509 extension OID. */
    const val KEY_ATTESTATION_OID = "1.3.6.1.4.1.11129.2.1.17"

    private const val PBKDF2_SHA256 = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_SHA1 = "PBKDF2WithHmacSHA1"

    /**
     * Computes a SHA-256 digest of [input] and returns the raw hash bytes.
     */
    fun sha256(input: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(input)
    }

    /**
     * Computes a SHA-256 digest of [input] and returns a lowercase hex string.
     */
    fun sha256Hex(input: ByteArray): String = sha256(input).toHexString()

    /**
     * Computes a SHA-512 digest of [input] and returns the raw hash bytes.
     */
    fun sha512(input: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-512").digest(input)
    }

    /**
     * Computes a SHA-512 digest of [input] and returns a lowercase hex string.
     */
    fun sha512Hex(input: ByteArray): String = sha512(input).toHexString()

    /**
     * Computes an HMAC-SHA256 authentication tag over [data] using [key].
     */
    fun hmacSha256(key: ByteArray, data: ByteArray): Result<ByteArray> {
        return runCatching {
            require(key.isNotEmpty()) { "HMAC key must not be empty" }
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            mac.doFinal(data)
        }
    }

    /**
     * Computes an HMAC-SHA256 tag and returns a Base64-encoded (`NO_WRAP`) string.
     */
    fun hmacSha256Base64(key: ByteArray, data: ByteArray): Result<String> {
        return hmacSha256(key, data).map { Base64.encodeToString(it, Base64.NO_WRAP) }
    }

    /**
     * Generates a cryptographically secure random salt of [lengthBytes].
     */
    fun generateSalt(lengthBytes: Int = 16): ByteArray {
        require(lengthBytes > 0) { "Salt length must be positive" }
        return ByteArray(lengthBytes).also { SecureRandom().nextBytes(it) }
    }

    /**
     * Derives a key of [keyLengthBits] bits from [password] and [salt] using PBKDF2.
     * Uses `PBKDF2WithHmacSHA256` on API 26+ and falls back to `PBKDF2WithHmacSHA1` on API 24-25.
     */
    fun deriveKeyPbkdf2(
        password: CharArray,
        salt: ByteArray,
        iterations: Int = 100_000,
        keyLengthBits: Int = 256,
    ): Result<ByteArray> {
        return runCatching {
            require(password.isNotEmpty()) { "Password must not be empty" }
            require(salt.isNotEmpty()) { "Salt must not be empty" }
            require(iterations > 0) { "Iterations must be positive" }
            require(keyLengthBits > 0 && keyLengthBits % 8 == 0) {
                "Key length must be a positive multiple of 8 bits"
            }

            val algorithm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PBKDF2_SHA256
            } else {
                PBKDF2_SHA1
            }
            val spec = PBEKeySpec(password, salt, iterations, keyLengthBits)
            try {
                SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        }
    }

    /**
     * Parses a collection of encoded X.509 certificates (DER or PEM bytes) using [CertificateFactory].
     */
    fun parseX509CertificateChain(encodedChain: ByteArray): Result<List<AttestationCertificateInfo>> {
        return runCatching {
            val factory = CertificateFactory.getInstance("X.509")
            val certs = ByteArrayInputStream(encodedChain).use { stream ->
                factory.generateCertificates(stream)
            }
            certs.mapNotNull { it as? X509Certificate }.map { it.toAttestationInfo() }
        }
    }

    /**
     * Inspects an in-memory [Certificate] chain (e.g., from `KeyStore.getCertificateChain`)
     * by re-parsing/validating via `CertificateFactory("X.509")` and extracting attestation metadata.
     */
    fun inspectCertificateChain(chain: List<Certificate>): Result<List<AttestationCertificateInfo>> {
        return runCatching {
            val factory = CertificateFactory.getInstance("X.509")
            chain.map { cert ->
                val x509 = cert as? X509Certificate
                    ?: ByteArrayInputStream(cert.encoded).use { stream ->
                        factory.generateCertificate(stream) as X509Certificate
                    }
                x509.toAttestationInfo()
            }
        }
    }

    private fun X509Certificate.toAttestationInfo(): AttestationCertificateInfo {
        val hasAttestation = getExtensionValue(KEY_ATTESTATION_OID) != null
        return AttestationCertificateInfo(
            subjectDn = subjectX500Principal.name,
            issuerDn = issuerX500Principal.name,
            serialNumberHex = serialNumber.toString(16),
            sigAlgName = sigAlgName,
            notBeforeMillis = notBefore.time,
            notAfterMillis = notAfter.time,
            hasKeyAttestationExtension = hasAttestation,
        )
    }

    private fun ByteArray.toHexString(): String {
        val hexChars = CharArray(size * 2)
        val digits = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }
}
