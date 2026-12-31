package com.example.droidsample.ui.calling

import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.calling.ActiveVoipCall
import com.example.droidsample.calling.AppConnectionService
import com.example.droidsample.calling.CallRecordingAuditReport
import com.example.droidsample.calling.CallRecordingAuditor
import com.example.droidsample.calling.TelecomManagerHelper
import com.example.droidsample.calling.VoipCallManager
import com.example.droidsample.calling.VoipConnectionDiagnostics
import com.example.droidsample.calling.VoipState
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Self-managed VoIP call simulator displaying Telecom account registration, active call controls, and recording audit.
 */
@Composable
fun VoipCallSimulatorView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activeCall by VoipCallManager.currentCall.collectAsState()
    var isAccountRegistered by remember { mutableStateOf(TelecomManagerHelper.isPhoneAccountRegistered(context)) }
    val auditReport by remember { mutableStateOf(CallRecordingAuditor.performAudit(context)) }

    LaunchedEffect(activeCall?.state) {
        while (activeCall?.state == VoipState.ACTIVE) {
            delay(1000)
            VoipCallManager.incrementDuration()
        }
    }

    LabTabPage(modifier = modifier) {
        activeCall?.let { call ->
            item {
                ActiveCallInterface(
                    call = call,
                    onAnswer = { VoipCallManager.answer() },
                    onReject = { VoipCallManager.reject() },
                    onDisconnect = { VoipCallManager.disconnect() },
                    onHoldToggle = { VoipCallManager.setHold(call.state != VoipState.ON_HOLD) },
                    onMuteToggle = {
                        VoipCallManager.updateAudio(
                            isMuted = !call.isMuted,
                            isSpeaker = call.isSpeakerOn,
                            routeName = call.audioRoute,
                        )
                    },
                    onSpeakerToggle = { VoipCallManager.setSpeakerphone(!call.isSpeakerOn) },
                    onSendDtmf = { VoipCallManager.sendDtmf(it) },
                )
            }
        }

        item {
            LabMetricCard(
                title = "Self-Managed VoIP Overview",
                subtitle = "${AppConnectionService::class.java.simpleName} • Android Telecom",
                metrics = listOf(
                    LabMetric("PhoneAccount", if (isAccountRegistered) "REGISTERED" else "UNREGISTERED", Icons.Default.PhoneInTalk, if (isAccountRegistered) LabTone.SUCCESS else LabTone.ERROR),
                    LabMetric("Call State", activeCall?.state?.name ?: "IDLE", Icons.Default.Call, if (activeCall != null) LabTone.INFO else LabTone.NEUTRAL),
                ),
            )
        }

        item {
            LabSectionCard(
                title = "Telecom PhoneAccount & Simulation",
                subtitle = "Register self-managed PhoneAccount or simulate incoming/outgoing VoIP sessions.",
                badge = { LabStatusBadge(if (isAccountRegistered) "REGISTERED & ENABLED" else "NOT REGISTERED", if (isAccountRegistered) LabTone.SUCCESS else LabTone.ERROR) },
            ) {
                LabActionRow(
                    listOf(
                        if (!isAccountRegistered) {
                            LabAction("Register Account", {
                                TelecomManagerHelper.registerVoipPhoneAccount(context).onSuccess {
                                    isAccountRegistered = true
                                    Toast.makeText(context, "VoIP PhoneAccount Registered!", Toast.LENGTH_SHORT).show()
                                }.onFailure { Toast.makeText(context, "Registration failed: ${it.message}", Toast.LENGTH_SHORT).show() }
                            })
                        } else {
                            LabAction("Unregister Account", {
                                TelecomManagerHelper.unregisterVoipPhoneAccount(context)
                                isAccountRegistered = false
                                Toast.makeText(context, "VoIP PhoneAccount Unregistered", Toast.LENGTH_SHORT).show()
                            }, style = LabActionStyle.OUTLINED)
                        },
                        LabAction("Simulate Incoming", {
                            val testNum = "+1 (555) 010-0199"
                            val testName = "Simulated Incoming Caller"
                            TelecomManagerHelper.simulateIncomingVoipCall(context, testNum, testName).onFailure {
                                VoipCallManager.simulateLocalCall(testNum, testName, incoming = true)
                            }
                        }, Icons.Default.PhoneInTalk, LabActionStyle.FILLED),
                        LabAction("Simulate Outgoing", {
                            val targetNum = "+1 (555) 019-2834"
                            val targetName = "Simulated Outgoing Call"
                            TelecomManagerHelper.startOutgoingVoipCall(context, targetNum, targetName).onFailure {
                                VoipCallManager.simulateLocalCall(targetNum, targetName, incoming = false)
                            }
                        }, Icons.Default.Call, LabActionStyle.TONAL),
                    ),
                )
            }
        }

        item { VoipConnectionDiagnosticsCard(activeCall = activeCall) }
        item { CallRecordingAuditorCard(auditReport) }
    }
}

