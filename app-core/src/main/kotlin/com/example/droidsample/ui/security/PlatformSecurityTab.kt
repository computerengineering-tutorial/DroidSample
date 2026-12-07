package com.example.droidsample.ui.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Process
import android.util.Base64
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.security.AndroidKeystoreEngine
import com.example.droidsample.security.AppQuickAccessWalletService
import com.example.droidsample.security.AppUriAuthPolicyPreview
import com.example.droidsample.security.AttestedKeyPairSummary
import com.example.droidsample.security.ConfirmationOutcome
import com.example.droidsample.security.DeviceLockStatus
import com.example.droidsample.security.FileIntegrityStatus
import com.example.droidsample.security.HpkeProbeResult
import com.example.droidsample.security.HpkeRoundTripResult
import com.example.droidsample.security.IdentityStoreStatus
import com.example.droidsample.security.KeyChainAliasLookupResult
import com.example.droidsample.security.KeyStoreManagerGrantResult
import com.example.droidsample.security.KeyStoreManagerProbeResult
import com.example.droidsample.security.NetworkAndKeyChainStatus
import com.example.droidsample.security.PlatformSecurityLab
import com.example.droidsample.security.WalletCardPreview
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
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
import java.security.KeyPair
import java.security.cert.X509Certificate

/**
 * Tab UI for platform security APIs: Advanced Protection (API 36), Device Lock (API 34+),
 * Protected Confirmation (API 28+), FileIntegrity & IdentityCredentialStore (API 30+),
 * AttestedKeyPair (API 28+), QuickAccessWallet Card Builder (API 30+), and HPKE (API 35+).
 */
