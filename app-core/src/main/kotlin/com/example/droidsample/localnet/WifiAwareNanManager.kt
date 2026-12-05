package com.example.droidsample.localnet

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkSpecifier
import android.net.wifi.aware.AttachCallback
import android.net.wifi.aware.DiscoverySession
import android.net.wifi.aware.DiscoverySessionCallback
import android.net.wifi.aware.PeerHandle
import android.net.wifi.aware.PublishConfig
import android.net.wifi.aware.PublishDiscoverySession
import android.net.wifi.aware.SubscribeConfig
import android.net.wifi.aware.SubscribeDiscoverySession
import android.net.wifi.aware.WifiAwareManager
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

    private val availabilityReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED) {
                val available = wifiAwareManager?.isAvailable == true
                _isAvailable.value = available
                if (!available) {
                    resetSessions()
                    _sessionState.value = WifiAwareSessionState.Unavailable
                } else if (_sessionState.value is WifiAwareSessionState.Unavailable) {
                    _sessionState.value = WifiAwareSessionState.Idle
                }
            }
        }
    }

    init {
        if (_isSupported.value) {
            ContextCompat.registerReceiver(
                appContext,
                availabilityReceiver,
                IntentFilter(WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED),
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
     * Attaches to the Wi-Fi Aware hardware and obtains a [WifiAwareSession].
     */
    suspend fun attach(): Result<Unit> {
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
            manager.attach(
                object : AttachCallback() {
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
                },
                mainHandler
            )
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
     * Convenience helper to publish a service by [serviceName] and optional [serviceSpecificInfo].
     */
    suspend fun publishService(
        serviceName: String,
        serviceSpecificInfo: ByteArray? = null
    ): Result<Unit> {
        val config = PublishConfig.Builder()
            .setServiceName(serviceName)
            .apply {
                if (serviceSpecificInfo != null) {
                    setServiceSpecificInfo(serviceSpecificInfo)
                }
            }
            .build()
        return publish(config)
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
     * Convenience helper to subscribe to a named Wi-Fi Aware service.
     */
    suspend fun subscribeService(serviceName: String): Result<Unit> {
        val config = SubscribeConfig.Builder()
            .setServiceName(serviceName)
            .build()
        return subscribe(config, serviceLabel = serviceName)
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
        port: Int? = null
    ): Result<NetworkSpecifier> {
        val peerHandle = peerHandles[peerId]
            ?: return Result.failure(IllegalArgumentException("Unknown Wi-Fi Aware peerId: $peerId"))
        val session: DiscoverySession = subscribeSession ?: publishSession
            ?: return Result.failure(IllegalStateException("No active publish or subscribe session"))

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiAwareNetworkSpecifier.Builder(session, peerHandle).apply {
                    if (!passphrase.isNullOrEmpty()) {
                        setPskPassphrase(passphrase)
                    }
                    if (port != null && port > 0) {
                        setPort(port)
                    }
                }.build()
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
        }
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
