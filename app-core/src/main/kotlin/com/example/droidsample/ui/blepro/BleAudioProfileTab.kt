package com.example.droidsample.ui.blepro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.blepro.BleProfileCodecInspector
import com.example.droidsample.blepro.BluetoothProfileSnapshot
import com.example.droidsample.blepro.HidDeviceConnectionInfo
import com.example.droidsample.blepro.HidErrorResponseOption
import com.example.droidsample.blepro.HidQosSummary
import com.example.droidsample.blepro.HidReportTypeOption
import com.example.droidsample.blepro.HidSdpSummary
import com.example.droidsample.blepro.HidSubclassOption
import com.example.droidsample.blepro.LeAudioBitsOption
import com.example.droidsample.blepro.LeAudioChannelOption
import com.example.droidsample.blepro.LeAudioCodecConfigSummary
import com.example.droidsample.blepro.LeAudioCodecStatusSummary
import com.example.droidsample.blepro.LeAudioDeviceInfo
import com.example.droidsample.blepro.LeAudioFrameDurationOption
import com.example.droidsample.blepro.LeAudioSampleRateOption
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab displaying [BluetoothProfile] proxies (`A2DP`, `LE_AUDIO`, `CSIP_SET_COORDINATOR`),
 * `BluetoothA2dp` playback/supported codec types, HID device controls, and `BluetoothLeAudioCodecStatus`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BleAudioProfileTab(
    inspector: BleProfileCodecInspector,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by inspector.state.collectAsStateWithLifecycle()
    var companyIdHex by remember { mutableStateOf("00E0") }
    var lastBroadcastEvent by remember { mutableStateOf("No profile broadcast received yet.") }

    var hidAppName by remember { mutableStateOf("DroidSample HID") }
    var hidAppDesc by remember { mutableStateOf("BLE Pro Virtual HID") }
    var hidAppProvider by remember { mutableStateOf("DroidSample") }
    var hidSubclass by remember { mutableStateOf(HidSubclassOption.KEYBOARD) }
    var hidQosGuaranteedOut by remember { mutableStateOf(false) }
    var hidTargetAddress by remember { mutableStateOf("") }
    var hidReportIdText by remember { mutableStateOf("1") }
    var hidPayloadHex by remember { mutableStateOf("00 00 04 00 00 00 00 00") }
    var hidReportType by remember { mutableStateOf(HidReportTypeOption.INPUT) }
    var hidErrorRsp by remember { mutableStateOf(HidErrorResponseOption.SUCCESS) }

    var leSampleRate by remember { mutableStateOf(LeAudioSampleRateOption.RATE_48000) }
    var leBits by remember { mutableStateOf(LeAudioBitsOption.BITS_24) }
    var leChannels by remember { mutableStateOf(LeAudioChannelOption.STEREO) }
    var leFrameDuration by remember { mutableStateOf(LeAudioFrameDurationOption.US_10000) }
    var leOctetsText by remember { mutableStateOf("100") }

    val context = LocalContext.current
    LaunchedEffect(inspector) { inspector.refreshProfiles() }
    DisposableEffect(inspector, context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                intent?.let {
                    val summary = inspector.handleProfileBroadcastIntent(it)
                    lastBroadcastEvent = summary
                    onFeedback(summary)
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, inspector.buildProfileBroadcastFilter(), ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "BluetoothProfile & Codec Inspector",
                subtitle = "Inspects A2DP, LE Audio (API 33+), CSIP Set Coordinator (API 33+), and BluetoothCodecType / BluetoothCodecStatus.",
                icon = Icons.Filled.Headphones,
            ) {
                LabActionRow(
                    listOf(
                        LabAction("Refresh Profiles", {
                            inspector.refreshProfiles()
                            onFeedback("Refreshed BluetoothProfile proxies")
                        }),
                        LabAction("Release Proxies", {
                            inspector.releaseProxies()
                            onFeedback("Released BluetoothProfile & CSIP proxies")
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
                LabBooleanRow(
                    label = "Bluetooth Adapter",
                    enabled = state.isBluetoothEnabled,
                    trueLabel = "Enabled",
                    falseLabel = "Disabled",
                )
                LabKeyValueRow(
                    label = "Last Updated",
                    value = LabFormatters.formatTimestamp(state.lastUpdatedMillis),
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(title = "Profile Proxies") {
                state.profiles.forEachIndexed { idx, profile ->
                    ProfileSnapshotRow(profile)
                    if (idx < state.profiles.lastIndex) HorizontalDivider()
                }
                LabCodeBlock(
                    text = listOf(state.csipSummary, state.hearingAidSummary, state.hidDeviceSummary, state.leAudioSummary, "Broadcast: $lastBroadcastEvent").joinToString("\n"),
                    title = "Profile Summaries",
                )
            }
        }

        item {
            LabSectionCard(title = "A2DP & BluetoothCodecType") {
                LabKeyValueRow("Playing Devices", state.a2dpPlayingDevices.ifEmpty { listOf("None") }.joinToString())
                if (state.supportedA2dpCodecTypes.isEmpty()) {
                    Text(
                        text = "Supported codec types: None reported (requires API 33+ and bound A2DP proxy).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.supportedA2dpCodecTypes.forEach { codec ->
                            AssistChip(
                                onClick = {},
                                label = { Text("${codec.codecName} (${codec.codecIdLabel}${if (codec.isMandatory) ", mandatory" else ""})") },
                            )
                        }
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(title = "BluetoothCodecStatus & BluetoothCodecConfig", initialExpanded = true) {
                LabCodeBlock(text = state.activeCodecStatusSummary, title = "Active Codec Status")
                if (state.localCodecCapabilities.isNotEmpty()) {
                    Text(
                        text = "Local capabilities: ${state.localCodecCapabilities.joinToString { "${it.codecName}(${it.sampleRateLabel}, ${it.codecSpecificSummary})" }}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (state.selectableCodecCapabilities.isNotEmpty()) {
                    Text(
                        text = "Selectable: ${state.selectableCodecCapabilities.joinToString { "${it.codecName}(${it.priorityLabel})" }}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        item {
            LabSectionCard(title = "BluetoothAssignedNumbers Lookup") {
                LabTextField(companyIdHex, { companyIdHex = it }, "Company ID (Hex, e.g. 00E0=Google, 004C=Apple)", monospace = true)
                val parsedId = companyIdHex.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
                LabKeyValueRow(
                    label = "Decoded",
                    value = parsedId?.let { "${inspector.decodeAssignedCompanyId(it)} (0x${it.toString(16).uppercase()})" } ?: "Enter a valid hex Company ID",
                    monospace = true,
                    tone = if (parsedId != null) LabTone.PRIMARY else LabTone.WARNING,
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "BluetoothHidDevice (API 28+)",
                initialExpanded = false,
                badge = {
                    LabStatusBadge(
                        text = if (state.hidAppRegistered) "REGISTERED" else "UNREGISTERED",
                        tone = if (state.hidAppRegistered) LabTone.SUCCESS else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabKeyValueRow("Status & Protocol", "${state.hidAppStatusNote} · ${state.hidProtocolMode}", monospace = true)
                LabTextField(hidAppName, { hidAppName = it }, "SDP App Name")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTextField(hidAppDesc, { hidAppDesc = it }, "SDP Description", modifier = Modifier.weight(1f))
                    LabTextField(hidAppProvider, { hidAppProvider = it }, "SDP Provider", modifier = Modifier.weight(1f))
                }
                Text("HID Subclass (SUBCLASS1_*)", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(HidSubclassOption.entries, hidSubclass, { hidSubclass = it }, { it.label })
                FilterChip(
                    selected = hidQosGuaranteedOut,
                    onClick = { hidQosGuaranteedOut = !hidQosGuaranteedOut },
                    label = { Text(if (hidQosGuaranteedOut) "OUT QoS: Guaranteed" else "OUT QoS: Best Effort") },
                )
                LabActionRow(
                    listOf(
                        LabAction("Register HID App", {
                            onFeedback(inspector.registerHidApp(hidAppName, hidAppDesc, hidAppProvider, hidSubclass, hidQosGuaranteedOut))
                        }),
                        LabAction("Unregister", { onFeedback(inspector.unregisterHidApp()) }, style = LabActionStyle.OUTLINED),
                        LabAction("Refresh HID", { onFeedback(inspector.refreshHidDeviceState()) }, style = LabActionStyle.OUTLINED),
                    ),
                )
                val hidSdp: HidSdpSummary? = state.hidSdpSummary
                if (hidSdp != null) {
                    LabKeyValueRow(
                        "SDP",
                        "${hidSdp.name} (${hidSdp.provider}) · ${hidSdp.description} · ${hidSdp.subclassLabel} · ${hidSdp.descriptorByteCount}B",
                        monospace = true,
                    )
                }
                state.hidQosInSummary?.let { HidQosRow(it) }
                state.hidQosOutSummary?.let { HidQosRow(it) }

                if (state.hidConnectedDevices.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Connected / Matching HID Hosts", style = MaterialTheme.typography.labelMedium)
                    state.hidConnectedDevices.forEach { dev: HidDeviceConnectionInfo ->
                        LabSectionCard(
                            title = "${dev.name} (${dev.address})",
                            subtitle = "${dev.connectionStateLabel} · matching=${dev.isMatchingConnectedOrConnecting}",
                        ) {
                            LabQuickActions(
                                "Select" to { hidTargetAddress = dev.address },
                                "Disconnect" to { onFeedback(inspector.disconnectHidHost(dev.address)) },
                                style = LabActionStyle.OUTLINED,
                            )
                        }
                    }
                }

                HorizontalDivider()
                LabTextField(hidTargetAddress, { hidTargetAddress = it }, "Target Host MAC (optional if connected)", monospace = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTextField(hidReportIdText, { hidReportIdText = it }, "Report ID", modifier = Modifier.weight(0.35f))
                    LabTextField(hidPayloadHex, { hidPayloadHex = it }, "Report Payload (Hex)", monospace = true, modifier = Modifier.weight(0.65f))
                }
                Text("Report Type (REPORT_TYPE_*)", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(HidReportTypeOption.entries, hidReportType, { hidReportType = it }, { it.label })
                Text("Handshake Error (ERROR_RSP_*)", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(HidErrorResponseOption.entries, hidErrorRsp, { hidErrorRsp = it }, { it.label })
                LabActionRow(
                    listOf(
                        LabAction("Send Report", {
                            val rptId = hidReportIdText.trim().toIntOrNull() ?: 1
                            parsePayloadInput(hidPayloadHex, isHex = true)
                                .onSuccess { bytes -> onFeedback(inspector.sendHidReport(hidTargetAddress, rptId, bytes)) }
                                .onFailure { onFeedback(it.message ?: "Invalid hex payload") }
                        }),
                        LabAction("Reply Report", {
                            val rptId = hidReportIdText.trim().toIntOrNull() ?: 1
                            parsePayloadInput(hidPayloadHex, isHex = true)
                                .onSuccess { bytes -> onFeedback(inspector.replyHidReport(hidTargetAddress, hidReportType, rptId, bytes)) }
                                .onFailure { onFeedback(it.message ?: "Invalid hex payload") }
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Report Error", { onFeedback(inspector.reportHidError(hidTargetAddress, hidErrorRsp)) }, style = LabActionStyle.OUTLINED),
                        LabAction("Connect Host", { onFeedback(inspector.connectHidHost(hidTargetAddress)) }, style = LabActionStyle.OUTLINED),
                    ),
                )
                if (state.hidCallbackLog.isNotEmpty()) {
                    LabCodeBlock(text = state.hidCallbackLog.asReversed().take(8).joinToString("\n") { "• $it" }, title = "HID Callback Log")
                }
            }
        }

        item {
            LabCollapsibleSection(title = "BluetoothLeAudio & LC3 Codec Inspector (API 33+)", initialExpanded = false) {
                LabCodeBlock(text = state.leAudioSummary, title = "LE Audio Summary")
                OutlinedButton(onClick = { onFeedback(inspector.refreshLeAudioState()) }) { Text("Refresh LE Audio") }
                state.leAudioDevices.forEach { dev: LeAudioDeviceInfo ->
                    LabKeyValueList(
                        "${dev.name} (${dev.address})" to dev.connectionStateLabel,
                        "Group" to "ID=${dev.groupId} (valid=${dev.isValidGroup}) · Lead=${dev.groupLeadDeviceLabel}",
                        monospace = true,
                    )
                }
                HorizontalDivider()
                Text("BluetoothLeAudioCodecConfig.Builder & BluetoothLeAudioCodecStatus", style = MaterialTheme.typography.labelMedium)
                LabChipSelector(LeAudioSampleRateOption.entries, leSampleRate, { leSampleRate = it }, { it.label })
                LabChipSelector(LeAudioBitsOption.entries, leBits, { leBits = it }, { it.label })
                LabChipSelector(LeAudioChannelOption.entries, leChannels, { leChannels = it }, { it.label })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabChipSelector(LeAudioFrameDurationOption.entries, leFrameDuration, { leFrameDuration = it }, { it.label }, modifier = Modifier.weight(1f))
                    LabTextField(leOctetsText, { leOctetsText = it }, "Octets/Frame", modifier = Modifier.weight(0.6f))
                }
                Button(
                    onClick = {
                        val octets = leOctetsText.trim().toIntOrNull() ?: 100
                        onFeedback(inspector.previewLeAudioCodecStatus(leSampleRate, leBits, leChannels, leFrameDuration, octets))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Inspect LC3 CodecStatus") }

                val leStatus: LeAudioCodecStatusSummary? = state.leAudioCodecStatus
                if (leStatus != null) {
                    LabBooleanRow(
                        label = "Input Selectable",
                        enabled = leStatus.isInputSelectable,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                    LabBooleanRow(
                        label = "Output Selectable",
                        enabled = leStatus.isOutputSelectable,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                    val lines = buildList {
                        add(leStatus.sourceNote)
                        leStatus.inputCodecConfig?.let { add(formatLeCodecLine("Input (selectable=${leStatus.isInputSelectable})", it)) }
                        leStatus.outputCodecConfig?.let { add(formatLeCodecLine("Output (selectable=${leStatus.isOutputSelectable})", it)) }
                        add("Input caps: local=${leStatus.inputLocalCapabilities.size}, selectable=${leStatus.inputSelectableCapabilities.size} · " +
                            "Output caps: local=${leStatus.outputLocalCapabilities.size}, selectable=${leStatus.outputSelectableCapabilities.size}")
                    }
                    LabCodeBlock(text = lines.joinToString("\n"), title = "LC3 CodecStatus")
                }
            }
        }
    }
}

/**
 * Renders a single [BluetoothProfileSnapshot] row with status note and connected device list.
 */
@Composable
private fun ProfileSnapshotRow(profile: BluetoothProfileSnapshot) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        LabKeyValueRow(profile.profileName, profile.statusNote, tone = LabTone.PRIMARY)
        LabBooleanRow(
            label = "API Support",
            enabled = profile.isSupportedOnApi,
            trueLabel = "Supported",
            falseLabel = "Unsupported",
        )
        LabBooleanRow(
            label = "Proxy Connected",
            enabled = profile.isProxyConnected,
            trueLabel = "Connected",
            falseLabel = "Disconnected",
        )
        if (profile.connectedDevices.isNotEmpty()) {
            Text(
                text = profile.connectedDevices.joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Displays decoded [HidQosSummary] parameters for an IN or OUT HID channel.
 */
@Composable
private fun HidQosRow(qos: HidQosSummary) {
    Text(
        text = "QoS ${qos.direction}: ${qos.serviceTypeLabel} · rate=${qos.tokenRate} · bucket=${qos.tokenBucketSize} · " +
            "peak=${qos.peakBandwidth} · latency=${qos.latency}us · delay=${qos.delayVariation}",
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Formats a [LeAudioCodecConfigSummary] into a single monospace summary line.
 */
private fun formatLeCodecLine(prefix: String, config: LeAudioCodecConfigSummary): String =
    "$prefix: ${config.codecName} [${config.codecTypeLabel} (${config.codecType})] · ${config.codecPriorityLabel} · " +
        "${config.sampleRateLabel}, ${config.bitsPerSampleLabel}, ${config.channelCountLabel}, ${config.frameDurationLabel}, " +
        "octets=${config.octetsPerFrame} (${config.minOctetsPerFrame}..${config.maxOctetsPerFrame})"