@Composable
internal fun PlatformSecurityTab(
    platformLab: PlatformSecurityLab,
    keystoreEngine: AndroidKeystoreEngine,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aliases by keystoreEngine.aliases.collectAsStateWithLifecycle()
    val walletServiceLog by AppQuickAccessWalletService.lastEventLog.collectAsStateWithLifecycle()

    val advancedProtectionSupported = remember(platformLab) { platformLab.isAdvancedProtectionSupported() }
    val advancedProtectionEnabled by platformLab.observeAdvancedProtection()
        .collectAsStateWithLifecycle(initialValue = platformLab.isAdvancedProtectionEnabled())

    var deviceLockStatus by remember { mutableStateOf<DeviceLockStatus?>(null) }
    var deviceLockActionNote by rememberSaveable { mutableStateOf<String?>(null) }

    val confirmationSupported = remember(platformLab) { platformLab.isConfirmationSupported() }
    var confirmationPromptText by rememberSaveable { mutableStateOf("Approve DroidSample hardware-protected action?") }
    var confirmationOutcomeText by rememberSaveable { mutableStateOf<String?>(null) }

    var fileIntegrityStatus by remember { mutableStateOf(platformLab.inspectFileIntegrity()) }
    var identityStoreStatus by remember { mutableStateOf(platformLab.inspectIdentityCredentialStore()) }
    var identityProbeNote by rememberSaveable { mutableStateOf<String?>(null) }
    var attestedSummary by remember { mutableStateOf<AttestedKeyPairSummary?>(null) }

    var walletCardLabel by rememberSaveable { mutableStateOf("DroidSample Vault") }
    var walletIsPayment by rememberSaveable { mutableStateOf(true) }
    var walletCardPreview by remember(walletCardLabel, walletIsPayment) {
        mutableStateOf(
            AppQuickAccessWalletService.buildPreviewCard(
                context = context,
                cardId = "droidsample_card_1",
                label = walletCardLabel,
                isPayment = walletIsPayment,
            ),
        )
    }

    var hpkeResult by remember { mutableStateOf(platformLab.probeHpkeAndXdh()) }
    var hpkePlaintext by rememberSaveable { mutableStateOf("RFC 9180 HPKE secret payload") }
    var hpkeInfo by rememberSaveable { mutableStateOf("DroidSample-HPKE-Info") }
    var hpkeAad by rememberSaveable { mutableStateOf("DroidSample-AAD") }
    var hpkeUseSeeded by rememberSaveable { mutableStateOf(false) }
    var hpkeRoundTrip by remember { mutableStateOf<HpkeRoundTripResult?>(null) }

    var policyHost by rememberSaveable { mutableStateOf("example.com") }
    var keyChainAlg by rememberSaveable { mutableStateOf("RSA") }
    var appUriInput by rememberSaveable { mutableStateOf("https://auth.example.com") }
    var keyChainAliasHint by rememberSaveable { mutableStateOf("droidsample_client_cert") }
    var networkKeyChainStatus by remember {
        mutableStateOf(platformLab.inspectNetworkAndKeyChainPolicy("example.com", "RSA"))
    }
    var appUriAuthPreview by remember { mutableStateOf<AppUriAuthPolicyPreview?>(null) }
    var keyChainAliasResult by remember { mutableStateOf<KeyChainAliasLookupResult?>(null) }

    var ksmAlias by rememberSaveable { mutableStateOf(aliases.firstOrNull() ?: "droidsample_wrapping_key") }
    var ksmTargetUid by rememberSaveable { mutableStateOf(Process.myUid().toString()) }
    var ksmRequestStrongBox by rememberSaveable { mutableStateOf(false) }
    var ksmProbeResult by remember {
        mutableStateOf(platformLab.inspectKeyStoreManagerAndProtection("droidsample_wrapping_key", false))
    }
    var ksmGrantResult by remember { mutableStateOf<KeyStoreManagerGrantResult?>(null) }

    val eventLog = remember { mutableStateListOf<String>() }

    fun appendLog(msg: String) {
        eventLog.add(0, msg)
        if (eventLog.size > 20) eventLog.removeAt(eventLog.lastIndex)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Advanced Protection (API 36+)",
                subtitle = "android.security.advancedprotection.AdvancedProtectionManager",
                icon = Icons.Default.Shield,
                badge = {
                    LabStatusBadge(
                        text = if (advancedProtectionEnabled) "ENABLED" else "OFF / UNSUPPORTED",
                        tone = if (advancedProtectionEnabled) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabBooleanList(
                    "API 36 Service Supported" to advancedProtectionSupported,
                    "Advanced Protection Enabled" to advancedProtectionEnabled,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
            }
        }

        item {
            LabSectionCard(
                title = "Device Lock Manager (API 34+)",
                subtitle = "android.devicelock.DeviceLockManager & DeviceId",
                icon = Icons.Default.Lock,
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Query DeviceLock State", onClick = {
                            scope.launch {
                                val status = withContext(Dispatchers.IO) { platformLab.queryDeviceLockState() }
                                deviceLockStatus = status
                                appendLog("DeviceLock queried: supported=${status.isSupported}, locked=${status.isLocked}")
                            }
                        }),
                        LabAction("Lock Device", style = LabActionStyle.OUTLINED, onClick = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { platformLab.attemptDeviceLockAction(true) }
                                deviceLockActionNote = res.fold(
                                    onSuccess = { "Lock result: $it" },
                                    onFailure = { "Lock rejected: ${it.message}" },
                                )
                                appendLog(deviceLockActionNote!!)
                            }
                        }),
                        LabAction("Unlock Device", style = LabActionStyle.OUTLINED, onClick = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { platformLab.attemptDeviceLockAction(false) }
                                deviceLockActionNote = res.fold(
                                    onSuccess = { "Unlock result: $it" },
                                    onFailure = { "Unlock rejected: ${it.message}" },
                                )
                                appendLog(deviceLockActionNote!!)
                            }
                        }),
                    ),
                )
                deviceLockStatus?.let { st ->
                    LabBooleanRow(
                        label = "DeviceLock Supported",
                        enabled = st.isSupported,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                    LabKeyValueList(
                        "Is Locked" to (st.isLocked?.toString() ?: "Unavailable"),
                        "Device ID" to (st.deviceId ?: "Unavailable"),
                        "Device ID Type" to (st.deviceIdType ?: "N/A"),
                        "Kiosk Apps" to st.kioskAppsSummary,
                        "Error" to (st.error ?: "None"),
                        monospace = true,
                    )
                }
                deviceLockActionNote?.let { LabBanner(it, tone = LabTone.INFO) }
            }
        }

        item {
            LabSectionCard(
                title = "Protected ConfirmationPrompt (API 28+)",
                subtitle = "android.security.ConfirmationPrompt & ConfirmationCallback",
                icon = Icons.Default.VerifiedUser,
            ) {
                LabBooleanRow(
                    label = "ConfirmationPrompt Supported",
                    enabled = confirmationSupported,
                    trueLabel = "Supported",
                    falseLabel = "Unsupported",
                )
                LabTextField(
                    value = confirmationPromptText,
                    onValueChange = { confirmationPromptText = it },
                    label = "Confirmation Prompt Text",
                    singleLine = false,
                )
                LabActionRow(
                    listOf(
                        LabAction("Present ConfirmationPrompt", enabled = confirmationSupported, onClick = {
                            scope.launch {
                                platformLab.presentConfirmationPrompt(
                                    promptText = confirmationPromptText,
                                    extraData = "droidsample-confirm".toByteArray(Charsets.UTF_8),
                                ).collect { outcome ->
                                    confirmationOutcomeText = when (outcome) {
                                        is ConfirmationOutcome.Confirmed ->
                                            "Confirmed (${outcome.dataThatWasConfirmed.size} bytes, b64=${Base64.encodeToString(outcome.dataThatWasConfirmed, Base64.NO_WRAP).take(24)}...)"
                                        ConfirmationOutcome.Dismissed -> "Dismissed by user"
                                        ConfirmationOutcome.Canceled -> "Canceled programmatically"
                                        is ConfirmationOutcome.Error -> "Error: ${outcome.message}"
                                    }
                                    appendLog("ConfirmationPrompt: $confirmationOutcomeText")
                                }
                            }
                        }),
                    ),
                )
                confirmationOutcomeText?.let { LabBanner(it, tone = LabTone.INFO) }
            }
        }

        item {
            LabSectionCard(
                title = "FileIntegrity, IdentityCredential & AttestedKeyPair",
                subtitle = "API 28–30 Hardware Integrity & mDL Credentials",
                icon = Icons.Default.Security,
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Refresh Integrity & Identity", onClick = {
                            scope.launch {
                                val firstAlias = aliases.firstOrNull()
                                val chain = firstAlias?.let {
                                    withContext(Dispatchers.IO) { keystoreEngine.getCertificateChain(it).getOrNull() }
                                }
                                val leafCert = chain?.firstOrNull() as? X509Certificate
                                fileIntegrityStatus = platformLab.inspectFileIntegrity(leafCert)
                                identityStoreStatus = platformLab.inspectIdentityCredentialStore(leafCert)
                                if (firstAlias != null && chain != null && leafCert != null) {
                                    val kp = KeyPair(leafCert.publicKey, null)
                                    attestedSummary = platformLab.buildAttestedKeyPairSummary(firstAlias, kp, chain).getOrNull()
                                }
                                appendLog("Inspected FileIntegrity, IdentityStore & AttestedKeyPair")
                            }
                        }),
                        LabAction("Probe Identity Credential", style = LabActionStyle.OUTLINED, onClick = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { platformLab.probeIdentityCredentialLifecycle() }
                                identityProbeNote = res.fold(
                                    onSuccess = { it },
                                    onFailure = { "Probe error: ${it.message}" },
                                )
                                appendLog(identityProbeNote!!)
                            }
                        }),
                    ),
                )
                LabBooleanList(
                    "FileIntegrity Supported" to fileIntegrityStatus.isSupported,
                    "APK Verity Supported" to fileIntegrityStatus.apkVeritySupported,
                    "IdentityStore Supported" to identityStoreStatus.isSupported,
                    "Default Store Available" to identityStoreStatus.defaultStoreAvailable,
                    "Direct Access Store" to identityStoreStatus.directAccessStoreAvailable,
                    "Sample Profile User Auth" to identityStoreStatus.sampleProfileUserAuthRequired,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "Sample Cert Trusted" to (fileIntegrityStatus.sampleCertTrusted?.toString() ?: "Not tested"),
                    "FileIntegrity Note" to fileIntegrityStatus.note,
                    "Supported DocTypes" to identityStoreStatus.supportedDocTypes.joinToString(", ").ifEmpty { "None" },
                    "Sample Request Entries" to identityStoreStatus.sampleRequestEntriesCount.toString(),
                    "IdentityStore Note" to identityStoreStatus.note,
                    monospace = true,
                )
                attestedSummary?.let { att ->
                    LabKeyValueList(
                        "Attested Alias" to att.alias,
                        "Attested Public Key Alg" to att.publicKeyAlgorithm,
                        "Attestation Chain Size" to att.attestationChainSize.toString(),
                        "Attestation Leaf Subject" to att.leafSubject,
                        monospace = true,
                    )
                }
                identityProbeNote?.let { LabBanner(it, tone = LabTone.INFO) }
            }
        }

        item {
            LabSectionCard(
                title = "QuickAccessWallet Card Builder (API 30+)",
                subtitle = "AppQuickAccessWalletService & WalletCard.Builder",
                icon = Icons.Default.CreditCard,
            ) {
                LabTextField(walletCardLabel, { walletCardLabel = it }, "Wallet Card Label")
                LabSwitchRow("Payment Card Type", walletIsPayment, { walletIsPayment = it })
                LabBooleanList(
                    "QuickAccessWallet Supported" to walletCardPreview.isSupported,
                    "Has Secondary Image" to walletCardPreview.hasSecondaryImage,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "Card ID" to walletCardPreview.cardId,
                    "Card Type" to walletCardPreview.cardTypeLabel,
                    "Card Label" to walletCardPreview.cardLabel,
                    "Content Description" to walletCardPreview.contentDescription,
                    "Location Count" to walletCardPreview.locationCount.toString(),
                    "Service Event Log" to walletServiceLog,
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(
                title = "HPKE & XdhKeySpec Round-Trip (API 35+)",
                subtitle = "android.crypto.hpke.HpkeSpi & XdhKeySpec (RFC 9180)",
                icon = Icons.Default.Security,
                badge = {
                    val rt = hpkeRoundTrip
                    if (rt != null) {
                        LabStatusBadge(
                            text = if (rt.roundTripVerified && rt.exportMatchVerified) "VERIFIED" else "CHECK",
                            tone = if (rt.roundTripVerified && rt.exportMatchVerified) LabTone.SUCCESS else LabTone.WARNING,
                        )
                    }
                },
            ) {
                LabBooleanRow(
                    label = "HPKE API 35+ Supported",
                    enabled = hpkeResult.isSupported,
                    trueLabel = "Supported",
                    falseLabel = "Unsupported",
                )
                LabKeyValueList(
                    "XdhKeySpec Format" to (hpkeResult.xdhFormat ?: "N/A"),
                    "XdhKeySpec Key Bytes" to hpkeResult.xdhKeyLengthBytes.toString(),
                    "HPKE / X25519 Providers" to hpkeResult.hpkeSpiProviders.joinToString(", ").ifEmpty { "None" },
                    "Probe Note" to hpkeResult.note,
                    monospace = true,
                )
                LabTextField(
                    value = hpkePlaintext,
                    onValueChange = { hpkePlaintext = it },
                    label = "HPKE Plaintext",
                )
                LabTextField(
                    value = hpkeInfo,
                    onValueChange = { hpkeInfo = it },
                    label = "HPKE Info Context",
                )
                LabTextField(
                    value = hpkeAad,
                    onValueChange = { hpkeAad = it },
                    label = "HPKE Associated Data (AAD)",
                )
                LabSwitchRow(
                    title = "Use Seeded Sender Init",
                    subtitle = "engineInitSenderWithSeed vs ephemeral engineInitSender",
                    checked = hpkeUseSeeded,
                    onCheckedChange = { hpkeUseSeeded = it },
                )
                LabActionRow(
                    listOf(
                        LabAction("Re-probe HPKE", style = LabActionStyle.OUTLINED, onClick = {
                            hpkeResult = platformLab.probeHpkeAndXdh()
                            appendLog("HPKE probe: ${hpkeResult.note}")
                        }),
                        LabAction("Run HPKE Round-Trip", style = LabActionStyle.FILLED, onClick = {
                            val result = platformLab.runHpkeRoundTrip(
                                plaintext = hpkePlaintext,
                                infoText = hpkeInfo,
                                aadText = hpkeAad,
                                useSeededInit = hpkeUseSeeded,
                            )
                            hpkeRoundTrip = result
                            appendLog("HPKE round-trip: ${result.statusNote}")
                        }),
                    ),
                )
                hpkeRoundTrip?.let { rt ->
                    LabBooleanList(
                        "HPKE Round-Trip Supported" to rt.isSupported,
                        "Seeded Sender Init Used" to rt.usedSeededInit,
                        "Seal/Open Plaintext Match" to rt.roundTripVerified,
                        "Sender/Recipient Export Match" to rt.exportMatchVerified,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                    LabKeyValueList(
                        "Suite" to rt.suiteName,
                        "Provider" to rt.providerName,
                        "XdhKeySpec Public Bytes" to rt.xdhPublicKeyBytes.toString(),
                        "Decrypted Plaintext" to rt.decryptedPlaintext.ifEmpty { "N/A" },
                        "Status Note" to rt.statusNote,
                        monospace = true,
                    )
                    if (rt.encapsulatedHex.isNotEmpty() || rt.ciphertextHex.isNotEmpty() || rt.exportedSecretHex.isNotEmpty()) {
                        LabCodeBlock(
                            title = "HPKE Encapsulated / Ciphertext / Exported Secret",
                            text = buildString {
                                appendLine("Encapsulated : ${rt.encapsulatedHex}")
                                appendLine("Ciphertext   : ${rt.ciphertextHex}")
                                append("Exported (32B): ${rt.exportedSecretHex}")
                            },
                        )
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "KeyChain, AppUriAuth & NetworkSecurityPolicy",
                subtitle = "android.security.KeyChain, AppUriAuthenticationPolicy & NetworkSecurityPolicy",
                icon = Icons.Default.Policy,
            ) {
                LabTextField(
                    value = policyHost,
                    onValueChange = { policyHost = it },
                    label = "Hostname for Policy Check",
                )
                LabTextField(
                    value = keyChainAlg,
                    onValueChange = { keyChainAlg = it },
                    label = "KeyChain Algorithm (RSA / EC)",
                )
                LabTextField(
                    value = appUriInput,
                    onValueChange = { appUriInput = it },
                    label = "AppUriAuthenticationPolicy URI",
                )
                LabTextField(
                    value = keyChainAliasHint,
                    onValueChange = { keyChainAliasHint = it },
                    label = "KeyChain Alias / Hint",
                )
                LabActionRow(
                    listOf(
                        LabAction("Inspect Policy & KeyChain", style = LabActionStyle.FILLED, onClick = {
                            networkKeyChainStatus = platformLab.inspectNetworkAndKeyChainPolicy(
                                hostname = policyHost,
                                algorithm = keyChainAlg,
                            )
                            appendLog("Policy/KeyChain: ${networkKeyChainStatus.note}")
                        }),
                        LabAction("Build AppUriAuthPolicy", style = LabActionStyle.TONAL, onClick = {
                            appUriAuthPreview = platformLab.buildAppUriAuthPolicyPreview(
                                packageName = context.packageName,
                                uriString = appUriInput,
                                alias = keyChainAliasHint,
                            )
                            appendLog("AppUriAuthPolicy: packages=${appUriAuthPreview?.packageCount}")
                        }),
                        LabAction("Choose KeyChain Alias", style = LabActionStyle.OUTLINED, onClick = {
                            platformLab.chooseKeyChainAlias(
                                activity = context.findActivity(),
                                aliasHint = keyChainAliasHint,
                            ) { lookup ->
                                keyChainAliasResult = lookup
                                if (!lookup.alias.isNullOrBlank()) {
                                    keyChainAliasHint = lookup.alias
                                }
                                appendLog("KeyChain choose: ${lookup.statusNote}")
                            }
                        }),
                        LabAction("Lookup Alias", style = LabActionStyle.OUTLINED, onClick = {
                            scope.launch {
                                val lookup = withContext(Dispatchers.IO) {
                                    platformLab.inspectKeyChainAlias(keyChainAliasHint)
                                }
                                keyChainAliasResult = lookup
                                appendLog("KeyChain lookup: ${lookup.statusNote}")
                            }
                        }),
                    ),
                )
                LabBooleanList(
                    "Global Cleartext Permitted" to networkKeyChainStatus.globalCleartextPermitted,
                    "Host Cleartext Permitted" to networkKeyChainStatus.hostCleartextPermitted,
                    "Cert Transparency Required (API 36+)" to networkKeyChainStatus.certTransparencyRequired,
                    "Key Algorithm Supported" to networkKeyChainStatus.keyAlgorithmSupported,
                    "Hardware-Bound Key Algorithm" to networkKeyChainStatus.boundKeyAlgorithm,
                    "Is Credential Mgmt App (API 31+)" to networkKeyChainStatus.isCredentialManagementApp,
                    "Has Credential Mgmt Policy" to networkKeyChainStatus.hasCredentialManagementPolicy,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "Hostname" to networkKeyChainStatus.hostname,
                    "Algorithm Checked" to networkKeyChainStatus.algorithmChecked,
                    "Install Intent Action" to networkKeyChainStatus.installIntentAction,
                    "Note" to networkKeyChainStatus.note,
                    monospace = true,
                )
                appUriAuthPreview?.let { preview ->
                    LabBooleanRow(
                        label = "AppUriAuthenticationPolicy (API 31+)",
                        enabled = preview.isSupported,
                        trueLabel = "Supported",
                        falseLabel = "Unsupported",
                    )
                    LabKeyValueList(
                        "Mapped Packages" to preview.packageCount.toString(),
                        "Manage Intent Action" to preview.manageIntentAction,
                        monospace = true,
                    )
                    LabCodeBlock(
                        title = "AppUriAuthenticationPolicy Summary",
                        text = preview.policySummary,
                    )
                }
                keyChainAliasResult?.let { lookup ->
                    LabKeyValueList(
                        "Selected Alias" to (lookup.alias ?: "None"),
                        "Cert Chain Length" to lookup.certChainLength.toString(),
                        "Leaf Subject" to lookup.leafSubject,
                        "Private Key Algorithm" to lookup.privateKeyAlgorithm,
                        "Alias Lookup Note" to lookup.statusNote,
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "KeyStoreManager, KeyProtection & WrappedKeyEntry",
                subtitle = "android.security.keystore.KeyStoreManager (API 36+), KeyProtection & WrappedKeyEntry",
                icon = Icons.Default.VpnKey,
            ) {
                LabTextField(
                    value = ksmAlias,
                    onValueChange = { ksmAlias = it },
                    label = "Keystore Alias (Wrapping / Grant)",
                )
                LabTextField(
                    value = ksmTargetUid,
                    onValueChange = { ksmTargetUid = it },
                    label = "Target UID for Grant/Revoke",
                )
                LabSwitchRow(
                    title = "Request StrongBox in KeyProtection",
                    subtitle = "KeyProtection.Builder.setIsStrongBoxBacked (API 31+)",
                    checked = ksmRequestStrongBox,
                    onCheckedChange = { ksmRequestStrongBox = it },
                )
                LabActionRow(
                    listOf(
                        LabAction("Probe KeyStoreManager & Protection", style = LabActionStyle.FILLED, onClick = {
                            ksmProbeResult = platformLab.inspectKeyStoreManagerAndProtection(
                                alias = ksmAlias,
                                requestStrongBox = ksmRequestStrongBox,
                            )
                            appendLog("KeyStoreManager probe: ${ksmProbeResult.moduleHashNote}")
                        }),
                        LabAction("Exercise Grant/Revoke (API 36+)", style = LabActionStyle.TONAL, onClick = {
                            val uid = LabFormatters.parseFlexibleInt(ksmTargetUid) ?: Process.myUid()
                            val grant = platformLab.exerciseKeyStoreManagerGrant(ksmAlias, uid)
                            ksmGrantResult = grant
                            appendLog("KeyStoreManager grant: ${grant.statusNote}")
                        }),
                    ),
                )
                LabBooleanList(
                    "KeyStoreManager Supported (API 36+)" to ksmProbeResult.keyStoreManagerSupported,
                    "KeyProtection Built" to ksmProbeResult.keyProtectionBuilt,
                    "Unlocked Device Required" to ksmProbeResult.keyProtectionUnlockedDeviceRequired,
                    "StrongBox Requested" to ksmProbeResult.keyProtectionStrongBoxRequested,
                    "WrappedKeyEntry Supported (API 28+)" to ksmProbeResult.wrappedKeySupported,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "MODULE_HASH Bytes" to ksmProbeResult.moduleHashBytes.toString(),
                    "MODULE_HASH Note" to ksmProbeResult.moduleHashNote,
                    "KeyProtection Purposes" to ksmProbeResult.keyProtectionPurposes.toString(),
                    "WrappedKey Alias" to ksmProbeResult.wrappedKeyAlias,
                    "WrappedKey Transformation" to ksmProbeResult.wrappedKeyTransformation,
                    "WrappedKey Byte Length" to ksmProbeResult.wrappedKeyByteLength.toString(),
                    "Exception Diagnostics" to ksmProbeResult.exceptionDiagnostics,
                    monospace = true,
                )
                ksmGrantResult?.let { grant ->
                    LabBooleanRow(
                        label = "Grant & Revoke Completed",
                        enabled = grant.revoked,
                        trueLabel = "Revoked",
                        falseLabel = "Not Granted",
                    )
                    LabKeyValueList(
                        "Grant Alias" to grant.alias.ifEmpty { "N/A" },
                        "Target UID" to grant.targetUid.toString(),
                        "Granted ID" to (grant.grantedId?.toString() ?: "N/A"),
                        "Granted Cert Chain Size" to grant.grantedCertChainSize.toString(),
                        "Grant Status" to grant.statusNote,
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabLogConsole(
                title = "Platform Security Telemetry",
                logs = eventLog,
                onClear = { eventLog.clear() },
                emptyMessage = "No platform security actions recorded yet.",
            )
        }
    }
}

/**
 * Unwraps nested [ContextWrapper] instances to locate the hosting [Activity], if any.
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
