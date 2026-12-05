package com.example.droidsample.ui.security

import android.os.Build
import android.util.Base64
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.EncryptedPayload
import com.example.droidsample.security.KeyAlgorithm
import com.example.droidsample.security.KeystoreKeyMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tab UI for generating, inspecting, and exercising keys in [AndroidKeystoreEngine]. */
@OptIn(ExperimentalLayoutApi::class)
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
            val result = withContext(Dispatchers.IO) { keystoreEngine.getKeyMetadata(alias) }
            result.onSuccess { metadata ->
                inspectedMetadata = metadata
                statusMessage = "Inspected '$alias'"
            }.onFailure { error ->
                inspectedMetadata = null
                statusMessage = "Failed to inspect '$alias': ${error.message}"
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hardware & Store Summary Banner
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AndroidKeyStore Hardware Status",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = buildString {
                            append("API ${Build.VERSION.SDK_INT} • ")
                            append(
                                if (strongBoxSupported) {
                                    "StrongBox KeyMint supported"
                                } else {
                                    "StrongBox unavailable (using TEE/Software)"
                                },
                            )
                            append(" • ${aliases.size} key(s)")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        // Key Generation Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Generate Key",
                    style = MaterialTheme.typography.titleMedium,
                )

                OutlinedTextField(
                    value = aliasInput,
                    onValueChange = { aliasInput = it },
                    label = { Text("Key Alias") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Algorithm",
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KeyAlgorithm.entries.forEach { alg ->
                        FilterChip(
                            selected = selectedAlgorithm == alg,
                            onClick = { selectedAlgorithm = alg },
                            label = { Text(alg.displayName) },
                        )
                    }
                }

                // StrongBox toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("StrongBox Backed (API 28+)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (strongBoxSupported) {
                                "Store key inside dedicated HSM"
                            } else {
                                "Not advertised on this device"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = useStrongBox,
                        onCheckedChange = { useStrongBox = it },
                        enabled = strongBoxSupported,
                    )
                }

                if (useStrongBox && strongBoxSupported) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Fallback to TEE if StrongBox fails",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = fallbackToTee,
                            onCheckedChange = { fallbackToTee = it },
                        )
                    }
                }

                // Attestation challenge toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Key Attestation Challenge", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Embeds challenge in X.509 attestation extension",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = includeAttestation,
                        onCheckedChange = { includeAttestation = it },
                    )
                }

                if (includeAttestation) {
                    OutlinedTextField(
                        value = attestationChallenge,
                        onValueChange = { attestationChallenge = it },
                        label = { Text("Attestation Challenge (UTF-8)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // User Auth toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Require User Authentication", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Binds key usage to biometric/credential unlock",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = requireUserAuth,
                        onCheckedChange = { requireUserAuth = it },
                    )
                }

                if (requireUserAuth) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Allow Device Credential (PIN/Pattern)",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = allowDeviceCredential,
                            onCheckedChange = { allowDeviceCredential = it },
                        )
                    }
                    OutlinedTextField(
                        value = authValidityInput,
                        onValueChange = { authValidityInput = it.filter(Char::isDigit) },
                        label = { Text("Auth Validity Seconds (0 = per-use)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Button(
                    onClick = {
                        val trimmedAlias = aliasInput.trim()
                        if (trimmedAlias.isEmpty()) {
                            statusMessage = "Alias cannot be empty"
                            return@Button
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
                            }.onFailure { error ->
                                statusMessage = "Key generation failed: ${error.message}"
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Generate ${selectedAlgorithm.displayName} Key")
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Alias List Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Stored Aliases (${aliases.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { keystoreEngine.listAliases() }
                            }
                        },
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Aliases")
                    }
                }

                if (aliases.isEmpty()) {
                    Text(
                        text = "No keys in AndroidKeyStore yet. Generate one above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    aliases.forEachIndexed { index, alias ->
                        val isSelected = alias == selectedAlias
                        ListItem(
                            headlineContent = { Text(alias) },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                )
                            },
                            trailingContent = {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val deleted = withContext(Dispatchers.IO) {
                                                keystoreEngine.deleteKey(alias)
                                            }
                                            if (deleted && selectedAlias == alias) {
                                                selectedAlias = null
                                                inspectedMetadata = null
                                            }
                                            statusMessage = if (deleted) {
                                                "Deleted '$alias'"
                                            } else {
                                                "Could not delete '$alias'"
                                            }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete $alias")
                                }
                            },
                            colors = ListItemDefaults.colors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { inspectAlias(alias) },
                        )
                        if (index < aliases.lastIndex) {
                            HorizontalDivider()
                        }
                    }
                }
            }
        }

        // KeyInfo Inspector Card
        inspectedMetadata?.let { meta ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null)
                        Text(
                            text = "KeyInfo Inspector: ${meta.alias}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    KeyInfoRow("Algorithm", "${meta.algorithm} (${meta.keySizeBits} bits)")
                    KeyInfoRow("Security Level", meta.securityLevelString)
                    KeyInfoRow("Inside Secure Hardware", meta.isInsideSecureHardware.toString())
                    KeyInfoRow(
                        "User Auth Required",
                        if (meta.requiresUserAuth) {
                            "Yes (validity: ${meta.authValiditySeconds}s)"
                        } else {
                            "No"
                        },
                    )
                    Text("Purposes", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        meta.purposes.forEach { purpose ->
                            AssistChip(onClick = {}, label = { Text(purpose) })
                        }
                    }
                }
            }

            // Crypto Operations Sandbox for the selected key
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Crypto Operations Sandbox",
                        style = MaterialTheme.typography.titleMedium,
                    )

                    OutlinedTextField(
                        value = sandboxInput,
                        onValueChange = { sandboxInput = it },
                        label = { Text("Plaintext / Message") },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val isAes = meta.algorithm.equals("AES", ignoreCase = true)
                    val isEc = meta.algorithm.equals("EC", ignoreCase = true)

                    if (isAes) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    sandboxError = null
                                    decryptedText = null
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            keystoreEngine.encryptAesGcm(
                                                meta.alias,
                                                sandboxInput.toByteArray(Charsets.UTF_8),
                                            )
                                        }
                                        res.onSuccess { encryptedPayload = it }
                                            .onFailure {
                                                sandboxError = "Encrypt failed: ${it.message}"
                                            }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Encrypt")
                            }

                            OutlinedButton(
                                onClick = {
                                    val payload = encryptedPayload ?: return@OutlinedButton
                                    sandboxError = null
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            keystoreEngine.decryptAesGcm(meta.alias, payload)
                                        }
                                        res.onSuccess { bytes ->
                                            decryptedText = bytes.toString(Charsets.UTF_8)
                                        }.onFailure {
                                            sandboxError = "Decrypt failed: ${it.message}"
                                        }
                                    }
                                },
                                enabled = encryptedPayload != null,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Decrypt")
                            }
                        }

                        encryptedPayload?.let { payload ->
                            Text(
                                text = "Algorithm: ${payload.algorithm}\nIV (Base64): ${payload.ivBase64}\nCiphertext (Base64): ${payload.ciphertextBase64}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        decryptedText?.let { plain ->
                            Text(
                                text = "Decrypted: $plain",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else if (isEc) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    sandboxError = null
                                    signatureVerification = null
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            keystoreEngine.signEcdsa(
                                                meta.alias,
                                                sandboxInput.toByteArray(Charsets.UTF_8),
                                            )
                                        }
                                        res.onSuccess { signatureBytes = it }
                                            .onFailure {
                                                sandboxError = "Sign failed: ${it.message}"
                                            }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Sign (ECDSA)")
                            }

                            OutlinedButton(
                                onClick = {
                                    val sig = signatureBytes ?: return@OutlinedButton
                                    sandboxError = null
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            keystoreEngine.verifyEcdsa(
                                                meta.alias,
                                                sandboxInput.toByteArray(Charsets.UTF_8),
                                                sig,
                                            )
                                        }
                                        res.onSuccess { signatureVerification = it }
                                            .onFailure {
                                                sandboxError = "Verify failed: ${it.message}"
                                            }
                                    }
                                },
                                enabled = signatureBytes != null,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Verify")
                            }
                        }

                        signatureBytes?.let { sig ->
                            Text(
                                text = "Signature (Base64): ${Base64.encodeToString(sig, Base64.NO_WRAP)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        signatureVerification?.let { valid ->
                            Text(
                                text = if (valid) "Verification: VALID" else "Verification: INVALID",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (valid) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                    } else {
                        Text(
                            text = "Direct sandbox supports AES-256-GCM (encrypt/decrypt) and ECDSA P-256 (sign/verify). Use the Digest & Attestation Lab tab to inspect RSA X.509 certificates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    sandboxError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** Two-column row displaying a key metadata label and monospace value. */
@Composable
private fun KeyInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
        )
    }
}
