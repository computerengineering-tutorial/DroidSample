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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.network.IpAddressInfo
import com.example.droidsample.network.NetworkAdapterInfo
import com.example.droidsample.network.NetworkInterfaceInspector

/**
 * Screen displaying hardware and virtual network interface controllers (NICs).
 */
@Composable
fun NetworkInterfacesView(
    adapters: List<NetworkAdapterInfo>,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Network Interfaces",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${adapters.size} Adapters Detected (${adapters.count { it.isUp }} Active)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Interfaces")
                }
            }
        }

        if (adapters.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("No network interfaces detected on this hardware.")
                    }
                }
            }
        } else {
            items(adapters, key = { it.name }) { adapter ->
                AdapterCard(adapter = adapter)
            }
        }

        item {
            SubnetDiagnosticsCard(adapters = adapters)
        }
    }
}

/**
 * Card displaying details for a single network interface adapter, including up/down status, flags, MTU, MAC address, and assigned IPs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdapterCard(adapter: NetworkAdapterInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (adapter.isUp && !adapter.isLoopback) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Icon + Name + Up/Down Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (adapter.isUp) Color(0xFF2E7D32).copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = getAdapterIcon(adapter.name),
                            contentDescription = null,
                            tint = if (adapter.isUp) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = adapter.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = adapter.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AssistChip(
                    onClick = {},
                    label = { Text(if (adapter.isUp) "UP" else "DOWN") },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (adapter.isUp) Color(0xFF2E7D32).copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.errorContainer,
                        labelColor = if (adapter.isUp) Color(0xFF1B5E20)
                        else MaterialTheme.colorScheme.onErrorContainer
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Flags chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (adapter.isLoopback) SuggestionChip(onClick = {}, label = { Text("LOOPBACK") })
                if (adapter.isPointToPoint) SuggestionChip(onClick = {}, label = { Text("PTP") })
                if (adapter.supportsMulticast) SuggestionChip(onClick = {}, label = { Text("MULTICAST") })
                if (adapter.isVirtual) SuggestionChip(onClick = {}, label = { Text("VIRTUAL") })
                SuggestionChip(onClick = {}, label = { Text("MTU ${adapter.mtu}") })
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))

            // MAC address
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Hardware MAC",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = adapter.macAddress,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
            }

            // IP Addresses
            if (adapter.ipAddresses.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Assigned IP Addresses (${adapter.ipAddresses.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))

                adapter.ipAddresses.forEach { ip ->
                    IpAddressRow(ip = ip)
                }
            }
        }
    }
}

/**
 * Displays a single [IpAddressInfo] entry with IP version, CIDR notation, and subnet mask.
 */
@Composable
private fun IpAddressRow(ip: IpAddressInfo) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = if (ip.isIpv4) "IPv4" else "IPv6",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = buildString {
                append("${ip.address}/${ip.prefixLength}")
                if (ip.isIpv4 && ip.subnetMask.isNotBlank()) {
                    append(" (${ip.subnetMask})")
                }
            },
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Interactive IP & subnet diagnostics card exercising [NetworkInterfaceInspector] validation,
 * subnet mask conversion, subnet range calculation, and MAC formatting utilities.
 */
@Composable
private fun SubnetDiagnosticsCard(adapters: List<NetworkAdapterInfo>) {
    val firstIpv4 = remember(adapters) {
        adapters.flatMap { it.ipAddresses }.firstOrNull { it.isIpv4 && !it.isLoopback }
    }
    var ipInput by remember(firstIpv4) {
        mutableStateOf(firstIpv4?.address ?: "192.168.1.42")
    }
    var prefixInput by remember(firstIpv4) {
        mutableStateOf((firstIpv4?.prefixLength?.toInt() ?: 24).toString())
    }

    val isV4 = NetworkInterfaceInspector.isIpv4(ipInput)
    val isV6 = NetworkInterfaceInspector.isIpv6(ipInput)
    val prefix = (prefixInput.toIntOrNull() ?: 24).coerceIn(0, 32)
    val subnetMask = NetworkInterfaceInspector.prefixLengthToSubnetMask(prefix)
    val subnetRange = if (isV4) NetworkInterfaceInspector.calculateSubnetRange(ipInput, prefix) else null
    val sampleMac = remember {
        NetworkInterfaceInspector.formatMacAddress(byteArrayOf(0x02, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "IP & Subnet Calculator",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = ipInput,
                    onValueChange = { ipInput = it },
                    label = { Text("IPv4 / IPv6 Address") },
                    modifier = Modifier.weight(2f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = prefixInput,
                    onValueChange = { prefixInput = it },
                    label = { Text("CIDR") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val addressType = when {
                isV4 -> "Valid IPv4"
                isV6 -> "Valid IPv6"
                else -> "Invalid IP"
            }
            Text(
                text = "Type: $addressType • Mask: $subnetMask",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
            if (subnetRange != null) {
                Text(
                    text = "Network: ${subnetRange.first} • Broadcast: ${subnetRange.second}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "Formatted Sample MAC: $sampleMac",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Returns a Material icon corresponding to the network interface [name] prefix (e.g., `wlan`, `rmnet`, `tun`, `eth`, `lo`).
 */
private fun getAdapterIcon(name: String): ImageVector {
    val lower = name.lowercase()
    return when {
        lower.startsWith("wlan") -> Icons.Default.Wifi
        lower.startsWith("rmnet") || lower.startsWith("ccmni") || lower.startsWith("pdp") -> Icons.Default.SignalCellularAlt
        lower.startsWith("tun") || lower.startsWith("tap") || lower.startsWith("ppp") -> Icons.Default.VpnKey
        lower.startsWith("eth") -> Icons.Default.Lan
        lower.startsWith("lo") -> Icons.AutoMirrored.Filled.AltRoute
        else -> Icons.Default.Router
    }
}
