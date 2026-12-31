package com.example.droidsample.ui.calling

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.droidsample.calling.AppInCallService
import com.example.droidsample.calling.CallState
import com.example.droidsample.calling.CallStateInfo
import com.example.droidsample.calling.CallStateMonitor
import com.example.droidsample.calling.CallTriggerHelper
import com.example.droidsample.calling.CurrentInCallInfo
import com.example.droidsample.calling.InCallActivity
import com.example.droidsample.calling.InCallManager
import com.example.droidsample.calling.InCallScreen
import com.example.droidsample.calling.InCallSessionState
import com.example.droidsample.calling.TelecomManagerHelper
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.flowOf

/** Mapping of dialpad characters to Android [ToneGenerator] DTMF tone constants. */
private val DTMF_TONES = mapOf(
    '1' to ToneGenerator.TONE_DTMF_1, '2' to ToneGenerator.TONE_DTMF_2, '3' to ToneGenerator.TONE_DTMF_3,
    '4' to ToneGenerator.TONE_DTMF_4, '5' to ToneGenerator.TONE_DTMF_5, '6' to ToneGenerator.TONE_DTMF_6,
    '7' to ToneGenerator.TONE_DTMF_7, '8' to ToneGenerator.TONE_DTMF_8, '9' to ToneGenerator.TONE_DTMF_9,
    '0' to ToneGenerator.TONE_DTMF_0, '*' to ToneGenerator.TONE_DTMF_S, '#' to ToneGenerator.TONE_DTMF_P,
)

/**
 * Interactive phone dialer with DTMF tone playback, live call-state monitoring, and dial/direct-call actions.
 */
