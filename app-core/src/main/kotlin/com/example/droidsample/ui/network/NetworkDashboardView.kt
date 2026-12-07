package com.example.droidsample.ui.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.droidsample.network.ConnectivityPolicyInfo
import com.example.droidsample.network.LinkPropertiesInfo
import com.example.droidsample.network.NetworkCapabilitiesInfo
import com.example.droidsample.network.NetworkState
import com.example.droidsample.network.ProxySettings
import com.example.droidsample.network.RestrictBackgroundStatus
import com.example.droidsample.network.TransportType
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Overview dashboard displaying active connection status, transport badges, IP routing,
 * bandwidth, and system-wide connectivity policy.
 */
@Composable
fun NetworkDashboardView(
    state: NetworkState,
    policyInfo: ConnectivityPolicyInfo = state.policy,
    isDefaultNetworkActive: Boolean = policyInfo.isDefaultNetworkActive,
    defaultNetworkState: NetworkState? = null,
    modifier: Modifier = Modifier,
) {
    val isConnected = state.isConnected
    val isValidated = state.capabilities.isValidated
    val statusTone = when {
        !isConnected -> LabTone.ERROR
        isValidated -> LabTone.SUCCESS
        else -> LabTone.WARNING
    }
    val statusSubtitle = when {
        !isConnected -> "Disconnected"
        isValidated -> "Validated Internet Reachability"
        else -> "Connected (Internet Not Validated)"
    }

    LabScrollPage(modifier = modifier) {
        LabBanner(
            title = if (isConnected) getTransportTitle(state.activeTransport) else "No Internet Connection",
            message = statusSubtitle,
            tone = statusTone,
            icon = getTransportIcon(state.activeTransport, isConnected),
        )

        LabMetricCard(
            title = "Link Bandwidth & MTU",
            icon = Icons.Default.Speed,
            metrics = listOf(
                LabMetric("Downstream", formatBandwidth(state.capabilities.downstreamBandwidthKbps), tone = LabTone.PRIMARY),
                LabMetric("Upstream", formatBandwidth(state.capabilities.upstreamBandwidthKbps), tone = LabTone.INFO),
                LabMetric("MTU", if (state.linkProperties.mtu > 0) "${state.linkProperties.mtu} B" else "Auto", tone = LabTone.NEUTRAL),
            ),
            columns = 3,
        )

        CapabilitiesCard(capabilities = state.capabilities)
        IpRoutingCard(linkProperties = state.linkProperties)
        ConnectivityPolicyCard(policyInfo, isDefaultNetworkActive, defaultNetworkState, state.timestampMs)
    }
}

/**
 * Card displaying network capabilities (metered status, VPN status, captive portal) and active transport types as badges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapabilitiesCard(capabilities: NetworkCapabilitiesInfo) {
    val badges = buildList {
        add(
            (if (capabilities.isMetered) "Metered Data" else "Unmetered (Free)") to
                if (capabilities.isMetered) LabTone.WARNING else LabTone.SUCCESS,
        )
        if (capabilities.hasInternet) add("Internet" to LabTone.SUCCESS) else add("No Internet" to LabTone.NEUTRAL)
        add((if (capabilities.isNotCongested) "Uncongested" else "Congested") to if (capabilities.isNotCongested) LabTone.SUCCESS else LabTone.WARNING)
        add((if (capabilities.isNotSuspended) "Active" else "Suspended") to if (capabilities.isNotSuspended) LabTone.NEUTRAL else LabTone.WARNING)
        if (capabilities.isForeground) add("Foreground" to LabTone.INFO)
        add((if (capabilities.isTrusted) "Trusted" else "Untrusted") to if (capabilities.isTrusted) LabTone.SUCCESS else LabTone.WARNING)
        add((if (capabilities.isNotRestricted) "Unrestricted" else "Restricted") to if (capabilities.isNotRestricted) LabTone.NEUTRAL else LabTone.WARNING)
        if (capabilities.isVpn) add("VPN Active" to LabTone.INFO)
        if (capabilities.isCaptivePortal) add("Captive Portal" to LabTone.ERROR)
        if (capabilities.isTemporarilyNotMetered) add("Temp Unmetered" to LabTone.INFO)
        if (!capabilities.isNotRoaming) add("Roaming" to LabTone.WARNING)
        if (capabilities.prioritizeBandwidth) add("Prioritize Bandwidth" to LabTone.PRIMARY)
        if (capabilities.prioritizeLatency) add("Prioritize Latency" to LabTone.PRIMARY)
        capabilities.transports.forEach { add(it.name to LabTone.NEUTRAL) }
    }

    LabSectionCard(title = "Network Capabilities & Transport", icon = Icons.Default.NetworkCheck) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        ) {
            badges.forEach { (label, tone) -> LabStatusBadge(text = label, tone = tone) }
        }
        LabKeyValueRow(
            label = "Signal Strength",
            value = capabilities.signalStrengthDbm?.let { "$it dBm" } ?: "N/A",
            monospace = true,
        )
    }
}

/**
 * Card displaying IP and routing parameters including interface name, IPv4/IPv6 addresses,
 * default gateway, DNS servers, and private DNS state.
 */
