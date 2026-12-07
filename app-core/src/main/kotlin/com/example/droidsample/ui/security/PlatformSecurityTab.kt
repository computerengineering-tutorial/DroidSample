package com.example.droidsample.ui.security

import android.util.Base64
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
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
import com.example.droidsample.security.AttestedKeyPairSummary
import com.example.droidsample.security.ConfirmationOutcome
import com.example.droidsample.security.DeviceLockStatus
import com.example.droidsample.security.FileIntegrityStatus
import com.example.droidsample.security.HpkeProbeResult
import com.example.droidsample.security.IdentityStoreStatus
import com.example.droidsample.security.PlatformSecurityLab
import com.example.droidsample.security.WalletCardPreview
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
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
                title = "HPKE & XdhKeySpec Probe (API 35+)",
                subtitle = "android.crypto.hpke.HpkeSpi & XdhKeySpec",
                icon = Icons.Default.Security,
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
                LabActionRow(
                    listOf(
                        LabAction("Re-probe HPKE", style = LabActionStyle.OUTLINED, onClick = {
                            hpkeResult = platformLab.probeHpkeAndXdh()
                            appendLog("HPKE probe: ${hpkeResult.note}")
                        }),
                    ),
                )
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
