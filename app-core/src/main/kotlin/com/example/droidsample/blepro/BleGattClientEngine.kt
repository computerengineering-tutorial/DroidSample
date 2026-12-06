package com.example.droidsample.blepro

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Production-grade BLE GATT Client engine with sequential operation queuing,
 * full [BluetoothGattCallback] coverage, and API 24–36 compatibility.
 */
class BleGattClientEngine(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operationMutex = Mutex()

    private val _connectionState = MutableStateFlow<BleConnectionState>(BleConnectionState.Disconnected())
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _services = MutableStateFlow<List<BleGattServiceNode>>(emptyList())
    val services: StateFlow<List<BleGattServiceNode>> = _services.asStateFlow()

    private val _logs = MutableStateFlow<List<BleGattLogEntry>>(emptyList())
    val logs: StateFlow<List<BleGattLogEntry>> = _logs.asStateFlow()

    private val _incomingNotifications = MutableSharedFlow<BleNotificationEvent>(extraBufferCapacity = 64)
    val incomingNotifications: SharedFlow<BleNotificationEvent> = _incomingNotifications.asSharedFlow()

    private val _isReliableWriteActive = MutableStateFlow(false)
    val isReliableWriteActive: StateFlow<Boolean> = _isReliableWriteActive.asStateFlow()

    @Volatile
    private var bluetoothGatt: BluetoothGatt? = null

    @Volatile
    private var currentMtu: Int = DEFAULT_MTU

    @Volatile
    private var currentRssi: Int? = null

    @Volatile
    private var currentTxPhy: BlePhy? = null

    @Volatile
    private var currentRxPhy: BlePhy? = null

    private val notifyingCharacteristics = ConcurrentHashMap.newKeySet<String>()
    private val characteristicValues = ConcurrentHashMap<String, ByteArray>()
    private val descriptorValues = ConcurrentHashMap<String, ByteArray>()

    @Volatile
    private var pendingConnectDeferred: CompletableDeferred<Result<Unit>>? = null

    @Volatile
    private var pendingOperation: PendingGattOperation? = null

    private sealed class PendingGattOperation {
        data class DiscoverServices(val deferred: CompletableDeferred<Result<List<BleGattServiceNode>>>) :
            PendingGattOperation()

        data class ReadCharacteristic(
            val uuid: UUID,
            val deferred: CompletableDeferred<Result<ByteArray>>,
        ) : PendingGattOperation()

        data class WriteCharacteristic(
            val uuid: UUID,
            val deferred: CompletableDeferred<Result<Unit>>,
        ) : PendingGattOperation()

        data class ReadDescriptor(
            val uuid: UUID,
            val deferred: CompletableDeferred<Result<ByteArray>>,
        ) : PendingGattOperation()

        data class WriteDescriptor(
            val uuid: UUID,
            val deferred: CompletableDeferred<Result<Unit>>,
        ) : PendingGattOperation()

        data class ExecuteReliableWrite(val deferred: CompletableDeferred<Result<Unit>>) :
            PendingGattOperation()

        data class RequestMtu(val deferred: CompletableDeferred<Result<Int>>) : PendingGattOperation()

        data class ReadRssi(val deferred: CompletableDeferred<Result<Int>>) : PendingGattOperation()

        data class UpdatePhy(val deferred: CompletableDeferred<Result<Pair<BlePhy, BlePhy>>>) :
            PendingGattOperation()
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val device = gatt.device
            val address = device.address
            val name = safeDeviceName(device)

            if (status != BluetoothGatt.GATT_SUCCESS) {
                log("CLIENT", "Connection state error (status=$status, newState=$newState) for $address")
                cleanupGattAfterDisconnect(gatt)
                val errorMessage = "GATT error status=$status"
                _connectionState.value = BleConnectionState.Disconnected(reason = errorMessage, statusCode = status)
                pendingConnectDeferred?.complete(Result.failure(IllegalStateException(errorMessage)))
                pendingConnectDeferred = null
                failPendingOperation(IllegalStateException("Disconnected with status=$status"))
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    log("CLIENT", "Connected to $address (${name ?: "Unknown"})")
                    currentMtu = DEFAULT_MTU
                    _connectionState.value = BleConnectionState.Connected(
                        deviceAddress = address,
                        deviceName = name,
                        mtu = currentMtu,
                        rssi = currentRssi,
                        txPhy = currentTxPhy,
                        rxPhy = currentRxPhy,
                    )
                    pendingConnectDeferred?.complete(Result.success(Unit))
                    pendingConnectDeferred = null
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    log("CLIENT", "Disconnected from $address")
                    cleanupGattAfterDisconnect(gatt)
                    _connectionState.value = BleConnectionState.Disconnected(reason = "Disconnected", statusCode = status)
                    pendingConnectDeferred?.complete(Result.failure(IllegalStateException("Disconnected")))
                    pendingConnectDeferred = null
                    failPendingOperation(IllegalStateException("Device disconnected"))
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val device = gatt.device
            val address = device.address
            val name = safeDeviceName(device)

            if (status == BluetoothGatt.GATT_SUCCESS) {
                val mapped = mapServices(gatt.services.orEmpty())
                _services.value = mapped
                _connectionState.value = BleConnectionState.Ready(
                    deviceAddress = address,
                    deviceName = name,
                    mtu = currentMtu,
                    rssi = currentRssi,
                    txPhy = currentTxPhy,
                    rxPhy = currentRxPhy,
                )
                log("CLIENT", "Discovered ${mapped.size} GATT service(s) on $address")
                completeOperation<PendingGattOperation.DiscoverServices> { op ->
                    op.deferred.complete(Result.success(mapped))
                }
            } else {
                val message = "Service discovery failed (status=$status)"
                log("CLIENT", message)
                _connectionState.value = BleConnectionState.Error(message = message, statusCode = status)
                completeOperation<PendingGattOperation.DiscoverServices> { op ->
                    op.deferred.complete(Result.failure(IllegalStateException(message)))
                }
            }
        }

        override fun onServiceChanged(gatt: BluetoothGatt) {
            val address = gatt.device?.address ?: "unknown"
            log("CLIENT", "onServiceChanged on $address — re-discovering services")
            if (hasConnectPermission()) {
                runCatching { gatt.discoverServices() }
            }
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            val value = characteristic.value ?: ByteArray(0)
            handleCharacteristicRead(characteristic, value, status)
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            handleCharacteristicRead(characteristic, value, status)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            val uuid = characteristic.uuid
            if (status == BluetoothGatt.GATT_SUCCESS) {
                log("CLIENT", "Wrote characteristic $uuid")
                completeOperation<PendingGattOperation.WriteCharacteristic> { op ->
                    if (op.uuid == uuid) op.deferred.complete(Result.success(Unit))
                }
            } else {
                val msg = "Characteristic write failed ($uuid, status=$status)"
                log("CLIENT", msg)
                completeOperation<PendingGattOperation.WriteCharacteristic> { op ->
                    if (op.uuid == uuid) op.deferred.complete(Result.failure(IllegalStateException(msg)))
                }
            }
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            val value = characteristic.value ?: ByteArray(0)
            handleCharacteristicChanged(characteristic, value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            handleCharacteristicChanged(characteristic, value)
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onDescriptorRead(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            val value = descriptor.value ?: ByteArray(0)
            handleDescriptorRead(descriptor, value, status)
        }

        override fun onDescriptorRead(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
            value: ByteArray,
        ) {
            handleDescriptorRead(descriptor, value, status)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            val uuid = descriptor.uuid
            if (status == BluetoothGatt.GATT_SUCCESS) {
                log("CLIENT", "Wrote descriptor $uuid on ${descriptor.characteristic.uuid}")
                completeOperation<PendingGattOperation.WriteDescriptor> { op ->
                    if (op.uuid == uuid) op.deferred.complete(Result.success(Unit))
                }
            } else {
                val msg = "Descriptor write failed ($uuid, status=$status)"
                log("CLIENT", msg)
                completeOperation<PendingGattOperation.WriteDescriptor> { op ->
                    if (op.uuid == uuid) op.deferred.complete(Result.failure(IllegalStateException(msg)))
                }
            }
        }

        override fun onReliableWriteCompleted(gatt: BluetoothGatt, status: Int) {
            _isReliableWriteActive.value = false
            if (status == BluetoothGatt.GATT_SUCCESS) {
                log("CLIENT", "Reliable write transaction executed successfully")
                completeOperation<PendingGattOperation.ExecuteReliableWrite> { op ->
                    op.deferred.complete(Result.success(Unit))
                }
            } else {
                val msg = "Reliable write failed (status=$status)"
                log("CLIENT", msg)
                completeOperation<PendingGattOperation.ExecuteReliableWrite> { op ->
                    op.deferred.complete(Result.failure(IllegalStateException(msg)))
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                currentMtu = mtu
                updateConnectedMetrics()
                log("CLIENT", "MTU updated to $mtu")
                completeOperation<PendingGattOperation.RequestMtu> { op ->
                    op.deferred.complete(Result.success(mtu))
                }
            } else {
                val msg = "MTU request failed (status=$status)"
                log("CLIENT", msg)
                completeOperation<PendingGattOperation.RequestMtu> { op ->
                    op.deferred.complete(Result.failure(IllegalStateException(msg)))
                }
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                currentRssi = rssi
                updateConnectedMetrics()
                log("CLIENT", "Remote RSSI: $rssi dBm")
                completeOperation<PendingGattOperation.ReadRssi> { op ->
                    op.deferred.complete(Result.success(rssi))
                }
            } else {
                val msg = "Read RSSI failed (status=$status)"
                log("CLIENT", msg)
                completeOperation<PendingGattOperation.ReadRssi> { op ->
                    op.deferred.complete(Result.failure(IllegalStateException(msg)))
                }
            }
        }

        override fun onPhyUpdate(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            val tx = decodePhy(txPhy)
            val rx = decodePhy(rxPhy)
            if (status == BluetoothGatt.GATT_SUCCESS) {
                currentTxPhy = tx
                currentRxPhy = rx
                updateConnectedMetrics()
                log("CLIENT", "PHY updated: tx=${tx.label}, rx=${rx.label}")
                completeOperation<PendingGattOperation.UpdatePhy> { op ->
                    op.deferred.complete(Result.success(tx to rx))
                }
            } else {
                val msg = "PHY update failed (status=$status)"
                log("CLIENT", msg)
                completeOperation<PendingGattOperation.UpdatePhy> { op ->
                    op.deferred.complete(Result.failure(IllegalStateException(msg)))
                }
            }
        }

        override fun onPhyRead(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                currentTxPhy = decodePhy(txPhy)
                currentRxPhy = decodePhy(rxPhy)
                updateConnectedMetrics()
                log("CLIENT", "PHY read: tx=${currentTxPhy?.label}, rx=${currentRxPhy?.label}")
            }
        }
    }

    /**
     * Connects to a BLE device by MAC address using [BluetoothDevice.TRANSPORT_LE].
     */
    suspend fun connect(address: String, autoConnect: Boolean = false): Result<Unit> {
        val adapter = getBluetoothAdapterOrNull()
            ?: return failUnavailable("Bluetooth adapter unavailable or disabled")
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            return Result.failure(e)
        }
        return connect(device, autoConnect)
    }

    /**
     * Connects to the given [BluetoothDevice] and awaits the initial connection callback.
     */
    @SuppressLint("MissingPermission")
    suspend fun connect(device: BluetoothDevice, autoConnect: Boolean = false): Result<Unit> {
        if (!hasConnectPermission()) {
            return failUnavailable("Missing BLUETOOTH_CONNECT permission")
        }
        if (getBluetoothAdapterOrNull() == null) {
            return failUnavailable("Bluetooth adapter unavailable or disabled")
        }

        return operationMutex.withLock {
            closeGattInternal()
            val address = device.address
            val name = safeDeviceName(device)
            _services.value = emptyList()
            notifyingCharacteristics.clear()
            characteristicValues.clear()
            _connectionState.value = BleConnectionState.Connecting(address, name)
            log("CLIENT", "Connecting to $address (${name ?: "Unknown"})")

            val deferred = CompletableDeferred<Result<Unit>>()
            pendingConnectDeferred = deferred

            val gatt = try {
                device.connectGatt(context, autoConnect, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } catch (e: SecurityException) {
                pendingConnectDeferred = null
                _connectionState.value = BleConnectionState.Error("Permission denied: ${e.message}")
                return@withLock Result.failure(e)
            }

            if (gatt == null) {
                pendingConnectDeferred = null
                val err = IllegalStateException("connectGatt returned null")
                _connectionState.value = BleConnectionState.Error(err.message ?: "connectGatt failed")
                return@withLock Result.failure(err)
            }

            bluetoothGatt = gatt
            val result = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { deferred.await() }
            if (result == null) {
                pendingConnectDeferred = null
                closeGattInternal()
                val err = IllegalStateException("Connection timed out after ${CONNECT_TIMEOUT_MS}ms")
                _connectionState.value = BleConnectionState.Disconnected(reason = err.message)
                Result.failure(err)
            } else {
                result
            }
        }
    }

    /**
     * Disconnects and closes the active GATT client session.
     */
    @SuppressLint("MissingPermission")
    suspend fun disconnect(): Result<Unit> = operationMutex.withLock {
        if (!hasConnectPermission()) {
            return@withLock failUnavailable("Missing BLUETOOTH_CONNECT permission")
        }
        closeGattInternal()
        _services.value = emptyList()
        notifyingCharacteristics.clear()
        _connectionState.value = BleConnectionState.Disconnected(reason = "User disconnected")
        log("CLIENT", "Disconnected by client")
        Result.success(Unit)
    }

    /**
     * Triggers GATT service discovery and awaits [BluetoothGattCallback.onServicesDiscovered].
     */
    @SuppressLint("MissingPermission")
    suspend fun discoverServices(): Result<List<BleGattServiceNode>> = executeGattOperation(
        createPending = { PendingGattOperation.DiscoverServices(it) },
        trigger = { gatt ->
            val device = gatt.device
            _connectionState.value = BleConnectionState.DiscoveringServices(
                deviceAddress = device.address,
                deviceName = safeDeviceName(device),
            )
            gatt.discoverServices()
        },
    )

    /**
     * Reads a GATT characteristic sequentially and returns its raw payload.
     */
    @SuppressLint("MissingPermission")
    suspend fun readCharacteristic(serviceUuid: UUID, characteristicUuid: UUID): Result<ByteArray> {
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))
        val characteristic = findCharacteristic(gatt, serviceUuid, characteristicUuid)
            ?: return Result.failure(NoSuchElementException("Characteristic $characteristicUuid not found"))

        return executeGattOperation(
            createPending = { PendingGattOperation.ReadCharacteristic(characteristicUuid, it) },
            trigger = { activeGatt -> activeGatt.readCharacteristic(characteristic) },
        )
    }

    /**
     * Writes a payload to a GATT characteristic using the API 33+ or legacy overload.
     */
    @SuppressLint("MissingPermission")
    suspend fun writeCharacteristic(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        value: ByteArray,
        writeType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
    ): Result<Unit> {
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))
        val characteristic = findCharacteristic(gatt, serviceUuid, characteristicUuid)
            ?: return Result.failure(NoSuchElementException("Characteristic $characteristicUuid not found"))

        return executeGattOperation(
            createPending = { PendingGattOperation.WriteCharacteristic(characteristicUuid, it) },
            trigger = { activeGatt ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val status = activeGatt.writeCharacteristic(characteristic, value, writeType)
                    status == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.value = value
                    characteristic.writeType = writeType
                    @Suppress("DEPRECATION")
                    activeGatt.writeCharacteristic(characteristic)
                }
            },
        )
    }

    /**
     * Enables or disables notifications/indications on a characteristic by updating local
     * notification routing and writing the 0x2902 CCCD descriptor sequentially.
     */
    @SuppressLint("MissingPermission")
    suspend fun setCharacteristicNotification(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        enable: Boolean,
    ): Result<Unit> {
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))
        val characteristic = findCharacteristic(gatt, serviceUuid, characteristicUuid)
            ?: return Result.failure(NoSuchElementException("Characteristic $characteristicUuid not found"))
        val cccd = characteristic.getDescriptor(BleProUuids.CCCD_UUID)
            ?: return Result.failure(NoSuchElementException("CCCD descriptor 0x2902 not found"))

        val descriptorValue = when {
            !enable -> BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 &&
                (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0 ->
                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            else -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }

        val result = executeGattOperation(
            createPending = { PendingGattOperation.WriteDescriptor(BleProUuids.CCCD_UUID, it) },
            trigger = { activeGatt ->
                if (!activeGatt.setCharacteristicNotification(characteristic, enable)) {
                    false
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activeGatt.writeDescriptor(cccd, descriptorValue) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = descriptorValue
                    @Suppress("DEPRECATION")
                    activeGatt.writeDescriptor(cccd)
                }
            },
        )

        if (result.isSuccess) {
            val key = characteristicKey(serviceUuid, characteristicUuid)
            if (enable) {
                notifyingCharacteristics.add(key)
            } else {
                notifyingCharacteristics.remove(key)
            }
            refreshServicesSnapshot()
        }
        return result
    }

    /**
     * Reads a GATT descriptor sequentially and returns its raw payload.
     */
    @SuppressLint("MissingPermission")
    suspend fun readDescriptor(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        descriptorUuid: UUID,
    ): Result<ByteArray> {
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))
        val descriptor = findCharacteristic(gatt, serviceUuid, characteristicUuid)
            ?.getDescriptor(descriptorUuid)
            ?: return Result.failure(NoSuchElementException("Descriptor $descriptorUuid not found"))

        return executeGattOperation(
            createPending = { PendingGattOperation.ReadDescriptor(descriptorUuid, it) },
            trigger = { activeGatt -> activeGatt.readDescriptor(descriptor) },
        )
    }

    /**
     * Writes a payload to a GATT descriptor using the API 33+ or legacy overload.
     */
    @SuppressLint("MissingPermission")
    suspend fun writeDescriptor(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        descriptorUuid: UUID,
        value: ByteArray,
    ): Result<Unit> {
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))
        val descriptor = findCharacteristic(gatt, serviceUuid, characteristicUuid)
            ?.getDescriptor(descriptorUuid)
            ?: return Result.failure(NoSuchElementException("Descriptor $descriptorUuid not found"))

        val result = executeGattOperation(
            createPending = { PendingGattOperation.WriteDescriptor(descriptorUuid, it) },
            trigger = { activeGatt ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activeGatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    descriptor.value = value
                    @Suppress("DEPRECATION")
                    activeGatt.writeDescriptor(descriptor)
                }
            },
        )
        if (result.isSuccess) {
            descriptorValues[descriptorKey(serviceUuid, characteristicUuid, descriptorUuid)] = value.copyOf()
            refreshServicesSnapshot()
        }
        return result
    }

    /**
     * Begins a GATT reliable write transaction ([BluetoothGatt.beginReliableWrite]).
     */
    @SuppressLint("MissingPermission")
    fun beginReliableWrite(): Result<Unit> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))
        val started = gatt.beginReliableWrite()
        return if (started) {
            _isReliableWriteActive.value = true
            log("CLIENT", "Reliable write transaction begun")
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("beginReliableWrite rejected by stack"))
        }
    }

    /**
     * Commits queued reliable writes ([BluetoothGatt.executeReliableWrite]) and awaits
     * [BluetoothGattCallback.onReliableWriteCompleted].
     */
    @SuppressLint("MissingPermission")
    suspend fun executeReliableWrite(): Result<Unit> = executeGattOperation(
        createPending = { PendingGattOperation.ExecuteReliableWrite(it) },
        trigger = { gatt -> gatt.executeReliableWrite() },
    )

    /**
     * Aborts the active reliable write transaction ([BluetoothGatt.abortReliableWrite]).
     */
    @SuppressLint("MissingPermission")
    fun abortReliableWrite(): Result<Unit> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))
        gatt.abortReliableWrite()
        _isReliableWriteActive.value = false
        log("CLIENT", "Reliable write transaction aborted")
        return Result.success(Unit)
    }

    /**
     * Requests a new ATT MTU size for the active connection.
     */
    @SuppressLint("MissingPermission")
    suspend fun requestMtu(mtu: Int): Result<Int> = executeGattOperation(
        createPending = { PendingGattOperation.RequestMtu(it) },
        trigger = { gatt -> gatt.requestMtu(mtu.coerceIn(DEFAULT_MTU, MAX_MTU)) },
    )

    /**
     * Reads the remote RSSI of the connected peripheral.
     */
    @SuppressLint("MissingPermission")
    suspend fun readRemoteRssi(): Result<Int> = executeGattOperation(
        createPending = { PendingGattOperation.ReadRssi(it) },
        trigger = { gatt -> gatt.readRemoteRssi() },
    )

    /**
     * Requests a preferred BLE PHY (API 26+). Returns failure below Android O.
     */
    @SuppressLint("MissingPermission")
    suspend fun setPreferredPhy(
        txPhy: BlePhy,
        rxPhy: BlePhy,
        phyOptions: Int = 0,
    ): Result<Pair<BlePhy, BlePhy>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("BLE PHY selection requires API 26+"))
        }
        return executeGattOperation(
            createPending = { PendingGattOperation.UpdatePhy(it) },
            trigger = { gatt ->
                gatt.setPreferredPhy(toAndroidPhyMask(txPhy), toAndroidPhyMask(rxPhy), phyOptions)
                true
            },
        )
    }

    /**
     * Releases all GATT resources and cancels internal coroutines.
     */
    @SuppressLint("MissingPermission")
    fun close() {
        closeGattInternal()
        scope.cancel()
    }

    private suspend fun <T> executeGattOperation(
        createPending: (CompletableDeferred<Result<T>>) -> PendingGattOperation,
        trigger: (BluetoothGatt) -> Boolean,
    ): Result<T> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_CONNECT permission"))
        }
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))

        return operationMutex.withLock {
            val deferred = CompletableDeferred<Result<T>>()
            val op = createPending(deferred)
            pendingOperation = op

            val started = try {
                trigger(gatt)
            } catch (e: SecurityException) {
                pendingOperation = null
                return@withLock Result.failure(e)
            }

            if (!started) {
                pendingOperation = null
                return@withLock Result.failure(IllegalStateException("GATT operation rejected by stack"))
            }

            val result = withTimeoutOrNull(OPERATION_TIMEOUT_MS) { deferred.await() }
            if (result == null) {
                if (pendingOperation === op) pendingOperation = null
                Result.failure(IllegalStateException("GATT operation timed out after ${OPERATION_TIMEOUT_MS}ms"))
            } else {
                result
            }
        }
    }

    private fun handleCharacteristicRead(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int,
    ) {
        val uuid = characteristic.uuid
        val serviceUuid = characteristic.service?.uuid
        if (status == BluetoothGatt.GATT_SUCCESS) {
            if (serviceUuid != null) {
                characteristicValues[characteristicKey(serviceUuid, uuid)] = value.copyOf()
                refreshServicesSnapshot()
            }
            log("CLIENT", "Read $uuid (${value.size} bytes)", value.toHexString())
            completeOperation<PendingGattOperation.ReadCharacteristic> { op ->
                if (op.uuid == uuid) op.deferred.complete(Result.success(value.copyOf()))
            }
        } else {
            val msg = "Characteristic read failed ($uuid, status=$status)"
            log("CLIENT", msg)
            completeOperation<PendingGattOperation.ReadCharacteristic> { op ->
                if (op.uuid == uuid) op.deferred.complete(Result.failure(IllegalStateException(msg)))
            }
        }
    }

    private fun handleDescriptorRead(
        descriptor: BluetoothGattDescriptor,
        value: ByteArray,
        status: Int,
    ) {
        val uuid = descriptor.uuid
        val charUuid = descriptor.characteristic?.uuid
        val serviceUuid = descriptor.characteristic?.service?.uuid
        if (status == BluetoothGatt.GATT_SUCCESS) {
            if (serviceUuid != null && charUuid != null) {
                descriptorValues[descriptorKey(serviceUuid, charUuid, uuid)] = value.copyOf()
                refreshServicesSnapshot()
            }
            log("CLIENT", "Read descriptor $uuid (${value.size} bytes)", value.toHexString())
            completeOperation<PendingGattOperation.ReadDescriptor> { op ->
                if (op.uuid == uuid) op.deferred.complete(Result.success(value.copyOf()))
            }
        } else {
            val msg = "Descriptor read failed ($uuid, status=$status)"
            log("CLIENT", msg)
            completeOperation<PendingGattOperation.ReadDescriptor> { op ->
                if (op.uuid == uuid) op.deferred.complete(Result.failure(IllegalStateException(msg)))
            }
        }
    }

    private fun handleCharacteristicChanged(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
    ) {
        val serviceUuid = characteristic.service?.uuid?.toString().orEmpty()
        val charUuid = characteristic.uuid.toString()
        val key = "$serviceUuid|$charUuid"
        characteristicValues[key] = value.copyOf()
        refreshServicesSnapshot()

        val event = BleNotificationEvent(
            serviceUuid = serviceUuid,
            characteristicUuid = charUuid,
            rawValue = value.copyOf(),
        )
        _incomingNotifications.tryEmit(event)
        log("NOTIFY", "Notification from $charUuid (${value.size} bytes)", value.toHexString())
    }

    private inline fun <reified T : PendingGattOperation> completeOperation(block: (T) -> Unit) {
        val op = pendingOperation as? T ?: return
        pendingOperation = null
        block(op)
    }

    private fun failPendingOperation(error: Throwable) {
        val op = pendingOperation ?: return
        pendingOperation = null
        when (op) {
            is PendingGattOperation.DiscoverServices -> op.deferred.complete(Result.failure(error))
            is PendingGattOperation.ReadCharacteristic -> op.deferred.complete(Result.failure(error))
            is PendingGattOperation.WriteCharacteristic -> op.deferred.complete(Result.failure(error))
            is PendingGattOperation.ReadDescriptor -> op.deferred.complete(Result.failure(error))
            is PendingGattOperation.WriteDescriptor -> op.deferred.complete(Result.failure(error))
            is PendingGattOperation.ExecuteReliableWrite -> {
                _isReliableWriteActive.value = false
                op.deferred.complete(Result.failure(error))
            }
            is PendingGattOperation.RequestMtu -> op.deferred.complete(Result.failure(error))
            is PendingGattOperation.ReadRssi -> op.deferred.complete(Result.failure(error))
            is PendingGattOperation.UpdatePhy -> op.deferred.complete(Result.failure(error))
        }
    }

    @SuppressLint("MissingPermission")
    private fun refreshServicesSnapshot() {
        val gatt = bluetoothGatt ?: return
        _services.value = mapServices(gatt.services.orEmpty())
    }

    private fun mapServices(gattServices: List<BluetoothGattService>): List<BleGattServiceNode> {
        return gattServices.map { service ->
            val serviceUuid = service.uuid.toString()
            val serviceType = if (service.type == BluetoothGattService.SERVICE_TYPE_PRIMARY) {
                BleGattServiceType.PRIMARY
            } else {
                BleGattServiceType.SECONDARY
            }
            val chars = service.characteristics.orEmpty().map { char ->
                val charUuid = char.uuid.toString()
                val key = "$serviceUuid|$charUuid"
                val raw = characteristicValues[key] ?: ByteArray(0)
                val descriptors = char.descriptors.orEmpty().map { desc ->
                    val descUuid = desc.uuid.toString()
                    val descRaw = descriptorValues["$serviceUuid|$charUuid|$descUuid"] ?: ByteArray(0)
                    BleGattDescriptorNode(
                        uuid = descUuid,
                        permissionsBitmask = desc.permissions,
                        valueHex = descRaw.toHexString(),
                        valueUtf8 = descRaw.toPrintableUtf8(),
                    )
                }
                BleGattCharacteristicNode(
                    uuid = charUuid,
                    serviceUuid = serviceUuid,
                    propertiesBitmask = char.properties,
                    permissionsBitmask = char.permissions,
                    rawValue = raw,
                    instanceId = char.instanceId,
                    decodedFormats = if (raw.isNotEmpty()) decodeCharacteristicFormats(char) else emptyMap(),
                    isNotifying = notifyingCharacteristics.contains(key),
                    descriptors = descriptors,
                )
            }
            val included = service.includedServices.orEmpty().map { it.uuid.toString() }
            BleGattServiceNode(
                uuid = serviceUuid,
                type = serviceType,
                characteristics = chars,
                includedServiceUuids = included,
            )
        }
    }

    private fun updateConnectedMetrics() {
        when (val current = _connectionState.value) {
            is BleConnectionState.Connected -> {
                _connectionState.value = current.copy(
                    mtu = currentMtu,
                    rssi = currentRssi,
                    txPhy = currentTxPhy,
                    rxPhy = currentRxPhy,
                )
            }

            is BleConnectionState.Ready -> {
                _connectionState.value = current.copy(
                    mtu = currentMtu,
                    rssi = currentRssi,
                    txPhy = currentTxPhy,
                    rxPhy = currentRxPhy,
                )
            }

            else -> Unit
        }
    }

    /**
     * Decodes a characteristic's current value at [offset] across all standard
     * [BluetoothGattCharacteristic] integer, float, and string formats.
     */
    fun decodeCharacteristic(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        offset: Int = 0,
    ): Result<Map<String, String>> {
        val gatt = bluetoothGatt ?: return Result.failure(IllegalStateException("Not connected"))
        val characteristic = findCharacteristic(gatt, serviceUuid, characteristicUuid)
            ?: return Result.failure(NoSuchElementException("Characteristic $characteristicUuid not found"))
        val decoded = decodeCharacteristicFormats(characteristic, offset)
        log("CLIENT", "Decoded $characteristicUuid (instance=${characteristic.instanceId}): $decoded")
        return Result.success(decoded)
    }

    /**
     * Decodes all supported [BluetoothGattCharacteristic] typed formats (`FORMAT_UINT8/16/32`,
     * `FORMAT_SINT8/16/32`, `FORMAT_FLOAT/SFLOAT`, and `getStringValue`) at [offset].
     */
    @Suppress("DEPRECATION")
    fun decodeCharacteristicFormats(
        characteristic: BluetoothGattCharacteristic,
        offset: Int = 0,
    ): Map<String, String> {
        val result = linkedMapOf<String, String>()
        characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_UINT8, offset)?.let {
            result["UINT8"] = it.toString()
        }
        characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_UINT16, offset)?.let {
            result["UINT16"] = it.toString()
        }
        characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_UINT32, offset)?.let {
            result["UINT32"] = it.toString()
        }
        characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_SINT8, offset)?.let {
            result["SINT8"] = it.toString()
        }
        characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_SINT16, offset)?.let {
            result["SINT16"] = it.toString()
        }
        characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_SINT32, offset)?.let {
            result["SINT32"] = it.toString()
        }
        characteristic.getFloatValue(BluetoothGattCharacteristic.FORMAT_FLOAT, offset)?.let {
            result["FLOAT"] = it.toString()
        }
        characteristic.getFloatValue(BluetoothGattCharacteristic.FORMAT_SFLOAT, offset)?.let {
            result["SFLOAT"] = it.toString()
        }
        characteristic.getStringValue(offset)?.takeIf { it.isNotEmpty() }?.let {
            result["STRING"] = it
        }
        return result
    }

    private fun findCharacteristic(
        gatt: BluetoothGatt,
        serviceUuid: UUID,
        characteristicUuid: UUID,
    ): BluetoothGattCharacteristic? {
        return gatt.getService(serviceUuid)?.getCharacteristic(characteristicUuid)
    }

    @SuppressLint("MissingPermission")
    private fun closeGattInternal() {
        val gatt = bluetoothGatt
        bluetoothGatt = null
        if (gatt != null && hasConnectPermission()) {
            try {
                gatt.disconnect()
                gatt.close()
            } catch (_: SecurityException) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun cleanupGattAfterDisconnect(gatt: BluetoothGatt) {
        if (bluetoothGatt === gatt) {
            bluetoothGatt = null
        }
        if (hasConnectPermission()) {
            try {
                gatt.close()
            } catch (_: SecurityException) {
            }
        }
    }

    private fun getBluetoothAdapterOrNull(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        return if (adapter != null && adapter.isEnabled) adapter else null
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

    private fun failUnavailable(reason: String): Result<Unit> {
        _connectionState.value = BleConnectionState.Unavailable(reason)
        log("CLIENT", reason)
        return Result.failure(IllegalStateException(reason))
    }

    private fun characteristicKey(serviceUuid: UUID, characteristicUuid: UUID): String =
        "$serviceUuid|$characteristicUuid"

    private fun descriptorKey(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        descriptorUuid: UUID,
    ): String = "$serviceUuid|$characteristicUuid|$descriptorUuid"

    private fun decodePhy(phy: Int): BlePhy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return BlePhy.LE_1M
        return when (phy) {
            BluetoothDevice.PHY_LE_2M -> BlePhy.LE_2M
            BluetoothDevice.PHY_LE_CODED -> BlePhy.LE_CODED
            else -> BlePhy.LE_1M
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun toAndroidPhyMask(phy: BlePhy): Int = when (phy) {
        BlePhy.LE_1M -> BluetoothDevice.PHY_LE_1M_MASK
        BlePhy.LE_2M -> BluetoothDevice.PHY_LE_2M_MASK
        BlePhy.LE_CODED -> BluetoothDevice.PHY_LE_CODED_MASK
    }

    private fun log(tag: String, message: String, payloadHex: String? = null) {
        val entry = BleGattLogEntry(tag = tag, message = message, payloadHex = payloadHex)
        _logs.update { current -> (current + entry).takeLast(MAX_LOG_ENTRIES) }
    }

    private companion object {
        const val DEFAULT_MTU = 23
        const val MAX_MTU = 517
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val OPERATION_TIMEOUT_MS = 10_000L
        const val MAX_LOG_ENTRIES = 100
    }
}
