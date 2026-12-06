package com.example.droidsample.ui.blepro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.blepro.BleProfileCodecInspector
import com.example.droidsample.blepro.BluetoothProfileSnapshot
import com.example.droidsample.blepro.CodecTypeSummary
import com.example.droidsample.blepro.HidDeviceConnectionInfo
import com.example.droidsample.blepro.HidErrorResponseOption
import com.example.droidsample.blepro.HidQosSummary
import com.example.droidsample.blepro.HidReportTypeOption
import com.example.droidsample.blepro.HidSubclassOption
import com.example.droidsample.blepro.LeAudioBitsOption
import com.example.droidsample.blepro.LeAudioChannelOption
import com.example.droidsample.blepro.LeAudioCodecConfigSummary
import com.example.droidsample.blepro.LeAudioDeviceInfo
import com.example.droidsample.blepro.LeAudioFrameDurationOption
import com.example.droidsample.blepro.LeAudioSampleRateOption

/**
 * Interactive tab displaying [BluetoothProfile] proxies (`A2DP`, `LE_AUDIO`, `CSIP_SET_COORDINATOR`),
 * `BluetoothA2dp` playback/supported codec types, and `BluetoothCodecConfig` / `BluetoothCodecStatus`.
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

    LaunchedEffect(inspector) {
        inspector.refreshProfiles()
    }

    DisposableEffect(inspector, context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent != null) {
                    val summary = inspector.handleProfileBroadcastIntent(intent)
                    lastBroadcastEvent = summary
                    onFeedback(summary)
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            inspector.buildProfileBroadcastFilter(),
            ContextCompat.RECEIVER_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "BluetoothProfile & Codec Inspector",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Inspects A2DP, LE Audio (API 33+), CSIP Set Coordinator (API 33+), and BluetoothCodecType / BluetoothCodecStatus.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                inspector.refreshProfiles()
                                onFeedback("Refreshed BluetoothProfile proxies")
                            },
                        ) {
                            Text("Refresh Profiles")
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                inspector.releaseProxies()
                                onFeedback("Released BluetoothProfile & CSIP proxies")
                            },
                        ) {
                            Text("Release Proxies")
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Profile Proxies",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    state.profiles.forEachIndexed { index, profile ->
                        ProfileSnapshotRow(profile = profile)
                        if (index < state.profiles.lastIndex) {
                            HorizontalDivider()
                        }
                    }
                    Text(
                        text = state.csipSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = state.hearingAidSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = state.hidDeviceSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = state.leAudioSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = "Broadcast: $lastBroadcastEvent",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "A2DP & BluetoothCodecType",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Playing devices: ${state.a2dpPlayingDevices.ifEmpty { listOf("None") }.joinToString()}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (state.supportedA2dpCodecTypes.isEmpty()) {
                        Text(
                            text = "Supported codec types: None reported (requires API 33+ and bound A2DP proxy).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.supportedA2dpCodecTypes.forEach { codec: CodecTypeSummary ->
                                AssistChip(
                                    onClick = {},
                                    label = {
                                        Text(
                                            text = "${codec.codecName} (${codec.codecIdLabel}${if (codec.isMandatory) ", mandatory" else ""})",
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "BluetoothCodecStatus & BluetoothCodecConfig",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = state.activeCodecStatusSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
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
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "BluetoothAssignedNumbers Lookup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = companyIdHex,
                        onValueChange = { companyIdHex = it },
                        label = { Text("Company ID (Hex, e.g. 00E0=Google, 004C=Apple)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val parsedId = companyIdHex.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
                    Text(
                        text = if (parsedId != null) {
                            "Decoded: ${inspector.decodeAssignedCompanyId(parsedId)} (0x${parsedId.toString(16).uppercase()})"
                        } else {
                            "Enter a valid hex Company ID"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "BluetoothHidDevice (API 28+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "App: ${if (state.hidAppRegistered) "REGISTERED" else "UNREGISTERED"} · ${state.hidAppStatusNote} · Protocol: ${state.hidProtocolMode}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = hidAppName,
                        onValueChange = { hidAppName = it },
                        label = { Text("SDP App Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hidAppDesc,
                            onValueChange = { hidAppDesc = it },
                            label = { Text("SDP Description") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = hidAppProvider,
                            onValueChange = { hidAppProvider = it },
                            label = { Text("SDP Provider") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text("HID Subclass (SUBCLASS1_*)", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        HidSubclassOption.entries.forEach { option ->
                            FilterChip(
                                selected = hidSubclass == option,
                                onClick = { hidSubclass = option },
                                label = { Text(option.label) },
                            )
                        }
                        FilterChip(
                            selected = hidQosGuaranteedOut,
                            onClick = { hidQosGuaranteedOut = !hidQosGuaranteedOut },
                            label = {
                                Text(if (hidQosGuaranteedOut) "OUT QoS: Guaranteed" else "OUT QoS: Best Effort")
                            },
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Button(
                            onClick = {
                                onFeedback(
                                    inspector.registerHidApp(
                                        appName = hidAppName,
                                        description = hidAppDesc,
                                        provider = hidAppProvider,
                                        subclass = hidSubclass,
                                        qosGuaranteedOut = hidQosGuaranteedOut,
                                    ),
                                )
                            },
                        ) {
                            Text("Register HID App")
                        }
                        OutlinedButton(
                            onClick = { onFeedback(inspector.unregisterHidApp()) },
                        ) {
                            Text("Unregister")
                        }
                        OutlinedButton(
                            onClick = { onFeedback(inspector.refreshHidDeviceState()) },
                        ) {
                            Text("Refresh HID")
                        }
                    }

                    state.hidSdpSummary?.let { sdp ->
                        Text(
                            text = "SDP: ${sdp.name} (${sdp.provider}) · ${sdp.description} · ${sdp.subclassLabel} · ${sdp.descriptorByteCount}B",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    state.hidQosInSummary?.let { qosIn ->
                        HidQosRow(qos = qosIn)
                    }
                    state.hidQosOutSummary?.let { qosOut ->
                        HidQosRow(qos = qosOut)
                    }

                    if (state.hidConnectedDevices.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Connected / Matching HID Hosts", style = MaterialTheme.typography.labelMedium)
                        state.hidConnectedDevices.forEach { dev: HidDeviceConnectionInfo ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${dev.name} (${dev.address})",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = "${dev.connectionStateLabel} · matching=${dev.isMatchingConnectedOrConnecting}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AssistChip(
                                            onClick = { hidTargetAddress = dev.address },
                                            label = { Text("Select") },
                                        )
                                        AssistChip(
                                            onClick = { onFeedback(inspector.disconnectHidHost(dev.address)) },
                                            label = { Text("Disconnect") },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    OutlinedTextField(
                        value = hidTargetAddress,
                        onValueChange = { hidTargetAddress = it },
                        label = { Text("Target Host MAC (optional if connected)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hidReportIdText,
                            onValueChange = { hidReportIdText = it },
                            label = { Text("Report ID") },
                            singleLine = true,
                            modifier = Modifier.weight(0.35f),
                        )
                        OutlinedTextField(
                            value = hidPayloadHex,
                            onValueChange = { hidPayloadHex = it },
                            label = { Text("Report Payload (Hex)") },
                            singleLine = true,
                            modifier = Modifier.weight(0.65f),
                        )
                    }
                    Text("Report Type (REPORT_TYPE_*)", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HidReportTypeOption.entries.forEach { rt ->
                            FilterChip(
                                selected = hidReportType == rt,
                                onClick = { hidReportType = rt },
                                label = { Text(rt.label) },
                            )
                        }
                    }
                    Text("Handshake Error (ERROR_RSP_*)", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HidErrorResponseOption.entries.forEach { err ->
                            FilterChip(
                                selected = hidErrorRsp == err,
                                onClick = { hidErrorRsp = err },
                                label = { Text(err.label) },
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Button(
                            onClick = {
                                val rptId = hidReportIdText.trim().toIntOrNull() ?: 1
                                val bytes = parsePayloadInput(hidPayloadHex, isHex = true).getOrElse {
                                    onFeedback(it.message ?: "Invalid hex payload")
                                    return@Button
                                }
                                onFeedback(inspector.sendHidReport(hidTargetAddress, rptId, bytes))
                            },
                        ) {
                            Text("Send Report")
                        }
                        OutlinedButton(
                            onClick = {
                                val rptId = hidReportIdText.trim().toIntOrNull() ?: 1
                                val bytes = parsePayloadInput(hidPayloadHex, isHex = true).getOrElse {
                                    onFeedback(it.message ?: "Invalid hex payload")
                                    return@OutlinedButton
                                }
                                onFeedback(inspector.replyHidReport(hidTargetAddress, hidReportType, rptId, bytes))
                            },
                        ) {
                            Text("Reply Report")
                        }
                        OutlinedButton(
                            onClick = { onFeedback(inspector.reportHidError(hidTargetAddress, hidErrorRsp)) },
                        ) {
                            Text("Report Error")
                        }
                        OutlinedButton(
                            onClick = { onFeedback(inspector.connectHidHost(hidTargetAddress)) },
                        ) {
                            Text("Connect Host")
                        }
                    }

                    if (state.hidCallbackLog.isNotEmpty()) {
                        HorizontalDivider()
                        Text("HID Callback Log", style = MaterialTheme.typography.labelMedium)
                        state.hidCallbackLog.asReversed().take(8).forEach { entry ->
                            Text(
                                text = "• $entry",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "BluetoothLeAudio & LC3 Codec Inspector (API 33+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = state.leAudioSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    OutlinedButton(
                        onClick = { onFeedback(inspector.refreshLeAudioState()) },
                    ) {
                        Text("Refresh LE Audio")
                    }

                    if (state.leAudioDevices.isNotEmpty()) {
                        state.leAudioDevices.forEach { dev: LeAudioDeviceInfo ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = "${dev.name} (${dev.address}) · ${dev.connectionStateLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "Group ID=${dev.groupId} (valid=${dev.isValidGroup}) · Lead=${dev.groupLeadDeviceLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Text(
                        text = "BluetoothLeAudioCodecConfig.Builder & BluetoothLeAudioCodecStatus",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LeAudioSampleRateOption.entries.forEach { opt ->
                            FilterChip(
                                selected = leSampleRate == opt,
                                onClick = { leSampleRate = opt },
                                label = { Text(opt.label) },
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LeAudioBitsOption.entries.forEach { opt ->
                            FilterChip(
                                selected = leBits == opt,
                                onClick = { leBits = opt },
                                label = { Text(opt.label) },
                            )
                        }
                        LeAudioChannelOption.entries.forEach { opt ->
                            FilterChip(
                                selected = leChannels == opt,
                                onClick = { leChannels = opt },
                                label = { Text(opt.label) },
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LeAudioFrameDurationOption.entries.forEach { opt ->
                            FilterChip(
                                selected = leFrameDuration == opt,
                                onClick = { leFrameDuration = opt },
                                label = { Text(opt.label) },
                            )
                        }
                        OutlinedTextField(
                            value = leOctetsText,
                            onValueChange = { leOctetsText = it },
                            label = { Text("Octets/Frame") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Button(
                        onClick = {
                            val octets = leOctetsText.trim().toIntOrNull() ?: 100
                            onFeedback(
                                inspector.previewLeAudioCodecStatus(
                                    sampleRate = leSampleRate,
                                    bitsPerSample = leBits,
                                    channelCount = leChannels,
                                    frameDuration = leFrameDuration,
                                    octetsPerFrame = octets,
                                ),
                            )
                        },
                    ) {
                        Text("Inspect LC3 CodecStatus")
                    }

                    state.leAudioCodecStatus?.let { leStatus ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = leStatus.sourceNote,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                leStatus.inputCodecConfig?.let {
                                    LeAudioCodecConfigLine(
                                        prefix = "Input (selectable=${leStatus.isInputSelectable})",
                                        config = it,
                                    )
                                }
                                leStatus.outputCodecConfig?.let {
                                    LeAudioCodecConfigLine(
                                        prefix = "Output (selectable=${leStatus.isOutputSelectable})",
                                        config = it,
                                    )
                                }
                                Text(
                                    text = "Input caps: local=${leStatus.inputLocalCapabilities.size}, selectable=${leStatus.inputSelectableCapabilities.size} · " +
                                        "Output caps: local=${leStatus.outputLocalCapabilities.size}, selectable=${leStatus.outputSelectableCapabilities.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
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
 * Renders a single [BluetoothProfileSnapshot] row with status note and connected device list.
 */
@Composable
private fun ProfileSnapshotRow(profile: BluetoothProfileSnapshot) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = profile.profileName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = profile.statusNote,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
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
 * Displays a decoded [LeAudioCodecConfigSummary] line with all LC3/LE Audio parameters.
 */
@Composable
private fun LeAudioCodecConfigLine(
    prefix: String,
    config: LeAudioCodecConfigSummary,
) {
    Text(
        text = "$prefix: ${config.codecName} [${config.codecTypeLabel} (${config.codecType})] · ${config.codecPriorityLabel} · " +
            "${config.sampleRateLabel}, ${config.bitsPerSampleLabel}, ${config.channelCountLabel}, ${config.frameDurationLabel}, " +
            "octets=${config.octetsPerFrame} (${config.minOctetsPerFrame}..${config.maxOctetsPerFrame})",
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
    )
}
