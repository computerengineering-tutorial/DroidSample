package com.example.droidsample.ui.sms

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.VisualVoicemailSmsFilterSettings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.sms.AppVisualVoicemailService
import com.example.droidsample.sms.MmsArchitectureDocumentation
import com.example.droidsample.sms.MmsAttachmentMetadata
import com.example.droidsample.sms.MmsWapPushReceiver
import com.example.droidsample.sms.RespondViaMessageService
import com.example.droidsample.sms.SmsBroadcastReceiver
import com.example.droidsample.sms.SmsCarrierConfig
import com.example.droidsample.sms.SmsDiagnosticsHelper
import com.example.droidsample.sms.SmsManagerDiagnostics
import com.example.droidsample.sms.SmsPduDiagnostics
import com.example.droidsample.sms.SmsSenderHelper
import com.example.droidsample.sms.SubmitPduPreview
import com.example.droidsample.sms.SubscriptionManagerOverview
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchList
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Composable diagnostics workbench exposing [SmsDiagnosticsHelper] capabilities:
 * [SmsManager] state and carrier configuration inspection, SMSC address updates,
 * app-specific SMS verification tokens, outgoing SubmitPdu encoding, raw PDU decoding/injection,
 * and MMS error code decoding.
 */
@Composable
fun SmsDiagnosticsView(
    diagnosticsHelper: SmsDiagnosticsHelper,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var subIdInput by remember { mutableStateOf("") }
    val parsedSubId = subIdInput.toIntOrNull()

    var managerDiagnostics by remember { mutableStateOf<SmsManagerDiagnostics?>(diagnosticsHelper.inspectManagerState(null)) }
    var directCarrierConfig by remember { mutableStateOf<SmsCarrierConfig?>(null) }

    var smscInput by remember { mutableStateOf("") }
    var smscUpdateStatus by remember { mutableStateOf<String?>(null) }
    var prefixInput by remember { mutableStateOf("") }
    var tokenResult by remember { mutableStateOf<String?>(null) }

    var pduDestInput by remember { mutableStateOf("+15551234567") }
    var pduMessageInput by remember { mutableStateOf("Hello PDU!") }
    var pduPortInput by remember { mutableStateOf("2948") }
    var isDataPdu by remember { mutableStateOf(false) }
    var statusReportRequested by remember { mutableStateOf(true) }
    var submitPduPreview by remember { mutableStateOf<SubmitPduPreview?>(null) }

    var rawPduHexInput by remember { mutableStateOf("") }
    var pduFormat by remember { mutableStateOf(SmsMessage.FORMAT_3GPP) }
    var inspectedPdu by remember { mutableStateOf<SmsPduDiagnostics?>(null) }
    var pduActionStatus by remember { mutableStateOf<String?>(null) }

    var selectedMmsErrorCode by remember { mutableIntStateOf(SmsManager.MMS_ERROR_NO_DATA_NETWORK) }
    var mmsHttpStatusInput by remember { mutableStateOf("503") }
    var mmsResultSummary by remember { mutableStateOf<String?>(null) }

    var selectedSmsErrorCode by remember { mutableIntStateOf(SmsManager.RESULT_ERROR_NO_SERVICE) }
    var smsErrorSummary by remember { mutableStateOf<String?>(null) }
    var financialSmsStatus by remember { mutableStateOf<String?>(null) }
    var subOverview by remember { mutableStateOf<SubscriptionManagerOverview?>(diagnosticsHelper.inspectSubscriptions()) }
    var smsActionsLabOutput by remember { mutableStateOf("Tap a button below to inspect SMS intent actions, VVM filter settings, or API 30/31 capabilities.") }

    DisposableEffect(diagnosticsHelper) {
        val listener = diagnosticsHelper.registerSubscriptionListener {
            subOverview = diagnosticsHelper.inspectSubscriptions()
        }
        onDispose {
            diagnosticsHelper.unregisterSubscriptionListener(listener)
        }
    }

    val hasTelephonyHw = remember(diagnosticsHelper) { diagnosticsHelper.hasTelephonyHardware() }
    val mmsCodes = remember {
        listOf(
            SmsManager.MMS_ERROR_UNSPECIFIED to "Unspecified",
            SmsManager.MMS_ERROR_INVALID_APN to "Invalid APN",
            SmsManager.MMS_ERROR_NO_DATA_NETWORK to "No Data",
            SmsManager.MMS_ERROR_HTTP_FAILURE to "HTTP Fail",
            SmsManager.MMS_ERROR_MMS_DISABLED_BY_CARRIER to "Carrier Disabled",
        )
    }

    val sampleAttachment = remember {
        MmsAttachmentMetadata("image/jpeg", "capture_01.jpg", 245_760L, "<cid:img01>", "capture_01.jpg")
    }
    val wapPushRegistered = remember(context) {
        runCatching { context.packageManager.getReceiverInfo(ComponentName(context, MmsWapPushReceiver::class.java), 0).enabled }.getOrDefault(false)
    }
    val respondServiceRegistered = remember(context) {
        runCatching { context.packageManager.getServiceInfo(ComponentName(context, RespondViaMessageService::class.java), 0).enabled }.getOrDefault(false)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "SMS & Carrier Diagnostics Lab",
                subtitle = "SmsManager state, carrier MMS config, SubmitPdu & error decoding",
                icon = Icons.Default.Terminal,
                columns = 2,
                metrics = listOf(
                    LabMetric("Telephony HW", if (hasTelephonyHw) "Available" else "Absent", tone = if (hasTelephonyHw) LabTone.SUCCESS else LabTone.WARNING),
                    LabMetric("Resolved Sub ID", "${managerDiagnostics?.subscriptionId ?: -1}", tone = LabTone.PRIMARY),
                    LabMetric("SMSC Address", managerDiagnostics?.smscAddress ?: "Restricted", tone = LabTone.INFO),
                    LabMetric("ICC Capacity", managerDiagnostics?.smsCapacityOnIcc?.toString() ?: "Unavailable"),
                ),
            )
        }
        item {
            LabSectionCard(
                title = "SmsManager & Carrier Config",
                icon = Icons.Default.SimCard,
                headerAction = {
                    IconButton(onClick = {
                        managerDiagnostics = diagnosticsHelper.inspectManagerState(parsedSubId)
                        directCarrierConfig = diagnosticsHelper.parseCarrierConfig(diagnosticsHelper.resolveSmsManager(parsedSubId).carrierConfigValues)
                    }) { Icon(Icons.Default.Refresh, "Refresh Diagnostics") }
                },
            ) {
                LabTextField(
                    value = subIdInput,
                    onValueChange = { subIdInput = it.filter { ch -> ch.isDigit() || ch == '-' } },
                    label = "Subscription ID (blank = default)",
                    keyboardType = KeyboardType.Number,
                )
                LabQuickActions(
                    "Inspect State" to { managerDiagnostics = diagnosticsHelper.inspectManagerState(parsedSubId) },
                    "Parse Config" to { directCarrierConfig = diagnosticsHelper.parseCarrierConfig(diagnosticsHelper.resolveSmsManager(parsedSubId).carrierConfigValues) },
                    style = LabActionStyle.OUTLINED,
                )
                (directCarrierConfig ?: managerDiagnostics?.carrierConfig)?.let { c ->
                    LabCollapsibleSection("Carrier Config Values", initialExpanded = true) {
                        LabKeyValueList(
                            buildList {
                                add("MMS Enabled" to c.mmsEnabled.toString())
                                add("Max MMS Size" to "${c.maxMessageSizeBytes / 1024} KB")
                                add("Max Image Dim" to "${c.maxImageWidth}x${c.maxImageHeight}")
                                add("Recipient Limit" to c.recipientLimit.toString())
                                add("Group MMS / Multipart" to "${c.groupMmsEnabled} / ${c.multipartSmsEnabled}")
                                add("SMS->MMS Threshold" to "${c.smsToMmsTextLengthThreshold} / ${c.smsToMmsTextThreshold}")
                                add("Delivery Reports (SMS/MMS)" to "${c.smsDeliveryReportEnabled} / ${c.mmsDeliveryReportEnabled}")
                                add("Read Report / Attach Audio" to "${c.mmsReadReportEnabled} / ${c.allowAttachAudio}")
                                add("Subject Max / Alias" to "${c.subjectMaxLength} / ${c.aliasEnabled}")
                                add("Notify WAP MMSC / Separate" to "${c.notifyWapMmscEnabled} / ${c.sendMultipartAsSeparate}")
                                add("Content-Disposition" to c.supportMmsContentDisposition.toString())
                                c.userAgent?.let { add("User-Agent" to it) }
                                c.uaProfUrl?.let { add("UAProf URL" to it) }
                                c.emailGatewayNumber?.let { add("Email Gateway" to it) }
                            },
                            monospace = true,
                        )
                    }
                }
            }
        }
        item {
            LabSectionCard("SMSC & Verification Token Tools", icon = Icons.Default.Key) {
                LabTextField(smscInput, { smscInput = it }, "New SMSC Address (API 30+)", placeholder = "+12063130004")
                LabQuickActions(
                    "Update SMSC Address" to {
                        smscUpdateStatus = diagnosticsHelper.updateSmscAddress(smscInput.trim(), parsedSubId).fold(
                            onSuccess = { "SMSC update returned: $it" },
                            onFailure = { "Failed: ${it.message}" },
                        )
                    },
                    style = LabActionStyle.OUTLINED,
                )
                smscUpdateStatus?.let { LabBanner(it, tone = if (it.startsWith("Failed")) LabTone.ERROR else LabTone.INFO) }
                HorizontalDivider()
                LabTextField(prefixInput, { prefixInput = it }, "Optional Sender Prefix Filter (API 29+)", placeholder = "AUTH,BANK")
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Create App-Specific Verification Token",
                            icon = Icons.Default.Key,
                            onClick = {
                                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                } else {
                                    PendingIntent.FLAG_UPDATE_CURRENT
                                }
                                val pendingIntent = PendingIntent.getBroadcast(
                                    context, 4041, Intent("com.example.droidsample.sms.VERIFICATION_TOKEN").setPackage(context.packageName), flags,
                                )
                                tokenResult = diagnosticsHelper.createVerificationToken(
                                    callbackIntent = pendingIntent,
                                    prefixes = prefixInput.trim().ifBlank { null },
                                    subscriptionId = parsedSubId,
                                ).fold(onSuccess = { "Token: ${it ?: "(null)"}" }, onFailure = { "Error: ${it.message}" })
                            },
                        ),
                    ),
                )
                tokenResult?.let { LabCodeBlock(it, title = "Verification Token") }
            }
        }
        item {
            LabCollapsibleSection("PDU Encoder & Decoder Lab", icon = Icons.Default.Build, initialExpanded = true) {
                LabTextField(pduDestInput, { pduDestInput = it }, "Destination Address")
                LabTextField(pduMessageInput, { pduMessageInput = it }, if (isDataPdu) "Binary Payload (UTF-8)" else "SMS Message Text")
                LabSwitchList(
                    Triple("Binary Data SubmitPdu", isDataPdu) { isDataPdu = it },
                    Triple("Request Status Report", statusReportRequested) { statusReportRequested = it },
                )
                if (isDataPdu) {
                    LabTextField(pduPortInput, { pduPortInput = it.filter(Char::isDigit) }, "Destination Port", keyboardType = KeyboardType.Number)
                }
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Build SubmitPdu Preview",
                            icon = Icons.Default.Build,
                            onClick = {
                                submitPduPreview = if (isDataPdu) {
                                    diagnosticsHelper.buildDataSubmitPduPreview(
                                        destinationAddress = pduDestInput.trim(),
                                        destinationPort = (pduPortInput.toIntOrNull() ?: 2948).toShort(),
                                        data = pduMessageInput.toByteArray(Charsets.UTF_8),
                                        statusReportRequested = statusReportRequested,
                                    )
                                } else {
                                    diagnosticsHelper.buildSubmitPduPreview(pduDestInput.trim(), pduMessageInput, statusReportRequested = statusReportRequested)
                                }
                            },
                        ),
                    ),
                )
                submitPduPreview?.let { preview ->
                    LabKeyValueList(
                        "TP Layer Length" to "${preview.tpLayerLength} bytes",
                        "SC Address Hex" to preview.encodedScAddressHex.ifEmpty { "(default)" },
                        monospace = true,
                    )
                    LabCodeBlock(preview.encodedMessageHex, title = "Encoded Message Hex")
                }
                HorizontalDivider()
                LabTextField(rawPduHexInput, { rawPduHexInput = it }, "Raw PDU Hex Bytes (inspect/inject)", placeholder = "0791...", singleLine = false, monospace = true)
                LabChipSelector(listOf(SmsMessage.FORMAT_3GPP, SmsMessage.FORMAT_3GPP2), pduFormat, { pduFormat = it }, { if (it == SmsMessage.FORMAT_3GPP) "3GPP" else "3GPP2" })
                LabQuickActions(
                    "Inspect PDU" to {
                        val bytes = hexToBytes(rawPduHexInput)
                        if (bytes == null) {
                            pduActionStatus = "Invalid hex string"
                            inspectedPdu = null
                        } else {
                            inspectedPdu = diagnosticsHelper.inspectPdu(bytes, pduFormat)
                            pduActionStatus = if (inspectedPdu == null) "Could not decode PDU" else "PDU decoded"
                        }
                    },
                    "Inject PDU" to {
                        val bytes = hexToBytes(rawPduHexInput)
                        pduActionStatus = if (bytes == null) {
                            "Invalid hex string"
                        } else {
                            diagnosticsHelper.injectIncomingPdu(bytes, pduFormat, subscriptionId = parsedSubId).fold(
                                onSuccess = { "PDU injected into framework" },
                                onFailure = { "Inject failed: ${it.message}" },
                            )
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                pduActionStatus?.let { LabBanner(it, tone = LabTone.INFO) }
                inspectedPdu?.let { pdu ->
                    LabKeyValueList(
                        buildList {
                            add("Format / Class" to "${pdu.format} / ${pdu.messageClass}")
                            add("Originating" to (pdu.originatingAddress ?: "N/A"))
                            add("Recipient" to (pdu.recipientAddress ?: "N/A"))
                            add("SMSC" to (pdu.serviceCenterAddress ?: "N/A"))
                            add("Body" to (pdu.messageBody ?: "(empty)"))
                            add("TP / UserData / PDU" to "${pdu.tpLayerLength}B / ${pdu.userDataSizeBytes}B / ${pdu.pduSizeBytes}B")
                            add("PID / Status" to "${pdu.protocolIdentifier} / ${pdu.status}")
                            add("ICC Status / Index" to "${pdu.statusOnIcc} / ${pdu.indexOnIcc}")
                            add("SIM Status / Index" to "${pdu.statusOnSim} / ${pdu.indexOnSim}")
                            add("Flags (Replace/Reply/Report)" to "${pdu.isReplace} / ${pdu.isReplyPathPresent} / ${pdu.isStatusReport}")
                            add("MWI (CPHS/Set/Clear/DontStore)" to "${pdu.isCphsMwi}/${pdu.isMwiSet}/${pdu.isMwiClear}/${pdu.isMwiDontStore}")
                            if (pdu.isEmail) add("Email From / Body" to "${pdu.emailFrom} / ${pdu.emailBody}")
                            pdu.pseudoSubject?.let { add("Pseudo Subject" to it) }
                        },
                        monospace = true,
                    )
                }
            }
        }
        item {
            LabCollapsibleSection("MMS Error & Result Decoder", icon = Icons.Default.NetworkCheck) {
                LabChipSelector(mmsCodes.map { it.first }, selectedMmsErrorCode, { selectedMmsErrorCode = it }, { code -> mmsCodes.first { it.first == code }.second }, scrollable = true)
                LabTextField(mmsHttpStatusInput, { mmsHttpStatusInput = it.filter(Char::isDigit) }, "Simulated HTTP Status Extra", keyboardType = KeyboardType.Number)
                LabQuickActions(
                    "Describe Error" to { mmsResultSummary = diagnosticsHelper.describeMmsError(selectedMmsErrorCode) },
                    "Extract Summary" to {
                        val intent = Intent().apply {
                            mmsHttpStatusInput.toIntOrNull()?.let { putExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, it) }
                            putExtra(SmsManager.EXTRA_MMS_DATA, ByteArray(128))
                        }
                        mmsResultSummary = diagnosticsHelper.extractMmsResultSummary(selectedMmsErrorCode, intent)
                    },
                )
                mmsResultSummary?.let { LabCodeBlock(it, title = "MMS Result Summary") }
            }
        }
        item {
            LabCollapsibleSection(
                title = "SubscriptionManager & SIM Deep Inspector",
                subtitle = "${subOverview?.activeCount ?: 0} active / ${subOverview?.activeCountMax ?: 0} max",
                icon = Icons.Default.SimCard,
            ) {
                LabQuickActions(
                    "Refresh Subscriptions" to { subOverview = diagnosticsHelper.inspectSubscriptions() },
                    "Probe Financial SMS (API 29+)" to {
                        diagnosticsHelper.queryFinancialSmsMessages(parsedSubId) { result ->
                            financialSmsStatus = result
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                financialSmsStatus?.let { LabBanner(it, tone = LabTone.INFO) }
                subOverview?.let { overview ->
                    if (overview.permissionDenied) {
                        LabBanner("READ_PHONE_STATE required for full SubscriptionInfo list.", tone = LabTone.WARNING)
                    }
                    LabKeyValueList(
                        "Active / Max Slots" to "${overview.activeCount} / ${overview.activeCountMax}",
                        "Default Data SubId" to "${overview.defaultDataSubId}",
                        "Default Voice SubId" to "${overview.defaultVoiceSubId}",
                        "Active Data SubId (API 30+)" to "${overview.activeDataSubId}",
                        "Default SMS Sub Valid" to "${overview.defaultSubValid}",
                        monospace = true,
                    )
                    overview.subscriptions.forEach { sim ->
                        HorizontalDivider()
                        LabKeyValueList(
                            "SubId / Slot / Port" to "${sim.subscriptionId} / ${sim.simSlotIndex} / ${sim.portIndex ?: "N/A"}",
                            "Name / Carrier" to "${sim.displayName} (${sim.carrierName})",
                            "CarrierId / CardId" to "${sim.carrierId ?: "N/A"} / ${sim.cardId ?: "N/A"}",
                            "ISO / MCC-MNC" to "${sim.countryIso} / ${sim.mccString ?: "?"}-${sim.mncString ?: "?"}",
                            "Type / Usage / DataRoam" to "${sim.subscriptionType ?: "N/A"} / ${sim.usageSetting ?: "N/A"} / ${sim.dataRoaming}",
                            "Capabilities" to sim.serviceCapabilities.joinToString(",").ifEmpty { "None" },
                            monospace = true,
                        )
                        LabBooleanList(
                            "Embedded (eSIM)" to sim.isEmbedded,
                            "Opportunistic" to sim.isOpportunistic,
                            "NTN Only (API 35+)" to sim.isOnlyNonTerrestrialNetwork,
                            "Network Roaming" to sim.isNetworkRoaming,
                            "Has Icon Bitmap" to sim.hasIconBitmap,
                            trueLabel = "Yes",
                            falseLabel = "No",
                        )
                    }
                }
            }
        }
        item {
            LabCollapsibleSection("SMS Result Error Decoder", icon = Icons.Default.NetworkCheck) {
                val smsErrorCodes = listOf(
                    SmsManager.RESULT_ERROR_NONE to "NONE",
                    SmsManager.RESULT_ERROR_GENERIC_FAILURE to "GENERIC",
                    SmsManager.RESULT_ERROR_RADIO_OFF to "RADIO_OFF",
                    SmsManager.RESULT_ERROR_NULL_PDU to "NULL_PDU",
                    SmsManager.RESULT_ERROR_NO_SERVICE to "NO_SERVICE",
                    SmsManager.RESULT_ERROR_LIMIT_EXCEEDED to "LIMIT",
                    SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE to "FDN_CHECK",
                    SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED to "SHORT_CODE",
                    SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED to "NEVER_ALLOWED",
                )
                LabChipSelector(
                    options = smsErrorCodes.map { it.first },
                    selected = selectedSmsErrorCode,
                    onSelect = {
                        selectedSmsErrorCode = it
                        smsErrorSummary = diagnosticsHelper.describeSmsResultCode(it)
                    },
                    labelProvider = { code -> smsErrorCodes.first { it.first == code }.second },
                    scrollable = true,
                )
                smsErrorSummary?.let { LabCodeBlock(it, title = "Decoded RESULT_ERROR_*") }
            }
        }
        item {
            LabCollapsibleSection("MMS Architecture & Default Role Components") {
                LabBooleanList(
                    "MmsWapPushReceiver" to wapPushRegistered,
                    "RespondViaMessageService" to respondServiceRegistered,
                    trueLabel = "Registered",
                    falseLabel = "Not found",
                )
                LabKeyValueList(
                    "Attachment" to "${sampleAttachment.fileName} (${sampleAttachment.contentType}, ${LabFormatters.formatBytes(sampleAttachment.sizeBytes)})",
                    "Content-ID" to (sampleAttachment.contentId ?: "N/A"),
                    "Content-Location" to (sampleAttachment.contentLocation ?: "N/A"),
                    monospace = true,
                )
                LabCodeBlock(MmsArchitectureDocumentation.SPECIFICATION_OVERVIEW.trim(), title = "MMS Architecture Spec", maxHeight = 240.dp)
            }
        }
        item {
            LabSectionCard(title = "SMS Actions, MMS & Visual Voicemail", icon = Icons.Default.Terminal) {
                LabQuickActions(
                    "SMS Intent Actions" to {
                        val actions = SmsBroadcastReceiver.getAllSmsIntentActions()
                        smsActionsLabOutput = buildString {
                            append("Telephony.Sms.Intents (${actions.size}):\n")
                            actions.forEach { append("• $it\n") }
                        }.trimEnd()
                    },
                    "VVM Filter Preview" to {
                        smsActionsLabOutput = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val settings = AppVisualVoicemailService.buildSmsFilterSettings(
                                clientPrefix = "//VZWVVM",
                                originatingNumbers = listOf("900080006200"),
                                destinationPort = VisualVoicemailSmsFilterSettings.DESTINATION_PORT_ANY,
                            )
                            buildString {
                                append("VisualVoicemailSmsFilterSettings (API 26+):\n")
                                append("clientPrefix = ${settings.clientPrefix}\n")
                                append("originatingNumbers = ${settings.originatingNumbers}\n")
                                append("destinationPort = ${settings.destinationPort}")
                            }
                        } else {
                            "Requires API 26+ (AppVisualVoicemailService / VisualVoicemailSmsFilterSettings)"
                        }
                    },
                    "API 30/31 Status" to {
                        val api30 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        val api31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        val lenInfo = SmsSenderHelper.calculateNativeSmsLength("DroidSample MMS/SMS probe")
                        smsActionsLabOutput = buildString {
                            append("Device SDK: API ${Build.VERSION.SDK_INT}\n")
                            append("API 30+ (messageId / attribution): ${if (api30) "Available" else "Requires API 30+"}\n")
                            append("  • sendTextMessageWithId / sendMultipartTextMessageWithId\n")
                            append("  • sendMultipartTextMessageWithAttribution\n")
                            append("API 31+ (MMS messageId): ${if (api31) "Available" else "Requires API 31+"}\n")
                            append("  • sendMultimediaMessageWithId / downloadMultimediaMessageWithId\n")
                            append("Native Length Probe: ${lenInfo.encodingLabel}, segments=${lenInfo.segmentCount}, remaining=${lenInfo.codeUnitsRemaining}")
                        }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                LabCodeBlock(text = smsActionsLabOutput, title = "Lab Output")
            }
        }
    }
}

/**
 * Parses a hexadecimal string (whitespace-tolerant) into a [ByteArray], returning `null` if invalid.
 */
private fun hexToBytes(hex: String): ByteArray? {
    val clean = hex.replace("\\s+".toRegex(), "")
    if (clean.isEmpty() || clean.length % 2 != 0) return null
    return runCatching {
        ByteArray(clean.length / 2) { idx -> clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte() }
    }.getOrNull()
}
