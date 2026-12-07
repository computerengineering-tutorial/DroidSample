package com.example.droidsample.ui.nfc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.nfc.ApduExchangeLog
import com.example.droidsample.nfc.DroidHostApduService
import com.example.droidsample.nfc.NfcHardwareStatus
import com.example.droidsample.nfc.PollingFrameLog
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Live Host Card Emulation (HCE) APDU log tab backed by [com.example.droidsample.nfc.HceApduHistoryRepository].
 */
@Composable
fun HceApduTab(
    hardwareStatus: NfcHardwareStatus,
    logs: List<ApduExchangeLog>,
    pollingFrames: List<PollingFrameLog> = emptyList(),
    onRecordSampleExchange: (ApduExchangeLog) -> Unit,
    onClearLogs: () -> Unit,
    onClearPollingFrames: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val sampleTemplates = remember {
        listOf(
            "SELECT AID" to ApduExchangeLog(
                timestampMs = 0L,
                commandHex = "00 A4 04 00 07 F0 01 02 03 04 05 06",
                responseHex = "90 00",
                statusWord = "90 00",
                description = "SELECT AID matched (${DroidHostApduService.DEFAULT_AID_HEX})",
            ),
            "READ BINARY" to ApduExchangeLog(
                timestampMs = 0L,
                commandHex = "00 B0 00 00 10",
                responseHex = "44 72 6F 69 64 53 61 6D 70 6C 65 20 48 43 45 20 90 00",
                statusWord = "90 00",
                description = "READ BINARY offset=0, len=16",
            ),
            "Challenge" to ApduExchangeLog(
                timestampMs = 0L,
                commandHex = "80 CA 00 00 04 DE AD BE EF",
                responseHex = "A1 B2 C3 D4 E5 F6 07 18 29 3A 4B 5C 6D 7E 8F 90 90 00",
                statusWord = "90 00",
                description = "DroidSample challenge-response (4B challenge)",
            ),
        )
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "DroidHostApduService (HCE)",
                icon = Icons.Default.Terminal,
                badge = {
                    LabStatusBadge(
                        text = if (hardwareStatus.hceSupported) "Supported" else "Unsupported",
                        tone = if (hardwareStatus.hceSupported) LabTone.SUCCESS else LabTone.WARNING,
                    )
                },
            ) {
                LabBanner(
                    message = if (hardwareStatus.hceSupported) {
                        "External ISO 14443-4 readers selecting registered AIDs stream live APDU exchanges below."
                    } else {
                        "This device does not advertise android.hardware.nfc.hce."
                    },
                    tone = if (hardwareStatus.hceSupported) LabTone.INFO else LabTone.WARNING,
                )
                LabKeyValueList(
                    "Default AID" to DroidHostApduService.DEFAULT_AID_HEX,
                    "NDEF AID" to DroidHostApduService.NDEF_AID_HEX,
                    monospace = true,
                    copyable = true,
                )
                Text("Simulate Local APDU Entry", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LabQuickActions(
                    *sampleTemplates.map { (label, template) ->
                        label to { onRecordSampleExchange(template.copy(timestampMs = System.currentTimeMillis())) }
                    }.toTypedArray(),
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("APDU Exchange History (${logs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (logs.isNotEmpty()) {
                    IconButton(onClick = onClearLogs) {
                        Icon(Icons.Default.Delete, contentDescription = "Clear APDU logs")
                    }
                }
            }
        }

        if (logs.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.Terminal,
                    title = "No APDU Exchanges Yet",
                    subtitle = "Tap an external NFC reader or use the simulation buttons above.",
                )
            }
        } else {
            items(logs) { entry ->
                ApduLogCard(
                    entry = entry,
                    formattedTime = LabFormatters.formatTimestamp(entry.timestampMs),
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "Polling Loop Frames (API 35+)",
                subtitle = "${pollingFrames.size} frame(s) captured via processPollingFrames",
                initialExpanded = pollingFrames.isNotEmpty(),
                badge = {
                    LabStatusBadge(
                        text = if (hardwareStatus.observeModeEnabled) "Observe ON" else "${pollingFrames.size}",
                        tone = if (pollingFrames.isNotEmpty()) LabTone.INFO else LabTone.NEUTRAL,
                    )
                },
            ) {
                val formattedFrames = pollingFrames.map { frame ->
                    val time = LabFormatters.formatTimestamp(frame.timestampMs)
                    val auto = if (frame.triggeredAutoTransact) " autoTx=true" else ""
                    "[$time] ${frame.frameType} gain=${frame.vendorSpecificGain}$auto ts=${frame.deviceTimestampNs}ns data=${frame.dataHex.ifBlank { "-" }}"
                }
                LabLogConsole(
                    title = "PollingFrame Stream",
                    logs = formattedFrames,
                    onClear = if (pollingFrames.isNotEmpty()) onClearPollingFrames else null,
                    emptyMessage = "No polling frames observed yet (requires API 35+ & Observe Mode or active HCE polling).",
                )
            }
        }
    }
}

/**
 * Card displaying an APDU exchange log [entry], its timestamp, and status word badge.
 */
@Composable
private fun ApduLogCard(
    entry: ApduExchangeLog,
    formattedTime: String,
) {
    val swTone = when {
        entry.statusWord.isBlank() -> LabTone.NEUTRAL
        entry.statusWord == "90 00" -> LabTone.SUCCESS
        else -> LabTone.ERROR
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(formattedTime, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (entry.statusWord.isNotBlank()) LabStatusBadge("SW ${entry.statusWord}", tone = swTone)
            }
            Text(entry.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (entry.commandHex.isNotBlank()) {
                Text("C-APDU: ${entry.commandHex}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (entry.responseHex.isNotBlank()) {
                Text("R-APDU: ${entry.responseHex}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
