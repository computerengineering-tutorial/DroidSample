package com.example.droidsample.ui.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.SignalWifiBad
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.network.NearbyWifiNetwork
import com.example.droidsample.network.WifiAdapterState
import com.example.droidsample.network.WifiDetails
import com.example.droidsample.network.WifiDhcpSummary
import com.example.droidsample.network.WifiHardwareCapabilities
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone

/**
 * Inspection view for connected Wi-Fi network, adapter state, hardware capabilities, DHCP lease,
 * nearby access points, frequency bands, generational standards, and signal metrics.
 */
@Composable
fun WifiDetailsView(
    wifiDetails: WifiDetails,
    onRefresh: () -> Unit,
    adapterState: WifiAdapterState = wifiDetails.adapterState,
    hardwareCapabilities: WifiHardwareCapabilities? = null,
    maxSignalLevel: Int = wifiDetails.maxSignalLevel,
    dhcpSummary: WifiDhcpSummary? = null,
    nearbyNetworks: List<NearbyWifiNetwork> = emptyList(),
    compareSignalLevels: (Int, Int) -> Int = { a, b -> a.compareTo(b) },
    modifier: Modifier = Modifier,
) {
    LabScrollPage(modifier = modifier) {
        LabSectionCard(
            title = "Wi-Fi Inspector",
            subtitle = "Adapter State: ${formatAdapterState(adapterState)}",
            icon = Icons.Default.Wifi,
            badge = {
                LabStatusBadge(
                    text = formatAdapterState(adapterState),
                    tone = if (adapterState == WifiAdapterState.ENABLED) LabTone.SUCCESS else LabTone.NEUTRAL,
                )
            },
            headerAction = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Wi-Fi Info")
                }
            },
        ) {
            if (!wifiDetails.isWifiEnabled) {
                LabBanner(
                    title = "Wi-Fi is Switched Off",
                    message = "Enable Wi-Fi from Android Quick Settings or Settings to inspect access points.",
                    tone = LabTone.ERROR,
                    icon = Icons.Default.WifiOff,
                )
            } else if (!wifiDetails.isConnected) {
                LabBanner(
                    title = "No Wi-Fi Network Connected",
                    message = "Connect to an available Access Point or SSID to inspect link metrics.",
                    tone = LabTone.WARNING,
                    icon = Icons.Default.SignalWifiBad,
                )
            }
        }

        if (wifiDetails.isWifiEnabled && wifiDetails.isConnected) {
            ConnectedWifiSummaryCard(wifiDetails = wifiDetails, maxSignalLevel = maxSignalLevel)

            LabInfoSection(
                title = "Radio & Channel Parameters",
                items = arrayOf(
                    "Operating Frequency" to "${wifiDetails.frequencyMhz} MHz",
                    "Frequency Band" to wifiDetails.band.displayName,
                    "Channel Width" to wifiDetails.channelWidth,
                    "Hidden SSID" to if (wifiDetails.isHiddenSsid) "Yes (Hidden Network)" else "No (Broadcasting)",
                ),
            )

            LabInfoSection(
                title = "Addresses & Identifiers",
                monospace = true,
                copyable = true,
                items = arrayOf(
                    "Assigned IP Address" to wifiDetails.ipAddress,
                    "Interface MAC Address" to wifiDetails.macAddress,
                ),
            )

            dhcpSummary?.let { dhcp ->
                LabInfoSection(
                    title = "DHCP Lease Summary",
                    icon = Icons.Default.Router,
                    monospace = true,
                    copyable = true,
                    items = arrayOf(
                        "IP Address" to dhcp.ipAddress,
                        "Gateway" to dhcp.gateway,
                        "Subnet Mask" to dhcp.netmask,
                        "Primary DNS" to dhcp.dns1,
                        "Secondary DNS" to dhcp.dns2,
                        "DHCP Server" to dhcp.serverAddress,
                        "Lease Duration" to "${dhcp.leaseDurationSeconds} s",
                    ),
                )
            }
        }

        hardwareCapabilities?.let { WifiHardwareCapabilitiesCard(caps = it) }

        if (wifiDetails.isWifiEnabled && nearbyNetworks.isNotEmpty()) {
            NearbyWifiNetworksCard(
                networks = nearbyNetworks,
                currentRssi = wifiDetails.rssiDbm,
                maxSignalLevel = maxSignalLevel,
                compareSignalLevels = compareSignalLevels,
            )
        }
    }
}

