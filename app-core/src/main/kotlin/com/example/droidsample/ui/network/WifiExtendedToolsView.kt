package com.example.droidsample.ui.network

import android.net.wifi.WifiManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.network.WifiExtendedApiManager
import com.example.droidsample.network.WifiExtendedCapabilities
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive lab view exposing extended [WifiManager] capabilities, channels, TDLS,
 * listeners, network suggestions, Passpoint, Local-Only Hotspot, locks, and legacy controls.
 */
@Composable
fun WifiExtendedToolsView(
    manager: WifiExtendedApiManager,
    modifier: Modifier = Modifier,
) {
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

    LabScrollPage(modifier = modifier) {
        LabSectionCard(
            title = "Wi-Fi Extended APIs",
            icon = Icons.Default.Wifi,
            headerAction = {
                IconButton(onClick = {
                    capabilities = manager.getExtendedCapabilities()
                    lastStatus = "Refreshed extended capabilities"
                }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh Capabilities") }
            },
        ) {
            LabBanner(message = lastStatus, tone = LabTone.INFO)
        }

        ExtendedCapabilitiesCard(
            caps = capabilities,
            onQueryAllowed = { lastStatus = "Allowed channels: ${manager.getAllowedChannels().size}" },
            onQueryUsable = { lastStatus = "Usable channels: ${manager.getUsableChannels().size}" },
            onQueryChannelData = { manager.getChannelData { lastStatus = "Channel data entries: ${it.size}" } },
            onConvertChannel = { lastStatus = manager.convertFrequencyAndChannel() },
        )

        LabCollapsibleSection(title = "TDLS, Autojoin & DHCP Policy", icon = Icons.Default.SettingsEthernet) {
            LabTextField(value = remoteTargetInput, onValueChange = { remoteTargetInput = it }, label = "TDLS Remote IP", monospace = true)
            LabTextField(value = macTargetInput, onValueChange = { macTargetInput = it }, label = "TDLS Remote MAC", monospace = true)
            LabQuickActions(
                "TDLS Avail" to { manager.isTdlsOperationCurrentlyAvailable { lastStatus = "TDLS available: $it" } },
                "Max TDLS" to { manager.getMaxSupportedConcurrentTdlsSessions { lastStatus = "Max TDLS sessions: $it" } },
                "Enabled TDLS" to { manager.getNumberOfEnabledTdlsSessions { lastStatus = "Enabled TDLS: $it" } },
                "TDLS IP On" to { manager.setTdlsEnabled(remoteTargetInput, true) { lastStatus = "TDLS IP on: $it" } },
                "TDLS MAC On" to { manager.setTdlsEnabledWithMacAddress(macTargetInput, true) { lastStatus = "TDLS MAC on: $it" } },
                "Query Autojoin" to { manager.queryAutojoinGlobal { lastStatus = "Global autojoin: $it" } },
                "Toggle Autojoin" to {
                    autojoinState = !autojoinState
                    lastStatus = "allowAutojoinGlobal($autojoinState)=${manager.allowAutojoinGlobal(autojoinState)}"
                },
                "Query DHCP Host" to { manager.querySendDhcpHostnameRestriction { lastStatus = "DHCP hostname restriction: $it" } },
                "Cycle DHCP Host" to {
                    dhcpRestriction = (dhcpRestriction + 1) % 3
                    lastStatus = "setSendDhcpHostnameRestriction($dhcpRestriction)=${manager.setSendDhcpHostnameRestriction(dhcpRestriction)}"
                },
                style = LabActionStyle.OUTLINED,
            )
        }

        LabCollapsibleSection(title = "Listeners, Callbacks & Scan", icon = Icons.Default.NotificationsActive) {
            LabActionRow(
                listOf(
                    LabAction(if (wifiStateListenerActive) "Unreg State" else "Reg State", {
                        wifiStateListenerActive = if (wifiStateListenerActive) { manager.removeWifiStateChangedListener(); false } else manager.addWifiStateChangedListener { lastStatus = "Callback: WifiStateChanged" }
                        lastStatus = "WifiStateChangedListener active=$wifiStateListenerActive"
                    }, style = if (wifiStateListenerActive) LabActionStyle.TONAL else LabActionStyle.OUTLINED),
                    LabAction(if (scanCallbackActive) "Unreg Scan" else "Reg Scan", {
                        scanCallbackActive = if (scanCallbackActive) { manager.unregisterScanResultsCallback(); false } else manager.registerScanResultsCallback { lastStatus = "Callback: ScanResultsAvailable" }
                        lastStatus = "ScanResultsCallback active=$scanCallbackActive"
                    }, style = if (scanCallbackActive) LabActionStyle.TONAL else LabActionStyle.OUTLINED),
                    LabAction(if (subsystemCallbackActive) "Unreg Restart" else "Reg Restart", {
                        subsystemCallbackActive = if (subsystemCallbackActive) { manager.unregisterSubsystemRestartTrackingCallback(); false } else manager.registerSubsystemRestartTrackingCallback(
                            onRestarting = { lastStatus = "Subsystem restarting" },
                            onRestarted = { lastStatus = "Subsystem restarted" },
                        )
                        lastStatus = "SubsystemCallback active=$subsystemCallbackActive"
                    }, style = if (subsystemCallbackActive) LabActionStyle.TONAL else LabActionStyle.OUTLINED),
                    LabAction(if (localOnlyListenerActive) "Unreg LocalOnly" else "Reg LocalOnly", {
                        localOnlyListenerActive = if (localOnlyListenerActive) { manager.removeLocalOnlyConnectionFailureListener(); false } else manager.addLocalOnlyConnectionFailureListener { lastStatus = it }
                        lastStatus = "LocalOnlyFailureListener active=$localOnlyListenerActive"
                    }, style = if (localOnlyListenerActive) LabActionStyle.TONAL else LabActionStyle.OUTLINED),
                    LabAction(if (suggestionConnListenerActive) "Unreg SuggConn" else "Reg SuggConn", {
                        suggestionConnListenerActive = if (suggestionConnListenerActive) { manager.removeSuggestionConnectionStatusListener(); false } else manager.addSuggestionConnectionStatusListener { lastStatus = it }
                        lastStatus = "SuggestionConnListener active=$suggestionConnListenerActive"
                    }, style = if (suggestionConnListenerActive) LabActionStyle.TONAL else LabActionStyle.OUTLINED),
                    LabAction(if (suggestionApprovalListenerActive) "Unreg SuggAppr" else "Reg SuggAppr", {
                        suggestionApprovalListenerActive = if (suggestionApprovalListenerActive) { manager.removeSuggestionUserApprovalStatusListener(); false } else manager.addSuggestionUserApprovalStatusListener { lastStatus = "User approval status=$it" }
                        lastStatus = "SuggestionApprovalListener active=$suggestionApprovalListenerActive"
                    }, style = if (suggestionApprovalListenerActive) LabActionStyle.TONAL else LabActionStyle.OUTLINED),
                    LabAction("Start Scan", { lastStatus = "startScan()=${manager.startScan()}" }, style = LabActionStyle.FILLED),
                    LabAction("Interface Impact", {
                        manager.reportCreateInterfaceImpact { canCreate, impacts -> lastStatus = "CreateInterface: can=$canCreate, impacts=${impacts.size}" }
                    }, style = LabActionStyle.OUTLINED),
                ),
            )
        }

        LabCollapsibleSection(title = "Network Config, Locks & WPS", icon = Icons.Default.Tune) {
            LabTextField(value = ssidInput, onValueChange = { ssidInput = it }, label = "SSID")
            LabTextField(value = networkIdInput, onValueChange = { networkIdInput = it }, label = "Network ID", monospace = true)
            val netId = networkIdInput.toIntOrNull() ?: 0
            LabQuickActions(
                "Configured" to { lastStatus = "Configured networks: ${manager.getConfiguredNetworks().size}" },
                "Caller Configs" to { lastStatus = "Caller configured: ${manager.getCallerConfiguredNetworks().size}" },
                "Add Net" to { lastStatus = "addNetwork=${manager.addNetwork(ssidInput)}" },
                "Add Priv" to { lastStatus = "addNetworkPrivileged=${manager.addNetworkPrivileged(ssidInput)}" },
                "Update Net" to { lastStatus = "updateNetwork=${manager.updateNetwork(netId, ssidInput)}" },
                "Enable Net" to { lastStatus = "enableNetwork=${manager.enableNetwork(netId, false)}" },
                "Disable Net" to { lastStatus = "disableNetwork=${manager.disableNetwork(netId)}" },
                "Remove Net" to { lastStatus = "removeNetwork=${manager.removeNetwork(netId)}" },
                "Rm Non-Caller" to { lastStatus = "removeNonCaller=${manager.removeNonCallerConfiguredNetworks()}" },
                "Save Config" to { lastStatus = "saveConfiguration=${manager.saveConfiguration()}" },
                "Disconnect" to { lastStatus = "disconnect=${manager.disconnect()}" },
                "Reconnect" to { lastStatus = "reconnect=${manager.reconnect()}" },
                "Reassociate" to { lastStatus = "reassociate=${manager.reassociate()}" },
                "Ping Supp" to { lastStatus = "pingSupplicant=${manager.pingSupplicant()}" },
                "Enable Wi-Fi" to { lastStatus = "setWifiEnabled(true)=${manager.setWifiEnabled(true)}" },
                (if (wifiLockHeld) "Release WifiLock" else "Acquire WifiLock") to {
                    @Suppress("DEPRECATION")
                    wifiLockHeld = manager.toggleWifiLock(lockType = WifiManager.WIFI_MODE_FULL_HIGH_PERF)
                    lastStatus = "WifiLock held=$wifiLockHeld"
                },
                (if (multicastLockHeld) "Release Multicast" else "Acquire Multicast") to {
                    multicastLockHeld = manager.toggleMulticastLock()
                    lastStatus = "MulticastLock held=$multicastLockHeld"
                },
                "Start WPS" to { manager.startWps { lastStatus = it } },
                "Cancel WPS" to { manager.cancelWps { lastStatus = it } },
                style = LabActionStyle.OUTLINED,
            )
        }

        LabCollapsibleSection(title = "Suggestions & Per-SSID Roaming", icon = Icons.Default.Router) {
            LabQuickActions(
                "Get Sugg" to { lastStatus = "Suggestions: ${manager.getNetworkSuggestions().size}" },
                "Add Sugg" to { lastStatus = "addNetworkSuggestions=${manager.addNetworkSuggestions(ssidInput)}" },
                "Add Enterprise Sugg" to { lastStatus = manager.addEnterpriseNetworkSuggestion(ssidInput) },
                "Inspect EAP Config" to { lastStatus = manager.inspectWifiEnterpriseConfigFull(domainSuffixMatch = fqdnInput) },
                "Inspect Sugg Builders" to { lastStatus = manager.inspectNetworkSuggestionsFull(ssidInput) },
                "Rm Sugg" to { lastStatus = "removeNetworkSuggestions=${manager.removeNetworkSuggestions(ssidInput)}" },
                "Disallow Sugg" to { lastStatus = "disallowCurrentSuggestedNetwork=${manager.disallowCurrentSuggestedNetwork()}" },
                "Get Roaming" to { manager.getPerSsidRoamingModes { lastStatus = "Per-SSID roaming modes: ${it.size}" } },
                "Set Roaming" to { lastStatus = "setPerSsidRoamingMode=${manager.setPerSsidRoamingMode(ssidInput, WifiManager.ROAMING_MODE_NORMAL)}" },
                "Rm Roaming" to { lastStatus = "removePerSsidRoamingMode=${manager.removePerSsidRoamingMode(ssidInput)}" },
                style = LabActionStyle.OUTLINED,
            )
        }

        LabCollapsibleSection(title = "Passpoint & Local-Only Hotspot", icon = Icons.Default.WifiTethering) {
            LabTextField(value = fqdnInput, onValueChange = { fqdnInput = it }, label = "Passpoint FQDN", monospace = true)
            LabQuickActions(
                "Get Passpoint" to { lastStatus = "Passpoint configs: ${manager.getPasspointConfigurations().size}" },
                "Add Passpoint" to { lastStatus = "addOrUpdatePasspoint=${manager.addOrUpdatePasspointConfiguration(fqdnInput, "DroidSample Passpoint")}" },
                "Suggest Passpoint" to { lastStatus = manager.suggestPasspointNetwork(fqdnInput) },
                "Inspect Credential" to { lastStatus = manager.inspectPasspointCredentialFull(fqdnInput) },
                "Rm Passpoint" to { lastStatus = "removePasspoint=${manager.removePasspointConfiguration(fqdnInput)}" },
                "Flush ANQP" to { lastStatus = "flushPasspointAnqpCache=${manager.flushPasspointAnqpCache()}" },
                "Start Hotspot" to { manager.startLocalOnlyHotspot { lastStatus = it } },
                "Start Cfg Hotspot" to { manager.startLocalOnlyHotspotWithConfiguration { lastStatus = it } },
                "Validate SoftAP" to { lastStatus = "validateSoftApConfiguration=${manager.validateSoftApConfiguration()}" },
                "Inspect SoftAP" to { lastStatus = manager.buildAndInspectSoftApConfiguration() },
                style = LabActionStyle.OUTLINED,
            )
        }
    }
}

/**
 * Collapsible card displaying Wi-Fi extended capability flags and channel inspection actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtendedCapabilitiesCard(
    caps: WifiExtendedCapabilities,
    onQueryAllowed: () -> Unit,
    onQueryUsable: () -> Unit,
    onQueryChannelData: () -> Unit,
    onConvertChannel: () -> Unit,
) {
    val supportedFlags = listOf(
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
        "WPA Personal" to caps.isWpaPersonalSupported,
    ).filter { it.second }

    LabCollapsibleSection(
        title = "Extended Capabilities & Channels",
        subtitle = "${supportedFlags.size} flags active",
        initialExpanded = true,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            supportedFlags.forEach { (label, _) -> LabStatusBadge(label, tone = LabTone.SUCCESS) }
        }
        LabKeyValueList(
            "Max Specifier Channels" to "${caps.maxChannelsPerNetworkSpecifierRequest}",
            "Multi-Internet Mode" to "${caps.staConcurrencyForMultiInternetMode}",
        )
        LabQuickActions(
            "Allowed Channels" to onQueryAllowed,
            "Usable Channels" to onQueryUsable,
            "Channel Data" to onQueryChannelData,
            "Freq ↔ Channel" to onConvertChannel,
            style = LabActionStyle.OUTLINED,
        )
    }
}
