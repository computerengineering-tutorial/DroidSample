package com.example.droidsample.network

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.CaptivePortal
import android.net.ConnectivityDiagnosticsManager
import android.net.ConnectivityManager
import android.net.EthernetNetworkSpecifier
import android.net.IpSecManager
import android.net.L2capNetworkSpecifier
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.MacAddress
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.RouteInfo
import android.net.SocketKeepalive
import android.net.TrafficStats
import android.net.VpnManager
import android.net.wifi.MloLink
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.system.OsConstants
import androidx.annotation.RequiresApi
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executor

/**
 * Snapshot of [ConnectivityManager] process binding, background data policy, and multipath preference.
 */
data class ConnectivityBindingSnapshot(
    val activeNetworkSummary: String = "None",
    val boundNetworkSummary: String = "Unbound (System Default)",
    val isBoundToProcess: Boolean = false,
    val isDefaultNetworkActive: Boolean = false,
    val restrictBackgroundStatus: Int = ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED,
    val restrictBackgroundLabel: String = "Unknown",
    val multipathPreference: Int? = null,
    val multipathLabels: List<String> = emptyList(),
    val interfaceName: String? = null,
    val dnsServers: List<String> = emptyList(),
    val linkDownstreamKbps: Int? = null,
    val linkUpstreamKbps: Int? = null,
    val backgroundDataSetting: Boolean = true,
    val networkPreference: Int = -1,
    val connectionOwnerUidProbe: String? = null,
    val error: String? = null
)

/**
 * Snapshot of [TrafficStats] totals, mobile counters, current app UID stats (including TCP/UDP),
 * interface counters (API 31+), and thread tag/UID state.
 */
data class ExtendedTrafficSnapshot(
    val uid: Int,
    val totalRxBytes: Long,
    val totalTxBytes: Long,
    val mobileRxBytes: Long,
    val mobileTxBytes: Long,
    val uidRxBytes: Long,
    val uidTxBytes: Long,
    val uidRxPackets: Long,
    val uidTxPackets: Long,
    val uidTcpRxBytes: Long = TrafficStats.UNSUPPORTED.toLong(),
    val uidTcpTxBytes: Long = TrafficStats.UNSUPPORTED.toLong(),
    val uidTcpRxSegments: Long = TrafficStats.UNSUPPORTED.toLong(),
    val uidTcpTxSegments: Long = TrafficStats.UNSUPPORTED.toLong(),
    val uidUdpRxBytes: Long = TrafficStats.UNSUPPORTED.toLong(),
    val uidUdpTxBytes: Long = TrafficStats.UNSUPPORTED.toLong(),
    val uidUdpRxPackets: Long = TrafficStats.UNSUPPORTED.toLong(),
    val uidUdpTxPackets: Long = TrafficStats.UNSUPPORTED.toLong(),
    val ifaceName: String? = null,
    val ifaceRxBytes: Long = TrafficStats.UNSUPPORTED.toLong(),
    val ifaceTxBytes: Long = TrafficStats.UNSUPPORTED.toLong(),
    val ifaceRxPackets: Long = TrafficStats.UNSUPPORTED.toLong(),
    val ifaceTxPackets: Long = TrafficStats.UNSUPPORTED.toLong(),
    val threadStatsTag: Int,
    val threadStatsUid: Int = -1
)

/**
 * Summary of an affiliated Wi-Fi 7 [MloLink].
 */
data class MloLinkSummary(
    val linkId: Int,
    val band: String,
    val channel: Int,
    val state: String,
    val apMacAddress: String?,
    val staMacAddress: String?
)

/**
 * Wi-Fi 7 / MLO and extended [WifiInfo] link speed & security snapshot.
 */
data class WifiMloSnapshot(
    val wifiStandardLabel: String = "Unknown",
    val currentSecurityTypeLabel: String = "Unknown",
    val maxSupportedTxMbps: Int? = null,
    val maxSupportedRxMbps: Int? = null,
    val apMldMacAddress: String? = null,
    val apMloLinkId: Int? = null,
    val applicableRedactions: Long? = null,
    val associatedMloLinksCount: Int = 0,
    val informationElementsCount: Int = 0,
    val passpointFqdn: String? = null,
    val passpointProviderFriendlyName: String? = null,
    val passpointUniqueId: String? = null,
    val subscriptionId: Int? = null,
    val supplicantStateLabel: String? = null,
    val isRestricted: Boolean? = null,
    val frequencyUnits: String = WifiInfo.FREQUENCY_UNITS,
    val linkSpeedUnits: String = WifiInfo.LINK_SPEED_UNITS,
    val affiliatedMloLinks: List<MloLinkSummary> = emptyList(),
    val isAvailable: Boolean = false,
    val note: String? = null
)

/**
 * Role options mapped to [L2capNetworkSpecifier] role constants (API 36+).
 */
enum class L2capRoleOption(val label: String) {
    ANY("ROLE_ANY"),
    CLIENT("ROLE_CLIENT"),
    SERVER("ROLE_SERVER")
}

/**
 * Header compression options mapped to [L2capNetworkSpecifier] header compression constants (API 36+).
 */
enum class L2capHeaderCompressionOption(val label: String) {
    ANY("ANY"),
    NONE("NONE"),
    SIXLOWPAN("6LoWPAN")
}

/**
 * Diagnostic snapshot of building and inspecting an [L2capNetworkSpecifier] (API 36+).
 */
data class L2capSpecifierSnapshot(
    val isSupportedApi: Boolean,
    val roleLabel: String = "",
    val psm: Int = 0,
    val headerCompressionLabel: String = "",
    val remoteAddress: String = "",
    val canBeSatisfiedBySame: Boolean = false,
    val redactedSummary: String = "",
    val networkRequestSummary: String = "",
    val error: String? = null
)

/**
 * Detailed breakdown of a [LinkAddress] entry including scope, flags, IP family, and global-preferred status.
 */
data class LinkAddressDetail(
    val address: String,
    val prefixLength: Int,
    val scope: Int,
    val scopeLabel: String,
    val flags: Int,
    val flagsLabels: List<String>,
    val isGlobalPreferred: Boolean,
    val isIpv4: Boolean,
    val isIpv6: Boolean
)

/**
 * Summary of a [RouteInfo] entry from [LinkProperties.getRoutes].
 */
data class RouteSummary(
    val destination: String,
    val gateway: String?,
    val interfaceName: String?,
    val typeLabel: String,
    val hasGateway: Boolean,
    val isDefaultRoute: Boolean
)

/**
 * Detailed [LinkProperties] inspection covering domains, MTU, routes, Wake-on-LAN support,
 * stacked interface summary, address-family flags, and per-[LinkAddress] breakdown.
 */
data class LinkPropertiesDetailSnapshot(
    val interfaceName: String? = null,
    val domains: String? = null,
    val mtu: Int? = null,
    val isWakeOnLanSupported: Boolean? = null,
    val stackedLinksInterfaces: List<String> = emptyList(),
    val hasGlobalIpv6Address: Boolean = false,
    val hasIpv4Address: Boolean = false,
    val hasIpv4DefaultRoute: Boolean = false,
    val hasIpv6DefaultRoute: Boolean = false,
    val linkAddresses: List<LinkAddressDetail> = emptyList(),
    val routes: List<RouteSummary> = emptyList(),
    val dnsServers: List<String> = emptyList(),
    val error: String? = null
)

