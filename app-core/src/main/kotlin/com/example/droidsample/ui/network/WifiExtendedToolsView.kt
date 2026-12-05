package com.example.droidsample.ui.network

import android.net.wifi.WifiManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.network.WifiExtendedApiManager
import com.example.droidsample.network.WifiExtendedCapabilities

/**
 * Interactive lab view exposing extended [WifiManager] capabilities, channels, TDLS,
 * listeners, network suggestions, Passpoint, Local-Only Hotspot, locks, and legacy controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiExtendedToolsView(
    manager: WifiExtendedApiManager,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var capabilities by remember { mutableStateOf(manager.getExtendedCapabilities()) }
    var lastStatus by remember { mutableStateOf("Ready") }
    var ssidInput by remember { mutableStateOf("DroidSampleNet") }
    var networkIdInput by remember { mutableStateOf("0") }
    var remoteTargetInput by remember { mutableStateOf("192.168.1.2") }
    var macTargetInput by remember { mutableStateOf("02:00:00:00:00:01") }
    var fqdnInput by remember { mutableStateOf("example.com") }

    var wifiStateListenerActive by remember { mutableStateOf(false) }
    var scanCallbackActive by remember { mutableStateOf(false) }
    var subsystemCallbackActive by remember { mutableStateOf(false) }
    var localOnlyListenerActive by remember { mutableStateOf(false) }
    var suggestionConnListenerActive by remember { mutableStateOf(false) }
    var suggestionApprovalListenerActive by remember { mutableStateOf(false) }
    var wifiLockHeld by remember { mutableStateOf(false) }
    var multicastLockHeld by remember { mutableStateOf(false) }
    var autojoinState by remember { mutableStateOf(true) }
    var dhcpRestriction by remember { mutableIntStateOf(0) }

    DisposableEffect(manager) {
        onDispose { manager.releaseAll() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Wi-Fi Extended APIs",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = lastStatus,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = {
                capabilities = manager.getExtendedCapabilities()
                lastStatus = "Refreshed extended capabilities"
            }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Capabilities")
            }
        }

        // 1. Extended Capabilities & Channels
        ExtendedCapabilitiesCard(
            caps = capabilities,
            onQueryAllowed = {
                val list = manager.getAllowedChannels()
                lastStatus = "Allowed channels: ${list.size}"
            },
            onQueryUsable = {
                val list = manager.getUsableChannels()
                lastStatus = "Usable channels: ${list.size}"
            },
            onQueryChannelData = {
                manager.getChannelData { data ->
                    lastStatus = "Channel data entries: ${data.size}"
                }
            },
            onConvertChannel = {
                lastStatus = manager.convertFrequencyAndChannel()
            }
        )

        // 2. TDLS, Autojoin & DHCP Hostname
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TDLS, Autojoin & DHCP Policy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = remoteTargetInput,
                    onValueChange = { remoteTargetInput = it },
                    label = { Text("TDLS Remote IP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = macTargetInput,
                    onValueChange = { macTargetInput = it },
                    label = { Text("TDLS Remote MAC") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        manager.isTdlsOperationCurrentlyAvailable { lastStatus = "TDLS available: $it" }
                    }) { Text("TDLS Avail") }
                    OutlinedButton(onClick = {
                        manager.getMaxSupportedConcurrentTdlsSessions { lastStatus = "Max TDLS sessions: $it" }
                    }) { Text("Max TDLS") }
                    OutlinedButton(onClick = {
                        manager.getNumberOfEnabledTdlsSessions { lastStatus = "Enabled TDLS: $it" }
                    }) { Text("Enabled TDLS") }
                    OutlinedButton(onClick = {
                        manager.setTdlsEnabled(remoteTargetInput, true) { lastStatus = "TDLS IP on: $it" }
                    }) { Text("TDLS IP On") }
                    OutlinedButton(onClick = {
                        manager.setTdlsEnabledWithMacAddress(macTargetInput, true) { lastStatus = "TDLS MAC on: $it" }
                    }) { Text("TDLS MAC On") }
                    OutlinedButton(onClick = {
                        manager.queryAutojoinGlobal { lastStatus = "Global autojoin: $it" }
                    }) { Text("Query Autojoin") }
                    OutlinedButton(onClick = {
                        autojoinState = !autojoinState
                        val ok = manager.allowAutojoinGlobal(autojoinState)
                        lastStatus = "allowAutojoinGlobal($autojoinState)=$ok"
                    }) { Text("Toggle Autojoin") }
                    OutlinedButton(onClick = {
                        manager.querySendDhcpHostnameRestriction { lastStatus = "DHCP hostname restriction: $it" }
                    }) { Text("Query DHCP Host") }
                    OutlinedButton(onClick = {
                        dhcpRestriction = (dhcpRestriction + 1) % 3
                        val ok = manager.setSendDhcpHostnameRestriction(dhcpRestriction)
                        lastStatus = "setSendDhcpHostnameRestriction($dhcpRestriction)=$ok"
                    }) { Text("Cycle DHCP Host") }
                }
            }
        }

        // 3. Listeners, Callbacks & Scan
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Listeners, Callbacks & Scan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        wifiStateListenerActive = if (wifiStateListenerActive) {
                            manager.removeWifiStateChangedListener()
                            false
                        } else {
                            manager.addWifiStateChangedListener { lastStatus = "Callback: WifiStateChanged" }
                        }
                        lastStatus = "WifiStateChangedListener active=$wifiStateListenerActive"
                    }) { Text(if (wifiStateListenerActive) "Unreg State" else "Reg State") }

                    OutlinedButton(onClick = {
                        scanCallbackActive = if (scanCallbackActive) {
                            manager.unregisterScanResultsCallback()
                            false
                        } else {
                            manager.registerScanResultsCallback { lastStatus = "Callback: ScanResultsAvailable" }
                        }
                        lastStatus = "ScanResultsCallback active=$scanCallbackActive"
                    }) { Text(if (scanCallbackActive) "Unreg Scan" else "Reg Scan") }

                    OutlinedButton(onClick = {
                        subsystemCallbackActive = if (subsystemCallbackActive) {
                            manager.unregisterSubsystemRestartTrackingCallback()
                            false
                        } else {
                            manager.registerSubsystemRestartTrackingCallback(
                                onRestarting = { lastStatus = "Subsystem restarting" },
                                onRestarted = { lastStatus = "Subsystem restarted" }
                            )
                        }
                        lastStatus = "SubsystemCallback active=$subsystemCallbackActive"
                    }) { Text(if (subsystemCallbackActive) "Unreg Restart" else "Reg Restart") }

                    OutlinedButton(onClick = {
                        localOnlyListenerActive = if (localOnlyListenerActive) {
                            manager.removeLocalOnlyConnectionFailureListener()
                            false
                        } else {
                            manager.addLocalOnlyConnectionFailureListener { lastStatus = it }
                        }
                        lastStatus = "LocalOnlyFailureListener active=$localOnlyListenerActive"
                    }) { Text(if (localOnlyListenerActive) "Unreg LocalOnly" else "Reg LocalOnly") }

                    OutlinedButton(onClick = {
                        suggestionConnListenerActive = if (suggestionConnListenerActive) {
                            manager.removeSuggestionConnectionStatusListener()
                            false
                        } else {
                            manager.addSuggestionConnectionStatusListener { lastStatus = it }
                        }
                        lastStatus = "SuggestionConnListener active=$suggestionConnListenerActive"
                    }) { Text(if (suggestionConnListenerActive) "Unreg SuggConn" else "Reg SuggConn") }

                    OutlinedButton(onClick = {
                        suggestionApprovalListenerActive = if (suggestionApprovalListenerActive) {
                            manager.removeSuggestionUserApprovalStatusListener()
                            false
                        } else {
                            manager.addSuggestionUserApprovalStatusListener { lastStatus = "User approval status=$it" }
                        }
                        lastStatus = "SuggestionApprovalListener active=$suggestionApprovalListenerActive"
                    }) { Text(if (suggestionApprovalListenerActive) "Unreg SuggAppr" else "Reg SuggAppr") }

                    Button(onClick = {
                        val started = manager.startScan()
                        lastStatus = "startScan()=$started"
                    }) { Text("Start Scan") }

                    OutlinedButton(onClick = {
                        manager.reportCreateInterfaceImpact { canCreate, impacts ->
                            lastStatus = "CreateInterface: can=$canCreate, impacts=${impacts.size}"
                        }
                    }) { Text("Interface Impact") }
                }
            }
        }

        // 4. Network Configuration, Connection Control, Locks & WPS
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Network Config, Locks & WPS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = ssidInput,
                    onValueChange = { ssidInput = it },
                    label = { Text("SSID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = networkIdInput,
                    onValueChange = { networkIdInput = it },
                    label = { Text("Network ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val netId = networkIdInput.toIntOrNull() ?: 0
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val list = manager.getConfiguredNetworks()
                        lastStatus = "Configured networks: ${list.size}"
                    }) { Text("Configured") }
                    OutlinedButton(onClick = {
                        val list = manager.getCallerConfiguredNetworks()
                        lastStatus = "Caller configured: ${list.size}"
                    }) { Text("Caller Configs") }
                    OutlinedButton(onClick = {
                        val id = manager.addNetwork(ssidInput)
                        lastStatus = "addNetwork=$id"
                    }) { Text("Add Net") }
                    OutlinedButton(onClick = {
                        lastStatus = "addNetworkPrivileged=${manager.addNetworkPrivileged(ssidInput)}"
                    }) { Text("Add Priv") }
                    OutlinedButton(onClick = {
                        lastStatus = "updateNetwork=${manager.updateNetwork(netId, ssidInput)}"
                    }) { Text("Update Net") }
                    OutlinedButton(onClick = {
                        lastStatus = "enableNetwork=${manager.enableNetwork(netId, false)}"
                    }) { Text("Enable Net") }
                    OutlinedButton(onClick = {
                        lastStatus = "disableNetwork=${manager.disableNetwork(netId)}"
                    }) { Text("Disable Net") }
                    OutlinedButton(onClick = {
                        lastStatus = "removeNetwork=${manager.removeNetwork(netId)}"
                    }) { Text("Remove Net") }
                    OutlinedButton(onClick = {
                        lastStatus = "removeNonCaller=${manager.removeNonCallerConfiguredNetworks()}"
                    }) { Text("Rm Non-Caller") }
                    OutlinedButton(onClick = {
                        lastStatus = "saveConfiguration=${manager.saveConfiguration()}"
                    }) { Text("Save Config") }
                    OutlinedButton(onClick = {
                        lastStatus = "disconnect=${manager.disconnect()}"
                    }) { Text("Disconnect") }
                    OutlinedButton(onClick = {
                        lastStatus = "reconnect=${manager.reconnect()}"
                    }) { Text("Reconnect") }
                    OutlinedButton(onClick = {
                        lastStatus = "reassociate=${manager.reassociate()}"
                    }) { Text("Reassociate") }
                    OutlinedButton(onClick = {
                        lastStatus = "pingSupplicant=${manager.pingSupplicant()}"
                    }) { Text("Ping Supp") }
                    OutlinedButton(onClick = {
                        lastStatus = "setWifiEnabled(true)=${manager.setWifiEnabled(true)}"
                    }) { Text("Enable Wi-Fi") }
                    OutlinedButton(onClick = {
                        @Suppress("DEPRECATION")
                        wifiLockHeld = manager.toggleWifiLock(lockType = WifiManager.WIFI_MODE_FULL_HIGH_PERF)
                        lastStatus = "WifiLock held=$wifiLockHeld"
                    }) { Text(if (wifiLockHeld) "Release WifiLock" else "Acquire WifiLock") }
                    OutlinedButton(onClick = {
                        multicastLockHeld = manager.toggleMulticastLock()
                        lastStatus = "MulticastLock held=$multicastLockHeld"
                    }) { Text(if (multicastLockHeld) "Release Multicast" else "Acquire Multicast") }
                    OutlinedButton(onClick = {
                        manager.startWps { lastStatus = it }
                    }) { Text("Start WPS") }
                    OutlinedButton(onClick = {
                        manager.cancelWps { lastStatus = it }
                    }) { Text("Cancel WPS") }
                }
            }
        }

        // 5. Suggestions & Per-SSID Roaming
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Suggestions & Per-SSID Roaming", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val list = manager.getNetworkSuggestions()
                        lastStatus = "Suggestions: ${list.size}"
                    }) { Text("Get Sugg") }
                    OutlinedButton(onClick = {
                        lastStatus = "addNetworkSuggestions=${manager.addNetworkSuggestions(ssidInput)}"
                    }) { Text("Add Sugg") }
                    OutlinedButton(onClick = {
                        lastStatus = manager.addEnterpriseNetworkSuggestion(ssidInput)
                    }) { Text("Add Enterprise Sugg") }
                    OutlinedButton(onClick = {
                        lastStatus = manager.inspectWifiEnterpriseConfigFull(domainSuffixMatch = fqdnInput)
                    }) { Text("Inspect EAP Config") }
                    OutlinedButton(onClick = {
                        lastStatus = manager.inspectNetworkSuggestionsFull(ssidInput)
                    }) { Text("Inspect Sugg Builders") }
                    OutlinedButton(onClick = {
                        lastStatus = "removeNetworkSuggestions=${manager.removeNetworkSuggestions(ssidInput)}"
                    }) { Text("Rm Sugg") }
                    OutlinedButton(onClick = {
                        lastStatus = "disallowCurrentSuggestedNetwork=${manager.disallowCurrentSuggestedNetwork()}"
                    }) { Text("Disallow Sugg") }
                    OutlinedButton(onClick = {
                        manager.getPerSsidRoamingModes { modes ->
                            lastStatus = "Per-SSID roaming modes: ${modes.size}"
                        }
                    }) { Text("Get Roaming") }
                    OutlinedButton(onClick = {
                        val ok = manager.setPerSsidRoamingMode(ssidInput, WifiManager.ROAMING_MODE_NORMAL)
                        lastStatus = "setPerSsidRoamingMode=$ok"
                    }) { Text("Set Roaming") }
                    OutlinedButton(onClick = {
                        lastStatus = "removePerSsidRoamingMode=${manager.removePerSsidRoamingMode(ssidInput)}"
                    }) { Text("Rm Roaming") }
                }
            }
        }

        // 6. Passpoint & Local-Only Hotspot / SoftAP
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Passpoint & Local-Only Hotspot", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = fqdnInput,
                    onValueChange = { fqdnInput = it },
                    label = { Text("Passpoint FQDN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val list = manager.getPasspointConfigurations()
                        lastStatus = "Passpoint configs: ${list.size}"
                    }) { Text("Get Passpoint") }
                    OutlinedButton(onClick = {
                        val ok = manager.addOrUpdatePasspointConfiguration(fqdnInput, "DroidSample Passpoint")
                        lastStatus = "addOrUpdatePasspoint=$ok"
                    }) { Text("Add Passpoint") }
                    OutlinedButton(onClick = {
                        lastStatus = manager.suggestPasspointNetwork(fqdnInput)
                    }) { Text("Suggest Passpoint") }
                    OutlinedButton(onClick = {
                        lastStatus = manager.inspectPasspointCredentialFull(fqdnInput)
                    }) { Text("Inspect Credential") }
                    OutlinedButton(onClick = {
                        lastStatus = "removePasspoint=${manager.removePasspointConfiguration(fqdnInput)}"
                    }) { Text("Rm Passpoint") }
                    OutlinedButton(onClick = {
                        lastStatus = "flushPasspointAnqpCache=${manager.flushPasspointAnqpCache()}"
                    }) { Text("Flush ANQP") }
                    OutlinedButton(onClick = {
                        manager.startLocalOnlyHotspot { lastStatus = it }
                    }) { Text("Start Hotspot") }
                    OutlinedButton(onClick = {
                        manager.startLocalOnlyHotspotWithConfiguration { lastStatus = it }
                    }) { Text("Start Cfg Hotspot") }
                    OutlinedButton(onClick = {
                        lastStatus = "validateSoftApConfiguration=${manager.validateSoftApConfiguration()}"
                    }) { Text("Validate SoftAP") }
                    OutlinedButton(onClick = {
                        lastStatus = manager.buildAndInspectSoftApConfiguration()
                    }) { Text("Inspect SoftAP") }
                }
            }
        }
    }
}

/**
 * Card displaying Wi-Fi extended capability flags and channel inspection actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtendedCapabilitiesCard(
    caps: WifiExtendedCapabilities,
    onQueryAllowed: () -> Unit,
    onQueryUsable: () -> Unit,
    onQueryChannelData: () -> Unit,
    onConvertChannel: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Extended Capabilities & Channels",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            val flags = listOf(
                "Aggressive Roam" to caps.isAggressiveRoamingModeSupported,
                "Bridged AP" to caps.isBridgedApConcurrencySupported,
                "Carrier Offload" to caps.isCarrierNetworkOffloadEnabled,
                "D2D (Infra Off)" to caps.isD2dSupportedWhenInfraStaDisabled,
                "Decorated ID" to caps.isDecoratedIdentitySupported,
                "DPP AKM" to caps.isEasyConnectDppAkmSupported,
                "DPP Enrollee" to caps.isEasyConnectEnrolleeResponderModeSupported,
                "Power Report" to caps.isEnhancedPowerReportingSupported,
                "Make-Before-Break" to caps.isMakeBeforeBreakWifiSwitchingSupported,
                "Passpoint T&C" to caps.isPasspointTermsAndConditionsSupported,
                "Scan Always" to caps.isScanAlwaysAvailable,
                "STA+Bridged AP" to caps.isStaBridgedApConcurrencySupported,
                "STA+LocalOnly" to caps.isStaConcurrencyForLocalOnlyConnectionsSupported,
                "STA Multi-Net" to caps.isStaConcurrencyForMultiInternetSupported,
                "TID-to-Link" to caps.isTidToLinkMappingNegotiationSupported,
                "TLS Min Ver" to caps.isTlsMinimumVersionSupported,
                "TLS 1.3" to caps.isTlsV13Supported,
                "TOFU" to caps.isTrustOnFirstUseSupported,
                "WAPI" to caps.isWapiSupported,
                "WEP" to caps.isWepSupported,
                "Wi-Fi Display R2" to caps.isWifiDisplayR2Supported,
                "Passpoint" to caps.isWifiPasspointEnabled,
                "WPA3-SAE H2E" to caps.isWpa3SaeH2eSupported,
                "WPA3-SAE PubKey" to caps.isWpa3SaePublicKeySupported,
                "WPA Personal" to caps.isWpaPersonalSupported
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                flags.filter { it.second }.forEach { (label, _) ->
                    SuggestionChip(onClick = {}, label = { Text(label) })
                }
            }
            HorizontalDivider()
            Text(
                text = "Max Specifier Channels: ${caps.maxChannelsPerNetworkSpecifierRequest} • Multi-Internet Mode: ${caps.staConcurrencyForMultiInternetMode}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onQueryAllowed) { Text("Allowed Channels") }
                OutlinedButton(onClick = onQueryUsable) { Text("Usable Channels") }
                OutlinedButton(onClick = onQueryChannelData) { Text("Channel Data") }
                OutlinedButton(onClick = onConvertChannel) { Text("Freq ↔ Channel") }
            }
        }
    }
}