@Composable
fun PhoneDialerView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var inputNumber by remember { mutableStateOf("") }

    val callStateMonitor = remember { CallStateMonitor(context) }
    val callStateInfo by remember {
        if (callStateMonitor.hasPhoneStatePermission()) {
            callStateMonitor.observeCallState()
        } else {
            flowOf(CallStateInfo(CallState.Idle, 0, "Phone state monitoring requires permission"))
        }
    }.collectAsState(initial = CallStateInfo(CallState.Idle, 0, "Idle"))

    var toneGenerator by remember { mutableStateOf<ToneGenerator?>(null) }
    DisposableEffect(Unit) {
        runCatching { toneGenerator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70) }
        onDispose {
            toneGenerator?.release()
            toneGenerator = null
        }
    }

    val playDtmfTone: (Char) -> Unit = { digit ->
        runCatching { toneGenerator?.startTone(DTMF_TONES[digit] ?: ToneGenerator.TONE_PROP_BEEP, 120) }
    }

    var isDefaultDialer by remember { mutableStateOf(TelecomManagerHelper.isDefaultDialer(context)) }
    val defaultDialerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefaultDialer = TelecomManagerHelper.isDefaultDialer(context)
        if (isDefaultDialer) {
            Toast.makeText(context, "App set as Default Phone App! Custom in-call screen active.", Toast.LENGTH_SHORT).show()
        }
    }

    var pendingCallAction by remember { mutableStateOf<String?>(null) }

    val callPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingCallAction
        pendingCallAction = null
        if (granted && inputNumber.isNotBlank()) {
            when (action) {
                "telecom" -> {
                    val accountHandle = TelecomManagerHelper.getDefaultOutgoingPhoneAccount(context)
                    CallTriggerHelper.placeTelecomCall(context, inputNumber, accountHandle).onFailure {
                        Toast.makeText(context, "Telecom placeCall failed: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> CallTriggerHelper.makeDirectCall(context, inputNumber).onFailure {
                    Toast.makeText(context, "Error placing direct call: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        } else if (!granted) {
            Toast.makeText(context, "CALL_PHONE permission is required for direct calling", Toast.LENGTH_LONG).show()
        }
    }

    val hasCallLogPerm = remember(callStateInfo) { callStateMonitor.hasCallLogPermission() }
    val inCallInfo: CurrentInCallInfo? by InCallManager.currentCall.collectAsState()
    var showEmbeddedInCallPreview by remember { mutableStateOf(false) }

    val dialpadRows = remember {
        listOf(
            listOf("1" to "", "2" to "ABC", "3" to "DEF"),
            listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
            listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
            listOf("*" to "", "0" to "+", "#" to ""),
        )
    }

    LabScrollPage(modifier = modifier) {
        LabSectionCard(
            title = if (isDefaultDialer) "Default Phone App (Active)" else "Default Phone App Needed",
            subtitle = if (isDefaultDialer) {
                "All incoming & outgoing cellular calls display this app's custom in-call screen."
            } else {
                "Without setting this app as Default Phone App, Android delegates the in-call screen to the system dialer."
            },
            icon = if (isDefaultDialer) Icons.Default.CheckCircle else Icons.Default.Warning,
            tone = if (isDefaultDialer) LabTone.SUCCESS else LabTone.WARNING,
            badge = { LabStatusBadge(if (isDefaultDialer) "Active" else "Not Set", if (isDefaultDialer) LabTone.SUCCESS else LabTone.WARNING) },
        ) {
            val actions = buildList {
                if (!isDefaultDialer) {
                    add(
                        LabAction("Set Default", {
                            val intent = TelecomManagerHelper.createDefaultDialerIntent(context)
                            if (intent != null) defaultDialerLauncher.launch(intent)
                            else Toast.makeText(context, "RoleManager unavailable on this device", Toast.LENGTH_SHORT).show()
                        }),
                    )
                }
                add(
                    LabAction(
                        label = "Preview Custom In-Call Screen",
                        icon = Icons.Default.PhoneInTalk,
                        style = LabActionStyle.OUTLINED,
                        onClick = {
                            InCallManager.startSimulatedCall(context, inputNumber.ifBlank { "+1 (555) 019-2834" }, "Test In-Call Display", false)
                        },
                    ),
                )
            }
            LabActionRow(actions)
        }

        val currentState = callStateInfo.state
        val lineStateItems = buildList {
            add("Line State" to callStateInfo.description)
            add("Raw State Code" to callStateInfo.rawStateInt.toString())
            add("Observed At" to LabFormatters.formatTimestamp(callStateInfo.timestamp))
            if (currentState is CallState.Ringing) {
                add("Incoming Number" to (currentState.incomingNumber ?: "Unknown / Private"))
            }
            add("Call Log Permission" to if (hasCallLogPerm) "Granted" else "Missing")
        }
        LabInfoSection(
            title = "Device Line State",
            *lineStateItems.toTypedArray(),
            icon = Icons.Default.PhoneInTalk,
            tone = when (currentState) {
                is CallState.Idle -> LabTone.PRIMARY
                is CallState.Ringing -> LabTone.ERROR
                is CallState.Offhook -> LabTone.WARNING
            },
            badge = {
                LabStatusBadge(
                    text = currentState::class.simpleName ?: "Idle",
                    tone = when (currentState) {
                        is CallState.Idle -> LabTone.SUCCESS
                        is CallState.Ringing -> LabTone.ERROR
                        is CallState.Offhook -> LabTone.INFO
                    },
                )
            },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(DroidSpacing.cardCorner))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = DroidSpacing.lg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = inputNumber.ifEmpty { "Enter phone number" },
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = if (inputNumber.length > 12) 22.sp else 28.sp),
                color = if (inputNumber.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (inputNumber.isNotEmpty()) {
                IconButton(onClick = { inputNumber = inputNumber.dropLast(1) }, modifier = Modifier.align(Alignment.CenterEnd)) {
                    Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        if (inputNumber.isNotBlank()) {
            Text(
                text = "URI: ${CallTriggerHelper.createTelUri(inputNumber)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
            dialpadRows.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { (digit, letters) ->
                        DialpadButton(
                            digit = digit,
                            letters = letters,
                            onClick = {
                                playDtmfTone(digit.first())
                                inputNumber += digit
                            },
                            onLongClick = {
                                if (digit == "0") {
                                    playDtmfTone('+')
                                    inputNumber += "+"
                                }
                            },
                        )
                    }
                }
            }
        }

        LabActionRow(
            listOf(
                LabAction("Open Dialer", {
                    if (inputNumber.isBlank()) Toast.makeText(context, "Please enter a phone number first", Toast.LENGTH_SHORT).show()
                    else CallTriggerHelper.openDialer(context, inputNumber).onFailure { Toast.makeText(context, "Could not open dialer: ${it.message}", Toast.LENGTH_SHORT).show() }
                }, Icons.Default.Dialpad, LabActionStyle.TONAL),
                LabAction("Direct Call", {
                    when {
                        inputNumber.isBlank() -> Toast.makeText(context, "Please enter a phone number first", Toast.LENGTH_SHORT).show()
                        CallTriggerHelper.hasCallPhonePermission(context) -> CallTriggerHelper.makeDirectCall(context, inputNumber).onFailure {
                            Toast.makeText(context, "Call failed: ${it.message}", Toast.LENGTH_SHORT).show()
                        }
                        else -> {
                            pendingCallAction = "direct"
                            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                        }
                    }
                }, Icons.Default.Call, LabActionStyle.FILLED),
                LabAction("Telecom Call", {
                    when {
                        inputNumber.isBlank() -> Toast.makeText(context, "Please enter a phone number first", Toast.LENGTH_SHORT).show()
                        CallTriggerHelper.hasCallPhonePermission(context) -> {
                            val accountHandle = TelecomManagerHelper.getDefaultOutgoingPhoneAccount(context)
                            CallTriggerHelper.placeTelecomCall(context, inputNumber, accountHandle).onFailure {
                                Toast.makeText(context, "Telecom placeCall failed: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                        else -> {
                            pendingCallAction = "telecom"
                            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                        }
                    }
                }, Icons.Default.PhoneInTalk, LabActionStyle.OUTLINED),
            ),
        )

        InCallSessionCard(
            callInfo = inCallInfo,
            onPreviewDialog = {
                if (inCallInfo == null) {
                    InCallManager.startSimulatedCall(context, inputNumber.ifBlank { "+1 (555) 019-2834" }, "Embedded In-Call Preview", true)
                }
                showEmbeddedInCallPreview = true
            },
            onLaunchActivity = {
                val intent = Intent(context, InCallActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { context.startActivity(intent) }
                    .onFailure { Toast.makeText(context, "Unable to open InCallActivity: ${it.message}", Toast.LENGTH_SHORT).show() }
            },
        )

        TelecomDiagnosticsCard(numberToCheck = inputNumber)
    }

    if (showEmbeddedInCallPreview) {
        Dialog(onDismissRequest = { showEmbeddedInCallPreview = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            InCallScreen(onFinish = { showEmbeddedInCallPreview = false })
        }
    }
}

/**
 * Displays live [InCallManager] session state ([CurrentInCallInfo], [InCallSessionState])
 * and interactive call controls for [AppInCallService] / [InCallActivity] testing.
 */
@Composable
private fun InCallSessionCard(
    callInfo: CurrentInCallInfo?,
    onPreviewDialog: () -> Unit,
    onLaunchActivity: () -> Unit,
) {
    val stateLabel = callInfo?.state?.name ?: InCallSessionState.IDLE.name

    LabSectionCard(
        title = "In-Call Session (${AppInCallService::class.java.simpleName})",
        subtitle = if (callInfo != null) {
            "${callInfo.displayName} (${callInfo.number}) • $stateLabel • Muted=${callInfo.isMuted}"
        } else {
            "No active system or simulated call"
        },
        icon = Icons.Default.PhoneInTalk,
        badge = { LabStatusBadge(stateLabel, if (callInfo != null) LabTone.INFO else LabTone.NEUTRAL) },
    ) {
        if (callInfo != null) {
            LabKeyValueRow("Call ID", callInfo.callId, monospace = true)
            LabQuickActions(
                "Answer" to { InCallManager.answerCall() },
                "Reject" to { InCallManager.rejectCall() },
                "Hold/Resume" to { InCallManager.toggleHold() },
                (if (callInfo.isMuted) "Unmute" else "Mute") to { InCallManager.setMute(!callInfo.isMuted) },
                "DTMF 1" to { InCallManager.playDtmf('1') },
                "Disconnect" to { InCallManager.disconnectCall() },
                "Clear" to { InCallManager.clearCall() },
                style = LabActionStyle.TONAL,
            )
        }
        LabQuickActions(
            "Inline InCallScreen" to onPreviewDialog,
            "Open InCallActivity" to onLaunchActivity,
            style = LabActionStyle.OUTLINED,
        )
    }
}

/**
 * Circular dialpad key showing a digit and optional sub-letters with click and long-click support.
 */
@Composable
private fun DialpadButton(
    digit: String,
    letters: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(digit, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            if (letters.isNotEmpty()) {
                Text(letters, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, fontSize = 10.sp)
            }
        }
    }
}
