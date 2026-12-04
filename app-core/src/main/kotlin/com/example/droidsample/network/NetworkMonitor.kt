package com.example.droidsample.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.ProxyInfo
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import java.net.Inet4Address
import java.net.Inet6Address

/**
 * Transport types for active networks.
 */
enum class TransportType {
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    BLUETOOTH,
    LOWPAN,
    USB,
    WIFI_AWARE,
    UNKNOWN
}

/**
 * Background data restriction status from [ConnectivityManager.getRestrictBackgroundStatus].
 */
enum class RestrictBackgroundStatus {
    DISABLED,
    WHITELISTED,
    ENABLED,
    UNKNOWN
}

/**
 * HTTP proxy configuration extracted from [ProxyInfo].
 */
data class ProxySettings(
    val host: String? = null,
    val port: Int = 0,
    val exclusionList: List<String> = emptyList(),
    val pacFileUrl: String? = null
)

/**
 * System-wide connectivity policy and multipath metadata from [ConnectivityManager].
 */
data class ConnectivityPolicyInfo(
    val isActiveNetworkMetered: Boolean = false,
    val restrictBackgroundStatus: RestrictBackgroundStatus = RestrictBackgroundStatus.UNKNOWN,
    val isDefaultNetworkActive: Boolean = false,
    val defaultProxy: ProxySettings? = null,
    val multipathPreferenceFlags: Int = 0,
    val multipathPreferences: List<String> = emptyList(),
    val hasBoundNetworkForProcess: Boolean = false,
    val watchlistConfigHashHex: String? = null
)

/**
 * Information extracted from [NetworkCapabilities].
 */
data class NetworkCapabilitiesInfo(
    val hasInternet: Boolean = false,
    val isValidated: Boolean = false,
    val isMetered: Boolean = true,
    val isVpn: Boolean = false,
    val downstreamBandwidthKbps: Int = 0,
    val upstreamBandwidthKbps: Int = 0,
    val transports: List<TransportType> = emptyList(),
    val isCaptivePortal: Boolean = false,
    val isTemporarilyNotMetered: Boolean = false,
    val isNotCongested: Boolean = true,
    val isNotRoaming: Boolean = true,
    val isNotSuspended: Boolean = true,
    val isForeground: Boolean = false,
    val isTrusted: Boolean = true,
    val isNotRestricted: Boolean = true,
    val prioritizeBandwidth: Boolean = false,
    val prioritizeLatency: Boolean = false,
    val signalStrengthDbm: Int? = null,
    val ownerUid: Int? = null
)

/**
 * Information extracted from [LinkProperties].
 */
data class LinkPropertiesInfo(
    val interfaceName: String? = null,
    val ipv4Addresses: List<String> = emptyList(),
    val ipv6Addresses: List<String> = emptyList(),
    val dnsServers: List<String> = emptyList(),
    val gateway: String? = null,
    val mtu: Int = 0,
    val domains: String? = null,
    val routes: List<String> = emptyList(),
    val httpProxy: ProxySettings? = null,
    val isPrivateDnsActive: Boolean = false,
    val privateDnsServerName: String? = null
)

/**
 * Snapshot of current network connectivity status.
 */
data class NetworkState(
    val isConnected: Boolean = false,
    val activeTransport: TransportType = TransportType.UNKNOWN,
    val capabilities: NetworkCapabilitiesInfo = NetworkCapabilitiesInfo(),
    val linkProperties: LinkPropertiesInfo = LinkPropertiesInfo(),
    val timestampMs: Long = System.currentTimeMillis(),
    val policy: ConnectivityPolicyInfo = ConnectivityPolicyInfo()
)

/**
 * Monitors device connectivity status using [ConnectivityManager] and [NetworkCallback].
 */
