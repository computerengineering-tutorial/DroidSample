package com.example.droidsample.ui.security

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.BiometricAuthOutcome
import com.example.droidsample.security.BiometricCryptoEngine
import com.example.droidsample.security.EncryptedPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tab UI for demonstrating BiometricPrompt CryptoObject authentication with Android Keystore keys. */
@Composable
internal fun BiometricCryptoTab(
    keystoreEngine: AndroidKeystoreEngine,
    biometricEngine: BiometricCryptoEngine,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val fragmentActivity = remember(context) { context.findFragmentActivity() }
    val scope = rememberCoroutineScope()
    val strongBoxSupported = remember(keystoreEngine) { keystoreEngine.isStrongBoxSupported() }

    var allowDeviceCredential by rememberSaveable { mutableStateOf(false) }
    val selectedAuthenticators = if (allowDeviceCredential) {
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    } else {
        BiometricManager.Authenticators.BIOMETRIC_STRONG
    }

    var availability by remember(selectedAuthenticators) {
        mutableStateOf(biometricEngine.checkBiometricAvailability(selectedAuthenticators))
    }

    var aesAlias by rememberSaveable { mutableStateOf("biometric_aes_key") }
    var ecdsaAlias by rememberSaveable { mutableStateOf("biometric_ecdsa_key") }
    var useStrongBox by rememberSaveable { mutableStateOf(false) }
    var authValidityInput by rememberSaveable { mutableStateOf("0") }
    var keySetupStatus by rememberSaveable { mutableStateOf<String?>(null) }

    var cipherPlaintext by rememberSaveable { mutableStateOf("Biometric-protected secret payload") }
    var encryptedPayload by remember { mutableStateOf<EncryptedPayload?>(null) }
    var decryptedResult by rememberSaveable { mutableStateOf<String?>(null) }

    var signMessage by rememberSaveable { mutableStateOf("Approve transaction #42") }
    var signatureBase64 by rememberSaveable { mutableStateOf<String?>(null) }
    var signatureVerified by rememberSaveable { mutableStateOf<Boolean?>(null) }

    var isAuthenticating by remember { mutableStateOf(false) }
    var useSuspendOneShot by rememberSaveable { mutableStateOf(false) }
    val outcomeLog = remember { mutableStateListOf<String>() }

    fun appendLog(entry: String) {
        outcomeLog.add(0, entry)
        if (outcomeLog.size > 15) {
            outcomeLog.removeAt(outcomeLog.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // FragmentActivity Check Banner
        if (fragmentActivity == null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Column {
                        Text(
                            text = "FragmentActivity Host Required",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = "Current Context is ${context::class.java.simpleName}, not a FragmentActivity. BiometricPrompt authentication is disabled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }

        // Biometric Hardware & Capability Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Text(
                        text = "BiometricManager Capability",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !allowDeviceCredential,
                        onClick = { allowDeviceCredential = false },
                        label = { Text("BIOMETRIC_STRONG") },
                    )
                    FilterChip(
                        selected = allowDeviceCredential,
                        onClick = { allowDeviceCredential = true },
                        label = { Text("STRONG + CREDENTIAL") },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useSuspendOneShot,
                        onClick = { useSuspendOneShot = false },
                        label = { Text("Flow API") },
                    )
                    FilterChip(
                        selected = useSuspendOneShot,
                        onClick = { useSuspendOneShot = true },
                        label = { Text("Suspend One-Shot") },
                    )
                }

                if (allowDeviceCredential && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    Text(
                        text = "Note: Below Android 11 (API 30), DEVICE_CREDENTIAL cannot be combined with CryptoObject.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Text(
                    text = "Status: ${availability.statusLabel} (code=${availability.statusCode}, available=${availability.isAvailable})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = "Host Activity: ${fragmentActivity?.let { it::class.java.simpleName } ?: "Not FragmentActivity"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedButton(
                    onClick = {
                        availability = biometricEngine.checkBiometricAvailability(selectedAuthenticators)
                        appendLog("Checked capability: ${availability.statusLabel}")
                    },
                ) {
                    Text("Re-check Biometric Availability")
                }
            }
        }

        // Auth-Bound Key Setup Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Auth-Bound Key Setup",
                    style = MaterialTheme.typography.titleMedium,
                )

                OutlinedTextField(
                    value = aesAlias,
                    onValueChange = { aesAlias = it },
                    label = { Text("AES-256-GCM Key Alias") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = ecdsaAlias,
                    onValueChange = { ecdsaAlias = it },
                    label = { Text("ECDSA P-256 Key Alias") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = authValidityInput,
                    onValueChange = { authValidityInput = it.filter(Char::isDigit) },
                    label = { Text("Auth Validity Seconds (0 = per-use CryptoObject)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Prefer StrongBox",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = useStrongBox,
                        onCheckedChange = { useStrongBox = it },
                        enabled = strongBoxSupported,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            val validity = authValidityInput.toIntOrNull() ?: 0
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    biometricEngine.ensureAuthBoundAesKey(
                                        alias = aesAlias.trim(),
                                        useStrongBox = useStrongBox,
                                        authValiditySeconds = validity,
                                    )
                                }
                                res.onSuccess { meta ->
                                    keySetupStatus = "AES key '${meta.alias}' ready (${meta.securityLevelString}, auth=${meta.requiresUserAuth})"
                                    appendLog(keySetupStatus!!)
                                }.onFailure { err ->
                                    keySetupStatus = "AES key setup failed: ${err.message}"
                                    appendLog(keySetupStatus!!)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Ensure AES")
                    }

                    Button(
                        onClick = {
                            val validity = authValidityInput.toIntOrNull() ?: 0
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    biometricEngine.ensureAuthBoundEcdsaKey(
                                        alias = ecdsaAlias.trim(),
                                        useStrongBox = useStrongBox,
                                        authValiditySeconds = validity,
                                    )
                                }
                                res.onSuccess { meta ->
                                    keySetupStatus = "ECDSA key '${meta.alias}' ready (${meta.securityLevelString}, auth=${meta.requiresUserAuth})"
                                    appendLog(keySetupStatus!!)
                                }.onFailure { err ->
                                    keySetupStatus = "ECDSA key setup failed: ${err.message}"
                                    appendLog(keySetupStatus!!)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Ensure ECDSA")
                    }
                }

                keySetupStatus?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Cipher CryptoObject Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Cipher CryptoObject (AES-GCM)",
                    style = MaterialTheme.typography.titleMedium,
                )

                OutlinedTextField(
                    value = cipherPlaintext,
                    onValueChange = { cipherPlaintext = it },
                    label = { Text("Plaintext to Encrypt") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            val activity = fragmentActivity ?: return@Button
                            decryptedResult = null
                            scope.launch {
                                val cryptoResult = withContext(Dispatchers.IO) {
                                    biometricEngine.createCipherCryptoObject(aesAlias.trim(), iv = null)
                                }
                                val cipher = cryptoResult.getOrNull()?.cipher
                                if (cipher == null) {
                                    appendLog("Cipher init failed: ${cryptoResult.exceptionOrNull()?.message}")
                                    return@launch
                                }
                                isAuthenticating = true
                                val handleOutcome: (BiometricAuthOutcome) -> Unit = { outcome ->
                                    when (outcome) {
                                        is BiometricAuthOutcome.Success -> {
                                            isAuthenticating = false
                                            val authedCipher = outcome.cryptoObject?.cipher
                                            if (authedCipher != null) {
                                                runCatching {
                                                    val bytes = authedCipher.doFinal(cipherPlaintext.toByteArray(Charsets.UTF_8))
                                                    EncryptedPayload(
                                                        ivBase64 = Base64.encodeToString(authedCipher.iv, Base64.NO_WRAP),
                                                        ciphertextBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                                                    )
                                                }.onSuccess { payload ->
                                                    encryptedPayload = payload
                                                    appendLog("Cipher ENCRYPT success (authType=${outcome.authenticationType})")
                                                }.onFailure { err ->
                                                    appendLog("Cipher doFinal failed: ${err.message}")
                                                }
                                            }
                                        }
                                        is BiometricAuthOutcome.Failed -> {
                                            appendLog("Biometric attempt failed (retryable)")
                                        }
                                        is BiometricAuthOutcome.Error -> {
                                            isAuthenticating = false
                                            appendLog("Biometric error (${outcome.errorCode}): ${outcome.message}")
                                        }
                                        is BiometricAuthOutcome.HardwareUnavailable -> {
                                            isAuthenticating = false
                                            appendLog("Hardware unavailable (${outcome.statusCode}): ${outcome.reason}")
                                        }
                                    }
                                }
                                if (useSuspendOneShot) {
                                    handleOutcome(
                                        biometricEngine.authenticateWithCipher(
                                            activity = activity,
                                            cipher = cipher,
                                            title = "Encrypt with Biometric Key",
                                            subtitle = "Alias: ${aesAlias.trim()}",
                                            allowedAuthenticators = selectedAuthenticators,
                                        )
                                    )
                                } else {
                                    biometricEngine.authenticateWithCipherFlow(
                                        activity = activity,
                                        cipher = cipher,
                                        title = "Encrypt with Biometric Key",
                                        subtitle = "Alias: ${aesAlias.trim()}",
                                        allowedAuthenticators = selectedAuthenticators,
                                    ).collect { handleOutcome(it) }
                                }
                            }
                        },
                        enabled = fragmentActivity != null && !isAuthenticating,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Auth & Encrypt")
                    }

                    OutlinedButton(
                        onClick = {
                            val activity = fragmentActivity ?: return@OutlinedButton
                            val payload = encryptedPayload ?: return@OutlinedButton
                            scope.launch {
                                val iv = Base64.decode(payload.ivBase64, Base64.NO_WRAP)
                                val cryptoResult = withContext(Dispatchers.IO) {
                                    biometricEngine.createCipherCryptoObject(aesAlias.trim(), iv = iv)
                                }
                                val cipher = cryptoResult.getOrNull()?.cipher
                                if (cipher == null) {
                                    appendLog("Decrypt cipher init failed: ${cryptoResult.exceptionOrNull()?.message}")
                                    return@launch
                                }
                                isAuthenticating = true
                                biometricEngine.authenticateWithCipherFlow(
                                    activity = activity,
                                    cipher = cipher,
                                    title = "Decrypt with Biometric Key",
                                    subtitle = "Alias: ${aesAlias.trim()}",
                                    allowedAuthenticators = selectedAuthenticators,
                                ).collect { outcome ->
                                    when (outcome) {
                                        is BiometricAuthOutcome.Success -> {
                                            isAuthenticating = false
                                            val authedCipher = outcome.cryptoObject?.cipher
                                            if (authedCipher != null) {
                                                runCatching {
                                                    val ciphertext = Base64.decode(payload.ciphertextBase64, Base64.NO_WRAP)
                                                    authedCipher.doFinal(ciphertext).toString(Charsets.UTF_8)
                                                }.onSuccess { plain ->
                                                    decryptedResult = plain
                                                    appendLog("Cipher DECRYPT success (authType=${outcome.authenticationType})")
                                                }.onFailure { err ->
                                                    appendLog("Decrypt doFinal failed: ${err.message}")
                                                }
                                            }
                                        }
                                        is BiometricAuthOutcome.Failed -> {
                                            appendLog("Biometric attempt failed (retryable)")
                                        }
                                        is BiometricAuthOutcome.Error -> {
                                            isAuthenticating = false
                                            appendLog("Biometric error (${outcome.errorCode}): ${outcome.message}")
                                        }
                                        is BiometricAuthOutcome.HardwareUnavailable -> {
                                            isAuthenticating = false
                                            appendLog("Hardware unavailable (${outcome.statusCode}): ${outcome.reason}")
                                        }
                                    }
                                }
                            }
                        },
                        enabled = fragmentActivity != null && encryptedPayload != null && !isAuthenticating,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Auth & Decrypt")
                    }
                }

                encryptedPayload?.let { payload ->
                    Text(
                        text = "IV: ${payload.ivBase64}\nCiphertext: ${payload.ciphertextBase64}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                decryptedResult?.let { plain ->
                    Text(
                        text = "Decrypted: $plain",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Signature CryptoObject Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Signature CryptoObject (ECDSA P-256)",
                    style = MaterialTheme.typography.titleMedium,
                )

                OutlinedTextField(
                    value = signMessage,
                    onValueChange = { signMessage = it },
                    label = { Text("Payload to Sign") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        val activity = fragmentActivity ?: return@Button
                        signatureVerified = null
                        scope.launch {
                            val cryptoResult = withContext(Dispatchers.IO) {
                                biometricEngine.createSignatureCryptoObject(ecdsaAlias.trim())
                            }
                            val signature = cryptoResult.getOrNull()?.signature
                            if (signature == null) {
                                appendLog("Signature init failed: ${cryptoResult.exceptionOrNull()?.message}")
                                return@launch
                            }
                            isAuthenticating = true
                            val handleSigOutcome: (BiometricAuthOutcome) -> Unit = { outcome ->
                                when (outcome) {
                                    is BiometricAuthOutcome.Success -> {
                                        isAuthenticating = false
                                        val authedSig = outcome.cryptoObject?.signature
                                        if (authedSig != null) {
                                            runCatching {
                                                val data = signMessage.toByteArray(Charsets.UTF_8)
                                                authedSig.update(data)
                                                val signed = authedSig.sign()
                                                val verified = keystoreEngine.verifyEcdsa(
                                                    ecdsaAlias.trim(),
                                                    data,
                                                    signed,
                                                ).getOrDefault(false)
                                                signed to verified
                                            }.onSuccess { (signed, verified) ->
                                                signatureBase64 = Base64.encodeToString(signed, Base64.NO_WRAP)
                                                signatureVerified = verified
                                                appendLog("Signature SIGN success (verified=$verified, authType=${outcome.authenticationType})")
                                            }.onFailure { err ->
                                                appendLog("Signature sign() failed: ${err.message}")
                                            }
                                        }
                                    }
                                    is BiometricAuthOutcome.Failed -> {
                                        appendLog("Biometric attempt failed (retryable)")
                                    }
                                    is BiometricAuthOutcome.Error -> {
                                        isAuthenticating = false
                                        appendLog("Biometric error (${outcome.errorCode}): ${outcome.message}")
                                    }
                                    is BiometricAuthOutcome.HardwareUnavailable -> {
                                        isAuthenticating = false
                                        appendLog("Hardware unavailable (${outcome.statusCode}): ${outcome.reason}")
                                    }
                                }
                            }
                            if (useSuspendOneShot) {
                                handleSigOutcome(
                                    biometricEngine.authenticateWithSignature(
                                        activity = activity,
                                        signature = signature,
                                        title = "Sign with Biometric ECDSA Key",
                                        subtitle = "Alias: ${ecdsaAlias.trim()}",
                                        allowedAuthenticators = selectedAuthenticators,
                                    )
                                )
                            } else {
                                biometricEngine.authenticateWithSignatureFlow(
                                    activity = activity,
                                    signature = signature,
                                    title = "Sign with Biometric ECDSA Key",
                                    subtitle = "Alias: ${ecdsaAlias.trim()}",
                                    allowedAuthenticators = selectedAuthenticators,
                                ).collect { handleSigOutcome(it) }
                            }
                        }
                    },
                    enabled = fragmentActivity != null && !isAuthenticating,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Authenticate & Sign (Signature CryptoObject)")
                }

                signatureBase64?.let { sig ->
                    Text(
                        text = "Signature (Base64): $sig",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                signatureVerified?.let { valid ->
                    Text(
                        text = if (valid) "Public Key Verification: VALID" else "Public Key Verification: INVALID",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // Outcome Log Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Biometric Outcome Telemetry",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (outcomeLog.isEmpty()) {
                    Text(
                        text = "No biometric events recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    outcomeLog.forEach { entry ->
                        Text(
                            text = "• $entry",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** Recursively unwraps [ContextWrapper] instances to find the hosting [FragmentActivity], if any. */
private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
