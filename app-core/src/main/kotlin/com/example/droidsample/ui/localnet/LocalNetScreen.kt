package com.example.droidsample.ui.localnet

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/**
 * Navigation tabs hosted inside [LocalNetScreen].
 */
enum class LocalNetTab(val title: String, val icon: ImageVector) {
    WIFI_DIRECT("Wi-Fi Direct", Icons.Default.WifiTethering),
    WIFI_AWARE("Wi-Fi Aware", Icons.Default.Share),
    WIFI_RTT("Wi-Fi RTT", Icons.Default.Radar),
    NSD("NSD mDNS", Icons.Default.Dns),
    UWB("UWB", Icons.Default.NearMe),
}

/**
 * Local Networking & Proximity playground screen exposing interactive tabs for
 * Wi-Fi Direct (P2P), Wi-Fi Aware (NAN), Wi-Fi RTT (802.11mc), NSD (mDNS), and UWB Ranging.
 */
@Composable
fun LocalNetScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableStateOf(LocalNetTab.WIFI_DIRECT) }
    val tabs = remember { LocalNetTab.entries.map { LabTab(it.title, it.icon) } }

    DroidLabScaffold(
        title = "Local Net & Proximity",
        subtitle = "P2P, NAN, 802.11mc RTT, mDNS & UWB",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTab.ordinal,
        onSelectTab = { selectedTab = LocalNetTab.entries[it] },
    ) {
        when (selectedTab) {
            LocalNetTab.WIFI_DIRECT -> WifiDirectTab(Modifier.fillMaxSize())
            LocalNetTab.WIFI_AWARE -> WifiAwareTab(Modifier.fillMaxSize())
            LocalNetTab.WIFI_RTT -> WifiRttTab(Modifier.fillMaxSize())
            LocalNetTab.NSD -> NsdTab(Modifier.fillMaxSize())
            LocalNetTab.UWB -> UwbTab(Modifier.fillMaxSize())
        }
    }
}
