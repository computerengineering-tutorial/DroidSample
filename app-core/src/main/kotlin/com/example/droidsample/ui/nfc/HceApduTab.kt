package com.example.droidsample.ui.nfc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Live Host Card Emulation (HCE) APDU log tab backed by [com.example.droidsample.nfc.HceApduHistoryRepository].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HceApduTab(
    hardwareStatus: NfcHardwareStatus,
    logs: List<ApduExchangeLog>,
    onRecordSampleExchange: (ApduExchangeLog) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "DroidHostApduService (HCE)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (hardwareStatus.hceSupported) {
                            "HCE is supported. External ISO 14443-4 readers selecting registered AIDs will stream live APDU exchanges below."
                        } else {
                            "This device does not advertise android.hardware.nfc.hce."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Supported AIDs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = {},
                            label = {
                                Text(
                                    text = "Default: ${DroidHostApduService.DEFAULT_AID_HEX}",
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        )
                        AssistChip(
                            onClick = {},
                            label = {
                                Text(
                                    text = "NDEF: ${DroidHostApduService.NDEF_AID_HEX}",
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        )
                    }

                    Text(
                        text = "Simulate Local APDU Entry",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onRecordSampleExchange(
                                    ApduExchangeLog(
                                        timestampMs = System.currentTimeMillis(),
                                        commandHex = "00 A4 04 00 07 F0 01 02 03 04 05 06",
                                        responseHex = "90 00",
                                        statusWord = "90 00",
                                        description = "SELECT AID matched (${DroidHostApduService.DEFAULT_AID_HEX})"
                                    )
                                )
                            }
                        ) {
                            Text("SELECT AID")
                        }
                        OutlinedButton(
                            onClick = {
                                onRecordSampleExchange(
                                    ApduExchangeLog(
                                        timestampMs = System.currentTimeMillis(),
                                        commandHex = "00 B0 00 00 10",
                                        responseHex = "44 72 6F 69 64 53 61 6D 70 6C 65 20 48 43 45 20 90 00",
                                        statusWord = "90 00",
                                        description = "READ BINARY offset=0, len=16"
                                    )
                                )
                            }
                        ) {
                            Text("READ BINARY")
                        }
                        OutlinedButton(
                            onClick = {
                                onRecordSampleExchange(
                                    ApduExchangeLog(
                                        timestampMs = System.currentTimeMillis(),
                                        commandHex = "80 CA 00 00 04 DE AD BE EF",
                                        responseHex = "A1 B2 C3 D4 E5 F6 07 18 29 3A 4B 5C 6D 7E 8F 90 90 00",
                                        statusWord = "90 00",
                                        description = "DroidSample challenge-response (4B challenge)"
                                    )
                                )
                            }
                        ) {
                            Text("Challenge")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "APDU Exchange History (${logs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (logs.isNotEmpty()) {
                    OutlinedButton(onClick = onClearLogs) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
            }
        }

        if (logs.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No APDU exchanges recorded yet. Tap an external NFC reader or use the simulation buttons above.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(logs) { entry ->
                ApduLogCard(
                    entry = entry,
                    formattedTime = timeFormatter.format(Date(entry.timestampMs))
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
    formattedTime: String
) {
    val isOk = entry.statusWord == "90 00"
    val badgeBg = when {
        entry.statusWord.isBlank() -> MaterialTheme.colorScheme.surfaceVariant
        isOk -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeFg = when {
        entry.statusWord.isBlank() -> MaterialTheme.colorScheme.onSurfaceVariant
        isOk -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.statusWord.isNotBlank()) {
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "SW ${entry.statusWord}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = entry.description,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )

            if (entry.commandHex.isNotBlank()) {
                Text(
                    text = "C-APDU: ${entry.commandHex}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.responseHex.isNotBlank()) {
                Text(
                    text = "R-APDU: ${entry.responseHex}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
