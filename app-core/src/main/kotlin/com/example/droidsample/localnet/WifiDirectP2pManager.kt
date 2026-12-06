package com.example.droidsample.localnet

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.MacAddress
import android.net.NetworkInfo
import android.net.wifi.ScanResult
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pDirInfo
import android.net.wifi.p2p.WifiP2pDiscoveryConfig
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.WifiP2pPairingBootstrappingConfig
import android.net.wifi.p2p.WifiP2pUsdBasedLocalServiceAdvertisementConfig
import android.net.wifi.p2p.WifiP2pUsdBasedServiceDiscoveryConfig
import android.net.wifi.p2p.WifiP2pWfdInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.net.wifi.p2p.nsd.WifiP2pServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pServiceRequest
import android.net.wifi.p2p.nsd.WifiP2pUpnpServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pUpnpServiceRequest
import android.net.wifi.p2p.nsd.WifiP2pUsdBasedServiceConfig
import android.net.wifi.p2p.nsd.WifiP2pUsdBasedServiceResponse
import android.os.Build
import android.os.Looper
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.util.function.Consumer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.coroutines.resume

/**
 * Manages Wi-Fi Direct (P2P) peer discovery, group formation, connection lifecycle,
 * and coroutine-based TCP socket text/file exchange between Group Owner and Client.
 */