@Composable
private fun IpRoutingCard(linkProperties: LinkPropertiesInfo) {
    val privateDns = if (linkProperties.isPrivateDnsActive) {
        linkProperties.privateDnsServerName ?: "Active (Automatic)"
    } else {
        "Off"
    }
    LabInfoSection(
        title = "IP & Routing Parameters",
        icon = Icons.Default.Lan,
        monospace = true,
        copyable = true,
        items = arrayOf(
            "Interface" to (linkProperties.interfaceName ?: "None"),
            "IPv4 Address" to (linkProperties.ipv4Addresses.firstOrNull() ?: "Unavailable"),
            "IPv6 Address" to (linkProperties.ipv6Addresses.firstOrNull() ?: "Unavailable"),
            "Default Gateway" to (linkProperties.gateway ?: "None / Automatic"),
            "DNS Servers" to if (linkProperties.dnsServers.isEmpty()) "None" else linkProperties.dnsServers.joinToString(", "),
            "Private DNS" to privateDns,
        ),
    )
}

/**
 * Card displaying system-wide connectivity policy, background data restriction status,
 * default network activity, multipath preferences, and HTTP proxy configuration.
 */
@Composable
private fun ConnectivityPolicyCard(
    policy: ConnectivityPolicyInfo,
    isDefaultNetworkActive: Boolean,
    defaultNetworkState: NetworkState?,
    snapshotTimestampMs: Long,
) {
    val restrictLabel = when (policy.restrictBackgroundStatus) {
        RestrictBackgroundStatus.DISABLED -> "Disabled"
        RestrictBackgroundStatus.WHITELISTED -> "Whitelisted"
        RestrictBackgroundStatus.ENABLED -> "Enabled (Restricted)"
        RestrictBackgroundStatus.UNKNOWN -> "Unknown"
    }
    val multipath = if (policy.multipathPreferences.isEmpty()) {
        "None (${policy.multipathPreferenceFlags})"
    } else {
        policy.multipathPreferences.joinToString(", ")
    }
    val items = buildList {
        add("Default Network Power" to if (isDefaultNetworkActive) "Active (High Power)" else "Idle / Low Power")
        defaultNetworkState?.let { add("Default Transport" to if (it.isConnected) it.activeTransport.name else "Disconnected") }
        add("Background Data Saver" to restrictLabel)
        add("Active Network Metered" to if (policy.isActiveNetworkMetered) "Yes" else "No")
        add("Process Bound Network" to if (policy.hasBoundNetworkForProcess) "Bound" else "None")
        add("Multipath Preferences" to multipath)
        add("HTTP Proxy" to formatProxySettings(policy.defaultProxy))
        policy.watchlistConfigHashHex?.let { add("Watchlist Config Hash" to "${it.take(16)}...") }
        add("Snapshot Time" to LabFormatters.formatTimestamp(snapshotTimestampMs))
    }

    LabSectionCard(title = "Connectivity Policy & Default Network", icon = Icons.Default.Policy) {
        LabKeyValueList(items = items, monospace = true, copyable = true)
    }
}

/** Formats a [ProxySettings] instance into a concise display string. */
private fun formatProxySettings(proxy: ProxySettings?): String {
    if (proxy == null) return "Direct (No Proxy)"
    return when {
        !proxy.pacFileUrl.isNullOrBlank() -> "PAC: ${proxy.pacFileUrl}"
        !proxy.host.isNullOrBlank() -> "${proxy.host}:${proxy.port}"
        else -> "Configured"
    }
}

/** Returns the Material icon representing [transport], or a cancel icon when disconnected. */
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

/** Returns a human-readable connection title for [transport]. */
private fun getTransportTitle(transport: TransportType): String = when (transport) {
    TransportType.WIFI -> "Connected via Wi-Fi"
    TransportType.CELLULAR -> "Connected via Cellular (Mobile)"
    TransportType.ETHERNET -> "Connected via Ethernet"
    TransportType.VPN -> "Secure VPN Tunnel Active"
    TransportType.BLUETOOTH -> "Connected via Bluetooth Tethering"
    TransportType.USB -> "Connected via USB Tethering"
    else -> "Network Connected"
}

/** Formats a bandwidth value in Kbps into Kbps, Mbps, or Gbps, or `"Unknown"` if non-positive. */
private fun formatBandwidth(kbps: Int): String = when {
    kbps <= 0 -> "Unknown"
    kbps >= 1_000_000 -> String.format(Locale.US, "%.1f Gbps", kbps / 1_000_000.0)
    kbps >= 1_000 -> String.format(Locale.US, "%.1f Mbps", kbps / 1_000.0)
    else -> "$kbps Kbps"
}
