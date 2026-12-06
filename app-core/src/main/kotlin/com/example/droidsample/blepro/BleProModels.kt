package com.example.droidsample.blepro

import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import java.util.UUID

/**
 * Well-known BLE UUIDs used across the DroidSample BLE Pro client and server engines.
 */
object BleProUuids {
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    val TELEMETRY_SERVICE_UUID: UUID = UUID.fromString("0000d500-0000-1000-8000-00805f9b34fb")
    val TELEMETRY_READ_CHAR_UUID: UUID = UUID.fromString("0000d501-0000-1000-8000-00805f9b34fb")
    val TELEMETRY_WRITE_CHAR_UUID: UUID = UUID.fromString("0000d502-0000-1000-8000-00805f9b34fb")
    val TELEMETRY_NOTIFY_CHAR_UUID: UUID = UUID.fromString("0000d503-0000-1000-8000-00805f9b34fb")
}

/**
 * Decoded GATT service type.
 */
enum class BleGattServiceType {
    PRIMARY,
    SECONDARY,
}

/**
 * Decoded GATT characteristic property flags from [BluetoothGattCharacteristic.PROPERTY_*].
 */
enum class BleCharacteristicProperty(val mask: Int, val label: String) {
    BROADCAST(BluetoothGattCharacteristic.PROPERTY_BROADCAST, "BROADCAST"),
    READ(BluetoothGattCharacteristic.PROPERTY_READ, "READ"),
    WRITE_NO_RESPONSE(BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE, "WRITE_NO_RSP"),
    WRITE(BluetoothGattCharacteristic.PROPERTY_WRITE, "WRITE"),
    NOTIFY(BluetoothGattCharacteristic.PROPERTY_NOTIFY, "NOTIFY"),
    INDICATE(BluetoothGattCharacteristic.PROPERTY_INDICATE, "INDICATE"),
    SIGNED_WRITE(BluetoothGattCharacteristic.PROPERTY_SIGNED_WRITE, "SIGNED_WRITE"),
    EXTENDED_PROPS(BluetoothGattCharacteristic.PROPERTY_EXTENDED_PROPS, "EXTENDED_PROPS"),
    ;

    companion object {
        fun decode(bitmask: Int): List<BleCharacteristicProperty> =
            entries.filter { (bitmask and it.mask) != 0 }
    }
}

/**
 * Decoded GATT characteristic permission flags from [BluetoothGattCharacteristic.PERMISSION_*].
 */
enum class BleCharacteristicPermission(val mask: Int, val label: String) {
    READ(BluetoothGattCharacteristic.PERMISSION_READ, "READ"),
    READ_ENCRYPTED(BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED, "READ_ENC"),
    READ_ENCRYPTED_MITM(BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED_MITM, "READ_ENC_MITM"),
    WRITE(BluetoothGattCharacteristic.PERMISSION_WRITE, "WRITE"),
    WRITE_ENCRYPTED(BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED, "WRITE_ENC"),
    WRITE_ENCRYPTED_MITM(BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED_MITM, "WRITE_ENC_MITM"),
    WRITE_SIGNED(BluetoothGattCharacteristic.PERMISSION_WRITE_SIGNED, "WRITE_SIGNED"),
    WRITE_SIGNED_MITM(BluetoothGattCharacteristic.PERMISSION_WRITE_SIGNED_MITM, "WRITE_SIGNED_MITM"),
    ;

    companion object {
        fun decode(bitmask: Int): List<BleCharacteristicPermission> =
            entries.filter { (bitmask and it.mask) != 0 }
    }
}

/**
 * Decoded GATT descriptor permission flags from [BluetoothGattDescriptor.PERMISSION_*].
 */
enum class BleDescriptorPermission(val mask: Int, val label: String) {
    READ(BluetoothGattDescriptor.PERMISSION_READ, "READ"),
    READ_ENCRYPTED(BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED, "READ_ENC"),
    READ_ENCRYPTED_MITM(BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED_MITM, "READ_ENC_MITM"),
    WRITE(BluetoothGattDescriptor.PERMISSION_WRITE, "WRITE"),
    WRITE_ENCRYPTED(BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED, "WRITE_ENC"),
    WRITE_ENCRYPTED_MITM(BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED_MITM, "WRITE_ENC_MITM"),
    WRITE_SIGNED(BluetoothGattDescriptor.PERMISSION_WRITE_SIGNED, "WRITE_SIGNED"),
    WRITE_SIGNED_MITM(BluetoothGattDescriptor.PERMISSION_WRITE_SIGNED_MITM, "WRITE_SIGNED_MITM"),
    ;

