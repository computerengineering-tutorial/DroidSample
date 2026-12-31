package com.example.droidsample.ui.sms

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.sms.NativeSmsLengthInfo
import com.example.droidsample.sms.SimSubscription
import com.example.droidsample.sms.SmsDispatchRecord
import com.example.droidsample.sms.SmsEncodingInfo
import com.example.droidsample.sms.SmsSenderHelper
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState

/**
 * Dispatch mode options supported by [SmsComposerView].
 *
 * @property label Human-readable chip label for the dispatch mode.
 */
enum class SmsDispatchMode(val label: String) {
    /** Standard multipart GSM/UCS-2 SMS via [android.telephony.SmsManager]. */
    STANDARD("Standard SMS"),

    /** Transient non-persisted SMS introduced in Android 9 (API 28+). */
    TRANSIENT("Transient (API 28+)"),

    /** Binary port-addressed data SMS dispatch. */
    DATA("Binary Data SMS"),
}

/** Preset SMS sample payloads for quick encoding & segmentation testing. */
private val SMS_PRESETS = listOf(
    "GSM 7-bit" to "Hello from Android DroidSample! Testing standard 7-bit GSM SMS dispatch.",
    "Unicode Hindi" to "नमस्ते! एंड्रॉइड से यूनिकोड एसएमएस टेस्ट संदेश। (Hindi Unicode UCS-2)",
    "Emoji UCS-2" to "Rocket launch test! 🚀🛰️🌌 Traveling beyond Mars with full telemetry enabled! 🔥",
    "Long Multipart" to "This is a long multipart SMS message designed to exceed the standard 160 character boundary. In GSM 7-bit encoding, when a message exceeds 160 characters, it is automatically fragmented into individual segments of 153 characters each. The cellular modem injects a 6-byte User Data Header (UDH) in each segment to allow the receiving terminal to assemble the message transparently!",
)

/**
 * Composable screen for composing and dispatching SMS messages with SIM selection,
 * encoding/segment calculation, native length diagnostics, and a dispatch history list.
 */
