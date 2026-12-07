package com.example.droidsample.ui.nfc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.nfc.OmapiApduProbeResult
import com.example.droidsample.nfc.OmapiReaderSnapshot
import com.example.droidsample.nfc.OmapiState
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab for inspecting OMAPI Secure Element readers (`android.se.omapi.*`, API 28+),
 * reading ATR bytes, and probing APDU channels.
 *
 * @property state Current OMAPI service, reader list, and APDU probe state.
 * @property onConnect Callback to bind [android.se.omapi.SEService].
 * @property onRefreshReaders Callback to refresh reader snapshots and ATRs.
 * @property onShutdown Callback to shut down [android.se.omapi.SEService].
 * @property onProbeApdu Callback to open a channel and transmit a test APDU.
 */
@Composable
fun OmapiSecureElementTab(
    state: OmapiState,
    onConnect: () -> Unit,
    onRefreshReaders: () -> Unit,
    onShutdown: () -> Unit,
    onProbeApdu: (readerName: String, aidHex: String, commandHex: String, logicalChannel: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedReaderName by remember(state.readers) {
        mutableStateOf(
            state.readers.firstOrNull { it.secureElementPresent }?.name
                ?: state.readers.firstOrNull()?.name
                ?: "",
        )
    }
    var aidHex by remember { mutableStateOf("A000000151000000") }
    var commandHex by remember { mutableStateOf("80CA9F7F00") }
    var useLogicalChannel by remember { mutableStateOf(true) }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "OMAPI Secure Element (API 28+)",
                subtitle = "android.se.omapi.SEService",
                icon = Icons.Default.Security,
                badge = {
                    LabStatusBadge(
                        text = when {
                            !state.supported -> "API < 28"
                            state.connected -> "Connected"
                            else -> "Disconnected"
                        },
                        tone = when {
                            !state.supported -> LabTone.WARNING
                            state.connected -> LabTone.SUCCESS
                            else -> LabTone.NEUTRAL
                        },
                    )
                },
                headerAction = {
                    IconButton(onClick = onRefreshReaders, enabled = state.supported) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh OMAPI Readers")
                    }
                },
            ) {
                LabBooleanRow("OMAPI Supported", state.supported)
                LabBooleanRow("SEService Connected", state.connected, trueLabel = "Yes", falseLabel = "No")
                LabKeyValueList(
                    "Service Version" to (state.serviceVersion ?: "N/A"),
                    "Discovered Readers" to "${state.readers.size}",
                    monospace = true,
                )
                state.statusMessage?.let { msg ->
                    LabBanner(
                        message = msg,
                        tone = if (state.connected) LabTone.INFO else LabTone.NEUTRAL,
                    )
                }
                LabActionRow(
                    listOf(
                        LabAction(
                            label = if (state.connected) "Reconnect" else "Connect SEService",
                            onClick = onConnect,
                            icon = Icons.Default.PlayArrow,
                            style = LabActionStyle.FILLED,
                            enabled = state.supported,
                        ),
                        LabAction(
                            label = "Shutdown",
                            onClick = onShutdown,
                            icon = Icons.Default.PowerSettingsNew,
                            style = LabActionStyle.OUTLINED,
                            enabled = state.connected,
                        ),
                    ),
                )
            }
        }

        if (state.readers.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.SimCard,
                    title = "No OMAPI Readers Inspected",
                    subtitle = if (state.supported) {
                        "Connect SEService above to enumerate eSE, SIM/UICC, and SD Secure Element readers."
                    } else {
                        "OMAPI requires Android 9 (API 28) or higher."
                    },
                )
            }
        } else {
            items(state.readers, key = { it.name }) { reader ->
                OmapiReaderCard(reader = reader)
            }
        }

        item {
            LabSectionCard(
                title = "APDU Channel Probe",
                subtitle = "Open logical/basic channel & transmit C-APDU",
                icon = Icons.Default.SimCard,
            ) {
                if (state.readers.isNotEmpty()) {
                    LabChipSelector(
                        options = state.readers.map { it.name },
                        selected = selectedReaderName,
                        onSelect = { selectedReaderName = it },
                        labelProvider = { it },
                        scrollable = true,
                    )
                } else {
                    LabTextField(
                        value = selectedReaderName,
                        onValueChange = { selectedReaderName = it },
                        label = "Reader Name",
                        placeholder = "eSE1 / SIM1",
                        monospace = true,
                    )
                }
                LabTextField(
                    value = aidHex,
                    onValueChange = { aidHex = it },
                    label = "Target AID (Hex, optional)",
                    monospace = true,
                )
                LabTextField(
                    value = commandHex,
                    onValueChange = { commandHex = it },
                    label = "Command APDU (Hex)",
                    monospace = true,
                )
                LabSwitchRow(
                    title = "Use Logical Channel",
                    checked = useLogicalChannel,
                    onCheckedChange = { useLogicalChannel = it },
                    subtitle = "Off = Basic Channel (Channel 0)",
                )
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Transmit APDU",
                            onClick = {
                                onProbeApdu(selectedReaderName, aidHex, commandHex, useLogicalChannel)
                            },
                            icon = Icons.Default.PlayArrow,
                            enabled = state.connected && selectedReaderName.isNotBlank(),
                        ),
                    ),
                )

                state.lastProbe?.let { probe ->
                    OmapiProbeResultCard(probe = probe)
                }
            }
        }
    }
}

/**
 * Renders a single [OmapiReaderSnapshot] with presence badge, ATR hex, and any error.
 */
@Composable
private fun OmapiReaderCard(reader: OmapiReaderSnapshot) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(DroidSpacing.tileCorner),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = reader.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                LabStatusBadge(
                    text = if (reader.secureElementPresent) "SE Present" else "Empty",
                    tone = if (reader.secureElementPresent) LabTone.SUCCESS else LabTone.NEUTRAL,
                )
            }
            reader.atrHex?.let { atr ->
                LabCodeBlock(text = atr, title = "Answer-To-Reset (ATR)")
            }
            reader.error?.let { err ->
                LabBanner(message = err, tone = LabTone.WARNING)
            }
        }
    }
}

/**
 * Renders the latest [OmapiApduProbeResult] including channel type, select response, and response APDU.
 */
@Composable
private fun OmapiProbeResultCard(probe: OmapiApduProbeResult) {
    LabBanner(
        title = "${probe.readerName} (${probe.channelType})",
        message = probe.message,
        tone = if (probe.success) LabTone.SUCCESS else LabTone.ERROR,
    )
    probe.selectResponseHex?.takeIf { it.isNotBlank() }?.let { selectResp ->
        LabCodeBlock(text = selectResp, title = "SELECT Response")
    }
    if (probe.responseHex.isNotBlank()) {
        LabCodeBlock(text = probe.responseHex, title = "R-APDU")
    }
}
