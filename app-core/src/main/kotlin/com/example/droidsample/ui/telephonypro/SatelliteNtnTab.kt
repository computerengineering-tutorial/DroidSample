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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephonypro.SatelliteNtnCapabilityChecker
import kotlinx.coroutines.flow.catch

/** Tab for inspecting satellite NTN capabilities by subscription ID and observing live attachment state. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SatelliteNtnTab(
    checker: SatelliteNtnCapabilityChecker,
    modifier: Modifier = Modifier
) {
    val latestSnapshot by checker.latestSnapshot.collectAsState()
    val defaultSubId = remember { SubscriptionManager.getDefaultSubscriptionId() }
    var subIdInput by rememberSaveable { mutableStateOf(defaultSubId.toString()) }
    var observeLiveNtn by rememberSaveable { mutableStateOf(false) }
    var liveNtnAttached by remember { mutableStateOf<Boolean?>(null) }
    var liveObserverError by remember { mutableStateOf<String?>(null) }

    var observeSatelliteManager by rememberSaveable { mutableStateOf(false) }
    var satelliteManagerEnabled by remember { mutableStateOf<Boolean?>(null) }
    var satelliteManagerError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (latestSnapshot == null) {
            checker.refresh(defaultSubId)
        }
    }

    val activeSubId = subIdInput.trim().toIntOrNull() ?: defaultSubId
    LaunchedEffect(observeLiveNtn, activeSubId) {
        liveObserverError = null
        if (observeLiveNtn) {
            checker.observeNtnAttachState(activeSubId)
                .catch { err ->
                    liveObserverError = err.message ?: "NTN observer failed."
                    observeLiveNtn = false
                }
                .collect { isUsingNtn ->
                    liveNtnAttached = isUsingNtn
                }
        } else {
            liveNtnAttached = null
        }
    }

    LaunchedEffect(observeSatelliteManager) {
        satelliteManagerError = null
        if (observeSatelliteManager) {
            checker.observeSatelliteEnabledState()
                .catch { err ->
                    satelliteManagerError = err.message ?: "SatelliteManager observer failed."
                    observeSatelliteManager = false
                }
                .collect { enabled ->
                    satelliteManagerEnabled = enabled
                }
        } else {
            satelliteManagerEnabled = null
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "Satellite / NTN Capability Checker",
                subtitle = "Android 15/16 (API 35/36) Non-Terrestrial Network carrier & modem flags"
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
                            val parsed = subIdInput.trim().toIntOrNull() ?: defaultSubId
                            subIdInput = parsed.toString()
                            checker.refresh(parsed)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Inspect Satellite / NTN")
                    }
                    OutlinedButton(
                        onClick = {
                            val currentDefault = SubscriptionManager.getDefaultSubscriptionId()
                            subIdInput = currentDefault.toString()
                            checker.refresh(currentDefault)
                        }
                    ) {
                        Text("Default ($defaultSubId)")
                    }
                }
            }
        }

        latestSnapshot?.let { snap ->
            item {
                SectionCard(
                    title = "NTN Snapshot (subId=${snap.subId})",
                    subtitle = "Captured at ${formatTimestamp(snap.timestampMs)}"
                ) {
                    if (snap.errorMessage != null) {
                        ErrorBanner(snap.errorMessage)
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BooleanFlagChip("API 35+", snap.isApi35Supported)
                        BooleanFlagChip("API 36+", snap.isApi36Supported)
                        BooleanFlagChip("SatelliteManager", snap.isSatelliteManagerAvailable)
                        BooleanFlagChip("Sat Attach", snap.satelliteAttachSupported)
                        BooleanFlagChip("Sat Entitlement", snap.satelliteEntitlementSupported)
                        BooleanFlagChip("Roaming P2P SMS", snap.satelliteRoamingP2pSmsSupported)
                        BooleanFlagChip("Using NTN Now", snap.isCurrentlyUsingNonTerrestrialNetwork)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    KeyValueRow(
                        label = "Emergency Handover Type",
                        value = "${snap.emergencyCallHandoverType.name} (${snap.emergencyCallHandoverType.rawValue})",
                        monospace = true
                    )
                    KeyValueRow(
                        label = "Signal Level (0..4)",
                        value = snap.signalLevel?.toString() ?: "Unavailable",
                        monospace = true
                    )
                    KeyValueRow(
                        label = "Currently Using NTN",
                        value = snap.isCurrentlyUsingNonTerrestrialNetwork.toString(),
                        monospace = true
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "Live NTN Attach Observer",
                subtitle = "ServiceState.isUsingNonTerrestrialNetwork via TelephonyCallback (API 35+)"
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    InfoBanner(
                        "Live NTN ServiceState observation requires Android 15 (API 35+). " +
                            "Current SDK: ${Build.VERSION.SDK_INT}."
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (observeLiveNtn) "Observing subId=$activeSubId" else "Observer idle",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = observeLiveNtn,
                            onCheckedChange = { observeLiveNtn = it }
                        )
                    }
                    if (liveObserverError != null) {
                        ErrorBanner(liveObserverError!!)
                    }
                    liveNtnAttached?.let { attached ->
                        InfoBanner(
                            if (attached) {
                                "Modem reports ACTIVE Non-Terrestrial Network (NTN) attach."
                            } else {
                                "Modem reports terrestrial / non-NTN service state."
                            }
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "SatelliteManager State Listener",
                subtitle = "android.telephony.satellite.SatelliteStateChangeListener (API 36+)"
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
                    InfoBanner(
                        "SatelliteManager and SatelliteStateChangeListener require Android 16 (API 36+). " +
                            "Current SDK: ${Build.VERSION.SDK_INT}."
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (observeSatelliteManager) "Listening for enabled state" else "Listener idle",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = observeSatelliteManager,
                            onCheckedChange = { observeSatelliteManager = it }
                        )
                    }
                    if (satelliteManagerError != null) {
                        ErrorBanner(satelliteManagerError!!)
                    }
                    satelliteManagerEnabled?.let { enabled ->
                        InfoBanner(
                            if (enabled) {
                                "SatelliteManager reports satellite radio is ENABLED."
                            } else {
                                "SatelliteManager reports satellite radio is DISABLED."
                            }
                        )
                    }
                }
            }
        }
    }
}