@Composable
fun SmsComposerView(
    smsSenderHelper: SmsSenderHelper,
    modifier: Modifier = Modifier,
) {
    var recipient by remember { mutableStateOf("") }
    var messageText by remember { mutableStateOf("") }
    var selectedSim by remember { mutableStateOf<SimSubscription?>(null) }
    var dispatchMode by remember { mutableStateOf(SmsDispatchMode.STANDARD) }
    var dataPortInput by remember { mutableStateOf("2948") }
    var use7BitOnlyNative by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val permissionState = rememberLabPermissionState(
        listOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE),
    )
    val hasSendPermission = Manifest.permission.SEND_SMS !in permissionState.missingPermissions
    val hasPhoneStatePermission = Manifest.permission.READ_PHONE_STATE !in permissionState.missingPermissions

    val simCards = remember(hasPhoneStatePermission) { smsSenderHelper.getAvailableSimCards() }
    val dispatchHistory by smsSenderHelper.dispatchHistory.collectAsState()
    val resolvedManagerSubId = remember(selectedSim) {
        smsSenderHelper.getSmsManager(selectedSim?.subscriptionId).subscriptionId
    }

    LaunchedEffect(simCards) {
        if (selectedSim == null && simCards.isNotEmpty()) {
            selectedSim = simCards.find { it.isDefaultSms } ?: simCards.first()
        }
    }

    val encodingInfo: SmsEncodingInfo = remember(messageText) { SmsSenderHelper.calculateSmsEncoding(messageText) }
    val nativeLengthInfo: NativeSmsLengthInfo = remember(messageText, use7BitOnlyNative) {
        SmsSenderHelper.calculateNativeSmsLength(messageText, use7BitOnly = use7BitOnlyNative)
    }

    LabTabPage(modifier = modifier) {
        if (!hasSendPermission) {
            item {
                LabBanner(
                    title = "SEND_SMS Permission Missing",
                    message = "Use the permission banner above to grant SEND_SMS before dispatching messages.",
                    tone = LabTone.WARNING,
                )
            }
        }
        item {
            LabMetricCard(
                title = "Encoding & Segment Telemetry",
                subtitle = "GSM 7-bit, UCS-2 Unicode & multipart splitting",
                icon = if (encodingInfo.isUnicode) Icons.Default.Language else Icons.Default.TextFields,
                columns = 2,
                badge = {
                    LabStatusBadge(
                        text = "${encodingInfo.segmentCount} ${if (encodingInfo.segmentCount == 1) "Segment" else "Multipart"}",
                        tone = if (encodingInfo.segmentCount == 1) LabTone.SUCCESS else LabTone.WARNING,
                    )
                },
                metrics = listOf(
                    LabMetric("Encoding", encodingInfo.encodingName, tone = if (encodingInfo.isUnicode) LabTone.WARNING else LabTone.INFO),
                    LabMetric("Characters", "${encodingInfo.characterCount}", tone = LabTone.PRIMARY),
                    LabMetric("Left in Seg", "${encodingInfo.remainingInCurrentSegment} / ${encodingInfo.segmentLimit}"),
                    LabMetric("Manager SubId", "$resolvedManagerSubId"),
                ),
            )
        }
        if (encodingInfo.isUnicode) {
            item {
                LabBanner(
                    message = "UCS-2 Unicode reduces limit from 160 to 70 chars (67 chars/segment when multipart).",
                    tone = LabTone.WARNING,
                )
            }
        }
        item {
            LabCollapsibleSection(
                title = "Native SmsMessage.calculateLength",
                subtitle = "${nativeLengthInfo.encodingLabel} · ${nativeLengthInfo.segmentCount} seg(s)",
            ) {
                LabSwitchRow("7-bit only", use7BitOnlyNative, { use7BitOnlyNative = it })
                LabKeyValueList(
                    "Encoding Type" to "${nativeLengthInfo.encodingType}",
                    "Segments" to "${nativeLengthInfo.segmentCount}",
                    "Code Units" to "${nativeLengthInfo.codeUnitCount}",
                    "Remaining" to "${nativeLengthInfo.codeUnitsRemaining}",
                    "Max Bytes / UDH" to "${nativeLengthInfo.maxUserDataBytes} / ${nativeLengthInfo.maxUserDataBytesWithHeader}",
                    "Max Septets / UDH" to "${nativeLengthInfo.maxUserDataSeptets} / ${nativeLengthInfo.maxUserDataSeptetsWithHeader}",
                    monospace = true,
                )
            }
        }
        item {
            LabSectionCard("Compose & Dispatch SMS", subtitle = "SIM routing & message presets", icon = Icons.Default.SimCard) {
                if (simCards.isEmpty()) {
                    LabBanner("Default System SIM (No multi-SIM detected or READ_PHONE_STATE ungranted)", tone = LabTone.NEUTRAL)
                } else {
                    LabChipSelector(
                        options = simCards,
                        selected = selectedSim ?: simCards.first(),
                        onSelect = { selectedSim = it },
                        labelProvider = { "Slot ${it.slotIndex}: ${it.displayName} (${it.carrierName})" },
                        scrollable = true,
                    )
                }
                LabTextField(recipient, { recipient = it }, "Recipient Phone Number", placeholder = "+15551234567", keyboardType = KeyboardType.Phone)
                LabQuickActions(
                    *SMS_PRESETS.map { (label, body) -> label to { messageText = body } }.toTypedArray(),
                    style = LabActionStyle.OUTLINED,
                )
                LabTextField(messageText, { messageText = it }, "Message Content", placeholder = "Type an SMS message...", singleLine = false)
                LabChipSelector(SmsDispatchMode.entries, dispatchMode, { dispatchMode = it }, { it.label }, scrollable = true)
                if (dispatchMode == SmsDispatchMode.DATA) {
                    LabTextField(dataPortInput, { dataPortInput = it.filter(Char::isDigit) }, "Destination Port (Binary Data SMS)", placeholder = "2948", keyboardType = KeyboardType.Number)
                }
                LabActionRow(
                    listOf(
                        LabAction(
                            label = when (dispatchMode) {
                                SmsDispatchMode.STANDARD -> "Send SMS (${encodingInfo.segmentCount} ${if (encodingInfo.segmentCount == 1) "part" else "parts"})"
                                SmsDispatchMode.TRANSIENT -> "Send Transient SMS"
                                SmsDispatchMode.DATA -> "Send Data SMS (Port ${dataPortInput.ifBlank { "2948" }})"
                            },
                            icon = Icons.AutoMirrored.Filled.Send,
                            style = LabActionStyle.FILLED,
                            enabled = hasSendPermission && recipient.isNotBlank() && messageText.isNotBlank(),
                            onClick = {
                                if (recipient.isBlank()) {
                                    statusMessage = "Please enter a valid recipient phone number"
                                    isError = true
                                    return@LabAction
                                }
                                if (messageText.isBlank()) {
                                    statusMessage = "Please enter a message"
                                    isError = true
                                    return@LabAction
                                }
                                val result = when (dispatchMode) {
                                    SmsDispatchMode.STANDARD -> smsSenderHelper.sendSms(recipient.trim(), messageText, selectedSim?.subscriptionId)
                                    SmsDispatchMode.TRANSIENT -> smsSenderHelper.sendTextMessageTransient(recipient.trim(), messageText, selectedSim?.subscriptionId)
                                    SmsDispatchMode.DATA -> smsSenderHelper.sendDataSms(
                                        destinationAddress = recipient.trim(),
                                        destinationPort = (dataPortInput.toIntOrNull() ?: 2948).toShort(),
                                        data = messageText.toByteArray(Charsets.UTF_8),
                                        subscriptionId = selectedSim?.subscriptionId,
                                    )
                                }
                                if (result.isSuccess) {
                                    statusMessage = "${dispatchMode.label} dispatched to cellular network!"
                                    isError = false
                                } else {
                                    statusMessage = "Failed: ${result.exceptionOrNull()?.message}"
                                    isError = true
                                }
                            },
                        ),
                    ),
                )
                statusMessage?.let { LabBanner(it, tone = if (isError) LabTone.ERROR else LabTone.SUCCESS) }
            }
        }
        item {
            LabSectionCard(
                title = "Outbox & Delivery Receipts",
                headerAction = {
                    if (dispatchHistory.isNotEmpty()) {
                        TextButton(onClick = { smsSenderHelper.clearHistory() }) { Text("Clear") }
                    }
                },
            ) {
                if (dispatchHistory.isEmpty()) {
                    LabEmptyState(Icons.AutoMirrored.Filled.Send, "No Dispatched SMS", "No dispatched SMS messages yet in this session.")
                } else {
                    Text("${dispatchHistory.size} dispatched record(s) this session", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(dispatchHistory) { DispatchRecordItem(it) }
    }
}

/**
 * Card displaying a single dispatched SMS record with recipient, segment count, message preview,
 * and sent/delivery statuses.
 */
@Composable
fun DispatchRecordItem(record: SmsDispatchRecord) {
    LabSectionCard(
        title = "To: ${record.address}",
        subtitle = LabFormatters.formatTimestamp(record.timestamp, withDate = true),
        badge = {
            LabStatusBadge(
                text = if (record.isMultipart) "${record.segments} parts (Multipart)" else "${record.segments} part",
                tone = LabTone.NEUTRAL,
            )
        },
    ) {
        Text(record.message, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabStatusBadge("Sent: ${record.sentStatus}", LabTone.PRIMARY)
            LabStatusBadge("Delivery: ${record.deliveryStatus}", if (record.deliveryStatus.contains("Delivered")) LabTone.SUCCESS else LabTone.NEUTRAL)
        }
        record.errorMessage?.let { err ->
            LabBanner(err, tone = LabTone.ERROR)
        }
    }
}