/**
 * Result of building a customized [NetworkRequest] via [NetworkRequest.Builder] options
 * (`addCapability`, `removeCapability`, `setNetworkSpecifier`, `setIncludeOtherUidNetworks`)
 * alongside active [NetworkCapabilities.getSignalStrength] (API 29+).
 */
data class NetworkRequestPreviewResult(
    val summary: String = "",
    val addedCapabilities: List<String> = emptyList(),
    val removedCapabilities: List<String> = emptyList(),
    val includeOtherUidNetworks: Boolean = false,
    val specifierSummary: String = "None",
    val activeSignalStrengthDbm: Int? = null,
    val error: String? = null
)

/**
 * Snapshot of [VpnManager] provisioned profile state and [ConnectivityDiagnosticsManager] availability.
 */
data class VpnAndDiagnosticsSnapshot(
    val vpnManagerSupported: Boolean = false,
    val vpnActionEventConstant: String? = null,
    val hasProvisionedVpnProfile: Boolean = false,
    val vpnProfileType: Int? = null,
    val vpnSessionId: String? = null,
    val isAlwaysOn: Boolean = false,
    val isLockdownEnabled: Boolean = false,
    val diagnosticsSupported: Boolean = false,
    val diagnosticsEvents: List<String> = emptyList(),
    val error: String? = null
)

/**
 * Extended network lab covering [ConnectivityManager] process binding & multipath preferences,
 * [TrafficStats] UID/thread-tag inspection, Wi-Fi 7 / MLO [WifiInfo] details, [VpnManager],
 * and [ConnectivityDiagnosticsManager].
 */
class NetworkExtendedLab(private val context: Context) {

    private val connectivityManager: ConnectivityManager?
        get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val wifiManager: WifiManager?
        get() = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var activeDiagnosticsCallback: ConnectivityDiagnosticsManager.ConnectivityDiagnosticsCallback? = null

