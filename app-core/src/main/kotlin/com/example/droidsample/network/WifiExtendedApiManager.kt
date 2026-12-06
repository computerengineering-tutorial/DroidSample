package com.example.droidsample.network

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.BlockingOption
import android.net.wifi.ScanResult
import android.net.wifi.SoftApConfiguration
import android.net.wifi.WifiAvailableChannel
import android.net.wifi.WifiEnterpriseConfig
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.net.wifi.WifiSsid
import android.net.wifi.WpsInfo
import android.net.wifi.hotspot2.PasspointConfiguration
import android.net.wifi.hotspot2.pps.Credential
import android.net.wifi.hotspot2.pps.HomeSp
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.SparseIntArray
import java.net.InetAddress
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.Executor
import java.util.function.BiConsumer
import java.util.function.Consumer
import java.util.function.IntConsumer

/**
 * Extended Wi-Fi hardware, security, concurrency, and policy capabilities queried from [WifiManager].
 */
data class WifiExtendedCapabilities(
    val isAggressiveRoamingModeSupported: Boolean = false,
    val isBridgedApConcurrencySupported: Boolean = false,
    val isCarrierNetworkOffloadEnabled: Boolean = false,
    val isD2dSupportedWhenInfraStaDisabled: Boolean = false,
    val isDecoratedIdentitySupported: Boolean = false,
    val isEasyConnectDppAkmSupported: Boolean = false,
    val isEasyConnectEnrolleeResponderModeSupported: Boolean = false,
    val isEnhancedPowerReportingSupported: Boolean = false,
    val isMakeBeforeBreakWifiSwitchingSupported: Boolean = false,
    val isPasspointTermsAndConditionsSupported: Boolean = false,
    val isScanAlwaysAvailable: Boolean = false,
    val isStaBridgedApConcurrencySupported: Boolean = false,
    val isStaConcurrencyForLocalOnlyConnectionsSupported: Boolean = false,
    val isStaConcurrencyForMultiInternetSupported: Boolean = false,
    val isTidToLinkMappingNegotiationSupported: Boolean = false,
    val isTlsMinimumVersionSupported: Boolean = false,
    val isTlsV13Supported: Boolean = false,
    val isTrustOnFirstUseSupported: Boolean = false,
    val isWapiSupported: Boolean = false,
    val isWepSupported: Boolean = false,
    val isWifiDisplayR2Supported: Boolean = false,
    val isWifiPasspointEnabled: Boolean = false,
    val isWpa3SaeH2eSupported: Boolean = false,
    val isWpa3SaePublicKeySupported: Boolean = false,
    val isWpaPersonalSupported: Boolean = false,
    val maxChannelsPerNetworkSpecifierRequest: Int = 0,
    val staConcurrencyForMultiInternetMode: Int = 0
)

/**
 * Provides safe, API-level-guarded wrappers for extended [WifiManager] APIs including
 * capability queries, channel inspection, TDLS, network suggestions, Passpoint,
 * Local-Only Hotspot, legacy network configuration, locks, and listeners.
 */
@SuppressLint("MissingPermission")
class WifiExtendedApiManager(context: Context) {

    private val applicationContext = context.applicationContext
    private val wifiManager =
        applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { runnable -> mainHandler.post(runnable) }

    private var activeWifiLock: WifiManager.WifiLock? = null
    private var activeMulticastLock: WifiManager.MulticastLock? = null
    private var activeHotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null

    private var wifiStateChangedListener: WifiManager.WifiStateChangedListener? = null
    private var scanResultsCallback: WifiManager.ScanResultsCallback? = null
    private var subsystemRestartCallback: WifiManager.SubsystemRestartTrackingCallback? = null
    private var localOnlyFailureListener: WifiManager.LocalOnlyConnectionFailureListener? = null
    private var suggestionConnectionListener: WifiManager.SuggestionConnectionStatusListener? = null
    private var suggestionApprovalListener: WifiManager.SuggestionUserApprovalStatusListener? = null

    // -------------------------------------------------------------------------
    // 1. Extended Capability & Channel Queries
    // -------------------------------------------------------------------------

    /**
     * Collects all extended [WifiManager] capability flags and concurrency limits.
     */
    fun getExtendedCapabilities(): WifiExtendedCapabilities {
        return WifiExtendedCapabilities(
            isAggressiveRoamingModeSupported = isAggressiveRoamingModeSupported(),
            isBridgedApConcurrencySupported = isBridgedApConcurrencySupported(),
            isCarrierNetworkOffloadEnabled = isCarrierNetworkOffloadEnabled(0, false),
            isD2dSupportedWhenInfraStaDisabled = isD2dSupportedWhenInfraStaDisabled(),
            isDecoratedIdentitySupported = isDecoratedIdentitySupported(),
            isEasyConnectDppAkmSupported = isEasyConnectDppAkmSupported(),
            isEasyConnectEnrolleeResponderModeSupported = isEasyConnectEnrolleeResponderModeSupported(),
            isEnhancedPowerReportingSupported = isEnhancedPowerReportingSupported(),
            isMakeBeforeBreakWifiSwitchingSupported = isMakeBeforeBreakWifiSwitchingSupported(),
            isPasspointTermsAndConditionsSupported = isPasspointTermsAndConditionsSupported(),
            isScanAlwaysAvailable = isScanAlwaysAvailable(),
            isStaBridgedApConcurrencySupported = isStaBridgedApConcurrencySupported(),
            isStaConcurrencyForLocalOnlyConnectionsSupported = isStaConcurrencyForLocalOnlyConnectionsSupported(),
            isStaConcurrencyForMultiInternetSupported = isStaConcurrencyForMultiInternetSupported(),
            isTidToLinkMappingNegotiationSupported = isTidToLinkMappingNegotiationSupported(),
            isTlsMinimumVersionSupported = isTlsMinimumVersionSupported(),
            isTlsV13Supported = isTlsV13Supported(),
            isTrustOnFirstUseSupported = isTrustOnFirstUseSupported(),
            isWapiSupported = isWapiSupported(),
            isWepSupported = isWepSupported(),
            isWifiDisplayR2Supported = isWifiDisplayR2Supported(),
            isWifiPasspointEnabled = isWifiPasspointEnabled(),
            isWpa3SaeH2eSupported = isWpa3SaeH2eSupported(),
            isWpa3SaePublicKeySupported = isWpa3SaePublicKeySupported(),
            isWpaPersonalSupported = isWpaPersonalSupported(),
            maxChannelsPerNetworkSpecifierRequest = getMaxNumberOfChannelsPerNetworkSpecifierRequest(),
            staConcurrencyForMultiInternetMode = getStaConcurrencyForMultiInternetMode()
        )
    }