    companion object {
        /** Decodes a [BluetoothGattDescriptor] permissions bitmask into [BleDescriptorPermission] flags. */
        fun decode(bitmask: Int): List<BleDescriptorPermission> =
            entries.filter { (bitmask and it.mask) != 0 }
    }
}

/**
 * Immutable UI-ready representation of a GATT descriptor.
 */
data class BleGattDescriptorNode(
    val uuid: String,
    val permissionsBitmask: Int,
    val permissions: List<BleDescriptorPermission> = BleDescriptorPermission.decode(permissionsBitmask),
    val valueHex: String = "",
    val valueUtf8: String = "",
)

/**
 * Immutable UI-ready representation of a GATT characteristic, including decoded properties,
 * permissions, current value in hex/UTF-8, and notification state.
 */
data class BleGattCharacteristicNode(
    val uuid: String,
    val serviceUuid: String,
    val propertiesBitmask: Int,
    val properties: List<BleCharacteristicProperty> = BleCharacteristicProperty.decode(propertiesBitmask),
    val permissionsBitmask: Int,
    val permissions: List<BleCharacteristicPermission> = BleCharacteristicPermission.decode(permissionsBitmask),
    val rawValue: ByteArray = ByteArray(0),
    val valueHex: String = rawValue.toHexString(),
    val valueUtf8: String = rawValue.toPrintableUtf8(),
    val instanceId: Int = 0,
    val decodedFormats: Map<String, String> = emptyMap(),
    val isNotifying: Boolean = false,
    val descriptors: List<BleGattDescriptorNode> = emptyList(),
) {
    val canRead: Boolean
        get() = (propertiesBitmask and BluetoothGattCharacteristic.PROPERTY_READ) != 0

    val canWrite: Boolean
        get() = (propertiesBitmask and (
            BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
            )) != 0

    val canNotify: Boolean
        get() = (propertiesBitmask and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0

    val canIndicate: Boolean
        get() = (propertiesBitmask and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BleGattCharacteristicNode) return false
        return uuid == other.uuid &&
            serviceUuid == other.serviceUuid &&
            propertiesBitmask == other.propertiesBitmask &&
            properties == other.properties &&
            permissionsBitmask == other.permissionsBitmask &&
            permissions == other.permissions &&
            rawValue.contentEquals(other.rawValue) &&
            valueHex == other.valueHex &&
            valueUtf8 == other.valueUtf8 &&
            instanceId == other.instanceId &&
            decodedFormats == other.decodedFormats &&
            isNotifying == other.isNotifying &&
            descriptors == other.descriptors
    }

    override fun hashCode(): Int {
        var result = uuid.hashCode()
        result = 31 * result + serviceUuid.hashCode()
        result = 31 * result + propertiesBitmask
        result = 31 * result + properties.hashCode()
        result = 31 * result + permissionsBitmask
        result = 31 * result + permissions.hashCode()
        result = 31 * result + rawValue.contentHashCode()
        result = 31 * result + valueHex.hashCode()
        result = 31 * result + valueUtf8.hashCode()
        result = 31 * result + instanceId
        result = 31 * result + decodedFormats.hashCode()
        result = 31 * result + isNotifying.hashCode()
        result = 31 * result + descriptors.hashCode()
        return result
    }
}

/**
 * Immutable UI-ready representation of a discovered GATT service and its characteristics.
 */
data class BleGattServiceNode(
    val uuid: String,
    val type: BleGattServiceType = BleGattServiceType.PRIMARY,
    val characteristics: List<BleGattCharacteristicNode> = emptyList(),
    val includedServiceUuids: List<String> = emptyList(),
)

/**
 * BLE physical layer options (API 26+ for 2M and Coded PHYs).
 */
enum class BlePhy(val label: String) {
    LE_1M("LE 1M"),
    LE_2M("LE 2M"),
    LE_CODED("LE Coded"),
}

/**
 * Lifecycle state of the GATT client connection.
 */
sealed interface BleConnectionState {
    data class Disconnected(
        val reason: String? = null,
        val statusCode: Int? = null,
    ) : BleConnectionState

    data class Connecting(
        val deviceAddress: String,
        val deviceName: String?,
    ) : BleConnectionState

    data class Connected(
        val deviceAddress: String,
        val deviceName: String?,
        val mtu: Int = 23,
        val rssi: Int? = null,
        val txPhy: BlePhy? = null,
        val rxPhy: BlePhy? = null,
    ) : BleConnectionState

