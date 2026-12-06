package com.example.droidsample.ui.calling

import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.telecom.ConnectionRequest
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.calling.ActiveVoipCall
import com.example.droidsample.calling.AppConference
import com.example.droidsample.calling.AppConnectionService
import com.example.droidsample.calling.CallRecordingAuditReport
import com.example.droidsample.calling.CallRecordingAuditor
import com.example.droidsample.calling.TelecomManagerHelper
import com.example.droidsample.calling.VoipCallManager
import com.example.droidsample.calling.VoipConnection
import com.example.droidsample.calling.VoipConnectionDiagnostics
import com.example.droidsample.calling.VoipState
import kotlinx.coroutines.delay

/**
 * Self-managed VoIP call simulator displaying Telecom account registration, active call controls, and recording audit.
 */
@Composable
fun VoipCallSimulatorView(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeCall by VoipCallManager.currentCall.collectAsState()

    var isAccountRegistered by remember {
        mutableStateOf(TelecomManagerHelper.isPhoneAccountRegistered(context))
    }

    var auditReport by remember {
        mutableStateOf(CallRecordingAuditor.performAudit(context))
    }

    // Timer loop for active call duration
    LaunchedEffect(activeCall?.state) {
        while (activeCall?.state == VoipState.ACTIVE) {
            delay(1000)
            VoipCallManager.incrementDuration()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Active Call Banner or In-Call Interface
        if (activeCall != null) {
            item {
                ActiveCallInterface(
                    call = activeCall!!,
                    onAnswer = { VoipCallManager.answer() },
                    onReject = { VoipCallManager.reject() },
                    onDisconnect = { VoipCallManager.disconnect() },
                    onHoldToggle = {
                        val isHold = activeCall!!.state == VoipState.ON_HOLD
                        VoipCallManager.setHold(!isHold)
                    },
                    onSpeakerToggle = {
                        VoipCallManager.setSpeakerphone(!activeCall!!.isSpeakerOn)
                    },
                    onSendDtmf = { VoipCallManager.sendDtmf(it) }
                )
            }
        }

        // Telecom PhoneAccount Registration Section
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Telecom PhoneAccount Configuration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Self-Managed PhoneAccount registers ${AppConnectionService::class.java.simpleName} with Android Telecom.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAccountRegistered) "Status: REGISTERED & ENABLED" else "Status: NOT REGISTERED",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isAccountRegistered) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isAccountRegistered) {
                                Button(
                                    onClick = {
                                        TelecomManagerHelper.registerVoipPhoneAccount(context).onSuccess {
                                            isAccountRegistered = true
                                            Toast.makeText(context, "VoIP PhoneAccount Registered!", Toast.LENGTH_SHORT).show()
                                        }.onFailure {
                                            Toast.makeText(context, "Registration failed: ${it.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Register")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        TelecomManagerHelper.unregisterVoipPhoneAccount(context)
                                        isAccountRegistered = false
                                        Toast.makeText(context, "VoIP PhoneAccount Unregistered", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Text("Unregister")
                                }
                            }
                        }
                    }
                }
            }
        }

        // VoIP Simulation Launcher
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Simulate VoIP Connections",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Incoming VoIP Simulation
                        Button(
                            onClick = {
                                val testNum = "+1 (800) 424-9355"
                                val testName = "Apollo Central Dispatch"
                                TelecomManagerHelper.simulateIncomingVoipCall(context, testNum, testName).onFailure {
                                    // Fallback to local simulator if telecom permissions or simulator is restricted
                                    VoipCallManager.simulateLocalCall(testNum, testName, incoming = true)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PhoneInTalk, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Incoming Call")
                        }

                        // Outgoing VoIP Simulation
                        FilledTonalButton(
                            onClick = {
                                val targetNum = "+1 (555) 019-2834"
                                val targetName = "Client Operations"
                                TelecomManagerHelper.startOutgoingVoipCall(context, targetNum, targetName).onFailure {
                                    VoipCallManager.simulateLocalCall(targetNum, targetName, incoming = false)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Outgoing Call")
                        }
                    }
                }
            }
        }

        // VoIP Connection Diagnostics & Controls
        item {
            VoipConnectionDiagnosticsCard(activeCall = activeCall)
        }

        // Audio & Call Recording Auditor Section
        item {
            CallRecordingAuditorCard(auditReport)
        }
    }
}