/**
 * Displays [VoipConnectionDiagnostics] for the active [VoipConnection] and provides controls
 * for caller display name updates, VoIP audio mode, custom events, and local connection testing.
 */
@Composable
private fun VoipConnectionDiagnosticsCard(activeCall: ActiveVoipCall?) {
    val context = LocalContext.current
    var voipAudioMode by remember { mutableStateOf(true) }
    var diagnostics by remember(activeCall) { mutableStateOf<VoipConnectionDiagnostics?>(VoipCallManager.getActiveConnectionDiagnostics()) }
    var eventStatus by remember { mutableStateOf<String?>(null) }

    LabCollapsibleSection(
        title = "VoipConnection Diagnostics",
        icon = Icons.Default.Info,
        initialExpanded = activeCall != null,
        badge = { LabStatusBadge(diagnostics?.stateString ?: "Unbound", if (diagnostics != null) LabTone.INFO else LabTone.NEUTRAL) },
    ) {
        val diag = diagnostics
        if (diag != null) {
            val rows = buildList {
                add("State" to "${diag.stateString} (${diag.state})")
                add("VoIP Audio" to diag.audioModeIsVoip.toString())
                add("Ringback Requested" to diag.isRingbackRequested.toString())
                add("Capabilities" to diag.capabilitiesString)
                add("Properties" to diag.propertiesString)
                add("Disconnect Cause" to (diag.disconnectCauseDescription ?: "None"))
                diag.callerDisplayName?.let {
                    add("Caller Display" to "$it (Addr=${diag.addressPresentation}, Name=${diag.callerDisplayNamePresentation})")
                }
                diag.statusHintsLabel?.let { add("StatusHints" to it) }
                if (diag.supportedAudioCodecs.isNotEmpty()) {
                    add("Codecs (API 30+)" to diag.supportedAudioCodecs.take(6).joinToString())
                }
            }
            LabKeyValueList(items = rows, monospace = true)
        } else {
            LabBanner(
                "No live Telecom VoipConnection is currently bound. Start a simulated or Telecom VoIP call above to inspect live connection state.",
                tone = LabTone.NEUTRAL,
            )
        }

        eventStatus?.let { LabBanner(message = it, title = "Connection Event", tone = LabTone.INFO) }

        LabSwitchRow(
            title = "VoIP Audio Mode",
            subtitle = "Route active Telecom connection through VoIP audio pipeline",
            checked = voipAudioMode,
            enabled = activeCall != null,
            onCheckedChange = { enabled ->
                voipAudioMode = enabled
                VoipCallManager.setVoipAudioMode(enabled)
                diagnostics = VoipCallManager.getActiveConnectionDiagnostics()
            },
        )

        if (activeCall != null) {
            LabQuickActions(
                "Update Caller Name" to {
                    VoipCallManager.updateCallerDisplayName(name = "Verified VoIP Agent", presentation = TelecomManager.PRESENTATION_ALLOWED)
                    diagnostics = VoipCallManager.getActiveConnectionDiagnostics()
                    eventStatus = "Updated caller display name to 'Verified VoIP Agent'"
                },
                "Send Quality Ping" to {
                    VoipCallManager.sendCustomEvent(event = "EVENT_QUALITY_PING", extras = Bundle().apply { putInt("rtt_ms", 24) })
                    eventStatus = "Dispatched EVENT_QUALITY_PING (rtt_ms=24)"
                    Toast.makeText(context, "Sent custom connection event", Toast.LENGTH_SHORT).show()
                },
                "Refresh State" to {
                    diagnostics = VoipCallManager.getActiveConnectionDiagnostics()
                },
                style = LabActionStyle.TONAL,
            )
        }
    }
}

/**
 * In-call UI card for an [ActiveVoipCall] with answer/reject, mute, hold, speakerphone, DTMF, and disconnect controls.
 */
