package com.example.droidsample.ui.network

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.SignalWifiBad
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.network.NearbyWifiNetwork
import com.example.droidsample.network.WifiAdapterState
import com.example.droidsample.network.WifiBand
import com.example.droidsample.network.WifiDetails
import com.example.droidsample.network.WifiDhcpSummary
import com.example.droidsample.network.WifiHardwareCapabilities
import com.example.droidsample.network.WifiStandardLabel

/**
 * Inspection view for connected Wi-Fi network, adapter state, hardware capabilities, DHCP lease,
 * nearby access points, frequency bands, generational standards, and signal metrics.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Bar with Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Wi-Fi Inspector",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Adapter State: ${formatAdapterState(adapterState)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Wi-Fi Info")
            }
        }

        if (!wifiDetails.isWifiEnabled) {
            WifiDisabledCard()
            hardwareCapabilities?.let { WifiHardwareCapabilitiesCard(caps = it) }
            return@Column
        }

        if (!wifiDetails.isConnected) {
            WifiDisconnectedCard()
            hardwareCapabilities?.let { WifiHardwareCapabilitiesCard(caps = it) }
            if (nearbyNetworks.isNotEmpty()) {
                NearbyWifiNetworksCard(
                    networks = nearbyNetworks,
                    currentRssi = wifiDetails.rssiDbm,
                    maxSignalLevel = maxSignalLevel,
                    compareSignalLevels = compareSignalLevels
                )
            }
            return@Column
        }

        // Wi-Fi Header Card (SSID & Generation Badge)
        WifiHeaderCard(wifiDetails = wifiDetails)

        // Signal Quality & RSSI Card
        SignalQualityCard(wifiDetails = wifiDetails, maxSignalLevel = maxSignalLevel)

        // Frequency & Channel Properties Card
        RadioParametersCard(wifiDetails = wifiDetails)

        // Link Speeds Card
        LinkSpeedsCard(wifiDetails = wifiDetails)

        // Hardware & Network Address Card
        HardwareAddressCard(wifiDetails = wifiDetails)

        // DHCP Lease Summary Card
        dhcpSummary?.let { WifiDhcpCard(dhcp = it) }

        // Hardware Capabilities Card
        hardwareCapabilities?.let { WifiHardwareCapabilitiesCard(caps = it) }

        // Nearby Wi-Fi Scan Results Card
        if (nearbyNetworks.isNotEmpty()) {
            NearbyWifiNetworksCard(
                networks = nearbyNetworks,
                currentRssi = wifiDetails.rssiDbm,
                maxSignalLevel = maxSignalLevel,
                compareSignalLevels = compareSignalLevels
            )
        }
    }
}

/**
 * Error-styled card shown when Wi-Fi is switched off on the device.
 */
@Composable
private fun WifiDisabledCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = "Wi-Fi is Switched Off",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Enable Wi-Fi from Android Quick Settings or Settings to inspect access points.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

/**
 * Informational card shown when Wi-Fi is enabled but not connected to any access point.
 */
@Composable
private fun WifiDisconnectedCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.SignalWifiBad,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = "No Wi-Fi Network Connected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Connect to an available Access Point or SSID to inspect link metrics.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Header card displaying the connected Wi-Fi SSID, BSSID, Wi-Fi generation/standard chips, and frequency band.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiHeaderCard(wifiDetails: WifiDetails) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = wifiDetails.ssid,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "BSSID: ${wifiDetails.bssid}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Generation badge
                SuggestionChip(
                    onClick = {},
                    label = { Text(wifiDetails.wifiStandard.generation) },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        labelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )

                // Standard label
                SuggestionChip(
                    onClick = {},
                    label = { Text(wifiDetails.wifiStandard.standardName) }
                )

                // Frequency band chip
                SuggestionChip(
                    onClick = {},
                    label = { Text(wifiDetails.band.displayName) }
                )
            }
        }
    }
}

/**
 * Card displaying the Wi-Fi RSSI in dBm, signal strength progress bar, bar level, and qualitative rating.
 */