    data class DiscoveringServices(
        val deviceAddress: String,
        val deviceName: String?,
    ) : BleConnectionState

    data class Ready(
        val deviceAddress: String,
        val deviceName: String?,
        val mtu: Int = 23,
        val rssi: Int? = null,
        val txPhy: BlePhy? = null,
        val rxPhy: BlePhy? = null,
    ) : BleConnectionState

    data class Error(
        val message: String,
        val statusCode: Int? = null,
    ) : BleConnectionState

    data class Unavailable(
        val reason: String,
    ) : BleConnectionState
}

/**
 * Event emitted when a subscribed characteristic sends a notification or indication.
 */
data class BleNotificationEvent(
    val serviceUuid: String,
    val characteristicUuid: String,
    val rawValue: ByteArray,
    val valueHex: String = rawValue.toHexString(),
    val valueUtf8: String = rawValue.toPrintableUtf8(),
    val timestampMillis: Long = System.currentTimeMillis(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BleNotificationEvent) return false
        return serviceUuid == other.serviceUuid &&
            characteristicUuid == other.characteristicUuid &&
            rawValue.contentEquals(other.rawValue) &&
            valueHex == other.valueHex &&
            valueUtf8 == other.valueUtf8 &&
            timestampMillis == other.timestampMillis
    }

    override fun hashCode(): Int {
        var result = serviceUuid.hashCode()
        result = 31 * result + characteristicUuid.hashCode()
        result = 31 * result + rawValue.contentHashCode()
        result = 31 * result + valueHex.hashCode()
        result = 31 * result + valueUtf8.hashCode()
        result = 31 * result + timestampMillis.hashCode()
        return result
    }
}

/**
 * Connected central device metadata tracked by [BleGattServerEngine].
 */
data class BleServerClientInfo(
    val address: String,
    val name: String?,
    val isSubscribedToTelemetry: Boolean = false,
    val mtu: Int = 23,
    val connectedAtMillis: Long = System.currentTimeMillis(),
    val lastNotificationSentAtMillis: Long? = null,
)

/**
 * State of the local GATT server.
 */
sealed interface BleServerState {
    data object Stopped : BleServerState
    data object Starting : BleServerState
    data class Running(val serviceUuid: String) : BleServerState
    data class Error(val message: String, val errorCode: Int? = null) : BleServerState
    data class Unsupported(val reason: String) : BleServerState
}

/**
 * Legacy & extended BLE advertising mode presets.
 */
enum class BleAdvertiseMode {
    LOW_POWER,
    BALANCED,
    LOW_LATENCY,
}

/**
 * BLE advertising TX power presets.
 */
enum class BleTxPowerLevel {
    ULTRA_LOW,
    LOW,
    MEDIUM,
    HIGH,
}

/**
 * Configuration for legacy and BLE 5.0 extended/periodic advertising.
 */
