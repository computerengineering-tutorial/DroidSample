package com.example.droidsample.ui.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.droidsample.network.NetworkAdapterInfo
import com.example.droidsample.network.NetworkInterfaceInspector
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Screen displaying hardware and virtual network interface controllers (NICs).
 */
@Composable
fun NetworkInterfacesView(
    adapters: List<NetworkAdapterInfo>,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Network Interfaces",
                metrics = listOf(
                    LabMetric("Detected", "${adapters.size}", Icons.Default.Lan, LabTone.PRIMARY),
                    LabMetric("Active UP", "${adapters.count { it.isUp }}", Icons.Default.Router, LabTone.SUCCESS),
                ),
                columns = 2,
                headerAction = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Interfaces")
                    }
                },
            )
        }

        if (adapters.isEmpty()) {
            item {
                LabEmptyState(
                    icon = Icons.Default.Lan,
                    title = "No Network Interfaces",
                    subtitle = "No network interfaces detected on this hardware.",
                    actionLabel = "Refresh",
                    onAction = onRefresh,
                )
            }
        } else {
            items(adapters, key = { it.name }) { adapter ->
                AdapterCard(adapter = adapter)
            }
        }

        item { SubnetDiagnosticsCard(adapters = adapters) }
    }
}

/**
 * Card displaying details for a single network interface adapter, including up/down status, flags, MTU, MAC address, and assigned IPs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdapterCard(adapter: NetworkAdapterInfo) {
    val flags = buildList {
        if (adapter.isLoopback) add("LOOPBACK")
        if (adapter.isPointToPoint) add("PTP")
        if (adapter.supportsMulticast) add("MULTICAST")
        if (adapter.isVirtual) add("VIRTUAL")
        add("MTU ${adapter.mtu}")
    }
    val addressPairs = buildList {
        add("Hardware MAC" to adapter.macAddress)
        adapter.ipAddresses.forEach { ip ->
            val label = if (ip.isIpv4) "IPv4" else "IPv6"
            val mask = if (ip.isIpv4 && ip.subnetMask.isNotBlank()) " (${ip.subnetMask})" else ""
            val linkLocal = if (ip.isLinkLocal) " [Link-Local]" else ""
            add(label to "${ip.address}/${ip.prefixLength}$mask$linkLocal")
        }
    }

    LabSectionCard(
        title = adapter.name,
        subtitle = adapter.displayName,
        icon = getAdapterIcon(adapter.name),
        tone = if (adapter.isUp) LabTone.SUCCESS else LabTone.NEUTRAL,
        badge = { LabStatusBadge(if (adapter.isUp) "UP" else "DOWN", tone = if (adapter.isUp) LabTone.SUCCESS else LabTone.ERROR) },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            flags.forEach { LabStatusBadge(it, tone = LabTone.NEUTRAL) }
        }
        LabKeyValueList(items = addressPairs, monospace = true, copyable = true)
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
    var ipInput by remember(firstIpv4) { mutableStateOf(firstIpv4?.address ?: "192.168.1.42") }
    var prefixInput by remember(firstIpv4) { mutableStateOf((firstIpv4?.prefixLength?.toInt() ?: 24).toString()) }

    val isV4 = NetworkInterfaceInspector.isIpv4(ipInput)
    val isV6 = NetworkInterfaceInspector.isIpv6(ipInput)
    val prefix = (prefixInput.toIntOrNull() ?: 24).coerceIn(0, 32)
    val subnetMask = NetworkInterfaceInspector.prefixLengthToSubnetMask(prefix)
    val subnetRange = if (isV4) NetworkInterfaceInspector.calculateSubnetRange(ipInput, prefix) else null
    val sampleMac = remember { NetworkInterfaceInspector.formatMacAddress(byteArrayOf(0x02, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E)) }
    val addressType = when {
        isV4 -> "Valid IPv4"
        isV6 -> "Valid IPv6"
        else -> "Invalid IP"
    }

    LabSectionCard(title = "IP & Subnet Calculator", icon = Icons.Default.Calculate) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
            LabTextField(value = ipInput, onValueChange = { ipInput = it }, label = "IPv4 / IPv6 Address", monospace = true, modifier = Modifier.weight(2f))
            LabTextField(value = prefixInput, onValueChange = { prefixInput = it }, label = "CIDR", monospace = true, modifier = Modifier.weight(1f))
        }
        val rows = buildList {
            add("Type" to addressType)
            add("Subnet Mask" to subnetMask)
            if (subnetRange != null) {
                add("Network" to subnetRange.first)
                add("Broadcast" to subnetRange.second)
            }
            add("Sample MAC" to sampleMac)
        }
        LabKeyValueList(items = rows, monospace = true, copyable = true)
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
