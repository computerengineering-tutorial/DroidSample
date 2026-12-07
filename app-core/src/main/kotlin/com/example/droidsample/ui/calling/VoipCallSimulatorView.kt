package com.example.droidsample.ui.calling

import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.telecom.ConnectionRequest
import android.telecom.PhoneAccountHandle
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
import com.example.droidsample.calling.AppConference
import com.example.droidsample.calling.AppConnectionService
import com.example.droidsample.calling.CallRecordingAuditReport
import com.example.droidsample.calling.CallRecordingAuditor
import com.example.droidsample.calling.ConferenceDiagnostics
import com.example.droidsample.calling.TelecomManagerHelper
import com.example.droidsample.calling.VoipCallManager
import com.example.droidsample.calling.VoipConnection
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
                        LabAction("Incoming Call", {
                            val testNum = "+1 (800) 424-9355"
                            val testName = "Apollo Central Dispatch"
                            TelecomManagerHelper.simulateIncomingVoipCall(context, testNum, testName).onFailure {
                                VoipCallManager.simulateLocalCall(testNum, testName, incoming = true)
                            }
                        }, Icons.Default.PhoneInTalk, LabActionStyle.FILLED),
                        LabAction("Outgoing Call", {
                            val targetNum = "+1 (555) 019-2834"
                            val targetName = "Client Operations"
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
    var conferenceDiagnostics by remember { mutableStateOf<ConferenceDiagnostics?>(null) }
    var localSummary by remember { mutableStateOf<String?>(null) }

    LabCollapsibleSection(
        title = "VoipConnection Diagnostics",
        icon = Icons.Default.Info,
        initialExpanded = true,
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
            LabBanner("No live Telecom VoipConnection bound. Use 'Inspect Local Connection' to test.", tone = LabTone.NEUTRAL)
        }

        localSummary?.let { LabBanner(message = it, title = "Connection Probe", tone = LabTone.INFO) }

        conferenceDiagnostics?.let { confDiag ->
            LabKeyValueList(
                items = listOf(
                    "Conference State" to confDiag.stateLabel,
                    "Connections / Confable" to "${confDiag.connectionCount} / ${confDiag.conferenceableCount}",
                    "Properties Mask" to "0x${confDiag.connectionProperties.toString(16)}",
                    "Connect Time" to LabFormatters.formatTimestamp(confDiag.connectionTimeMillis, withDate = true),
                    "Elapsed Realtime" to LabFormatters.formatDurationMs(confDiag.startElapsedRealtimeMillis),
                    "Audio Route" to (confDiag.audioRouteLabel ?: "Default"),
                    "Status Hints" to (confDiag.statusHintsLabel ?: "None"),
                ),
                monospace = true,
            )
            LabBooleanRow(
                label = "Conference Ringback",
                enabled = confDiag.isRingbackRequested,
                trueLabel = "Requested",
                falseLabel = "Idle",
            )
        }

        LabSwitchRow(
            title = "VoIP Audio Mode",
            checked = voipAudioMode,
            onCheckedChange = { enabled ->
                voipAudioMode = enabled
                VoipCallManager.setVoipAudioMode(enabled)
                diagnostics = VoipCallManager.getActiveConnectionDiagnostics()
            },
        )

        LabQuickActions(
            "Update Caller Name" to {
                VoipCallManager.updateCallerDisplayName(name = "Verified VoIP Agent", presentation = TelecomManager.PRESENTATION_ALLOWED)
                diagnostics = VoipCallManager.getActiveConnectionDiagnostics()
            },
            "Send Custom Event" to {
                VoipCallManager.sendCustomEvent(event = "EVENT_QUALITY_PING", extras = Bundle().apply { putInt("rtt_ms", 24) })
                Toast.makeText(context, "Sent custom connection event", Toast.LENGTH_SHORT).show()
            },
            "Sync Audio & #" to {
                val muted = !(activeCall?.isMuted ?: false)
                VoipCallManager.updateAudio(isMuted = muted, isSpeaker = activeCall?.isSpeakerOn ?: false, routeName = activeCall?.audioRoute ?: "EARPIECE")
                VoipCallManager.appendDtmf('#')
            },
            "Inspect Local Connection" to {
                val conn = VoipConnection().apply {
                    updateCallerDisplayName("Sandbox VoIP Peer", TelecomManager.PRESENTATION_ALLOWED)
                    applyStatusHintsAndExtras("HD VoIP Session", Bundle().apply { putString("codec", "EVS_WB") })
                }
                VoipCallManager.registerConnection(conn, incoming = false, number = "1001", name = "Sandbox VoIP Peer")
                VoipCallManager.updateCallState(VoipState.ACTIVE, null)
                val snap = conn.toDiagnostics()
                diagnostics = VoipCallManager.getActiveConnectionDiagnostics() ?: snap
                localSummary = "State=${conn.describeState()} | Caps=${conn.describeCapabilities()} | Props=${conn.describeProperties()}"
                VoipCallManager.unregisterConnection()
            },
            "Test Canceled Connection" to { localSummary = VoipCallManager.createCanceledConnectionSample() },
            "Test Conference & Service" to {
                val handle = PhoneAccountHandle(ComponentName(context, AppConnectionService::class.java), "droidsample_voip_account")
                val conf = AppConference(handle)
                val conn = VoipConnection()
                val attached = conf.attachConnection(conn)
                conf.emitConferenceEvent("EVENT_CONF_PROBE", Bundle().apply { putString("temp_probe", "1") })
                conferenceDiagnostics = conf.toDiagnostics()
                conf.detachConnection(conn)
                val service = AppConnectionService()
                val confCount = runCatching { service.registerLocalConference(handle) }.getOrDefault(0)
                val connCount = runCatching { service.registerExistingVoipConnection(handle, conn) }.getOrDefault(0)
                val req = ConnectionRequest(handle, Uri.parse("tel:+15550101234"), Bundle())
                runCatching { service.mergeRemoteConnections(handle, req, req) }
                runCatching { service.releaseServiceFocus() }
                localSummary = "Conference attached=$attached • confs=$confCount • conns=$connCount"
            },
            "Test RTT & VideoProvider" to {
                val conn = VoipConnection()
                localSummary = "${conn.triggerRttInitiationResult(success = true)} • ${conn.inspectAndBindVideoProvider(null)}"
            },
            style = LabActionStyle.TONAL,
        )
    }
}

/**
 * In-call UI card for an [ActiveVoipCall] with answer/reject, hold, speakerphone, DTMF, and disconnect controls.
 */
@Composable
private fun ActiveCallInterface(
    call: ActiveVoipCall,
    onAnswer: () -> Unit,
    onReject: () -> Unit,
    onDisconnect: () -> Unit,
    onHoldToggle: () -> Unit,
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
