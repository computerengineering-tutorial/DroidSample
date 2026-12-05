package com.example.droidsample.ui.security

import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.AttestationCertificateInfo
import com.example.droidsample.security.SecureDigestAndCipherLab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val KEY_ATTESTATION_OID = "1.3.6.1.4.1.11129.2.1.17"

/** Tab UI for message digests, HMAC, PBKDF2 key derivation, and X.509 key attestation inspection. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DigestAttestationTab(
    keystoreEngine: AndroidKeystoreEngine,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val aliases by keystoreEngine.aliases.collectAsStateWithLifecycle()

    // Digest state
    var digestInput by rememberSaveable { mutableStateOf("DroidSample security lab") }
    var digestAlgorithm by rememberSaveable { mutableStateOf("SHA-256") }
    var digestHex by rememberSaveable { mutableStateOf<String?>(null) }
    var digestBase64 by rememberSaveable { mutableStateOf<String?>(null) }

    // HMAC state
    var hmacKey by rememberSaveable { mutableStateOf("super-secret-hmac-key") }
    var hmacMessage by rememberSaveable { mutableStateOf("payload-to-authenticate") }
    var hmacHex by rememberSaveable { mutableStateOf<String?>(null) }
    var hmacBase64 by rememberSaveable { mutableStateOf<String?>(null) }

    // PBKDF2 state
    var pbkdfPassword by rememberSaveable { mutableStateOf("correct-horse-battery-staple") }
    var pbkdfSalt by rememberSaveable { mutableStateOf("droidsample-salt-16b") }
    var pbkdfIterations by rememberSaveable { mutableFloatStateOf(100_000f) }
    var pbkdfKeyBits by rememberSaveable { mutableIntStateOf(256) }
    var pbkdfOutputHex by rememberSaveable { mutableStateOf<String?>(null) }
    var pbkdfElapsedMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var isDeriving by remember { mutableStateOf(false) }

    // X.509 Attestation Chain state
    var selectedChainAlias by rememberSaveable { mutableStateOf("") }
    var certChainInfo by remember { mutableStateOf<List<AttestationCertificateInfo>>(emptyList()) }
    var chainError by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. SHA-256 / SHA-512 Digest Lab
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Cryptographic Digest", style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = digestInput,
                    onValueChange = { digestInput = it },
                    label = { Text("Input Text (UTF-8)") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SHA-256", "SHA-512").forEach { alg ->
                        FilterChip(
                            selected = digestAlgorithm == alg,
                            onClick = { digestAlgorithm = alg },
                            label = { Text(alg) },
                        )
                    }
                }

                Button(
                    onClick = {
                        scope.launch {
                            val (hex, bytes) = withContext(Dispatchers.Default) {
                                val inputBytes = digestInput.toByteArray(Charsets.UTF_8)
                                if (digestAlgorithm == "SHA-256") {
                                    SecureDigestAndCipherLab.sha256Hex(inputBytes) to
                                        SecureDigestAndCipherLab.sha256(inputBytes)
                                } else {
                                    SecureDigestAndCipherLab.sha512Hex(inputBytes) to
                                        SecureDigestAndCipherLab.sha512(inputBytes)
                                }
                            }
                            digestHex = hex
                            digestBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Compute $digestAlgorithm")
                }

                digestHex?.let { hex ->
                    Text(
                        text = "Hex: $hex\nBase64: ${digestBase64.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        // 2. HMAC-SHA256 Lab
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("HMAC-SHA256", style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = hmacKey,
                    onValueChange = { hmacKey = it },
                    label = { Text("Secret Key (UTF-8)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = hmacMessage,
                    onValueChange = { hmacMessage = it },
                    label = { Text("Message (UTF-8)") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        scope.launch {
                            val (hex, b64) = withContext(Dispatchers.Default) {
                                val keyBytes = hmacKey.toByteArray(Charsets.UTF_8)
                                val dataBytes = hmacMessage.toByteArray(Charsets.UTF_8)
                                val rawHex = SecureDigestAndCipherLab.hmacSha256(keyBytes, dataBytes)
                                    .getOrDefault(ByteArray(0))
                                    .toHexString()
                                val base64 = SecureDigestAndCipherLab.hmacSha256Base64(keyBytes, dataBytes)
                                    .getOrDefault("")
                                rawHex to base64
                            }
                            hmacHex = hex
                            hmacBase64 = b64
                        }
                    },
                    enabled = hmacKey.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Compute HMAC-SHA256")
                }

                hmacHex?.let { hex ->
                    Text(
                        text = "Hex: $hex\nBase64: ${hmacBase64.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        // 3. PBKDF2 Key Derivation Lab
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("PBKDF2WithHmacSHA256", style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = pbkdfPassword,
                    onValueChange = { pbkdfPassword = it },
                    label = { Text("Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = pbkdfSalt,
                        onValueChange = { pbkdfSalt = it },
                        label = { Text("Salt") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val randomBytes = SecureDigestAndCipherLab.generateSalt(16)
                            pbkdfSalt = Base64.encodeToString(randomBytes, Base64.NO_WRAP)
                        },
                    ) {
                        Text("Random")
                    }
                }

                Text(
                    text = "Iterations: ${pbkdfIterations.roundToInt()}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Slider(
                    value = pbkdfIterations,
                    onValueChange = { pbkdfIterations = it },
                    valueRange = 10_000f..200_000f,
                    steps = 18,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(128, 256).forEach { bits ->
                        FilterChip(
                            selected = pbkdfKeyBits == bits,
                            onClick = { pbkdfKeyBits = bits },
                            label = { Text("$bits-bit key") },
                        )
                    }
                }

                Button(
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
                    enabled = !isDeriving && pbkdfPassword.isNotEmpty() && pbkdfSalt.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isDeriving) "Deriving..." else "Derive Key (PBKDF2)")
                }

                pbkdfOutputHex?.let { hex ->
                    Text(
                        text = "Derived (${pbkdfElapsedMs ?: 0} ms):\n$hex",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        // 4. X.509 Certificate Chain & Key Attestation Inspector
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "X.509 Certificate Chain & Attestation Inspector",
                    style = MaterialTheme.typography.titleMedium,
                )

                if (aliases.isNotEmpty()) {
                    Text(
                        text = "Select Asymmetric Key Alias",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        aliases.forEach { alias ->
                            FilterChip(
                                selected = selectedChainAlias == alias,
                                onClick = { selectedChainAlias = alias },
                                label = { Text(alias) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = selectedChainAlias,
                    onValueChange = { selectedChainAlias = it },
                    label = { Text("Keystore Alias (ECDSA or RSA)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        val alias = selectedChainAlias.trim()
                        if (alias.isEmpty()) {
                            chainError = "Enter or select an alias first."
                            certChainInfo = emptyList()
                            return@Button
                        }
                        chainError = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                keystoreEngine.getCertificateChain(alias).mapCatching { certs ->
                                    val inspected = SecureDigestAndCipherLab.inspectCertificateChain(certs).getOrThrow()
                                    if (inspected.isNotEmpty() && certs.isNotEmpty()) {
                                        // Also validate DER re-parsing of leaf certificate
                                        SecureDigestAndCipherLab.parseX509CertificateChain(certs.first().encoded).getOrThrow()
                                    }
                                    inspected
                                }
                            }
                            result.onSuccess { list ->
                                certChainInfo = list
                                if (list.isEmpty()) {
                                    chainError = "No X.509 certificates returned for '$alias'."
                                }
                            }.onFailure { err ->
                                certChainInfo = emptyList()
                                chainError = err.message ?: "Failed to load certificate chain"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Inspect Certificate Chain")
                }

                chainError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                certChainInfo.forEachIndexed { index, info ->
                    if (index > 0) HorizontalDivider()
                    AttestationCertCard(index = index, info = info)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** Card displaying metadata for an X.509 certificate in a key attestation chain. */
