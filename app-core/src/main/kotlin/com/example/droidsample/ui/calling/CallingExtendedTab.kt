package com.example.droidsample.ui.calling

import android.content.ComponentName
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelUuid
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.DisconnectCause
import android.telecom.PhoneAccountHandle
import android.telecom.QueryLocationException
import android.telecom.VideoProfile
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.calling.AppCallRedirectionService
import com.example.droidsample.calling.AppConnectionService
import com.example.droidsample.calling.CallRedirectionDecision
import com.example.droidsample.calling.CallRedirectionRepository
import com.example.droidsample.calling.CallingProControls
import com.example.droidsample.calling.InCallManager
import com.example.droidsample.calling.PhoneAccountInfo
import com.example.droidsample.calling.RemoteConnectionAndConferenceLab
import com.example.droidsample.calling.TelecomManagerHelper
import com.example.droidsample.calling.TransactionalVoipLab
import com.example.droidsample.calling.VoipCallManager
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabMultiChipSelector
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Extended Telecom & Calling API inspector tab covering TelecomManager state, TTY/Presentation
 * constants, PhoneAccount capabilities, CallAudioState route decoding, DisconnectCause codes,
 * Transactional VoIP, CallRedirectionService, and InCallService/Conference controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallingExtendedTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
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
    var advancedLabOutput by remember { mutableStateOf("Tap a button below to inspect Telecom & VoIP lab APIs.") }

    val refreshAll = {
        telecomState = proControls.getTelecomStateSnapshot()
        phoneAccountsResult = proControls.getPhoneAccountsInfo()
        phoneAccountBuilderSummary = proControls.inspectPhoneAccountBuilderMetadata()
        suggestionsResult = proControls.inspectPhoneAccountSuggestions()
        gatewayConferenceSummary = proControls.inspectGatewayAndConferenceMetadata()
        onShowMessage("Telecom state refreshed")
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Pro Telecom Telemetry",
                icon = Icons.Default.PhoneInTalk,
                headerAction = {
                    IconButton(onClick = refreshAll) { Icon(Icons.Default.Refresh, contentDescription = "Refresh Telecom State") }
                },
                metrics = listOf(
                    LabMetric("In Call", if (telecomState.isInCall) "ACTIVE" else "IDLE", tone = if (telecomState.isInCall) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("TTY Support", if (telecomState.isTtySupported) "YES" else "NO", tone = if (telecomState.isTtySupported) LabTone.INFO else LabTone.NEUTRAL),
                    LabMetric("Accounts", "${telecomState.callCapableAccountCount}/${telecomState.selfManagedAccountCount}", tone = LabTone.PRIMARY),
                    LabMetric("InCall Calls", "${inCallDiag.totalCallsCount}", tone = if (inCallDiag.totalCallsCount > 0) LabTone.INFO else LabTone.NEUTRAL),
                ),
            )
        }

        // 1. Telecom State & TTY / Dialer Info
        item {
            LabSectionCard(title = "Telecom State & TTY / Dialer", icon = Icons.Default.PhoneInTalk) {
                telecomState.permissionError?.let {
                    LabBanner("Permission notice: $it", tone = LabTone.ERROR)
                }
                LabKeyValueList(
                    "isInCall()" to telecomState.isInCall.toString(),
                    "isInManagedCall()" to (telecomState.isInManagedCall?.toString() ?: "API 26+ / Unavailable"),
                    "isTtySupported()" to telecomState.isTtySupported.toString(),
                    "currentTtyMode" to "${telecomState.currentTtyModeLabel} (${telecomState.currentTtyMode ?: "N/A"})",
                    "defaultDialerPackage" to (telecomState.defaultDialerPackage ?: "None"),
                    "systemDialerPackage" to (telecomState.systemDialerPackage ?: "API 29+ / None"),
                    "userSelectedOutgoingAccount" to (telecomState.userSelectedOutgoingAccountId ?: "Default / Prompt"),
                    "Accounts (Call / Self-Managed)" to "${telecomState.callCapableAccountCount} / ${telecomState.selfManagedAccountCount}",
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Silence Ringer", {
                            proControls.silenceRinger()
                                .onSuccess { onShowMessage("silenceRinger() invoked") }
                                .onFailure { onShowMessage("silenceRinger() denied: ${it.message}") }
                        }, Icons.Default.NotificationsOff, LabActionStyle.OUTLINED),
                    ),
                )
                LabTextField(value = voicemailInput, onValueChange = { voicemailInput = it }, label = "Check Voicemail Number")
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Check Voicemail",
                            icon = Icons.Default.Voicemail,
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
                            },
                        ),
                    ),
                )
                voicemailResult?.let { LabBanner(it, tone = LabTone.INFO) }
            }
        }

        item {
            LabCollapsibleSection(title = "TTY & Presentation Constants", icon = Icons.Default.PhoneInTalk) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("TTY_MODE_OFF=0", "TTY_MODE_FULL=1", "TTY_MODE_HCO=2", "TTY_MODE_VCO=3").forEach {
                        LabStatusBadge(it, LabTone.PRIMARY)
                    }
                }
                LabKeyValueList(items = presentationRefs.map { "${it.name} (${it.code})" to it.description }, monospace = true)
            }
        }

        // 2. PhoneAccounts & Capabilities Inspector
        item {
            LabCollapsibleSection(title = "PhoneAccounts & Capabilities", icon = Icons.Default.AccountTree, initialExpanded = true) {
                phoneAccountsResult.onSuccess { accounts ->
                    if (accounts.isEmpty()) {
                        LabBanner("No call-capable or self-managed PhoneAccounts returned.", tone = LabTone.NEUTRAL)
                    } else {
                        accounts.forEachIndexed { index, account ->
                            if (index > 0) HorizontalDivider()
                            PhoneAccountCardContent(account)
                        }
                    }
                }.onFailure { error ->
                    LabBanner("Unable to query PhoneAccounts: ${error.message}", tone = LabTone.ERROR)
                }
                HorizontalDivider()
                Text("PhoneAccount.Builder Probe", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                LabKeyValueList(
                    "Label / ID" to "${phoneAccountBuilderSummary.label} (${phoneAccountBuilderSummary.accountId})",
                    "Address" to phoneAccountBuilderSummary.address,
                    "Subscription Addr" to phoneAccountBuilderSummary.subscriptionAddress,
                    "Short Desc" to phoneAccountBuilderSummary.shortDescription,
                    "Icon / Color" to "hasIcon=${phoneAccountBuilderSummary.hasIcon} • ${phoneAccountBuilderSummary.highlightColorHex}",
                    "Extras" to phoneAccountBuilderSummary.extrasSummary,
                    "URI Schemes" to phoneAccountBuilderSummary.supportedUriSchemes.joinToString(),
                    "supportsUriScheme" to phoneAccountBuilderSummary.supportsTelAndSip,
                    "Capabilities" to "selfManaged=${phoneAccountBuilderSummary.isSelfManaged}, callProvider=${phoneAccountBuilderSummary.hasCallProviderCap}, enabled=${phoneAccountBuilderSummary.isEnabled}",
                    monospace = true,
                )
            }
        }

        // 3. CallAudioState Route Decoder
        item {
            LabSectionCard(title = "CallAudioState Route Decoder", subtitle = "Toggle route flags to inspect CallAudioState.audioRouteToString(mask)", icon = Icons.Default.Hearing) {
                val selectedOptions = audioRouteOptions.filter { (selectedAudioRouteMask and it.routeMask) == it.routeMask }.toSet()
                LabMultiChipSelector(
                    options = audioRouteOptions,
                    selected = selectedOptions,
                    onToggle = { option ->
                        val isSelected = (selectedAudioRouteMask and option.routeMask) == option.routeMask
                        selectedAudioRouteMask = if (isSelected) {
                            selectedAudioRouteMask and option.routeMask.inv()
                        } else {
                            selectedAudioRouteMask or option.routeMask
                        }
                    },
                    labelProvider = { "${it.routeName} [${it.systemLabel}] (${it.routeMask})" },
                )
                LabCodeBlock(
                    title = "Bitmask: $selectedAudioRouteMask (0x${selectedAudioRouteMask.toString(16)})",
                    text = "audioRouteToString() -> ${proControls.decodeAudioRouteMask(selectedAudioRouteMask)}",
                )
            }
        }

        // 4. DisconnectCause Reference
        item {
            LabCollapsibleSection(title = "DisconnectCause Reference", icon = Icons.Default.CallEnd, badge = { LabStatusBadge("${disconnectCauses.size}") }) {
                LabKeyValueList(
                    items = disconnectCauses.map { cause ->
                        val formatted = proControls.formatDisconnectCause(DisconnectCause(cause.code, cause.name))
                        "$formatted (${cause.code})" to cause.description
                    },
                    monospace = true,
                )
            }
        }

        // 5. Transactional VoIP (API 34+) & VideoProfile Decoder
        item {
            val decodedVideo = remember(selectedVideoState) {
                transactionalLab.decodeVideoProfile(selectedVideoState, VideoProfile.QUALITY_HIGH)
            }
            val txActions = buildList {
                add("Preview CallAttributes" to {
                    transactionalStatus = transactionalLab.buildTransactionalPreview().fold(
                        onSuccess = { p -> "Preview: acct=${p.accountId}, caps=0x${p.capabilitiesMask.toString(16)}, ${p.directionLabel}/${p.callTypeLabel}, endpoint=${p.sampleEndpointSummary}" },
                        onFailure = { it.message ?: "Unavailable" },
                    )
                })
                add("Add Transactional Call" to {
                    transactionalLab.startTransactionalCall { event -> transactionalStatus = event; onShowMessage(event) }
                })
                add("Set Active" to { transactionalLab.setActiveCall { transactionalStatus = it } })
                add("Mute" to { transactionalLab.requestMute(true) { transactionalStatus = it } })
                add("Disconnect" to { transactionalLab.disconnectActiveCall { transactionalStatus = it } })
                add("Answer" to { transactionalLab.answerCall(VideoProfile.STATE_AUDIO_ONLY) { transactionalStatus = it } })
                add("Set Inactive" to { transactionalLab.setInactiveCall { transactionalStatus = it } })
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    add("Endpoint" to { transactionalLab.requestCallEndpointChange { transactionalStatus = it } })
                }
                add("Video State" to { transactionalLab.requestVideoState(VideoProfile.STATE_BIDIRECTIONAL) { transactionalStatus = it } })
                add("Send Event" to { transactionalLab.sendCallEvent("EVENT_PING", Bundle()) { transactionalStatus = it } })
                add("Stream Call" to { transactionalLab.startCallStreaming { transactionalStatus = it } })
            }

            LabSectionCard(title = "Transactional VoIP (API 34+) & VideoProfile") {
                LabCodeBlock(text = transactionalStatus, title = "Session Status")
                LabActionRow(txActions.mapIndexed { idx, (label, onClick) -> LabAction(label, onClick, style = if (idx == 1) LabActionStyle.FILLED else LabActionStyle.OUTLINED) })
                HorizontalDivider()
                Text("VideoProfile Decoder", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                val videoOptions = listOf(
                    "Audio Only" to VideoProfile.STATE_AUDIO_ONLY,
                    "Bidirectional" to VideoProfile.STATE_BIDIRECTIONAL,
                    "TX Only" to VideoProfile.STATE_TX_ENABLED,
                    "RX + Paused" to (VideoProfile.STATE_RX_ENABLED or VideoProfile.STATE_PAUSED),
                )
                LabChipSelector(
                    options = videoOptions,
                    selected = videoOptions.firstOrNull { it.second == selectedVideoState } ?: videoOptions.first(),
                    onSelect = { selectedVideoState = it.second },
                    labelProvider = { it.first },
                )
                LabKeyValueList(
                    "videoStateToString" to decodedVideo.stateString,
                    "Flags" to "audio=${decodedVideo.isAudioOnly}, biDir=${decodedVideo.isBidirectional}, paused=${decodedVideo.isPaused}, rx=${decodedVideo.isRxEnabled}, tx=${decodedVideo.isTxEnabled}",
                    "Quality" to decodedVideo.qualityLabel,
                    monospace = true,
                )
            }
        }

        // 6. CallRedirectionService (API 29+) Rules & Log
        item {
            val serviceAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                AppCallRedirectionService.REDIRECTION_SERVICE_ACTION
            } else {
                "android.telecom.CallRedirectionService"
            }
            LabSectionCard(title = "CallRedirectionService (API 29+)", icon = Icons.AutoMirrored.Filled.CallSplit) {
                LabKeyValueRow("Service Action", serviceAction, monospace = true)
                LabSwitchList(
                    Triple("Enable Redirection", redirectionRules.enabled) { enabled ->
                        CallRedirectionRepository.updateRules { it.copy(enabled = enabled) }
                    },
                    Triple("Confirm First (Interactive)", redirectionRules.confirmFirst) { confirm ->
                        CallRedirectionRepository.updateRules { it.copy(confirmFirst = confirm) }
                    },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(value = redirectSourceInput, onValueChange = { redirectSourceInput = it }, label = "Source #", modifier = Modifier.weight(1f))
                    LabTextField(value = redirectTargetInput, onValueChange = { redirectTargetInput = it }, label = "Target URI", modifier = Modifier.weight(1f))
                }
                LabTextField(value = canceledPrefixInput, onValueChange = { canceledPrefixInput = it }, label = "Cancel Prefix")
                LabQuickActions(
                    "Add Redirect" to {
                        CallRedirectionRepository.addRedirectRule(redirectSourceInput, redirectTargetInput)
                        onShowMessage("Added redirect rule for $redirectSourceInput")
                    },
                    "Add Cancel" to {
                        CallRedirectionRepository.addCanceledPrefix(canceledPrefixInput)
                        onShowMessage("Added cancel prefix $canceledPrefixInput")
                    },
                    style = LabActionStyle.OUTLINED,
                )
                if (redirectionRules.redirectMap.isNotEmpty() || redirectionRules.canceledPrefixes.isNotEmpty()) {
                    val ruleActions = buildList {
                        redirectionRules.redirectMap.forEach { (src, dst) ->
                            add("$src -> $dst (remove)" to { CallRedirectionRepository.removeRedirectRule(src) })
                        }
                        redirectionRules.canceledPrefixes.forEach { prefix ->
                            add("Cancel: $prefix (remove)" to { CallRedirectionRepository.removeCanceledPrefix(prefix) })
                        }
                    }
                    LabQuickActions(*ruleActions.toTypedArray(), style = LabActionStyle.OUTLINED)
                }
                HorizontalDivider()
                LabTextField(value = simulateNumberInput, onValueChange = { simulateNumberInput = it }, label = "Simulate Outgoing #")
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Simulate Redirection",
                            icon = Icons.AutoMirrored.Filled.CallSplit,
                            onClick = {
                                val fallbackHandle = PhoneAccountHandle(ComponentName(context, AppConnectionService::class.java), "droidsample_sim")
                                val decision = CallRedirectionRepository.simulateEvaluation(simulateNumberInput, fallbackHandle)
                                onShowMessage(
                                    when (decision) {
                                        is CallRedirectionDecision.PlaceUnmodified -> decision.reason
                                        is CallRedirectionDecision.Redirect -> decision.reason
                                        is CallRedirectionDecision.Cancel -> decision.reason
                                    },
                                )
                            },
                        ),
                    ),
                )
                LabLogConsole(
                    title = "Redirection Logs",
                    logs = redirectionLogs.take(5).map { "[${LabFormatters.formatTimestamp(it.timestamp)}] ${it.action}: ${it.originalHandle} -> ${it.targetHandle ?: it.reason}" },
                    onClear = { CallRedirectionRepository.clearLogs() },
                )
            }
        }

        // 7. PhoneAccountSuggestion (API 29+) & GatewayInfo / Conference / RemoteConference
        item {
            LabCollapsibleSection(title = "PhoneAccountSuggestion & Conference / GatewayInfo", initialExpanded = false) {
                val suggestionPairs = suggestionsResult.fold(
                    onSuccess = { list ->
                        list.map { "Suggestion (${it.accountId})" to "${it.reasonLabel} (${it.reasonCode}) • auto=${it.shouldAutoSelect}" }
                    },
                    onFailure = { err -> listOf("PhoneAccountSuggestion" to (err.message ?: "API 29+ required")) },
                )
                LabKeyValueList(
                    items = suggestionPairs + listOf(
                        "Gateway Package" to gatewayConferenceSummary.gatewayPackageName,
                        "Gateway Address" to gatewayConferenceSummary.gatewayAddress,
                        "Original Address" to gatewayConferenceSummary.originalAddress,
                        "Gateway isEmpty" to gatewayConferenceSummary.isGatewayEmpty.toString(),
                        "ConnectionRequest" to "${gatewayConferenceSummary.connectionRequestAddress} (${gatewayConferenceSummary.connectionRequestVideoState})",
                        "Request Extras" to "${gatewayConferenceSummary.connectionRequestExtrasCount} keys",
                        "Request RTT (28+)" to gatewayConferenceSummary.connectionRequestRttSummary,
                        "Request Participants (30+)" to gatewayConferenceSummary.connectionRequestParticipantsSummary,
                        "Conference State" to gatewayConferenceSummary.conferenceStateLabel,
                        "Conference Caps" to gatewayConferenceSummary.conferenceCapabilitiesSummary,
                        "Conferenceable" to gatewayConferenceSummary.conferenceableTypeSummary,
                        "RemoteConference" to gatewayConferenceSummary.remoteConferenceContract,
                    ),
                    monospace = true,
                )
            }
        }

        // 8. InCallService, Call Conference & RemoteConference Controls
        item {
            val inCallActions = buildList {
                add("Refresh InCall Diag" to {
                    InCallManager.refreshDiagnostics()
                    remoteConfStatus = proControls.controlRemoteConference(null, "MERGE")
                    onShowMessage("Refreshed InCallService & RemoteConference diagnostics")
                })
                add("Merge Conference" to { InCallManager.performConferenceAction("MERGE"); onShowMessage("Dispatched Call.mergeConference()") })
                add("Swap Conference" to { InCallManager.performConferenceAction("SWAP"); onShowMessage("Dispatched Call.swapConference()") })
                add("Split From Conf" to { InCallManager.performConferenceAction("SPLIT"); onShowMessage("Dispatched Call.splitFromConference()") })
                add("Reject (Declined)" to { InCallManager.rejectWithReason(declined = true); onShowMessage("Dispatched Call.reject(REJECT_REASON_DECLINED)") })
                add("Deflect Call" to {
                    val ok = InCallManager.deflectCall(Uri.parse("tel:+15550109999"))
                    onShowMessage(if (ok) "Deflected call to +15550109999" else "Deflect requires API 28+ & active call")
                })
                add("Send Call Event" to {
                    InCallManager.sendCallEventAndExtras("EVENT_IN_CALL_PROBE", Bundle().apply { putString("temp_probe", "1") })
                    onShowMessage("Sent Call event & extras")
                })
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    add("Request Endpoint" to {
                        val endpoint = CallEndpoint("Speaker", CallEndpoint.TYPE_SPEAKER, ParcelUuid.fromString("00000000-0000-0000-0000-000000000002"))
                        InCallManager.requestEndpointChange(endpoint)
                        onShowMessage("Requested CallEndpoint -> Speaker")
                    })
                }
                add("RTT Request" to { onShowMessage(InCallManager.manageRtt("SEND_REQUEST")) })
                add("Inspect VideoCall" to { onShowMessage(InCallManager.inspectVideoCall()) })
                add("RemoteConnection" to {
                    val rcSummary = proControls.controlRemoteConnection(null, "ANSWER")
                    remoteConfStatus = rcSummary
                    onShowMessage(rcSummary)
                })
                add("Check SIM Call Mgr" to {
                    val simMgr = proControls.getSimCallManagerHandle()?.id ?: "none"
                    onShowMessage("SIM Call Manager: $simMgr")
                })
                add("Handle MMI (*#06#)" to {
                    val mmi = proControls.handleMmiCode("*#06#").getOrElse { it.message }
                    onShowMessage("handleMmiCode(*#06#): $mmi")
                })
                add("Accept Ringing" to {
                    val res = proControls.acceptRingingCallCompat().getOrElse { it.message }
                    onShowMessage("acceptRingingCall: $res")
                })
                add("End Active Call" to {
                    val res = proControls.endCallCompat().getOrElse { it.message }
                    onShowMessage("endCall: $res")
                })
                add("Start Conference" to {
                    val res = proControls.startConferenceCompat(listOf(Uri.parse("tel:+15550101"))).getOrElse { it.message }
                    onShowMessage("startConference: $res")
                })
                add("Incoming Conference" to {
                    val handle = PhoneAccountHandle(ComponentName(context, AppConnectionService::class.java), "droidsample_conf")
                    val res = proControls.addNewIncomingConferenceCompat(handle).getOrElse { it.message }
                    onShowMessage("addNewIncomingConference: $res")
                })
            }

            LabSectionCard(title = "InCallService, Conference & Audio Codecs") {
                LabKeyValueList(
                    "ConnectionService IF" to AppConnectionService.TELECOM_SERVICE_INTERFACE,
                    "InCallService IF" to inCallDiag.serviceInterface,
                    "canAddCall()" to inCallDiag.canAddCall.toString(),
                    "InCallService Calls" to inCallDiag.totalCallsCount.toString(),
                    "Current CallEndpoint" to (inCallDiag.currentEndpointName ?: "API 34+ / None"),
                    "Children / Confable" to "${inCallDiag.childrenCount} / ${inCallDiag.conferenceableCount}",
                    "Has Parent Conf" to inCallDiag.hasParentConference.toString(),
                    "Canned Responses" to if (inCallDiag.cannedResponses.isEmpty()) "None" else inCallDiag.cannedResponses.joinToString(),
                    "PostDial Remaining" to (inCallDiag.remainingPostDialSequence ?: "None"),
                    "RemoteConference" to remoteConfStatus,
                    monospace = true,
                )
                LabActionRow(inCallActions.map { (label, onClick) -> LabAction(label, onClick, style = LabActionStyle.TONAL) })
                LabBanner(
                    title = "Connection.AUDIO_CODEC_* (${audioCodecs.size})",
                    message = audioCodecs.take(8).joinToString(),
                    tone = LabTone.NEUTRAL,
                )
            }
        }

        // 9. Advanced Telecom & VoIP Labs
        item {
            LabCollapsibleSection(
                title = "Advanced Telecom & VoIP Labs",
                subtitle = "Telecom actions catalog, RemoteConnection/VideoProvider & API 34+ exceptions",
                initialExpanded = false,
            ) {
                LabQuickActions(
                    "Telecom Actions" to {
                        val catalog = TelecomManagerHelper.getAllTelecomActionsCatalog()
                        advancedLabOutput = buildString {
                            append("TelecomManager ACTION_* (${catalog.size}):\n")
                            catalog.forEach { (key, value) -> append("$key = $value\n") }
                        }.trimEnd()
                    },
                    "Remote & VideoProvider" to {
                        val logs = mutableListOf<String>()
                        val provider = RemoteConnectionAndConferenceLab.AppConnectionVideoProvider { logs.add(it) }
                        provider.onRequestCameraCapabilities()
                        provider.onRequestConnectionDataUsage()
                        val diag = TelecomManagerHelper.getTelecomDiagnostics(context)
                        advancedLabOutput = buildString {
                            append("AppConnectionVideoProvider instantiated & probed (${logs.size} events):\n")
                            logs.forEach { append("• $it\n") }
                            append("RemoteConnection/RemoteConference: ready for live callback attach\n")
                            append("Telecom diag: accounts=${diag.callCapableAccountCount}, selfManaged=${diag.ownSelfManagedAccountCount}, registered35+=${diag.registeredPhoneAccountCount}")
                        }
                    },
                    "VoIP Exceptions (34+)" to {
                        advancedLabOutput = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            val endpointErr = transactionalLab.describeCallEndpointException(
                                CallEndpointException("Probe timeout", CallEndpointException.ERROR_REQUEST_TIME_OUT),
                            )
                            val locationErr = transactionalLab.describeQueryLocationException(
                                QueryLocationException("Probe unavailable", QueryLocationException.ERROR_SERVICE_UNAVAILABLE),
                            )
                            "CallEndpointException -> $endpointErr\nQueryLocationException -> $locationErr"
                        } else {
                            "Requires API 34+ (CallEndpointException / QueryLocationException)"
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                LabCodeBlock(text = advancedLabOutput, title = "Lab Inspection Output")
            }
        }
    }
}

