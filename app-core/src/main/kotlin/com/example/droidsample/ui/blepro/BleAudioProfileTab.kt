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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