/**
 * Connected Wi-Fi header card combining SSID, BSSID, generational badges, RSSI meter, and link speeds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectedWifiSummaryCard(wifiDetails: WifiDetails, maxSignalLevel: Int) {
    val rssiTone = getRssiTone(wifiDetails.rssiDbm)
    val speedText = { mbps: Int -> if (mbps > 0) "$mbps Mbps" else "N/A" }

    LabSectionCard(
        title = wifiDetails.ssid,
        subtitle = "BSSID: ${wifiDetails.bssid}",
        icon = Icons.Default.SignalWifi4Bar,
        tone = rssiTone,
        badge = { LabStatusBadge(wifiDetails.wifiStandard.generation, tone = LabTone.PRIMARY) },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            LabStatusBadge(wifiDetails.wifiStandard.standardName, tone = LabTone.INFO)
            LabStatusBadge(wifiDetails.band.displayName, tone = LabTone.NEUTRAL)
            LabStatusBadge(getRssiRating(wifiDetails.rssiDbm), tone = rssiTone)
        }
        LinearProgressIndicator(
            progress = { wifiDetails.signalPercentage / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
        LabMetricGrid(
            metrics = listOf(
                LabMetric("RSSI", "${wifiDetails.rssiDbm} dBm", tone = rssiTone),
                LabMetric("Signal", "${wifiDetails.signalPercentage}% (${wifiDetails.signalLevel}/$maxSignalLevel)", tone = rssiTone),
                LabMetric("Negotiated", speedText(wifiDetails.linkSpeedMbps), Icons.Default.Speed, LabTone.PRIMARY),
                LabMetric("TX / RX", "${speedText(wifiDetails.txLinkSpeedMbps)} / ${speedText(wifiDetails.rxLinkSpeedMbps)}", tone = LabTone.INFO),
            ),
            columns = 2,
        )
    }
}

/**
 * Collapsible card displaying device Wi-Fi hardware bands, standards, security, and concurrency capabilities.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiHardwareCapabilitiesCard(caps: WifiHardwareCapabilities) {
    val supportedLabels = listOf(
        "2.4 GHz" to caps.is24GHzSupported,
        "5 GHz" to caps.is5GHzSupported,
        "6 GHz" to caps.is6GHzSupported,
        "60 GHz" to caps.is60GHzSupported,
        "Wi-Fi 4" to caps.isWifi4Supported,
        "Wi-Fi 5" to caps.isWifi5Supported,
        "Wi-Fi 6" to caps.isWifi6Supported,
        "Wi-Fi 7" to caps.isWifi7Supported,
        "WPA3-SAE" to caps.isWpa3SaeSupported,
        "WPA3-SuiteB" to caps.isWpa3SuiteBSupported,
        "OWE" to caps.isEnhancedOpenSupported,
        "DPP/EasyConnect" to caps.isEasyConnectSupported,
        "Wi-Fi Direct (P2P)" to caps.isP2pSupported,
        "TDLS" to caps.isTdlsSupported,
        "RTT" to caps.isDeviceToApRttSupported,
        "STA+AP" to caps.isStaApConcurrencySupported,
        "DBS" to caps.isDualBandSimultaneousSupported,
        "PNO" to caps.isPreferredNetworkOffloadSupported,
    ).filter { it.second }.map { it.first }

    LabCollapsibleSection(
        title = "Wi-Fi Hardware Capabilities",
        subtitle = "${supportedLabels.size} hardware features supported",
        icon = Icons.Default.DeveloperBoard,
        initialExpanded = true,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            supportedLabels.forEach { LabStatusBadge(it, tone = LabTone.SUCCESS) }
        }
        LabKeyValueList(
            "Scan Throttling" to if (caps.isScanThrottleEnabled) "Enabled" else "Disabled",
            "Auto Wakeup" to if (caps.isAutoWakeupEnabled) "Enabled" else "Disabled",
            "Max Signal / Suggestions" to "${caps.maxSignalLevel} levels / ${caps.maxNetworkSuggestionsPerApp} max",
        )
    }
}

/**
 * Collapsible card listing nearby scanned [NearbyWifiNetwork] access points and comparing their RSSI
 * against the currently connected network.
 */
@Composable
private fun NearbyWifiNetworksCard(
    networks: List<NearbyWifiNetwork>,
    currentRssi: Int,
    maxSignalLevel: Int,
    compareSignalLevels: (Int, Int) -> Int,
) {
    val visible = networks.take(8)
    LabCollapsibleSection(
        title = "Nearby Wi-Fi Networks (${networks.size})",
        icon = Icons.Default.WifiFind,
        initialExpanded = true,
    ) {
        visible.forEachIndexed { index, ap ->
            val cmp = if (currentRssi > -127) compareSignalLevels(ap.rssiDbm, currentRssi) else 0
            val cmpLabel = when {
                currentRssi <= -127 -> ""
                cmp > 0 -> " • Stronger"
                cmp < 0 -> " • Weaker"
                else -> " • Equal"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(ap.ssid, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "${ap.band.displayName} (${ap.frequencyMhz} MHz) • ${ap.bssid}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (ap.capabilities.isNotBlank()) {
                        Text(ap.capabilities, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                LabStatusBadge(
                    text = "${ap.rssiDbm} dBm (${ap.signalLevel}/$maxSignalLevel)$cmpLabel",
                    tone = getRssiTone(ap.rssiDbm),
                )
            }
            if (index < visible.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
        }
    }
}

/** Formats a [WifiAdapterState] enum into a human-readable hardware status label. */
private fun formatAdapterState(state: WifiAdapterState): String = when (state) {
    WifiAdapterState.ENABLED -> "Enabled"
    WifiAdapterState.ENABLING -> "Enabling..."
    WifiAdapterState.DISABLED -> "Disabled"
    WifiAdapterState.DISABLING -> "Disabling..."
    WifiAdapterState.UNKNOWN -> "Unknown"
}

/** Maps a Wi-Fi RSSI value in dBm to a semantic [LabTone]. */
private fun getRssiTone(rssi: Int): LabTone = when {
    rssi >= -60 -> LabTone.SUCCESS
    rssi >= -75 -> LabTone.INFO
    rssi >= -85 -> LabTone.WARNING
    else -> LabTone.ERROR
}

/** Returns a qualitative signal strength description for [rssi] in dBm. */
private fun getRssiRating(rssi: Int): String = when {
    rssi >= -55 -> "Excellent Signal"
    rssi >= -67 -> "Very Good Signal"
    rssi >= -75 -> "Good Signal"
    rssi >= -85 -> "Fair / Low Signal"
    else -> "Weak / Unstable"
}
