package com.example.droidsample.ui.telephonypro

import android.os.Build
import android.telephony.SubscriptionManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephonypro.CarrierConfigChangeEvent
import com.example.droidsample.telephonypro.CarrierConfigDeepInspector
import kotlinx.coroutines.flow.catch

/** Tab for auditing carrier configuration values by subscription ID and observing live config changes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CarrierConfigAuditTab(
    inspector: CarrierConfigDeepInspector,
    modifier: Modifier = Modifier
) {
    val latestAudit by inspector.latestAudit.collectAsState()
    val defaultSubId = remember { SubscriptionManager.getDefaultSubscriptionId() }
    var subIdInput by rememberSaveable { mutableStateOf(defaultSubId.toString()) }
    var listenForChanges by rememberSaveable { mutableStateOf(false) }
    var listenerError by remember { mutableStateOf<String?>(null) }
    val changeEvents = remember { mutableStateListOf<CarrierConfigChangeEvent>() }

    LaunchedEffect(Unit) {
        if (latestAudit == null) {
            inspector.refresh(defaultSubId)
        }
    }

    LaunchedEffect(listenForChanges) {
        listenerError = null
        if (listenForChanges) {
            inspector.observeCarrierConfigChanges()
                .catch { throwable ->
                    listenerError = throwable.message ?: "CarrierConfig listener failed."
                    listenForChanges = false
                }
                .collect { event ->
                    changeEvents.add(0, event)
                    if (changeEvents.size > 25) {
                        changeEvents.removeAt(changeEvents.lastIndex)
                    }
                }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "CarrierConfig Deep Audit",
                subtitle = "Inspect VoNR, VoLTE, Wi-Fi Calling, Call Composer, RCS & Satellite flags"
            ) {
                OutlinedTextField(
                    value = subIdInput,
                    onValueChange = { subIdInput = it },
                    label = { Text("Subscription ID (subId)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val parsedSubId = subIdInput.trim().toIntOrNull() ?: defaultSubId
                            subIdInput = parsedSubId.toString()
                            inspector.refresh(parsedSubId)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Run Audit")
                    }
                    OutlinedButton(
                        onClick = {
                            val currentDefault = SubscriptionManager.getDefaultSubscriptionId()
                            subIdInput = currentDefault.toString()
                            inspector.refresh(currentDefault)
                        }
                    ) {
                        Text("Default ($defaultSubId)")
                    }
                }
            }
        }

        latestAudit?.let { audit ->
            item {
                SectionCard(
                    title = "Audit Snapshot (subId=${audit.subId})",
                    subtitle = "Captured at ${formatTimestamp(audit.timestampMs)} • ${audit.rawKeysCount} keys"
                ) {
                    if (audit.errorMessage != null) {
                        ErrorBanner(audit.errorMessage)
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BooleanFlagChip("Identified", audit.isIdentifiedCarrier)
                        BooleanFlagChip("VoLTE", audit.volteAvailable)
                        BooleanFlagChip("VoNR", audit.vonrEnabled)
                        BooleanFlagChip("VoNR Default", audit.vonrOnByDefault)
                        BooleanFlagChip("WFC", audit.wfcAvailable)
                        BooleanFlagChip("Call Composer", audit.callComposerSupported)
                        BooleanFlagChip("Biz Composer", audit.businessCallComposerSupported)
                        BooleanFlagChip("ACS for RCS", audit.useAcsForRcs)
                        BooleanFlagChip("Sat Attach", audit.satelliteAttachSupported)
                        BooleanFlagChip("Sat Entitlement", audit.satelliteEntitlementSupported)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    KeyValueRow(
                        label = "WFC Default Mode",
                        value = audit.wfcDefaultMode?.toString() ?: "N/A",
                        monospace = true
                    )
                    KeyValueRow(
                        label = "RCS Config URL",
                        value = audit.rcsConfigUrl?.ifBlank { "(empty)" } ?: "N/A",
                        monospace = true
                    )
                    KeyValueRow(
                        label = "Raw Bundle Keys",
                        value = audit.rawKeysCount.toString(),
                        monospace = true
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "Live CarrierConfig Change Listener",
                subtitle = "CarrierConfigManager.CarrierConfigChangeListener (API 34+)"
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    InfoBanner(
                        "Live CarrierConfigChangeListener requires Android 14 (API 34+). " +
                            "Current SDK: ${Build.VERSION.SDK_INT}."
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (listenForChanges) "Observing changes..." else "Listener idle",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = listenForChanges,
                            onCheckedChange = { listenForChanges = it }
                        )
                    }
                    if (listenerError != null) {
                        ErrorBanner(listenerError!!)
                    }
                    if (changeEvents.isNotEmpty()) {
                        OutlinedButton(onClick = { changeEvents.clear() }) {
                            Text("Clear Events (${changeEvents.size})")
                        }
                    }
                }
            }
        }

        items(changeEvents, key = { "${it.timestampMs}_${it.slotIndex}_${it.subId}" }) { event ->
            SectionCard(
                title = "Config Changed • Slot ${event.slotIndex}",
                subtitle = formatTimestamp(event.timestampMs)
            ) {
                KeyValueRow("Subscription ID", event.subId.toString(), monospace = true)
                KeyValueRow("Carrier ID", event.carrierId.toString(), monospace = true)
                KeyValueRow("Specific Carrier ID", event.specificCarrierId.toString(), monospace = true)
            }
        }
    }
}
