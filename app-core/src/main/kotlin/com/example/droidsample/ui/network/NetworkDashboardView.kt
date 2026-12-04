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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.network.ConnectivityPolicyInfo
import com.example.droidsample.network.LinkPropertiesInfo
import com.example.droidsample.network.NetworkCapabilitiesInfo
import com.example.droidsample.network.NetworkState
import com.example.droidsample.network.ProxySettings
import com.example.droidsample.network.RestrictBackgroundStatus
import com.example.droidsample.network.TransportType

/**
 * Overview dashboard displaying active connection status, transport badges, IP routing,
 * bandwidth, and system-wide connectivity policy.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkDashboardView(
    state: NetworkState,
    policyInfo: ConnectivityPolicyInfo = state.policy,
    isDefaultNetworkActive: Boolean = policyInfo.isDefaultNetworkActive,
    defaultNetworkState: NetworkState? = null,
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
        // Status Hero Card
        StatusHeroCard(state = state)

        // Capabilities & Flags Card
        CapabilitiesCard(capabilities = state.capabilities)

        // IP & Routing Details Card
        IpRoutingCard(linkProperties = state.linkProperties)

        // Bandwidth & Interface Card
        BandwidthCard(state = state)

        // Connectivity Policy & Default Network Card
        ConnectivityPolicyCard(
            policy = policyInfo,
            isDefaultNetworkActive = isDefaultNetworkActive,
            defaultNetworkState = defaultNetworkState
        )
    }
}

/**
 * Hero card displaying the overall network connectivity status, active transport type, and internet validation state.
 */
@Composable
private fun StatusHeroCard(state: NetworkState) {
    val isConnected = state.isConnected
    val isValidated = state.capabilities.isValidated

    val backgroundColor = when {
        !isConnected -> MaterialTheme.colorScheme.errorContainer
        isValidated -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }

    val contentColor = when {
        !isConnected -> MaterialTheme.colorScheme.onErrorContainer
        isValidated -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = backgroundColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getTransportIcon(state.activeTransport, isConnected),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = contentColor
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column {
                Text(
                    text = if (isConnected) {
                        getTransportTitle(state.activeTransport)
                    } else {
                        "No Internet Connection"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isValidated) Icons.Default.CheckCircle else Icons.Default.Cancel,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = contentColor
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            !isConnected -> "Disconnected"
                            isValidated -> "Validated Internet Reachability"
                            else -> "Connected (Internet Not Validated)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor
                    )
                }
            }
        }
    }
}

/**
 * Card displaying network capabilities (metered status, VPN status, captive portal) and active transport types as chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapabilitiesCard(capabilities: NetworkCapabilitiesInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Network Capabilities & Transport",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Metered status chip
                AssistChip(
                    onClick = {},
                    label = {
                        Text(if (capabilities.isMetered) "Metered Data" else "Unmetered (Free)")
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (capabilities.isMetered) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        }
                    )
                )

                // VPN status chip
                if (capabilities.isVpn) {
                    AssistChip(
                        onClick = {},
                        leadingIcon = {
                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("VPN Active") }
                    )
                }

                if (capabilities.isCaptivePortal) {
                    AssistChip(onClick = {}, label = { Text("Captive Portal") })
                }

                if (capabilities.isTemporarilyNotMetered) {
                    SuggestionChip(onClick = {}, label = { Text("Temp Unmetered") })
                }

                if (!capabilities.isNotRoaming) {
                    SuggestionChip(onClick = {}, label = { Text("Roaming") })
                }

                if (capabilities.prioritizeBandwidth) {
                    SuggestionChip(onClick = {}, label = { Text("Prioritize Bandwidth") })
                }

                if (capabilities.prioritizeLatency) {
                    SuggestionChip(onClick = {}, label = { Text("Prioritize Latency") })
                }

                // Transport chips
                capabilities.transports.forEach { transport ->
                    SuggestionChip(
                        onClick = {},
                        label = { Text(transport.name) }
                    )
                }
            }
        }
    }
}

/**
 * Card displaying IP and routing parameters including interface name, IPv4/IPv6 addresses,
 * default gateway, DNS servers, and private DNS state.
 */
@Composable
private fun IpRoutingCard(linkProperties: LinkPropertiesInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lan,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "IP & Routing Parameters",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            InfoRow(
                label = "Interface",
                value = linkProperties.interfaceName ?: "None"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "IPv4 Address",
                value = linkProperties.ipv4Addresses.firstOrNull() ?: "Unavailable"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "IPv6 Address",
                value = linkProperties.ipv6Addresses.firstOrNull() ?: "Unavailable",
                isMonospace = true
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "Default Gateway",
                value = linkProperties.gateway ?: "None / Automatic"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "DNS Servers",
                value = if (linkProperties.dnsServers.isEmpty()) {
                    "None"
                } else {
                    linkProperties.dnsServers.joinToString(", ")
                }
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "Private DNS",
                value = if (linkProperties.isPrivateDnsActive) {
                    linkProperties.privateDnsServerName ?: "Active (Automatic)"
                } else {
                    "Off"
                }
            )
        }
    }
}

/**
 * Card displaying downstream/upstream link bandwidth estimates and MTU size.
 */