data class BleAdvertisingConfig(
    val includeDeviceName: Boolean = true,
    val includeTxPowerLevel: Boolean = true,
    val manufacturerId: Int = 0xFFFF,
    val manufacturerData: ByteArray = ByteArray(0),
    val serviceUuid: String? = BleProUuids.TELEMETRY_SERVICE_UUID.toString(),
    val serviceData: ByteArray = ByteArray(0),
    val advertiseMode: BleAdvertiseMode = BleAdvertiseMode.BALANCED,
    val txPowerLevel: BleTxPowerLevel = BleTxPowerLevel.MEDIUM,
    val isConnectable: Boolean = true,
    val timeoutMillis: Int = 0,
    val useExtendedAdvertising: Boolean = false,
    val isLegacyMode: Boolean = true,
    val primaryPhy: BlePhy = BlePhy.LE_1M,
    val secondaryPhy: BlePhy = BlePhy.LE_1M,
    val interval: Int = 400,
    val periodicAdvertisingEnabled: Boolean = false,
    val periodicInterval: Int = 80,
    val serviceSolicitationUuid: String? = null,
    val includeTransportDiscoveryData: Boolean = false,
    val transportOrgId: Int = 0x01,
    val transportDataHex: String = "0102",
    val isAnonymous: Boolean = false,
    val isDiscoverable: Boolean = true,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BleAdvertisingConfig) return false
        return includeDeviceName == other.includeDeviceName &&
            includeTxPowerLevel == other.includeTxPowerLevel &&
            manufacturerId == other.manufacturerId &&
            manufacturerData.contentEquals(other.manufacturerData) &&
            serviceUuid == other.serviceUuid &&
            serviceData.contentEquals(other.serviceData) &&
            advertiseMode == other.advertiseMode &&
            txPowerLevel == other.txPowerLevel &&
            isConnectable == other.isConnectable &&
            timeoutMillis == other.timeoutMillis &&
            useExtendedAdvertising == other.useExtendedAdvertising &&
            isLegacyMode == other.isLegacyMode &&
            primaryPhy == other.primaryPhy &&
            secondaryPhy == other.secondaryPhy &&
            interval == other.interval &&
            periodicAdvertisingEnabled == other.periodicAdvertisingEnabled &&
            periodicInterval == other.periodicInterval &&
            serviceSolicitationUuid == other.serviceSolicitationUuid &&
            includeTransportDiscoveryData == other.includeTransportDiscoveryData &&
            transportOrgId == other.transportOrgId &&
            transportDataHex == other.transportDataHex &&
            isAnonymous == other.isAnonymous &&
            isDiscoverable == other.isDiscoverable
    }

    override fun hashCode(): Int {
        var result = includeDeviceName.hashCode()
        result = 31 * result + includeTxPowerLevel.hashCode()
        result = 31 * result + manufacturerId
        result = 31 * result + manufacturerData.contentHashCode()
        result = 31 * result + (serviceUuid?.hashCode() ?: 0)
        result = 31 * result + serviceData.contentHashCode()
        result = 31 * result + advertiseMode.hashCode()
        result = 31 * result + txPowerLevel.hashCode()
        result = 31 * result + isConnectable.hashCode()
        result = 31 * result + timeoutMillis
        result = 31 * result + useExtendedAdvertising.hashCode()
        result = 31 * result + isLegacyMode.hashCode()
        result = 31 * result + primaryPhy.hashCode()
        result = 31 * result + secondaryPhy.hashCode()
        result = 31 * result + interval
        result = 31 * result + periodicAdvertisingEnabled.hashCode()
        result = 31 * result + periodicInterval
        result = 31 * result + (serviceSolicitationUuid?.hashCode() ?: 0)
        result = 31 * result + includeTransportDiscoveryData.hashCode()
        result = 31 * result + transportOrgId
        result = 31 * result + transportDataHex.hashCode()
        result = 31 * result + isAnonymous.hashCode()
        result = 31 * result + isDiscoverable.hashCode()
        return result
    }
}

/**
 * Hardware advertising capabilities reported by the device's Bluetooth adapter.
 */
data class BleAdvertisingCapabilities(
    val isBluetoothAvailable: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val isMultipleAdvertisementSupported: Boolean = false,
    val isExtendedAdvertisingSupported: Boolean = false,
    val isLe2MPhySupported: Boolean = false,
    val isLeCodedPhySupported: Boolean = false,
    val isPeriodicAdvertisingSupported: Boolean = false,
    val maxAdvertisingDataLength: Int = 31,
    val adapterModernSummary: String = "",
)

/**
 * State of the BLE advertiser.
 */
sealed interface BleAdvertisingState {
    data object Idle : BleAdvertisingState
    data object Starting : BleAdvertisingState
    data class Active(
        val isExtended: Boolean,
        val txPowerDbm: Int? = null,
        val periodicActive: Boolean = false,
    ) : BleAdvertisingState

    data class Error(
        val message: String,
        val errorCode: Int? = null,
    ) : BleAdvertisingState

    data class Unsupported(
        val reason: String,
    ) : BleAdvertisingState
}

/**
 * Structured diagnostic log entry for BLE Pro client, server, and advertiser operations.
 */
data class BleGattLogEntry(
    val timestampMillis: Long = System.currentTimeMillis(),
    val tag: String,
    val message: String,
    val payloadHex: String? = null,
)

/**
 * Formats a [ByteArray] as space-separated uppercase hexadecimal bytes.
 */
fun ByteArray.toHexString(): String {
    if (isEmpty()) return ""
    return joinToString(" ") { byte -> "%02X".format(byte.toInt() and 0xFF) }
}

/**
 * Formats a [ByteArray] as printable UTF-8 text, replacing control characters with '.'.
 */
fun ByteArray.toPrintableUtf8(): String {
    if (isEmpty()) return ""
    return String(this, Charsets.UTF_8).map { ch ->
        if (ch.isISOControl() && ch != '\n' && ch != '\r' && ch != '\t') '.' else ch
    }.joinToString("")
}