    /**
     * Builds and inspects an [EthernetNetworkSpecifier] (API 33+) and attaches it to a
     * [NetworkRequest.Builder] for `TRANSPORT_ETHERNET`.
     *
     * @param interfaceName Ethernet interface name (e.g. `"eth0"`).
     */
    fun inspectEthernetNetworkSpecifier(interfaceName: String = "eth0"): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return "EthernetNetworkSpecifier requires API 33+"
        }
        return runCatching {
            val safeIface = interfaceName.ifBlank { "eth0" }
            val spec = EthernetNetworkSpecifier(safeIface)
            val other = EthernetNetworkSpecifier(safeIface)
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .setNetworkSpecifier(spec)
                .build()
            "EthernetNetworkSpecifier(iface=${spec.interfaceName}, matches=${spec.canBeSatisfiedBy(other)}, request=$req)"
        }.getOrElse { "EthernetNetworkSpecifier failed: ${it::class.simpleName}: ${it.message}" }
    }

    /**
     * Builds and inspects an [L2capNetworkSpecifier] (API 36 / [Build.VERSION_CODES.BAKLAVA]+)
     * and attaches it to a [NetworkRequest.Builder] for `TRANSPORT_BLUETOOTH`.
     *
     * @param psm Bluetooth L2CAP Protocol/Service Multiplexer (e.g. `0x1001`), or [L2capNetworkSpecifier.PSM_ANY].
     * @param remoteMac Remote Bluetooth MAC address string (e.g. `"02:00:00:00:01:02"`).
     * @param role L2CAP role ([L2capRoleOption]).
     * @param headerCompression Header compression mode ([L2capHeaderCompressionOption]).
     */
    fun inspectL2capNetworkSpecifier(
        psm: Int = 0x1001,
        remoteMac: String = "02:00:00:00:01:02",
        role: L2capRoleOption = L2capRoleOption.CLIENT,
        headerCompression: L2capHeaderCompressionOption = L2capHeaderCompressionOption.NONE
    ): L2capSpecifierSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return L2capSpecifierSnapshot(
                isSupportedApi = false,
                error = "L2capNetworkSpecifier requires Android 16 (API 36 / BAKLAVA)"
            )
        }
        return inspectL2capNetworkSpecifierApi36(psm, remoteMac, role, headerCompression)
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun inspectL2capNetworkSpecifierApi36(
        psm: Int,
        remoteMac: String,
        role: L2capRoleOption,
        headerCompression: L2capHeaderCompressionOption
    ): L2capSpecifierSnapshot {
        return runCatching {
            val sdkRole = when (role) {
                L2capRoleOption.ANY -> L2capNetworkSpecifier.ROLE_ANY
                L2capRoleOption.CLIENT -> L2capNetworkSpecifier.ROLE_CLIENT
                L2capRoleOption.SERVER -> L2capNetworkSpecifier.ROLE_SERVER
            }
            val sdkCompression = when (headerCompression) {
                L2capHeaderCompressionOption.ANY -> L2capNetworkSpecifier.HEADER_COMPRESSION_ANY
                L2capHeaderCompressionOption.NONE -> L2capNetworkSpecifier.HEADER_COMPRESSION_NONE
                L2capHeaderCompressionOption.SIXLOWPAN -> L2capNetworkSpecifier.HEADER_COMPRESSION_6LOWPAN
            }
            val mac = MacAddress.fromString(remoteMac.ifBlank { "02:00:00:00:01:02" })
            val spec = L2capNetworkSpecifier.Builder()
                .setRole(sdkRole)
                .setHeaderCompression(sdkCompression)
                .setPsm(psm)
                .setRemoteAddress(mac)
                .build()
            val other = L2capNetworkSpecifier.Builder()
                .setRole(sdkRole)
                .setHeaderCompression(sdkCompression)
                .setPsm(psm)
                .setRemoteAddress(mac)
                .build()
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_BLUETOOTH)
                .setNetworkSpecifier(spec)
                .build()

            L2capSpecifierSnapshot(
                isSupportedApi = true,
                roleLabel = "${role.label} (${spec.role})",
                psm = spec.psm,
                headerCompressionLabel = "${headerCompression.label} (${spec.headerCompression})",
                remoteAddress = spec.remoteAddress?.toString() ?: "None",
                canBeSatisfiedBySame = spec.canBeSatisfiedBy(other),
                redactedSummary = spec.redact().toString(),
                networkRequestSummary = req.toString()
            )
        }.getOrElse {
            L2capSpecifierSnapshot(
                isSupportedApi = true,
                error = "L2capNetworkSpecifier failed: ${it::class.simpleName}: ${it.message}"
            )
        }
    }

    /**
     * Reads extended [LinkProperties] getters (`domains`, `mtu`, `routes`, `isWakeOnLanSupported`,
     * derived stacked-route interfaces, IPv4/global-IPv6 address and default-route indicators) and
     * detailed [LinkAddress] metadata (`address`, `prefixLength`, `scope`, `flags`, `isGlobalPreferred`,
     * `isIpv4`, `isIpv6`) for the active network.
     *
     * Note: `LinkProperties.getStackedLinks()` / `hasGlobalIpv6Address()` / `hasIpv4Address()` /
     * `hasIpv4DefaultRoute()` / `hasIpv6DefaultRoute()` and `LinkAddress.isGlobalPreferred()` /
     * `isIpv4()` / `isIpv6()` are `@SystemApi` in the public SDK, so their boolean flags and
     * stacked interface list are derived from public [LinkAddress] and [RouteInfo] APIs.
     */
    fun getLinkPropertiesDetails(): LinkPropertiesDetailSnapshot {
        val cm = connectivityManager ?: return LinkPropertiesDetailSnapshot(
            error = "ConnectivityManager unavailable"
        )
        return try {
            val activeNetwork = cm.activeNetwork
                ?: return LinkPropertiesDetailSnapshot(error = "No active network")
            val linkProps: LinkProperties = cm.getLinkProperties(activeNetwork)
                ?: return LinkPropertiesDetailSnapshot(error = "LinkProperties unavailable")

            val addressDetails = linkProps.linkAddresses.map { summarizeLinkAddress(it) }
            val routeSummaries = linkProps.routes.map { summarizeRouteInfo(it) }
            val stackedIfaces = linkProps.routes
                .mapNotNull { it.`interface` }
                .filter { it.isNotBlank() && it != linkProps.interfaceName }
                .distinct()

            val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                linkProps.mtu
            } else {
                null
            }
            val wolSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                linkProps.isWakeOnLanSupported
            } else {
                null
            }

            LinkPropertiesDetailSnapshot(
                interfaceName = linkProps.interfaceName,
                domains = linkProps.domains,
                mtu = mtu,
                isWakeOnLanSupported = wolSupported,
                stackedLinksInterfaces = stackedIfaces,
                hasGlobalIpv6Address = addressDetails.any { it.isIpv6 && it.isGlobalPreferred },
                hasIpv4Address = addressDetails.any { it.isIpv4 },
                hasIpv4DefaultRoute = linkProps.routes.any {
                    it.isDefaultRoute && it.destination.address is Inet4Address
                },
                hasIpv6DefaultRoute = linkProps.routes.any {
                    it.isDefaultRoute && it.destination.address is Inet6Address
                },
                linkAddresses = addressDetails,
                routes = routeSummaries,
                dnsServers = linkProps.dnsServers.mapNotNull { it.hostAddress }
            )
        } catch (se: SecurityException) {
            LinkPropertiesDetailSnapshot(error = se.message ?: "Missing ACCESS_NETWORK_STATE")
        }
    }

    /**
     * Builds a custom [NetworkRequest] exercising [NetworkRequest.Builder.addCapability],
     * [NetworkRequest.Builder.removeCapability], [NetworkRequest.Builder.setNetworkSpecifier] (API 26+/33+),
     * and [NetworkRequest.Builder.setIncludeOtherUidNetworks] (API 31+), and reads the active network's
     * [NetworkCapabilities.getSignalStrength] (API 29+, since `NetworkRequest.Builder.setSignalStrength`
     * is `@SystemApi` in the public SDK).
     *
     * @param requireValidated Adds `NET_CAPABILITY_VALIDATED`.
     * @param requireNotMetered Adds `NET_CAPABILITY_NOT_METERED`.
     * @param removeNotRestricted Removes `NET_CAPABILITY_NOT_RESTRICTED` from the request.
     * @param includeOtherUidNetworks Enables `setIncludeOtherUidNetworks` on API 31+.
     * @param useEthernetSpecifier Attaches an [EthernetNetworkSpecifier] (API 33+) or string specifier.
     * @param ethernetInterface Interface name used when [useEthernetSpecifier] is `true`.
     */
    fun buildNetworkRequestPreview(
        requireValidated: Boolean = true,
        requireNotMetered: Boolean = false,
        removeNotRestricted: Boolean = false,
        includeOtherUidNetworks: Boolean = false,
        useEthernetSpecifier: Boolean = false,
        ethernetInterface: String = "eth0"
    ): NetworkRequestPreviewResult {
        return runCatching {
            val addedCaps = mutableListOf("INTERNET")
            val removedCaps = mutableListOf<String>()
            val builder = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

            if (requireValidated) {
                builder.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                addedCaps.add("VALIDATED")
            }
            if (requireNotMetered) {
                builder.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                addedCaps.add("NOT_METERED")
            }
            if (removeNotRestricted) {
                builder.removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
                removedCaps.add("NOT_RESTRICTED")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setIncludeOtherUidNetworks(includeOtherUidNetworks)
            }

            val specSummary = if (useEthernetSpecifier) {
                val safeIface = ethernetInterface.ifBlank { "eth0" }
                builder.addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val spec = EthernetNetworkSpecifier(safeIface)
                    builder.setNetworkSpecifier(spec)
                    "EthernetNetworkSpecifier($safeIface)"
                } else {
                    @Suppress("DEPRECATION")
                    builder.setNetworkSpecifier(safeIface)
                    "StringSpecifier($safeIface)"
                }
            } else {
                "None"
            }

            val request = builder.build()
            val signalStrength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                connectivityManager?.activeNetwork
                    ?.let { connectivityManager?.getNetworkCapabilities(it) }
                    ?.signalStrength
                    ?.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED }
            } else {
                null
            }

            NetworkRequestPreviewResult(
                summary = request.toString(),
                addedCapabilities = addedCaps,
                removedCapabilities = removedCaps,
                includeOtherUidNetworks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && includeOtherUidNetworks,
                specifierSummary = specSummary,
                activeSignalStrengthDbm = signalStrength
            )
        }.getOrElse {
            NetworkRequestPreviewResult(
                error = "NetworkRequest.Builder failed: ${it::class.simpleName}: ${it.message}"
            )
        }
    }

    private fun summarizeLinkAddress(linkAddr: LinkAddress): LinkAddressDetail {
        val inetAddr = linkAddr.address
        val scope = linkAddr.scope
        val flags = linkAddr.flags
        val isIpv4 = inetAddr is Inet4Address
        val isIpv6 = inetAddr is Inet6Address
        val isIpv6Ula = (inetAddr as? Inet6Address)?.let { addr ->
            val firstByte = addr.address.firstOrNull()?.toInt()?.and(0xFE) ?: 0
            firstByte == 0xFC
        } ?: false
        val notPreferredMask = OsConstants.IFA_F_DADFAILED or
            OsConstants.IFA_F_DEPRECATED or
            OsConstants.IFA_F_TENTATIVE
        val isGlobalPreferred = scope == OsConstants.RT_SCOPE_UNIVERSE &&
            !isIpv6Ula &&
            (flags and notPreferredMask) == 0

        return LinkAddressDetail(
            address = inetAddr?.hostAddress ?: "unknown",
            prefixLength = linkAddr.prefixLength,
            scope = scope,
            scopeLabel = decodeScope(scope),
            flags = flags,
            flagsLabels = decodeAddressFlags(flags),
            isGlobalPreferred = isGlobalPreferred,
            isIpv4 = isIpv4,
            isIpv6 = isIpv6
        )
    }

    private fun summarizeRouteInfo(route: RouteInfo): RouteSummary {
        val typeLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (route.type) {
                RouteInfo.RTN_UNICAST -> "UNICAST"
                RouteInfo.RTN_THROW -> "THROW"
                RouteInfo.RTN_UNREACHABLE -> "UNREACHABLE"
                else -> "TYPE(${route.type})"
            }
        } else {
            "UNICAST"
        }
        val hasGw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            route.hasGateway()
        } else {
            route.gateway != null
        }
        return RouteSummary(
            destination = route.destination.toString(),
            gateway = route.gateway?.hostAddress,
            interfaceName = route.`interface`,
            typeLabel = typeLabel,
            hasGateway = hasGw,
            isDefaultRoute = route.isDefaultRoute
        )
    }

    private fun decodeScope(scope: Int): String = when (scope) {
        OsConstants.RT_SCOPE_UNIVERSE -> "UNIVERSE (global)"
        OsConstants.RT_SCOPE_SITE -> "SITE"
        OsConstants.RT_SCOPE_LINK -> "LINK"
        OsConstants.RT_SCOPE_HOST -> "HOST"
        OsConstants.RT_SCOPE_NOWHERE -> "NOWHERE"
        else -> "SCOPE($scope)"
    }

    private fun decodeAddressFlags(flags: Int): List<String> {
        val result = mutableListOf<String>()
        if (flags and OsConstants.IFA_F_PERMANENT != 0) result.add("PERMANENT")
        if (flags and OsConstants.IFA_F_SECONDARY != 0) result.add("SECONDARY")
        if (flags and OsConstants.IFA_F_DEPRECATED != 0) result.add("DEPRECATED")
        if (flags and OsConstants.IFA_F_TENTATIVE != 0) result.add("TENTATIVE")
        if (flags and OsConstants.IFA_F_DADFAILED != 0) result.add("DADFAILED")
        if (flags and OsConstants.IFA_F_TEMPORARY != 0) result.add("TEMPORARY")
        if (flags and OsConstants.IFA_F_NODAD != 0) result.add("NODAD")
        if (flags and OsConstants.IFA_F_OPTIMISTIC != 0) result.add("OPTIMISTIC")
        if (flags and OsConstants.IFA_F_HOMEADDRESS != 0) result.add("HOMEADDRESS")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (flags and OsConstants.IFA_F_MANAGETEMPADDR != 0) result.add("MANAGETEMPADDR")
            if (flags and OsConstants.IFA_F_NOPREFIXROUTE != 0) result.add("NOPREFIXROUTE")
        }
        if (result.isEmpty()) result.add("NONE (0x${flags.toString(16)})")
        return result
    }

    /**
     * Captures process network binding, active network link properties, background data restriction
     * status, and multipath preference.
     */
    fun getConnectivityBindingSnapshot(): ConnectivityBindingSnapshot {
        val cm = connectivityManager ?: return ConnectivityBindingSnapshot(
            error = "ConnectivityManager unavailable"
        )
        return try {
            val activeNetwork = cm.activeNetwork
            val boundNetwork = cm.boundNetworkForProcess
            val linkProps = cm.getLinkProperties(activeNetwork)
            val caps = cm.getNetworkCapabilities(activeNetwork)
            val restrictStatus = cm.restrictBackgroundStatus
            val defaultActive = try {
                cm.isDefaultNetworkActive
            } catch (_: SecurityException) {
                false
            }

            val multipathPref = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activeNetwork != null) {
                try {
                    cm.getMultipathPreference(activeNetwork)
                } catch (_: SecurityException) {
                    null
                }
            } else {
                null
            }

            @Suppress("DEPRECATION")
            val bgData = cm.backgroundDataSetting
            @Suppress("DEPRECATION")
            val netPref = cm.networkPreference
            val ownerUidProbe = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val local = InetSocketAddress(InetAddress.getLoopbackAddress(), 12345)
                    val remote = InetSocketAddress(InetAddress.getLoopbackAddress(), 443)
                    "uid=${cm.getConnectionOwnerUid(OsConstants.IPPROTO_TCP, local, remote)}"
                }.getOrElse { it.javaClass.simpleName }
            } else {
                "API 29+ required"
            }

            ConnectivityBindingSnapshot(
                activeNetworkSummary = activeNetwork?.toString() ?: "None",
                boundNetworkSummary = boundNetwork?.toString() ?: "Unbound (System Default)",
                isBoundToProcess = boundNetwork != null,
                isDefaultNetworkActive = defaultActive,
                restrictBackgroundStatus = restrictStatus,
                restrictBackgroundLabel = formatRestrictBackgroundStatus(restrictStatus),
                multipathPreference = multipathPref,
                multipathLabels = decodeMultipathPreference(multipathPref),
                interfaceName = linkProps?.interfaceName,
                dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList(),
                linkDownstreamKbps = caps?.linkDownstreamBandwidthKbps,
                linkUpstreamKbps = caps?.linkUpstreamBandwidthKbps,
                backgroundDataSetting = bgData,
                networkPreference = netPref,
                connectionOwnerUidProbe = ownerUidProbe
            )
        } catch (se: SecurityException) {
            ConnectivityBindingSnapshot(error = se.message ?: "Missing ACCESS_NETWORK_STATE")
        }
    }

    /**
     * Attempts to create a [SocketKeepalive] on the active network (API 29+) using
     * [ConnectivityManager.createSocketKeepalive] with an [IpSecManager.UdpEncapsulationSocket].
     */
    fun tryCreateSocketKeepaliveProbe(executor: Executor): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "createSocketKeepalive requires API 29+"
        }
        val cm = connectivityManager ?: return "ConnectivityManager unavailable"
        val activeNetwork = cm.activeNetwork ?: return "No active network"
        val ipSec = context.getSystemService(Context.IPSEC_SERVICE) as? IpSecManager
            ?: return "IpSecManager unavailable"
        return runCatching {
            ipSec.openUdpEncapsulationSocket().use { encapSocket ->
                val src = InetAddress.getLoopbackAddress()
                val dst = InetAddress.getLoopbackAddress()
                val callback = object : SocketKeepalive.Callback() {}
                val keepalive = cm.createSocketKeepalive(activeNetwork, encapSocket, src, dst, executor, callback)
                keepalive.close()
                "createSocketKeepalive: created & closed"
            }
        }.getOrElse { "createSocketKeepalive: ${it.javaClass.simpleName} (${it.message})" }
    }

    private var activeKeepalive: SocketKeepalive? = null
    private var activeKeepaliveEncapSocket: IpSecManager.UdpEncapsulationSocket? = null
    private var activeBestMatchingCallback: ConnectivityManager.NetworkCallback? = null

    /**
     * Creates and starts a [SocketKeepalive] session (API 29+) via [SocketKeepalive.start].
     *
     * @param intervalSeconds Keepalive interval in seconds (clamped to `10..3600`).
     * @param executor Executor for [SocketKeepalive.Callback] events.
     * @param onEvent Callback receiving keepalive lifecycle events.
     */
    fun startSocketKeepalive(
        intervalSeconds: Int = 20,
        executor: Executor,
        onEvent: (String) -> Unit
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "SocketKeepalive requires API 29+"
        }
        stopSocketKeepalive()
        val cm = connectivityManager ?: return "ConnectivityManager unavailable"
        val activeNetwork = cm.activeNetwork ?: return "No active network"
        val ipSec = context.getSystemService(Context.IPSEC_SERVICE) as? IpSecManager
            ?: return "IpSecManager unavailable"

        return runCatching {
            val encap = ipSec.openUdpEncapsulationSocket()
            activeKeepaliveEncapSocket = encap
            val callback = object : SocketKeepalive.Callback() {
                override fun onStarted() = onEvent("SocketKeepalive started (${intervalSeconds}s)")
                override fun onStopped() = onEvent("SocketKeepalive stopped")
                override fun onError(error: Int) = onEvent("SocketKeepalive error=$error")
                override fun onDataReceived() = onEvent("SocketKeepalive data received")
            }
            val keepalive = cm.createSocketKeepalive(
                activeNetwork,
                encap,
                InetAddress.getLoopbackAddress(),
                InetAddress.getLoopbackAddress(),
                executor,
                callback
            )
            activeKeepalive = keepalive
            keepalive.start(intervalSeconds.coerceIn(10, 3600))
            "SocketKeepalive.start(${intervalSeconds.coerceIn(10, 3600)}) invoked"
        }.getOrElse {
            stopSocketKeepalive()
            "startSocketKeepalive: ${it.javaClass.simpleName} (${it.message})"
        }
    }

    /**
     * Stops and closes any active [SocketKeepalive] session via [SocketKeepalive.stop] (API 29+).
     */
    fun stopSocketKeepalive(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "SocketKeepalive requires API 29+"
        }
        val ka = activeKeepalive
        val encap = activeKeepaliveEncapSocket
        activeKeepalive = null
        activeKeepaliveEncapSocket = null
        if (ka == null && encap == null) {
            return "No active SocketKeepalive"
        }
        return runCatching {
            ka?.stop()
            ka?.close()
            encap?.close()
            "SocketKeepalive.stop() & close() completed"
        }.getOrElse {
            runCatching { ka?.close() }
            runCatching { encap?.close() }
            "stopSocketKeepalive: ${it.javaClass.simpleName} (${it.message})"
        }
    }

    /**
     * Invokes [CaptivePortal.reportCaptivePortalDismissed] or [CaptivePortal.ignoreNetwork]
     * on a system-delivered [CaptivePortal] instance.
     *
     * @param captivePortal System-delivered [CaptivePortal] parcelable from `EXTRA_CAPTIVE_PORTAL`, or `null`.
     * @param dismiss If `true`, calls `reportCaptivePortalDismissed()`; if `false`, calls `ignoreNetwork()`.
     */
    fun handleCaptivePortalAction(
        captivePortal: CaptivePortal? = null,
        dismiss: Boolean = true
    ): String {
        if (captivePortal == null) {
            return "No system CaptivePortal instance attached (EXTRA_CAPTIVE_PORTAL); " +
                if (dismiss) "would call reportCaptivePortalDismissed()" else "would call ignoreNetwork()"
        }
        return runCatching {
            if (dismiss) {
                captivePortal.reportCaptivePortalDismissed()
                "CaptivePortal.reportCaptivePortalDismissed() invoked"
            } else {
                captivePortal.ignoreNetwork()
                "CaptivePortal.ignoreNetwork() invoked"
            }
        }.getOrElse { "CaptivePortal action failed: ${it.javaClass.simpleName} (${it.message})" }
    }

    /**
     * Exercises [ConnectivityManager.requestNetwork] and [ConnectivityManager.releaseNetworkRequest]
     * (either via a [PendingIntent] or a transient [ConnectivityManager.NetworkCallback]).
     *
     * @param usePendingIntent When `true`, requests via [PendingIntent] and immediately releases via `releaseNetworkRequest`.
     * @param onEvent Callback receiving network request events when using callback mode.
     */
    fun requestAndReleaseNetworkSample(
        usePendingIntent: Boolean = false,
        onEvent: (String) -> Unit = {}
    ): String {
        val cm = connectivityManager ?: return "ConnectivityManager unavailable"
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        return runCatching {
            if (usePendingIntent) {
                val intent = Intent(ConnectivityManager.ACTION_CAPTIVE_PORTAL_SIGN_IN)
                val pi = PendingIntent.getActivity(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                cm.requestNetwork(request, pi)
                cm.releaseNetworkRequest(pi)
                "requestNetwork(PendingIntent) + releaseNetworkRequest() completed"
            } else {
                val cb = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        onEvent("requestNetwork onAvailable: $network")
                        runCatching { cm.unregisterNetworkCallback(this) }
                    }

                    override fun onUnavailable() {
                        onEvent("requestNetwork onUnavailable")
                        runCatching { cm.unregisterNetworkCallback(this) }
                    }
                }
                cm.requestNetwork(request, cb, 3000)
                "requestNetwork(NetworkCallback, 3000ms) dispatched"
            }
        }.getOrElse { "requestNetwork failed: ${it.javaClass.simpleName} (${it.message})" }
    }

    /**
     * Registers (or unregisters) a [ConnectivityManager.registerBestMatchingNetworkCallback] (API 31+)
     * for an internet-capable [NetworkRequest].
     *
     * @param register When `true`, registers the callback; when `false`, unregisters any active callback.
     * @param onEvent Callback receiving best-matching network updates.
     */
    fun toggleBestMatchingNetworkCallback(
        register: Boolean = true,
        onEvent: (String) -> Unit = {}
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "registerBestMatchingNetworkCallback requires API 31+"
        }
        val cm = connectivityManager ?: return "ConnectivityManager unavailable"
        activeBestMatchingCallback?.let { prev ->
            runCatching { cm.unregisterNetworkCallback(prev) }
            activeBestMatchingCallback = null
        }
        if (!register) {
            return "Unregistered best-matching network callback"
        }
        return runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = onEvent("BestMatching onAvailable: $network")
                override fun onLost(network: Network) = onEvent("BestMatching onLost: $network")
            }
            cm.registerBestMatchingNetworkCallback(request, cb, Handler(Looper.getMainLooper()))
            activeBestMatchingCallback = cb
            "registerBestMatchingNetworkCallback registered"
        }.getOrElse { "registerBestMatchingNetworkCallback: ${it.javaClass.simpleName} (${it.message})" }
    }

    /**
     * Reports network connectivity feedback and requests a bandwidth update on the active [Network]
     * using [ConnectivityManager.reportBadNetwork], [ConnectivityManager.reportNetworkConnectivity],
     * and [ConnectivityManager.requestBandwidthUpdate].
     *
     * @param reportBad If `true`, calls `reportBadNetwork(activeNetwork)`; otherwise calls `reportNetworkConnectivity`.
     * @param hasConnectivity Connectivity flag passed to `reportNetworkConnectivity`.
     */
    fun reportNetworkFeedback(
        reportBad: Boolean = false,
        hasConnectivity: Boolean = true
    ): String {
        val cm = connectivityManager ?: return "ConnectivityManager unavailable"
        val activeNetwork = cm.activeNetwork ?: return "No active network"
        return runCatching {
            val bwRequested = cm.requestBandwidthUpdate(activeNetwork)
            if (reportBad) {
                @Suppress("DEPRECATION")
                cm.reportBadNetwork(activeNetwork)
                "reportBadNetwork($activeNetwork) + requestBandwidthUpdate=$bwRequested"
            } else {
                cm.reportNetworkConnectivity(activeNetwork, hasConnectivity)
                "reportNetworkConnectivity($activeNetwork, $hasConnectivity) + requestBandwidthUpdate=$bwRequested"
            }
        }.getOrElse { "reportNetworkFeedback: ${it.javaClass.simpleName} (${it.message})" }
    }

    /**
     * Binds or unbinds the process default network using the legacy [ConnectivityManager.setProcessDefaultNetwork]
     * and reads [ConnectivityManager.getProcessDefaultNetwork] for comparison with `bindProcessToNetwork`.
     *
     * @param bindToActive When `true`, binds to `activeNetwork`; when `false`, clears the default network.
     */
    @Suppress("DEPRECATION")
    fun setProcessDefaultNetworkLegacy(bindToActive: Boolean): String {
        val cm = connectivityManager ?: return "ConnectivityManager unavailable"
        return runCatching {
            val target = if (bindToActive) cm.activeNetwork else null
            if (bindToActive && target == null) {
                return "No active network available"
            }
            val ok = ConnectivityManager.setProcessDefaultNetwork(target)
            val current = ConnectivityManager.getProcessDefaultNetwork()
            "setProcessDefaultNetwork($target)=$ok, current=$current"
        }.getOrElse { "setProcessDefaultNetwork: ${it.javaClass.simpleName} (${it.message})" }
    }

    /**
     * Returns a reference catalog of [ConnectivityManager] `ACTION_*` and `EXTRA_*` constants.
     */
    @Suppress("DEPRECATION")
    fun getConnectivityActionCatalog(): List<Pair<String, String>> = listOf(
        "ACTION_RESTRICT_BACKGROUND_CHANGED" to ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED,
        "ACTION_CAPTIVE_PORTAL_SIGN_IN" to ConnectivityManager.ACTION_CAPTIVE_PORTAL_SIGN_IN,
        "ACTION_BACKGROUND_DATA_SETTING_CHANGED" to ConnectivityManager.ACTION_BACKGROUND_DATA_SETTING_CHANGED,
        "CONNECTIVITY_ACTION" to ConnectivityManager.CONNECTIVITY_ACTION
    )

    /**
     * Builds and copies a synthetic [WifiInfo] via [WifiInfo.Builder] and [WifiInfo.makeCopy] (API 31+).
     */
    fun buildSampleWifiInfo(
        ssid: String = "DroidSample-WiFi7",
        bssid: String = "02:00:00:00:01:02"
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "WifiInfo.Builder requires API 31+"
        }
        return runCatching {
            val info = WifiInfo.Builder()
                .setSsid(ssid.toByteArray())
                .setBssid(bssid)
                .setRssi(-52)
                .setNetworkId(1)
                .setSubscriptionId(1)
                .setCurrentSecurityType(WifiInfo.SECURITY_TYPE_SAE)
                .build()
            val copy = info.makeCopy(0L)
            "Built WifiInfo: ssid=${copy.ssid}, bssid=${copy.bssid}, subId=${copy.subscriptionId}"
        }.getOrElse { "WifiInfo.Builder failed: ${it.message}" }
    }

    /**
     * Binds the current process to the active [Network], or clears the binding when [bindToActive] is false.
     */
    fun setProcessNetworkBinding(bindToActive: Boolean): Result<Boolean> {
        val cm = connectivityManager ?: return Result.failure(IllegalStateException("ConnectivityManager unavailable"))
        return try {
            val target: Network? = if (bindToActive) cm.activeNetwork else null
            if (bindToActive && target == null) {
                return Result.failure(IllegalStateException("No active network available to bind"))
            }
            val success = cm.bindProcessToNetwork(target)
            Result.success(success)
        } catch (se: SecurityException) {
            Result.failure(se)
        }
    }

    /**
     * Captures [TrafficStats] counters for total, mobile, current app UID (including TCP/UDP),
     * active interface (API 31+), and current thread tag/UID.
     */
    @Suppress("DEPRECATION")
    fun getTrafficStatsSnapshot(): ExtendedTrafficSnapshot {
        val uid = Process.myUid()
        val cm = connectivityManager
        val activeIface = try {
            cm?.getLinkProperties(cm.activeNetwork)?.interfaceName
        } catch (_: SecurityException) {
            null
        } ?: "wlan0"

        val (ifaceRxB, ifaceTxB, ifaceRxP, ifaceTxP) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                TrafficStats.getRxBytes(activeIface),
                TrafficStats.getTxBytes(activeIface),
                TrafficStats.getRxPackets(activeIface),
                TrafficStats.getTxPackets(activeIface)
            )
        } else {
            listOf(
                TrafficStats.UNSUPPORTED.toLong(),
                TrafficStats.UNSUPPORTED.toLong(),
                TrafficStats.UNSUPPORTED.toLong(),
                TrafficStats.UNSUPPORTED.toLong()
            )
        }

        val threadUid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            TrafficStats.getThreadStatsUid()
        } else {
            -1
        }

        return ExtendedTrafficSnapshot(
            uid = uid,
            totalRxBytes = TrafficStats.getTotalRxBytes(),
            totalTxBytes = TrafficStats.getTotalTxBytes(),
            mobileRxBytes = TrafficStats.getMobileRxBytes(),
            mobileTxBytes = TrafficStats.getMobileTxBytes(),
            uidRxBytes = TrafficStats.getUidRxBytes(uid),
            uidTxBytes = TrafficStats.getUidTxBytes(uid),
            uidRxPackets = TrafficStats.getUidRxPackets(uid),
            uidTxPackets = TrafficStats.getUidTxPackets(uid),
            uidTcpRxBytes = TrafficStats.getUidTcpRxBytes(uid),
            uidTcpTxBytes = TrafficStats.getUidTcpTxBytes(uid),
            uidTcpRxSegments = TrafficStats.getUidTcpRxSegments(uid),
            uidTcpTxSegments = TrafficStats.getUidTcpTxSegments(uid),
            uidUdpRxBytes = TrafficStats.getUidUdpRxBytes(uid),
            uidUdpTxBytes = TrafficStats.getUidUdpTxBytes(uid),
            uidUdpRxPackets = TrafficStats.getUidUdpRxPackets(uid),
            uidUdpTxPackets = TrafficStats.getUidUdpTxPackets(uid),
            ifaceName = activeIface,
            ifaceRxBytes = ifaceRxB,
            ifaceTxBytes = ifaceTxB,
            ifaceRxPackets = ifaceRxP,
            ifaceTxPackets = ifaceTxP,
            threadStatsTag = TrafficStats.getThreadStatsTag(),
            threadStatsUid = threadUid
        )
    }

    /**
     * Sets the [TrafficStats] tag for the current thread.
     */
    fun setThreadStatsTag(tag: Int): Int {
        TrafficStats.setThreadStatsTag(tag)
        return TrafficStats.getThreadStatsTag()
    }

    /**
     * Atomically sets [TrafficStats] tag via [TrafficStats.getAndSetThreadStatsTag] (API 28+)
     * and returns the previous tag.
     */
    fun getAndSetThreadStatsTag(newTag: Int): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            TrafficStats.getAndSetThreadStatsTag(newTag)
        } else {
            val prev = TrafficStats.getThreadStatsTag()
            TrafficStats.setThreadStatsTag(newTag)
            prev
        }
    }

    /**
     * Clears the [TrafficStats] tag for the current thread.
     */
    fun clearThreadStatsTag(): Int {
        TrafficStats.clearThreadStatsTag()
        return TrafficStats.getThreadStatsTag()
    }

    /**
     * Sets the [TrafficStats] UID for the current thread (API 28+).
     */
    fun setThreadStatsUid(uid: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            TrafficStats.setThreadStatsUid(uid)
            return TrafficStats.getThreadStatsUid()
        }
        return -1
    }

    /**
     * Clears the [TrafficStats] UID for the current thread (API 28+).
     */
    fun clearThreadStatsUid(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            TrafficStats.clearThreadStatsUid()
            return TrafficStats.getThreadStatsUid()
        }
        return -1
    }

    /**
     * Increments [TrafficStats] operation count for the current thread tag or an explicit [tag].
     */
    fun incrementOperationCount(operationCount: Int, tag: Int? = null) {
        if (tag != null) {
            TrafficStats.incrementOperationCount(tag, operationCount)
        } else {
            TrafficStats.incrementOperationCount(operationCount)
        }
    }

    /**
     * Runs diagnostics for [TrafficStats.tagSocket], [TrafficStats.untagSocket],
     * [TrafficStats.tagDatagramSocket], [TrafficStats.untagDatagramSocket], and
     * [TrafficStats.tagFileDescriptor] / [TrafficStats.untagFileDescriptor] (API 26+).
     */
    fun runSocketTaggingDiagnostics(): String {
        val results = mutableListOf<String>()
        val prevTag = TrafficStats.getThreadStatsTag()
        TrafficStats.setThreadStatsTag(0x5441)
        try {
            val socketResult = runCatching {
                Socket().use { sock ->
                    TrafficStats.tagSocket(sock)
                    TrafficStats.untagSocket(sock)
                }
                "Socket tag/untag: OK"
            }.getOrElse { "Socket tag/untag: ${it.javaClass.simpleName} (${it.message})" }
            results.add(socketResult)

            val dgramResult = runCatching {
                DatagramSocket().use { dgram ->
                    TrafficStats.tagDatagramSocket(dgram)
                    TrafficStats.untagDatagramSocket(dgram)
                }
                "DatagramSocket tag/untag: OK"
            }.getOrElse { "DatagramSocket tag/untag: ${it.javaClass.simpleName} (${it.message})" }
            results.add(dgramResult)

            val fdResult = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val pipe = ParcelFileDescriptor.createPipe()
                    try {
                        TrafficStats.tagFileDescriptor(pipe[0].fileDescriptor)
                        TrafficStats.untagFileDescriptor(pipe[0].fileDescriptor)
                        "FileDescriptor tag/untag: OK"
                    } finally {
                        pipe[0].close()
                        pipe[1].close()
                    }
                }.getOrElse { "FileDescriptor tag/untag: ${it.javaClass.simpleName} (${it.message})" }
            } else {
                "FileDescriptor tag/untag: API 26+ required"
            }
            results.add(fdResult)
        } finally {
            TrafficStats.setThreadStatsTag(prevTag)
        }
        return results.joinToString("\n")
    }

    /**
     * Reads [WifiInfo] extended metrics including Wi-Fi standard, security type, max supported
     * TX/RX link speeds, and Wi-Fi 7 MLO links / AP MLD MAC address.
     */
    fun getWifiMloSnapshot(): WifiMloSnapshot {
        val wifiInfo = resolveCurrentWifiInfo()
            ?: return WifiMloSnapshot(
                isAvailable = false,
                note = "No active Wi-Fi connection info available."
            )

        val standardLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            decodeWifiStandard(wifiInfo.wifiStandard)
        } else {
            "API 30+ required"
        }

        val securityLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            decodeSecurityType(wifiInfo.currentSecurityType)
        } else {
            "API 31+ required"
        }

        val maxTx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wifiInfo.maxSupportedTxLinkSpeedMbps.takeIf { it != WifiInfo.LINK_SPEED_UNKNOWN }
        } else {
            null
        }

        val maxRx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wifiInfo.maxSupportedRxLinkSpeedMbps.takeIf { it != WifiInfo.LINK_SPEED_UNKNOWN }
        } else {
            null
        }

        var apMldMac: String? = null
        var apMloLinkId: Int? = null
        var mloLinks: List<MloLinkSummary> = emptyList()
        var associatedMloCount = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            apMldMac = wifiInfo.apMldMacAddress?.toString()
            apMloLinkId = wifiInfo.apMloLinkId
            mloLinks = wifiInfo.affiliatedMloLinks.map { link -> summarizeMloLink(link) }
            associatedMloCount = wifiInfo.associatedMloLinks.size
        }

        val applicableRedactions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiInfo.applicableRedactions
        } else {
            null
        }
        val infoElementsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wifiInfo.informationElements?.size ?: 0 }.getOrDefault(0)
        } else {
            0
        }
        val passpointFqdn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wifiInfo.passpointFqdn
        } else {
            null
        }
        val passpointFriendly = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wifiInfo.passpointProviderFriendlyName
        } else {
            null
        }
        val passpointUniqueId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wifiInfo.passpointUniqueId
        } else {
            null
        }
        val subscriptionId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiInfo.subscriptionId
        } else {
            null
        }
        val isRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiInfo.isRestricted
        } else {
            null
        }
        val supplicant = wifiInfo.supplicantState
        val detailed = supplicant?.let { WifiInfo.getDetailedStateOf(it) }
        val supplicantLabel = if (supplicant != null) "${supplicant.name} / ${detailed?.name}" else null

        return WifiMloSnapshot(
            wifiStandardLabel = standardLabel,
            currentSecurityTypeLabel = securityLabel,
            maxSupportedTxMbps = maxTx,
            maxSupportedRxMbps = maxRx,
            apMldMacAddress = apMldMac,
            apMloLinkId = apMloLinkId,
            applicableRedactions = applicableRedactions,
            associatedMloLinksCount = associatedMloCount,
            informationElementsCount = infoElementsCount,
            passpointFqdn = passpointFqdn,
            passpointProviderFriendlyName = passpointFriendly,
            passpointUniqueId = passpointUniqueId,
            subscriptionId = subscriptionId,
            supplicantStateLabel = supplicantLabel,
            isRestricted = isRestricted,
            frequencyUnits = WifiInfo.FREQUENCY_UNITS,
            linkSpeedUnits = WifiInfo.LINK_SPEED_UNITS,
            affiliatedMloLinks = mloLinks,
            isAvailable = true,
            note = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                "MLO links & AP MLD MAC require Android 14 (API 34+)."
            } else {
                null
            }
        )
    }

    /**
     * Reads [VpnManager] provisioned profile state and [ConnectivityDiagnosticsManager] availability.
     */
    fun getVpnAndDiagnosticsSnapshot(
        recentEvents: List<String> = emptyList()
    ): VpnAndDiagnosticsSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return VpnAndDiagnosticsSnapshot(
                vpnManagerSupported = false,
                diagnosticsSupported = false,
                diagnosticsEvents = recentEvents,
                error = "VpnManager & ConnectivityDiagnosticsManager require Android 11 (API 30+)."
            )
        }
        return readVpnAndDiagnosticsApi30(recentEvents)
    }

    /**
     * Registers a [ConnectivityDiagnosticsManager.ConnectivityDiagnosticsCallback] on API 30+.
     */
    fun registerDiagnosticsCallback(
        executor: Executor,
        onEvent: (String) -> Unit
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("ConnectivityDiagnosticsManager requires API 30+"))
        }
        return registerDiagnosticsApi30(executor, onEvent)
    }

    /**
     * Unregisters the active [ConnectivityDiagnosticsManager.ConnectivityDiagnosticsCallback], if any.
     */
    fun unregisterDiagnosticsCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            unregisterDiagnosticsApi30()
        }
    }

    /**
     * Formats [ConnectivityManager] background restriction status constants.
     */
    fun formatRestrictBackgroundStatus(status: Int): String = when (status) {
        ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED -> "DISABLED (1) - Data Saver off"
        ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "WHITELISTED (2) - App exempted"
        ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "ENABLED (3) - Background data restricted"
        else -> "UNKNOWN ($status)"
    }

    /**
     * Decodes [ConnectivityManager] multipath preference bitmask constants.
     */
    fun decodeMultipathPreference(pref: Int?): List<String> {
        if (pref == null) return listOf("Unavailable")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return listOf("API 26+ required")
        val flags = mutableListOf<String>()
        if (pref and ConnectivityManager.MULTIPATH_PREFERENCE_HANDOVER != 0) {
            flags.add("HANDOVER")
        }
        if (pref and ConnectivityManager.MULTIPATH_PREFERENCE_RELIABILITY != 0) {
            flags.add("RELIABILITY")
        }
        if (pref and ConnectivityManager.MULTIPATH_PREFERENCE_PERFORMANCE != 0) {
            flags.add("PERFORMANCE")
        }
        if (flags.isEmpty()) {
            flags.add("NONE ($pref)")
        }
        return flags
    }

    private fun resolveCurrentWifiInfo(): WifiInfo? {
        val cm = connectivityManager
        if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val active = cm.activeNetwork
                val caps = cm.getNetworkCapabilities(active)
                val transportInfo = caps?.transportInfo
                if (transportInfo is WifiInfo) {
                    return transportInfo
                }
            } catch (_: SecurityException) {
                // Fall back to WifiManager below
            }
        }
        return try {
            @Suppress("DEPRECATION")
            wifiManager?.connectionInfo
        } catch (_: SecurityException) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun decodeWifiStandard(standard: Int): String = when (standard) {
        ScanResult.WIFI_STANDARD_LEGACY -> "Legacy (802.11a/b/g)"
        ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
        ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
        ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 / 6E (802.11ax)"
        ScanResult.WIFI_STANDARD_11AD -> "WiGig (802.11ad)"
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                standard == ScanResult.WIFI_STANDARD_11BE
            ) {
                "Wi-Fi 7 (802.11be)"
            } else {
                "Unknown ($standard)"
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun decodeSecurityType(type: Int): String = when (type) {
        WifiInfo.SECURITY_TYPE_OPEN -> "Open"
        WifiInfo.SECURITY_TYPE_WEP -> "WEP"
        WifiInfo.SECURITY_TYPE_PSK -> "WPA2-PSK"
        WifiInfo.SECURITY_TYPE_EAP -> "WPA2-EAP"
        WifiInfo.SECURITY_TYPE_SAE -> "WPA3-SAE"
        WifiInfo.SECURITY_TYPE_OWE -> "OWE (Enhanced Open)"
        WifiInfo.SECURITY_TYPE_WAPI_PSK -> "WAPI-PSK"
        WifiInfo.SECURITY_TYPE_WAPI_CERT -> "WAPI-CERT"
        WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE -> "WPA3-Enterprise"
        WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> "WPA3-Enterprise 192-bit"
        WifiInfo.SECURITY_TYPE_PASSPOINT_R1_R2 -> "Passpoint R1/R2"
        WifiInfo.SECURITY_TYPE_PASSPOINT_R3 -> "Passpoint R3"
        WifiInfo.SECURITY_TYPE_OSEN -> "OSEN"
        WifiInfo.SECURITY_TYPE_UNKNOWN -> "Unknown"
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                type == WifiInfo.SECURITY_TYPE_DPP
            ) {
                "DPP (Wi-Fi Easy Connect)"
            } else {
                "Unknown ($type)"
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun summarizeMloLink(link: MloLink): MloLinkSummary {
        val stateStr = when (link.state) {
            MloLink.MLO_LINK_STATE_INVALID -> "INVALID"
            MloLink.MLO_LINK_STATE_UNASSOCIATED -> "UNASSOCIATED"
            MloLink.MLO_LINK_STATE_IDLE -> "IDLE"
            MloLink.MLO_LINK_STATE_ACTIVE -> "ACTIVE"
            else -> "STATE_${link.state}"
        }
        return MloLinkSummary(
            linkId = link.linkId,
            band = "${link.band}",
            channel = link.channel,
            state = stateStr,
            apMacAddress = link.apMacAddress?.toString(),
            staMacAddress = link.staMacAddress?.toString()
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readVpnAndDiagnosticsApi30(recentEvents: List<String>): VpnAndDiagnosticsSnapshot {
        val vpnManager = context.getSystemService(VpnManager::class.java)
        val diagManager = context.getSystemService(ConnectivityDiagnosticsManager::class.java)
        var errorMsg: String? = null

        val profileState = if (vpnManager != null) {
            try {
                vpnManager.provisionedVpnProfileState
            } catch (se: SecurityException) {
                errorMsg = se.message
                null
            }
        } else {
            null
        }

        return VpnAndDiagnosticsSnapshot(
            vpnManagerSupported = vpnManager != null,
            vpnActionEventConstant = VpnManager.ACTION_VPN_MANAGER_EVENT,
            hasProvisionedVpnProfile = profileState != null,
            vpnProfileType = profileState?.state,
            vpnSessionId = profileState?.sessionId,
            isAlwaysOn = profileState?.isAlwaysOn ?: false,
            isLockdownEnabled = profileState?.isLockdownEnabled ?: false,
            diagnosticsSupported = diagManager != null,
            diagnosticsEvents = recentEvents,
            error = errorMsg
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun registerDiagnosticsApi30(
        executor: Executor,
        onEvent: (String) -> Unit
    ): Result<Unit> {
        val diagManager = context.getSystemService(ConnectivityDiagnosticsManager::class.java)
            ?: return Result.failure(IllegalStateException("ConnectivityDiagnosticsManager unavailable"))

        unregisterDiagnosticsApi30()

        val callback = object : ConnectivityDiagnosticsManager.ConnectivityDiagnosticsCallback() {
            override fun onConnectivityReportAvailable(
                report: ConnectivityDiagnosticsManager.ConnectivityReport
            ) {
                onEvent("ConnectivityReport: network=${report.network}, ts=${report.reportTimestamp}")
            }

            override fun onDataStallSuspected(
                report: ConnectivityDiagnosticsManager.DataStallReport
            ) {
                onEvent("DataStallSuspected: network=${report.network}, method=${report.detectionMethod}")
            }

            override fun onNetworkConnectivityReported(network: Network, hasConnectivity: Boolean) {
                onEvent("NetworkConnectivityReported: network=$network, hasConnectivity=$hasConnectivity")
            }
        }

        return try {
            val request = NetworkRequest.Builder().build()
            diagManager.registerConnectivityDiagnosticsCallback(request, executor, callback)
            activeDiagnosticsCallback = callback
            Result.success(Unit)
        } catch (se: SecurityException) {
            Result.failure(se)
        } catch (iae: IllegalArgumentException) {
            Result.failure(iae)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun unregisterDiagnosticsApi30() {
        val diagManager = context.getSystemService(ConnectivityDiagnosticsManager::class.java)
        val callback = activeDiagnosticsCallback ?: return
        try {
            diagManager?.unregisterConnectivityDiagnosticsCallback(callback)
        } catch (_: Exception) {
            // Ignore if already unregistered
        } finally {
            activeDiagnosticsCallback = null
        }
    }
}
