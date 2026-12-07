package com.example.droidsample.localnet

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.MacAddress
import android.net.NetworkSpecifier
import android.net.wifi.ScanResult
import android.net.wifi.aware.AttachCallback
import android.net.wifi.aware.AwarePairingConfig
import android.net.wifi.aware.AwareResources
import android.net.wifi.aware.Characteristics
import android.net.wifi.aware.DiscoverySession
import android.net.wifi.aware.DiscoverySessionCallback
import android.net.wifi.aware.IdentityChangedListener
import android.net.wifi.aware.PeerHandle
import android.net.wifi.aware.PublishConfig
import android.net.wifi.aware.PublishDiscoverySession
import android.net.wifi.aware.ServiceDiscoveryInfo
import android.net.wifi.aware.SubscribeConfig
import android.net.wifi.aware.SubscribeDiscoverySession
import android.net.wifi.aware.WifiAwareChannelInfo
import android.net.wifi.aware.WifiAwareDataPathSecurityConfig
import android.net.wifi.aware.WifiAwareManager
import android.net.wifi.aware.WifiAwareNetworkInfo
import android.net.wifi.aware.WifiAwareNetworkSpecifier
import android.net.wifi.aware.WifiAwareSession
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Manages Wi-Fi Aware (Neighbor Awareness Networking / NAN) session attachment,
 * service publishing/subscribing, L2 message exchange, and data-path specifier creation.
 */
