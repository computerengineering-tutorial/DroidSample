package com.example.droidsample.ui.enterprise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.enterprise.ImsDiagnosticsLab
import com.example.droidsample.enterprise.ImsMmTelSnapshot
import com.example.droidsample.enterprise.ImsRcsSnapshot

/**
 * Tab displaying subscription selection, [android.telephony.ims.ImsMmTelManager] VoLTE / VoWiFi / VT /
 * Cross-SIM / TTY settings and registration state, plus [android.telephony.ims.ImsRcsManager]
 * registration state and UCE capability info.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImsTelephonyTab(
    lab: ImsDiagnosticsLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var subscriptions by remember(lab) { mutableStateOf(lab.loadSubscriptions()) }
    var selectedSubId by remember(subscriptions) {
        mutableIntStateOf(subscriptions.firstOrNull()?.subscriptionId ?: 1)
    }
    var customSubIdText by remember(selectedSubId) { mutableStateOf(selectedSubId.toString()) }

    var mmTelSnapshot by remember { mutableStateOf<ImsMmTelSnapshot?>(null) }
    var rcsSnapshot by remember { mutableStateOf<ImsRcsSnapshot?>(null) }

    val refreshIms: (Int) -> Unit = remember(lab) {
        { subId ->
            lab.inspectMmTel(subId) { mmTelSnapshot = it }
            lab.inspectRcs(subId) { rcsSnapshot = it }
        }
    }

    LaunchedEffect(selectedSubId) {
        refreshIms(selectedSubId)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Subscription Selector Card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Subscription Selector",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(
                        onClick = {
                            subscriptions = lab.loadSubscriptions()
                            refreshIms(selectedSubId)
                            onShowMessage("Refreshed IMS diagnostics for subId=$selectedSubId")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh IMS diagnostics"
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subscriptions.forEach { option ->
                        FilterChip(
                            selected = selectedSubId == option.subscriptionId,
                            onClick = { selectedSubId = option.subscriptionId },
                            label = {
                                val suffix = if (option.isDefault) " • Default" else ""
                                Text("${option.displayName} (ID ${option.subscriptionId})$suffix")
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customSubIdText,
                        onValueChange = { customSubIdText = it },
                        label = { Text("Custom Subscription ID") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val parsed = customSubIdText.trim().toIntOrNull()
                            if (parsed == null) {
                                onShowMessage("Enter a valid integer subscription ID")
                                return@OutlinedButton
                            }
                            selectedSubId = parsed
                            refreshIms(parsed)
                            onShowMessage("Inspecting subscription ID $parsed")
                        }
                    ) {
                        Text("Inspect")
                    }
                }
            }
        }

        // ImsMmTelManager Card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ImsMmTelManager (VoLTE / VoWiFi / VT)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                val mmTel = mmTelSnapshot
                if (mmTel == null) {
                    Text(
                        text = "Loading MMTEL state...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = {},
                            label = { Text("Reg: ${mmTel.registrationStateLabel}") }
                        )
                        AssistChip(
                            onClick = {},
                            label = { Text("Transport: ${mmTel.transportTypeLabel}") }
                        )
                    }

                    HorizontalDivider()

                    PolicyMetricRow("VoWiFi Mode", mmTel.voWiFiModeLabel)
                    PolicyMetricRow(
                        "Advanced Calling (VoLTE)",
                        mmTel.advancedCallingEnabled.toDisplayString()
                    )
                    PolicyMetricRow(
                        "VoWiFi Setting",
                        mmTel.voWiFiSettingEnabled.toDisplayString()
                    )
                    PolicyMetricRow(
                        "VoWiFi Roaming",
                        mmTel.voWiFiRoamingEnabled.toDisplayString()
                    )
                    PolicyMetricRow(
                        "Video Telephony (VT)",
                        mmTel.vtSettingEnabled.toDisplayString()
                    )
                    PolicyMetricRow(
                        "Cross-SIM Calling (API 33+)",
                        mmTel.crossSimCallingEnabled.toDisplayString()
                    )
                    PolicyMetricRow(
                        "TTY over VoLTE",
                        mmTel.ttyOverVolteEnabled.toDisplayString()
                    )
                    PolicyMetricRow(
                        "ProvisioningManager (API 33+)",
                        if (mmTel.provisioningManagerAvailable) "Available" else "Unavailable"
                    )

                    Text(
                        text = "WFC Error Action: ${mmTel.wfcErrorAction}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (mmTel.diagnostics.isNotEmpty()) {
                        DiagnosticsBanner(
                            title = "MMTEL Diagnostics",
                            messages = mmTel.diagnostics
                        )
                    }
                }
            }
        }

        // ImsRcsManager Card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ImsRcsManager & UCE Capabilities",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                val rcs = rcsSnapshot
                if (rcs == null) {
                    Text(
                        text = "Loading RCS state...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = {},
                            label = { Text("RCS Reg: ${rcs.registrationStateLabel}") }
                        )
                        AssistChip(
                            onClick = {},
                            label = { Text("Transport: ${rcs.transportTypeLabel}") }
                        )
                    }

                    HorizontalDivider()

                    PolicyMetricRow(
                        "UCE Setting Enabled (API 31+)",
                        rcs.uceSettingEnabled.toDisplayString()
                    )

                    Text(
                        text = "UCE Capability Types",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    rcs.capabilityTypesSummary.forEach { cap ->
                        Text(
                            text = "• $cap",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    if (rcs.diagnostics.isNotEmpty()) {
                        DiagnosticsBanner(
                            title = "RCS Diagnostics",
                            messages = rcs.diagnostics
                        )
                    }
                }
            }
        }
    }
}

/** Formats a nullable [Boolean] into a human-readable capability status string. */
private fun Boolean?.toDisplayString(): String = when (this) {
    true -> "Enabled"
    false -> "Disabled"
    null -> "Restricted / Unavailable"
}
