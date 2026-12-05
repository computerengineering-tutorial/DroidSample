package com.example.droidsample.network

import android.content.Context
import android.net.ConnectivityDiagnosticsManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.net.VpnManager
import android.net.wifi.MloLink
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Process
import androidx.annotation.RequiresApi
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
    val error: String? = null
)

/**
 * Snapshot of [TrafficStats] totals, mobile counters, current app UID stats, and thread tag.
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
    val threadStatsTag: Int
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
    val affiliatedMloLinks: List<MloLinkSummary> = emptyList(),
    val isAvailable: Boolean = false,
    val note: String? = null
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
                linkUpstreamKbps = caps?.linkUpstreamBandwidthKbps
            )
        } catch (se: SecurityException) {
            ConnectivityBindingSnapshot(error = se.message ?: "Missing ACCESS_NETWORK_STATE")
        }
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
     * Captures [TrafficStats] counters for total, mobile, current app UID, and current thread tag.
     */
    fun getTrafficStatsSnapshot(): ExtendedTrafficSnapshot {
        val uid = Process.myUid()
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
            threadStatsTag = TrafficStats.getThreadStatsTag()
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
     * Clears the [TrafficStats] tag for the current thread.
     */
    fun clearThreadStatsTag(): Int {
        TrafficStats.clearThreadStatsTag()
        return TrafficStats.getThreadStatsTag()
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
        var mloLinks: List<MloLinkSummary> = emptyList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            apMldMac = wifiInfo.apMldMacAddress?.toString()
            mloLinks = wifiInfo.affiliatedMloLinks.map { link -> summarizeMloLink(link) }
        }

        return WifiMloSnapshot(
            wifiStandardLabel = standardLabel,
            currentSecurityTypeLabel = securityLabel,
            maxSupportedTxMbps = maxTx,
            maxSupportedRxMbps = maxRx,
            apMldMacAddress = apMldMac,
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