class WifiDirectP2pManager(
    private val context: Context,
    private val scope: CoroutineScope
) : AutoCloseable {

    private val appContext: Context = context.applicationContext
    private val wifiP2pManager: WifiP2pManager? =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager

    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    private val _isP2pSupported = MutableStateFlow(checkHardwareSupport())
    val isP2pSupported: StateFlow<Boolean> = _isP2pSupported.asStateFlow()

    private val _isP2pEnabled = MutableStateFlow(false)
    val isP2pEnabled: StateFlow<Boolean> = _isP2pEnabled.asStateFlow()

    private val _peers = MutableStateFlow<List<WifiP2pPeer>>(emptyList())
    val peers: StateFlow<List<WifiP2pPeer>> = _peers.asStateFlow()

    private val _connectionState = MutableStateFlow<WifiP2pConnectionState>(
        if (_isP2pSupported.value) WifiP2pConnectionState.Idle else WifiP2pConnectionState.Unavailable
    )
    val connectionState: StateFlow<WifiP2pConnectionState> = _connectionState.asStateFlow()

    private val _messages = MutableSharedFlow<WifiP2pMessage>(extraBufferCapacity = 32)
    val messages: SharedFlow<WifiP2pMessage> = _messages.asSharedFlow()

    private val _serviceEvents = MutableStateFlow<List<String>>(emptyList())
    val serviceEvents: StateFlow<List<String>> = _serviceEvents.asStateFlow()

    private val _wfdSummary = MutableStateFlow<WifiP2pWfdSummary?>(null)

    /** Latest Wi-Fi Display (WFD / Miracast R2) configuration summary set via [setWfdInfo]. */
    val wfdSummary: StateFlow<WifiP2pWfdSummary?> = _wfdSummary.asStateFlow()

    private var activeLocalService: WifiP2pServiceInfo? = null
    private var activeServiceRequest: WifiP2pServiceRequest? = null
    private var registeredWifiP2pListener: Any? = null
    private var cachedDirInfo: Any? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED
                    )
                    val enabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    _isP2pEnabled.value = enabled
                    if (!enabled && _connectionState.value !is WifiP2pConnectionState.Unavailable) {
                        _connectionState.value = WifiP2pConnectionState.Idle
                        _peers.value = emptyList()
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    requestPeersInternal()
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    requestConnectionAndGroupInfo()
                }
            }
        }
    }

    init {
        if (_isP2pSupported.value && wifiP2pManager != null) {
            channel = wifiP2pManager.initialize(appContext, Looper.getMainLooper()) {
                _connectionState.value = WifiP2pConnectionState.Error("Wi-Fi P2P channel disconnected")
            }
            registerReceiver()
        }
    }

    /**
     * Checks whether the device supports Wi-Fi Direct hardware.
     */
    private fun checkHardwareSupport(): Boolean {
        return wifiP2pManager != null &&
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
    }

    /**
     * Returns true if the runtime permission required for Wi-Fi Direct operations is granted.
     */
    fun hasRequiredPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }
        return ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * Initiates Wi-Fi Direct peer discovery.
     */
    @SuppressLint("MissingPermission")
    suspend fun discoverPeers(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            val err = SecurityException("Missing Wi-Fi Direct permission")
            _connectionState.value = WifiP2pConnectionState.Error(err.message ?: "Missing permission")
            return Result.failure(err)
        }

        _connectionState.value = WifiP2pConnectionState.Discovering
        return awaitP2pAction("discoverPeers") { listener ->
            manager.discoverPeers(ch, listener)
        }.onFailure { error ->
            _connectionState.value = WifiP2pConnectionState.Error(
                message = error.message ?: "Peer discovery failed"
            )
        }
    }

    /**
     * Connects to a discovered Wi-Fi Direct peer using [WifiP2pConfig.Builder] (API 29+)
     * with [operatingBand], [ipProvisioningMode] (API 33+), and optional
     * [WifiP2pPairingBootstrappingConfig] passphrase (API 36+).
     */
    @SuppressLint("MissingPermission")
    suspend fun connectToPeerWithConfig(
        deviceAddress: String,
        operatingBand: WifiP2pOperatingBand = WifiP2pOperatingBand.AUTO,
        ipProvisioningMode: WifiP2pIpProvisioningMode = WifiP2pIpProvisioningMode.IPV4_DHCP,
        bootstrappingPassphrase: String? = null,
        enablePersistentMode: Boolean = false,
        operatingFrequencyMhz: Int = 0
    ): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            val err = SecurityException("Missing Wi-Fi Direct permission")
            _connectionState.value = WifiP2pConnectionState.Error(err.message ?: "Missing permission")
            return Result.failure(err)
        }

        val config = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mac = runCatching { MacAddress.fromString(deviceAddress) }.getOrElse {
                return Result.failure(IllegalArgumentException("Invalid MAC address: $deviceAddress", it))
            }
            val roundTripMac = MacAddress.fromBytes(mac.toByteArray())
            if (roundTripMac == MacAddress.BROADCAST_ADDRESS ||
                roundTripMac.addressType == MacAddress.TYPE_BROADCAST
            ) {
                return Result.failure(IllegalArgumentException("Cannot connect to broadcast MAC address"))
            }
            WifiP2pConfig.Builder()
                .setDeviceAddress(roundTripMac)
                .setGroupOperatingBand(operatingBand.toPlatformBand())
                .apply {
                    if (operatingFrequencyMhz > 0) {
                        setGroupOperatingFrequency(operatingFrequencyMhz)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        enablePersistentMode(enablePersistentMode)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        setGroupClientIpProvisioningMode(ipProvisioningMode.toPlatformMode())
                    }
                    if (Build.VERSION.SDK_INT >= 36 && !bootstrappingPassphrase.isNullOrBlank()) {
                        setPairingBootstrappingConfig(
                            WifiP2pPairingBootstrappingConfig(
                                WifiP2pPairingBootstrappingConfig.PAIRING_BOOTSTRAPPING_METHOD_DISPLAY_PASSPHRASE,
                                bootstrappingPassphrase.trim()
                            )
                        )
                    }
                }
                .build()
        } else {
            WifiP2pConfig().apply { this.deviceAddress = deviceAddress }
        }
        appendServiceEvent(inspectP2pConfig(config))

        _connectionState.value = WifiP2pConnectionState.Connecting(deviceAddress)
        return awaitP2pAction("connectToPeerWithConfig") { listener ->
            manager.connect(ch, config, listener)
        }.onFailure { error ->
            _connectionState.value = WifiP2pConnectionState.Error(
                message = error.message ?: "Connection to $deviceAddress failed"
            )
        }
    }

    /**
     * Inspects a [WifiP2pConfig] and returns a summary of its address, band, provisioning,
     * and R2 bootstrapping fields.
     */
    fun inspectP2pConfig(config: WifiP2pConfig): String {
        val parts = mutableListOf(
            "addr=${config.deviceAddress}",
            "goIntent=${config.groupOwnerIntent}"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            parts += "band=${config.groupOwnerBand}"
            parts += "netId=${config.networkId}"
            config.networkName?.let { parts += "ssid=$it" }
            if (!config.passphrase.isNullOrEmpty()) parts += "hasPass=true"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            parts += "ipMode=${config.groupClientIpProvisioningMode}"
            parts += "authFromPeer=${config.isAuthorizeConnectionFromPeerEnabled}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            parts += "goVer=${config.groupOwnerVersion}"
            parts += "pcc=${config.pccModeConnectionType}"
            parts += "boot=${config.pairingBootstrappingConfig != null}"
        }
        return "P2pConfig(${parts.joinToString(", ")})"
    }

    /**
     * Parses a 6-byte MAC address using [MacAddress.fromBytes] (API 28+) and reports
     * its address type, OUI string ([MacAddress.toOuiString]), local-assignment bit
     * ([MacAddress.isLocallyAssigned]), and on API 30+ its link-local IPv6 address
     * ([MacAddress.getLinkLocalIpv6FromEui48Mac]) and mask match ([MacAddress.matches]).
     */
    fun inspectMacAddress(rawBytes: ByteArray): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Result.failure(UnsupportedOperationException("MacAddress.fromBytes requires API 28+"))
        }
        return runCatching {
            val mac = MacAddress.fromBytes(rawBytes)
            val isBroadcast = mac == MacAddress.BROADCAST_ADDRESS ||
                mac.addressType == MacAddress.TYPE_BROADCAST
            val typeLabel = when (mac.addressType) {
                MacAddress.TYPE_UNICAST -> "UNICAST"
                MacAddress.TYPE_MULTICAST -> "MULTICAST"
                MacAddress.TYPE_BROADCAST -> "BROADCAST"
                else -> "UNKNOWN"
            }
            val oui = mac.toOuiString()
            val local = mac.isLocallyAssigned
            val rDetails = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val llv6 = mac.getLinkLocalIpv6FromEui48Mac()?.hostAddress ?: "none"
                val selfMatch = mac.matches(mac, MacAddress.BROADCAST_ADDRESS)
                " llv6=$llv6 matchesExact=$selfMatch"
            } else {
                ""
            }
            "MAC=$mac oui=$oui type=$typeLabel local=$local broadcast=$isBroadcast$rDetails"
        }
    }

    /**
     * Connects to a discovered Wi-Fi Direct peer by MAC address.
     */
    @SuppressLint("MissingPermission")
    suspend fun connectToPeer(deviceAddress: String): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            val err = SecurityException("Missing Wi-Fi Direct permission")
            _connectionState.value = WifiP2pConnectionState.Error(err.message ?: "Missing permission")
            return Result.failure(err)
        }

        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
        }
        _connectionState.value = WifiP2pConnectionState.Connecting(deviceAddress)
        return awaitP2pAction("connectToPeer") { listener ->
            manager.connect(ch, config, listener)
        }.onFailure { error ->
            _connectionState.value = WifiP2pConnectionState.Error(
                message = error.message ?: "Connection to $deviceAddress failed"
            )
        }
    }

    /**
     * Creates an autonomous Wi-Fi Direct group with this device as Group Owner.
     */
    @SuppressLint("MissingPermission")
    suspend fun createGroup(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Direct permission"))
        }

        return awaitP2pAction("createGroup") { listener ->
            manager.createGroup(ch, listener)
        }.onFailure { error ->
            _connectionState.value = WifiP2pConnectionState.Error(
                message = error.message ?: "Failed to create Wi-Fi Direct group"
            )
        }
    }

    /**
     * Removes the current Wi-Fi Direct group and stops any active TCP server.
     */
    suspend fun removeGroup(): Result<Unit> {
        stopTcpServer()
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()

        return awaitP2pAction("removeGroup") { listener ->
            manager.removeGroup(ch, listener)
        }.onSuccess {
            _connectionState.value = WifiP2pConnectionState.Idle
        }
    }

    /**
     * Stops ongoing Wi-Fi Direct peer discovery.
     */
    suspend fun stopPeerDiscovery(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return awaitP2pAction("stopPeerDiscovery") { listener ->
            manager.stopPeerDiscovery(ch, listener)
        }.onSuccess {
            if (_connectionState.value is WifiP2pConnectionState.Discovering) {
                _connectionState.value = WifiP2pConnectionState.Idle
            }
        }
    }

    /**
     * Cancels any ongoing Wi-Fi Direct peer connection attempt.
     */
    suspend fun cancelConnect(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return awaitP2pAction("cancelConnect") { listener ->
            manager.cancelConnect(ch, listener)
        }.onSuccess {
            if (_connectionState.value is WifiP2pConnectionState.Connecting) {
                _connectionState.value = WifiP2pConnectionState.Idle
            }
        }
    }

    /**
     * Discovers Wi-Fi Direct peers on social channels (1, 6, 11) on API 33+.
     */
    @SuppressLint("MissingPermission")
    suspend fun discoverPeersOnSocialChannels(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Direct permission"))
        }
        _connectionState.value = WifiP2pConnectionState.Discovering
        return awaitP2pAction("discoverPeersOnSocialChannels") { listener ->
            manager.discoverPeersOnSocialChannels(ch, listener)
        }
    }

    /**
     * Discovers Wi-Fi Direct peers on a specific frequency in MHz on API 33+.
     */
    @SuppressLint("MissingPermission")
    suspend fun discoverPeersOnSpecificFrequency(frequencyMhz: Int): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Direct permission"))
        }
        _connectionState.value = WifiP2pConnectionState.Discovering
        return awaitP2pAction("discoverPeersOnSpecificFrequency") { listener ->
            manager.discoverPeersOnSpecificFrequency(ch, frequencyMhz, listener)
        }
    }

    /**
     * Starts listening for Wi-Fi Direct peers on API 33+.
     */
    @SuppressLint("MissingPermission")
    suspend fun startListening(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Direct permission"))
        }
        return awaitP2pAction("startListening") { listener ->
            manager.startListening(ch, listener)
        }
    }

    /**
     * Stops listening for Wi-Fi Direct peers on API 33+.
     */
    suspend fun stopListening(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return awaitP2pAction("stopListening") { listener ->
            manager.stopListening(ch, listener)
        }
    }

    /**
     * Starts Wi-Fi Direct peer discovery using [WifiP2pDiscoveryConfig] on API 35+.
     */
    @SuppressLint("MissingPermission")
    suspend fun startPeerDiscovery(
        scanType: Int = WifiP2pManager.WIFI_P2P_SCAN_SOCIAL,
        frequencyMhz: Int = 0
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("Requires API 35+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Direct permission"))
        }
        val builder = WifiP2pDiscoveryConfig.Builder(scanType)
        if (scanType == WifiP2pManager.WIFI_P2P_SCAN_SINGLE_FREQ && frequencyMhz > 0) {
            builder.setFrequencyMhz(frequencyMhz)
        }
        val config = builder.build()
        appendServiceEvent("DiscoveryConfig: scanType=${config.getScanType()}, freq=${config.getFrequencyMhz()}MHz")
        _connectionState.value = WifiP2pConnectionState.Discovering
        return awaitP2pAction("startPeerDiscovery") { listener ->
            manager.startPeerDiscovery(ch, config, listener)
        }
    }

    /**
     * Queries the current Wi-Fi Direct listen state on API 34+.
     */
    suspend fun getListenState(): Result<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        val manager = wifiP2pManager ?: return Result.failure(UnsupportedOperationException("P2P unavailable"))
        val ch = channel ?: return Result.failure(UnsupportedOperationException("Channel unavailable"))
        return suspendCancellableCoroutine { cont ->
            try {
                manager.getListenState(ch, appContext.mainExecutor, Consumer { state ->
                    appendServiceEvent("Listen state: $state")
                    if (cont.isActive) cont.resume(Result.success(state))
                })
            } catch (t: Throwable) {
                if (cont.isActive) cont.resume(Result.failure(t))
            }
        }
    }

    /**
     * Requests the local [WifiP2pDevice] info on API 29+.
     */
    @SuppressLint("MissingPermission")
    suspend fun requestDeviceInfo(): Result<WifiP2pPeer?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("Requires API 29+"))
        }
        val manager = wifiP2pManager ?: return Result.failure(UnsupportedOperationException("P2P unavailable"))
        val ch = channel ?: return Result.failure(UnsupportedOperationException("Channel unavailable"))
        return suspendCancellableCoroutine { cont ->
            try {
                manager.requestDeviceInfo(ch) { device ->
                    val model = device?.toModel()
                    appendServiceEvent("Local device: ${model?.deviceName ?: "null"} (${model?.deviceAddress ?: "n/a"})")
                    if (cont.isActive) cont.resume(Result.success(model))
                }
            } catch (t: Throwable) {
                if (cont.isActive) cont.resume(Result.failure(t))
            }
        }
    }

    /**
     * Requests the current Wi-Fi Direct discovery state on API 29+.
     */
    suspend fun requestDiscoveryState(): Result<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("Requires API 29+"))
        }
        val manager = wifiP2pManager ?: return Result.failure(UnsupportedOperationException("P2P unavailable"))
        val ch = channel ?: return Result.failure(UnsupportedOperationException("Channel unavailable"))
        return suspendCancellableCoroutine { cont ->
            try {
                manager.requestDiscoveryState(ch) { state ->
                    appendServiceEvent("Discovery state: $state")
                    if (cont.isActive) cont.resume(Result.success(state))
                }
            } catch (t: Throwable) {
                if (cont.isActive) cont.resume(Result.failure(t))
            }
        }
    }

    /**
     * Requests the current Wi-Fi Direct [NetworkInfo] on API 29+.
     */
    @Suppress("DEPRECATION")
    suspend fun requestNetworkInfo(): Result<NetworkInfo?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("Requires API 29+"))
        }
        val manager = wifiP2pManager ?: return Result.failure(UnsupportedOperationException("P2P unavailable"))
        val ch = channel ?: return Result.failure(UnsupportedOperationException("Channel unavailable"))
        return suspendCancellableCoroutine { cont ->
            try {
                manager.requestNetworkInfo(ch) { info ->
                    appendServiceEvent("NetworkInfo: ${info?.state} / ${info?.detailedState}")
                    if (cont.isActive) cont.resume(Result.success(info))
                }
            } catch (t: Throwable) {
                if (cont.isActive) cont.resume(Result.failure(t))
            }
        }
    }

    /**
     * Requests the current Wi-Fi Direct enabled state on API 29+.
     */
    suspend fun requestP2pState(): Result<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("Requires API 29+"))
        }
        val manager = wifiP2pManager ?: return Result.failure(UnsupportedOperationException("P2P unavailable"))
        val ch = channel ?: return Result.failure(UnsupportedOperationException("Channel unavailable"))
        return suspendCancellableCoroutine { cont ->
            try {
                manager.requestP2pState(ch) { state ->
                    appendServiceEvent("P2P state: $state")
                    if (cont.isActive) cont.resume(Result.success(state))
                }
            } catch (t: Throwable) {
                if (cont.isActive) cont.resume(Result.failure(t))
            }
        }
    }

    /**
     * Requests Wi-Fi Direct Device Identity Resolution (DIR) info on API 36+.
     */
    @SuppressLint("MissingPermission")
    suspend fun requestDirInfo(): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return Result.failure(UnsupportedOperationException("Requires API 36+"))
        }
        val manager = wifiP2pManager ?: return Result.failure(UnsupportedOperationException("P2P unavailable"))
        val ch = channel ?: return Result.failure(UnsupportedOperationException("Channel unavailable"))
        return requestDirInfoApi36(manager, ch)
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    @SuppressLint("MissingPermission")
    private suspend fun requestDirInfoApi36(
        manager: WifiP2pManager,
        ch: WifiP2pManager.Channel
    ): Result<String> = suspendCancellableCoroutine { cont ->
        try {
            manager.requestDirInfo(
                ch,
                appContext.mainExecutor,
                object : OutcomeReceiver<WifiP2pDirInfo, Exception> {
                    override fun onResult(result: WifiP2pDirInfo) {
                        cachedDirInfo = result
                        val summary = "DIR mac=${result.macAddress}, tag=${result.dirTag.size}B, nonce=${result.getNonce().size}B"
                        appendServiceEvent("DIR info: $summary")
                        if (cont.isActive) cont.resume(Result.success(summary))
                    }

                    override fun onError(error: Exception) {
                        if (cont.isActive) cont.resume(Result.failure(error))
                    }
                }
            )
        } catch (t: Throwable) {
            if (cont.isActive) cont.resume(Result.failure(t))
        }
    }

    /**
     * Validates Wi-Fi Direct Device Identity Resolution (DIR) info on API 36+.
     */
    @SuppressLint("MissingPermission")
    suspend fun validateDirInfo(macAddress: String = "02:00:00:00:00:00"): Result<Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return Result.failure(UnsupportedOperationException("Requires API 36+"))
        }
        val manager = wifiP2pManager ?: return Result.failure(UnsupportedOperationException("P2P unavailable"))
        val ch = channel ?: return Result.failure(UnsupportedOperationException("Channel unavailable"))
        return validateDirInfoApi36(manager, ch, macAddress)
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    @SuppressLint("MissingPermission")
    private suspend fun validateDirInfoApi36(
        manager: WifiP2pManager,
        ch: WifiP2pManager.Channel,
        macAddress: String
    ): Result<Boolean> = suspendCancellableCoroutine { cont ->
        try {
            val dirInfo = (cachedDirInfo as? WifiP2pDirInfo) ?: WifiP2pDirInfo(
                MacAddress.fromString(macAddress),
                ByteArray(8),
                ByteArray(8)
            )
            manager.validateDirInfo(
                ch,
                dirInfo,
                appContext.mainExecutor,
                object : OutcomeReceiver<Boolean, Exception> {
                    override fun onResult(result: Boolean) {
                        appendServiceEvent("DIR valid: $result")
                        if (cont.isActive) cont.resume(Result.success(result))
                    }

                    override fun onError(error: Exception) {
                        if (cont.isActive) cont.resume(Result.failure(error))
                    }
                }
            )
        } catch (t: Throwable) {
            if (cont.isActive) cont.resume(Result.failure(t))
        }
    }

    /**
     * Returns whether channel-constrained peer discovery is supported (API 33+).
     */
    fun isChannelConstrainedDiscoverySupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching { wifiP2pManager?.isChannelConstrainedDiscoverySupported ?: false }
            .getOrDefault(false)
    }

    /**
     * Returns whether removing individual group clients is supported (API 33+).
     */
    fun isGroupClientRemovalSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching { wifiP2pManager?.isGroupClientRemovalSupported ?: false }
            .getOrDefault(false)
    }

    /**
     * Returns whether setting vendor-specific information elements is supported (API 33+).
     */
    fun isSetVendorElementsSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching { wifiP2pManager?.isSetVendorElementsSupported ?: false }
            .getOrDefault(false)
    }

    /**
     * Returns the maximum allowed vendor elements length in bytes (API 33+).
     */
    fun getP2pMaxAllowedVendorElementsLengthBytes(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return 0
        return runCatching { WifiP2pManager.getP2pMaxAllowedVendorElementsLengthBytes() }
            .getOrDefault(0)
    }

    /**
     * Returns whether Group Owner IPv6 link-local address is provided (API 34+).
     */
    fun isGroupOwnerIPv6LinkLocalAddressProvided(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return runCatching { wifiP2pManager?.isGroupOwnerIPv6LinkLocalAddressProvided ?: false }
            .getOrDefault(false)
    }

    /**
     * Returns whether Wi-Fi Direct PCC (P2P Client Concurrency) mode is supported (API 36+).
     */
    fun isPccModeSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        return runCatching { wifiP2pManager?.isPccModeSupported ?: false }
            .getOrDefault(false)
    }

    /**
     * Returns whether Wi-Fi Direct R2 is supported (API 36+).
     */
    fun isWiFiDirectR2Supported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        return runCatching { wifiP2pManager?.isWiFiDirectR2Supported ?: false }
            .getOrDefault(false)
    }

    /**
     * Sets vendor-specific information elements on P2P frames (API 33+).
     */
    suspend fun setVendorElements(
        vendorElements: List<ScanResult.InformationElement> = emptyList()
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return awaitP2pAction("setVendorElements") { listener ->
            manager.setVendorElements(ch, vendorElements, listener)
        }
    }

    /**
     * Registers a local DNS-SD or UPnP service for Wi-Fi Direct service discovery.
     */
    @SuppressLint("MissingPermission")
    suspend fun addLocalService(
        instanceName: String = "DroidSampleP2P",
        serviceType: String = "_droidsample._tcp",
        txtMap: Map<String, String> = mapOf("role" to "peer")
    ): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val info = runCatching {
            WifiP2pDnsSdServiceInfo.newInstance(instanceName, serviceType, txtMap)
        }.getOrElse { return Result.failure(it) }
        activeLocalService = info
        return awaitP2pAction("addLocalService") { listener ->
            manager.addLocalService(ch, info, listener)
        }
    }

    /**
     * Removes the previously added local Wi-Fi Direct service.
     */
    suspend fun removeLocalService(serviceInfo: WifiP2pServiceInfo? = activeLocalService): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val target = serviceInfo ?: WifiP2pUpnpServiceInfo.newInstance(
            "6859dede-8574-59ab-9332-123456789012",
            "urn:schemas-upnp-org:device:MediaRenderer:1",
            emptyList()
        )
        return awaitP2pAction("removeLocalService") { listener ->
            manager.removeLocalService(ch, target, listener)
        }.onSuccess {
            if (target === activeLocalService) activeLocalService = null
        }
    }

    /**
     * Clears all registered local Wi-Fi Direct services.
     */
    suspend fun clearLocalServices(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return awaitP2pAction("clearLocalServices") { listener ->
            manager.clearLocalServices(ch, listener)
        }.onSuccess {
            activeLocalService = null
        }
    }

    /**
     * Adds a Wi-Fi Direct service discovery request.
     */
    suspend fun addServiceRequest(
        serviceType: String? = null,
        instanceName: String? = null
    ): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val request = runCatching {
            when {
                !instanceName.isNullOrBlank() && !serviceType.isNullOrBlank() ->
                    WifiP2pDnsSdServiceRequest.newInstance(instanceName, serviceType)
                !serviceType.isNullOrBlank() ->
                    WifiP2pDnsSdServiceRequest.newInstance(serviceType)
                else ->
                    WifiP2pDnsSdServiceRequest.newInstance()
            }
        }.getOrElse { return Result.failure(it) }
        activeServiceRequest = request
        return awaitP2pAction("addServiceRequest") { listener ->
            manager.addServiceRequest(ch, request, listener)
        }
    }

    /**
     * Adds a USD-based Wi-Fi Direct service discovery request on API 36+.
     */
    suspend fun addUsdServiceRequest(
        serviceName: String = "_droidsample_usd._tcp",
        protocolType: Int = WifiP2pUsdBasedServiceConfig.SERVICE_PROTOCOL_TYPE_BONJOUR,
        serviceSpecificInfo: ByteArray? = null
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return Result.failure(UnsupportedOperationException("Requires API 36+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val usdConfig = WifiP2pUsdBasedServiceConfig.Builder(serviceName)
            .setServiceProtocolType(protocolType)
            .apply {
                if (serviceSpecificInfo != null && serviceSpecificInfo.isNotEmpty()) {
                    setServiceSpecificInfo(serviceSpecificInfo)
                }
            }
            .build()
        val request = WifiP2pServiceRequest(usdConfig)
        val roundTrip = request.wifiP2pUsdBasedServiceConfig
        appendServiceEvent(
            "USD SvcReq: ${roundTrip?.serviceName ?: serviceName} proto=${roundTrip?.serviceProtocolType}"
        )
        activeServiceRequest = request
        return awaitP2pAction("addUsdServiceRequest") { listener ->
            manager.addServiceRequest(ch, request, listener)
        }
    }

    /**
     * Removes a Wi-Fi Direct service discovery request.
     */
    suspend fun removeServiceRequest(
        serviceRequest: WifiP2pServiceRequest? = activeServiceRequest
    ): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val target = serviceRequest ?: WifiP2pUpnpServiceRequest.newInstance()
        return awaitP2pAction("removeServiceRequest") { listener ->
            manager.removeServiceRequest(ch, target, listener)
        }.onSuccess {
            if (target === activeServiceRequest) activeServiceRequest = null
        }
    }

    /**
     * Clears all pending Wi-Fi Direct service discovery requests.
     */
    suspend fun clearServiceRequests(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return awaitP2pAction("clearServiceRequests") { listener ->
            manager.clearServiceRequests(ch, listener)
        }.onSuccess {
            activeServiceRequest = null
        }
    }

    /**
     * Initiates Wi-Fi Direct service discovery for registered service requests.
     */
    @SuppressLint("MissingPermission")
    suspend fun discoverServices(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Direct permission"))
        }
        return awaitP2pAction("discoverServices") { listener ->
            manager.discoverServices(ch, listener)
        }
    }

    /**
     * Registers a generic Wi-Fi Direct service response listener, including USD-based responses on API 36+.
     */
    fun setServiceResponseListener(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return runCatching {
            val listener = object : WifiP2pManager.ServiceResponseListener {
                override fun onServiceAvailable(
                    protocolType: Int,
                    responseData: ByteArray,
                    srcDevice: WifiP2pDevice
                ) {
                    appendServiceEvent(
                        "Service resp proto=$protocolType len=${responseData.size} from ${srcDevice.deviceAddress}"
                    )
                }

                override fun onUsdBasedServiceAvailable(
                    srcDevice: WifiP2pDevice,
                    response: WifiP2pUsdBasedServiceResponse
                ) {
                    val ssiLen = response.serviceSpecificInfo?.size ?: 0
                    appendServiceEvent(
                        "USD resp proto=${response.serviceProtocolType} ssi=${ssiLen}B from ${srcDevice.deviceAddress}"
                    )
                }
            }
            manager.setServiceResponseListener(ch, listener)
            appendServiceEvent("ServiceResponseListener attached")
        }
    }

    /**
     * Registers DNS-SD service and TXT record response listeners.
     */
    fun setDnsSdResponseListeners(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return runCatching {
            manager.setDnsSdResponseListeners(
                ch,
                { instanceName, registrationType, srcDevice ->
                    appendServiceEvent(
                        "DNS-SD: $instanceName ($registrationType) @ ${srcDevice.deviceAddress}"
                    )
                },
                { fullDomainName, txtRecordMap, srcDevice ->
                    appendServiceEvent(
                        "DNS-SD TXT: $fullDomainName keys=${txtRecordMap.keys} @ ${srcDevice.deviceAddress}"
                    )
                }
            )
            appendServiceEvent("DnsSdResponseListeners attached")
        }
    }

    /**
     * Registers a UPnP service response listener.
     */
    fun setUpnpServiceResponseListener(): Result<Unit> {
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return runCatching {
            manager.setUpnpServiceResponseListener(ch) { uniqueServiceNames, srcDevice ->
                appendServiceEvent(
                    "UPnP: ${uniqueServiceNames.joinToString()} @ ${srcDevice.deviceAddress}"
                )
            }
            appendServiceEvent("UpnpServiceResponseListener attached")
        }
    }

    /**
     * Discovers USD-based Wi-Fi Direct services on API 36+.
     */
    @SuppressLint("MissingPermission")
    suspend fun discoverUsdBasedServices(
        frequenciesMhz: IntArray? = null,
        band: Int = -1
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return Result.failure(UnsupportedOperationException("Requires API 36+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Direct permission"))
        }
        val config = WifiP2pUsdBasedServiceDiscoveryConfig.Builder().apply {
            if (band >= 0) {
                setBand(band)
            }
            if (frequenciesMhz != null && frequenciesMhz.isNotEmpty()) {
                setFrequenciesMhz(frequenciesMhz)
            }
        }.build()
        appendServiceEvent(
            "USD DiscoveryConfig: band=${config.getBand()}, freqs=${config.getFrequenciesMhz()?.joinToString() ?: "any"}"
        )
        return awaitP2pAction("discoverUsdBasedServices") { listener ->
            manager.discoverUsdBasedServices(ch, config, listener)
        }
    }

    /**
     * Starts USD-based local service advertisement on API 36+.
     */
    @SuppressLint("MissingPermission")
    suspend fun startUsdBasedLocalServiceAdvertisement(
        serviceName: String = "_droidsample_usd._tcp",
        frequencyMhz: Int = 2437,
        protocolType: Int = WifiP2pUsdBasedServiceConfig.SERVICE_PROTOCOL_TYPE_BONJOUR,
        serviceSpecificInfo: ByteArray? = "droidsample-usd".encodeToByteArray()
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return Result.failure(UnsupportedOperationException("Requires API 36+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val maxSsi = WifiP2pUsdBasedServiceConfig.getMaxAllowedServiceSpecificInfoLength()
        val usdConfig = WifiP2pUsdBasedServiceConfig.Builder(serviceName)
            .setServiceProtocolType(protocolType)
            .apply {
                if (serviceSpecificInfo != null && serviceSpecificInfo.isNotEmpty()) {
                    setServiceSpecificInfo(serviceSpecificInfo.take(maxSsi).toByteArray())
                }
            }
            .build()
        val serviceInfo = WifiP2pServiceInfo(usdConfig)
        val roundTrip = serviceInfo.wifiP2pUsdBasedServiceConfig
        appendServiceEvent(
            "USD Adv: ${roundTrip?.serviceName ?: serviceName} proto=${roundTrip?.serviceProtocolType} " +
                "ssi=${roundTrip?.serviceSpecificInfo?.size ?: 0}B (max=$maxSsi)"
        )
        val advConfig = WifiP2pUsdBasedLocalServiceAdvertisementConfig.Builder()
            .setFrequencyMhz(frequencyMhz)
            .build()
        appendServiceEvent("USD AdvConfig: freq=${advConfig.getFrequencyMhz()}MHz")
        return awaitP2pAction("startUsdBasedLocalServiceAdvertisement") { listener ->
            manager.startUsdBasedLocalServiceAdvertisement(ch, serviceInfo, advConfig, listener)
        }
    }

    /**
     * Removes a connected client by MAC address from the current group on API 33+.
     */
    suspend fun removeClient(macAddress: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val mac = runCatching { MacAddress.fromString(macAddress) }
            .getOrElse { return Result.failure(it) }
        return awaitP2pAction("removeClient") { listener ->
            manager.removeClient(ch, mac, listener)
        }
    }

    /**
     * Attaches an external connection approver for a peer MAC address on API 33+.
     */
    fun addExternalApprover(macAddress: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        return runCatching {
            val mac = MacAddress.fromString(macAddress)
            manager.addExternalApprover(ch, mac, createExternalApproverListener())
            appendServiceEvent("External approver added for $macAddress")
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun createExternalApproverListener(): WifiP2pManager.ExternalApproverRequestListener =
        object : WifiP2pManager.ExternalApproverRequestListener {
            override fun onAttached(deviceAddress: MacAddress) {
                appendServiceEvent("Approver attached: $deviceAddress")
            }

            override fun onDetached(deviceAddress: MacAddress, reason: Int) {
                appendServiceEvent("Approver detached: $deviceAddress reason=$reason")
            }

            override fun onConnectionRequested(
                requestType: Int,
                config: WifiP2pConfig,
                device: WifiP2pDevice
            ) {
                appendServiceEvent(
                    "Conn request type=$requestType from ${device.deviceAddress} • ${inspectP2pConfig(config)}"
                )
            }

            override fun onPinGenerated(deviceAddress: MacAddress, pin: String) {
                appendServiceEvent("PIN generated for $deviceAddress: $pin")
            }
        }

    /**
     * Removes an external connection approver for a peer MAC address on API 33+.
     */
    suspend fun removeExternalApprover(macAddress: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val mac = runCatching { MacAddress.fromString(macAddress) }
            .getOrElse { return Result.failure(it) }
        return awaitP2pAction("removeExternalApprover") { listener ->
            manager.removeExternalApprover(ch, mac, listener)
        }
    }

    /**
     * Sets the connection request decision for an externally approved peer on API 33+.
     */
    suspend fun setConnectionRequestResult(
        macAddress: String,
        status: Int = WifiP2pManager.CONNECTION_REQUEST_ACCEPT,
        pin: String? = null
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val mac = runCatching { MacAddress.fromString(macAddress) }
            .getOrElse { return Result.failure(it) }
        return awaitP2pAction("setConnectionRequestResult") { listener ->
            if (pin != null) {
                manager.setConnectionRequestResult(ch, mac, status, pin, listener)
            } else {
                manager.setConnectionRequestResult(ch, mac, status, listener)
            }
        }
    }

    /**
     * Configures Wi-Fi Display (WFD) info on API 34+, including device type, content protection,
     * and coupled-sink capabilities, and decodes the resulting [WifiP2pWfdInfo.getDeviceInfo] flags.
     */
    suspend fun setWfdInfo(
        enabled: Boolean,
        deviceType: Int = WifiP2pWfdInfo.DEVICE_TYPE_WFD_SOURCE,
        controlPort: Int = DEFAULT_PORT,
        maxThroughput: Int = 50,
        contentProtectionSupported: Boolean = false,
        coupledSinkAtSource: Boolean = false,
        coupledSinkAtSink: Boolean = false
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        val ch = channel ?: return unavailableResult()
        val wfdInfo = WifiP2pWfdInfo().apply {
            isEnabled = enabled
            setDeviceType(deviceType)
            setR2DeviceType(deviceType)
            this.controlPort = controlPort
            this.maxThroughput = maxThroughput
            isSessionAvailable = enabled
            isContentProtectionSupported = contentProtectionSupported
            setCoupledSinkSupportAtSource(coupledSinkAtSource)
            setCoupledSinkSupportAtSink(coupledSinkAtSink)
        }
        val decoded = decodeWfdDeviceInfo(wfdInfo.deviceInfo, wfdInfo.deviceType)
        _wfdSummary.value = WifiP2pWfdSummary(
            isEnabled = wfdInfo.isEnabled,
            deviceInfo = wfdInfo.deviceInfo,
            r2DeviceInfo = wfdInfo.r2DeviceInfo,
            deviceType = wfdInfo.deviceType,
            r2DeviceType = wfdInfo.r2DeviceType,
            isR2Supported = wfdInfo.isR2Supported,
            controlPort = wfdInfo.controlPort,
            maxThroughput = wfdInfo.maxThroughput,
            isSessionAvailable = wfdInfo.isSessionAvailable,
            isContentProtectionSupported = wfdInfo.isContentProtectionSupported,
            isCoupledSinkSupportedAtSink = wfdInfo.isCoupledSinkSupportedAtSink,
            isCoupledSinkSupportedAtSource = wfdInfo.isCoupledSinkSupportedAtSource,
            decodedCapabilities = decoded
        )
        return awaitP2pAction("setWfdInfo") { listener ->
            manager.setWfdInfo(ch, wfdInfo, listener)
        }
    }

    /**
     * Decodes a [WifiP2pWfdInfo] `deviceInfo` bitmask and `deviceType` into a human-readable
     * summary of device role, preferred connectivity, and capability flags (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun decodeWfdDeviceInfo(deviceInfo: Int, deviceType: Int): String {
        val maskedType = deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_DEVICE_TYPE_MASK
        val typeLabel = when (deviceType) {
            WifiP2pWfdInfo.DEVICE_TYPE_WFD_SOURCE -> "SOURCE"
            WifiP2pWfdInfo.DEVICE_TYPE_PRIMARY_SINK -> "PRIMARY_SINK"
            WifiP2pWfdInfo.DEVICE_TYPE_SECONDARY_SINK -> "SECONDARY_SINK"
            WifiP2pWfdInfo.DEVICE_TYPE_SOURCE_OR_PRIMARY_SINK -> "SOURCE_OR_PRIMARY_SINK"
            else -> "TYPE($maskedType)"
        }
        val connectivityBit = deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_PREFERRED_CONNECTIVITY_MASK
        val connectivityLabel = if (connectivityBit != 0) {
            "TDLS(${WifiP2pWfdInfo.PREFERRED_CONNECTIVITY_TDLS})"
        } else {
            "P2P(${WifiP2pWfdInfo.PREFERRED_CONNECTIVITY_P2P})"
        }
        val flags = buildList {
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_SESSION_AVAILABLE_MASK) != 0) add("SessionAvail")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_COUPLED_SINK_SUPPORT_AT_SOURCE) != 0) add("CoupledSrc")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_COUPLED_SINK_SUPPORT_AT_SINK) != 0) add("CoupledSink")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_CONTENT_PROTECTION_SUPPORT) != 0) add("HDCP")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_TIME_SYNCHRONIZATION_SUPPORT) != 0) add("TimeSync")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_AUDIO_UNSUPPORTED_AT_PRIMARY_SINK) != 0) add("NoAudioAtPrimarySink")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_AUDIO_ONLY_SUPPORT_AT_SOURCE) != 0) add("AudioOnlyAtSource")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_TDLS_PERSISTENT_GROUP) != 0) add("TdlsPersistent")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_TDLS_PERSISTENT_GROUP_REINVOKE) != 0) add("TdlsReinvoke")
            if ((deviceInfo and WifiP2pWfdInfo.DEVICE_INFO_WFD_SERVICE_DISCOVERY_SUPPORT) != 0) add("WfdServiceDisc")
        }
        return "$typeLabel | Conn=$connectivityLabel | Flags=${flags.ifEmpty { listOf("None") }.joinToString(",")}"
    }

    /**
     * Registers a [WifiP2pManager.WifiP2pListener] for direct P2P callbacks on API 35+.
     */
    @SuppressLint("MissingPermission")
    fun registerWifiP2pListener(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("Requires API 35+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        return registerWifiP2pListenerApi35(manager)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    @SuppressLint("MissingPermission")
    private fun registerWifiP2pListenerApi35(manager: WifiP2pManager): Result<Unit> = runCatching {
        if (registeredWifiP2pListener != null) {
            return@runCatching
        }
        val listener = object : WifiP2pManager.WifiP2pListener {
            override fun onP2pStateChanged(state: Int) {
                appendServiceEvent("Listener: P2P state=$state")
            }

            override fun onDiscoveryStateChanged(state: Int) {
                appendServiceEvent("Listener: discovery state=$state")
            }

            override fun onListenStateChanged(state: Int) {
                appendServiceEvent("Listener: listen state=$state")
            }

            override fun onPeerListChanged(peers: WifiP2pDeviceList) {
                val mapped = peers.deviceList.map { it.toModel() }
                val firstLookup = mapped.firstOrNull()?.deviceAddress?.let { peers.get(it) }
                _peers.value = mapped
                appendServiceEvent("Listener: peers=${mapped.size}, first=${firstLookup?.deviceName ?: "none"}")
            }

            override fun onGroupCreated(info: WifiP2pInfo, group: WifiP2pGroup) {
                appendServiceEvent(
                    "Listener: group created ${group.networkName} iface=${group.getInterface()} owner=${group.getOwner()?.deviceName}"
                )
            }

            override fun onGroupRemoved() {
                appendServiceEvent("Listener: group removed")
            }
        }
        manager.registerWifiP2pListener(appContext.mainExecutor, listener)
        registeredWifiP2pListener = listener
        appendServiceEvent("WifiP2pListener registered")
    }

    /**
     * Unregisters the active [WifiP2pManager.WifiP2pListener] on API 35+.
     */
    fun unregisterWifiP2pListener(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("Requires API 35+"))
        }
        val manager = wifiP2pManager ?: return unavailableResult()
        return unregisterWifiP2pListenerApi35(manager)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun unregisterWifiP2pListenerApi35(manager: WifiP2pManager): Result<Unit> = runCatching {
        val listener = registeredWifiP2pListener as? WifiP2pManager.WifiP2pListener
            ?: return@runCatching
        manager.unregisterWifiP2pListener(listener)
        registeredWifiP2pListener = null
        appendServiceEvent("WifiP2pListener unregistered")
    }

    private fun appendServiceEvent(entry: String) {
        _serviceEvents.value = (listOf(entry) + _serviceEvents.value).take(25)
    }

    /**
     * Starts a coroutine-based TCP server on the Group Owner to receive text and file messages.
     * Received files are written into [receiveDir].
     */
    fun startGroupOwnerServer(
        port: Int = DEFAULT_PORT,
        receiveDir: File = appContext.cacheDir
    ) {
        if (serverJob?.isActive == true) return
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                val server = ServerSocket(port).also { serverSocket = it }
                while (isActive && !server.isClosed) {
                    val client = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch {
                        handleIncomingClient(client, receiveDir)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _connectionState.value = WifiP2pConnectionState.Error(
                    message = "TCP server error: ${e.message}"
                )
            }
        }
    }

    /**
     * Stops the Group Owner TCP server if running.
     */
    fun stopTcpServer() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    /**
     * Sends a UTF-8 text message to [hostAddress]:[port] over a TCP socket.
     */
    suspend fun sendTextMessage(
        hostAddress: String,
        message: String,
        port: Int = DEFAULT_PORT,
        timeoutMs: Int = SOCKET_TIMEOUT_MS
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(hostAddress, port), timeoutMs)
                DataOutputStream(BufferedOutputStream(socket.getOutputStream())).use { out ->
                    out.writeByte(FRAME_TYPE_TEXT.toInt())
                    out.writeUTF(message)
                    out.flush()
                }
            }
            _messages.emit(
                WifiP2pMessage(
                    senderAddress = "local",
                    content = message,
                    isFile = false,
                    byteCount = message.encodeToByteArray().size.toLong(),
                    isIncoming = false
                )
            )
        }
    }

    /**
     * Streams a file to [hostAddress]:[port] over a TCP socket.
     */
    suspend fun sendFile(
        hostAddress: String,
        file: File,
        port: Int = DEFAULT_PORT,
        timeoutMs: Int = SOCKET_TIMEOUT_MS
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) {
            return@withContext Result.failure(IllegalArgumentException("File does not exist: ${file.path}"))
        }
        FileInputStream(file).use { input ->
            sendStream(
                hostAddress = hostAddress,
                fileName = file.name,
                byteCount = file.length(),
                inputStream = input,
                port = port,
                timeoutMs = timeoutMs
            )
        }
    }

    /**
     * Streams arbitrary [InputStream] content as a named file to [hostAddress]:[port].
     */
    suspend fun sendStream(
        hostAddress: String,
        fileName: String,
        byteCount: Long,
        inputStream: InputStream,
        port: Int = DEFAULT_PORT,
        timeoutMs: Int = SOCKET_TIMEOUT_MS
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(hostAddress, port), timeoutMs)
                DataOutputStream(BufferedOutputStream(socket.getOutputStream())).use { out ->
                    out.writeByte(FRAME_TYPE_FILE.toInt())
                    out.writeUTF(fileName)
                    out.writeLong(byteCount)
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val read = inputStream.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }
            _messages.emit(
                WifiP2pMessage(
                    senderAddress = "local",
                    content = "Sent file: $fileName",
                    isFile = true,
                    fileName = fileName,
                    byteCount = byteCount,
                    isIncoming = false
                )
            )
        }
    }

    override fun close() {
        stopTcpServer()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            unregisterWifiP2pListener()
        }
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching { channel?.close() }
        }
        channel = null
    }

    private suspend fun handleIncomingClient(client: Socket, receiveDir: File) {
        val remoteAddress = client.inetAddress?.hostAddress ?: "unknown"
        runCatching {
            client.use { socket ->
                DataInputStream(BufferedInputStream(socket.getInputStream())).use { input ->
                    when (input.readByte()) {
                        FRAME_TYPE_TEXT -> {
                            val text = input.readUTF()
                            _messages.emit(
                                WifiP2pMessage(
                                    senderAddress = remoteAddress,
                                    content = text,
                                    isFile = false,
                                    byteCount = text.encodeToByteArray().size.toLong(),
                                    isIncoming = true
                                )
                            )
                        }

                        FRAME_TYPE_FILE -> {
                            val rawName = input.readUTF()
                            val safeName = File(rawName).name.ifBlank { "p2p_received_${System.currentTimeMillis()}" }
                            val totalBytes = input.readLong().coerceAtLeast(0L)
                            val targetFile = File(receiveDir, safeName)
                            FileOutputStream(targetFile).use { fileOut ->
                                val buffer = ByteArray(BUFFER_SIZE)
                                var remaining = totalBytes
                                while (remaining > 0L) {
                                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                                    val read = input.read(buffer, 0, toRead)
                                    if (read <= 0) break
                                    fileOut.write(buffer, 0, read)
                                    remaining -= read
                                }
                                fileOut.flush()
                            }
                            _messages.emit(
                                WifiP2pMessage(
                                    senderAddress = remoteAddress,
                                    content = targetFile.absolutePath,
                                    isFile = true,
                                    fileName = safeName,
                                    byteCount = totalBytes,
                                    isIncoming = true
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun registerReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    @SuppressLint("MissingPermission")
    private fun requestPeersInternal() {
        val manager = wifiP2pManager ?: return
        val ch = channel ?: return
        if (!hasRequiredPermission()) return

        manager.requestPeers(ch) { peerList ->
            _peers.value = peerList.deviceList.map { it.toModel() }
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestConnectionAndGroupInfo() {
        val manager = wifiP2pManager ?: return
        val ch = channel ?: return

        manager.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
            if (info == null || !info.groupFormed) {
                if (_connectionState.value is WifiP2pConnectionState.Connected) {
                    _connectionState.value = WifiP2pConnectionState.Idle
                }
                return@requestConnectionInfo
            }

            if (hasRequiredPermission()) {
                manager.requestGroupInfo(ch) { group: WifiP2pGroup? ->
                    _connectionState.value = WifiP2pConnectionState.Connected(
                        WifiP2pGroupState(
                            isGroupFormed = true,
                            isGroupOwner = info.isGroupOwner,
                            groupOwnerAddress = info.groupOwnerAddress?.hostAddress,
                            networkName = group?.networkName,
                            passphrase = group?.passphrase,
                            clients = group?.clientList?.map { it.toModel() }.orEmpty(),
                            frequencyMhz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                group?.frequency
                            } else {
                                null
                            },
                            groupOwnerBssid = if (Build.VERSION.SDK_INT >= 36) {
                                group?.groupOwnerBssid?.toString()
                            } else {
                                null
                            },
                            securityType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                group?.securityType
                            } else {
                                null
                            }
                        )
                    )
                }
            } else {
                _connectionState.value = WifiP2pConnectionState.Connected(
                    WifiP2pGroupState(
                        isGroupFormed = true,
                        isGroupOwner = info.isGroupOwner,
                        groupOwnerAddress = info.groupOwnerAddress?.hostAddress
                    )
                )
            }
        }
    }

    private suspend fun awaitP2pAction(
        operation: String,
        block: (WifiP2pManager.ActionListener) -> Unit
    ): Result<Unit> = suspendCancellableCoroutine { cont ->
        try {
            block(object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }

                override fun onFailure(reason: Int) {
                    if (cont.isActive) {
                        val label = when (reason) {
                            WifiP2pManager.P2P_UNSUPPORTED -> "P2P unsupported"
                            WifiP2pManager.BUSY -> "Framework busy"
                            else -> "Internal error ($reason)"
                        }
                        cont.resume(Result.failure(IllegalStateException("$operation failed: $label")))
                    }
                }
            })
        } catch (t: Throwable) {
            if (cont.isActive) {
                cont.resume(Result.failure(t))
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun WifiP2pOperatingBand.toPlatformBand(): Int = when (this) {
        WifiP2pOperatingBand.AUTO -> WifiP2pConfig.GROUP_OWNER_BAND_AUTO
        WifiP2pOperatingBand.BAND_2GHZ -> WifiP2pConfig.GROUP_OWNER_BAND_2GHZ
        WifiP2pOperatingBand.BAND_5GHZ -> WifiP2pConfig.GROUP_OWNER_BAND_5GHZ
        WifiP2pOperatingBand.BAND_6GHZ -> WifiP2pConfig.GROUP_OWNER_BAND_6GHZ
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun WifiP2pIpProvisioningMode.toPlatformMode(): Int = when (this) {
        WifiP2pIpProvisioningMode.IPV4_DHCP -> WifiP2pConfig.GROUP_CLIENT_IP_PROVISIONING_MODE_IPV4_DHCP
        WifiP2pIpProvisioningMode.IPV6_LINK_LOCAL -> WifiP2pConfig.GROUP_CLIENT_IP_PROVISIONING_MODE_IPV6_LINK_LOCAL
    }

    private fun unavailableResult(): Result<Unit> =
        Result.failure(UnsupportedOperationException("Wi-Fi Direct is not supported on this device"))

    private fun WifiP2pDevice.toModel(): WifiP2pPeer {
        val mappedStatus = when (status) {
            WifiP2pDevice.CONNECTED -> WifiP2pDeviceStatus.CONNECTED
            WifiP2pDevice.INVITED -> WifiP2pDeviceStatus.INVITED
            WifiP2pDevice.FAILED -> WifiP2pDeviceStatus.FAILED
            WifiP2pDevice.AVAILABLE -> WifiP2pDeviceStatus.AVAILABLE
            WifiP2pDevice.UNAVAILABLE -> WifiP2pDeviceStatus.UNAVAILABLE
            else -> WifiP2pDeviceStatus.UNKNOWN
        }
        val wpsSummary = "PBC=${wpsPbcSupported()}, Disp=${wpsDisplaySupported()}, " +
            "Keypad=${wpsKeypadSupported()}, SvcDisc=${isServiceDiscoveryCapable}"
        val bootstrappingSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val methods = buildList {
                if (isOpportunisticBootstrappingMethodSupported) add("Opp")
                if (isPassphraseDisplayBootstrappingMethodSupported) add("PassDisp")
                if (isPassphraseKeypadBootstrappingMethodSupported) add("PassKey")
                if (isPinCodeDisplayBootstrappingMethodSupported) add("PinDisp")
                if (isPinCodeKeypadBootstrappingMethodSupported) add("PinKey")
            }
            methods.takeIf { it.isNotEmpty() }?.joinToString(", ")
        } else {
            null
        }
        val resolvedIp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            ipAddress?.hostAddress
        } else {
            null
        }
        val wfdText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            getWfdInfo()?.takeIf { it.isEnabled }?.let { wfd ->
                "WFD(${decodeWfdDeviceInfo(wfd.deviceInfo, wfd.deviceType)}, port=${wfd.controlPort}, max=${wfd.maxThroughput}Mbps)"
            }
        } else {
            getWfdInfo()?.takeIf { it.isEnabled }?.let { wfd ->
                "WFD(type=${wfd.deviceType}, port=${wfd.controlPort}, max=${wfd.maxThroughput}Mbps)"
            }
        }
        val vendorIeSuffix = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val copy = WifiP2pDevice(this).apply { update(this@toModel) }
            val count = copy.getVendorElements().size
            if (count > 0) " | VendorIEs=$count" else ""
        } else {
            ""
        }
        return WifiP2pPeer(
            deviceName = deviceName.orEmpty(),
            deviceAddress = deviceAddress.orEmpty(),
            primaryDeviceType = primaryDeviceType,
            secondaryDeviceType = secondaryDeviceType,
            isGroupOwner = isGroupOwner,
            status = mappedStatus,
            wpsSummary = wpsSummary + vendorIeSuffix,
            bootstrappingSummary = bootstrappingSummary,
            ipAddress = resolvedIp,
            wfdSummary = wfdText
        )
    }

    companion object {
        const val DEFAULT_PORT = 8988
        private const val SOCKET_TIMEOUT_MS = 10_000
        private const val BUFFER_SIZE = 8192
        private const val FRAME_TYPE_TEXT: Byte = 0x01
        private const val FRAME_TYPE_FILE: Byte = 0x02
    }
}
