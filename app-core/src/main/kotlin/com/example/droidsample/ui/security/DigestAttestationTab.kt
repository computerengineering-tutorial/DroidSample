package com.example.droidsample.ui.security

import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.AttestationCertificateInfo
import com.example.droidsample.security.SecureDigestAndCipherLab
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Tab UI for message digests, HMAC, PBKDF2 key derivation, and X.509 key attestation inspection. */
@Composable
internal fun DigestAttestationTab(
    keystoreEngine: AndroidKeystoreEngine,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val aliases by keystoreEngine.aliases.collectAsStateWithLifecycle()

    var digestInput by rememberSaveable { mutableStateOf("DroidSample security lab") }
    var digestAlgorithm by rememberSaveable { mutableStateOf("SHA-256") }
    var digestHex by rememberSaveable { mutableStateOf<String?>(null) }
    var digestBase64 by rememberSaveable { mutableStateOf<String?>(null) }

    var hmacKey by rememberSaveable { mutableStateOf("super-secret-hmac-key") }
    var hmacMessage by rememberSaveable { mutableStateOf("payload-to-authenticate") }
    var hmacHex by rememberSaveable { mutableStateOf<String?>(null) }
    var hmacBase64 by rememberSaveable { mutableStateOf<String?>(null) }

    var pbkdfPassword by rememberSaveable { mutableStateOf("correct-horse-battery-staple") }
    var pbkdfSalt by rememberSaveable { mutableStateOf("droidsample-salt-16b") }
    var pbkdfIterations by rememberSaveable { mutableFloatStateOf(100_000f) }
    var pbkdfKeyBits by rememberSaveable { mutableIntStateOf(256) }
    var pbkdfOutputHex by rememberSaveable { mutableStateOf<String?>(null) }
    var pbkdfElapsedMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var isDeriving by remember { mutableStateOf(false) }

    var selectedChainAlias by rememberSaveable { mutableStateOf("") }
    var certChainInfo by remember { mutableStateOf<List<AttestationCertificateInfo>>(emptyList()) }
    var chainError by rememberSaveable { mutableStateOf<String?>(null) }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(title = "Cryptographic Digest") {
                LabTextField(digestInput, { digestInput = it }, "Input Text (UTF-8)", singleLine = false)
                LabChipSelector(listOf("SHA-256", "SHA-512"), digestAlgorithm, { digestAlgorithm = it }, { it })
                LabActionRow(
                    listOf(
                        LabAction("Compute $digestAlgorithm", onClick = {
                            scope.launch {
                                val (hex, bytes) = withContext(Dispatchers.Default) {
                                    val inputBytes = digestInput.toByteArray(Charsets.UTF_8)
                                    if (digestAlgorithm == "SHA-256") {
                                        SecureDigestAndCipherLab.sha256Hex(inputBytes) to SecureDigestAndCipherLab.sha256(inputBytes)
                                    } else {
                                        SecureDigestAndCipherLab.sha512Hex(inputBytes) to SecureDigestAndCipherLab.sha512(inputBytes)
                                    }
                                }
                                digestHex = hex
                                digestBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                            }
                        }),
                    ),
                )
                digestHex?.let { LabCodeBlock("Hex: $it\nBase64: ${digestBase64.orEmpty()}", title = "$digestAlgorithm Output") }
            }
        }

        item {
            LabSectionCard(title = "HMAC-SHA256") {
                LabTextField(hmacKey, { hmacKey = it }, "Secret Key (UTF-8)")
                LabTextField(hmacMessage, { hmacMessage = it }, "Message (UTF-8)", singleLine = false)
                LabActionRow(
                    listOf(
                        LabAction("Compute HMAC-SHA256", enabled = hmacKey.isNotEmpty(), onClick = {
                            scope.launch {
                                val (hex, b64) = withContext(Dispatchers.Default) {
                                    val keyBytes = hmacKey.toByteArray(Charsets.UTF_8)
                                    val dataBytes = hmacMessage.toByteArray(Charsets.UTF_8)
                                    val rawHex = SecureDigestAndCipherLab.hmacSha256(keyBytes, dataBytes).getOrDefault(ByteArray(0)).toHexString()
                                    val base64 = SecureDigestAndCipherLab.hmacSha256Base64(keyBytes, dataBytes).getOrDefault("")
                                    rawHex to base64
                                }
                                hmacHex = hex
                                hmacBase64 = b64
                            }
                        }),
                    ),
                )
                hmacHex?.let { LabCodeBlock("Hex: $it\nBase64: ${hmacBase64.orEmpty()}", title = "HMAC-SHA256 Output") }
            }
        }

        item {
            LabSectionCard(title = "PBKDF2WithHmacSHA256") {
                LabTextField(pbkdfPassword, { pbkdfPassword = it }, "Password")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabTextField(pbkdfSalt, { pbkdfSalt = it }, "Salt", modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { pbkdfSalt = Base64.encodeToString(SecureDigestAndCipherLab.generateSalt(16), Base64.NO_WRAP) }) {
                        Text("Random")
                    }
                }
                LabLabeledSlider(
                    label = "Iterations",
                    value = pbkdfIterations,
                    onValueChange = { pbkdfIterations = it },
                    valueText = "${pbkdfIterations.roundToInt()}",
                    valueRange = 10_000f..200_000f,
                    steps = 18,
                )
                LabChipSelector(listOf(128, 256), pbkdfKeyBits, { pbkdfKeyBits = it }, { "$it-bit key" })
                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (isDeriving) "Deriving..." else "Derive Key (PBKDF2)",
                            enabled = !isDeriving && pbkdfPassword.isNotEmpty() && pbkdfSalt.isNotEmpty(),
                            onClick = {
                                isDeriving = true
                                val iterations = pbkdfIterations.roundToInt()
                                val keyBits = pbkdfKeyBits
                                val passwordChars = pbkdfPassword.toCharArray()
                                val saltBytes = pbkdfSalt.toByteArray(Charsets.UTF_8)
                                scope.launch {
                                    val (hex, elapsed) = withContext(Dispatchers.Default) {
                                        val start = System.currentTimeMillis()
                                        val derived = SecureDigestAndCipherLab.deriveKeyPbkdf2(
                                            password = passwordChars,
                                            salt = saltBytes,
                                            iterations = iterations,
                                            keyLengthBits = keyBits,
                                        ).getOrDefault(ByteArray(0))
                                        derived.toHexString() to (System.currentTimeMillis() - start)
                                    }
                                    pbkdfOutputHex = hex
                                    pbkdfElapsedMs = elapsed
                                    isDeriving = false
                                }
                            },
                        ),
                    ),
                )
                pbkdfOutputHex?.let { LabCodeBlock(it, title = "Derived (${pbkdfElapsedMs ?: 0} ms)") }
            }
        }

        item {
            LabSectionCard(title = "X.509 Certificate Chain & Attestation Inspector") {
                if (aliases.isNotEmpty()) {
                    LabChipSelector(aliases, selectedChainAlias, { selectedChainAlias = it }, { it })
                }
                LabTextField(selectedChainAlias, { selectedChainAlias = it }, "Keystore Alias (ECDSA or RSA)")
                LabActionRow(
                    listOf(
                        LabAction("Inspect Certificate Chain", onClick = {
                            val alias = selectedChainAlias.trim()
                            if (alias.isEmpty()) {
                                chainError = "Enter or select an alias first."
                                certChainInfo = emptyList()
                                return@LabAction
                            }
                            chainError = null
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    keystoreEngine.getCertificateChain(alias).mapCatching { certs ->
                                        val inspected = SecureDigestAndCipherLab.inspectCertificateChain(certs).getOrThrow()
                                        if (inspected.isNotEmpty() && certs.isNotEmpty()) {
                                            SecureDigestAndCipherLab.parseX509CertificateChain(certs.first().encoded).getOrThrow()
                                        }
                                        inspected
                                    }
                                }.onSuccess { list ->
                                    certChainInfo = list
                                    if (list.isEmpty()) chainError = "No X.509 certificates returned for '$alias'."
                                }.onFailure { err ->
                                    certChainInfo = emptyList()
                                    chainError = err.message ?: "Failed to load certificate chain"
                                }
                            }
                        }),
                    ),
                )
                chainError?.let { LabBanner(it, tone = LabTone.ERROR) }
                certChainInfo.forEachIndexed { index, info -> AttestationCertCard(index = index, info = info) }
            }
        }
    }
}

/** Card displaying metadata for an X.509 certificate in a key attestation chain. */
@Composable
private fun AttestationCertCard(index: Int, info: AttestationCertificateInfo) {
    LabSectionCard(
        title = if (index == 0) "Cert #0 (Leaf Key)" else "Cert #$index (Chain)",
        badge = {
            LabStatusBadge(
                text = if (info.hasKeyAttestationExtension) "Attestation OID" else "No Attestation OID",
                tone = if (info.hasKeyAttestationExtension) LabTone.SUCCESS else LabTone.NEUTRAL,
            )
        },
    ) {
        LabKeyValueList(
            "Subject" to info.subjectDn,
            "Issuer" to info.issuerDn,
            "Serial" to info.serialNumberHex,
            "Algorithm" to info.sigAlgName,
            "Valid From" to LabFormatters.formatTimestamp(info.notBeforeMillis, withDate = true),
            "Valid To" to LabFormatters.formatTimestamp(info.notAfterMillis, withDate = true),
            monospace = true,
            copyable = true,
        )
    }
}

/** Formats this byte array as a lowercase hexadecimal string. */
private fun ByteArray.toHexString(): String = joinToString(separator = "") { "%02x".format(it) }