/**
 * Displays [VoipConnectionDiagnostics] for the active [VoipConnection] and provides controls
 * for caller display name updates, VoIP audio mode, custom events, and local connection testing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoipConnectionDiagnosticsCard(activeCall: ActiveVoipCall?) {
    val context = LocalContext.current
    var voipAudioMode by remember { mutableStateOf(true) }
    var diagnostics by remember(activeCall) {
        mutableStateOf<VoipConnectionDiagnostics?>(VoipCallManager.getActiveConnectionDiagnostics())
    }
    var localSummary by remember { mutableStateOf<String?>(null) }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "VoipConnection Diagnostics",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (diagnostics != null) {
                val diag = diagnostics!!
                Text(
                    text = "State: ${diag.stateString} (${diag.state}) • VoIP Audio: ${diag.audioModeIsVoip}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Capabilities: ${diag.capabilitiesString}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Properties: ${diag.propertiesString}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                diag.callerDisplayName?.let {
                    Text(
                        text = "Caller Display: $it (AddrPres=${diag.addressPresentation}, NamePres=${diag.callerDisplayNamePresentation})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                diag.statusHintsLabel?.let { hint ->
                    Text(
                        text = "StatusHints: $hint",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (diag.supportedAudioCodecs.isNotEmpty()) {
                    Text(
                        text = "Codecs (API 30+): ${diag.supportedAudioCodecs.take(6).joinToString()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = "No live Telecom VoipConnection bound. Use 'Inspect Local Connection' to test.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            localSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("VoIP Audio Mode", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = voipAudioMode,
                    onCheckedChange = { enabled ->
                        voipAudioMode = enabled
                        VoipCallManager.setVoipAudioMode(enabled)
                        diagnostics = VoipCallManager.getActiveConnectionDiagnostics()
                    }
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(
                    onClick = {
                        VoipCallManager.updateCallerDisplayName(
                            name = "Verified VoIP Agent",
                            presentation = TelecomManager.PRESENTATION_ALLOWED
                        )
                        diagnostics = VoipCallManager.getActiveConnectionDiagnostics()
                    },
                    label = { Text("Update Caller Name") }
                )
                AssistChip(
                    onClick = {
                        VoipCallManager.sendCustomEvent(
                            event = "EVENT_QUALITY_PING",
                            extras = Bundle().apply { putInt("rtt_ms", 24) }
                        )
                        Toast.makeText(context, "Sent custom connection event", Toast.LENGTH_SHORT).show()
                    },
                    label = { Text("Send Custom Event") }
                )
                AssistChip(
                    onClick = {
                        val muted = !(activeCall?.isMuted ?: false)
                        VoipCallManager.updateAudio(
                            isMuted = muted,
                            isSpeaker = activeCall?.isSpeakerOn ?: false,
                            routeName = activeCall?.audioRoute ?: "EARPIECE"
                        )
                        VoipCallManager.appendDtmf('#')
                    },
                    label = { Text("Sync Audio & #") }
                )
                AssistChip(
                    onClick = {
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
                    label = { Text("Inspect Local Connection") }
                )
                AssistChip(
                    onClick = {
                        localSummary = VoipCallManager.createCanceledConnectionSample()
                    },
                    label = { Text("Test Canceled Connection") }
                )
                AssistChip(
                    onClick = {
                        val handle = PhoneAccountHandle(
                            ComponentName(context, AppConnectionService::class.java),
                            "droidsample_voip_account"
                        )
                        val conf = AppConference(handle)
                        val conn = VoipConnection()
                        val attached = conf.attachConnection(conn)
                        conf.emitConferenceEvent("EVENT_CONF_PROBE", Bundle().apply { putString("temp_probe", "1") })
                        conf.detachConnection(conn)
                        val service = AppConnectionService()
                        val confCount = runCatching { service.registerLocalConference(handle) }.getOrDefault(0)
                        val connCount = runCatching { service.registerExistingVoipConnection(handle, conn) }.getOrDefault(0)
                        val req = ConnectionRequest(handle, Uri.parse("tel:+15550101234"), Bundle())
                        runCatching { service.mergeRemoteConnections(handle, req, req) }
                        runCatching { service.releaseServiceFocus() }
                        localSummary = "Conference attached=$attached • confs=$confCount • conns=$connCount"
                    },
                    label = { Text("Test Conference & Service") }
                )
                AssistChip(
                    onClick = {
                        val conn = VoipConnection()
                        val rttMsg = conn.triggerRttInitiationResult(success = true)
                        val videoMsg = conn.inspectAndBindVideoProvider(null)
                        localSummary = "$rttMsg • $videoMsg"
                    },
                    label = { Text("Test RTT & VideoProvider") }
                )
            }
        }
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
    onSendDtmf: (Char) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = call.displayName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = call.phoneNumber,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )

            Spacer(modifier = Modifier.height(4.dp))

            val stateText = when (call.state) {
                VoipState.INITIALIZING -> "Initializing..."
                VoipState.RINGING -> "Incoming Call..."
                VoipState.DIALING -> "Dialing..."
                VoipState.ACTIVE -> {
                    val minutes = call.durationSeconds / 60
                    val seconds = call.durationSeconds % 60
                    String.format("%02d:%02d", minutes, seconds)
                }
                VoipState.ON_HOLD -> "Call On Hold"
                VoipState.DISCONNECTED -> call.disconnectReason ?: "Call Ended"
            }

            Text(
                text = stateText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (call.state == VoipState.ACTIVE) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
            )

            if (call.dtmfTones.isNotEmpty()) {
                Text(
                    text = "DTMF Dialed: ${call.dtmfTones}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Control Buttons
            if (call.state == VoipState.RINGING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(
                        onClick = onReject,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = CircleShape,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "Decline")
                    }

                    Button(
                        onClick = onAnswer,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                        shape = CircleShape,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Answer")
                    }
                }
            } else if (call.state == VoipState.ACTIVE || call.state == VoipState.ON_HOLD || call.state == VoipState.DIALING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Speakerphone Toggle
                    IconButton(onClick = onSpeakerToggle) {
                        Icon(
                            imageVector = if (call.isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeDown,
                            contentDescription = "Speaker",
                            tint = if (call.isSpeakerOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    }

                    // Hold / Resume
                    IconButton(onClick = onHoldToggle) {
                        Icon(
                            imageVector = if (call.state == VoipState.ON_HOLD) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = "Hold",
                            tint = if (call.state == VoipState.ON_HOLD) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }

                    // End Call
                    Button(
                        onClick = onDisconnect,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = CircleShape,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "Hang Up")
                    }
                }

                // In-Call DTMF Pad
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    listOf('1', '2', '3', '4', '5', '#').forEach { digit ->
                        Surface(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { onSendDtmf(digit) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = digit.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Cellular Call Recording Security Audit",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = audit.summaryMessage,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (audit.canRecordCellularCalls) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
            )

            Spacer(modifier = Modifier.height(8.dp))

            audit.technicalDetails.forEach { detail ->
                Text(
                    text = "• $detail",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Architectural Recommendation:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = audit.recommendedArchitecture,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}