@Composable
private fun SignalQualityCard(wifiDetails: WifiDetails, maxSignalLevel: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SignalWifi4Bar,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Signal Quality & RSSI",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "${wifiDetails.rssiDbm} dBm",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = getRssiColor(wifiDetails.rssiDbm)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Progress bar
            LinearProgressIndicator(
                progress = { wifiDetails.signalPercentage / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Signal: ${wifiDetails.signalPercentage}% (${wifiDetails.signalLevel}/$maxSignalLevel bars)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = getRssiRating(wifiDetails.rssiDbm),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Card displaying Wi-Fi radio and channel parameters including operating frequency, band, channel width, and hidden SSID status.
 */
@Composable
private fun RadioParametersCard(wifiDetails: WifiDetails) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Radio & Channel Parameters",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(12.dp))

            WifiInfoRow(label = "Operating Frequency", value = "${wifiDetails.frequencyMhz} MHz")
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "Frequency Band", value = wifiDetails.band.displayName)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "Channel Width", value = wifiDetails.channelWidth)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(
                label = "Hidden SSID",
                value = if (wifiDetails.isHiddenSsid) "Yes (Hidden Network)" else "No (Broadcasting)"
            )
        }
    }
}

/**
 * Card displaying negotiated, TX, and RX Wi-Fi link speeds.
 */
@Composable
private fun LinkSpeedsCard(wifiDetails: WifiDetails) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Wi-Fi Link Negotiated Speeds",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SpeedColumn(label = "Negotiated", speedMbps = wifiDetails.linkSpeedMbps)
                SpeedColumn(label = "TX Link Speed", speedMbps = wifiDetails.txLinkSpeedMbps)
                SpeedColumn(label = "RX Link Speed", speedMbps = wifiDetails.rxLinkSpeedMbps)
            }
        }
    }
}

/**
 * Displays a labeled Wi-Fi link speed in Mbps (or `"N/A"` if unavailable).
 */
@Composable
private fun SpeedColumn(label: String, speedMbps: Int) {
    Column {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (speedMbps > 0) "$speedMbps Mbps" else "N/A",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Card displaying the assigned IP address and interface MAC address for the Wi-Fi connection.
 */
@Composable
private fun HardwareAddressCard(wifiDetails: WifiDetails) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Addresses & Identifiers",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(12.dp))

            WifiInfoRow(label = "Assigned IP Address", value = wifiDetails.ipAddress, isMonospace = true)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "Interface MAC Address", value = wifiDetails.macAddress, isMonospace = true)
        }
    }
}

/**
 * Displays a key-value row for Wi-Fi details with optional monospace formatting.
 */
@Composable
private fun WifiInfoRow(label: String, value: String, isMonospace: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            fontFamily = if (isMonospace) FontFamily.Monospace else FontFamily.Default
        )
    }
}

/**
 * Card displaying DHCP lease parameters from [WifiDhcpSummary].
 */
@Composable
private fun WifiDhcpCard(dhcp: WifiDhcpSummary) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Router,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DHCP Lease Summary",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            WifiInfoRow(label = "IP Address", value = dhcp.ipAddress, isMonospace = true)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "Gateway", value = dhcp.gateway, isMonospace = true)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "Subnet Mask", value = dhcp.netmask, isMonospace = true)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "Primary DNS", value = dhcp.dns1, isMonospace = true)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "Secondary DNS", value = dhcp.dns2, isMonospace = true)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "DHCP Server", value = dhcp.serverAddress, isMonospace = true)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            WifiInfoRow(label = "Lease Duration", value = "${dhcp.leaseDurationSeconds} s")
        }
    }
}

