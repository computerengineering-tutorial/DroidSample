package com.example.droidsample.ui.calling

import android.os.Build
import android.telecom.CallScreeningService
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.calling.AppCallScreeningService
import com.example.droidsample.calling.CallScreeningRepository
import com.example.droidsample.calling.CallScreeningRules
import com.example.droidsample.calling.ScreenedCallLogEntry
import com.example.droidsample.calling.ScreeningDecision
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.resolveLabToneColors

/** Descriptor for a toggleable call-screening policy rule. */
private data class ScreeningPolicyOption(
    val title: String,
    val subtitle: String,
    val checked: Boolean,
    val onToggle: (Boolean) -> Unit,
)

/**
 * Configuration and testing screen for `CallScreeningService` rules, blacklist management, and screened call history.
 */
@Composable
fun CallScreeningConfigView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val rules: CallScreeningRules by CallScreeningRepository.rules.collectAsState()
    val history by CallScreeningRepository.history.collectAsState()

    var newBlacklistNumber by remember { mutableStateOf("") }
    var testNumber by remember { mutableStateOf("") }
    var testName by remember { mutableStateOf("") }
    var simulatedDecision by remember { mutableStateOf<ScreeningDecision?>(null) }
    var builtResponseSummary by remember { mutableStateOf<String?>(null) }

    val policyOptions = listOf(
        ScreeningPolicyOption("Block Spam Patterns", "Auto-reject numbers matching known toll-free spam patterns", rules.blockSpamNumbers) {
            CallScreeningRepository.updateRules { r -> r.copy(blockSpamNumbers = it) }
        },
        ScreeningPolicyOption("Silence Unknown Callers", "Silence ringer if caller is not in your device contacts", rules.silenceUnknownNumbers) {
            CallScreeningRepository.updateRules { r -> r.copy(silenceUnknownNumbers = it) }
        },
        ScreeningPolicyOption("Block Hidden / Private Caller IDs", "Reject calls with restricted or empty phone numbers", rules.blockUnknownNumbersWithoutCallerId) {
            CallScreeningRepository.updateRules { r -> r.copy(blockUnknownNumbersWithoutCallerId = it) }
        },
        ScreeningPolicyOption("Skip Spam from Call Log", "Keep call history clean by not logging blocked spam", rules.skipCallLogInSpam) {
            CallScreeningRepository.updateRules { r -> r.copy(skipCallLogInSpam = it) }
        },
        ScreeningPolicyOption("Skip Missed Call Notifications", "Do not show system notifications for filtered spam calls", rules.skipNotificationInSpam) {
            CallScreeningRepository.updateRules { r -> r.copy(skipNotificationInSpam = it) }
        },
        ScreeningPolicyOption("Block Failed STIR/SHAKEN Verification", "Reject calls that fail carrier caller-ID verification", rules.blockFailedVerification) {
            CallScreeningRepository.updateRules { r -> r.copy(blockFailedVerification = it) }
        },
        ScreeningPolicyOption("Show Call Composer Attachments", "Allow picture, location, subject, and priority attachments", rules.showCallComposerAttachments) {
            CallScreeningRepository.updateRules { r -> r.copy(showCallComposerAttachments = it) }
        },
    )

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Telecom Call Screening Shield",
                subtitle = "CallScreeningService interceptor • ${AppCallScreeningService.SCREENING_SERVICE_ACTION}",
                icon = Icons.Default.Security,
                metrics = listOf(
                    LabMetric("Blacklist", "${rules.customBlacklist.size}", Icons.Default.Block, if (rules.customBlacklist.isNotEmpty()) LabTone.WARNING else LabTone.NEUTRAL),
                    LabMetric("Screened Calls", "${history.size}", Icons.Default.History, if (history.isNotEmpty()) LabTone.INFO else LabTone.NEUTRAL),
                ),
            )
        }
        item {
            LabSectionCard(
                title = "Screening Policies",
                headerAction = { TextButton(onClick = { CallScreeningRepository.updateRules { CallScreeningRules() } }) { Text("Reset Defaults") } },
            ) {
                policyOptions.forEachIndexed { index, option ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    LabSwitchRow(title = option.title, subtitle = option.subtitle, checked = option.checked, onCheckedChange = option.onToggle)
                }
                if (rules.blockedPatterns.isNotEmpty()) {
                    LabBanner(title = "Blocked Patterns", message = rules.blockedPatterns.joinToString(", "), tone = LabTone.NEUTRAL)
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "Custom Blacklist",
                icon = Icons.Default.Block,
                initialExpanded = true,
                badge = { LabStatusBadge("${rules.customBlacklist.size}", if (rules.customBlacklist.isNotEmpty()) LabTone.WARNING else LabTone.NEUTRAL) },
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(value = newBlacklistNumber, onValueChange = { newBlacklistNumber = it }, label = "Number to block", placeholder = "e.g. +14155550999", modifier = Modifier.weight(1f))
                    Button(onClick = {
                        if (newBlacklistNumber.isNotBlank()) {
                            CallScreeningRepository.addBlockedNumber(newBlacklistNumber)
                            newBlacklistNumber = ""
                        }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Add", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Block")
                    }
                }
                rules.customBlacklist.forEach { num ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Text(num, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { CallScreeningRepository.removeBlockedNumber(num) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(title = "Test Rule Engine Sandbox", icon = Icons.Default.Security) {
                LabTextField(value = testNumber, onValueChange = { testNumber = it }, label = "Test Phone Number")
                LabTextField(value = testName, onValueChange = { testName = it }, label = "Caller Name (Leave empty to test unknown)")
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Evaluate Decision",
                            onClick = {
                                val decision = CallScreeningRepository.evaluateCall(
                                    handleSchemeSpecificPart = testNumber,
                                    displayName = testName.ifBlank { null },
                                    rules = rules,
                                )
                                simulatedDecision = decision
                                val attachments = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !decision.disallow && rules.showCallComposerAttachments) {
                                    CallScreeningService.CallResponse.CALL_COMPOSER_ATTACHMENT_PICTURE
                                } else {
                                    null
                                }
                                val response = AppCallScreeningService.buildCallResponse(decision, attachments)
                                builtResponseSummary = "CallResponse built (disallow=${response.disallowCall}, reject=${response.rejectCall})"
                            },
                        ),
                        LabAction(
                            label = "Log Event",
                            style = LabActionStyle.OUTLINED,
                            enabled = simulatedDecision != null,
                            onClick = {
                                val simulated = ScreenedCallLogEntry(
                                    handle = testNumber.ifBlank { "Private" },
                                    callerName = testName.ifBlank { null },
                                    isBlocked = simulatedDecision?.disallow ?: false,
                                    isSilenced = simulatedDecision?.silence ?: false,
                                    reason = simulatedDecision?.reason ?: "Manual simulation test",
                                )
                                CallScreeningRepository.recordScreenedCall(simulated)
                                Toast.makeText(context, "Logged to history!", Toast.LENGTH_SHORT).show()
                            },
                        ),
                    ),
                )
                simulatedDecision?.let { DecisionResultBanner(it) }
                builtResponseSummary?.let { LabBanner(message = it, tone = LabTone.INFO) }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Screening Event History (${history.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (history.isNotEmpty()) {
                    IconButton(onClick = { CallScreeningRepository.clearHistory() }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear History")
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item { LabEmptyState(Icons.Default.History, "No Screened Calls Recorded", "Use the sandbox or receive incoming calls to test.") }
        } else {
            items(history, key = { it.id }) { ScreenedHistoryItemCard(it) }
        }
    }
}

/**
 * Banner summarizing the simulated [ScreeningDecision] with status icon, reason, and action flags.
 */
@Composable
private fun DecisionResultBanner(decision: ScreeningDecision) {
    val (tone, icon) = when {
        decision.disallow -> LabTone.ERROR to Icons.Default.PhoneDisabled
        decision.silence -> LabTone.WARNING to Icons.AutoMirrored.Filled.VolumeOff
        else -> LabTone.SUCCESS to Icons.Default.CheckCircle
    }
    LabBanner(
        title = decision.reason,
        message = "Disallow: ${decision.disallow} | Silence: ${decision.silence} | SkipLog: ${decision.skipCallLog} | SkipNotif: ${decision.skipNotification}",
        tone = tone,
        icon = icon,
    )
}

/**
 * Card displaying a past [ScreenedCallLogEntry] with its outcome icon, caller info, reason, and timestamp.
 */
@Composable
private fun ScreenedHistoryItemCard(entry: ScreenedCallLogEntry) {
    val (tone, icon) = when {
        entry.isBlocked -> LabTone.ERROR to Icons.Default.PhoneDisabled
        entry.isSilenced -> LabTone.WARNING to Icons.AutoMirrored.Filled.VolumeOff
        else -> LabTone.SUCCESS to Icons.Default.CheckCircle
    }
    val colors = resolveLabToneColors(tone)

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DroidSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.md),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(24.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (!entry.callerName.isNullOrBlank()) "${entry.callerName} (${entry.handle})" else entry.handle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${entry.reason} • ${entry.verificationStatus} • ${LabFormatters.formatTimestamp(entry.timestamp)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LabStatusBadge(
                text = when {
                    entry.isBlocked -> "Blocked"
                    entry.isSilenced -> "Silenced"
                    else -> "Allowed"
                },
                tone = tone,
            )
        }
    }
}