@Composable
private fun AttestationCertCard(
    index: Int,
    info: AttestationCertificateInfo,
) {
    val dateFormat = remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (index == 0) "Cert #0 (Leaf Key)" else "Cert #$index (Chain)",
                    style = MaterialTheme.typography.titleSmall,
                )
                AssistChip(
                    onClick = {},
                    label = {
                        Text(
                            if (info.hasKeyAttestationExtension) {
                                "Attestation OID Present"
                            } else {
                                "No Attestation OID"
                            },
                        )
                    },
                )
            }
            Text(
                text = "Subject: ${info.subjectDn}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "Issuer: ${info.issuerDn}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "Serial: ${info.serialNumberHex} • Alg: ${info.sigAlgName}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "Valid: ${dateFormat.format(Date(info.notBeforeMillis))} -> ${dateFormat.format(Date(info.notAfterMillis))}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Converts this [X509Certificate] into an [AttestationCertificateInfo] summary. */
private fun X509Certificate.toAttestationInfo(): AttestationCertificateInfo {
    return AttestationCertificateInfo(
        subjectDn = subjectX500Principal.name,
        issuerDn = issuerX500Principal.name,
        serialNumberHex = serialNumber.toString(16),
        sigAlgName = sigAlgName,
        notBeforeMillis = notBefore.time,
        notAfterMillis = notAfter.time,
        hasKeyAttestationExtension = getExtensionValue(KEY_ATTESTATION_OID) != null,
    )
}

/** Formats this byte array as a lowercase hexadecimal string. */
private fun ByteArray.toHexString(): String =
    joinToString(separator = "") { byte -> "%02x".format(byte) }
