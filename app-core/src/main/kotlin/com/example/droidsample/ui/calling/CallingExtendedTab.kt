package com.example.droidsample.ui.calling

import android.content.ComponentName
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelUuid
import android.telecom.CallEndpoint
import android.telecom.DisconnectCause
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.calling.AppCallRedirectionService
import com.example.droidsample.calling.AppConnectionService
import com.example.droidsample.calling.CallRedirectionDecision
import com.example.droidsample.calling.CallRedirectionRepository
import com.example.droidsample.calling.CallingProControls
import com.example.droidsample.calling.InCallManager
import com.example.droidsample.calling.PhoneAccountInfo
import com.example.droidsample.calling.TransactionalVoipLab
import com.example.droidsample.calling.VoipCallManager

/**
 * Extended Telecom & Calling API inspector tab covering TelecomManager state, TTY/Presentation
 * constants, PhoneAccount capabilities, CallAudioState route decoding, and DisconnectCause codes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallingExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val proControls = remember(context) { CallingProControls(context) }
    val transactionalLab = remember(context) { TransactionalVoipLab(context) }
    var transactionalStatus by remember { mutableStateOf("Idle — tap Preview or Start Call") }
    var selectedVideoState by remember { mutableIntStateOf(VideoProfile.STATE_BIDIRECTIONAL) }

    var telecomState by remember { mutableStateOf(proControls.getTelecomStateSnapshot()) }
    var phoneAccountsResult by remember { mutableStateOf(proControls.getPhoneAccountsInfo()) }
    var voicemailInput by remember { mutableStateOf("*86") }
    var voicemailResult by remember { mutableStateOf<String?>(null) }

    val audioRouteOptions = remember { proControls.getCallAudioRouteOptions() }
    var selectedAudioRouteMask by remember { mutableIntStateOf(audioRouteOptions.firstOrNull()?.routeMask ?: 1) }

    val disconnectCauses = remember { proControls.getDisconnectCauseReferences() }
    val presentationRefs = remember { proControls.getPresentationReferences() }

    val redirectionRules by CallRedirectionRepository.rules.collectAsState()
    val redirectionLogs by CallRedirectionRepository.logs.collectAsState()
    var redirectSourceInput by remember { mutableStateOf("8005550123") }
    var redirectTargetInput by remember { mutableStateOf("tel:+18005550199") }
    var canceledPrefixInput by remember { mutableStateOf("976") }
    var simulateNumberInput by remember { mutableStateOf("8005550100") }

    var suggestionsResult by remember { mutableStateOf(proControls.inspectPhoneAccountSuggestions()) }
    var phoneAccountBuilderSummary by remember { mutableStateOf(proControls.inspectPhoneAccountBuilderMetadata()) }
    var gatewayConferenceSummary by remember { mutableStateOf(proControls.inspectGatewayAndConferenceMetadata()) }
    val inCallDiag by InCallManager.diagnostics.collectAsState()
    var remoteConfStatus by remember { mutableStateOf(proControls.controlRemoteConference(null, "STATUS")) }
    val audioCodecs = remember { VoipCallManager.getAudioCodecReferenceNames() }

    val refreshAll = {
        telecomState = proControls.getTelecomStateSnapshot()
        phoneAccountsResult = proControls.getPhoneAccountsInfo()
        phoneAccountBuilderSummary = proControls.inspectPhoneAccountBuilderMetadata()
        suggestionsResult = proControls.inspectPhoneAccountSuggestions()
        gatewayConferenceSummary = proControls.inspectGatewayAndConferenceMetadata()
        onShowMessage("Telecom state refreshed")
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // 1. Telecom State & TTY / Dialer Info
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhoneInTalk,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Telecom State & TTY / Dialer",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = refreshAll) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Telecom State")
                        }
                    }

                    if (telecomState.permissionError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = "Permission notice: ${telecomState.permissionError}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    CallingKeyValueRow("isInCall()", telecomState.isInCall.toString())
                    CallingKeyValueRow(
                        "isInManagedCall()",
                        telecomState.isInManagedCall?.toString() ?: "API 26+ / Unavailable"
                    )
                    CallingKeyValueRow("isTtySupported()", telecomState.isTtySupported.toString())
                    CallingKeyValueRow("currentTtyMode", telecomState.currentTtyModeLabel)
                    CallingKeyValueRow("defaultDialerPackage", telecomState.defaultDialerPackage ?: "None")
                    CallingKeyValueRow("systemDialerPackage", telecomState.systemDialerPackage ?: "API 29+ / None")
                    CallingKeyValueRow(
                        "userSelectedOutgoingAccount",
                        telecomState.userSelectedOutgoingAccountId ?: "Default / Prompt"
                    )
                    CallingKeyValueRow(
                        "Accounts (Call / Self-Managed)",
                        "${telecomState.callCapableAccountCount} / ${telecomState.selfManagedAccountCount}"
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                proControls.silenceRinger()
                                    .onSuccess { onShowMessage("silenceRinger() invoked") }
                                    .onFailure { onShowMessage("silenceRinger() denied: ${it.message}") }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.NotificationsOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Silence Ringer")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = voicemailInput,
                            onValueChange = { voicemailInput = it },
                            label = { Text("Check Voicemail Number") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                proControls.checkIsVoiceMailNumber(voicemailInput)
                                    .onSuccess { isVm ->
                                        voicemailResult = if (isVm) "Yes, voicemail number" else "Not voicemail"
                                        onShowMessage("isVoiceMailNumber(\"$voicemailInput\") = $isVm")
                                    }
                                    .onFailure {
                                        voicemailResult = "Denied: ${it.message}"
                                        onShowMessage("Voicemail check failed: ${it.message}")
                                    }
                            }
                        ) {
                            Icon(Icons.Default.Voicemail, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Check")
                        }
                    }
                    voicemailResult?.let { result ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = result,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        text = "TTY & Presentation Constants",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "TTY_MODE_OFF=0",
                            "TTY_MODE_FULL=1",
                            "TTY_MODE_HCO=2",
                            "TTY_MODE_VCO=3"
                        ).forEach { label ->
                            AssistChip(onClick = {}, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    presentationRefs.forEach { ref ->
                        Text(
                            text = "${ref.name} (${ref.code}): ${ref.description}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. PhoneAccounts & Capabilities Inspector
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AccountTree,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "PhoneAccounts & Capabilities",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    phoneAccountsResult.onSuccess { accounts ->
                        if (accounts.isEmpty()) {
                            Text(
                                text = "No call-capable or self-managed PhoneAccounts returned.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            accounts.forEachIndexed { index, account ->
                                if (index > 0) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                }
                                PhoneAccountCardContent(account)
                            }
                        }
                    }.onFailure { error ->
                        Text(
                            text = "Unable to query PhoneAccounts: ${error.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        text = "PhoneAccount.Builder Probe",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    CallingKeyValueRow("Label / ID", "${phoneAccountBuilderSummary.label} (${phoneAccountBuilderSummary.accountId})")
                    CallingKeyValueRow("Address", phoneAccountBuilderSummary.address)
                    CallingKeyValueRow("Subscription Addr", phoneAccountBuilderSummary.subscriptionAddress)
                    CallingKeyValueRow("Short Desc", phoneAccountBuilderSummary.shortDescription)
                    CallingKeyValueRow(
                        "Icon / Color",
                        "hasIcon=${phoneAccountBuilderSummary.hasIcon} • ${phoneAccountBuilderSummary.highlightColorHex}"
                    )
                    CallingKeyValueRow("Extras", phoneAccountBuilderSummary.extrasSummary)
                    CallingKeyValueRow("URI Schemes", phoneAccountBuilderSummary.supportedUriSchemes.joinToString())
                    CallingKeyValueRow("supportsUriScheme", phoneAccountBuilderSummary.supportsTelAndSip)
                    CallingKeyValueRow(
                        "Capabilities",
                        "selfManaged=${phoneAccountBuilderSummary.isSelfManaged}, " +
                            "callProvider=${phoneAccountBuilderSummary.hasCallProviderCap}, enabled=${phoneAccountBuilderSummary.isEnabled}"
                    )
                }
            }
        }

        // 3. CallAudioState Route Decoder
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "CallAudioState Route Decoder",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Toggle route flags to inspect CallAudioState.audioRouteToString(mask):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        audioRouteOptions.forEach { option ->
                            val selected = (selectedAudioRouteMask and option.routeMask) == option.routeMask
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedAudioRouteMask = if (selected) {
                                        selectedAudioRouteMask and option.routeMask.inv()
                                    } else {
                                        selectedAudioRouteMask or option.routeMask
                                    }
                                },
                                label = {
                                    Text("${option.routeName} (${option.routeMask})")
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Bitmask: $selectedAudioRouteMask (0x${selectedAudioRouteMask.toString(16)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "audioRouteToString() -> ${proControls.decodeAudioRouteMask(selectedAudioRouteMask)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 4. DisconnectCause Reference
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "DisconnectCause Reference",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    disconnectCauses.forEach { cause ->
                        val formatted = remember(cause.code) {
                            proControls.formatDisconnectCause(DisconnectCause(cause.code, cause.name))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$formatted (${cause.code})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(0.45f)
                            )
                            Text(
                                text = cause.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.55f)
                            )
                        }
                    }
                }
            }
        }

        // 5. Transactional VoIP (API 34+) & VideoProfile Decoder
        item {
            val decodedVideo = remember(selectedVideoState) {
                transactionalLab.decodeVideoProfile(selectedVideoState, VideoProfile.QUALITY_HIGH)
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Transactional VoIP (API 34+) & VideoProfile",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = transactionalStatus,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = {
                            transactionalStatus = transactionalLab.buildTransactionalPreview().fold(
                                onSuccess = { p ->
                                    "Preview: acct=${p.accountId}, caps=0x${p.capabilitiesMask.toString(16)}, " +
                                        "${p.directionLabel}/${p.callTypeLabel}, endpoint=${p.sampleEndpointSummary}"
                                },
                                onFailure = { it.message ?: "Unavailable" }
                            )
                        }) {
                            Text("Preview CallAttributes")
                        }
                        Button(onClick = {
                            transactionalLab.startTransactionalCall { event ->
                                transactionalStatus = event
                                onShowMessage(event)
                            }
                        }) {
                            Text("Add Transactional Call")
                        }
                        OutlinedButton(onClick = {
                            transactionalLab.setActiveCall { transactionalStatus = it }
                        }) {
                            Text("Set Active")
                        }
                        OutlinedButton(onClick = {
                            transactionalLab.requestMute(true) { transactionalStatus = it }
                        }) {
                            Text("Mute")
                        }
                        OutlinedButton(onClick = {
                            transactionalLab.disconnectActiveCall { transactionalStatus = it }
                        }) {
                            Text("Disconnect")
                        }
                        OutlinedButton(onClick = {
                            transactionalLab.answerCall(VideoProfile.STATE_AUDIO_ONLY) { transactionalStatus = it }
                        }) {
                            Text("Answer")
                        }
                        OutlinedButton(onClick = {
                            transactionalLab.setInactiveCall { transactionalStatus = it }
                        }) {
                            Text("Set Inactive")
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            OutlinedButton(onClick = {
                                transactionalLab.requestCallEndpointChange { transactionalStatus = it }
                            }) {
                                Text("Endpoint")
                            }
                        }
                        OutlinedButton(onClick = {
                            transactionalLab.requestVideoState(VideoProfile.STATE_BIDIRECTIONAL) { transactionalStatus = it }
                        }) {
                            Text("Video State")
                        }
                        OutlinedButton(onClick = {
                            transactionalLab.sendCallEvent("EVENT_PING", Bundle()) { transactionalStatus = it }
                        }) {
                            Text("Send Event")
                        }
                        OutlinedButton(onClick = {
                            transactionalLab.startCallStreaming { transactionalStatus = it }
                        }) {
                            Text("Stream Call")
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = "VideoProfile Decoder",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Audio Only" to VideoProfile.STATE_AUDIO_ONLY,
                            "Bidirectional" to VideoProfile.STATE_BIDIRECTIONAL,
                            "TX Only" to VideoProfile.STATE_TX_ENABLED,
                            "RX + Paused" to (VideoProfile.STATE_RX_ENABLED or VideoProfile.STATE_PAUSED)
                        ).forEach { (label, state) ->
                            FilterChip(
                                selected = selectedVideoState == state,
                                onClick = { selectedVideoState = state },
                                label = { Text(label) }
                            )
                        }
                    }
                    CallingKeyValueRow("videoStateToString", decodedVideo.stateString)
                    CallingKeyValueRow(
                        "Flags",
                        "audio=${decodedVideo.isAudioOnly}, biDir=${decodedVideo.isBidirectional}, " +
                            "paused=${decodedVideo.isPaused}, rx=${decodedVideo.isRxEnabled}, tx=${decodedVideo.isTxEnabled}"
                    )
                    CallingKeyValueRow("Quality", decodedVideo.qualityLabel)
                }
            }
        }

        // 6. CallRedirectionService (API 29+) Rules & Log
        item {
            val serviceAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                AppCallRedirectionService.REDIRECTION_SERVICE_ACTION
            } else {
                "android.telecom.CallRedirectionService"
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CallSplit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "CallRedirectionService (API 29+)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = redirectionRules.enabled,
                            onCheckedChange = { enabled ->
                                CallRedirectionRepository.updateRules { it.copy(enabled = enabled) }
                            }
                        )
                    }
                    CallingKeyValueRow("Service Action", serviceAction)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Confirm First (Interactive)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Switch(
                            checked = redirectionRules.confirmFirst,
                            onCheckedChange = { confirm ->
                                CallRedirectionRepository.updateRules { it.copy(confirmFirst = confirm) }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = redirectSourceInput,
                            onValueChange = { redirectSourceInput = it },
                            label = { Text("Source #") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = redirectTargetInput,
                            onValueChange = { redirectTargetInput = it },
                            label = { Text("Target URI") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            CallRedirectionRepository.addRedirectRule(redirectSourceInput, redirectTargetInput)
                            onShowMessage("Added redirect rule for $redirectSourceInput")
                        }) {
                            Text("Add Redirect")
                        }
                        OutlinedTextField(
                            value = canceledPrefixInput,
                            onValueChange = { canceledPrefixInput = it },
                            label = { Text("Cancel Prefix") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = {
                            CallRedirectionRepository.addCanceledPrefix(canceledPrefixInput)
                            onShowMessage("Added cancel prefix $canceledPrefixInput")
                        }) {
                            Text("Add Cancel")
                        }
                    }
                    if (redirectionRules.redirectMap.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            redirectionRules.redirectMap.forEach { (src, dst) ->
                                AssistChip(
                                    onClick = { CallRedirectionRepository.removeRedirectRule(src) },
                                    label = { Text("$src -> $dst (x)", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    if (redirectionRules.canceledPrefixes.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            redirectionRules.canceledPrefixes.forEach { prefix ->
                                AssistChip(
                                    onClick = { CallRedirectionRepository.removeCanceledPrefix(prefix) },
                                    label = { Text("Cancel: $prefix (x)", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = simulateNumberInput,
                            onValueChange = { simulateNumberInput = it },
                            label = { Text("Simulate Outgoing #") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val fallbackHandle = PhoneAccountHandle(
                                ComponentName(context, AppConnectionService::class.java),
                                "droidsample_sim"
                            )
                            val decision = CallRedirectionRepository.simulateEvaluation(
                                simulateNumberInput,
                                fallbackHandle
                            )
                            val summary = when (decision) {
                                is CallRedirectionDecision.PlaceUnmodified -> decision.reason
                                is CallRedirectionDecision.Redirect -> decision.reason
                                is CallRedirectionDecision.Cancel -> decision.reason
                            }
                            onShowMessage(summary)
                        }) {
                            Text("Simulate")
                        }
                        IconButton(onClick = { CallRedirectionRepository.clearLogs() }) {
                            Icon(Icons.Default.Delete, contentDescription = "Clear Redirection Logs")
                        }
                    }
                    redirectionLogs.take(5).forEach { entry ->
                        CallingKeyValueRow(
                            "${entry.action}: ${entry.originalHandle}",
                            entry.targetHandle ?: entry.reason
                        )
                    }
                }
            }
        }

        // 7. PhoneAccountSuggestion (API 29+) & GatewayInfo / Conference / RemoteConference
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "PhoneAccountSuggestion & Conference / GatewayInfo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    suggestionsResult.fold(
                        onSuccess = { list ->
                            list.forEach { suggestion ->
                                CallingKeyValueRow(
                                    "Suggestion (${suggestion.accountId})",
                                    "${suggestion.reasonLabel} (${suggestion.reasonCode}) • auto=${suggestion.shouldAutoSelect}"
                                )
                            }
                        },
                        onFailure = { err ->
                            CallingKeyValueRow("PhoneAccountSuggestion", err.message ?: "API 29+ required")
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    CallingKeyValueRow("Gateway Package", gatewayConferenceSummary.gatewayPackageName)
                    CallingKeyValueRow("Gateway Address", gatewayConferenceSummary.gatewayAddress)
                    CallingKeyValueRow("Original Address", gatewayConferenceSummary.originalAddress)
                    CallingKeyValueRow("Gateway isEmpty", gatewayConferenceSummary.isGatewayEmpty.toString())
                    CallingKeyValueRow("ConnectionRequest", "${gatewayConferenceSummary.connectionRequestAddress} (${gatewayConferenceSummary.connectionRequestVideoState})")
                    CallingKeyValueRow("Request Extras", "${gatewayConferenceSummary.connectionRequestExtrasCount} keys")
                    CallingKeyValueRow("Request RTT (28+)", gatewayConferenceSummary.connectionRequestRttSummary)
                    CallingKeyValueRow("Request Participants (30+)", gatewayConferenceSummary.connectionRequestParticipantsSummary)
                    CallingKeyValueRow("Conference State", gatewayConferenceSummary.conferenceStateLabel)
                    CallingKeyValueRow("Conference Caps", gatewayConferenceSummary.conferenceCapabilitiesSummary)
                    CallingKeyValueRow("Conferenceable", gatewayConferenceSummary.conferenceableTypeSummary)
                    CallingKeyValueRow("RemoteConference", gatewayConferenceSummary.remoteConferenceContract)
                }
            }
        }

        // 8. InCallService, Call Conference & RemoteConference Controls
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "InCallService, Conference & Audio Codecs",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CallingKeyValueRow("ConnectionService IF", AppConnectionService.TELECOM_SERVICE_INTERFACE)
                    CallingKeyValueRow("InCallService IF", inCallDiag.serviceInterface)
                    CallingKeyValueRow("canAddCall()", inCallDiag.canAddCall.toString())
                    CallingKeyValueRow("InCallService Calls", inCallDiag.totalCallsCount.toString())
                    CallingKeyValueRow("Current CallEndpoint", inCallDiag.currentEndpointName ?: "API 34+ / None")
                    CallingKeyValueRow("Children / Confable", "${inCallDiag.childrenCount} / ${inCallDiag.conferenceableCount}")
                    CallingKeyValueRow("Has Parent Conf", inCallDiag.hasParentConference.toString())
                    CallingKeyValueRow("PostDial Remaining", inCallDiag.remainingPostDialSequence ?: "None")
                    CallingKeyValueRow("RemoteConference", remoteConfStatus)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                InCallManager.refreshDiagnostics()
                                remoteConfStatus = proControls.controlRemoteConference(null, "MERGE")
                                onShowMessage("Refreshed InCallService & RemoteConference diagnostics")
                            },
                            label = { Text("Refresh InCall Diag") }
                        )
                        AssistChip(
                            onClick = {
                                InCallManager.performConferenceAction("MERGE")
                                onShowMessage("Dispatched Call.mergeConference()")
                            },
                            label = { Text("Merge Conference") }
                        )
                        AssistChip(
                            onClick = {
                                InCallManager.performConferenceAction("SWAP")
                                onShowMessage("Dispatched Call.swapConference()")
                            },
                            label = { Text("Swap Conference") }
                        )
                        AssistChip(
                            onClick = {
                                InCallManager.performConferenceAction("SPLIT")
                                onShowMessage("Dispatched Call.splitFromConference()")
                            },
                            label = { Text("Split From Conf") }
                        )
                        AssistChip(
                            onClick = {
                                InCallManager.rejectWithReason(declined = true)
                                onShowMessage("Dispatched Call.reject(REJECT_REASON_DECLINED)")
                            },
                            label = { Text("Reject (Declined)") }
                        )
                        AssistChip(
                            onClick = {
                                val ok = InCallManager.deflectCall(Uri.parse("tel:+15550109999"))
                                onShowMessage(if (ok) "Deflected call to +15550109999" else "Deflect requires API 28+ & active call")
                            },
                            label = { Text("Deflect Call") }
                        )
                        AssistChip(
                            onClick = {
                                val extras = Bundle().apply { putString("temp_probe", "1") }
                                InCallManager.sendCallEventAndExtras("EVENT_IN_CALL_PROBE", extras)
                                onShowMessage("Sent Call event & extras")
                            },
                            label = { Text("Send Call Event") }
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            AssistChip(
                                onClick = {
                                    val endpoint = CallEndpoint(
                                        "Speaker",
                                        CallEndpoint.TYPE_SPEAKER,
                                        ParcelUuid.fromString("00000000-0000-0000-0000-000000000002")
                                    )
                                    InCallManager.requestEndpointChange(endpoint)
                                    onShowMessage("Requested CallEndpoint -> Speaker")
                                },
                                label = { Text("Request Endpoint") }
                            )
                        }
                        AssistChip(
                            onClick = {
                                val rttSummary = InCallManager.manageRtt("SEND_REQUEST")
                                onShowMessage(rttSummary)
                            },
                            label = { Text("RTT Request") }
                        )
                        AssistChip(
                            onClick = {
                                val videoSummary = InCallManager.inspectVideoCall()
                                onShowMessage(videoSummary)
                            },
                            label = { Text("Inspect VideoCall") }
                        )
                        AssistChip(
                            onClick = {
                                val rcSummary = proControls.controlRemoteConnection(null, "ANSWER")
                                remoteConfStatus = rcSummary
                                onShowMessage(rcSummary)
                            },
                            label = { Text("RemoteConnection") }
                        )
                        AssistChip(
                            onClick = {
                                val simMgr = proControls.getSimCallManagerHandle()?.id ?: "none"
                                val mmi = proControls.handleMmiCode("*#06#").getOrNull()
                                val acceptRes = proControls.acceptRingingCallCompat().getOrElse { it.message }
                                val endRes = proControls.endCallCompat().getOrElse { it.message }
                                val handle = PhoneAccountHandle(
                                    ComponentName(context, AppConnectionService::class.java),
                                    "droidsample_conf"
                                )
                                val startConf = proControls.startConferenceCompat(listOf(Uri.parse("tel:+15550101"))).getOrElse { it.message }
                                val inConf = proControls.addNewIncomingConferenceCompat(handle).getOrElse { it.message }
                                onShowMessage("SIMMgr=$simMgr • MMI=$mmi • Accept=$acceptRes • End=$endRes • StartConf=$startConf • InConf=$inConf")
                            },
                            label = { Text("Telecom Actions") }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Connection.AUDIO_CODEC_* (${audioCodecs.size}): ${audioCodecs.take(8).joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

/**
 * Displays a single [PhoneAccountInfo] card body with enabled badge, URI schemes, and capability chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneAccountCardContent(account: PhoneAccountInfo) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = account.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (account.isEnabled) "Enabled" else "Disabled",
                style = MaterialTheme.typography.labelSmall,
                color = if (account.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        Text(
            text = "ID: ${account.id} • Address: ${account.address}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "SubAddr: ${account.subscriptionAddress} • SelfManaged=${account.isSelfManaged} • Extras=${account.extrasCount}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (account.shortDescription.isNotBlank()) {
            Text(
                text = "Desc: ${account.shortDescription}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (account.supportedUriSchemes.isNotEmpty()) {
            Text(
                text = "Schemes: ${account.supportedUriSchemes.joinToString()} (tel=${account.supportsTelScheme}, sip=${account.supportsSipScheme})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            account.capabilityLabels.forEach { cap ->
                AssistChip(
                    onClick = {},
                    label = { Text(cap, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
    }
}

/**
 * Renders a two-column monospace key-value diagnostic row.
 */
@Composable
private fun CallingKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.48f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.52f)
        )
    }
}
