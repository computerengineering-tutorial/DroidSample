package com.example.droidsample.ui.telephonypro

import android.os.Build
import android.telephony.SubscriptionManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.example.droidsample.telephonypro.SatelliteNtnCapabilityChecker
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.catch

/**
 * Tab for inspecting satellite NTN capabilities by subscription ID and observing live attachment state.
 */
@Composable
internal fun SatelliteNtnTab(
    checker: SatelliteNtnCapabilityChecker,
    modifier: Modifier = Modifier,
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
        if (latestSnapshot == null) checker.refresh(defaultSubId)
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
                .collect { liveNtnAttached = it }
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
                .collect { satelliteManagerEnabled = it }
        } else {
            satelliteManagerEnabled = null
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Satellite / NTN Capability Checker",
                subtitle = "Android 15/16 (API 35/36) Non-Terrestrial Network carrier & modem flags",
            ) {
                LabTextField(
                    value = subIdInput,
                    onValueChange = { subIdInput = it },
                    label = "Subscription ID (subId)",
                    keyboardType = KeyboardType.Number,
                    monospace = true,
                )
                LabActionRow(
                    listOf(
                        LabAction("Inspect Satellite / NTN", {
                            val parsed = subIdInput.trim().toIntOrNull() ?: defaultSubId
                            subIdInput = parsed.toString()
                            checker.refresh(parsed)
                        }),
                        LabAction("Default ($defaultSubId)", {
                            val currentDefault = SubscriptionManager.getDefaultSubscriptionId()
                            subIdInput = currentDefault.toString()
                            checker.refresh(currentDefault)
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        latestSnapshot?.let { snap ->
            item {
                LabSectionCard(
                    title = "NTN Snapshot (subId=${snap.subId})",
                    subtitle = "Captured at ${LabFormatters.formatTimestamp(snap.timestampMs)}",
                ) {
                    snap.errorMessage?.let { LabBanner(it, tone = LabTone.ERROR) }
                    LabBooleanList(
                        "API 35+" to snap.isApi35Supported,
                        "API 36+" to snap.isApi36Supported,
                        "SatelliteManager" to snap.isSatelliteManagerAvailable,
                        "Sat Attach" to snap.satelliteAttachSupported,
                        "Sat Entitlement" to snap.satelliteEntitlementSupported,
                        "Roaming P2P SMS" to snap.satelliteRoamingP2pSmsSupported,
                        "Using NTN Now" to snap.isCurrentlyUsingNonTerrestrialNetwork,
                        trueLabel = "YES",
                        falseLabel = "NO",
                    )
                    LabKeyValueList(
                        "Emergency Handover Type" to "${snap.emergencyCallHandoverType.name} (${snap.emergencyCallHandoverType.rawValue})",
                        "Signal Level (0..4)" to (snap.signalLevel?.toString() ?: "Unavailable"),
                        "Currently Using NTN" to snap.isCurrentlyUsingNonTerrestrialNetwork.toString(),
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "Live NTN Attach Observer",
                subtitle = "ServiceState.isUsingNonTerrestrialNetwork via TelephonyCallback (API 35+)",
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    LabBanner("Live NTN ServiceState observation requires Android 15 (API 35+). Current SDK: ${Build.VERSION.SDK_INT}.")
                } else {
                    LabSwitchRow(
                        title = if (observeLiveNtn) "Observing subId=$activeSubId" else "Observer idle",
                        checked = observeLiveNtn,
                        onCheckedChange = { observeLiveNtn = it },
                    )
                    liveObserverError?.let { LabBanner(it, tone = LabTone.ERROR) }
                    liveNtnAttached?.let { attached ->
                        LabBanner(
                            if (attached) "Modem reports ACTIVE Non-Terrestrial Network (NTN) attach."
                            else "Modem reports terrestrial / non-NTN service state.",
                            tone = if (attached) LabTone.SUCCESS else LabTone.INFO,
                        )
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "SatelliteManager State Listener",
                subtitle = "android.telephony.satellite.SatelliteStateChangeListener (API 36+)",
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
                    LabBanner("SatelliteManager and SatelliteStateChangeListener require Android 16 (API 36+). Current SDK: ${Build.VERSION.SDK_INT}.")
                } else {
                    LabSwitchRow(
                        title = if (observeSatelliteManager) "Listening for enabled state" else "Listener idle",
                        checked = observeSatelliteManager,
                        onCheckedChange = { observeSatelliteManager = it },
                    )
                    satelliteManagerError?.let { LabBanner(it, tone = LabTone.ERROR) }
                    satelliteManagerEnabled?.let { enabled ->
                        LabBanner(
                            if (enabled) "SatelliteManager reports satellite radio is ENABLED."
                            else "SatelliteManager reports satellite radio is DISABLED.",
                            tone = if (enabled) LabTone.SUCCESS else LabTone.INFO,
                        )
                    }
                }
            }
        }
    }
}
