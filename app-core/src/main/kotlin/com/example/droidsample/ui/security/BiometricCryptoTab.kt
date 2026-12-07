package com.example.droidsample.ui.security

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.fragment.app.FragmentActivity
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.BiometricAuthOutcome
import com.example.droidsample.security.BiometricCryptoEngine
import com.example.droidsample.security.EncryptedPayload
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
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
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    } else {
        BiometricManager.Authenticators.BIOMETRIC_STRONG
    }
    var availability by remember(selectedAuthenticators) {
        mutableStateOf(biometricEngine.checkBiometricAvailability(selectedAuthenticators))
    }
    var platformStatus by remember(selectedAuthenticators) {
        mutableStateOf(biometricEngine.checkPlatformBiometricStatus(selectedAuthenticators))
    }
    var useMoreOptionsView by rememberSaveable { mutableStateOf(false) }
    var useLogoBitmap by rememberSaveable { mutableStateOf(false) }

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
        if (outcomeLog.size > 15) outcomeLog.removeAt(outcomeLog.lastIndex)
    }

    fun handleOutcome(outcome: BiometricAuthOutcome, onSuccess: (BiometricPrompt.CryptoObject?, Int) -> Unit) {
        when (outcome) {
            is BiometricAuthOutcome.Success -> {
                isAuthenticating = false
                onSuccess(outcome.cryptoObject, outcome.authenticationType)
            }
            is BiometricAuthOutcome.Failed -> appendLog("Biometric attempt failed (retryable)")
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

    fun ensureKey(isAes: Boolean) {
        val validity = authValidityInput.toIntOrNull() ?: 0
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                if (isAes) {
                    biometricEngine.ensureAuthBoundAesKey(alias = aesAlias.trim(), useStrongBox = useStrongBox, authValiditySeconds = validity)
                } else {
                    biometricEngine.ensureAuthBoundEcdsaKey(alias = ecdsaAlias.trim(), useStrongBox = useStrongBox, authValiditySeconds = validity)
                }
            }
            val label = if (isAes) "AES" else "ECDSA"
            res.onSuccess { meta ->
                keySetupStatus = "$label key '${meta.alias}' ready (${meta.securityLevelString}, auth=${meta.requiresUserAuth})"
                appendLog(keySetupStatus!!)
            }.onFailure { err ->
                keySetupStatus = "$label key setup failed: ${err.message}"
                appendLog(keySetupStatus!!)
            }
        }
    }

    fun authAndEncrypt() {
        val activity = fragmentActivity ?: return
        decryptedResult = null
        scope.launch {
            val cryptoResult = withContext(Dispatchers.IO) { biometricEngine.createCipherCryptoObject(aesAlias.trim(), iv = null) }
            val cipher = cryptoResult.getOrNull()?.cipher
            if (cipher == null) {
                appendLog("Cipher init failed: ${cryptoResult.exceptionOrNull()?.message}")
                return@launch
            }
            isAuthenticating = true
            val onResult: (BiometricAuthOutcome) -> Unit = { outcome ->
                handleOutcome(outcome) { crypto, authType ->
                    val authedCipher = crypto?.cipher ?: return@handleOutcome
                    runCatching {
                        val bytes = authedCipher.doFinal(cipherPlaintext.toByteArray(Charsets.UTF_8))
                        EncryptedPayload(
                            ivBase64 = Base64.encodeToString(authedCipher.iv, Base64.NO_WRAP),
                            ciphertextBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                        )
                    }.onSuccess { payload ->
                        encryptedPayload = payload
                        appendLog("Cipher ENCRYPT success (authType=$authType)")
                    }.onFailure { appendLog("Cipher doFinal failed: ${it.message}") }
                }
            }
            if (useSuspendOneShot) {
                onResult(biometricEngine.authenticateWithCipher(activity, cipher, "Encrypt with Biometric Key", "Alias: ${aesAlias.trim()}", allowedAuthenticators = selectedAuthenticators))
            } else {
                biometricEngine.authenticateWithCipherFlow(activity, cipher, "Encrypt with Biometric Key", "Alias: ${aesAlias.trim()}", allowedAuthenticators = selectedAuthenticators).collect(onResult)
            }
        }
    }

    fun authAndDecrypt() {
        val activity = fragmentActivity ?: return
        val payload = encryptedPayload ?: return
        scope.launch {
            val iv = Base64.decode(payload.ivBase64, Base64.NO_WRAP)
            val cryptoResult = withContext(Dispatchers.IO) { biometricEngine.createCipherCryptoObject(aesAlias.trim(), iv = iv) }
            val cipher = cryptoResult.getOrNull()?.cipher
            if (cipher == null) {
                appendLog("Decrypt cipher init failed: ${cryptoResult.exceptionOrNull()?.message}")
                return@launch
            }
            isAuthenticating = true
            biometricEngine.authenticateWithCipherFlow(activity, cipher, "Decrypt with Biometric Key", "Alias: ${aesAlias.trim()}", allowedAuthenticators = selectedAuthenticators).collect { outcome ->
                handleOutcome(outcome) { crypto, authType ->
                    val authedCipher = crypto?.cipher ?: return@handleOutcome
                    runCatching {
                        val ciphertext = Base64.decode(payload.ciphertextBase64, Base64.NO_WRAP)
                        authedCipher.doFinal(ciphertext).toString(Charsets.UTF_8)
                    }.onSuccess { plain ->
                        decryptedResult = plain
                        appendLog("Cipher DECRYPT success (authType=$authType)")
                    }.onFailure { appendLog("Decrypt doFinal failed: ${it.message}") }
                }
            }
        }
    }

    fun authAndSign() {
        val activity = fragmentActivity ?: return
        signatureVerified = null
        scope.launch {
            val cryptoResult = withContext(Dispatchers.IO) { biometricEngine.createSignatureCryptoObject(ecdsaAlias.trim()) }
            val signature = cryptoResult.getOrNull()?.signature
            if (signature == null) {
                appendLog("Signature init failed: ${cryptoResult.exceptionOrNull()?.message}")
                return@launch
            }
            isAuthenticating = true
            val onResult: (BiometricAuthOutcome) -> Unit = { outcome ->
                handleOutcome(outcome) { crypto, authType ->
                    val authedSig = crypto?.signature ?: return@handleOutcome
                    runCatching {
                        val data = signMessage.toByteArray(Charsets.UTF_8)
                        authedSig.update(data)
                        val signed = authedSig.sign()
                        val verified = keystoreEngine.verifyEcdsa(ecdsaAlias.trim(), data, signed).getOrDefault(false)
                        signed to verified
                    }.onSuccess { (signed, verified) ->
                        signatureBase64 = Base64.encodeToString(signed, Base64.NO_WRAP)
                        signatureVerified = verified
                        appendLog("Signature SIGN success (verified=$verified, authType=$authType)")
                    }.onFailure { appendLog("Signature sign() failed: ${it.message}") }
                }
            }
            if (useSuspendOneShot) {
                onResult(biometricEngine.authenticateWithSignature(activity, signature, "Sign with Biometric ECDSA Key", "Alias: ${ecdsaAlias.trim()}", allowedAuthenticators = selectedAuthenticators))
            } else {
                biometricEngine.authenticateWithSignatureFlow(activity, signature, "Sign with Biometric ECDSA Key", "Alias: ${ecdsaAlias.trim()}", allowedAuthenticators = selectedAuthenticators).collect(onResult)
            }
        }
    }

    LabTabPage(modifier = modifier) {
        if (fragmentActivity == null) {
            item {
                LabBanner(
                    title = "FragmentActivity Host Required",
                    message = "Current Context is ${context::class.java.simpleName}, not a FragmentActivity. BiometricPrompt authentication is disabled.",
                    tone = LabTone.ERROR,
                    icon = Icons.Default.Warning,
                )
            }
        }

        item {
            LabSectionCard(title = "BiometricManager Capability", icon = Icons.Default.Fingerprint) {
                LabChipSelector(listOf(false, true), allowDeviceCredential, { allowDeviceCredential = it }, { if (it) "STRONG + CREDENTIAL" else "BIOMETRIC_STRONG" })
                LabChipSelector(listOf(false, true), useSuspendOneShot, { useSuspendOneShot = it }, { if (it) "Suspend One-Shot" else "Flow API" })
                if (allowDeviceCredential && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    LabBanner("Note: Below Android 11 (API 30), DEVICE_CREDENTIAL cannot be combined with CryptoObject.", tone = LabTone.ERROR)
                }
                LabKeyValueList(
                    "Status" to "${availability.statusLabel} (code=${availability.statusCode})",
                    "Authenticators Bitmask" to "0x${availability.authenticators.toString(16)}",
                    "Available" to availability.isAvailable.toString(),
                    "Host Activity" to (fragmentActivity?.let { it::class.java.simpleName } ?: "Not FragmentActivity"),
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Re-check Biometric Availability", style = LabActionStyle.OUTLINED, onClick = {
                            availability = biometricEngine.checkBiometricAvailability(selectedAuthenticators)
                            platformStatus = biometricEngine.checkPlatformBiometricStatus(selectedAuthenticators)
                            appendLog("Checked capability: ${availability.statusLabel}")
                        }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "Platform BiometricPrompt (API 29–36)",
                subtitle = "android.hardware.biometrics.* & PromptContentView (API 35+)",
                icon = Icons.Default.Fingerprint,
                badge = {
                    val lastAuthLabel = if (platformStatus.lastAuthTimeMs > 0L) {
                        "Last Auth: ${LabFormatters.formatTimestamp(platformStatus.lastAuthTimeMs)}"
                    } else {
                        "No Recent Auth"
                    }
                    LabStatusBadge(
                        text = lastAuthLabel,
                        tone = if (platformStatus.lastAuthTimeMs > 0L) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabKeyValueList(
                    "Platform Status" to "${platformStatus.canAuthenticateLabel} (${platformStatus.canAuthenticateStatus})",
                    "Button Label (API 31+)" to (platformStatus.buttonLabel ?: "N/A"),
                    "Prompt Message (API 31+)" to (platformStatus.promptMessage ?: "N/A"),
                    "Setting Name (API 31+)" to (platformStatus.settingName ?: "N/A"),
                    "API 35 List Limits" to "${platformStatus.maxListItemsApi35} items / ${platformStatus.maxItemCharsApi35} chars",
                    monospace = true,
                )
                LabBooleanRow(
                    label = "PromptContentView (API 35+)",
                    enabled = platformStatus.supportsContentViewApi35,
                )
                LabSwitchRow(
                    title = "Use PromptContentViewWithMoreOptionsButton",
                    subtitle = "Off = PromptVerticalListContentView (bulleted + plain)",
                    checked = useMoreOptionsView,
                    onCheckedChange = { useMoreOptionsView = it },
                )
                LabSwitchRow(
                    title = "Use Custom Logo Bitmap (API 35+)",
                    checked = useLogoBitmap,
                    onCheckedChange = { useLogoBitmap = it },
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Launch Platform BiometricPrompt",
                            enabled = !isAuthenticating,
                            onClick = {
                                isAuthenticating = true
                                scope.launch {
                                    biometricEngine.authenticateWithPlatformPromptFlow(
                                        title = "Platform BiometricPrompt",
                                        subtitle = "android.hardware.biometrics",
                                        description = "Demonstrating API 35+ PromptContentView & logo customization",
                                        useMoreOptionsContentView = useMoreOptionsView,
                                        useLogoBitmap = useLogoBitmap,
                                        allowedAuthenticators = selectedAuthenticators,
                                        onMoreOptionsClicked = { appendLog("Platform Prompt: More Options clicked") },
                                    ).collect { outcome ->
                                        handleOutcome(outcome) { _, authType ->
                                            appendLog("Platform BiometricPrompt success (authType=$authType)")
                                            platformStatus = biometricEngine.checkPlatformBiometricStatus(selectedAuthenticators)
                                        }
                                    }
                                }
                            },
                        ),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "Auth-Bound Key Setup", icon = Icons.Default.Key) {
                LabTextField(aesAlias, { aesAlias = it }, "AES-256-GCM Key Alias")
                LabTextField(ecdsaAlias, { ecdsaAlias = it }, "ECDSA P-256 Key Alias")
                LabTextField(authValidityInput, { authValidityInput = it.filter(Char::isDigit) }, "Auth Validity Seconds (0 = per-use CryptoObject)", keyboardType = KeyboardType.Number)
                LabSwitchRow("Prefer StrongBox", useStrongBox, { useStrongBox = it }, enabled = strongBoxSupported)
                LabActionRow(
                    listOf(
                        LabAction("Ensure AES", icon = Icons.Default.Key, onClick = { ensureKey(true) }),
                        LabAction("Ensure ECDSA", icon = Icons.Default.Key, onClick = { ensureKey(false) }),
                    ),
                )
                keySetupStatus?.let { LabBanner(it, tone = if (it.contains("failed", ignoreCase = true)) LabTone.ERROR else LabTone.SUCCESS) }
            }
        }

        item {
            LabSectionCard(title = "Cipher CryptoObject (AES-GCM)") {
                LabTextField(cipherPlaintext, { cipherPlaintext = it }, "Plaintext to Encrypt", singleLine = false)
                LabActionRow(
                    listOf(
                        LabAction("Auth & Encrypt", enabled = fragmentActivity != null && !isAuthenticating, onClick = ::authAndEncrypt),
                        LabAction("Auth & Decrypt", style = LabActionStyle.OUTLINED, enabled = fragmentActivity != null && encryptedPayload != null && !isAuthenticating, onClick = ::authAndDecrypt),
                    ),
                )
                encryptedPayload?.let { LabCodeBlock("IV: ${it.ivBase64}\nCiphertext: ${it.ciphertextBase64}", title = "Encrypted Payload") }
                decryptedResult?.let { LabBanner("Decrypted: $it", tone = LabTone.SUCCESS) }
            }
        }

        item {
            LabSectionCard(title = "Signature CryptoObject (ECDSA P-256)") {
                LabTextField(signMessage, { signMessage = it }, "Payload to Sign", singleLine = false)
                LabActionRow(
                    listOf(LabAction("Authenticate & Sign (Signature CryptoObject)", enabled = fragmentActivity != null && !isAuthenticating, onClick = ::authAndSign)),
                )
                signatureBase64?.let { LabCodeBlock(it, title = "Signature (Base64)") }
                signatureVerified?.let { valid ->
                    LabBanner(if (valid) "Public Key Verification: VALID" else "Public Key Verification: INVALID", tone = if (valid) LabTone.SUCCESS else LabTone.ERROR)
                }
            }
        }

        item {
            LabLogConsole(
                title = "Biometric Outcome Telemetry",
                logs = outcomeLog,
                onClear = { outcomeLog.clear() },
                emptyMessage = "No biometric events recorded yet.",
            )
        }
    }
}

/** Recursively unwraps [ContextWrapper] instances to find the hosting [FragmentActivity], if any. */
private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