@RequiresApi(Build.VERSION_CODES.O)
class WifiAwareNanManager(
    context: Context
) : AutoCloseable {

    private val appContext: Context = context.applicationContext
    private val wifiAwareManager: WifiAwareManager? =
        appContext.getSystemService(Context.WIFI_AWARE_SERVICE) as? WifiAwareManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var awareSession: WifiAwareSession? = null
    private var publishSession: PublishDiscoverySession? = null
    private var subscribeSession: SubscribeDiscoverySession? = null
    private var receiverRegistered = false

    private val peerHandles = ConcurrentHashMap<Int, PeerHandle>()
    private val pendingMessages = ConcurrentHashMap<Int, CompletableDeferred<Result<Unit>>>()
    private val nextMessageId = AtomicInteger(1)

    private val _isSupported = MutableStateFlow(checkHardwareSupport())
    val isSupported: StateFlow<Boolean> = _isSupported.asStateFlow()

    private val _isAvailable = MutableStateFlow(wifiAwareManager?.isAvailable == true)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _sessionState = MutableStateFlow<WifiAwareSessionState>(
        if (_isSupported.value) WifiAwareSessionState.Idle else WifiAwareSessionState.Unavailable
    )
    val sessionState: StateFlow<WifiAwareSessionState> = _sessionState.asStateFlow()

    private val _discoveredServices =
        MutableStateFlow<List<WifiAwareDiscoveredService>>(emptyList())
    val discoveredServices: StateFlow<List<WifiAwareDiscoveredService>> =
        _discoveredServices.asStateFlow()

    private val _messages = MutableSharedFlow<WifiAwareMessage>(extraBufferCapacity = 32)
    val messages: SharedFlow<WifiAwareMessage> = _messages.asSharedFlow()

    private val _characteristicsSummary =
        MutableStateFlow<WifiAwareCharacteristicsSummary?>(null)

    /** Latest hardware [Characteristics] summary, populated via [refreshCapabilitiesAndResources]. */
    val characteristicsSummary: StateFlow<WifiAwareCharacteristicsSummary?> =
        _characteristicsSummary.asStateFlow()

    private val _availableResources =
        MutableStateFlow<WifiAwareResourcesSummary?>(null)

    /** Latest [AwareResources] availability snapshot (API 31+), populated via [refreshCapabilitiesAndResources]. */
    val availableResources: StateFlow<WifiAwareResourcesSummary?> =
        _availableResources.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<String>>(emptyList())

    /** Paired Wi-Fi Aware device aliases returned by [refreshPairedDevices] (API 34+). */
    val pairedDevices: StateFlow<List<String>> = _pairedDevices.asStateFlow()

    private val _nanEvents = MutableStateFlow<List<String>>(emptyList())

    /** Recent NAN bootstrapping, pairing, and service-lost lifecycle events. */
    val nanEvents: StateFlow<List<String>> = _nanEvents.asStateFlow()

    private val _identitySummary = MutableStateFlow<String?>(null)

    /** Latest NAN identity MAC and cluster ID reported by [IdentityChangedListener]. */
    val identitySummary: StateFlow<String?> = _identitySummary.asStateFlow()

    private val _configSummary = MutableStateFlow<String?>(null)

    /** Latest inspection summary of [PublishConfig], [SubscribeConfig], [AwarePairingConfig], or [WifiAwareDataPathSecurityConfig]. */
    val configSummary: StateFlow<String?> = _configSummary.asStateFlow()

    private val _managerStatusSummary = MutableStateFlow<String?>(null)

    /** Latest [WifiAwareManager] status summary (attached, instant comm, channel-on-datapath, opportunistic). */
    val managerStatusSummary: StateFlow<String?> = _managerStatusSummary.asStateFlow()

    private val _networkInfoSummary = MutableStateFlow<WifiAwareNetworkInfoSummary?>(null)

    /** Latest inspected [WifiAwareNetworkInfoSummary] for an active NAN data-path. */
    val networkInfoSummary: StateFlow<WifiAwareNetworkInfoSummary?> = _networkInfoSummary.asStateFlow()

    private val availabilityReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED -> {
                    val available = wifiAwareManager?.isAvailable == true
                    _isAvailable.value = available
                    if (!available) {
                        resetSessions()
                        _sessionState.value = WifiAwareSessionState.Unavailable
                    } else if (_sessionState.value is WifiAwareSessionState.Unavailable) {
                        _sessionState.value = WifiAwareSessionState.Idle
                    }
                }
                WifiAwareManager.ACTION_WIFI_AWARE_RESOURCE_CHANGED -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val res = intent.getParcelableExtra(
                            WifiAwareManager.EXTRA_AWARE_RESOURCES,
                            AwareResources::class.java
                        )
                        if (res != null) {
                            _availableResources.value = WifiAwareResourcesSummary(
                                availableDataPaths = res.availableDataPathsCount,
                                availablePublishSessions = res.availablePublishSessionsCount,
                                availableSubscribeSessions = res.availableSubscribeSessionsCount
                            )
                            appendNanEvent("Resources changed: dp=${res.availableDataPathsCount}")
                        }
                    }
                }
            }
        }
    }

    init {
        if (_isSupported.value) {
            val filter = IntentFilter(WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    addAction(WifiAwareManager.ACTION_WIFI_AWARE_RESOURCE_CHANGED)
                }
            }
            ContextCompat.registerReceiver(
                appContext,
                availabilityReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    /**
     * Checks whether the device has Wi-Fi Aware hardware support.
     */
    fun checkHardwareSupport(): Boolean {
        return wifiAwareManager != null &&
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)
    }

    /**
     * Returns true if the runtime permission required for Wi-Fi Aware is granted.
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
     * Attaches to the Wi-Fi Aware hardware and obtains a [WifiAwareSession],
     * optionally registering an [IdentityChangedListener] to track NAN MAC and cluster changes.
     */
    suspend fun attach(useIdentityListener: Boolean = true): Result<Unit> {
        val manager = wifiAwareManager ?: return unsupportedResult()
        if (!_isSupported.value || !manager.isAvailable) {
            _sessionState.value = WifiAwareSessionState.Unavailable
            return Result.failure(IllegalStateException("Wi-Fi Aware is currently unavailable"))
        }
        if (awareSession != null) {
            _sessionState.value = WifiAwareSessionState.Attached
            return Result.success(Unit)
        }

        _sessionState.value = WifiAwareSessionState.Attaching
        return suspendCancellableCoroutine { cont ->
            val attachCallback = object : AttachCallback() {
                override fun onAttached(session: WifiAwareSession) {
                    awareSession = session
                    _sessionState.value = WifiAwareSessionState.Attached
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }

                override fun onAttachFailed() {
                    awareSession = null
                    _sessionState.value =
                        WifiAwareSessionState.Error("Wi-Fi Aware attach failed")
                    if (cont.isActive) {
                        cont.resume(Result.failure(IllegalStateException("Wi-Fi Aware attach failed")))
                    }
                }

                override fun onAwareSessionTerminated() {
                    awareSession = null
                    publishSession = null
                    subscribeSession = null
                    _sessionState.value = WifiAwareSessionState.Idle
                    appendNanEvent("Wi-Fi Aware session terminated")
                }
            }
            if (useIdentityListener) {
                val identityListener = object : IdentityChangedListener() {
                    override fun onIdentityChanged(mac: ByteArray) {
                        val macHex = mac.joinToString(":") { "%02x".format(it) }
                        val summary = "Identity MAC=$macHex"
                        _identitySummary.value = summary
                        appendNanEvent(summary)
                    }

                    override fun onClusterIdChanged(clusterEventType: Int, clusterId: MacAddress) {
                        val eventLabel = when (clusterEventType) {
                            CLUSTER_CHANGE_EVENT_STARTED -> "STARTED"
                            CLUSTER_CHANGE_EVENT_JOINED -> "JOINED"
                            else -> "EVENT_$clusterEventType"
                        }
                        val summary = "Cluster $eventLabel id=$clusterId"
                        _identitySummary.value = summary
                        appendNanEvent(summary)
                    }
                }
                manager.attach(attachCallback, identityListener, mainHandler)
            } else {
                manager.attach(attachCallback, mainHandler)
            }
        }
    }

    /**
     * Publishes a Wi-Fi Aware service using the provided [PublishConfig].
     */
    @SuppressLint("MissingPermission")
    suspend fun publish(config: PublishConfig): Result<Unit> {
        val session = awareSession
            ?: return Result.failure(IllegalStateException("Wi-Fi Aware session is not attached"))
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Aware permission"))
        }

        publishSession?.close()
        publishSession = null

        return suspendCancellableCoroutine { cont ->
            session.publish(
                config,
                createDiscoveryCallback(
                    serviceName = "published",
                    onStarted = { started ->
                        publishSession = started as? PublishDiscoverySession
                        if (cont.isActive) cont.resume(Result.success(Unit))
                    },
                    onFailed = {
                        if (cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("Publish session config failed")))
                        }
                    }
                ),
                mainHandler
            )
        }
    }

    /**
     * Refreshes [characteristicsSummary] from [WifiAwareManager.getCharacteristics] (API 28+)
     * and [availableResources] from [WifiAwareManager.getAvailableAwareResources] (API 31+).
     */
    fun refreshCapabilitiesAndResources(): Result<Unit> {
        val manager = wifiAwareManager ?: return unsupportedResult()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.characteristics?.let { c ->
                    _characteristicsSummary.value = WifiAwareCharacteristicsSummary(
                        maxServiceNameLength = c.maxServiceNameLength,
                        maxServiceSpecificInfoLength = c.maxServiceSpecificInfoLength,
                        maxMatchFilterLength = c.maxMatchFilterLength,
                        supportedDataInterfaces = c.numberOfSupportedDataInterfaces,
                        supportedDataPaths = c.numberOfSupportedDataPaths,
                        supportedPublishSessions = c.numberOfSupportedPublishSessions,
                        supportedSubscribeSessions = c.numberOfSupportedSubscribeSessions,
                        supportedCipherSuites = c.supportedCipherSuites,
                        supportedPairingCipherSuites = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            c.supportedPairingCipherSuites
                        } else {
                            0
                        },
                        isPairingSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            c.isAwarePairingSupported
                        } else {
                            false
                        },
                        isInstantCommunicationModeSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            c.isInstantCommunicationModeSupported
                        } else {
                            false
                        },
                        isSuspensionSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                            c.isSuspensionSupported
                        } else {
                            false
                        }
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                manager.availableAwareResources?.let { r ->
                    _availableResources.value = WifiAwareResourcesSummary(
                        availableDataPaths = r.availableDataPathsCount,
                        availablePublishSessions = r.availablePublishSessionsCount,
                        availableSubscribeSessions = r.availableSubscribeSessionsCount
                    )
                }
            }
            val statusParts = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                statusParts += "attached=${manager.isDeviceAttached}"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                statusParts += "instantComm=${manager.isInstantCommunicationModeEnabled}"
                statusParts += "channelOnDataPath=${manager.isSetChannelOnDataPathSupported}"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                manager.isOpportunisticModeEnabled(ContextCompat.getMainExecutor(appContext)) { opp ->
                    _managerStatusSummary.value = (statusParts + "opportunistic=$opp").joinToString(" • ")
                }
            } else if (statusParts.isNotEmpty()) {
                _managerStatusSummary.value = statusParts.joinToString(" • ")
            }
            appendNanEvent("Refreshed NAN characteristics & resources")
        }
    }

    /**
     * Queries paired Wi-Fi Aware device aliases via [WifiAwareManager.getPairedDevices] on API 34+.
     */
    @SuppressLint("MissingPermission")
    suspend fun refreshPairedDevices(): Result<List<String>> {
        val manager = wifiAwareManager
            ?: return Result.failure(UnsupportedOperationException("Wi-Fi Aware unavailable"))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("getPairedDevices requires API 34+"))
        }
        return suspendCancellableCoroutine { cont ->
            runCatching {
                manager.getPairedDevices(ContextCompat.getMainExecutor(appContext)) { aliases ->
                    val list = aliases.toList()
                    _pairedDevices.value = list
                    appendNanEvent("Paired devices: ${list.size}")
                    if (cont.isActive) cont.resume(Result.success(list))
                }
            }.onFailure { err ->
                if (cont.isActive) cont.resume(Result.failure(err))
            }
        }
    }

    /**
     * Removes a single paired Wi-Fi Aware device alias via [WifiAwareManager.removePairedDevice] (API 34+).
     */
    @SuppressLint("MissingPermission")
    fun removePairedDevice(alias: String): Result<Unit> {
        val manager = wifiAwareManager
            ?: return Result.failure(UnsupportedOperationException("Wi-Fi Aware unavailable"))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("removePairedDevice requires API 34+"))
        }
        return runCatching {
            manager.removePairedDevice(alias)
            _pairedDevices.value = _pairedDevices.value.filterNot { it == alias }
            appendNanEvent("Removed paired device: $alias")
        }
    }

    /**
     * Resets all paired Wi-Fi Aware devices via [WifiAwareManager.resetPairedDevices] (API 34+).
     */
    @SuppressLint("MissingPermission")
    fun resetPairedDevices(): Result<Unit> {
        val manager = wifiAwareManager
            ?: return Result.failure(UnsupportedOperationException("Wi-Fi Aware unavailable"))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("resetPairedDevices requires API 34+"))
        }
        return runCatching {
            manager.resetPairedDevices()
            _pairedDevices.value = emptyList()
            appendNanEvent("Reset all paired NAN devices")
        }
    }

    /**
     * Returns a human-readable label for a [WifiAwareManager] data-path role constant.
     */
    fun describeDataPathRole(role: Int): String = when (role) {
        WifiAwareManager.WIFI_AWARE_DATA_PATH_ROLE_INITIATOR -> "INITIATOR"
        WifiAwareManager.WIFI_AWARE_DATA_PATH_ROLE_RESPONDER -> "RESPONDER"
        else -> "ROLE_$role"
    }
    /**
     * Builds a [WifiAwareDataPathSecurityConfig] for NAN data-path security (API 33+).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun buildDataPathSecurityConfig(
        cipherSuite: Int = Characteristics.WIFI_AWARE_CIPHER_SUITE_NCS_SK_128,
        passphrase: String? = null,
        pmk: ByteArray? = null,
        pmkId: ByteArray? = null
    ): WifiAwareDataPathSecurityConfig {
        return WifiAwareDataPathSecurityConfig.Builder(cipherSuite).apply {
            if (!passphrase.isNullOrEmpty()) {
                setPskPassphrase(passphrase)
            }
            if (pmk != null && pmk.isNotEmpty()) {
                setPmk(pmk)
            }
            if (pmkId != null && pmkId.isNotEmpty()) {
                setPmkId(pmkId)
            }
        }.build()
    }

    /**
     * Inspects a [WifiAwareDataPathSecurityConfig] and returns a human-readable summary (API 33+).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun inspectDataPathSecurityConfig(config: WifiAwareDataPathSecurityConfig): String {
        val hasPsk = !config.pskPassphrase.isNullOrEmpty()
        val hasPmk = config.pmk?.isNotEmpty() == true
        val hasPmkId = config.pmkId?.isNotEmpty() == true
        return "DataPathSec(cipher=0x${config.cipherSuite.toString(16)}, psk=$hasPsk, pmk=$hasPmk, pmkId=$hasPmkId)"
    }

    /**
     * Inspects an [AwarePairingConfig] and returns a summary of pairing flags, decoded
     * bootstrapping methods, and cipher suites (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun inspectPairingConfig(config: AwarePairingConfig): String {
        val methodsDesc = decodePairingBootstrappingMethods(config.bootstrappingMethods)
        return "Pairing(setup=${config.isPairingSetupEnabled}, verify=${config.isPairingVerificationEnabled}, " +
            "cache=${config.isPairingCacheEnabled}, methods=[$methodsDesc], " +
            "ciphers=0x${config.supportedCipherSuites.toString(16)})"
    }

    /**
     * Decodes an [AwarePairingConfig] bootstrapping bitmask into human-readable method names (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun decodePairingBootstrappingMethods(methods: Int): String {
        val labels = buildList {
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_OPPORTUNISTIC) != 0) add("Opportunistic")
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_PIN_CODE_DISPLAY) != 0) add("PinDisplay")
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_PIN_CODE_KEYPAD) != 0) add("PinKeypad")
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_PASSPHRASE_DISPLAY) != 0) add("PassDisplay")
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_PASSPHRASE_KEYPAD) != 0) add("PassKeypad")
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_QR_DISPLAY) != 0) add("QrDisplay")
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_QR_SCAN) != 0) add("QrScan")
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_NFC_READER) != 0) add("NfcReader")
            if ((methods and AwarePairingConfig.PAIRING_BOOTSTRAPPING_NFC_TAG) != 0) add("NfcTag")
        }
        return labels.ifEmpty { listOf("None") }.joinToString(", ")
    }

    /**
     * Inspects a [PublishConfig] and updates [configSummary].
     */
    fun inspectPublishConfig(config: PublishConfig): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            parts += "instantEnabled=${config.isInstantCommunicationModeEnabled}"
            parts += "instantBand=${config.instantCommunicationBand}"
            config.securityConfig?.let { parts += inspectDataPathSecurityConfig(it) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            config.pairingConfig?.let { parts += inspectPairingConfig(it) }
        }
        val summary = "PublishConfig(${parts.joinToString(", ").ifEmpty { "default" }})"
        _configSummary.value = summary
        return summary
    }

    /**
     * Inspects a [SubscribeConfig] and updates [configSummary].
     */
    fun inspectSubscribeConfig(config: SubscribeConfig): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            parts += "instantEnabled=${config.isInstantCommunicationModeEnabled}"
            parts += "instantBand=${config.instantCommunicationBand}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            config.pairingConfig?.let { parts += inspectPairingConfig(it) }
        }
        val summary = "SubscribeConfig(${parts.joinToString(", ").ifEmpty { "default" }})"
        _configSummary.value = summary
        return summary
    }

    /**
     * Extracts peer IPv6, port, transport protocol, and [WifiAwareChannelInfo] list from
     * a [WifiAwareNetworkInfo] (API 29+, channel list API 33+).
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun inspectNetworkInfo(networkInfo: WifiAwareNetworkInfo): WifiAwareNetworkInfoSummary {
        val channels = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            networkInfo.channelInfoList.map { ch ->
                WifiAwareChannelSummary(
                    frequencyMhz = ch.channelFrequencyMhz,
                    bandwidth = ch.channelBandwidth,
                    spatialStreamCount = ch.spatialStreamCount
                )
            }
        } else {
            emptyList()
        }
        val summary = WifiAwareNetworkInfoSummary(
            peerIpv6Address = networkInfo.peerIpv6Addr?.hostAddress,
            port = networkInfo.port,
            transportProtocol = networkInfo.transportProtocol,
            channels = channels
        )
        _networkInfoSummary.value = summary
        return summary
    }

    /**
     * Builds an [AwarePairingConfig] for NAN bootstrapping and pairing setup/verification (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun buildPairingConfig(
        enableSetup: Boolean = true,
        enableVerification: Boolean = true,
        enableCache: Boolean = true,
        bootstrappingMethods: Int = AwarePairingConfig.PAIRING_BOOTSTRAPPING_OPPORTUNISTIC or
            AwarePairingConfig.PAIRING_BOOTSTRAPPING_PIN_CODE_DISPLAY,
        cipherSuites: Int = Characteristics.WIFI_AWARE_CIPHER_SUITE_NCS_PK_PASN_128
    ): AwarePairingConfig {
        return AwarePairingConfig.Builder()
            .setPairingSetupEnabled(enableSetup)
            .setPairingVerificationEnabled(enableVerification)
            .setPairingCacheEnabled(enableCache)
            .setBootstrappingMethods(bootstrappingMethods)
            .setSupportedCipherSuites(cipherSuites)
            .build()
    }

    /**
     * Convenience helper to publish a service by [serviceName], optional [serviceSpecificInfo],
     * [publishType], [ttlSec], [terminateNotificationEnabled], [rangingEnabled], [matchFilter],
     * optional [instantCommBand] (API 33+), and optional [enablePairing] (API 34+).
     */
    suspend fun publishService(
        serviceName: String,
        serviceSpecificInfo: ByteArray? = null,
        instantCommBand: WifiAwareInstantBand = WifiAwareInstantBand.UNSPECIFIED,
        enablePairing: Boolean = false,
        publishType: Int = PublishConfig.PUBLISH_TYPE_UNSOLICITED,
        ttlSec: Int = 0,
        terminateNotificationEnabled: Boolean = true,
        rangingEnabled: Boolean = false,
        matchFilter: List<ByteArray> = emptyList()
    ): Result<Unit> {
        val config = PublishConfig.Builder()
            .setServiceName(serviceName)
            .setPublishType(publishType)
            .setTtlSec(ttlSec)
            .setTerminateNotificationEnabled(terminateNotificationEnabled)
            .setRangingEnabled(rangingEnabled)
            .apply {
                if (serviceSpecificInfo != null) {
                    setServiceSpecificInfo(serviceSpecificInfo)
                }
                if (matchFilter.isNotEmpty()) {
                    setMatchFilter(matchFilter)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    instantCommBand != WifiAwareInstantBand.UNSPECIFIED
                ) {
                    setInstantCommunicationModeEnabled(true, instantCommBand.toScanResultBand())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && enablePairing) {
                    setPairingConfig(buildPairingConfig())
                }
            }
            .build()
        val summary = inspectPublishConfig(config)
        appendNanEvent(summary)
        return publish(config)
    }

    /**
     * Updates the active [PublishDiscoverySession] configuration via [PublishDiscoverySession.updatePublish].
     */
    @SuppressLint("MissingPermission")
    fun updateActivePublish(
        serviceName: String,
        ttlSec: Int = 0,
        rangingEnabled: Boolean = false
    ): Result<Unit> {
        val session = publishSession
            ?: return Result.failure(IllegalStateException("No active publish session"))
        return runCatching {
            val config = PublishConfig.Builder()
                .setServiceName(serviceName)
                .setTtlSec(ttlSec)
                .setRangingEnabled(rangingEnabled)
                .build()
            session.updatePublish(config)
            appendNanEvent("Updated publish session: $serviceName (ttl=$ttlSec)")
        }
    }

    /**
     * Subscribes to a Wi-Fi Aware service using the provided [SubscribeConfig].
     */
    @SuppressLint("MissingPermission")
    suspend fun subscribe(config: SubscribeConfig, serviceLabel: String = "subscribed"): Result<Unit> {
        val session = awareSession
            ?: return Result.failure(IllegalStateException("Wi-Fi Aware session is not attached"))
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing Wi-Fi Aware permission"))
        }

        subscribeSession?.close()
        subscribeSession = null
        _discoveredServices.value = emptyList()

        return suspendCancellableCoroutine { cont ->
            session.subscribe(
                config,
                createDiscoveryCallback(
                    serviceName = serviceLabel,
                    onStarted = { started ->
                        subscribeSession = started as? SubscribeDiscoverySession
                        if (cont.isActive) cont.resume(Result.success(Unit))
                    },
                    onFailed = {
                        if (cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("Subscribe session config failed")))
                        }
                    }
                ),
                mainHandler
            )
        }
    }

    /**
     * Convenience helper to subscribe to a named Wi-Fi Aware service with optional
     * [subscribeType], [ttlSec], [terminateNotificationEnabled], [minDistanceMm], [maxDistanceMm],
     * [matchFilter], [instantCommBand] (API 33+), and [enablePairing] (API 34+).
     */
    suspend fun subscribeService(
        serviceName: String,
        instantCommBand: WifiAwareInstantBand = WifiAwareInstantBand.UNSPECIFIED,
        enablePairing: Boolean = false,
        subscribeType: Int = SubscribeConfig.SUBSCRIBE_TYPE_PASSIVE,
        ttlSec: Int = 0,
        terminateNotificationEnabled: Boolean = true,
        minDistanceMm: Int? = null,
        maxDistanceMm: Int? = null,
        matchFilter: List<ByteArray> = emptyList()
    ): Result<Unit> {
        val config = SubscribeConfig.Builder()
            .setServiceName(serviceName)
            .setSubscribeType(subscribeType)
            .setTtlSec(ttlSec)
            .setTerminateNotificationEnabled(terminateNotificationEnabled)
            .apply {
                if (matchFilter.isNotEmpty()) {
                    setMatchFilter(matchFilter)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    minDistanceMm?.let { setMinDistanceMm(it) }
                    maxDistanceMm?.let { setMaxDistanceMm(it) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    instantCommBand != WifiAwareInstantBand.UNSPECIFIED
                ) {
                    setInstantCommunicationModeEnabled(true, instantCommBand.toScanResultBand())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && enablePairing) {
                    setPairingConfig(buildPairingConfig())
                }
            }
            .build()
        val summary = inspectSubscribeConfig(config)
        appendNanEvent(summary)
        return subscribe(config, serviceLabel = serviceName)
    }

    /**
     * Updates the active [SubscribeDiscoverySession] configuration via [SubscribeDiscoverySession.updateSubscribe].
     */
    @SuppressLint("MissingPermission")
    fun updateActiveSubscribe(
        serviceName: String,
        ttlSec: Int = 0
    ): Result<Unit> {
        val session = subscribeSession
            ?: return Result.failure(IllegalStateException("No active subscribe session"))
        return runCatching {
            val config = SubscribeConfig.Builder()
                .setServiceName(serviceName)
                .setTtlSec(ttlSec)
                .build()
            session.updateSubscribe(config)
            appendNanEvent("Updated subscribe session: $serviceName (ttl=$ttlSec)")
        }
    }

    /**
     * Initiates a Wi-Fi Aware bootstrapping request to [peerId] via
     * [DiscoverySession.initiateBootstrappingRequest] (API 34+).
     */
    @SuppressLint("MissingPermission")
    fun initiateBootstrappingRequest(
        peerId: Int,
        method: Int = AwarePairingConfig.PAIRING_BOOTSTRAPPING_PIN_CODE_DISPLAY
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("initiateBootstrappingRequest requires API 34+"))
        }
        val peerHandle = peerHandles[peerId]
            ?: return Result.failure(IllegalArgumentException("Unknown Wi-Fi Aware peerId: $peerId"))
        val session: DiscoverySession = subscribeSession ?: publishSession
            ?: return Result.failure(IllegalStateException("No active publish or subscribe session"))
        return runCatching {
            session.initiateBootstrappingRequest(peerHandle, method)
            appendNanEvent("Bootstrapping requested: peer=$peerId method=$method")
        }
    }

    /**
     * Initiates a Wi-Fi Aware pairing request to [peerId] via
     * [DiscoverySession.initiatePairingRequest] (API 34+).
     */
    @SuppressLint("MissingPermission")
    fun initiatePairingRequest(
        peerId: Int,
        peerDeviceAlias: String,
        cipherSuite: Int = Characteristics.WIFI_AWARE_CIPHER_SUITE_NCS_PK_PASN_128,
        password: String? = null
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("initiatePairingRequest requires API 34+"))
        }
        val peerHandle = peerHandles[peerId]
            ?: return Result.failure(IllegalArgumentException("Unknown Wi-Fi Aware peerId: $peerId"))
        val session: DiscoverySession = subscribeSession ?: publishSession
            ?: return Result.failure(IllegalStateException("No active publish or subscribe session"))
        return runCatching {
            session.initiatePairingRequest(peerHandle, peerDeviceAlias, cipherSuite, password)
            appendNanEvent("Pairing requested: peer=$peerId alias=$peerDeviceAlias")
        }
    }

    /**
     * Accepts an incoming Wi-Fi Aware pairing request via
     * [DiscoverySession.acceptPairingRequest] (API 34+).
     */
    @SuppressLint("MissingPermission")
    fun acceptPairingRequest(
        pairingId: Int,
        peerId: Int,
        peerDeviceAlias: String,
        cipherSuite: Int = Characteristics.WIFI_AWARE_CIPHER_SUITE_NCS_PK_PASN_128,
        password: String? = null
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("acceptPairingRequest requires API 34+"))
        }
        val peerHandle = peerHandles[peerId]
            ?: return Result.failure(IllegalArgumentException("Unknown Wi-Fi Aware peerId: $peerId"))
        val session: DiscoverySession = subscribeSession ?: publishSession
            ?: return Result.failure(IllegalStateException("No active publish or subscribe session"))
        return runCatching {
            session.acceptPairingRequest(pairingId, peerHandle, peerDeviceAlias, cipherSuite, password)
            appendNanEvent("Accepted pairing req=$pairingId peer=$peerId alias=$peerDeviceAlias")
        }
    }

    /**
     * Rejects an incoming Wi-Fi Aware pairing request via
     * [DiscoverySession.rejectPairingRequest] (API 34+).
     */
    @SuppressLint("MissingPermission")
    fun rejectPairingRequest(pairingId: Int, peerId: Int): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("rejectPairingRequest requires API 34+"))
        }
        val peerHandle = peerHandles[peerId]
            ?: return Result.failure(IllegalArgumentException("Unknown Wi-Fi Aware peerId: $peerId"))
        val session: DiscoverySession = subscribeSession ?: publishSession
            ?: return Result.failure(IllegalStateException("No active publish or subscribe session"))
        return runCatching {
            session.rejectPairingRequest(pairingId, peerHandle)
            appendNanEvent("Rejected pairing req=$pairingId peer=$peerId")
        }
    }

    /**
     * Sends an L2 NAN message to [peerId] using the active discovery session.
     */
    suspend fun sendMessage(peerId: Int, message: ByteArray): Result<Unit> {
        val peerHandle = peerHandles[peerId]
            ?: return Result.failure(IllegalArgumentException("Unknown Wi-Fi Aware peerId: $peerId"))
        val session: DiscoverySession = subscribeSession ?: publishSession
            ?: return Result.failure(IllegalStateException("No active publish or subscribe session"))

        val messageId = nextMessageId.getAndIncrement()
        val deferred = CompletableDeferred<Result<Unit>>()
        pendingMessages[messageId] = deferred

        session.sendMessage(peerHandle, messageId, message)
        val result = deferred.await()
        if (result.isSuccess) {
            _messages.emit(
                WifiAwareMessage(
                    peerId = peerId,
                    payload = message,
                    isIncoming = false
                )
            )
        }
        return result
    }

    /**
     * Convenience overload to send a UTF-8 text message over NAN L2 messaging.
     */
    suspend fun sendMessage(peerId: Int, text: String): Result<Unit> =
        sendMessage(peerId, text.encodeToByteArray())

    /**
     * Builds a [NetworkSpecifier] for establishing a NAN L2/L3 data-path with [peerId]
     * via `ConnectivityManager.requestNetwork(...)`.
     */
    fun createDataPathSpecifier(
        peerId: Int,
        passphrase: String? = null,
        port: Int? = null,
        pmk: ByteArray? = null,
        transportProtocol: Int? = null,
        channelFrequencyMhz: Int? = null,
        isChannelRequired: Boolean = false,
        useSecurityConfig: Boolean = false
    ): Result<NetworkSpecifier> {
        val peerHandle = peerHandles[peerId]
            ?: return Result.failure(IllegalArgumentException("Unknown Wi-Fi Aware peerId: $peerId"))
        val session: DiscoverySession = subscribeSession ?: publishSession
            ?: return Result.failure(IllegalStateException("No active publish or subscribe session"))

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val specifier = WifiAwareNetworkSpecifier.Builder(session, peerHandle).apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && useSecurityConfig &&
                        (!passphrase.isNullOrEmpty() || (pmk != null && pmk.isNotEmpty()))
                    ) {
                        val secConfig = buildDataPathSecurityConfig(
                            passphrase = passphrase,
                            pmk = pmk
                        )
                        _configSummary.value = inspectDataPathSecurityConfig(secConfig)
                        setDataPathSecurityConfig(secConfig)
                    } else {
                        if (!passphrase.isNullOrEmpty()) {
                            setPskPassphrase(passphrase)
                        }
                        if (pmk != null && pmk.isNotEmpty()) {
                            setPmk(pmk)
                        }
                    }
                    if (port != null && port > 0) {
                        setPort(port)
                    }
                    if (transportProtocol != null && transportProtocol >= 0) {
                        setTransportProtocol(transportProtocol)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        channelFrequencyMhz != null &&
                        channelFrequencyMhz > 0 &&
                        wifiAwareManager?.isSetChannelOnDataPathSupported == true
                    ) {
                        setChannelFrequencyMhz(channelFrequencyMhz, isChannelRequired)
                    }
                }.build()
                val selfSatisfied = specifier.canBeSatisfiedBy(specifier)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val secSummary = specifier.getWifiAwareDataPathSecurityConfig()
                        ?.let { inspectDataPathSecurityConfig(it) }
                    val chReq = specifier.isChannelRequired()
                    val chFreq = specifier.channelFrequencyMhz
                    appendNanEvent(
                        "Specifier: selfSatisfied=$selfSatisfied, chReq=$chReq, freq=${chFreq}MHz, sec=${secSummary ?: "none"}"
                    )
                } else {
                    appendNanEvent("Specifier: selfSatisfied=$selfSatisfied")
                }
                specifier
            } else {
                @Suppress("DEPRECATION")
                if (!passphrase.isNullOrEmpty()) {
                    session.createNetworkSpecifierPassphrase(peerHandle, passphrase)
                } else {
                    session.createNetworkSpecifierOpen(peerHandle)
                }
            }
        }
    }

    override fun close() {
        resetSessions()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(availabilityReceiver) }
            receiverRegistered = false
        }
    }

    private fun resetSessions() {
        runCatching { publishSession?.close() }
        runCatching { subscribeSession?.close() }
        runCatching { awareSession?.close() }
        publishSession = null
        subscribeSession = null
        awareSession = null
        peerHandles.clear()
        pendingMessages.values.forEach {
            it.complete(Result.failure(IllegalStateException("Wi-Fi Aware session closed")))
        }
        pendingMessages.clear()
    }

    private fun createDiscoveryCallback(
        serviceName: String,
        onStarted: (DiscoverySession) -> Unit,
        onFailed: () -> Unit
    ): DiscoverySessionCallback = object : DiscoverySessionCallback() {
        override fun onPublishStarted(session: PublishDiscoverySession) {
            onStarted(session)
        }

        override fun onSubscribeStarted(session: SubscribeDiscoverySession) {
            onStarted(session)
        }

        override fun onSessionConfigFailed() {
            onFailed()
        }

        override fun onServiceDiscovered(
            peerHandle: PeerHandle,
            serviceSpecificInfo: ByteArray?,
            matchFilter: MutableList<ByteArray>?
        ) {
            recordDiscoveredPeer(
                serviceName = serviceName,
                peerHandle = peerHandle,
                serviceSpecificInfo = serviceSpecificInfo,
                matchFilter = matchFilter.orEmpty(),
                distanceMm = null
            )
        }

        override fun onServiceDiscovered(info: ServiceDiscoveryInfo) {
            recordDiscoveredInfo(serviceName = serviceName, info = info, distanceMm = null)
        }

        override fun onServiceDiscoveredWithinRange(
            peerHandle: PeerHandle,
            serviceSpecificInfo: ByteArray?,
            matchFilter: MutableList<ByteArray>?,
            distanceMm: Int
        ) {
            recordDiscoveredPeer(
                serviceName = serviceName,
                peerHandle = peerHandle,
                serviceSpecificInfo = serviceSpecificInfo,
                matchFilter = matchFilter.orEmpty(),
                distanceMm = distanceMm
            )
        }

        override fun onServiceDiscoveredWithinRange(
            info: ServiceDiscoveryInfo,
            distanceMm: Int
        ) {
            recordDiscoveredInfo(serviceName = serviceName, info = info, distanceMm = distanceMm)
        }

        override fun onSessionConfigUpdated() {
            appendNanEvent("Discovery session config updated")
        }

        override fun onMessageReceived(peerHandle: PeerHandle, message: ByteArray) {
            val peerId = peerHandle.hashCode()
            peerHandles[peerId] = peerHandle
            _messages.tryEmit(
                WifiAwareMessage(
                    peerId = peerId,
                    payload = message,
                    isIncoming = true
                )
            )
        }

        override fun onMessageSendSucceeded(messageId: Int) {
            pendingMessages.remove(messageId)?.complete(Result.success(Unit))
        }

        override fun onMessageSendFailed(messageId: Int) {
            pendingMessages.remove(messageId)
                ?.complete(Result.failure(IllegalStateException("NAN message $messageId send failed")))
        }

        override fun onSessionTerminated() {
            _sessionState.value = WifiAwareSessionState.Idle
            appendNanEvent("Discovery session terminated")
        }

        override fun onServiceLost(peerHandle: PeerHandle, reason: Int) {
            val peerId = peerHandle.hashCode()
            peerHandles.remove(peerId)
            _discoveredServices.value = _discoveredServices.value.filterNot { it.peerId == peerId }
            val reasonLabel = when (reason) {
                WifiAwareManager.WIFI_AWARE_DISCOVERY_LOST_REASON_PEER_NOT_VISIBLE -> "PEER_NOT_VISIBLE"
                WifiAwareManager.WIFI_AWARE_DISCOVERY_LOST_REASON_UNKNOWN -> "UNKNOWN"
                else -> "REASON_$reason"
            }
            appendNanEvent("Service lost: peer=$peerId reason=$reasonLabel")
        }

        override fun onBootstrappingSucceeded(peerHandle: PeerHandle, method: Int) {
            appendNanEvent("Bootstrapping succeeded: peer=${peerHandle.hashCode()} method=$method")
        }

        override fun onBootstrappingFailed(peerHandle: PeerHandle) {
            appendNanEvent("Bootstrapping failed: peer=${peerHandle.hashCode()}")
        }

        override fun onPairingSetupRequestReceived(peerHandle: PeerHandle, requestId: Int) {
            appendNanEvent("Pairing setup request received: peer=${peerHandle.hashCode()} req=$requestId")
        }

        override fun onPairingSetupSucceeded(peerHandle: PeerHandle, alias: String) {
            appendNanEvent("Pairing setup succeeded: peer=${peerHandle.hashCode()} alias=$alias")
        }

        override fun onPairingSetupFailed(peerHandle: PeerHandle) {
            appendNanEvent("Pairing setup failed: peer=${peerHandle.hashCode()}")
        }

        override fun onPairingVerificationSucceed(peerHandle: PeerHandle, alias: String) {
            appendNanEvent("Pairing verification succeeded: peer=${peerHandle.hashCode()} alias=$alias")
        }

        override fun onPairingVerificationFailed(peerHandle: PeerHandle) {
            appendNanEvent("Pairing verification failed: peer=${peerHandle.hashCode()}")
        }
    }

    private fun appendNanEvent(event: String) {
        _nanEvents.value = (listOf(event) + _nanEvents.value).take(20)
    }

    private fun WifiAwareInstantBand.toScanResultBand(): Int = when (this) {
        WifiAwareInstantBand.UNSPECIFIED -> ScanResult.UNSPECIFIED
        WifiAwareInstantBand.BAND_2GHZ -> ScanResult.WIFI_BAND_24_GHZ
        WifiAwareInstantBand.BAND_5GHZ -> ScanResult.WIFI_BAND_5_GHZ
        WifiAwareInstantBand.BAND_6GHZ -> ScanResult.WIFI_BAND_6_GHZ
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun recordDiscoveredInfo(
        serviceName: String,
        info: ServiceDiscoveryInfo,
        distanceMm: Int?
    ) {
        val peerHandle = info.peerHandle
        val peerId = peerHandle.hashCode()
        peerHandles[peerId] = peerHandle
        val scidHex = info.scid?.takeIf { it.isNotEmpty() }
            ?.joinToString("") { "%02x".format(it) }
        val pairedAlias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.pairedAlias
        } else {
            null
        }
        val pairingSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.pairingConfig?.let { inspectPairingConfig(it) }
        } else {
            null
        }
        val entry = WifiAwareDiscoveredService(
            serviceName = serviceName,
            peerId = peerId,
            serviceSpecificInfo = info.serviceSpecificInfo,
            matchFilter = info.matchFilters,
            distanceMm = distanceMm,
            peerCipherSuite = info.peerCipherSuite,
            scidHex = scidHex,
            pairedAlias = pairedAlias,
            pairingSummary = pairingSummary
        )
        _discoveredServices.value = (_discoveredServices.value.filterNot { it.peerId == peerId } + entry)
    }

    private fun recordDiscoveredPeer(
        serviceName: String,
        peerHandle: PeerHandle,
        serviceSpecificInfo: ByteArray?,
        matchFilter: List<ByteArray>,
        distanceMm: Int?
    ) {
        val peerId = peerHandle.hashCode()
        peerHandles[peerId] = peerHandle
        val entry = WifiAwareDiscoveredService(
            serviceName = serviceName,
            peerId = peerId,
            serviceSpecificInfo = serviceSpecificInfo,
            matchFilter = matchFilter,
            distanceMm = distanceMm
        )
        _discoveredServices.value = (_discoveredServices.value.filterNot { it.peerId == peerId } + entry)
    }

    private fun unsupportedResult(): Result<Unit> =
        Result.failure(UnsupportedOperationException("Wi-Fi Aware is not supported on this device"))
}