/**
 * Displays a single [PhoneAccountInfo] card body with enabled badge, URI schemes, and capability badges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneAccountCardContent(account: PhoneAccountInfo) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(account.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LabStatusBadge(if (account.isEnabled) "Enabled" else "Disabled", if (account.isEnabled) LabTone.SUCCESS else LabTone.ERROR)
        }
        LabKeyValueList(
            items = buildList {
                add("ID / Address" to "${account.id} • ${account.address}")
                add("SubAddr / SelfManaged" to "${account.subscriptionAddress} • ${account.isSelfManaged} (Extras=${account.extrasCount})")
                if (account.shortDescription.isNotBlank()) add("Description" to account.shortDescription)
                if (account.supportedUriSchemes.isNotEmpty()) {
                    add("Schemes" to "${account.supportedUriSchemes.joinToString()} (tel=${account.supportsTelScheme}, sip=${account.supportsSipScheme})")
                }
                add("Capabilities Mask" to "0x${account.capabilitiesBitmask.toString(16)} (${account.capabilitiesBitmask})")
            },
            monospace = true,
        )
        LabBooleanRow(
            label = "Video Calling",
            enabled = account.hasVideoCalling,
            trueLabel = "Supported",
            falseLabel = "No",
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            account.capabilityLabels.forEach { cap -> LabStatusBadge(cap, LabTone.INFO) }
        }
    }
}
