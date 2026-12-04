package com.example.droidsample.connectivity

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** Connection interval priority modes mapped to [BluetoothGatt] constants. */
enum class BleConnectionPriority(val androidPriority: Int) {
    BALANCED(BluetoothGatt.CONNECTION_PRIORITY_BALANCED),
    HIGH(BluetoothGatt.CONNECTION_PRIORITY_HIGH),
    LOW_POWER(BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER),
    DCK(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            BluetoothGatt.CONNECTION_PRIORITY_DCK
        } else {
            BluetoothGatt.CONNECTION_PRIORITY_HIGH
        }
    )
}

/** Snapshot of active BLE TX/RX physical layer (PHY) settings. */
data class BlePhyInfo(
    val txPhy: Int,
    val rxPhy: Int,
    val txLabel: String,
    val rxLabel: String
)

/** Connection lifecycle states for a BLE GATT client. */
enum class GattConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCOVERING_SERVICES,
    READY
}

/** Supported GATT characteristic property flags and their display labels. */
enum class CharacteristicProperty(val flag: Int, val label: String) {
    BROADCAST(BluetoothGattCharacteristic.PROPERTY_BROADCAST, "Broadcast"),
    READ(BluetoothGattCharacteristic.PROPERTY_READ, "Read"),
    WRITE_NO_RESPONSE(BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE, "Write No Resp"),
    WRITE(BluetoothGattCharacteristic.PROPERTY_WRITE, "Write"),
    NOTIFY(BluetoothGattCharacteristic.PROPERTY_NOTIFY, "Notify"),
    INDICATE(BluetoothGattCharacteristic.PROPERTY_INDICATE, "Indicate"),
    SIGNED_WRITE(BluetoothGattCharacteristic.PROPERTY_SIGNED_WRITE, "Signed Write");

    companion object {
        fun decodeProperties(properties: Int): List<CharacteristicProperty> {
            return entries.filter { (properties and it.flag) != 0 }
        }
    }
}

/** Snapshot of a discovered GATT characteristic, including its properties, descriptors, and latest value. */
data class GattCharacteristicInfo(
    val uuid: UUID,
    val properties: List<CharacteristicProperty>,
    val permissions: Int,
    val descriptors: List<UUID>,
    val lastValue: ByteArray? = null,
    val isNotifying: Boolean = false,
    val lastUpdatedMillis: Long = 0L
) {
    val hexValue: String
        get() = lastValue?.joinToString(" ") { "%02X".format(it) } ?: "(empty)"

    val asciiValue: String
        get() = lastValue?.let { bytes ->
            String(bytes.map { if (it in 32..126) it.toInt().toChar() else '.' }.toCharArray())
        } ?: ""

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as GattCharacteristicInfo
        if (uuid != other.uuid) return false
        if (properties != other.properties) return false
        if (permissions != other.permissions) return false
        if (descriptors != other.descriptors) return false
        if (lastValue != null) {
            if (other.lastValue == null) return false
            if (!lastValue.contentEquals(other.lastValue)) return false
        } else if (other.lastValue != null) return false
        if (isNotifying != other.isNotifying) return false
        return lastUpdatedMillis == other.lastUpdatedMillis
    }

    override fun hashCode(): Int {
        var result = uuid.hashCode()
        result = 31 * result + properties.hashCode()
        result = 31 * result + permissions
        result = 31 * result + descriptors.hashCode()
        result = 31 * result + (lastValue?.contentHashCode() ?: 0)
        result = 31 * result + isNotifying.hashCode()
        result = 31 * result + lastUpdatedMillis.hashCode()
        return result
    }
}

/** Metadata for a discovered GATT service and its characteristics. */
data class GattServiceInfo(
    val uuid: UUID,
    val isPrimary: Boolean,
    val characteristics: List<GattCharacteristicInfo>
)

/** Manages a BLE GATT client connection, service discovery, and characteristic I/O, exposing state via [StateFlow]s. */
class BleGattClientManager(private val context: Context) {

