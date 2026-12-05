package com.example.droidsample.ui.network

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.network.NetworkAdapterInfo
import com.example.droidsample.network.NetworkInterfaceInspector
import com.example.droidsample.network.NetworkMonitor
import com.example.droidsample.network.RealTimeTrafficRate
import com.example.droidsample.network.TrafficSnapshot
import com.example.droidsample.network.TrafficStatsHelper
import com.example.droidsample.network.WifiDetails
import com.example.droidsample.network.WifiExtendedApiManager
import com.example.droidsample.network.WifiInfoManager
import kotlinx.coroutines.delay

/**
 * Tab items for the Network feature hub.
 */
enum class NetworkTab(val title: String, val icon: ImageVector) {
    OVERVIEW("Overview", Icons.Default.Public),
    WIFI("Wi-Fi", Icons.Default.Wifi),
    WIFI_LAB("Wi-Fi Lab", Icons.Default.Tune),
    TRAFFIC("Traffic Stats", Icons.Default.Speed),
    INTERFACES("Interfaces", Icons.Default.Lan),
    DIAGNOSTICS("Ping Lab", Icons.Default.Dns),
    PRO_LAB("Pro Lab", Icons.Default.Tune),
    IKE_VCN("IKE & VCN", Icons.Default.Shield),
    HTTP_DNS("HTTP & DNS", Icons.Default.Http)
}

/**
 * Primary root screen for Network, Wi-Fi, Traffic Statistics, and Connectivity Diagnostics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkScreen(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Services
    val networkMonitor = remember(context) { NetworkMonitor(context) }
    val wifiInfoManager = remember(context) { WifiInfoManager(context) }
    val wifiExtendedApiManager = remember(context) { WifiExtendedApiManager(context) }

    // State collections
    val networkState by networkMonitor.networkState.collectAsStateWithLifecycle(
        initialValue = networkMonitor.getCurrentNetworkState()
    )
    val isDefaultNetworkActive by networkMonitor.observeDefaultNetworkActive()
        .collectAsStateWithLifecycle(initialValue = false)
    val defaultNetworkState by networkMonitor.observeDefaultNetwork()
        .collectAsStateWithLifecycle(initialValue = networkMonitor.getCurrentNetworkState())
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

    // Live traffic and snapshot polling
    LaunchedEffect(Unit) {
        TrafficStatsHelper.observeTrafficRate(pollIntervalMs = 1000L).collect { rate ->
            realTimeRate = rate
            trafficSnapshot = TrafficStatsHelper.getSnapshot()
        }
    }

    // Wi-Fi, policy, and interface auto-refresh when network state changes
    LaunchedEffect(networkState, defaultNetworkState) {
        policyInfo = networkMonitor.getConnectivityPolicyInfo()
        refreshWifi()
        adapters = NetworkInterfaceInspector.getNetworkInterfaces()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Network & Wi-Fi Monitor") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Scrollable Tab Navigation
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier.fillMaxWidth(),
                edgePadding = 16.dp
            ) {
                NetworkTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) },
                        icon = { Icon(tab.icon, contentDescription = null) }
                    )
                }
            }

            // Tab View Body
            Box(modifier = Modifier.fillMaxSize()) {
                when (NetworkTab.entries[selectedTabIndex]) {
                    NetworkTab.OVERVIEW -> {
                        NetworkDashboardView(
                            state = networkState,
                            policyInfo = policyInfo,
                            isDefaultNetworkActive = isDefaultNetworkActive,
                            defaultNetworkState = defaultNetworkState
                        )
                    }
                    NetworkTab.WIFI -> {
                        WifiDetailsView(
                            wifiDetails = wifiDetails,
                            onRefresh = refreshWifi,
                            adapterState = wifiAdapterState,
                            hardwareCapabilities = wifiHardwareCapabilities,
                            maxSignalLevel = wifiMaxSignalLevel,
                            dhcpSummary = wifiDhcpSummary,
                            nearbyNetworks = nearbyWifiNetworks,
                            compareSignalLevels = { a, b -> wifiInfoManager.compareSignalLevels(a, b) }
                        )
                    }
                    NetworkTab.WIFI_LAB -> {
                        WifiExtendedToolsView(
                            manager = wifiExtendedApiManager
                        )
                    }
                    NetworkTab.TRAFFIC -> {
                        TrafficStatsView(
                            rate = realTimeRate,
                            snapshot = trafficSnapshot
                        )
                    }
                    NetworkTab.INTERFACES -> {
                        NetworkInterfacesView(
                            adapters = adapters,
                            onRefresh = { adapters = NetworkInterfaceInspector.getNetworkInterfaces() }
                        )
                    }
                    NetworkTab.DIAGNOSTICS -> {
                        PingBenchmarkView()
                    }
                    NetworkTab.PRO_LAB -> {
                        NetworkExtendedTab(onShowMessage = {})
                    }
                    NetworkTab.IKE_VCN -> {
                        VpnIkeVcnTab()
                    }
                    NetworkTab.HTTP_DNS -> {
                        HttpDnsSslTab()
                    }
                }
            }
        }
    }
}
