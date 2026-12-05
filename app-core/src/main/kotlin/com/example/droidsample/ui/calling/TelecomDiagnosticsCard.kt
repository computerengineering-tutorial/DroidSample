package com.example.droidsample.ui.calling

import android.content.Context
import android.net.Uri
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.VideoProfile
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.calling.TelecomDiagnostics
import com.example.droidsample.calling.TelecomManagerHelper

/**
 * Expandable diagnostics card displaying [TelecomDiagnostics], [PhoneAccountHandle] details,
 * voicemail checks, and system Telecom action triggers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelecomDiagnosticsCard(
    numberToCheck: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf(TelecomManagerHelper.getTelecomDiagnostics(context)) }
    var voicemailStatus by remember { mutableStateOf<String?>(null) }

    val refreshDiagnostics: () -> Unit = {
        diagnostics = TelecomManagerHelper.getTelecomDiagnostics(context)
    }

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Telecom Diagnostics & Actions",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Feature: ${diagnostics.hasTelecomFeature} • Accounts: ${diagnostics.callCapableAccountCount} • Self-Managed: ${diagnostics.ownSelfManagedAccountCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = refreshDiagnostics) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Diagnostics")
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand"
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider()

                    val telecomAvailable = TelecomManagerHelper.getTelecomManager(context) != null
                    val ownHandle = TelecomManagerHelper.getPhoneAccountHandle(context)
                    val callCapableAccounts = TelecomManagerHelper.getCallCapablePhoneAccounts(context)
                    val ownSelfManagedAccounts = TelecomManagerHelper.getOwnSelfManagedPhoneAccounts(context)
                    val allSelfManagedAccounts = TelecomManagerHelper.getSelfManagedPhoneAccounts(context)
                    val defaultOutgoing = TelecomManagerHelper.getDefaultOutgoingPhoneAccount(context, PhoneAccount.SCHEME_TEL)
                    val userSelectedOutgoing = TelecomManagerHelper.getUserSelectedOutgoingPhoneAccount(context)

                    DiagnosticRow("Telecom Service", if (telecomAvailable && diagnostics.telecomServiceAvailable) "Available" else "Unavailable")
                    DiagnosticRow("Hardware Telecom Feature", TelecomManagerHelper.hasTelecomFeature(context).toString())
                    DiagnosticRow("System Dialer Package", TelecomManagerHelper.getSystemDialerPackage(context) ?: "None")
                    DiagnosticRow("READ_PHONE_STATE", TelecomManagerHelper.hasReadPhoneStatePermission(context).toString())
                    DiagnosticRow("MANAGE_OWN_CALLS", TelecomManagerHelper.hasManageOwnCallsPermission(context).toString())
                    DiagnosticRow("MANAGE_ONGOING_CALLS", TelecomManagerHelper.hasManageOngoingCallsPermission(context).toString())
                    DiagnosticRow("In Call / Managed Call", "${TelecomManagerHelper.isInCall(context)} / ${TelecomManagerHelper.isInManagedCall(context)}")
                    DiagnosticRow("TTY Supported", TelecomManagerHelper.isTtySupported(context).toString())
                    DiagnosticRow(
                        "Incoming / Outgoing Permitted",
                        "${TelecomManagerHelper.isIncomingCallPermitted(context, ownHandle)} / ${TelecomManagerHelper.isOutgoingCallPermitted(context, ownHandle)}"
                    )
                    DiagnosticRow("Own Handle ID", ownHandle.id)
                    DiagnosticRow(
                        "Accounts (Capable / Own / All Self)",
                        "${callCapableAccounts.size} / ${ownSelfManagedAccounts.size} / ${allSelfManagedAccounts.size}"
                    )
                    DiagnosticRow("Default Outgoing (tel)", defaultOutgoing?.id ?: "None")
                    DiagnosticRow("User Selected Outgoing", userSelectedOutgoing?.id ?: "Ask Every Time")

                    voicemailStatus?.let { status ->
                        DiagnosticRow("Voicemail Check", status)
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Telecom Controls & Settings",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                val acct: PhoneAccountHandle? = defaultOutgoing
                                val vmNumber = TelecomManagerHelper.getVoiceMailNumber(context, acct)
                                val checkNum = numberToCheck.ifBlank { vmNumber.orEmpty() }
                                val isVm = if (checkNum.isNotBlank()) {
                                    TelecomManagerHelper.isVoiceMailNumber(context, acct, checkNum)
                                } else {
                                    false
                                }
                                voicemailStatus = "VM=${vmNumber ?: "N/A"}, isVM($checkNum)=$isVm"
                            },
                            label = { Text("Check Voicemail") }
                        )
                        AssistChip(
                            onClick = {
                                TelecomManagerHelper.showInCallScreen(context, showDialpad = false)
                                    .onFailure { showToast(context, "showInCallScreen: ${it.message}") }
                            },
                            label = { Text("Show In-Call") }
                        )
                        AssistChip(
                            onClick = {
                                TelecomManagerHelper.silenceRinger(context)
                                    .onSuccess { showToast(context, "Ringer silenced") }
                                    .onFailure { showToast(context, "silenceRinger: ${it.message}") }
                            },
                            label = { Text("Silence Ringer") }
                        )
                        AssistChip(
                            onClick = {
                                TelecomManagerHelper.cancelMissedCallsNotification(context)
                                    .onSuccess { showToast(context, "Missed-call notifications cleared") }
                                    .onFailure { showToast(context, "cancelMissedCalls: ${it.message}") }
                            },
                            label = { Text("Clear Missed Notif") }
                        )
                        AssistChip(
                            onClick = {
                                val src = Uri.fromParts("tel", numberToCheck.ifBlank { "1000" }, null)
                                TelecomManagerHelper.acceptHandover(
                                    context = context,
                                    srcAddr = src,
                                    videoState = VideoProfile.STATE_AUDIO_ONLY,
                                    destAcct = ownHandle
                                ).onFailure { showToast(context, "acceptHandover: ${it.message}") }
                            },
                            label = { Text("Test Handover") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val intent = TelecomManagerHelper.createManageBlockedNumbersIntent(context)
                                if (intent != null) {
                                    runCatching { context.startActivity(intent) }
                                        .onFailure { showToast(context, "Unable to open blocked numbers: ${it.message}") }
                                } else {
                                    showToast(context, "Blocked numbers screen unavailable")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Blocked #s", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(TelecomManagerHelper.createChangePhoneAccountsIntent()) }
                                    .onFailure { showToast(context, "Unable to open phone accounts: ${it.message}") }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Accounts", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(TelecomManagerHelper.createShowCallSettingsIntent()) }
                                    .onFailure { showToast(context, "Unable to open call settings: ${it.message}") }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Call Settings", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(TelecomManagerHelper.createShowCallAccessibilitySettingsIntent()) }
                                    .onFailure { showToast(context, "Unable to open accessibility settings: ${it.message}") }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Accessibility", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

/** Compact row displaying a diagnostic [label] and [value] pair. */
@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Displays a short-duration [Toast] with [message]. */
private fun showToast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
