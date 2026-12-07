package com.example.droidsample.ui.security

import android.os.Build
import android.util.Base64
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.EncryptedPayload
import com.example.droidsample.security.KeyAlgorithm
import com.example.droidsample.security.KeystoreKeyMetadata
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tab UI for generating, inspecting, and exercising keys in [AndroidKeystoreEngine]. */
@Composable
internal fun KeystoreTab(
    keystoreEngine: AndroidKeystoreEngine,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val aliases by keystoreEngine.aliases.collectAsStateWithLifecycle()
    val strongBoxSupported = remember(keystoreEngine) { keystoreEngine.isStrongBoxSupported() }

    var aliasInput by rememberSaveable { mutableStateOf("droidsample_key_1") }
    var selectedAlgorithm by rememberSaveable { mutableStateOf(KeyAlgorithm.AES_256_GCM) }
    var useStrongBox by rememberSaveable { mutableStateOf(false) }
    var fallbackToTee by rememberSaveable { mutableStateOf(true) }
    var requireUserAuth by rememberSaveable { mutableStateOf(false) }
    var allowDeviceCredential by rememberSaveable { mutableStateOf(false) }
    var authValidityInput by rememberSaveable { mutableStateOf("0") }
    var includeAttestation by rememberSaveable { mutableStateOf(false) }
    var attestationChallenge by rememberSaveable { mutableStateOf("droidsample-attestation") }

    var selectedAlias by rememberSaveable { mutableStateOf<String?>(null) }
    var inspectedMetadata by remember { mutableStateOf<KeystoreKeyMetadata?>(null) }
    var statusMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    var sandboxInput by rememberSaveable { mutableStateOf("Hello AndroidKeyStore!") }
    var encryptedPayload by remember { mutableStateOf<EncryptedPayload?>(null) }
    var decryptedText by rememberSaveable { mutableStateOf<String?>(null) }
    var signatureBytes by remember { mutableStateOf<ByteArray?>(null) }
    var signatureVerification by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var sandboxError by rememberSaveable { mutableStateOf<String?>(null) }

    fun inspectAlias(alias: String) {
        selectedAlias = alias
        encryptedPayload = null
        decryptedText = null
        signatureBytes = null
        signatureVerification = null
        sandboxError = null
        scope.launch {
            withContext(Dispatchers.IO) { keystoreEngine.getKeyMetadata(alias) }
                .onSuccess { inspectedMetadata = it; statusMessage = "Inspected '$alias'" }
                .onFailure { inspectedMetadata = null; statusMessage = "Failed to inspect '$alias': ${it.message}" }
        }
    }

    fun generateKey() {
        val trimmedAlias = aliasInput.trim()
        if (trimmedAlias.isEmpty()) {
            statusMessage = "Alias cannot be empty"
            return
        }
        isBusy = true
        val challengeBytes = if (includeAttestation && attestationChallenge.isNotBlank()) {
            attestationChallenge.toByteArray(Charsets.UTF_8)
        } else {
            null
        }
        val validity = authValidityInput.toIntOrNull() ?: 0
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                when (selectedAlgorithm) {
                    KeyAlgorithm.AES_256_GCM -> keystoreEngine.generateAes256GcmKey(
                        alias = trimmedAlias,
                        useStrongBox = useStrongBox,
                        fallbackToTeeOnStrongBoxFailure = fallbackToTee,
                        requireUserAuth = requireUserAuth,
                        authValiditySeconds = validity,
                        allowDeviceCredential = allowDeviceCredential,
                        attestationChallenge = challengeBytes,
                    )
                    KeyAlgorithm.ECDSA_P256 -> keystoreEngine.generateEcdsaP256KeyPair(
                        alias = trimmedAlias,
                        useStrongBox = useStrongBox,
                        fallbackToTeeOnStrongBoxFailure = fallbackToTee,
                        requireUserAuth = requireUserAuth,
                        authValiditySeconds = validity,
                        allowDeviceCredential = allowDeviceCredential,
                        attestationChallenge = challengeBytes,
                    )
                    KeyAlgorithm.RSA_2048 -> keystoreEngine.generateRsa2048KeyPair(
                        alias = trimmedAlias,
                        useStrongBox = useStrongBox,
                        fallbackToTeeOnStrongBoxFailure = fallbackToTee,
                        requireUserAuth = requireUserAuth,
                        authValiditySeconds = validity,
                        allowDeviceCredential = allowDeviceCredential,
                        attestationChallenge = challengeBytes,
                    )
                }
            }
            isBusy = false
            result.onSuccess { meta ->
                selectedAlias = meta.alias
                inspectedMetadata = meta
                statusMessage = "Generated ${selectedAlgorithm.displayName} key '${meta.alias}' (${meta.securityLevelString})"
            }.onFailure { statusMessage = "Key generation failed: ${it.message}" }
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "AndroidKeyStore Hardware Status",
                icon = Icons.Default.Security,
                columns = 3,
                metrics = listOf(
                    LabMetric("SDK Level", "API ${Build.VERSION.SDK_INT}", tone = LabTone.INFO),
                    LabMetric(
                        label = "Hardware",
                        value = if (strongBoxSupported) "StrongBox" else "TEE / SW",
                        tone = if (strongBoxSupported) LabTone.SUCCESS else LabTone.NEUTRAL,
                    ),
                    LabMetric("Stored Keys", "${aliases.size}", tone = LabTone.PRIMARY),
                ),
            )
        }

        item {
            LabSectionCard(title = "Generate Key", icon = Icons.Default.Key) {
                LabTextField(value = aliasInput, onValueChange = { aliasInput = it }, label = "Key Alias")
                LabChipSelector(
                    options = KeyAlgorithm.entries,
                    selected = selectedAlgorithm,
                    onSelect = { selectedAlgorithm = it },
                    labelProvider = { it.displayName },
                )
                LabSwitchRow(
                    title = "StrongBox Backed (API 28+)",
                    subtitle = if (strongBoxSupported) "Store key inside dedicated HSM" else "Not advertised on this device",
                    checked = useStrongBox,
                    onCheckedChange = { useStrongBox = it },
                    enabled = strongBoxSupported,
                )
                if (useStrongBox && strongBoxSupported) {
                    LabSwitchRow("Fallback to TEE if StrongBox fails", fallbackToTee, { fallbackToTee = it })
                }
                LabSwitchRow(
                    title = "Key Attestation Challenge",
                    subtitle = "Embeds challenge in X.509 attestation extension",
                    checked = includeAttestation,
                    onCheckedChange = { includeAttestation = it },
                )
                if (includeAttestation) {
                    LabTextField(attestationChallenge, { attestationChallenge = it }, "Attestation Challenge (UTF-8)")
                }
                LabSwitchRow(
                    title = "Require User Authentication",
                    subtitle = "Binds key usage to biometric/credential unlock",
                    checked = requireUserAuth,
                    onCheckedChange = { requireUserAuth = it },
                )
                if (requireUserAuth) {
                    LabSwitchRow("Allow Device Credential (PIN/Pattern)", allowDeviceCredential, { allowDeviceCredential = it })
                    LabTextField(
                        value = authValidityInput,
                        onValueChange = { authValidityInput = it.filter(Char::isDigit) },
                        label = "Auth Validity Seconds (0 = per-use)",
                        keyboardType = KeyboardType.Number,
                    )
                }
                LabActionRow(
                    listOf(LabAction("Generate ${selectedAlgorithm.displayName} Key", ::generateKey, Icons.Default.Key, enabled = !isBusy)),
                )
                statusMessage?.let { msg ->
                    val isErr = msg.contains("failed", ignoreCase = true) || msg.contains("empty", ignoreCase = true)
                    LabBanner(message = msg, tone = if (isErr) LabTone.ERROR else LabTone.INFO)
                }
            }
        }

        item {
            LabSectionCard(
                title = "Stored Aliases",
                badge = { LabStatusBadge("${aliases.size}", LabTone.PRIMARY) },
                headerAction = {
                    IconButton(onClick = { scope.launch { withContext(Dispatchers.IO) { keystoreEngine.listAliases() } } }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Aliases")
                    }
                },
            ) {
                if (aliases.isEmpty()) {
                    LabEmptyState(Icons.Default.Key, "No Stored Keys", "Generate an AES, ECDSA, or RSA key above.")
                } else {
                    aliases.forEach { alias ->
                        val isSelected = alias == selectedAlias
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { inspectAlias(alias) },
                            shape = RoundedCornerShape(DroidSpacing.tileCorner),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(alias, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val deleted = withContext(Dispatchers.IO) { keystoreEngine.deleteKey(alias) }
                                            if (deleted && selectedAlias == alias) {
                                                selectedAlias = null
                                                inspectedMetadata = null
                                            }
                                            statusMessage = if (deleted) "Deleted '$alias'" else "Could not delete '$alias'"
                                        }
                                    },
                                ) { Icon(Icons.Default.Delete, contentDescription = "Delete $alias") }
                            }
                        }
                    }
                }
            }
        }

        inspectedMetadata?.let { meta ->
            item {
                LabSectionCard(title = "KeyInfo Inspector: ${meta.alias}", icon = Icons.Default.VerifiedUser) {
                    LabKeyValueList(
                        "Algorithm" to "${meta.algorithm} (${meta.keySizeBits} bits)",
                        "Security Level" to meta.securityLevelString,
                        "Inside Secure Hardware" to meta.isInsideSecureHardware.toString(),
                        "User Auth Required" to if (meta.requiresUserAuth) "Yes (validity: ${meta.authValiditySeconds}s)" else "No",
                        "Purposes" to meta.purposes.joinToString(", "),
                        monospace = true,
                    )
                }
            }

            item {
                val isAes = meta.algorithm.equals("AES", ignoreCase = true)
                val isEc = meta.algorithm.equals("EC", ignoreCase = true)
                LabSectionCard(title = "Crypto Operations Sandbox", icon = Icons.Default.Lock) {
                    LabTextField(sandboxInput, { sandboxInput = it }, "Plaintext / Message", singleLine = false)
                    if (isAes) {
                        LabActionRow(
                            listOf(
                                LabAction("Encrypt", icon = Icons.Default.Lock, onClick = {
                                    sandboxError = null; decryptedText = null
                                    scope.launch {
                                        withContext(Dispatchers.IO) { keystoreEngine.encryptAesGcm(meta.alias, sandboxInput.toByteArray(Charsets.UTF_8)) }
                                            .onSuccess { encryptedPayload = it }
                                            .onFailure { sandboxError = "Encrypt failed: ${it.message}" }
                                    }
                                }),
                                LabAction("Decrypt", icon = Icons.Default.LockOpen, style = LabActionStyle.OUTLINED, enabled = encryptedPayload != null, onClick = {
                                    val payload = encryptedPayload ?: return@LabAction
                                    sandboxError = null
                                    scope.launch {
                                        withContext(Dispatchers.IO) { keystoreEngine.decryptAesGcm(meta.alias, payload) }
                                            .onSuccess { decryptedText = it.toString(Charsets.UTF_8) }
                                            .onFailure { sandboxError = "Decrypt failed: ${it.message}" }
                                    }
                                }),
                            ),
                        )
                        encryptedPayload?.let { payload ->
                            LabCodeBlock("Algorithm: ${payload.algorithm}\nIV (Base64): ${payload.ivBase64}\nCiphertext (Base64): ${payload.ciphertextBase64}", title = "Encrypted Payload")
                        }
                        decryptedText?.let { LabBanner("Decrypted: $it", tone = LabTone.SUCCESS) }
                    } else if (isEc) {
                        LabActionRow(
                            listOf(
                                LabAction("Sign (ECDSA)", onClick = {
                                    sandboxError = null; signatureVerification = null
                                    scope.launch {
                                        withContext(Dispatchers.IO) { keystoreEngine.signEcdsa(meta.alias, sandboxInput.toByteArray(Charsets.UTF_8)) }
                                            .onSuccess { signatureBytes = it }
                                            .onFailure { sandboxError = "Sign failed: ${it.message}" }
                                    }
                                }),
                                LabAction("Verify", style = LabActionStyle.OUTLINED, enabled = signatureBytes != null, onClick = {
                                    val sig = signatureBytes ?: return@LabAction
                                    sandboxError = null
                                    scope.launch {
                                        withContext(Dispatchers.IO) { keystoreEngine.verifyEcdsa(meta.alias, sandboxInput.toByteArray(Charsets.UTF_8), sig) }
                                            .onSuccess { signatureVerification = it }
                                            .onFailure { sandboxError = "Verify failed: ${it.message}" }
                                    }
                                }),
                            ),
                        )
                        signatureBytes?.let { LabCodeBlock(Base64.encodeToString(it, Base64.NO_WRAP), title = "Signature (Base64)") }
                        signatureVerification?.let { valid ->
                            LabBanner(if (valid) "Verification: VALID" else "Verification: INVALID", tone = if (valid) LabTone.SUCCESS else LabTone.ERROR)
                        }
                    } else {
                        LabBanner(
                            message = "Direct sandbox supports AES-256-GCM (encrypt/decrypt) and ECDSA P-256 (sign/verify). Use the Digest & Attestation tab to inspect RSA X.509 certificates.",
                            tone = LabTone.INFO,
                        )
                    }
                    sandboxError?.let { LabBanner(it, tone = LabTone.ERROR) }
                }
            }
        }
    }
}
