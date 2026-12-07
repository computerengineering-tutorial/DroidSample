package com.example.droidsample.ui.sms

import android.Manifest
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.sms.MmsMetadataHelper
import com.example.droidsample.sms.MmsNotification
import com.example.droidsample.sms.ReceivedSms
import com.example.droidsample.sms.SmsBroadcastReceiver
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTabBar
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState

/**
 * Composable view that monitors incoming SMS broadcasts and WAP Push MMS notifications in real
 * time, with runtime permission handling and tabbed switching between SMS and MMS lists.
 */
@Composable
fun SmsMonitorView(
    mmsHelper: MmsMetadataHelper,
    modifier: Modifier = Modifier,
) {
    val receivedSmsList by SmsBroadcastReceiver.receivedHistoryState.collectAsState()
    val mmsNotifications by mmsHelper.mmsNotifications.collectAsState()
    var showMmsTab by remember { mutableStateOf(false) }

    val permissionState = rememberLabPermissionState(
        listOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_WAP_PUSH),
    )

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Live Cellular Broadcast Monitor",
                subtitle = "Real-time Telephony.SMS_RECEIVED & WAP_PUSH_RECEIVED PDUs",
                icon = Icons.Default.Sensors,
                columns = 2,
                metrics = listOf(
                    LabMetric("SMS Events", "${receivedSmsList.size}", Icons.Default.Sms, LabTone.PRIMARY),
                    LabMetric("MMS WAP Push", "${mmsNotifications.size}", Icons.Default.Attachment, LabTone.INFO),
                ),
            )
        }
        if (Manifest.permission.RECEIVE_SMS in permissionState.missingPermissions) {
            item {
                LabPermissionBanner(
                    state = permissionState,
                    title = "RECEIVE_SMS Permission Needed",
                    description = "Required to catch incoming SMS broadcasts from other phones.",
                )
            }
        }
        item {
            LabSectionCard("Simulation & Injector Tools", icon = Icons.Default.Sensors) {
                LabQuickActions(
                    "Inject SMS" to {
                        SmsBroadcastReceiver.simulateIncomingSms(
                            sender = "+1 (800) 555-0199",
                            body = "Your one-time authorization code is 591823. Valid for 5 minutes.",
                            subscriptionId = 1,
                        )
                    },
                    "Inject MMS Push" to {
                        mmsHelper.simulateMmsNotification(
                            from = "+1 (415) 555-8833",
                            subject = "Invoice_Q3.pdf",
                            contentUrl = "https://mmsc.carrier.com/mms/v3/file_77418",
                        )
                    },
                    "Clear All" to {
                        if (showMmsTab) mmsHelper.clearNotifications() else SmsBroadcastReceiver.clearHistory()
                    },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }
        item {
            LabTabBar(
                tabs = listOf(
                    LabTab("SMS Events", badge = "${receivedSmsList.size}"),
                    LabTab("MMS WAP Push", badge = "${mmsNotifications.size}"),
                ),
                selectedTabIndex = if (showMmsTab) 1 else 0,
                onSelectTab = { showMmsTab = it == 1 },
            )
        }
        if (!showMmsTab) {
            if (receivedSmsList.isEmpty()) {
                item {
                    LabEmptyState(
                        icon = Icons.Default.Inbox,
                        title = "Listening for SMS_RECEIVED broadcasts...",
                        subtitle = "Use Inject SMS above or send an SMS from an emulator/device.",
                    )
                }
            } else {
                items(receivedSmsList) { ReceivedSmsCard(it) }
            }
        } else {
            if (mmsNotifications.isEmpty()) {
                item {
                    LabEmptyState(
                        icon = Icons.Default.Attachment,
                        title = "No WAP Push MMS Notifications",
                        subtitle = "Use Inject MMS Push above to simulate an incoming WAP Push payload.",
                    )
                }
            } else {
                items(mmsNotifications) { MmsNotificationCard(it) }
            }
        }
    }
}

/**
 * Card displaying a received SMS message with sender, format/PDU badge, body, timestamp,
 * subscription ID, optional SMSC address, and an expandable raw PDU hex viewer.
 */
@Composable
fun ReceivedSmsCard(sms: ReceivedSms) {
    val formattedDate = remember(sms.timestamp) { LabFormatters.formatTimestamp(sms.timestamp, withDate = true) }
    LabSectionCard(
        title = sms.sender,
        subtitle = "$formattedDate · SubId ${sms.subscriptionId}",
        icon = Icons.Default.PhoneIphone,
        badge = { LabStatusBadge("${sms.format.uppercase()} (${sms.pduCount} PDU)", LabTone.PRIMARY) },
    ) {
        Text(sms.body, style = MaterialTheme.typography.bodyMedium)
        LabKeyValueList(
            buildList {
                add("Message ID" to sms.id)
                add("User Data Size" to LabFormatters.formatBytes(sms.userDataSizeBytes.toLong()))
                add("Status Report" to if (sms.isStatusReport) "Yes" else "No")
                add("MWI (CPHS/Set/Clear/NoStore)" to "${sms.isCphsMwi}/${sms.mwiSet}/${sms.mwiClear}/${sms.mwiDontStore}")
                sms.serviceCenterAddress?.let { add("SMSC" to it) }
            },
            monospace = true,
        )
        if (sms.rawPduHexList.isNotEmpty()) {
            LabCollapsibleSection("Raw PDU Bytes (${sms.rawPduHexList.size} part(s))") {
                sms.rawPduHexList.forEachIndexed { idx, hex ->
                    LabCodeBlock(hex, title = "PDU #$idx (${hex.length / 2} bytes)")
                }
            }
        }
    }
}

/**
 * Card displaying metadata for an incoming WAP Push MMS notification, including version, sender,
 * optional subject, content location URL, size, and transaction ID.
 */
@Composable
fun MmsNotificationCard(mms: MmsNotification) {
    LabSectionCard(
        title = mms.from,
        subtitle = mms.subject?.let { "Subject: $it" } ?: "MMS Notification (WAP Push)",
        icon = Icons.Default.Attachment,
        tone = LabTone.INFO,
        badge = { LabStatusBadge("MMS v${mms.mmsVersion}", LabTone.INFO) },
    ) {
        LabKeyValueList(
            "Notification ID" to mms.id,
            "Message Type" to "0x%02X".format(mms.messageType),
            "MMSC Location URL" to mms.contentLocationUrl,
            "Size" to LabFormatters.formatBytes(mms.messageSizeBytes),
            "Expiry" to "${mms.expirySeconds}s",
            "Received" to LabFormatters.formatTimestamp(mms.receivedTimestamp, withDate = true),
            "TX ID" to mms.transactionId,
            monospace = true,
            copyable = true,
        )
    }
}