@Composable
private fun BandwidthCard(state: NetworkState) {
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
                    text = "Link Bandwidth & MTU",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BandwidthStat(
                    label = "Downstream Link",
                    value = formatBandwidth(state.capabilities.downstreamBandwidthKbps)
                )
                BandwidthStat(
                    label = "Upstream Link",
                    value = formatBandwidth(state.capabilities.upstreamBandwidthKbps)
                )
                BandwidthStat(
                    label = "MTU",
                    value = if (state.linkProperties.mtu > 0) "${state.linkProperties.mtu} B" else "Auto"
                )
            }
        }
    }
}

/**
 * Card displaying system-wide connectivity policy, background data restriction status,
 * default network activity, multipath preferences, and HTTP proxy configuration.
 */
@Composable
private fun ConnectivityPolicyCard(
    policy: ConnectivityPolicyInfo,
    isDefaultNetworkActive: Boolean,
    defaultNetworkState: NetworkState?
) {
    val restrictLabel = when (policy.restrictBackgroundStatus) {
        RestrictBackgroundStatus.DISABLED -> "Disabled"
        RestrictBackgroundStatus.WHITELISTED -> "Whitelisted"
        RestrictBackgroundStatus.ENABLED -> "Enabled (Restricted)"
        RestrictBackgroundStatus.UNKNOWN -> "Unknown"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Policy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Connectivity Policy & Default Network",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            InfoRow(
                label = "Default Network Power",
                value = if (isDefaultNetworkActive) "Active (High Power)" else "Idle / Low Power"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            defaultNetworkState?.let { defState ->
                InfoRow(
                    label = "Default Network Transport",
                    value = if (defState.isConnected) defState.activeTransport.name else "Disconnected"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            InfoRow(label = "Background Data Saver", value = restrictLabel)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "Active Network Metered",
                value = if (policy.isActiveNetworkMetered) "Yes" else "No"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "Process Bound Network",
                value = if (policy.hasBoundNetworkForProcess) "Bound" else "None"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "Multipath Preferences",
                value = if (policy.multipathPreferences.isEmpty()) {
                    "None (${policy.multipathPreferenceFlags})"
                } else {
                    policy.multipathPreferences.joinToString(", ")
                }
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))

            InfoRow(
                label = "HTTP Proxy",
                value = formatProxySettings(policy.defaultProxy),
                isMonospace = policy.defaultProxy != null
            )

            policy.watchlistConfigHashHex?.let { hash ->
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
                InfoRow(label = "Watchlist Config Hash", value = hash.take(16) + "...", isMonospace = true)
            }
        }
    }
}

/**
 * Formats a [ProxySettings] instance into a concise display string.
 */
private fun formatProxySettings(proxy: ProxySettings?): String {
    if (proxy == null) return "Direct (No Proxy)"
    return when {
        !proxy.pacFileUrl.isNullOrBlank() -> "PAC: ${proxy.pacFileUrl}"
        !proxy.host.isNullOrBlank() -> "${proxy.host}:${proxy.port}"
        else -> "Configured"
    }
}

/**
 * Displays a single labeled bandwidth or MTU metric in a vertical column.
 */
@Composable
private fun BandwidthStat(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/**
 * Displays a key-value row with optional monospace formatting for network identifiers or addresses.
 */
@Composable
private fun InfoRow(label: String, value: String, isMonospace: Boolean = false) {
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
 * Returns the Material icon representing the given [transport], or a cancel icon when disconnected.
 */
private fun getTransportIcon(transport: TransportType, isConnected: Boolean): ImageVector {
    if (!isConnected) return Icons.Default.Cancel
    return when (transport) {
        TransportType.WIFI -> Icons.Default.Wifi
        TransportType.CELLULAR -> Icons.Default.SignalCellularAlt
        TransportType.ETHERNET -> Icons.Default.Lan
        TransportType.VPN -> Icons.Default.VpnKey
        else -> Icons.Default.NetworkCheck
    }
}

/**
 * Returns a human-readable connection title for the given [transport] type.
 */
private fun getTransportTitle(transport: TransportType): String {
    return when (transport) {
        TransportType.WIFI -> "Connected via Wi-Fi"
        TransportType.CELLULAR -> "Connected via Cellular (Mobile)"
        TransportType.ETHERNET -> "Connected via Ethernet"
        TransportType.VPN -> "Secure VPN Tunnel Active"
        TransportType.BLUETOOTH -> "Connected via Bluetooth Tethering"
        TransportType.USB -> "Connected via USB Tethering"
        else -> "Network Connected"
    }
}

/**
 * Formats a bandwidth value in Kbps into a human-readable string (Kbps, Mbps, or Gbps), or `"Unknown"` if non-positive.
 */
private fun formatBandwidth(kbps: Int): String {
    return when {
        kbps <= 0 -> "Unknown"
        kbps >= 1_000_000 -> String.format(java.util.Locale.US, "%.1f Gbps", kbps / 1_000_000.0)
        kbps >= 1_000 -> String.format(java.util.Locale.US, "%.1f Mbps", kbps / 1_000.0)
        else -> "$kbps Kbps"
    }
}