class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    /**
     * Cold Flow that emits [NetworkState] changes in real-time.
     */
    val networkState: Flow<NetworkState> = callbackFlow {
        if (connectivityManager == null) {
            trySend(NetworkState(isConnected = false))
            close()
            return@callbackFlow
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        var currentCapabilities: NetworkCapabilities? = null
        var currentLinkProperties: LinkProperties? = null
        var isNetworkActive = false

        fun emitCurrentState() {
            val caps = currentCapabilities
            val links = currentLinkProperties

            val capsInfo = caps?.let { parseCapabilities(it) } ?: NetworkCapabilitiesInfo()
            val linkInfo = links?.let { parseLinkProperties(it) } ?: LinkPropertiesInfo()

            val primaryTransport = capsInfo.transports.firstOrNull() ?: TransportType.UNKNOWN

            trySend(
                NetworkState(
                    isConnected = isNetworkActive,
                    activeTransport = primaryTransport,
                    capabilities = capsInfo,
                    linkProperties = linkInfo,
                    timestampMs = System.currentTimeMillis(),
                    policy = getConnectivityPolicyInfo()
                )
            )
        }

        // Initialize with current active network if available
        val activeNetwork = connectivityManager.activeNetwork
        if (activeNetwork != null) {
            isNetworkActive = true
            currentCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
            currentLinkProperties = connectivityManager.getLinkProperties(activeNetwork)
            emitCurrentState()
        } else {
            emitCurrentState()
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isNetworkActive = true
                currentCapabilities = connectivityManager.getNetworkCapabilities(network)
                currentLinkProperties = connectivityManager.getLinkProperties(network)
                emitCurrentState()
            }

            override fun onLost(network: Network) {
                // Check if there is still an active network remaining
                val currentActive = connectivityManager.activeNetwork
                if (currentActive == null || currentActive == network) {
                    isNetworkActive = false
                    currentCapabilities = null
                    currentLinkProperties = null
                } else {
                    currentCapabilities = connectivityManager.getNetworkCapabilities(currentActive)
                    currentLinkProperties = connectivityManager.getLinkProperties(currentActive)
                }
                emitCurrentState()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                currentCapabilities = networkCapabilities
                emitCurrentState()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                currentLinkProperties = linkProperties
                emitCurrentState()
            }
        }

        connectivityManager.registerNetworkCallback(request, callback)

        awaitClose {
            try {
                connectivityManager.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
                // Ignore unregister exceptions on teardown
            }
        }
    }.conflate()

    /**
     * Synchronously read the current [NetworkState] snapshot.
     */
    fun getCurrentNetworkState(): NetworkState {
        val cm = connectivityManager ?: return NetworkState(isConnected = false)
        val activeNetwork = cm.activeNetwork ?: return NetworkState(isConnected = false)
        val caps = cm.getNetworkCapabilities(activeNetwork)
        val links = cm.getLinkProperties(activeNetwork)

        val capsInfo = caps?.let { parseCapabilities(it) } ?: NetworkCapabilitiesInfo()
        val linkInfo = links?.let { parseLinkProperties(it) } ?: LinkPropertiesInfo()

        return NetworkState(
            isConnected = true,
            activeTransport = capsInfo.transports.firstOrNull() ?: TransportType.UNKNOWN,
            capabilities = capsInfo,
            linkProperties = linkInfo,
            timestampMs = System.currentTimeMillis(),
            policy = getConnectivityPolicyInfo()
        )
    }

    /**
     * Reads system-wide [ConnectivityManager] policy, proxy, background restriction, and multipath metadata.
     */
    fun getConnectivityPolicyInfo(): ConnectivityPolicyInfo {
        val cm = connectivityManager ?: return ConnectivityPolicyInfo()
        val activeNetwork = cm.activeNetwork

        val isMetered = try {
            cm.isActiveNetworkMetered
        } catch (_: SecurityException) {
            false
        }

        val restrictStatus = when (cm.restrictBackgroundStatus) {
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED -> RestrictBackgroundStatus.DISABLED
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> RestrictBackgroundStatus.WHITELISTED
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> RestrictBackgroundStatus.ENABLED
            else -> RestrictBackgroundStatus.UNKNOWN
        }

        val defaultActive = try {
            cm.isDefaultNetworkActive
        } catch (_: Exception) {
            false
        }

        val defaultProxy = cm.defaultProxy?.let { parseProxyInfo(it) }

        var multipathFlags = 0
        val multipathLabels = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activeNetwork != null) {
            multipathFlags = try {
                cm.getMultipathPreference(activeNetwork)
            } catch (_: Exception) {
                0
            }
            if ((multipathFlags and ConnectivityManager.MULTIPATH_PREFERENCE_HANDOVER) != 0) {
                multipathLabels.add("HANDOVER")
            }
            if ((multipathFlags and ConnectivityManager.MULTIPATH_PREFERENCE_RELIABILITY) != 0) {
                multipathLabels.add("RELIABILITY")
            }
            if ((multipathFlags and ConnectivityManager.MULTIPATH_PREFERENCE_PERFORMANCE) != 0) {
                multipathLabels.add("PERFORMANCE")
            }
        }

        val hasBoundNetwork = cm.boundNetworkForProcess != null

        val watchlistHash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                cm.networkWatchlistConfigHash?.joinToString("") { "%02x".format(it) }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        return ConnectivityPolicyInfo(
            isActiveNetworkMetered = isMetered,
            restrictBackgroundStatus = restrictStatus,
            isDefaultNetworkActive = defaultActive,
            defaultProxy = defaultProxy,
            multipathPreferenceFlags = multipathFlags,
            multipathPreferences = multipathLabels,
            hasBoundNetworkForProcess = hasBoundNetwork,
            watchlistConfigHashHex = watchlistHash
        )
    }

    /**
     * Cold Flow that emits whenever the default data network becomes active (high-power state).
     */
    fun observeDefaultNetworkActive(): Flow<Boolean> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            trySend(false)
            close()
            return@callbackFlow
        }

        trySend(cm.isDefaultNetworkActive)
        val listener = ConnectivityManager.OnNetworkActiveListener {
            trySend(cm.isDefaultNetworkActive)
        }
        cm.addDefaultNetworkActiveListener(listener)

        awaitClose {
            try {
                cm.removeDefaultNetworkActiveListener(listener)
            } catch (_: Exception) {
                // Ignore listener removal errors on teardown
            }
        }
    }.conflate()

    /**
     * Cold Flow tracking the system default network via [ConnectivityManager.registerDefaultNetworkCallback].
     */
    fun observeDefaultNetwork(): Flow<NetworkState> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            trySend(NetworkState(isConnected = false))
            close()
            return@callbackFlow
        }

        var currentCaps: NetworkCapabilities? = null
        var currentLinks: LinkProperties? = null
        var active = false

        fun emitDefault() {
            val capsInfo = currentCaps?.let { parseCapabilities(it) } ?: NetworkCapabilitiesInfo()
            val linkInfo = currentLinks?.let { parseLinkProperties(it) } ?: LinkPropertiesInfo()
            trySend(
                NetworkState(
                    isConnected = active,
                    activeTransport = capsInfo.transports.firstOrNull() ?: TransportType.UNKNOWN,
                    capabilities = capsInfo,
                    linkProperties = linkInfo,
                    timestampMs = System.currentTimeMillis(),
                    policy = getConnectivityPolicyInfo()
                )
            )
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                active = true
                currentCaps = cm.getNetworkCapabilities(network)
                currentLinks = cm.getLinkProperties(network)
                emitDefault()
            }

            override fun onLost(network: Network) {
                active = false
                currentCaps = null
                currentLinks = null
                emitDefault()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                currentCaps = networkCapabilities
                emitDefault()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                currentLinks = linkProperties
                emitDefault()
            }
        }

        cm.registerDefaultNetworkCallback(callback)

        awaitClose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
                // Ignore unregister exceptions on teardown
            }
        }
    }.conflate()

    private fun parseCapabilities(capabilities: NetworkCapabilities): NetworkCapabilitiesInfo {
        val transports = mutableListOf<TransportType>()
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            transports.add(TransportType.WIFI)
        }
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            transports.add(TransportType.CELLULAR)
        }
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            transports.add(TransportType.ETHERNET)
        }
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            transports.add(TransportType.VPN)
        }
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) {
            transports.add(TransportType.BLUETOOTH)
        }
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_LOWPAN)) {
            transports.add(TransportType.LOWPAN)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_USB)) {
            transports.add(TransportType.USB)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI_AWARE)) {
            transports.add(TransportType.WIFI_AWARE)
        }

        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isNotMetered = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val isNotVpn = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        val isCaptivePortal = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        val isTrusted = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_TRUSTED)
        val isNotRestricted = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)

        val isTempNotMetered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
        } else {
            false
        }

        val isNotCongested = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_CONGESTED)
        } else {
            true
        }
        val isNotRoaming = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)
        } else {
            true
        }
        val isNotSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        } else {
            true
        }
        val isForeground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_FOREGROUND)
        } else {
            false
        }

        val prioritizeBandwidth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_PRIORITIZE_BANDWIDTH)
        } else {
            false
        }
        val prioritizeLatency = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_PRIORITIZE_LATENCY)
        } else {
            false
        }

        val signalStrength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val raw = capabilities.signalStrength
            if (raw != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) raw else null
        } else {
            null
        }

        val ownerUid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            capabilities.ownerUid
        } else {
            null
        }

        return NetworkCapabilitiesInfo(
            hasInternet = hasInternet,
            isValidated = isValidated,
            isMetered = !isNotMetered,
            isVpn = !isNotVpn,
            downstreamBandwidthKbps = capabilities.linkDownstreamBandwidthKbps,
            upstreamBandwidthKbps = capabilities.linkUpstreamBandwidthKbps,
            transports = transports,
            isCaptivePortal = isCaptivePortal,
            isTemporarilyNotMetered = isTempNotMetered,
            isNotCongested = isNotCongested,
            isNotRoaming = isNotRoaming,
            isNotSuspended = isNotSuspended,
            isForeground = isForeground,
            isTrusted = isTrusted,
            isNotRestricted = isNotRestricted,
            prioritizeBandwidth = prioritizeBandwidth,
            prioritizeLatency = prioritizeLatency,
            signalStrengthDbm = signalStrength,
            ownerUid = ownerUid
        )
    }

    private fun parseLinkProperties(linkProperties: LinkProperties): LinkPropertiesInfo {
        val ipv4List = mutableListOf<String>()
        val ipv6List = mutableListOf<String>()

        for (la in linkProperties.linkAddresses) {
            val addr = la.address
            if (addr is Inet4Address) {
                ipv4List.add("${addr.hostAddress}/${la.prefixLength}")
            } else if (addr is Inet6Address) {
                ipv6List.add("${addr.hostAddress}/${la.prefixLength}")
            }
        }

        val dnsList = linkProperties.dnsServers.mapNotNull { it.hostAddress }

        // Find default gateway from routes and format all route descriptors
        var gateway: String? = null
        val routeDescriptions = mutableListOf<String>()
        for (route in linkProperties.routes) {
            if (route.isDefaultRoute && route.gateway != null && gateway == null) {
                gateway = route.gateway?.hostAddress
            }
            routeDescriptions.add(route.toString())
        }

        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            linkProperties.mtu
        } else {
            0
        }

        val httpProxy = linkProperties.httpProxy?.let { parseProxyInfo(it) }

        val privateDnsActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProperties.isPrivateDnsActive
        } else {
            false
        }
        val privateDnsServer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProperties.privateDnsServerName
        } else {
            null
        }

        return LinkPropertiesInfo(
            interfaceName = linkProperties.interfaceName,
            ipv4Addresses = ipv4List,
            ipv6Addresses = ipv6List,
            dnsServers = dnsList,
            gateway = gateway,
            mtu = mtu,
            domains = linkProperties.domains,
            routes = routeDescriptions,
            httpProxy = httpProxy,
            isPrivateDnsActive = privateDnsActive,
            privateDnsServerName = privateDnsServer
        )
    }

    private fun parseProxyInfo(proxyInfo: ProxyInfo): ProxySettings {
        val pacUrl = proxyInfo.pacFileUrl?.toString()?.takeIf { it.isNotBlank() }
        return ProxySettings(
            host = proxyInfo.host,
            port = proxyInfo.port,
            exclusionList = proxyInfo.exclusionList?.toList() ?: emptyList(),
            pacFileUrl = pacUrl
        )
    }
}
