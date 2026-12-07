package com.example.droidsample.ui.enterprise

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.droidsample.enterprise.ImsDiagnosticsLab
import com.example.droidsample.enterprise.ImsMmTelSnapshot
import com.example.droidsample.enterprise.ImsRcsSnapshot
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab displaying subscription selection, [android.telephony.ims.ImsMmTelManager] VoLTE / VoWiFi / VT /
 * Cross-SIM / TTY settings and registration state, plus [android.telephony.ims.ImsRcsManager]
 * registration state and UCE capability info.
 */
@Composable
fun ImsTelephonyTab(
    lab: ImsDiagnosticsLab,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var subscriptions by remember(lab) { mutableStateOf(lab.loadSubscriptions()) }
    var selectedSubId by remember(subscriptions) {
        mutableIntStateOf(subscriptions.firstOrNull()?.subscriptionId ?: 1)
    }
    var customSubIdText by remember(selectedSubId) { mutableStateOf(selectedSubId.toString()) }
    var mmTelSnapshot by remember { mutableStateOf<ImsMmTelSnapshot?>(null) }
    var rcsSnapshot by remember { mutableStateOf<ImsRcsSnapshot?>(null) }
    var liveCallbacksEnabled by remember { mutableStateOf(false) }
    var wfcReceiverEnabled by remember { mutableStateOf(false) }
    val imsEventLogs = remember { mutableStateListOf<String>() }

    val refreshIms: (Int) -> Unit = remember(lab) {
        { subId ->
            lab.inspectMmTel(subId) { mmTelSnapshot = it }
            lab.inspectRcs(subId) { rcsSnapshot = it }
        }
    }

    LaunchedEffect(selectedSubId) { refreshIms(selectedSubId) }

    DisposableEffect(liveCallbacksEnabled, selectedSubId, lab) {
        if (!liveCallbacksEnabled) {
            onDispose {}
        } else {
            val unregisterMmTel = lab.registerMmTelCallbacks(selectedSubId) { event ->
                imsEventLogs.add(0, event)
            }
            val unregisterRcs = lab.registerRcsCallbacks(selectedSubId) { event ->
                imsEventLogs.add(0, event)
            }
            onDispose {
                unregisterMmTel()
                unregisterRcs()
            }
        }
    }

    DisposableEffect(wfcReceiverEnabled, lab) {
        if (!wfcReceiverEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onDispose {}
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    imsEventLogs.add(0, "WFC Broadcast: ${intent.action} (${intent.extras?.keySet()?.joinToString().orEmpty()})")
                }
            }
            val filter = lab.buildWfcErrorIntentFilter()
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            imsEventLogs.add(0, "Registered WFC Error BroadcastReceiver (${filter.getAction(0)})")
            onDispose {
                runCatching { context.unregisterReceiver(receiver) }
                imsEventLogs.add(0, "Unregistered WFC Error BroadcastReceiver")
            }
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "IMS Overview (subId=$selectedSubId)",
                icon = Icons.Default.Call,
                columns = 2,
                headerAction = {
                    IconButton(onClick = {
                        subscriptions = lab.loadSubscriptions()
                        refreshIms(selectedSubId)
                        onShowMessage("Refreshed IMS diagnostics for subId=$selectedSubId")
                    }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh IMS diagnostics") }
                },
                metrics = listOf(
                    LabMetric("MMTEL Reg", mmTelSnapshot?.registrationStateLabel ?: "Loading...", tone = LabTone.PRIMARY),
                    LabMetric("MMTEL Transport", mmTelSnapshot?.transportTypeLabel ?: "—", tone = LabTone.INFO),
                    LabMetric("RCS Reg", rcsSnapshot?.registrationStateLabel ?: "Loading...", tone = LabTone.PRIMARY),
                    LabMetric("RCS Transport", rcsSnapshot?.transportTypeLabel ?: "—", tone = LabTone.INFO),
                ),
            )
        }

        item {
            LabSectionCard(title = "Subscription Selector", icon = Icons.Default.Call) {
                if (subscriptions.isNotEmpty()) {
                    LabChipSelector(
                        options = subscriptions.map { it.subscriptionId },
                        selected = selectedSubId,
                        onSelect = { selectedSubId = it },
                        labelProvider = { id ->
                            val opt = subscriptions.first { it.subscriptionId == id }
                            "${opt.displayName} (ID ${opt.subscriptionId})${if (opt.isDefault) " • Default" else ""}"
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LabTextField(
                        value = customSubIdText,
                        onValueChange = { customSubIdText = it },
                        label = "Custom Subscription ID",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = {
                        val parsed = customSubIdText.trim().toIntOrNull()
                        if (parsed == null) {
                            onShowMessage("Enter a valid integer subscription ID")
                            return@OutlinedButton
                        }
                        selectedSubId = parsed
                        refreshIms(parsed)
                        onShowMessage("Inspecting subscription ID $parsed")
                    }) { Text("Inspect") }
                }
            }
        }

        item {
            LabSectionCard(
                title = "ImsMmTelManager (VoLTE / VoWiFi / VT)",
                badge = mmTelSnapshot?.let { { LabStatusBadge("Reg: ${it.registrationStateLabel}", LabTone.INFO) } },
            ) {
                val mmTel = mmTelSnapshot
                if (mmTel == null) {
                    LabBanner("Loading MMTEL state...", tone = LabTone.INFO)
                } else {
                    LabBooleanRow(
                        label = "API Level Supported (30+)",
                        enabled = mmTel.supportedApiLevel,
                    )
                    LabKeyValueList(
                        "Transport" to mmTel.transportTypeLabel,
                        "VoWiFi Mode" to mmTel.voWiFiModeLabel,
                        "Advanced Calling (VoLTE)" to mmTel.advancedCallingEnabled.toDisplayString(),
                        "VoWiFi Setting" to mmTel.voWiFiSettingEnabled.toDisplayString(),
                        "VoWiFi Roaming" to mmTel.voWiFiRoamingEnabled.toDisplayString(),
                        "Video Telephony (VT)" to mmTel.vtSettingEnabled.toDisplayString(),
                        "Cross-SIM Calling (API 33+)" to mmTel.crossSimCallingEnabled.toDisplayString(),
                        "TTY over VoLTE" to mmTel.ttyOverVolteEnabled.toDisplayString(),
                        "ProvisioningManager (API 33+)" to if (mmTel.provisioningManagerAvailable) "Available" else "Unavailable",
                        "WFC Error Action" to mmTel.wfcErrorAction,
                        "WFC Error Filter" to if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) lab.buildWfcErrorIntentFilter().getAction(0) else "API 30+",
                        monospace = true,
                    )
                    if (mmTel.diagnostics.isNotEmpty()) {
                        LabCollapsibleSection(
                            title = "MMTEL Diagnostics",
                            badge = { LabStatusBadge("${mmTel.diagnostics.size}", LabTone.WARNING) },
                        ) {
                            LabCodeBlock(mmTel.diagnostics.joinToString("\n"))
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "ImsRcsManager & UCE Capabilities",
                badge = rcsSnapshot?.let { { LabStatusBadge("RCS: ${it.registrationStateLabel}", LabTone.INFO) } },
            ) {
                val rcs = rcsSnapshot
                if (rcs == null) {
                    LabBanner("Loading RCS state...", tone = LabTone.INFO)
                } else {
                    LabBooleanRow(
                        label = "API Level Supported (30+)",
                        enabled = rcs.supportedApiLevel,
                    )
                    LabKeyValueList(
                        "Transport" to rcs.transportTypeLabel,
                        "UCE Setting Enabled (API 31+)" to rcs.uceSettingEnabled.toDisplayString(),
                        monospace = true,
                    )
                    LabCodeBlock(rcs.capabilityTypesSummary.joinToString("\n"), title = "UCE Capability Types")
                    if (rcs.diagnostics.isNotEmpty()) {
                        LabCollapsibleSection(
                            title = "RCS Diagnostics",
                            badge = { LabStatusBadge("${rcs.diagnostics.size}", LabTone.WARNING) },
                        ) {
                            LabCodeBlock(rcs.diagnostics.joinToString("\n"))
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "Live IMS Callbacks & WFC Error Receiver",
                subtitle = "RegistrationManager, ImsMmTelManager.CapabilityCallback, ImsStateCallback & WFC IntentFilter",
            ) {
                LabSwitchRow(
                    title = "Register IMS Registration / Capability / State Callbacks",
                    subtitle = "Subscribes for subId=$selectedSubId (catches SecurityException if unprivileged)",
                    checked = liveCallbacksEnabled,
                    onCheckedChange = { liveCallbacksEnabled = it },
                )
                LabSwitchRow(
                    title = "Register WFC Registration Error Receiver (API 30+)",
                    subtitle = "Uses buildWfcErrorIntentFilter() broadcast receiver",
                    checked = wfcReceiverEnabled,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                    onCheckedChange = { wfcReceiverEnabled = it },
                )
                LabLogConsole(
                    title = "IMS Callback & Broadcast Log",
                    logs = imsEventLogs,
                    onClear = { imsEventLogs.clear() },
                    emptyMessage = "Enable callbacks or WFC receiver above to observe IMS events.",
                )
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
