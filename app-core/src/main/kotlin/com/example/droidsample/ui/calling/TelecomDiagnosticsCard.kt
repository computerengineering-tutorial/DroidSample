package com.example.droidsample.ui.calling

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.VideoProfile
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.calling.TelecomDiagnostics
import com.example.droidsample.calling.TelecomManagerHelper
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone

/**
 * Expandable diagnostics card displaying [TelecomDiagnostics], [PhoneAccountHandle] details,
 * voicemail checks, and system Telecom action triggers.
 */
@Composable
fun TelecomDiagnosticsCard(
    numberToCheck: String = "",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var diagnostics by remember { mutableStateOf(TelecomManagerHelper.getTelecomDiagnostics(context)) }
    var voicemailStatus by remember { mutableStateOf<String?>(null) }

    LabCollapsibleSection(
        title = "Telecom Diagnostics & Actions",
        subtitle = "Feature: ${diagnostics.hasTelecomFeature} • Accounts: ${diagnostics.callCapableAccountCount} • Self-Managed: ${diagnostics.ownSelfManagedAccountCount}",
        icon = Icons.Default.Info,
        initialExpanded = false,
        badge = { LabStatusBadge(if (diagnostics.telecomServiceAvailable) "Ready" else "Unavailable", if (diagnostics.telecomServiceAvailable) LabTone.SUCCESS else LabTone.ERROR) },
        modifier = modifier,
    ) {
        val telecomAvailable = TelecomManagerHelper.getTelecomManager(context) != null
        val ownHandle = TelecomManagerHelper.getPhoneAccountHandle(context)
        val callCapableAccounts = TelecomManagerHelper.getCallCapablePhoneAccounts(context)
        val ownSelfManagedAccounts = TelecomManagerHelper.getOwnSelfManagedPhoneAccounts(context)
        val allSelfManagedAccounts = TelecomManagerHelper.getSelfManagedPhoneAccounts(context)
        val defaultOutgoing = TelecomManagerHelper.getDefaultOutgoingPhoneAccount(context, PhoneAccount.SCHEME_TEL)
        val userSelectedOutgoing = TelecomManagerHelper.getUserSelectedOutgoingPhoneAccount(context)

        LabKeyValueList(
            items = listOf(
                "Telecom Service" to if (telecomAvailable && diagnostics.telecomServiceAvailable) "Available" else "Unavailable",
                "Hardware Telecom Feature" to TelecomManagerHelper.hasTelecomFeature(context).toString(),
                "System Dialer Package" to (TelecomManagerHelper.getSystemDialerPackage(context) ?: "None"),
                "READ_PHONE_STATE" to TelecomManagerHelper.hasReadPhoneStatePermission(context).toString(),
                "MANAGE_OWN_CALLS" to TelecomManagerHelper.hasManageOwnCallsPermission(context).toString(),
                "MANAGE_ONGOING_CALLS" to TelecomManagerHelper.hasManageOngoingCallsPermission(context).toString(),
                "In Call / Managed Call" to "${TelecomManagerHelper.isInCall(context)} / ${TelecomManagerHelper.isInManagedCall(context)}",
                "TTY Supported" to TelecomManagerHelper.isTtySupported(context).toString(),
                "Incoming / Outgoing Permitted" to "${TelecomManagerHelper.isIncomingCallPermitted(context, ownHandle)} / ${TelecomManagerHelper.isOutgoingCallPermitted(context, ownHandle)}",
                "Own Handle ID" to ownHandle.id,
                "Accounts (Capable / Own / All Self)" to "${callCapableAccounts.size} / ${ownSelfManagedAccounts.size} / ${allSelfManagedAccounts.size}",
                "Default Outgoing (tel)" to (defaultOutgoing?.id ?: "None"),
                "User Selected Outgoing" to (userSelectedOutgoing?.id ?: "Ask Every Time"),
            ),
            monospace = true,
        )

        voicemailStatus?.let { LabBanner(message = it, title = "Voicemail Check", tone = LabTone.INFO) }

        HorizontalDivider()
        Text("Telecom Controls & Settings", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)

        LabQuickActions(
            "Refresh" to { diagnostics = TelecomManagerHelper.getTelecomDiagnostics(context) },
            "Check Voicemail" to {
                val acct: PhoneAccountHandle? = defaultOutgoing
                val vmNumber = TelecomManagerHelper.getVoiceMailNumber(context, acct)
                val checkNum = numberToCheck.ifBlank { vmNumber.orEmpty() }
                val isVm = checkNum.isNotBlank() && TelecomManagerHelper.isVoiceMailNumber(context, acct, checkNum)
                voicemailStatus = "VM=${vmNumber ?: "N/A"}, isVM($checkNum)=$isVm"
            },
            "Show In-Call" to {
                TelecomManagerHelper.showInCallScreen(context, showDialpad = false).onFailure { showToast(context, "showInCallScreen: ${it.message}") }
            },
            "Silence Ringer" to {
                TelecomManagerHelper.silenceRinger(context)
                    .onSuccess { showToast(context, "Ringer silenced") }
                    .onFailure { showToast(context, "silenceRinger: ${it.message}") }
            },
            "Clear Missed Notif" to {
                TelecomManagerHelper.cancelMissedCallsNotification(context)
                    .onSuccess { showToast(context, "Missed-call notifications cleared") }
                    .onFailure { showToast(context, "cancelMissedCalls: ${it.message}") }
            },
            "Test Handover" to {
                val src = Uri.fromParts("tel", numberToCheck.ifBlank { "1000" }, null)
                TelecomManagerHelper.acceptHandover(context = context, srcAddr = src, videoState = VideoProfile.STATE_AUDIO_ONLY, destAcct = ownHandle)
                    .onFailure { showToast(context, "acceptHandover: ${it.message}") }
            },
            style = LabActionStyle.TONAL,
        )

        LabActionRow(
            listOf(
                LabAction("Blocked #s", { launchSettingsIntent(context, TelecomManagerHelper.createManageBlockedNumbersIntent(context), "blocked numbers") }, Icons.Default.Settings, LabActionStyle.OUTLINED),
                LabAction("Accounts", { launchSettingsIntent(context, TelecomManagerHelper.createChangePhoneAccountsIntent(), "phone accounts") }, style = LabActionStyle.OUTLINED),
                LabAction("Call Settings", { launchSettingsIntent(context, TelecomManagerHelper.createShowCallSettingsIntent(), "call settings") }, style = LabActionStyle.OUTLINED),
                LabAction("Accessibility", { launchSettingsIntent(context, TelecomManagerHelper.createShowCallAccessibilitySettingsIntent(), "accessibility settings") }, style = LabActionStyle.OUTLINED),
            ),
        )
    }
}

/** Launches a system Telecom settings [intent] or displays a toast when unavailable. */
private fun launchSettingsIntent(context: Context, intent: Intent?, label: String) {
    if (intent == null) {
        showToast(context, "$label screen unavailable")
        return
    }
    runCatching { context.startActivity(intent) }.onFailure { showToast(context, "Unable to open $label: ${it.message}") }
}

/** Displays a short-duration [Toast] with [message]. */
private fun showToast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
