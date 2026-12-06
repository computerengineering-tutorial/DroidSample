package com.example.droidsample.ui.network

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.network.NetworkInterfaceInspector
import com.example.droidsample.network.NetworkMonitor
import com.example.droidsample.network.RealTimeTrafficRate
import com.example.droidsample.network.TrafficStatsHelper
import com.example.droidsample.network.WifiExtendedApiManager
import com.example.droidsample.network.WifiInfoManager
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.launch

/**
 * Tab items for the Network feature hub.
 *
 * @property title Short tab display title.
 * @property icon Material icon rendered in the scrollable tab bar.
 */
enum class NetworkTab(val title: String, val icon: ImageVector) {
    /** Active connection, transport, routing, and policy overview. */
    OVERVIEW("Overview", Icons.Default.Public),

    /** Connected Wi-Fi metrics, DHCP lease, capabilities, and nearby APs. */
    WIFI("Wi-Fi", Icons.Default.Wifi),

    /** Extended [android.net.wifi.WifiManager] APIs, TDLS, Passpoint, and locks. */
    WIFI_LAB("Wi-Fi Lab", Icons.Default.Tune),

    /** Real-time and cumulative system/app traffic statistics. */
    TRAFFIC("Traffic Stats", Icons.Default.Speed),

    /** Hardware and virtual network interfaces and subnet calculator. */
    INTERFACES("Interfaces", Icons.Default.Lan),

    /** DNS resolution, TCP ping latency series, and captive portal probes. */
    DIAGNOSTICS("Ping Lab", Icons.Default.Dns),

    /** Process binding, TrafficStats tagging, Wi-Fi 7 MLO, and LinkProperties lab. */
    PRO_LAB("Pro Lab", Icons.Default.Tune),

    /** VpnService TUN, IKEv2/EAP, VCN, SSL/ALPN, and IpSecTransform diagnostics. */
    IKE_VCN("IKE & VCN", Icons.Default.Shield),

    /** HttpEngine QUIC/HTTP3, async DnsResolver, ProxyInfo, and LocalSocket lab. */
    HTTP_DNS("HTTP & DNS", Icons.Default.Http),
}

/**
 * Primary root screen for Network, Wi-Fi, Traffic Statistics, and Connectivity Diagnostics.
 */
@Composable
fun NetworkScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val networkMonitor = remember(context) { NetworkMonitor(context) }
    val wifiInfoManager = remember(context) { WifiInfoManager(context) }
    val wifiExtendedApiManager = remember(context) { WifiExtendedApiManager(context) }

    val networkState by networkMonitor.networkState.collectAsStateWithLifecycle(initialValue = networkMonitor.getCurrentNetworkState())
    val isDefaultNetworkActive by networkMonitor.observeDefaultNetworkActive().collectAsStateWithLifecycle(initialValue = false)
    val defaultNetworkState by networkMonitor.observeDefaultNetwork().collectAsStateWithLifecycle(initialValue = networkMonitor.getCurrentNetworkState())
    var policyInfo by remember { mutableStateOf(networkMonitor.getConnectivityPolicyInfo()) }

    var wifiDetails by remember { mutableStateOf(wifiInfoManager.getWifiDetails()) }
    var wifiAdapterState by remember { mutableStateOf(wifiInfoManager.getWifiAdapterState()) }
    var wifiHardwareCapabilities by remember { mutableStateOf(wifiInfoManager.getHardwareCapabilities()) }
    var wifiMaxSignalLevel by remember { mutableIntStateOf(wifiInfoManager.getMaxSignalLevel()) }
    var wifiDhcpSummary by remember { mutableStateOf(wifiInfoManager.getDhcpSummary()) }
    var nearbyWifiNetworks by remember { mutableStateOf(wifiInfoManager.getNearbyNetworks()) }

    var trafficSnapshot by remember { mutableStateOf(TrafficStatsHelper.getSnapshot()) }
    var realTimeRate by remember { mutableStateOf(RealTimeTrafficRate()) }
    var adapters by remember { mutableStateOf(NetworkInterfaceInspector.getNetworkInterfaces()) }
    var selectedTabIndex by remember { mutableIntStateOf(NetworkTab.OVERVIEW.ordinal) }

    val refreshWifi = {
        wifiDetails = wifiInfoManager.getWifiDetails()
        wifiAdapterState = wifiInfoManager.getWifiAdapterState()
        wifiHardwareCapabilities = wifiInfoManager.getHardwareCapabilities()
        wifiMaxSignalLevel = wifiInfoManager.getMaxSignalLevel()
        wifiDhcpSummary = wifiInfoManager.getDhcpSummary()
        nearbyWifiNetworks = wifiInfoManager.getNearbyNetworks()
    }

    LaunchedEffect(Unit) {
        TrafficStatsHelper.observeTrafficRate(pollIntervalMs = 1000L).collect { rate ->
            realTimeRate = rate
            trafficSnapshot = TrafficStatsHelper.getSnapshot()
        }
    }

    LaunchedEffect(networkState, defaultNetworkState) {
        policyInfo = networkMonitor.getConnectivityPolicyInfo()
        refreshWifi()
        adapters = NetworkInterfaceInspector.getNetworkInterfaces()
    }

    val statusSubtitle = if (networkState.isConnected) {
        "${networkState.activeTransport.name} • ${if (networkState.capabilities.isValidated) "Validated" else "Unvalidated"}"
    } else {
        "Disconnected"
    }

    DroidLabScaffold(
        title = "Network & Wi-Fi",
        subtitle = statusSubtitle,
        onBack = onBack,
        tabs = NetworkTab.entries.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) {
        when (NetworkTab.entries[selectedTabIndex]) {
            NetworkTab.OVERVIEW -> NetworkDashboardView(networkState, policyInfo, isDefaultNetworkActive, defaultNetworkState)
            NetworkTab.WIFI -> WifiDetailsView(
                wifiDetails = wifiDetails,
                onRefresh = refreshWifi,
                adapterState = wifiAdapterState,
                hardwareCapabilities = wifiHardwareCapabilities,
                maxSignalLevel = wifiMaxSignalLevel,
                dhcpSummary = wifiDhcpSummary,
                nearbyNetworks = nearbyWifiNetworks,
                compareSignalLevels = { a, b -> wifiInfoManager.compareSignalLevels(a, b) },
            )
            NetworkTab.WIFI_LAB -> WifiExtendedToolsView(manager = wifiExtendedApiManager)
            NetworkTab.TRAFFIC -> TrafficStatsView(rate = realTimeRate, snapshot = trafficSnapshot)
            NetworkTab.INTERFACES -> NetworkInterfacesView(adapters = adapters, onRefresh = { adapters = NetworkInterfaceInspector.getNetworkInterfaces() })
            NetworkTab.DIAGNOSTICS -> PingBenchmarkView()
            NetworkTab.PRO_LAB -> NetworkExtendedTab(onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } })
            NetworkTab.IKE_VCN -> VpnIkeVcnTab()
            NetworkTab.HTTP_DNS -> HttpDnsSslTab()
        }
    }
}
