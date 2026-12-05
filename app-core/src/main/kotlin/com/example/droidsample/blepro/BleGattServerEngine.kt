package com.example.droidsample.blepro

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Production-grade BLE GATT Server engine hosting the custom DroidSample Telemetry Service
 * with Read, Write, and Notify (+ 0x2902 CCCD) characteristics and central subscription tracking.
 */
class BleGattServerEngine(
    private val context: Context,
) {
    private val _serverState = MutableStateFlow<BleServerState>(BleServerState.Stopped)
    val serverState: StateFlow<BleServerState> = _serverState.asStateFlow()

    private val _connectedClients = MutableStateFlow<List<BleServerClientInfo>>(emptyList())
    val connectedClients: StateFlow<List<BleServerClientInfo>> = _connectedClients.asStateFlow()

    private val _subscribedDeviceCount = MutableStateFlow(0)
    val subscribedDeviceCount: StateFlow<Int> = _subscribedDeviceCount.asStateFlow()

    private val _lastWrittenCommand = MutableStateFlow<ByteArray?>(null)
    val lastWrittenCommand: StateFlow<ByteArray?> = _lastWrittenCommand.asStateFlow()

    private val _incomingWrites = MutableSharedFlow<Pair<String, ByteArray>>(extraBufferCapacity = 64)
    val incomingWrites: SharedFlow<Pair<String, ByteArray>> = _incomingWrites.asSharedFlow()

    private val _logs = MutableStateFlow<List<BleGattLogEntry>>(emptyList())
    val logs: StateFlow<List<BleGattLogEntry>> = _logs.asStateFlow()

    @Volatile
    private var gattServer: BluetoothGattServer? = null

    @Volatile
    private var notifyCharacteristic: BluetoothGattCharacteristic? = null

    @Volatile
    private var readCharacteristicValue: ByteArray = "DroidSample-Telemetry-v1".toByteArray(Charsets.UTF_8)

    @Volatile
    private var notifyCharacteristicValue: ByteArray = ByteArray(0)

    private val subscribedDevices = ConcurrentHashMap<String, BluetoothDevice>()
    private val clientInfoMap = ConcurrentHashMap<String, BleServerClientInfo>()
    private val preparedWriteBuffers = ConcurrentHashMap<String, ByteArrayOutputStream>()

    private val serverCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            val address = device.address
            val name = safeDeviceName(device)
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    val info = BleServerClientInfo(
                        address = address,
                        name = name,
                        isSubscribedToTelemetry = subscribedDevices.containsKey(address),
                    )
                    clientInfoMap[address] = info
                    publishClients()
                    log("SERVER", "Central connected: $address (${name ?: "Unknown"})")
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    subscribedDevices.remove(address)
                    clientInfoMap.remove(address)
                    preparedWriteBuffers.remove(address)
                    publishClients()
                    log("SERVER", "Central disconnected: $address (status=$status)")
                }
            }
        }

        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _serverState.value = BleServerState.Running(service.uuid.toString())
                log("SERVER", "Telemetry service added: ${service.uuid}")
            } else {
                val msg = "Failed to add GATT service (status=$status)"
                _serverState.value = BleServerState.Error(msg, status)
                log("SERVER", msg)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic,
        ) {
            val server = gattServer ?: return
            val source = when (characteristic.uuid) {
                BleProUuids.TELEMETRY_READ_CHAR_UUID -> readCharacteristicValue
                BleProUuids.TELEMETRY_NOTIFY_CHAR_UUID -> notifyCharacteristicValue
                else -> {
                    sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_READ_NOT_PERMITTED, offset, null)
                    return
                }
            }

            if (offset < 0 || offset > source.size) {
                sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null)
                return
            }

            val slice = source.copyOfRange(offset, source.size)
            sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
            log("SERVER", "Read request from ${device.address} on ${characteristic.uuid}", slice.toHexString())
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?,
        ) {
            val server = gattServer ?: return
            val payload = value ?: ByteArray(0)

            if (characteristic.uuid != BleProUuids.TELEMETRY_WRITE_CHAR_UUID) {
                if (responseNeeded) {
                    sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_WRITE_NOT_PERMITTED, offset, null)
                }
                return
            }

            if (preparedWrite) {
                val buffer = preparedWriteBuffers.getOrPut(device.address) { ByteArrayOutputStream() }
                buffer.write(payload)
                if (responseNeeded) {
                    sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_SUCCESS, offset, payload)
                }
                return
            }

            handleIncomingWrite(device.address, payload)
            if (responseNeeded) {
                sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_SUCCESS, offset, payload)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            descriptor: BluetoothGattDescriptor,
        ) {
            val server = gattServer ?: return
            if (descriptor.uuid != BleProUuids.CCCD_UUID) {
                sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_READ_NOT_PERMITTED, offset, null)
                return
            }

            val value = if (subscribedDevices.containsKey(device.address)) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            }

            if (offset < 0 || offset > value.size) {
                sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null)
                return
            }

            val slice = value.copyOfRange(offset, value.size)
            sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?,
        ) {
            val server = gattServer ?: return
            if (descriptor.uuid != BleProUuids.CCCD_UUID) {
                if (responseNeeded) {
                    sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_WRITE_NOT_PERMITTED, offset, null)
                }
                return
            }

            val payload = value ?: ByteArray(0)
            val enableNotify = payload.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ||
                payload.contentEquals(BluetoothGattDescriptor.ENABLE_INDICATION_VALUE)
            val disableNotify = payload.contentEquals(BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)

            if (!enableNotify && !disableNotify) {
                if (responseNeeded) {
                    sendResponseSafe(
                        server,
                        device,
                        requestId,
                        BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH,
                        offset,
                        null,
                    )
                }
                return
            }

            val address = device.address
            if (enableNotify) {
                subscribedDevices[address] = device
                updateClientSubscription(address, device, subscribed = true)
                log("SERVER", "Central $address subscribed to telemetry notifications")
            } else {
                subscribedDevices.remove(address)
                updateClientSubscription(address, device, subscribed = false)
                log("SERVER", "Central $address unsubscribed from telemetry notifications")
            }

            if (responseNeeded) {
                sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_SUCCESS, offset, payload)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
            val server = gattServer ?: return
            val buffer = preparedWriteBuffers.remove(device.address)
            if (execute && buffer != null) {
                handleIncomingWrite(device.address, buffer.toByteArray())
            }
            sendResponseSafe(server, device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                clientInfoMap.computeIfPresent(device.address) { _, info ->
                    info.copy(lastNotificationSentAtMillis = System.currentTimeMillis())
                }
                publishClients()
            } else {
                log("SERVER", "Notification failed for ${device.address} (status=$status)")
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            clientInfoMap.computeIfPresent(device.address) { _, info -> info.copy(mtu = mtu) }
            publishClients()
            log("SERVER", "MTU changed for ${device.address}: $mtu")
        }

        override fun onPhyUpdate(device: BluetoothDevice, txPhy: Int, rxPhy: Int, status: Int) {
            log("SERVER", "PHY updated for ${device.address}: tx=$txPhy, rx=$rxPhy, status=$status")
        }

        override fun onPhyRead(device: BluetoothDevice, txPhy: Int, rxPhy: Int, status: Int) {
            log("SERVER", "PHY read for ${device.address}: tx=$txPhy, rx=$rxPhy, status=$status")
        }
    }

    /**
     * Opens the local [BluetoothGattServer] and registers the DroidSample Telemetry Service.
     */
    @SuppressLint("MissingPermission")
    fun startServer(): Result<Unit> {
        if (!hasConnectPermission()) {
            val reason = "Missing BLUETOOTH_CONNECT permission"
            _serverState.value = BleServerState.Unsupported(reason)
            return Result.failure(SecurityException(reason))
        }

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = manager?.adapter
        if (manager == null || adapter == null || !adapter.isEnabled) {
            val reason = "Bluetooth adapter unavailable or disabled"
            _serverState.value = BleServerState.Unsupported(reason)
            return Result.failure(IllegalStateException(reason))
        }

        stopServer()
        _serverState.value = BleServerState.Starting

        val server = try {
            manager.openGattServer(context, serverCallback)
        } catch (e: SecurityException) {
            _serverState.value = BleServerState.Error("Permission denied: ${e.message}")
            return Result.failure(e)
        }

        if (server == null) {
            val err = IllegalStateException("openGattServer returned null")
            _serverState.value = BleServerState.Error(err.message ?: "Failed to open GATT server")
            return Result.failure(err)
        }

        gattServer = server
        val service = buildTelemetryService()
        val added = try {
            server.addService(service)
        } catch (e: SecurityException) {
            stopServer()
            _serverState.value = BleServerState.Error("Permission denied: ${e.message}")
            return Result.failure(e)
        }

        if (!added) {
            stopServer()
            val err = IllegalStateException("addService returned false")
            _serverState.value = BleServerState.Error(err.message ?: "Failed to add service")
            return Result.failure(err)
        }

        log("SERVER", "Starting GATT server with service ${BleProUuids.TELEMETRY_SERVICE_UUID}")
        return Result.success(Unit)
    }

    /**
     * Stops and closes the local [BluetoothGattServer].
     */
    @SuppressLint("MissingPermission")
    fun stopServer(): Result<Unit> {
        val server = gattServer
        gattServer = null
        notifyCharacteristic = null
        subscribedDevices.clear()
        clientInfoMap.clear()
        preparedWriteBuffers.clear()
        publishClients()

        if (server != null && hasConnectPermission()) {
            try {
                server.clearServices()
                server.close()
            } catch (_: SecurityException) {
            }
        }
        _serverState.value = BleServerState.Stopped
        log("SERVER", "GATT server stopped")
        return Result.success(Unit)
    }

    /**
     * Updates the static/status payload served by the Telemetry Read characteristic.
     */
    fun updateReadCharacteristicValue(bytes: ByteArray) {
        readCharacteristicValue = bytes.copyOf()
        log("SERVER", "Updated read characteristic (${bytes.size} bytes)", bytes.toHexString())
    }

    /**
     * Broadcasts a notification payload to all subscribed centrals.
     * Returns the number of devices that accepted the notification.
     */
    @SuppressLint("MissingPermission")
    fun broadcastNotification(bytes: ByteArray): Result<Int> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val server = gattServer ?: return Result.failure(IllegalStateException("GATT server is not running"))
        val characteristic = notifyCharacteristic
            ?: return Result.failure(IllegalStateException("Notify characteristic not initialized"))

        notifyCharacteristicValue = bytes.copyOf()
        val targets = subscribedDevices.values.toList()
        if (targets.isEmpty()) {
            return Result.success(0)
        }

        var sentCount = 0
        for (device in targets) {
            val accepted = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    server.notifyCharacteristicChanged(device, characteristic, false, bytes) ==
                        BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.value = bytes
                    @Suppress("DEPRECATION")
                    server.notifyCharacteristicChanged(device, characteristic, false)
                }
            } catch (_: SecurityException) {
                false
            }
            if (accepted) {
                sentCount++
            }
        }

        log("SERVER", "Broadcasted notification to $sentCount/${targets.size} central(s)", bytes.toHexString())
        return Result.success(sentCount)
    }

    /**
     * Initiates an outgoing GATT connection from the local [BluetoothGattServer] to a remote device.
     */
    @SuppressLint("MissingPermission")
    fun connectToDevice(address: String, autoConnect: Boolean = false): Result<Unit> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val server = gattServer ?: return Result.failure(IllegalStateException("GATT server is not running"))
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val device = try {
            manager?.adapter?.getRemoteDevice(address.trim().uppercase())
        } catch (e: IllegalArgumentException) {
            return Result.failure(e)
        } ?: return Result.failure(IllegalStateException("Bluetooth adapter unavailable"))

        return try {
            val initiated = server.connect(device, autoConnect)
            log("SERVER", "Server connect(${device.address}, auto=$autoConnect) -> $initiated")
            if (initiated) Result.success(Unit) else Result.failure(IllegalStateException("connect() returned false"))
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Cancels an active or pending connection to [address] on the local [BluetoothGattServer].
     */
    @SuppressLint("MissingPermission")
    fun cancelDeviceConnection(address: String): Result<Unit> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val server = gattServer ?: return Result.failure(IllegalStateException("GATT server is not running"))
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val device = try {
            manager?.adapter?.getRemoteDevice(address.trim().uppercase())
        } catch (e: IllegalArgumentException) {
            return Result.failure(e)
        } ?: return Result.failure(IllegalStateException("Bluetooth adapter unavailable"))

        return try {
            server.cancelConnection(device)
            log("SERVER", "Cancelled server connection for ${device.address}")
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Queries [BluetoothGattServer] connection state, connected devices, and matching devices
     * (with safe fallback to [BluetoothManager] if the platform throws [UnsupportedOperationException]).
     */
    @SuppressLint("MissingPermission")
    fun queryServerConnectionSnapshot(address: String? = null): Result<String> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val server = gattServer ?: return Result.failure(IllegalStateException("GATT server is not running"))
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

        val connectedCount = try {
            server.connectedDevices.size
        } catch (_: UnsupportedOperationException) {
            manager?.getConnectedDevices(BluetoothProfile.GATT_SERVER)?.size ?: 0
        } catch (_: SecurityException) {
            0
        }

        val matchingCount = try {
            server.getDevicesMatchingConnectionStates(
                intArrayOf(BluetoothProfile.STATE_CONNECTED, BluetoothProfile.STATE_CONNECTING),
            ).size
        } catch (_: UnsupportedOperationException) {
            manager?.getDevicesMatchingConnectionStates(
                BluetoothProfile.GATT_SERVER,
                intArrayOf(BluetoothProfile.STATE_CONNECTED, BluetoothProfile.STATE_CONNECTING),
            )?.size ?: 0
        } catch (_: SecurityException) {
            0
        }

        val deviceState = if (!address.isNullOrBlank()) {
            try {
                val device = manager?.adapter?.getRemoteDevice(address.trim().uppercase())
                if (device != null) {
                    try {
                        server.getConnectionState(device)
                    } catch (_: UnsupportedOperationException) {
                        manager.getConnectionState(device, BluetoothProfile.GATT_SERVER)
                    }
                } else {
                    null
                }
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

        val summary = buildString {
            append("connected=$connectedCount, matching=$matchingCount")
            if (deviceState != null) {
                append(", state(${address?.trim()?.uppercase()})=$deviceState")
            }
        }
        log("SERVER", "Connection snapshot: $summary")
        return Result.success(summary)
    }

    /**
     * Lists the UUIDs of all services currently hosted by [BluetoothGattServer] and checks
     * whether the primary DroidSample Telemetry Service is registered.
     */
    fun listHostedServices(): List<String> {
        val server = gattServer ?: return emptyList()
        val telemetryPresent = server.getService(BleProUuids.TELEMETRY_SERVICE_UUID) != null
        val uuids = server.services.orEmpty().map { it.uuid.toString() }
        log("SERVER", "Hosted services (${uuids.size}, telemetry=$telemetryPresent): $uuids")
        return uuids
    }

    /**
     * Removes a hosted service by [serviceUuid] from the local [BluetoothGattServer].
     */
    @SuppressLint("MissingPermission")
    fun removeHostedService(serviceUuid: UUID): Result<Boolean> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val server = gattServer ?: return Result.failure(IllegalStateException("GATT server is not running"))
        val service = server.getService(serviceUuid)
            ?: return Result.failure(NoSuchElementException("Service $serviceUuid not hosted"))
        val removed = try {
            server.removeService(service)
        } catch (e: SecurityException) {
            return Result.failure(e)
        }
        log("SERVER", "removeService($serviceUuid) -> $removed")
        return Result.success(removed)
    }

    /**
     * Requests the current TX/RX PHY for a connected central device on API 26+.
     */
    @SuppressLint("MissingPermission")
    fun readClientPhy(address: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("readPhy requires API 26+"))
        }
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val server = gattServer ?: return Result.failure(IllegalStateException("GATT server is not running"))
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val device = try {
            manager?.adapter?.getRemoteDevice(address.trim().uppercase())
        } catch (e: IllegalArgumentException) {
            return Result.failure(e)
        } ?: return Result.failure(IllegalStateException("Bluetooth adapter unavailable"))

        return try {
            server.readPhy(device)
            log("SERVER", "Requested readPhy for ${device.address}")
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Requests a preferred TX/RX PHY for a connected central device on API 26+.
     */
    @SuppressLint("MissingPermission")
    fun setClientPreferredPhy(
        address: String,
        txPhy: Int = BluetoothDevice.PHY_LE_2M_MASK,
        rxPhy: Int = BluetoothDevice.PHY_LE_2M_MASK,
        phyOptions: Int = BluetoothDevice.PHY_OPTION_NO_PREFERRED,
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("setPreferredPhy requires API 26+"))
        }
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val server = gattServer ?: return Result.failure(IllegalStateException("GATT server is not running"))
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val device = try {
            manager?.adapter?.getRemoteDevice(address.trim().uppercase())
        } catch (e: IllegalArgumentException) {
            return Result.failure(e)
        } ?: return Result.failure(IllegalStateException("Bluetooth adapter unavailable"))

        return try {
            server.setPreferredPhy(device, txPhy, rxPhy, phyOptions)
            log("SERVER", "Requested setPreferredPhy(tx=$txPhy, rx=$rxPhy) for ${device.address}")
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    private fun buildTelemetryService(): BluetoothGattService {
        val service = BluetoothGattService(
            BleProUuids.TELEMETRY_SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY,
        )

        val readChar = BluetoothGattCharacteristic(
            BleProUuids.TELEMETRY_READ_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )

        val writeChar = BluetoothGattCharacteristic(
            BleProUuids.TELEMETRY_WRITE_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE,
        )

        val notifyChar = BluetoothGattCharacteristic(
            BleProUuids.TELEMETRY_NOTIFY_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )
        val cccd = BluetoothGattDescriptor(
            BleProUuids.CCCD_UUID,
            BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE,
        )
        notifyChar.addDescriptor(cccd)
        notifyCharacteristic = notifyChar

        service.addCharacteristic(readChar)
        service.addCharacteristic(writeChar)
        service.addCharacteristic(notifyChar)
        return service
    }

    private fun handleIncomingWrite(address: String, payload: ByteArray) {
        val copy = payload.copyOf()
        _lastWrittenCommand.value = copy
        _incomingWrites.tryEmit(address to copy)
        log("SERVER", "Received write from $address (${copy.size} bytes)", copy.toHexString())
    }

    @SuppressLint("MissingPermission")
    private fun sendResponseSafe(
        server: BluetoothGattServer,
        device: BluetoothDevice,
        requestId: Int,
        status: Int,
        offset: Int,
        value: ByteArray?,
    ) {
        if (!hasConnectPermission()) return
        try {
            server.sendResponse(device, requestId, status, offset, value)
        } catch (_: SecurityException) {
        }
    }

    private fun updateClientSubscription(address: String, device: BluetoothDevice, subscribed: Boolean) {
        val existing = clientInfoMap[address]
        clientInfoMap[address] = existing?.copy(isSubscribedToTelemetry = subscribed)
            ?: BleServerClientInfo(
                address = address,
                name = safeDeviceName(device),
                isSubscribedToTelemetry = subscribed,
            )
        publishClients()
    }

    private fun publishClients() {
        _connectedClients.value = clientInfoMap.values.sortedBy { it.connectedAtMillis }
        _subscribedDeviceCount.value = subscribedDevices.size
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String? {
        return if (hasConnectPermission()) {
            try {
                device.name
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }
    }

    private fun log(tag: String, message: String, payloadHex: String? = null) {
        val entry = BleGattLogEntry(tag = tag, message = message, payloadHex = payloadHex)
        _logs.update { current -> (current + entry).takeLast(MAX_LOG_ENTRIES) }
    }

    private companion object {
        const val MAX_LOG_ENTRIES = 100
    }
}