    companion object {
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private var bluetoothGatt: BluetoothGatt? = null

    private val _connectionState = MutableStateFlow(GattConnectionState.DISCONNECTED)
    val connectionState: StateFlow<GattConnectionState> = _connectionState.asStateFlow()

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

    private val _connectedDeviceAddress = MutableStateFlow<String?>(null)
    val connectedDeviceAddress: StateFlow<String?> = _connectedDeviceAddress.asStateFlow()

    private val _services = MutableStateFlow<List<GattServiceInfo>>(emptyList())
    val services: StateFlow<List<GattServiceInfo>> = _services.asStateFlow()

    private val _logMessages = MutableStateFlow<List<String>>(emptyList())
    val logMessages: StateFlow<List<String>> = _logMessages.asStateFlow()

    private val _remoteRssi = MutableStateFlow<Int?>(null)
    val remoteRssi: StateFlow<Int?> = _remoteRssi.asStateFlow()

    private val _currentMtu = MutableStateFlow(23)
    val currentMtu: StateFlow<Int> = _currentMtu.asStateFlow()

    private val _currentPhy = MutableStateFlow<BlePhyInfo?>(null)
    val currentPhy: StateFlow<BlePhyInfo?> = _currentPhy.asStateFlow()

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            log("ConnectionStateChange: status=$status, newState=$newState")
            if (status == BluetoothGatt.GATT_SUCCESS) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        _connectionState.value = GattConnectionState.CONNECTED
                        log("Connected. Discovering services...")
                        _connectionState.value = GattConnectionState.DISCOVERING_SERVICES
                        gatt?.discoverServices()
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        _connectionState.value = GattConnectionState.DISCONNECTED
                        _services.value = emptyList()
                        _remoteRssi.value = null
                        _currentPhy.value = null
                        _currentMtu.value = 23
                        close()
                        log("Disconnected successfully.")
                    }
                }
            } else {
                _connectionState.value = GattConnectionState.DISCONNECTED
                _services.value = emptyList()
                _remoteRssi.value = null
                _currentPhy.value = null
                _currentMtu.value = 23
                close()
                log("Connection error: ${formatGattStatus(status)} ($status)")
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && gatt != null) {
                log("Services discovered: ${gatt.services.size} services found")
                val parsedServices = gatt.services.map { service ->
                    GattServiceInfo(
                        uuid = service.uuid,
                        isPrimary = service.type == BluetoothGattService.SERVICE_TYPE_PRIMARY,
                        characteristics = service.characteristics.map { char ->
                            GattCharacteristicInfo(
                                uuid = char.uuid,
                                properties = CharacteristicProperty.decodeProperties(char.properties),
                                permissions = char.permissions,
                                descriptors = char.descriptors.map { it.uuid }
                            )
                        }
                    )
                }
                _services.value = parsedServices
                _connectionState.value = GattConnectionState.READY
            } else {
                log("Service discovery failed with status: $status")
            }
        }

        // Android 13+ (API 33)
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            handleCharacteristicRead(characteristic, value, status)
        }

        // Legacy pre-API 33
        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?,
            status: Int
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && characteristic != null) {
                handleCharacteristicRead(characteristic, characteristic.value ?: byteArrayOf(), status)
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?,
            status: Int
        ) {
            val uuid = characteristic?.uuid
            if (status == BluetoothGatt.GATT_SUCCESS) {
                log("Write SUCCESS for char: $uuid")
            } else {
                log("Write FAILED for char: $uuid with status: $status")
            }
        }

        // Android 13+ (API 33)
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicChanged(characteristic, value)
        }

        // Legacy pre-API 33
        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && characteristic != null) {
                handleCharacteristicChanged(characteristic, characteristic.value ?: byteArrayOf())
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt?,
            descriptor: BluetoothGattDescriptor?,
            status: Int
        ) {
            log("Descriptor write ${formatGattStatus(status)} ($status) on ${descriptor?.uuid}")
        }

        // Android 13+ (API 33)
        override fun onDescriptorRead(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
            value: ByteArray
        ) {
            handleDescriptorRead(descriptor, value, status)
        }

        // Legacy pre-API 33
        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onDescriptorRead(
            gatt: BluetoothGatt?,
            descriptor: BluetoothGattDescriptor?,
            status: Int
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && descriptor != null) {
                handleDescriptorRead(descriptor, descriptor.value ?: byteArrayOf(), status)
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt?, rssi: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _remoteRssi.value = rssi
                log("Remote RSSI: $rssi dBm")
            } else {
                log("Read RSSI failed: ${formatGattStatus(status)}")
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt?, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _currentMtu.value = mtu
                log("MTU updated to $mtu bytes")
            } else {
                log("MTU request failed: ${formatGattStatus(status)} (mtu=$mtu)")
            }
        }

        override fun onPhyRead(gatt: BluetoothGatt?, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val info = BlePhyInfo(txPhy, rxPhy, formatPhy(txPhy), formatPhy(rxPhy))
                _currentPhy.value = info
                log("PHY read: TX=${info.txLabel}, RX=${info.rxLabel}")
            } else {
                log("PHY read failed: ${formatGattStatus(status)}")
            }
        }

        override fun onPhyUpdate(gatt: BluetoothGatt?, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val info = BlePhyInfo(txPhy, rxPhy, formatPhy(txPhy), formatPhy(rxPhy))
                _currentPhy.value = info
                log("PHY updated: TX=${info.txLabel}, RX=${info.rxLabel}")
            } else {
                log("PHY update failed: ${formatGattStatus(status)}")
            }
        }

        override fun onReliableWriteCompleted(gatt: BluetoothGatt?, status: Int) {
            log("Reliable write completed: ${formatGattStatus(status)} ($status)")
        }
    }

    private fun handleDescriptorRead(
        descriptor: BluetoothGattDescriptor,
        value: ByteArray,
        status: Int
    ) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
            val hex = value.joinToString(" ") { "%02X".format(it) }
            log("Descriptor read SUCCESS for ${descriptor.uuid}: [$hex]")
        } else {
            log("Descriptor read FAILED for ${descriptor.uuid}: ${formatGattStatus(status)}")
        }
    }

    private fun handleCharacteristicRead(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int
    ) {
        val uuid = characteristic.uuid
        if (status == BluetoothGatt.GATT_SUCCESS) {
            log("Read SUCCESS for $uuid [${value.size} bytes]")
            updateCharacteristicValue(uuid, value)
        } else {
            log("Read FAILED for $uuid status: $status")
        }
    }

    private fun handleCharacteristicChanged(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ) {
        val uuid = characteristic.uuid
        log("Notification from $uuid: ${value.joinToString(" ") { "%02X".format(it) }}")
        updateCharacteristicValue(uuid, value)
    }

    private fun updateCharacteristicValue(charUuid: UUID, value: ByteArray) {
        val now = System.currentTimeMillis()
        _services.update { currentServices ->
            currentServices.map { svc ->
                svc.copy(
                    characteristics = svc.characteristics.map { ch ->
                        if (ch.uuid == charUuid) {
                            ch.copy(lastValue = value, lastUpdatedMillis = now)
                        } else ch
                    }
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice, autoConnect: Boolean = false): Boolean {
        close()
        _connectionState.value = GattConnectionState.CONNECTING
        _connectedDeviceName.value = try { device.name ?: "Unknown" } catch (_: SecurityException) { "Protected" }
        _connectedDeviceAddress.value = device.address

        log("Connecting to ${device.address}...")
        return try {
            bluetoothGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, autoConnect, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, autoConnect, gattCallback)
            }
            true
        } catch (e: SecurityException) {
            log("SecurityException on connect: ${e.message}")
            _connectionState.value = GattConnectionState.DISCONNECTED
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        bluetoothGatt?.let { gatt ->
            log("Disconnecting...")
            try {
                gatt.disconnect()
            } catch (e: SecurityException) {
                log("Error on disconnect: ${e.message}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun close() {
        try {
            bluetoothGatt?.close()
        } catch (_: Exception) {}
        bluetoothGatt = null
    }

    @SuppressLint("MissingPermission")
    fun readCharacteristic(serviceUuid: UUID, charUuid: UUID): Boolean {
        val gatt = bluetoothGatt ?: return false
        val service = gatt.getService(serviceUuid) ?: return false
        val char = service.getCharacteristic(charUuid) ?: return false
        log("Reading characteristic $charUuid...")
        return try {
            gatt.readCharacteristic(char)
        } catch (e: SecurityException) {
            log("Read characteristic failed: ${e.message}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun writeCharacteristic(
        serviceUuid: UUID,
        charUuid: UUID,
        data: ByteArray,
        writeType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    ): Boolean {
        val gatt = bluetoothGatt ?: return false
        val service = gatt.getService(serviceUuid) ?: return false
        val char = service.getCharacteristic(charUuid) ?: return false

        log("Writing ${data.size} bytes to $charUuid...")
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val result = gatt.writeCharacteristic(char, data, writeType)
                result == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                char.value = data
                char.writeType = writeType
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(char)
            }
        } catch (e: SecurityException) {
            log("Write characteristic failed: ${e.message}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun setNotification(serviceUuid: UUID, charUuid: UUID, enable: Boolean): Boolean {
        val gatt = bluetoothGatt ?: return false
        val service = gatt.getService(serviceUuid) ?: return false
        val char = service.getCharacteristic(charUuid) ?: return false

        log("Setting notification=$enable on $charUuid")
        val notificationSet = try {
            gatt.setCharacteristicNotification(char, enable)
        } catch (e: SecurityException) {
            log("setCharacteristicNotification failed: ${e.message}")
            return false
        }

        if (!notificationSet) return false

        val descriptor = char.getDescriptor(CCCD_UUID)
        if (descriptor == null) {
            log("CCCD descriptor (0x2902) not found on $charUuid")
            return false
        }

        val properties = char.properties
        val isIndicate = (properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
        val descriptorValue = when {
            !enable -> BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            isIndicate -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            else -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, descriptorValue) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = descriptorValue
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(descriptor)
            }
        } catch (e: SecurityException) {
            log("writeDescriptor failed: ${e.message}")
            false
        } finally {
            _services.update { currentServices ->
                currentServices.map { svc ->
                    svc.copy(
                        characteristics = svc.characteristics.map { ch ->
                            if (ch.uuid == charUuid) ch.copy(isNotifying = enable) else ch
                        }
                    )
                }
            }
        }
    }

    /**
     * Reads a specific GATT [descriptorUuid] belonging to [charUuid] in [serviceUuid].
     *
     * @return `true` if the read operation was initiated.
     */
    @SuppressLint("MissingPermission")
    fun readDescriptor(serviceUuid: UUID, charUuid: UUID, descriptorUuid: UUID): Boolean {
        val gatt = bluetoothGatt ?: return false
        val service = gatt.getService(serviceUuid) ?: return false
        val char = service.getCharacteristic(charUuid) ?: return false
        val descriptor = char.getDescriptor(descriptorUuid) ?: return false
        return try {
            gatt.readDescriptor(descriptor)
        } catch (e: SecurityException) {
            log("Read descriptor failed: ${e.message}")
            false
        }
    }

    /**
     * Requests a link-layer RSSI reading from the connected peripheral.
     * Result is delivered via [remoteRssi].
     */
    @SuppressLint("MissingPermission")
    fun readRemoteRssi(): Boolean {
        val gatt = bluetoothGatt ?: return false
        return try {
            gatt.readRemoteRssi()
        } catch (e: SecurityException) {
            log("readRemoteRssi failed: ${e.message}")
            false
        }
    }

    /**
     * Requests an ATT MTU size change (23..517 bytes).
     * Result is delivered via [currentMtu].
     */
    @SuppressLint("MissingPermission")
    fun requestMtu(mtu: Int): Boolean {
        val gatt = bluetoothGatt ?: return false
        val clampedMtu = mtu.coerceIn(23, 517)
        return try {
            gatt.requestMtu(clampedMtu)
        } catch (e: SecurityException) {
            log("requestMtu failed: ${e.message}")
            false
        }
    }

    /**
     * Requests a BLE connection interval priority on the active GATT link.
     */
    @SuppressLint("MissingPermission")
    fun requestConnectionPriority(priority: BleConnectionPriority): Boolean {
        val gatt = bluetoothGatt ?: return false
        return try {
            val ok = gatt.requestConnectionPriority(priority.androidPriority)
            log("Requested connection priority ${priority.name}: $ok")
            ok
        } catch (e: SecurityException) {
            log("requestConnectionPriority failed: ${e.message}")
            false
        }
    }

    /**
     * Reads the current TX and RX PHY on Android 8.0 (API 26)+.
     * Result is delivered via [currentPhy].
     */
    @SuppressLint("MissingPermission")
    fun readPhy(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            log("readPhy requires Android 8.0 (API 26)+")
            return false
        }
        val gatt = bluetoothGatt ?: return false
        return try {
            gatt.readPhy()
            true
        } catch (e: SecurityException) {
            log("readPhy failed: ${e.message}")
            false
        }
    }

    /**
     * Requests preferred TX/RX PHY masks (e.g. [BluetoothDevice.PHY_LE_2M_MASK],
     * [BluetoothDevice.PHY_LE_CODED_MASK]) on Android 8.0 (API 26)+.
     */
    @SuppressLint("MissingPermission")
    fun setPreferredPhy(
        txPhyMask: Int = BluetoothDevice.PHY_LE_1M_MASK or BluetoothDevice.PHY_LE_2M_MASK,
        rxPhyMask: Int = BluetoothDevice.PHY_LE_1M_MASK or BluetoothDevice.PHY_LE_2M_MASK,
        phyOptions: Int = BluetoothDevice.PHY_OPTION_NO_PREFERRED
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            log("setPreferredPhy requires Android 8.0 (API 26)+")
            return false
        }
        val gatt = bluetoothGatt ?: return false
        return try {
            gatt.setPreferredPhy(txPhyMask, rxPhyMask, phyOptions)
            true
        } catch (e: SecurityException) {
            log("setPreferredPhy failed: ${e.message}")
            false
        }
    }

    /** Begins a reliable write transaction on the connected GATT server. */
    @SuppressLint("MissingPermission")
    fun beginReliableWrite(): Boolean {
        val gatt = bluetoothGatt ?: return false
        return try {
            gatt.beginReliableWrite()
        } catch (e: SecurityException) {
            log("beginReliableWrite failed: ${e.message}")
            false
        }
    }

    /** Commits all queued writes in the active reliable write transaction. */
    @SuppressLint("MissingPermission")
    fun executeReliableWrite(): Boolean {
        val gatt = bluetoothGatt ?: return false
        return try {
            gatt.executeReliableWrite()
        } catch (e: SecurityException) {
            log("executeReliableWrite failed: ${e.message}")
            false
        }
    }

    /** Aborts the active reliable write transaction without applying queued writes. */
    @SuppressLint("MissingPermission")
    fun abortReliableWrite() {
        val gatt = bluetoothGatt ?: return
        try {
            gatt.abortReliableWrite()
            log("Aborted reliable write.")
        } catch (e: SecurityException) {
            log("abortReliableWrite failed: ${e.message}")
        }
    }

    /** Formats a [BluetoothGatt] status code into a human-readable label. */
    fun formatGattStatus(status: Int): String = when (status) {
        BluetoothGatt.GATT_SUCCESS -> "GATT_SUCCESS"
        BluetoothGatt.GATT_READ_NOT_PERMITTED -> "GATT_READ_NOT_PERMITTED"
        BluetoothGatt.GATT_WRITE_NOT_PERMITTED -> "GATT_WRITE_NOT_PERMITTED"
        BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION -> "GATT_INSUFFICIENT_AUTHENTICATION"
        BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED -> "GATT_REQUEST_NOT_SUPPORTED"
        BluetoothGatt.GATT_INVALID_OFFSET -> "GATT_INVALID_OFFSET"
        BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION -> "GATT_INSUFFICIENT_AUTHORIZATION"
        BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH -> "GATT_INVALID_ATTRIBUTE_LENGTH"
        BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION -> "GATT_INSUFFICIENT_ENCRYPTION"
        BluetoothGatt.GATT_CONNECTION_CONGESTED -> "GATT_CONNECTION_CONGESTED"
        BluetoothGatt.GATT_CONNECTION_TIMEOUT -> "GATT_CONNECTION_TIMEOUT"
        BluetoothGatt.GATT_FAILURE -> "GATT_FAILURE"
        else -> "GATT_STATUS_$status"
    }

    private fun formatPhy(phy: Int): String = when (phy) {
        BluetoothDevice.PHY_LE_1M -> "LE 1M"
        BluetoothDevice.PHY_LE_2M -> "LE 2M"
        BluetoothDevice.PHY_LE_CODED -> "LE Coded"
        else -> "PHY($phy)"
    }

    private fun log(message: String) {
        val entry = "[${System.currentTimeMillis() % 100000}] $message"
        _logMessages.update { (listOf(entry) + it).take(100) }
    }
}
