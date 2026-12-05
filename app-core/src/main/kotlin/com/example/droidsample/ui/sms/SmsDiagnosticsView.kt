package com.example.droidsample.ui.sms

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SmsMessage
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
import com.example.droidsample.sms.MmsArchitectureDocumentation
import com.example.droidsample.sms.MmsAttachmentMetadata
import com.example.droidsample.sms.MmsWapPushReceiver
import com.example.droidsample.sms.RespondViaMessageService
import com.example.droidsample.sms.SmsCarrierConfig
import com.example.droidsample.sms.SmsDiagnosticsHelper
import com.example.droidsample.sms.SmsManagerDiagnostics
import com.example.droidsample.sms.SmsPduDiagnostics
import com.example.droidsample.sms.SubmitPduPreview

/**
 * Composable diagnostics workbench exposing [SmsDiagnosticsHelper] capabilities:
 * [SmsManager] state and carrier configuration inspection, SMSC address updates,
 * app-specific SMS verification tokens, outgoing SubmitPdu encoding, raw PDU decoding/injection,
 * and MMS error code decoding.
 */
@Composable
fun SmsDiagnosticsView(
    diagnosticsHelper: SmsDiagnosticsHelper,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var subIdInput by remember { mutableStateOf("") }
    val parsedSubId = subIdInput.toIntOrNull()

    var managerDiagnostics by remember {
        mutableStateOf<SmsManagerDiagnostics?>(diagnosticsHelper.inspectManagerState(null))
    }
    var directCarrierConfig by remember { mutableStateOf<SmsCarrierConfig?>(null) }

    // SMSC Update state
    var smscInput by remember { mutableStateOf("") }
    var smscUpdateStatus by remember { mutableStateOf<String?>(null) }

    // Verification token state
    var prefixInput by remember { mutableStateOf("") }
    var tokenResult by remember { mutableStateOf<String?>(null) }

    // SubmitPdu preview state
    var pduDestInput by remember { mutableStateOf("+15551234567") }
    var pduMessageInput by remember { mutableStateOf("Hello PDU!") }
    var pduPortInput by remember { mutableStateOf("2948") }
    var isDataPdu by remember { mutableStateOf(false) }
    var statusReportRequested by remember { mutableStateOf(true) }
    var submitPduPreview by remember { mutableStateOf<SubmitPduPreview?>(null) }

    // Raw PDU inspect / inject state
    var rawPduHexInput by remember { mutableStateOf("") }
    var pduFormat by remember { mutableStateOf(SmsMessage.FORMAT_3GPP) }
    var inspectedPdu by remember { mutableStateOf<SmsPduDiagnostics?>(null) }
    var pduActionStatus by remember { mutableStateOf<String?>(null) }

    // MMS Error / Result decoder state
    var selectedMmsErrorCode by remember { mutableIntStateOf(SmsManager.MMS_ERROR_NO_DATA_NETWORK) }
    var mmsHttpStatusInput by remember { mutableStateOf("503") }
    var mmsResultSummary by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SMS & Carrier Diagnostics Lab",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Inspect SmsManager subscription state, carrier MMS/SMS config, SubmitPdu encoding, raw PDUs, and MMS error codes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // SmsManager State & Carrier Config
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.SimCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "SmsManager & Carrier Config",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = {
                                managerDiagnostics = diagnosticsHelper.inspectManagerState(parsedSubId)
                                val mgr = diagnosticsHelper.resolveSmsManager(parsedSubId)
                                directCarrierConfig = diagnosticsHelper.parseCarrierConfig(mgr.carrierConfigValues)
                            }
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Diagnostics")
                        }
                    }

                    OutlinedTextField(
                        value = subIdInput,
                        onValueChange = { subIdInput = it.filter { ch -> ch.isDigit() || ch == '-' } },
                        label = { Text("Subscription ID (blank = default)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                managerDiagnostics = diagnosticsHelper.inspectManagerState(parsedSubId)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Inspect State")
                        }
                        OutlinedButton(
                            onClick = {
                                val mgr = diagnosticsHelper.resolveSmsManager(parsedSubId)
                                directCarrierConfig = diagnosticsHelper.parseCarrierConfig(mgr.carrierConfigValues)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Parse Config")
                        }
                    }

                    managerDiagnostics?.let { diag ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DiagnosticRow("Telephony Hardware", if (diagnosticsHelper.hasTelephonyHardware()) "Available" else "Absent")
                                DiagnosticRow("Resolved Sub ID", diag.subscriptionId.toString())
                                DiagnosticRow("SMSC Address", diag.smscAddress ?: "Unavailable / Restricted")
                                DiagnosticRow("ICC SMS Capacity", diag.smsCapacityOnIcc?.toString() ?: "Unavailable")

                                val cfg = directCarrierConfig ?: diag.carrierConfig
                                cfg?.let { c ->
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Text(
                                        text = "Carrier Config Values",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    DiagnosticRow("MMS Enabled", c.mmsEnabled.toString())
                                    DiagnosticRow("Max MMS Size", "${c.maxMessageSizeBytes / 1024} KB")
                                    DiagnosticRow("Max Image Dim", "${c.maxImageWidth}x${c.maxImageHeight}")
                                    DiagnosticRow("Recipient Limit", c.recipientLimit.toString())
                                    DiagnosticRow("Group MMS / Multipart", "${c.groupMmsEnabled} / ${c.multipartSmsEnabled}")
                                    DiagnosticRow("SMS->MMS Threshold", "${c.smsToMmsTextLengthThreshold} / ${c.smsToMmsTextThreshold}")
                                    DiagnosticRow("Delivery Reports (SMS/MMS)", "${c.smsDeliveryReportEnabled} / ${c.mmsDeliveryReportEnabled}")
                                    DiagnosticRow("Read Report / Attach Audio", "${c.mmsReadReportEnabled} / ${c.allowAttachAudio}")
                                    DiagnosticRow("Subject Max / Alias", "${c.subjectMaxLength} / ${c.aliasEnabled}")
                                    DiagnosticRow("Notify WAP MMSC / Separate", "${c.notifyWapMmscEnabled} / ${c.sendMultipartAsSeparate}")
                                    DiagnosticRow("Content-Disposition", c.supportMmsContentDisposition.toString())
                                    c.userAgent?.let { DiagnosticRow("User-Agent", it) }
                                    c.uaProfUrl?.let { DiagnosticRow("UAProf URL", it) }
                                    c.emailGatewayNumber?.let { DiagnosticRow("Email Gateway", it) }
                                }
                            }
                        }
                    }
                }
            }
        }

        // SMSC Address Updater & Verification Token
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "SMSC & Verification Token Tools",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = smscInput,
                        onValueChange = { smscInput = it },
                        label = { Text("New SMSC Address (API 30+)") },
                        placeholder = { Text("+12063130004") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = {
                            val res = diagnosticsHelper.updateSmscAddress(smscInput.trim(), parsedSubId)
                            smscUpdateStatus = res.fold(
                                onSuccess = { ok -> "SMSC update returned: $ok" },
                                onFailure = { err -> "Failed: ${err.message}" }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Update SMSC Address")
                    }

                    smscUpdateStatus?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }

                    HorizontalDivider()

                    OutlinedTextField(
                        value = prefixInput,
                        onValueChange = { prefixInput = it },
                        label = { Text("Optional Sender Prefix Filter (API 29+)") },
                        placeholder = { Text("AUTH,BANK") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            } else {
                                PendingIntent.FLAG_UPDATE_CURRENT
                            }
                            val pendingIntent = PendingIntent.getBroadcast(
                                context,
                                4041,
                                Intent("com.example.droidsample.sms.VERIFICATION_TOKEN").setPackage(context.packageName),
                                flags
                            )
                            val res = diagnosticsHelper.createVerificationToken(
                                callbackIntent = pendingIntent,
                                prefixes = prefixInput.trim().ifBlank { null },
                                subscriptionId = parsedSubId
                            )
                            tokenResult = res.fold(
                                onSuccess = { token -> "Token: ${token ?: "(null)"}" },
                                onFailure = { err -> "Error: ${err.message}" }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create App-Specific Verification Token")
                    }

                    tokenResult?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // SubmitPdu Encoder & Raw PDU Inspector / Injector
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "PDU Encoder & Decoder Lab",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = pduDestInput,
                        onValueChange = { pduDestInput = it },
                        label = { Text("Destination Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = pduMessageInput,
                        onValueChange = { pduMessageInput = it },
                        label = { Text(if (isDataPdu) "Binary Payload (UTF-8)" else "SMS Message Text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Binary Data SubmitPdu", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = isDataPdu, onCheckedChange = { isDataPdu = it })
                    }

                    if (isDataPdu) {
                        OutlinedTextField(
                            value = pduPortInput,
                            onValueChange = { pduPortInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Destination Port") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Request Status Report", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = statusReportRequested, onCheckedChange = { statusReportRequested = it })
                    }

                    Button(
                        onClick = {
                            submitPduPreview = if (isDataPdu) {
                                val port = (pduPortInput.toIntOrNull() ?: 2948).toShort()
                                diagnosticsHelper.buildDataSubmitPduPreview(
                                    destinationAddress = pduDestInput.trim(),
                                    destinationPort = port,
                                    data = pduMessageInput.toByteArray(Charsets.UTF_8),
                                    statusReportRequested = statusReportRequested
                                )
                            } else {
                                diagnosticsHelper.buildSubmitPduPreview(
                                    destinationAddress = pduDestInput.trim(),
                                    message = pduMessageInput,
                                    statusReportRequested = statusReportRequested
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Build SubmitPdu Preview")
                    }

                    submitPduPreview?.let { preview ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                DiagnosticRow("TP Layer Length", "${preview.tpLayerLength} bytes")
                                DiagnosticRow("SC Address Hex", preview.encodedScAddressHex.ifEmpty { "(default)" })
                                Text("Encoded Message Hex:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = preview.encodedMessageHex,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    OutlinedTextField(
                        value = rawPduHexInput,
                        onValueChange = { rawPduHexInput = it },
                        label = { Text("Raw PDU Hex Bytes (for inspect/inject)") },
                        placeholder = { Text("0791...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = pduFormat == SmsMessage.FORMAT_3GPP,
                            onClick = { pduFormat = SmsMessage.FORMAT_3GPP },
                            label = { Text("3GPP") }
                        )
                        FilterChip(
                            selected = pduFormat == SmsMessage.FORMAT_3GPP2,
                            onClick = { pduFormat = SmsMessage.FORMAT_3GPP2 },
                            label = { Text("3GPP2") }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val bytes = hexToBytes(rawPduHexInput)
                                if (bytes == null) {
                                    pduActionStatus = "Invalid hex string"
                                    inspectedPdu = null
                                } else {
                                    inspectedPdu = diagnosticsHelper.inspectPdu(bytes, pduFormat)
                                    pduActionStatus = if (inspectedPdu == null) "Could not decode PDU" else "PDU decoded"
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Inspect PDU")
                        }
                        OutlinedButton(
                            onClick = {
                                val bytes = hexToBytes(rawPduHexInput)
                                if (bytes == null) {
                                    pduActionStatus = "Invalid hex string"
                                } else {
                                    val res = diagnosticsHelper.injectIncomingPdu(
                                        pduBytes = bytes,
                                        format = pduFormat,
                                        subscriptionId = parsedSubId
                                    )
                                    pduActionStatus = res.fold(
                                        onSuccess = { "PDU injected into framework" },
                                        onFailure = { err -> "Inject failed: ${err.message}" }
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Inject PDU")
                        }
                    }

                    pduActionStatus?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }

                    inspectedPdu?.let { pdu ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                DiagnosticRow("Format / Class", "${pdu.format} / ${pdu.messageClass}")
                                DiagnosticRow("Originating", pdu.originatingAddress ?: "N/A")
                                DiagnosticRow("Recipient", pdu.recipientAddress ?: "N/A")
                                DiagnosticRow("SMSC", pdu.serviceCenterAddress ?: "N/A")
                                DiagnosticRow("Body", pdu.messageBody ?: "(empty)")
                                DiagnosticRow("TP / UserData / PDU", "${pdu.tpLayerLength}B / ${pdu.userDataSizeBytes}B / ${pdu.pduSizeBytes}B")
                                DiagnosticRow("PID / Status", "${pdu.protocolIdentifier} / ${pdu.status}")
                                DiagnosticRow("ICC Status / Index", "${pdu.statusOnIcc} / ${pdu.indexOnIcc}")
                                DiagnosticRow("Flags (Replace/Reply/Report)", "${pdu.isReplace} / ${pdu.isReplyPathPresent} / ${pdu.isStatusReport}")
                                DiagnosticRow("MWI (CPHS/Set/Clear/DontStore)", "${pdu.isCphsMwi}/${pdu.isMwiSet}/${pdu.isMwiClear}/${pdu.isMwiDontStore}")
                                if (pdu.isEmail) {
                                    DiagnosticRow("Email From / Body", "${pdu.emailFrom} / ${pdu.emailBody}")
                                }
                                pdu.pseudoSubject?.let { DiagnosticRow("Pseudo Subject", it) }
                            }
                        }
                    }
                }
            }
        }

        // MMS Error & Result Decoder
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "MMS Error & Result Decoder",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val mmsCodes = remember {
                        listOf(
                            SmsManager.MMS_ERROR_UNSPECIFIED to "Unspecified",
                            SmsManager.MMS_ERROR_INVALID_APN to "Invalid APN",
                            SmsManager.MMS_ERROR_NO_DATA_NETWORK to "No Data",
                            SmsManager.MMS_ERROR_HTTP_FAILURE to "HTTP Fail",
                            SmsManager.MMS_ERROR_MMS_DISABLED_BY_CARRIER to "Carrier Disabled"
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        mmsCodes.forEach { (code, label) ->
                            FilterChip(
                                selected = selectedMmsErrorCode == code,
                                onClick = { selectedMmsErrorCode = code },
                                label = { Text(label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = mmsHttpStatusInput,
                        onValueChange = { mmsHttpStatusInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Simulated HTTP Status Extra") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                mmsResultSummary = diagnosticsHelper.describeMmsError(selectedMmsErrorCode)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Describe Error")
                        }
                        Button(
                            onClick = {
                                val intent = Intent().apply {
                                    mmsHttpStatusInput.toIntOrNull()?.let {
                                        putExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, it)
                                    }
                                    putExtra(SmsManager.EXTRA_MMS_DATA, ByteArray(128))
                                }
                                mmsResultSummary = diagnosticsHelper.extractMmsResultSummary(
                                    resultCode = selectedMmsErrorCode,
                                    intent = intent
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Extract Summary")
                        }
                    }

                    mmsResultSummary?.let { summary ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // MMS Architecture & Manifest Services
        item {
            var showMmsArch by remember { mutableStateOf(false) }
            val sampleAttachment = remember {
                MmsAttachmentMetadata(
                    contentType = "image/jpeg",
                    fileName = "capture_01.jpg",
                    sizeBytes = 245_760L,
                    contentId = "<cid:img01>",
                    contentLocation = "capture_01.jpg"
                )
            }
            val wapPushRegistered = remember(context) {
                try {
                    context.packageManager.getReceiverInfo(
                        ComponentName(context, MmsWapPushReceiver::class.java),
                        0
                    ).enabled
                } catch (_: Exception) {
                    false
                }
            }
            val respondServiceRegistered = remember(context) {
                try {
                    context.packageManager.getServiceInfo(
                        ComponentName(context, RespondViaMessageService::class.java),
                        0
                    ).enabled
                } catch (_: Exception) {
                    false
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "MMS Architecture & Default SMS Role Components",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    DiagnosticRow("MmsWapPushReceiver", if (wapPushRegistered) "Registered" else "Not found")
                    DiagnosticRow("RespondViaMessageService", if (respondServiceRegistered) "Registered" else "Not found")
                    DiagnosticRow(
                        "Sample MmsAttachmentMetadata",
                        "${sampleAttachment.fileName} (${sampleAttachment.contentType}, ${sampleAttachment.sizeBytes / 1024} KB)"
                    )
                    OutlinedButton(
                        onClick = { showMmsArch = !showMmsArch },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (showMmsArch) "Hide MMS Architecture Spec" else "Show MMS Architecture Spec")
                    }
                    if (showMmsArch) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = MmsArchitectureDocumentation.SPECIFICATION_OVERVIEW.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Two-column row displaying a diagnostic label and its formatted value.
 */
@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Parses a hexadecimal string (whitespace-tolerant) into a [ByteArray], returning `null` if invalid.
 */
private fun hexToBytes(hex: String): ByteArray? {
    val clean = hex.replace("\\s+".toRegex(), "")
    if (clean.isEmpty() || clean.length % 2 != 0) return null
    return try {
        ByteArray(clean.length / 2) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    } catch (_: NumberFormatException) {
        null
    }
}