    /** Checks [WifiManager.isAggressiveRoamingModeSupported] (API 36+). */
    fun isAggressiveRoamingModeSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= 36) wifiManager?.isAggressiveRoamingModeSupported == true else false
    }

    /** Checks [WifiManager.isBridgedApConcurrencySupported] (API 31+). */
    fun isBridgedApConcurrencySupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wifiManager?.isBridgedApConcurrencySupported == true else false
    }

    /** Checks [WifiManager.isCarrierNetworkOffloadEnabled] (API 31+). */
    fun isCarrierNetworkOffloadEnabled(subscriptionId: Int, merged: Boolean): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiManager?.isCarrierNetworkOffloadEnabled(subscriptionId, merged) == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isD2dSupportedWhenInfraStaDisabled] (API 34+). */
    fun isD2dSupportedWhenInfraStaDisabled(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            wifiManager?.isD2dSupportedWhenInfraStaDisabled == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isDecoratedIdentitySupported] (API 31+). */
    fun isDecoratedIdentitySupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wifiManager?.isDecoratedIdentitySupported == true else false
    }

    /** Checks [WifiManager.isEasyConnectDppAkmSupported] (API 34+). */
    fun isEasyConnectDppAkmSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            wifiManager?.isEasyConnectDppAkmSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isEasyConnectEnrolleeResponderModeSupported] (API 31+). */
    fun isEasyConnectEnrolleeResponderModeSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiManager?.isEasyConnectEnrolleeResponderModeSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isEnhancedPowerReportingSupported]. */
    fun isEnhancedPowerReportingSupported(): Boolean = safeCall(false) {
        wifiManager?.isEnhancedPowerReportingSupported == true
    }

    /** Checks [WifiManager.isMakeBeforeBreakWifiSwitchingSupported] (API 31+). */
    fun isMakeBeforeBreakWifiSwitchingSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiManager?.isMakeBeforeBreakWifiSwitchingSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isPasspointTermsAndConditionsSupported] (API 31+). */
    fun isPasspointTermsAndConditionsSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiManager?.isPasspointTermsAndConditionsSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isScanAlwaysAvailable] (deprecated in API 30). */
    @Suppress("DEPRECATION")
    fun isScanAlwaysAvailable(): Boolean = safeCall(false) {
        wifiManager?.isScanAlwaysAvailable == true
    }

    /** Checks [WifiManager.isStaBridgedApConcurrencySupported] (API 31+). */
    fun isStaBridgedApConcurrencySupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiManager?.isStaBridgedApConcurrencySupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isStaConcurrencyForLocalOnlyConnectionsSupported] (API 31+). */
    fun isStaConcurrencyForLocalOnlyConnectionsSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiManager?.isStaConcurrencyForLocalOnlyConnectionsSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isStaConcurrencyForMultiInternetSupported] (API 33+). */
    fun isStaConcurrencyForMultiInternetSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiManager?.isStaConcurrencyForMultiInternetSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isTidToLinkMappingNegotiationSupported] (API 35+). */
    fun isTidToLinkMappingNegotiationSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            wifiManager?.isTidToLinkMappingNegotiationSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isTlsMinimumVersionSupported] (API 34+). */
    fun isTlsMinimumVersionSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            wifiManager?.isTlsMinimumVersionSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isTlsV13Supported] (API 34+). */
    fun isTlsV13Supported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            wifiManager?.isTlsV13Supported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isTrustOnFirstUseSupported] (API 33+). */
    fun isTrustOnFirstUseSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiManager?.isTrustOnFirstUseSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isWapiSupported] (API 30+). */
    fun isWapiSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) wifiManager?.isWapiSupported == true else false
    }

    /** Checks [WifiManager.isWepSupported] (API 35+). */
    fun isWepSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            wifiManager?.isWepSupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isWifiDisplayR2Supported] (API 34+). */
    fun isWifiDisplayR2Supported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            wifiManager?.isWifiDisplayR2Supported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isWifiPasspointEnabled] (API 33+). */
    fun isWifiPasspointEnabled(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiManager?.isWifiPasspointEnabled == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isWpa3SaeH2eSupported] (API 31+). */
    fun isWpa3SaeH2eSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wifiManager?.isWpa3SaeH2eSupported == true else false
    }

    /** Checks [WifiManager.isWpa3SaePublicKeySupported] (API 31+). */
    fun isWpa3SaePublicKeySupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiManager?.isWpa3SaePublicKeySupported == true
        } else {
            false
        }
    }

    /** Checks [WifiManager.isWpaPersonalSupported] (API 35+). */
    fun isWpaPersonalSupported(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            wifiManager?.isWpaPersonalSupported == true
        } else {
            false
        }
    }

    /** Queries [WifiManager.getMaxNumberOfChannelsPerNetworkSpecifierRequest] (API 34+). */
    fun getMaxNumberOfChannelsPerNetworkSpecifierRequest(): Int = safeCall(0) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            wifiManager?.maxNumberOfChannelsPerNetworkSpecifierRequest ?: 0
        } else {
            0
        }
    }

    /** Queries [WifiManager.getStaConcurrencyForMultiInternetMode] (API 33+). */
    fun getStaConcurrencyForMultiInternetMode(): Int = safeCall(0) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiManager?.staConcurrencyForMultiInternetMode ?: 0
        } else {
            0
        }
    }

    /** Queries [WifiManager.getAllowedChannels] (API 34+) and formats frequencies and operational modes. */
    fun getAllowedChannels(
        band: Int = 1,
        mode: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) WifiAvailableChannel.OP_MODE_STA else 1
    ): List<String> = safeCall(emptyList()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            wifiManager?.getAllowedChannels(band, mode)?.map { ch ->
                val ieeeCh = ScanResult.convertFrequencyMhzToChannelIfSupported(ch.frequencyMhz)
                "${ch.frequencyMhz} MHz (ch=$ieeeCh, width=${ch.channelWidth}, modes=0x${ch.operationalModes.toString(16)})"
            } ?: emptyList()
        } else {
            emptyList()
        }
    }

    /** Queries [WifiManager.getUsableChannels] (API 31+) and formats frequencies and operational modes. */
    fun getUsableChannels(
        band: Int = 1,
        mode: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) WifiAvailableChannel.OP_MODE_STA else 1
    ): List<String> = safeCall(emptyList()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wifiManager?.getUsableChannels(band, mode)?.map { ch ->
                val ieeeCh = ScanResult.convertFrequencyMhzToChannelIfSupported(ch.frequencyMhz)
                "${ch.frequencyMhz} MHz (ch=$ieeeCh, width=${ch.channelWidth}, modes=0x${ch.operationalModes.toString(16)})"
            } ?: emptyList()
        } else {
            emptyList()
        }
    }

    /**
     * Converts a Wi-Fi frequency (MHz) to its IEEE channel number and back via
     * [ScanResult.convertFrequencyMhzToChannelIfSupported] and
     * [ScanResult.convertChannelToFrequencyMhzIfSupported] (API 31+).
     */
    fun convertFrequencyAndChannel(
        frequencyMhz: Int = 5180,
        band: Int = ScanResult.WIFI_BAND_5_GHZ
    ): String = safeCall("Conversion unsupported") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val channel = ScanResult.convertFrequencyMhzToChannelIfSupported(frequencyMhz)
            val roundTripFreq = if (channel != ScanResult.UNSPECIFIED) {
                ScanResult.convertChannelToFrequencyMhzIfSupported(channel, band)
            } else {
                ScanResult.UNSPECIFIED
            }
            "freq=${frequencyMhz}MHz -> ch=$channel -> roundTrip=${roundTripFreq}MHz (band=$band)"
        } else {
            "ScanResult channel conversion requires API 31+"
        }
    }

    // -------------------------------------------------------------------------
    // 2. Async Queries, Autojoin, DHCP Hostname & TDLS
    // -------------------------------------------------------------------------

    /** Queries [WifiManager.getChannelData] (API 35+). */
    fun getChannelData(onResult: (List<String>) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            onResult(emptyList())
            return
        }
        try {
            wifiManager?.getChannelData(mainExecutor, Consumer<List<Bundle>> { bundles ->
                onResult(bundles.map { it.toString() })
            }) ?: onResult(emptyList())
        } catch (_: Throwable) {
            onResult(emptyList())
        }
    }

    /** Queries [WifiManager.getMaxSupportedConcurrentTdlsSessions] (API 34+). */
    fun getMaxSupportedConcurrentTdlsSessions(onResult: (Int) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult(0)
            return
        }
        try {
            wifiManager?.getMaxSupportedConcurrentTdlsSessions(mainExecutor, Consumer<Int> { count ->
                onResult(count)
            }) ?: onResult(0)
        } catch (_: Throwable) {
            onResult(0)
        }
    }

    /** Queries [WifiManager.getNumberOfEnabledTdlsSessions] (API 34+). */
    fun getNumberOfEnabledTdlsSessions(onResult: (Int) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult(0)
            return
        }
        try {
            wifiManager?.getNumberOfEnabledTdlsSessions(mainExecutor, Consumer<Int> { count ->
                onResult(count)
            }) ?: onResult(0)
        } catch (_: Throwable) {
            onResult(0)
        }
    }

    /** Queries [WifiManager.isTdlsOperationCurrentlyAvailable] (API 34+). */
    fun isTdlsOperationCurrentlyAvailable(onResult: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult(false)
            return
        }
        try {
            wifiManager?.isTdlsOperationCurrentlyAvailable(mainExecutor, Consumer<Boolean> { available ->
                onResult(available)
            }) ?: onResult(false)
        } catch (_: Throwable) {
            onResult(false)
        }
    }

    /** Enables or disables TDLS for [remoteIpAddress] via [WifiManager.setTdlsEnabled]. */
    fun setTdlsEnabled(
        remoteIpAddress: String,
        enable: Boolean,
        onResult: ((Boolean) -> Unit)? = null
    ): Boolean {
        return try {
            val address = InetAddress.getByName(remoteIpAddress)
            val wm = wifiManager ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && onResult != null) {
                wm.setTdlsEnabled(address, enable, mainExecutor, Consumer<Boolean> { ok ->
                    onResult(ok)
                })
            } else {
                wm.setTdlsEnabled(address, enable)
                onResult?.invoke(true)
            }
            true
        } catch (_: Throwable) {
            onResult?.invoke(false)
            false
        }
    }

    /** Enables or disables TDLS for [remoteMacAddress] via [WifiManager.setTdlsEnabledWithMacAddress]. */
    fun setTdlsEnabledWithMacAddress(
        remoteMacAddress: String,
        enable: Boolean,
        onResult: ((Boolean) -> Unit)? = null
    ): Boolean {
        return try {
            val wm = wifiManager ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && onResult != null) {
                wm.setTdlsEnabledWithMacAddress(remoteMacAddress, enable, mainExecutor, Consumer<Boolean> { ok ->
                    onResult(ok)
                })
            } else {
                wm.setTdlsEnabledWithMacAddress(remoteMacAddress, enable)
                onResult?.invoke(true)
            }
            true
        } catch (_: Throwable) {
            onResult?.invoke(false)
            false
        }
    }

    /** Queries global autojoin state via [WifiManager.queryAutojoinGlobal] (API 33+). */
    fun queryAutojoinGlobal(onResult: (Boolean?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult(null)
            return
        }
        try {
            wifiManager?.queryAutojoinGlobal(mainExecutor, Consumer<Boolean> { allowed ->
                onResult(allowed)
            }) ?: onResult(null)
        } catch (_: Throwable) {
            onResult(null)
        }
    }

    /** Sets global autojoin policy via [WifiManager.allowAutojoinGlobal] (API 33+). */
    fun allowAutojoinGlobal(allowAutojoin: Boolean): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiManager?.allowAutojoinGlobal(allowAutojoin)
            true
        } else {
            false
        }
    }

    /** Queries DHCP hostname restriction via [WifiManager.querySendDhcpHostnameRestriction] (API 33+). */
    fun querySendDhcpHostnameRestriction(onResult: (Int?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult(null)
            return
        }
        try {
            wifiManager?.querySendDhcpHostnameRestriction(mainExecutor, IntConsumer { value ->
                onResult(value)
            }) ?: onResult(null)
        } catch (_: Throwable) {
            onResult(null)
        }
    }

    /** Sets DHCP hostname restriction via [WifiManager.setSendDhcpHostnameRestriction] (API 33+). */
    fun setSendDhcpHostnameRestriction(restriction: Int): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiManager?.setSendDhcpHostnameRestriction(restriction)
            true
        } else {
            false
        }
    }

    // -------------------------------------------------------------------------
    // 3. Listeners, Callbacks & Scanning
    // -------------------------------------------------------------------------

    /** Registers [WifiManager.addWifiStateChangedListener] (API 35+). */
    fun addWifiStateChangedListener(onStateChanged: () -> Unit): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            removeWifiStateChangedListener()
            val listener = WifiManager.WifiStateChangedListener { onStateChanged() }
            wifiStateChangedListener = listener
            wifiManager?.addWifiStateChangedListener(mainExecutor, listener)
            true
        } else {
            false
        }
    }

    /** Unregisters [WifiManager.removeWifiStateChangedListener] (API 35+). */
    fun removeWifiStateChangedListener(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val listener = wifiStateChangedListener ?: return@safeCall false
            wifiManager?.removeWifiStateChangedListener(listener)
            wifiStateChangedListener = null
            true
        } else {
            false
        }
    }

    /** Registers [WifiManager.registerScanResultsCallback] (API 30+). */
    fun registerScanResultsCallback(onScanResultsAvailable: () -> Unit): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            unregisterScanResultsCallback()
            val callback = object : WifiManager.ScanResultsCallback() {
                override fun onScanResultsAvailable() {
                    onScanResultsAvailable()
                }
            }
            scanResultsCallback = callback
            wifiManager?.registerScanResultsCallback(mainExecutor, callback)
            true
        } else {
            false
        }
    }

    /** Unregisters [WifiManager.unregisterScanResultsCallback] (API 30+). */
    fun unregisterScanResultsCallback(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val callback = scanResultsCallback ?: return@safeCall false
            wifiManager?.unregisterScanResultsCallback(callback)
            scanResultsCallback = null
            true
        } else {
            false
        }
    }

    /** Registers [WifiManager.registerSubsystemRestartTrackingCallback] (API 31+). */
    fun registerSubsystemRestartTrackingCallback(
        onRestarting: () -> Unit,
        onRestarted: () -> Unit
    ): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            unregisterSubsystemRestartTrackingCallback()
            val callback = object : WifiManager.SubsystemRestartTrackingCallback() {
                override fun onSubsystemRestarting() {
                    onRestarting()
                }

                override fun onSubsystemRestarted() {
                    onRestarted()
                }
            }
            subsystemRestartCallback = callback
            wifiManager?.registerSubsystemRestartTrackingCallback(mainExecutor, callback)
            true
        } else {
            false
        }
    }

    /** Unregisters [WifiManager.unregisterSubsystemRestartTrackingCallback] (API 31+). */
    fun unregisterSubsystemRestartTrackingCallback(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callback = subsystemRestartCallback ?: return@safeCall false
            wifiManager?.unregisterSubsystemRestartTrackingCallback(callback)
            subsystemRestartCallback = null
            true
        } else {
            false
        }
    }

    /** Registers [WifiManager.addLocalOnlyConnectionFailureListener] (API 34+). */
    fun addLocalOnlyConnectionFailureListener(onFailure: (String) -> Unit): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            removeLocalOnlyConnectionFailureListener()
            val listener = WifiManager.LocalOnlyConnectionFailureListener { specifier, reason ->
                onFailure("LocalOnly failure reason=$reason (${specifier})")
            }
            localOnlyFailureListener = listener
            wifiManager?.addLocalOnlyConnectionFailureListener(mainExecutor, listener)
            true
        } else {
            false
        }
    }

    /** Unregisters [WifiManager.removeLocalOnlyConnectionFailureListener] (API 34+). */
    fun removeLocalOnlyConnectionFailureListener(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val listener = localOnlyFailureListener ?: return@safeCall false
            wifiManager?.removeLocalOnlyConnectionFailureListener(listener)
            localOnlyFailureListener = null
            true
        } else {
            false
        }
    }

    /** Registers [WifiManager.addSuggestionConnectionStatusListener] (API 30+). */
    fun addSuggestionConnectionStatusListener(onStatus: (String) -> Unit): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            removeSuggestionConnectionStatusListener()
            val listener = WifiManager.SuggestionConnectionStatusListener { suggestion, reason ->
                onStatus("Suggestion ${suggestion.ssid} status=$reason")
            }
            suggestionConnectionListener = listener
            wifiManager?.addSuggestionConnectionStatusListener(mainExecutor, listener)
            true
        } else {
            false
        }
    }

    /** Unregisters [WifiManager.removeSuggestionConnectionStatusListener] (API 30+). */
    fun removeSuggestionConnectionStatusListener(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val listener = suggestionConnectionListener ?: return@safeCall false
            wifiManager?.removeSuggestionConnectionStatusListener(listener)
            suggestionConnectionListener = null
            true
        } else {
            false
        }
    }

    /** Registers [WifiManager.addSuggestionUserApprovalStatusListener] (API 31+). */
    fun addSuggestionUserApprovalStatusListener(onStatus: (Int) -> Unit): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            removeSuggestionUserApprovalStatusListener()
            val listener = WifiManager.SuggestionUserApprovalStatusListener { status ->
                onStatus(status)
            }
            suggestionApprovalListener = listener
            wifiManager?.addSuggestionUserApprovalStatusListener(mainExecutor, listener)
            true
        } else {
            false
        }
    }

    /** Unregisters [WifiManager.removeSuggestionUserApprovalStatusListener] (API 31+). */
    fun removeSuggestionUserApprovalStatusListener(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = suggestionApprovalListener ?: return@safeCall false
            wifiManager?.removeSuggestionUserApprovalStatusListener(listener)
            suggestionApprovalListener = null
            true
        } else {
            false
        }
    }

    /** Queries [WifiManager.reportCreateInterfaceImpact] (API 33+). */
    fun reportCreateInterfaceImpact(
        interfaceType: Int = 0,
        requireNewInterface: Boolean = true,
        onResult: (Boolean, Set<String>) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult(false, emptySet())
            return
        }
        try {
            wifiManager?.reportCreateInterfaceImpact(
                interfaceType,
                requireNewInterface,
                mainExecutor,
                BiConsumer { canCreate, impacts ->
                    onResult(canCreate, impacts.map { it.toString() }.toSet())
                }
            ) ?: onResult(false, emptySet())
        } catch (_: Throwable) {
            onResult(false, emptySet())
        }
    }

    /** Triggers a legacy Wi-Fi scan via [WifiManager.startScan] (deprecated in API 28). */
    @Suppress("DEPRECATION")
    fun startScan(): Boolean = safeCall(false) {
        wifiManager?.startScan() == true
    }

    // -------------------------------------------------------------------------
    // 4. Network Configuration, Connection Control, Locks & WPS
    // -------------------------------------------------------------------------

    /** Returns configured networks via [WifiManager.getConfiguredNetworks] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun getConfiguredNetworks(): List<String> = safeCall(emptyList()) {
        wifiManager?.configuredNetworks?.map { config ->
            "${config.networkId}: ${config.SSID ?: "<unknown>"}"
        } ?: emptyList()
    }

    /** Returns caller-configured networks via [WifiManager.getCallerConfiguredNetworks] (API 33+). */
    @Suppress("DEPRECATION")
    fun getCallerConfiguredNetworks(): List<String> = safeCall(emptyList()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiManager?.callerConfiguredNetworks?.map { config ->
                "${config.networkId}: ${config.SSID ?: "<unknown>"}"
            } ?: emptyList()
        } else {
            emptyList()
        }
    }

    /** Adds a legacy [WifiConfiguration] via [WifiManager.addNetwork] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun addNetwork(ssid: String, preSharedKey: String? = null): Int = safeCall(-1) {
        val config = buildWifiConfiguration(ssid, preSharedKey)
        wifiManager?.addNetwork(config) ?: -1
    }

    /** Adds a privileged [WifiConfiguration] via [WifiManager.addNetworkPrivileged] (API 33+). */
    @Suppress("DEPRECATION")
    fun addNetworkPrivileged(ssid: String, preSharedKey: String? = null): String = safeCall("Unsupported") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val config = buildWifiConfiguration(ssid, preSharedKey)
            val result = wifiManager?.addNetworkPrivileged(config)
            result?.let { "status=${it.statusCode}, netId=${it.networkId}" } ?: "null"
        } else {
            "Requires API 33+"
        }
    }

    /** Updates a legacy [WifiConfiguration] via [WifiManager.updateNetwork] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun updateNetwork(networkId: Int, ssid: String): Int = safeCall(-1) {
        val config = buildWifiConfiguration(ssid, null).apply { this.networkId = networkId }
        wifiManager?.updateNetwork(config) ?: -1
    }

    /** Enables a configured network via [WifiManager.enableNetwork] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun enableNetwork(networkId: Int, attemptConnect: Boolean): Boolean = safeCall(false) {
        wifiManager?.enableNetwork(networkId, attemptConnect) == true
    }

    /** Disables a configured network via [WifiManager.disableNetwork] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun disableNetwork(networkId: Int): Boolean = safeCall(false) {
        wifiManager?.disableNetwork(networkId) == true
    }

    /** Removes a configured network via [WifiManager.removeNetwork] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun removeNetwork(networkId: Int): Boolean = safeCall(false) {
        wifiManager?.removeNetwork(networkId) == true
    }

    /** Removes non-caller configured networks via [WifiManager.removeNonCallerConfiguredNetworks] (API 33+). */
    fun removeNonCallerConfiguredNetworks(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiManager?.removeNonCallerConfiguredNetworks() == true
        } else {
            false
        }
    }

    /** Persists legacy configuration via [WifiManager.saveConfiguration] (deprecated in API 26). */
    @Suppress("DEPRECATION")
    fun saveConfiguration(): Boolean = safeCall(false) {
        wifiManager?.saveConfiguration() == true
    }

    /** Disconnects from the current AP via [WifiManager.disconnect] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun disconnect(): Boolean = safeCall(false) {
        wifiManager?.disconnect() == true
    }

    /** Reconnects to the active AP via [WifiManager.reconnect] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun reconnect(): Boolean = safeCall(false) {
        wifiManager?.reconnect() == true
    }

    /** Reassociates with the active AP via [WifiManager.reassociate] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun reassociate(): Boolean = safeCall(false) {
        wifiManager?.reassociate() == true
    }

    /** Pings wpa_supplicant via [WifiManager.pingSupplicant] (deprecated in API 26). */
    @Suppress("DEPRECATION")
    fun pingSupplicant(): Boolean = safeCall(false) {
        wifiManager?.pingSupplicant() == true
    }

    /** Toggles Wi-Fi adapter via [WifiManager.setWifiEnabled] (deprecated in API 29). */
    @Suppress("DEPRECATION")
    fun setWifiEnabled(enabled: Boolean): Boolean = safeCall(false) {
        wifiManager?.setWifiEnabled(enabled) == true
    }

    /**
     * Acquires or releases a [WifiManager.WifiLock] using [WifiManager.createWifiLock].
     * Uses the typed overload when [lockType] is specified, or the legacy overload when null.
     */
    @Suppress("DEPRECATION")
    fun toggleWifiLock(tag: String = "DroidSampleWifiLock", lockType: Int? = null): Boolean = safeCall(false) {
        val current = activeWifiLock
        if (current != null && current.isHeld) {
            current.release()
            activeWifiLock = null
            false
        } else {
            val wm = wifiManager ?: return@safeCall false
            val lock = if (lockType != null) {
                wm.createWifiLock(lockType, tag)
            } else {
                wm.createWifiLock(tag)
            }
            lock.setReferenceCounted(false)
            lock.acquire()
            activeWifiLock = lock
            lock.isHeld
        }
    }

    /** Acquires or releases a [WifiManager.MulticastLock] using [WifiManager.createMulticastLock]. */
    fun toggleMulticastLock(tag: String = "DroidSampleMulticastLock"): Boolean = safeCall(false) {
        val current = activeMulticastLock
        if (current != null && current.isHeld) {
            current.release()
            activeMulticastLock = null
            false
        } else {
            val wm = wifiManager ?: return@safeCall false
            val lock = wm.createMulticastLock(tag)
            lock.setReferenceCounted(false)
            lock.acquire()
            activeMulticastLock = lock
            lock.isHeld
        }
    }

    /** Starts WPS via [WifiManager.startWps] (deprecated in API 28). */
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    fun startWps(pin: String? = null, onStatus: (String) -> Unit) {
        try {
            val wpsInfo = WpsInfo().apply {
                if (pin.isNullOrBlank()) {
                    setup = WpsInfo.PBC
                } else {
                    setup = WpsInfo.KEYPAD
                    this.pin = pin
                }
            }
            wifiManager?.startWps(wpsInfo, object : WifiManager.WpsCallback() {
                override fun onStarted(pin: String?) {
                    onStatus("WPS started (pin=${pin ?: "PBC"})")
                }

                override fun onSucceeded() {
                    onStatus("WPS succeeded")
                }

                override fun onFailed(reason: Int) {
                    onStatus("WPS failed (reason=$reason)")
                }
            }) ?: onStatus("WifiManager unavailable")
        } catch (t: Throwable) {
            onStatus("WPS unavailable: ${t.message ?: t::class.simpleName}")
        }
    }

    /** Cancels WPS via [WifiManager.cancelWps] (deprecated in API 28). */
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    fun cancelWps(onStatus: (String) -> Unit) {
        try {
            wifiManager?.cancelWps(object : WifiManager.WpsCallback() {
                override fun onStarted(pin: String?) {
                    onStatus("WPS cancel callback started")
                }

                override fun onSucceeded() {
                    onStatus("WPS cancelled")
                }

                override fun onFailed(reason: Int) {
                    onStatus("WPS cancel failed (reason=$reason)")
                }
            }) ?: onStatus("WifiManager unavailable")
        } catch (t: Throwable) {
            onStatus("Cancel WPS unavailable: ${t.message ?: t::class.simpleName}")
        }
    }

    // -------------------------------------------------------------------------
    // 5. Network Suggestions & Per-SSID Roaming
    // -------------------------------------------------------------------------

    /** Returns app network suggestions via [WifiManager.getNetworkSuggestions] (API 30+). */
    fun getNetworkSuggestions(): List<String> = safeCall(emptyList()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wifiManager?.networkSuggestions?.map { it.ssid ?: "<unknown>" } ?: emptyList()
        } else {
            emptyList()
        }
    }

    /** Adds a [WifiNetworkSuggestion] via [WifiManager.addNetworkSuggestions] (API 29+). */
    fun addNetworkSuggestions(ssid: String, passphrase: String? = null): Int = safeCall(-1) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val builder = WifiNetworkSuggestion.Builder().setSsid(ssid)
            if (!passphrase.isNullOrBlank()) {
                builder.setWpa2Passphrase(passphrase)
            }
            wifiManager?.addNetworkSuggestions(listOf(builder.build())) ?: -1
        } else {
            -1
        }
    }

    /**
     * Builds and suggests an enterprise [WifiNetworkSuggestion] configured with [WifiEnterpriseConfig],
     * metered/untrusted flags, hidden SSID, priority, and autojoin settings (API 29+ / 30+ / 31+).
     */
    fun addEnterpriseNetworkSuggestion(
        ssid: String,
        identity: String = "user@example.com",
        domainSuffixMatch: String = "example.com",
        isMetered: Boolean = false,
        isUntrusted: Boolean = false,
        isHiddenSsid: Boolean = false
    ): String = safeCall("Enterprise suggestion failed") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@safeCall "WifiNetworkSuggestion requires API 29+"
        }
        val enterpriseConfig = WifiEnterpriseConfig().apply {
            eapMethod = WifiEnterpriseConfig.Eap.PEAP
            phase2Method = WifiEnterpriseConfig.Phase2.MSCHAPV2
            this.identity = identity
            anonymousIdentity = "anonymous@$domainSuffixMatch"
            password = "sample-password"
            this.domainSuffixMatch = domainSuffixMatch
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                minimumTlsVersion = WifiEnterpriseConfig.TLS_V1_2
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                enableTrustOnFirstUse(true)
            }
        }

        val builder = WifiNetworkSuggestion.Builder()
            .setSsid(ssid)
            .setIsMetered(isMetered)
            .setIsHiddenSsid(isHiddenSsid)
            .setPriority(5)
            .setWpa2EnterpriseConfig(enterpriseConfig)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUntrusted(isUntrusted)
                .setIsInitialAutojoinEnabled(true)
                .setMacRandomizationSetting(WifiNetworkSuggestion.RANDOMIZATION_PERSISTENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setWpa3EnterpriseStandardModeConfig(enterpriseConfig)
        }

        val suggestion = builder.build()
        val status = wifiManager?.addNetworkSuggestions(listOf(suggestion)) ?: -1
        "status=$status, ssid=${suggestion.ssid}, metered=${suggestion.isMetered}, priority=${suggestion.priority}"
    }

    /**
     * Inspects all [WifiEnterpriseConfig] getters, setters, TLS version constants, and WAPI
     * certificate constants safely without requiring hardware key material.
     */
    @Suppress("DEPRECATION")
    fun inspectWifiEnterpriseConfigFull(
        identity: String = "user@example.com",
        domainSuffixMatch: String = "example.com"
    ): String = safeCall("WifiEnterpriseConfig inspection failed") {
        val caCert: X509Certificate? = null
        val clientCert: X509Certificate? = null
        val clientChain: Array<X509Certificate>? = null
        val privateKey: PrivateKey? = null

        val config = WifiEnterpriseConfig().apply {
            eapMethod = WifiEnterpriseConfig.Eap.PEAP
            phase2Method = WifiEnterpriseConfig.Phase2.MSCHAPV2
            this.identity = identity
            anonymousIdentity = "anon@$domainSuffixMatch"
            password = "sample-password"
            this.domainSuffixMatch = domainSuffixMatch
            setAltSubjectMatch("DNS:$domainSuffixMatch")
            setSubjectMatch(domainSuffixMatch)
            setPlmn("310410")
            setCaCertificate(caCert)
            setCaCertificates(if (caCert != null) arrayOf(caCert) else null)
            runCatching { setClientKeyEntry(privateKey, clientCert) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { setClientKeyEntryWithCertificateChain(privateKey, clientChain) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setDecoratedIdentityPrefix("droidsample!")
                runCatching { setClientKeyPairAlias("droidsample-alias") }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                enableTrustOnFirstUse(true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val tlsOptions = listOf(
                    WifiEnterpriseConfig.TLS_V1_0,
                    WifiEnterpriseConfig.TLS_V1_1,
                    WifiEnterpriseConfig.TLS_V1_2,
                    WifiEnterpriseConfig.TLS_V1_3
                )
                minimumTlsVersion = tlsOptions.last()
            }
        }

        val wapiConstants = listOf(
            WifiEnterpriseConfig.WAPI_AS_CERTIFICATE,
            WifiEnterpriseConfig.WAPI_USER_CERTIFICATE,
            WifiEnterpriseConfig.EXTRA_WAPI_AS_CERTIFICATE_NAME,
            WifiEnterpriseConfig.EXTRA_WAPI_AS_CERTIFICATE_DATA,
            WifiEnterpriseConfig.EXTRA_WAPI_USER_CERTIFICATE_NAME,
            WifiEnterpriseConfig.EXTRA_WAPI_USER_CERTIFICATE_DATA
        )

        val sb = StringBuilder()
        sb.appendLine("WifiEnterpriseConfig:")
        sb.appendLine("  eap=${config.eapMethod}, phase2=${config.phase2Method}, plmn=${config.plmn}")
        sb.appendLine("  subjectMatch=${config.subjectMatch}, altSubjectMatch=${config.altSubjectMatch}")
        sb.appendLine("  caCert=${config.caCertificate}, caCerts=${config.caCertificates?.size ?: 0}")
        sb.appendLine("  clientCert=${config.clientCertificate}, clientKey=${config.clientPrivateKey}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            sb.appendLine("  clientChain=${config.clientCertificateChain?.size ?: 0}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            sb.appendLine("  decoratedPrefix=${config.getDecoratedIdentityPrefix()}, keyAlias=${config.getClientKeyPairAlias()}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sb.appendLine("  hasCa=${config.hasCaCertificate()}, tofu=${config.isTrustOnFirstUseEnabled}")
            sb.appendLine("  simBased=${config.isAuthenticationSimBased}, serverCertUsed=${config.isEapMethodServerCertUsed}, certValidation=${config.isServerCertValidationEnabled}")
        }
        sb.append("  wapiConsts=${wapiConstants.size}")
        sb.toString()
    }

    /**
     * Builds and inspects [WifiNetworkSuggestion] variants exercising all remaining
     * [WifiNetworkSuggestion.Builder] setters and [WifiNetworkSuggestion] getters (API 29+..34+).
     */
    @Suppress("DEPRECATION")
    fun inspectNetworkSuggestionsFull(ssid: String): String = safeCall("Suggestion inspection failed") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@safeCall "WifiNetworkSuggestion requires API 29+"
        }
        val entConfig = WifiEnterpriseConfig().apply {
            eapMethod = WifiEnterpriseConfig.Eap.TLS
            identity = "device@$ssid"
        }

        // Variant A: WPA3-SAE + H2E + Interaction flags + Wi-Fi 7
        val wpa3Builder = WifiNetworkSuggestion.Builder()
            .setSsid(ssid)
            .setWpa3Passphrase("SampleWpa3Pass!")
            .setIsAppInteractionRequired(true)
            .setIsUserInteractionRequired(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wpa3Builder
                .setCredentialSharedWithUser(true)
                .setMacRandomizationSetting(WifiNetworkSuggestion.RANDOMIZATION_NON_PERSISTENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wpa3Builder
                .setCarrierMerged(false)
                .setPriorityGroup(1)
                .setSubscriptionId(1)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wpa3Builder
                .setWifiSsid(WifiSsid.fromBytes(ssid.toByteArray()))
                .setIsWpa3SaeH2eOnlyModeEnabled(true)
                .setRestricted(false)
                .setSubscriptionGroup(ParcelUuid(UUID.randomUUID()))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            wpa3Builder.setWifi7Enabled(true)
        }
        val wpa3Sug = wpa3Builder.build()

        // Variant B: Enhanced Open (OWE)
        val oweSug = WifiNetworkSuggestion.Builder()
            .setSsid("${ssid}_OWE")
            .setIsEnhancedOpen(true)
            .build()

        // Variant C: WPA3-Enterprise / 192-bit / WAPI builders (API 30+ / 31+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { WifiNetworkSuggestion.Builder().setSsid("${ssid}_W3E").setWpa3EnterpriseConfig(entConfig).build() }
            runCatching { WifiNetworkSuggestion.Builder().setSsid("${ssid}_WAPI_PSK").setWapiPassphrase("12345678").build() }
            runCatching { WifiNetworkSuggestion.Builder().setSsid("${ssid}_WAPI_ENT").setWapiEnterpriseConfig(entConfig).build() }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { WifiNetworkSuggestion.Builder().setSsid("${ssid}_W3E192").setWpa3Enterprise192BitModeConfig(entConfig).build() }
        }

        val sb = StringBuilder()
        sb.appendLine("Suggestion(${wpa3Sug.ssid}):")
        sb.appendLine("  appInteract=${wpa3Sug.isAppInteractionRequired}, userInteract=${wpa3Sug.isUserInteractionRequired}, owe=${oweSug.isEnhancedOpen}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            sb.appendLine("  passphrase=${wpa3Sug.passphrase?.let { "***" }}, entCfg=${wpa3Sug.enterpriseConfig != null}, passpoint=${wpa3Sug.passpointConfig != null}")
            sb.appendLine("  macRand=${wpa3Sug.macRandomizationSetting}, credShared=${wpa3Sug.isCredentialSharedWithUser}, autojoin=${wpa3Sug.isInitialAutojoinEnabled}, untrusted=${wpa3Sug.isUntrusted}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            sb.appendLine("  carrierMerged=${wpa3Sug.isCarrierMerged}, priorityGroup=${wpa3Sug.priorityGroup}, subId=${wpa3Sug.subscriptionId}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sb.appendLine("  wifiSsid=${wpa3Sug.wifiSsid}, restricted=${wpa3Sug.isRestricted}, subGroup=${wpa3Sug.subscriptionGroup}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            sb.appendLine("  wifi7=${wpa3Sug.isWifi7Enabled}")
        }
        sb.toString().trimEnd()
    }

    /**
     * Inspects all [Credential] getters and setters for Passpoint R1/R2/R3 (API 26+).
     */
    fun inspectPasspointCredentialFull(realm: String = "example.com"): String = safeCall("Credential inspection failed") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return@safeCall "Passpoint Credential requires API 26+"
        }
        val userCred = Credential().apply {
            this.realm = realm
            caCertificate = null
            clientCertificateChain = null
            clientPrivateKey = null
            userCredential = Credential.UserCredential().apply {
                username = "demo-user"
                password = "demo-password"
                eapType = 21 // EAP-TTLS
                nonEapInnerMethod = "MS-CHAPv2"
            }
        }
        val simCred = Credential().apply {
            this.realm = realm
            simCredential = Credential.SimCredential().apply {
                imsi = "310410*"
                eapType = 18 // EAP-SIM
            }
        }
        val certCred = Credential().apply {
            this.realm = realm
            certCredential = Credential.CertificateCredential().apply {
                certType = "x509v3"
                certSha256Fingerprint = ByteArray(32)
            }
        }
        "Credential(realm=${userCred.realm}): ca=${userCred.caCertificate != null}, chain=${userCred.clientCertificateChain?.size ?: 0}, key=${userCred.clientPrivateKey != null}, user=${userCred.userCredential != null}, sim=${simCred.simCredential != null}, cert=${certCred.certCredential != null}"
    }

    /** Removes [WifiNetworkSuggestion] entries via [WifiManager.removeNetworkSuggestions] (API 29+ / 33+). */
    fun removeNetworkSuggestions(ssid: String? = null, action: Int? = null): Int = safeCall(-1) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val suggestions = if (ssid.isNullOrBlank()) {
                emptyList()
            } else {
                listOf(WifiNetworkSuggestion.Builder().setSsid(ssid).build())
            }
            val wm = wifiManager ?: return@safeCall -1
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && action != null) {
                wm.removeNetworkSuggestions(suggestions, action)
            } else {
                wm.removeNetworkSuggestions(suggestions)
            }
        } else {
            -1
        }
    }

    /** Blocks the currently connected suggested network via [WifiManager.disallowCurrentSuggestedNetwork] (API 34+). */
    fun disallowCurrentSuggestedNetwork(blockingSeconds: Int = 60): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val option = BlockingOption.Builder(blockingSeconds).build()
            wifiManager?.disallowCurrentSuggestedNetwork(option)
            true
        } else {
            false
        }
    }

    /** Queries per-SSID roaming modes via [WifiManager.getPerSsidRoamingModes] (API 33+). */
    fun getPerSsidRoamingModes(onResult: (Map<String, Int>) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult(emptyMap())
            return
        }
        try {
            wifiManager?.getPerSsidRoamingModes(mainExecutor, Consumer<Map<String, Int>> { modes ->
                onResult(modes)
            }) ?: onResult(emptyMap())
        } catch (_: Throwable) {
            onResult(emptyMap())
        }
    }

    /** Sets per-SSID roaming mode via [WifiManager.setPerSsidRoamingMode] (API 33+). */
    fun setPerSsidRoamingMode(ssid: String, roamingMode: Int): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val wifiSsid = WifiSsid.fromBytes(ssid.toByteArray())
            wifiManager?.setPerSsidRoamingMode(wifiSsid, roamingMode)
            true
        } else {
            false
        }
    }

    /** Removes per-SSID roaming mode via [WifiManager.removePerSsidRoamingMode] (API 33+). */
    fun removePerSsidRoamingMode(ssid: String): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val wifiSsid = WifiSsid.fromBytes(ssid.toByteArray())
            wifiManager?.removePerSsidRoamingMode(wifiSsid)
            true
        } else {
            false
        }
    }

    // -------------------------------------------------------------------------
    // 6. Passpoint / Hotspot 2.0 & Local-Only Hotspot / SoftAP
    // -------------------------------------------------------------------------

    /** Returns Passpoint configurations via [WifiManager.getPasspointConfigurations] (API 26+). */
    @Suppress("DEPRECATION")
    fun getPasspointConfigurations(): List<String> = safeCall(emptyList()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            wifiManager?.passpointConfigurations?.mapNotNull { it.homeSp?.fqdn } ?: emptyList()
        } else {
            emptyList()
        }
    }

    /** Adds or updates a Passpoint profile via [WifiManager.addOrUpdatePasspointConfiguration] (API 26+). */
    fun addOrUpdatePasspointConfiguration(fqdn: String, friendlyName: String): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val config = buildRichPasspointConfiguration(fqdn, friendlyName, fqdn)
            wifiManager?.addOrUpdatePasspointConfiguration(config)
            true
        } else {
            false
        }
    }

    /**
     * Builds a rich [PasspointConfiguration] with [HomeSp] OIs/partners and [Credential] realm,
     * attaches it to a [WifiNetworkSuggestion] (API 30+), and returns an inspection summary.
     */
    fun suggestPasspointNetwork(
        fqdn: String,
        friendlyName: String = "DroidSample Passpoint",
        realm: String = fqdn
    ): String = safeCall("Passpoint suggestion unsupported") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@safeCall "Passpoint suggestion requires API 30+"
        }
        val config = buildRichPasspointConfiguration(fqdn, friendlyName, realm)
        val suggestion = WifiNetworkSuggestion.Builder()
            .setPasspointConfig(config)
            .setIsMetered(false)
            .setPriority(3)
            .build()
        val status = wifiManager?.addNetworkSuggestions(listOf(suggestion)) ?: -1
        "Passpoint status=$status, fqdn=${config.homeSp?.fqdn}, ois=${config.homeSp?.roamingConsortiumOis?.size ?: 0}, osu=${config.isOsuProvisioned}"
    }

    private fun buildRichPasspointConfiguration(
        fqdn: String,
        friendlyName: String,
        realm: String
    ): PasspointConfiguration {
        val homeSp = HomeSp().apply {
            this.fqdn = fqdn
            this.friendlyName = friendlyName
            roamingConsortiumOis = longArrayOf(0x506F9AL)
            matchAllOis = longArrayOf(0x00506FL)
            matchAnyOis = longArrayOf(0x001BC5L)
            otherHomePartnersList = listOf("partner.$fqdn")
        }
        val credential = Credential().apply {
            this.realm = realm
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                minimumTlsVersion = WifiEnterpriseConfig.TLS_V1_2
            }
        }
        return PasspointConfiguration().apply {
            this.homeSp = homeSp
            this.credential = credential
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setDecoratedIdentityPrefix("droidsample!")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setSubscriptionExpirationTimeInMillis(System.currentTimeMillis() + 86_400_000L * 30L)
            }
        }
    }

    /** Removes a Passpoint profile via [WifiManager.removePasspointConfiguration] (API 26+). */
    @Suppress("DEPRECATION")
    fun removePasspointConfiguration(fqdn: String): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            wifiManager?.removePasspointConfiguration(fqdn)
            true
        } else {
            false
        }
    }

    /** Flushes Passpoint ANQP cache via [WifiManager.flushPasspointAnqpCache] (API 30+). */
    fun flushPasspointAnqpCache(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wifiManager?.flushPasspointAnqpCache()
            true
        } else {
            false
        }
    }

    /** Starts a Local-Only Hotspot via [WifiManager.startLocalOnlyHotspot] (API 26+). */
    fun startLocalOnlyHotspot(onStatus: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            onStatus("LocalOnlyHotspot requires API 26+")
            return
        }
        try {
            activeHotspotReservation?.close()
            wifiManager?.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
                    activeHotspotReservation = reservation
                    onStatus("LocalOnlyHotspot started")
                }

                override fun onStopped() {
                    activeHotspotReservation = null
                    onStatus("LocalOnlyHotspot stopped")
                }

                override fun onFailed(reason: Int) {
                    onStatus("LocalOnlyHotspot failed (reason=$reason)")
                }
            }, mainHandler) ?: onStatus("WifiManager unavailable")
        } catch (t: Throwable) {
            onStatus("LocalOnlyHotspot error: ${t.message ?: t::class.simpleName}")
        }
    }

    /** Starts a Local-Only Hotspot with [SoftApConfiguration] via [WifiManager.startLocalOnlyHotspotWithConfiguration] (API 33+). */
    fun startLocalOnlyHotspotWithConfiguration(onStatus: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onStatus("startLocalOnlyHotspotWithConfiguration requires API 33+")
            return
        }
        try {
            activeHotspotReservation?.close()
            val config = SoftApConfiguration.Builder().build()
            wifiManager?.startLocalOnlyHotspotWithConfiguration(
                config,
                mainExecutor,
                object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
                        activeHotspotReservation = reservation
                        onStatus("Configured LocalOnlyHotspot started")
                    }

                    override fun onStopped() {
                        activeHotspotReservation = null
                        onStatus("Configured LocalOnlyHotspot stopped")
                    }

                    override fun onFailed(reason: Int) {
                        onStatus("Configured LocalOnlyHotspot failed (reason=$reason)")
                    }
                }
            ) ?: onStatus("WifiManager unavailable")
        } catch (t: Throwable) {
            onStatus("Configured LocalOnlyHotspot error: ${t.message ?: t::class.simpleName}")
        }
    }

    /** Validates a [SoftApConfiguration] via [WifiManager.validateSoftApConfiguration] (API 33+). */
    fun validateSoftApConfiguration(): Boolean = safeCall(false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val config = SoftApConfiguration.Builder().build()
            wifiManager?.validateSoftApConfiguration(config) == true
        } else {
            false
        }
    }

    /**
     * Builds a dual-band [SoftApConfiguration] with explicit channel preferences via
     * [SoftApConfiguration.Builder.setChannels] (API 33+), inspects its properties, and validates it.
     */
    fun buildAndInspectSoftApConfiguration(
        band24Channel: Int = 6,
        band5Channel: Int = 36
    ): String = safeCall("SoftAp inspection unsupported") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return@safeCall "SoftApConfiguration.Builder.setChannels requires API 33+"
        }
        val channels = SparseIntArray().apply {
            put(SoftApConfiguration.BAND_2GHZ, band24Channel)
            put(SoftApConfiguration.BAND_5GHZ, band5Channel)
        }
        val config = SoftApConfiguration.Builder()
            .setChannels(channels)
            .build()
        val valid = wifiManager?.validateSoftApConfiguration(config) == true
        val secLabel = when (config.securityType) {
            SoftApConfiguration.SECURITY_TYPE_OPEN -> "OPEN"
            SoftApConfiguration.SECURITY_TYPE_WPA2_PSK -> "WPA2_PSK"
            SoftApConfiguration.SECURITY_TYPE_WPA3_SAE_TRANSITION -> "WPA3_SAE_TRANSITION"
            SoftApConfiguration.SECURITY_TYPE_WPA3_SAE -> "WPA3_SAE"
            SoftApConfiguration.SECURITY_TYPE_WPA3_OWE_TRANSITION -> "WPA3_OWE_TRANSITION"
            SoftApConfiguration.SECURITY_TYPE_WPA3_OWE -> "WPA3_OWE"
            else -> "SEC(${config.securityType})"
        }
        "valid=$valid, sec=$secLabel, channels=${config.channels.size()}, hidden=${config.isHiddenSsid}, bssid=${config.bssid ?: "auto"}"
    }

    /** Releases any held locks or hotspot reservations. */
    fun releaseAll() {
        safeCall(Unit) { activeWifiLock?.takeIf { it.isHeld }?.release(); activeWifiLock = null }
        safeCall(Unit) { activeMulticastLock?.takeIf { it.isHeld }?.release(); activeMulticastLock = null }
        safeCall(Unit) { activeHotspotReservation?.close(); activeHotspotReservation = null }
        removeWifiStateChangedListener()
        unregisterScanResultsCallback()
        unregisterSubsystemRestartTrackingCallback()
        removeLocalOnlyConnectionFailureListener()
        removeSuggestionConnectionStatusListener()
        removeSuggestionUserApprovalStatusListener()
    }

    @Suppress("DEPRECATION")
    private fun buildWifiConfiguration(ssid: String, preSharedKey: String?): android.net.wifi.WifiConfiguration {
        return android.net.wifi.WifiConfiguration().apply {
            SSID = "\"$ssid\""
            if (!preSharedKey.isNullOrBlank()) {
                preSharedKey.let { this.preSharedKey = "\"$it\"" }
            }
        }
    }

    private inline fun <T> safeCall(fallback: T, block: () -> T): T {
        return try {
            block()
        } catch (_: Throwable) {
            fallback
        }
    }
}