@Composable
private fun ActiveCallInterface(
    call: ActiveVoipCall,
    onAnswer: () -> Unit,
    onReject: () -> Unit,
    onDisconnect: () -> Unit,
    onHoldToggle: () -> Unit,
    onMuteToggle: () -> Unit,
    onSpeakerToggle: () -> Unit,
    onSendDtmf: (Char) -> Unit,
) {
    val droid = MaterialTheme.droidColors
    val stateText = when (call.state) {
        VoipState.INITIALIZING -> "Initializing..."
        VoipState.RINGING -> "Incoming Call..."
        VoipState.DIALING -> "Dialing..."
        VoipState.ACTIVE -> String.format(Locale.US, "%02d:%02d", call.durationSeconds / 60, call.durationSeconds % 60)
        VoipState.ON_HOLD -> "Call On Hold"
        VoipState.DISCONNECTED -> call.disconnectReason ?: "Call Ended"
    }

    LabSectionCard(
        title = call.displayName,
        subtitle = call.phoneNumber,
        icon = Icons.Default.Call,
        tone = if (call.state == VoipState.ACTIVE) LabTone.SUCCESS else LabTone.PRIMARY,
        badge = { LabStatusBadge(stateText, if (call.state == VoipState.ACTIVE) LabTone.SUCCESS else LabTone.INFO) },
    ) {
        LabKeyValueList(
            "Call ID" to call.callId,
            "Direction" to if (call.isIncoming) "Incoming" else "Outgoing",
            "Audio Route" to "${call.audioRoute}${if (call.isMuted) " (Muted)" else ""}",
            monospace = true,
        )
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (call.dtmfTones.isNotEmpty()) {
                Text("DTMF Dialed: ${call.dtmfTones}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (call.state == VoipState.RINGING) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Button(onClick = onReject, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), shape = CircleShape, modifier = Modifier.size(64.dp)) {
                        Icon(Icons.Default.CallEnd, contentDescription = "Decline")
                    }
                    Button(onClick = onAnswer, colors = ButtonDefaults.buttonColors(containerColor = droid.success, contentColor = droid.onSuccess), shape = CircleShape, modifier = Modifier.size(64.dp)) {
                        Icon(Icons.Default.Call, contentDescription = "Answer")
                    }
                }
            } else if (call.state == VoipState.ACTIVE || call.state == VoipState.ON_HOLD || call.state == VoipState.DIALING) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMuteToggle) {
                        Icon(
                            if (call.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (call.isMuted) "Unmute" else "Mute",
                            tint = if (call.isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onSpeakerToggle) {
                        Icon(if (call.isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeDown, "Speaker", tint = if (call.isSpeakerOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onHoldToggle) {
                        Icon(if (call.state == VoipState.ON_HOLD) Icons.Default.PlayArrow else Icons.Default.Pause, "Hold", tint = if (call.state == VoipState.ON_HOLD) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    Button(onClick = onDisconnect, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), shape = CircleShape, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Default.CallEnd, contentDescription = "Hang Up")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    listOf('1', '2', '3', '4', '5', '#').forEach { digit ->
                        Surface(
                            modifier = Modifier.padding(horizontal = 4.dp).size(36.dp).clip(CircleShape).clickable { onSendDtmf(digit) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(digit.toString(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Card presenting the [CallRecordingAuditReport] on cellular call recording capabilities and recommended architecture.
 */
@Composable
private fun CallRecordingAuditorCard(audit: CallRecordingAuditReport) {
    LabCollapsibleSection(
        title = "Cellular Call Recording Security Audit",
        icon = Icons.Default.Info,
        initialExpanded = true,
        badge = { LabStatusBadge(if (audit.canRecordCellularCalls) "Permitted" else "Restricted", if (audit.canRecordCellularCalls) LabTone.SUCCESS else LabTone.ERROR) },
    ) {
        LabBanner(message = audit.summaryMessage, tone = if (audit.canRecordCellularCalls) LabTone.SUCCESS else LabTone.ERROR)
        LabKeyValueRow("Android SDK", "API ${audit.androidSdkVersion}", monospace = true)
        LabBooleanRow("CAPTURE_AUDIO_OUTPUT", audit.hasCaptureAudioOutputPermission, trueLabel = "Granted", falseLabel = "Denied")
        LabBooleanRow("VOICE_CALL Restricted", audit.isVoiceCallSourceRestricted, trueLabel = "Restricted", falseLabel = "Unrestricted")
        LabBooleanRow("Accessibility Workaround", audit.accessibilityWorkaroundAllowed, trueLabel = "Allowed", falseLabel = "Blocked")
        LabBooleanRow("VoIP Session Recording", audit.canRecordVoipSession, trueLabel = "Supported", falseLabel = "Unsupported")
        audit.technicalDetails.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        LabBanner(title = "Architectural Recommendation", message = audit.recommendedArchitecture, tone = LabTone.INFO)
    }
}
