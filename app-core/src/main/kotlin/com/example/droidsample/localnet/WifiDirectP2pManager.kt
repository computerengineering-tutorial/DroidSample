package com.example.droidsample.localnet

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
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
                            clients = group?.clientList?.map { it.toModel() }.orEmpty()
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
        return WifiP2pPeer(
            deviceName = deviceName.orEmpty(),
            deviceAddress = deviceAddress.orEmpty(),
            primaryDeviceType = primaryDeviceType,
            isGroupOwner = isGroupOwner,
            status = mappedStatus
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