/**
 * Card displaying device Wi-Fi hardware bands, standards, security, and concurrency capabilities.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiHardwareCapabilitiesCard(caps: WifiHardwareCapabilities) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.DeveloperBoard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Wi-Fi Hardware Capabilities",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val supportedLabels = buildList {
                if (caps.is24GHzSupported) add("2.4 GHz")
                if (caps.is5GHzSupported) add("5 GHz")
                if (caps.is6GHzSupported) add("6 GHz")
                if (caps.is60GHzSupported) add("60 GHz")
                if (caps.isWifi4Supported) add("Wi-Fi 4")
                if (caps.isWifi5Supported) add("Wi-Fi 5")
                if (caps.isWifi6Supported) add("Wi-Fi 6")
                if (caps.isWifi7Supported) add("Wi-Fi 7")
                if (caps.isWpa3SaeSupported) add("WPA3-SAE")
                if (caps.isWpa3SuiteBSupported) add("WPA3-SuiteB")
                if (caps.isEnhancedOpenSupported) add("OWE")
                if (caps.isEasyConnectSupported) add("DPP/EasyConnect")
                if (caps.isP2pSupported) add("Wi-Fi Direct (P2P)")
                if (caps.isTdlsSupported) add("TDLS")
                if (caps.isDeviceToApRttSupported) add("RTT")
                if (caps.isStaApConcurrencySupported) add("STA+AP")
                if (caps.isDualBandSimultaneousSupported) add("DBS")
                if (caps.isPreferredNetworkOffloadSupported) add("PNO")
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                supportedLabels.forEach { label ->
                    SuggestionChip(onClick = {}, label = { Text(label) })
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            WifiInfoRow(
                label = "Scan Throttling",
                value = if (caps.isScanThrottleEnabled) "Enabled" else "Disabled"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            WifiInfoRow(
                label = "Auto Wakeup",
                value = if (caps.isAutoWakeupEnabled) "Enabled" else "Disabled"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            WifiInfoRow(
                label = "Max Signal Level / Suggestions",
                value = "${caps.maxSignalLevel} levels / ${caps.maxNetworkSuggestionsPerApp} max"
            )
        }
    }
}

/**
 * Card listing nearby scanned [NearbyWifiNetwork] access points and comparing their RSSI
 * against the currently connected network.
 */
@Composable
private fun NearbyWifiNetworksCard(
    networks: List<NearbyWifiNetwork>,
    currentRssi: Int,
    maxSignalLevel: Int,
    compareSignalLevels: (Int, Int) -> Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.WifiFind,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Nearby Wi-Fi Networks (${networks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            networks.take(8).forEachIndexed { index, ap ->
                val cmp = if (currentRssi > -127) compareSignalLevels(ap.rssiDbm, currentRssi) else 0
                val cmpLabel = when {
                    currentRssi <= -127 -> ""
                    cmp > 0 -> " • Stronger"
                    cmp < 0 -> " • Weaker"
                    else -> " • Equal"
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ap.ssid,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${ap.band.displayName} (${ap.frequencyMhz} MHz) • ${ap.bssid}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${ap.rssiDbm} dBm (${ap.signalLevel}/$maxSignalLevel)$cmpLabel",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = getRssiColor(ap.rssiDbm)
                        )
                    }
                    if (ap.capabilities.isNotBlank()) {
                        Text(
                            text = ap.capabilities,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (index < networks.take(8).lastIndex) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
                }
            }
        }
    }
}

/**
 * Formats a [WifiAdapterState] enum into a human-readable hardware status label.
 */
private fun formatAdapterState(state: WifiAdapterState): String {
    return when (state) {
        WifiAdapterState.ENABLED -> "Enabled"
        WifiAdapterState.ENABLING -> "Enabling..."
        WifiAdapterState.DISABLED -> "Disabled"
        WifiAdapterState.DISABLING -> "Disabling..."
        WifiAdapterState.UNKNOWN -> "Unknown"
    }
}

/**
 * Returns a semantic color representing the signal strength for the given [rssi] value in dBm.
 */
private fun getRssiColor(rssi: Int): Color {
    return when {
        rssi >= -60 -> Color(0xFF2E7D32) // Excellent green
        rssi >= -75 -> Color(0xFF1565C0) // Good blue
        rssi >= -85 -> Color(0xFFEF6C00) // Fair orange
        else -> Color(0xFFC62828) // Weak red
    }
}

/**
 * Returns a qualitative signal strength description for the given [rssi] value in dBm.
 */
private fun getRssiRating(rssi: Int): String {
    return when {
        rssi >= -55 -> "Excellent Signal"
        rssi >= -67 -> "Very Good Signal"
        rssi >= -75 -> "Good Signal"
        rssi >= -85 -> "Fair / Low Signal"
        else -> "Weak / Unstable"
    }
}
