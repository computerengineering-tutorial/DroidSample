package com.example.droidsample.connectivity

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbConfiguration
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import android.os.Build
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/** Data transfer direction of a USB endpoint relative to the host. */
enum class UsbEndpointDirection {
    IN,
    OUT;

    companion object {
        fun fromInt(direction: Int): UsbEndpointDirection = when (direction) {
            UsbConstants.USB_DIR_IN -> IN
            else -> OUT
        }
    }
}

/** USB endpoint transfer type mapped from [UsbConstants]. */
enum class UsbEndpointKind {
    BULK,
    INTERRUPT,
    CONTROL,
    ISOCHRONOUS,
    UNKNOWN;

    companion object {
        fun fromInt(type: Int): UsbEndpointKind = when (type) {
            UsbConstants.USB_ENDPOINT_XFER_BULK -> BULK
            UsbConstants.USB_ENDPOINT_XFER_INT -> INTERRUPT
            UsbConstants.USB_ENDPOINT_XFER_CONTROL -> CONTROL
            UsbConstants.USB_ENDPOINT_XFER_ISOC -> ISOCHRONOUS
            else -> UNKNOWN
        }
    }
}

/** Descriptor details for a single USB endpoint on an interface. */
data class UsbEndpointSpec(
    val address: Int,
    val endpointNumber: Int,
    val direction: UsbEndpointDirection,
    val kind: UsbEndpointKind,
    val maxPacketSize: Int,
    val interval: Int
)

/** Descriptor details for a USB interface and its associated endpoints. */
data class UsbInterfaceSpec(
    val id: Int,
    val name: String?,
    val interfaceClass: Int,
    val interfaceSubclass: Int,
    val interfaceProtocol: Int,
    val className: String,
    val endpoints: List<UsbEndpointSpec>
)

/** Descriptor details for a [UsbConfiguration] on an attached USB device. */
data class UsbConfigurationSpec(
    val id: Int,
    val name: String?,
    val maxPowerMa: Int,
    val isSelfPowered: Boolean,
    val isRemoteWakeup: Boolean,
    val interfaceCount: Int,
)

/** Snapshot of an attached USB device, including identifiers, permission status, configurations, and parsed interfaces. */
data class UsbDeviceItem(
    val deviceId: Int,
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val deviceClass: Int,
    val deviceSubclass: Int,
    val deviceProtocol: Int,
    val className: String,
    val manufacturerName: String?,
    val productName: String?,
    val serialNumber: String?,
    val hasPermission: Boolean,
    val configurations: List<UsbConfigurationSpec> = emptyList(),
    val interfaces: List<UsbInterfaceSpec>,
    val rawDevice: UsbDevice
) {
    val vidHex: String = "0x%04X".format(vendorId)
    val pidHex: String = "0x%04X".format(productId)
}

/** Snapshot of an attached USB accessory and its permission state. */
data class UsbAccessoryItem(
    val manufacturer: String,
    val model: String,
    val description: String?,
    val version: String?,
    val uri: String?,
    val serial: String?,
    val hasPermission: Boolean,
    val rawAccessory: UsbAccessory
)

/** Manages USB Host mode device enumeration, permission requests, and attach/detach events via [UsbManager]. */
class UsbHostManager(private val context: Context) {

    companion object {
        const val ACTION_USB_PERMISSION = "com.example.droidsample.USB_PERMISSION"

        fun resolveUsbClassName(usbClass: Int): String = when (usbClass) {
            UsbConstants.USB_CLASS_APP_SPEC -> "Application Specific"
            UsbConstants.USB_CLASS_AUDIO -> "Audio"
            UsbConstants.USB_CLASS_CDC_DATA -> "CDC Data"
            UsbConstants.USB_CLASS_COMM -> "Communication"
            UsbConstants.USB_CLASS_CONTENT_SEC -> "Content Security"
            UsbConstants.USB_CLASS_CSCID -> "Smart Card"
            UsbConstants.USB_CLASS_HID -> "Human Interface Device (HID)"
            UsbConstants.USB_CLASS_HUB -> "Hub"
            UsbConstants.USB_CLASS_MASS_STORAGE -> "Mass Storage"
            UsbConstants.USB_CLASS_MISC -> "Miscellaneous"
            UsbConstants.USB_CLASS_PHYSICA -> "Physical"
            UsbConstants.USB_CLASS_PRINTER -> "Printer"
            UsbConstants.USB_CLASS_STILL_IMAGE -> "Still Image"
            UsbConstants.USB_CLASS_VENDOR_SPEC -> "Vendor Specific"
            UsbConstants.USB_CLASS_VIDEO -> "Video"
            UsbConstants.USB_CLASS_WIRELESS_CONTROLLER -> "Wireless Controller"
            else -> "Unknown (Class 0x%02X)".format(usbClass)
        }
    }

    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _devices = MutableStateFlow<List<UsbDeviceItem>>(emptyList())
    val devices: StateFlow<List<UsbDeviceItem>> = _devices.asStateFlow()

    private val _accessories = MutableStateFlow<List<UsbAccessoryItem>>(emptyList())
    val accessories: StateFlow<List<UsbAccessoryItem>> = _accessories.asStateFlow()

    private val _statusLogs = MutableStateFlow<List<String>>(emptyList())
    val statusLogs: StateFlow<List<String>> = _statusLogs.asStateFlow()

    private var isReceiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            intent ?: return
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device: UsbDevice? = getDeviceFromIntent(intent)
                    log("USB Device attached: ${device?.deviceName}")
                    refreshDevices()
                }

                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device: UsbDevice? = getDeviceFromIntent(intent)
                    log("USB Device detached: ${device?.deviceName}")
                    refreshDevices()
                }

                UsbManager.ACTION_USB_ACCESSORY_ATTACHED -> {
                    val accessory: UsbAccessory? = getAccessoryFromIntent(intent)
                    log("USB Accessory attached: ${accessory?.model}")
                    refreshAccessories()
                }

                UsbManager.ACTION_USB_ACCESSORY_DETACHED -> {
                    val accessory: UsbAccessory? = getAccessoryFromIntent(intent)
                    log("USB Accessory detached: ${accessory?.model}")
                    refreshAccessories()
                }

                ACTION_USB_PERMISSION -> {
                    synchronized(this) {
                        val device: UsbDevice? = getDeviceFromIntent(intent)
                        val accessory: UsbAccessory? = getAccessoryFromIntent(intent)
                        val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                        when {
                            device != null && granted -> log("USB Permission GRANTED for ${device.deviceName}")
                            device != null -> log("USB Permission DENIED for ${device.deviceName}")
                            accessory != null && granted -> log("USB Accessory Permission GRANTED for ${accessory.model}")
                            accessory != null -> log("USB Accessory Permission DENIED for ${accessory.model}")
                            else -> log("USB Permission result received (granted=$granted)")
                        }
                        refreshDevices()
                        refreshAccessories()
                    }
                }
            }
        }
    }

    init {
        registerReceiver()
        refreshDevices()
        refreshAccessories()
    }

    fun registerReceiver() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(UsbManager.ACTION_USB_ACCESSORY_ATTACHED)
            addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(usbReceiver, filter)
        }
        isReceiverRegistered = true
    }

    fun unregisterReceiver() {
        if (!isReceiverRegistered) return
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: IllegalArgumentException) {
        } finally {
            isReceiverRegistered = false
        }
    }

    fun refreshDevices() {
        val manager = usbManager
        if (manager == null) {
            log("UsbManager is null on this device.")
            _devices.value = emptyList()
            return
        }

        val deviceMap = manager.deviceList
        val parsedList = deviceMap.values.map { usbDevice ->
            mapToDeviceItem(manager, usbDevice)
        }
        _devices.value = parsedList
        log("Enumerated ${parsedList.size} USB device(s).")
    }

    fun requestPermission(device: UsbDevice) {
        val manager = usbManager ?: return
        if (manager.hasPermission(device)) {
            log("Permission already held for ${device.deviceName}")
            refreshDevices()
            return
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val permissionIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags
        )
        manager.requestPermission(device, permissionIntent)
        log("Requested USB permission for ${device.deviceName}")
    }

    /**
     * Enumerates currently attached USB accessories via [UsbManager.getAccessoryList]
     * and updates [accessories].
     */
    fun refreshAccessories() {
        val manager = usbManager
        if (manager == null) {
            _accessories.value = emptyList()
            return
        }
        val list = manager.accessoryList?.map { accessory ->
            UsbAccessoryItem(
                manufacturer = accessory.manufacturer,
                model = accessory.model,
                description = accessory.description,
                version = accessory.version,
                uri = accessory.uri,
                serial = accessory.serial,
                hasPermission = manager.hasPermission(accessory),
                rawAccessory = accessory
            )
        } ?: emptyList()
        _accessories.value = list
        log("Enumerated ${list.size} USB accessory(ies).")
    }

    /** Requests USB permission from the user for [accessory]. */
    fun requestAccessoryPermission(accessory: UsbAccessory) {
        val manager = usbManager ?: return
        if (manager.hasPermission(accessory)) {
            log("Permission already held for accessory ${accessory.model}")
            refreshAccessories()
            return
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val permissionIntent = PendingIntent.getBroadcast(
            context,
            1,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags
        )
        manager.requestPermission(accessory, permissionIntent)
        log("Requested USB permission for accessory ${accessory.model}")
    }

    /**
     * Opens a [ParcelFileDescriptor] for communicating with [accessory],
     * returning `null` if permission is missing or the accessory cannot be opened.
     */
    fun openAccessory(accessory: UsbAccessory): ParcelFileDescriptor? {
        val manager = usbManager ?: return null
        if (!manager.hasPermission(accessory)) {
            log("Missing USB permission for accessory ${accessory.model}")
            return null
        }
        return try {
            manager.openAccessory(accessory)
        } catch (e: Exception) {
            log("Failed to open accessory ${accessory.model}: ${e.message}")
            null
        }
    }

    /**
     * Opens input and output streams for [accessory]. Uses [UsbManager.openAccessoryInputStream]
     * and [UsbManager.openAccessoryOutputStream] on Android 16 (API 36)+, falling back to
     * [ParcelFileDescriptor] streams on earlier versions.
     */
    fun openAccessoryStreams(accessory: UsbAccessory): Pair<InputStream, OutputStream>? {
        val manager = usbManager ?: return null
        if (!manager.hasPermission(accessory)) {
            log("Missing USB permission for accessory ${accessory.model}")
            return null
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            try {
                val input = manager.openAccessoryInputStream(accessory)
                val output = manager.openAccessoryOutputStream(accessory)
                input to output
            } catch (e: Exception) {
                log("Failed to open accessory streams: ${e.message}")
                null
            }
        } else {
            val pfd = openAccessory(accessory) ?: return null
            val input = ParcelFileDescriptor.AutoCloseInputStream(pfd)
            val output = ParcelFileDescriptor.AutoCloseOutputStream(pfd)
            input to output
        }
    }

    fun performBulkTransfer(
        device: UsbDevice,
        endpointAddress: Int,
        data: ByteArray,
        timeoutMillis: Int = 1000
    ): Result<Int> {
        val manager = usbManager ?: return Result.failure(IllegalStateException("UsbManager unavailable"))
        if (!manager.hasPermission(device)) {
            return Result.failure(SecurityException("USB Permission not granted for ${device.deviceName}"))
        }

        val connection: UsbDeviceConnection = manager.openDevice(device)
            ?: return Result.failure(IllegalStateException("Could not open UsbDeviceConnection"))

        try {
            // Find interface containing endpoint
            var targetInterface: UsbInterface? = null
            var targetEndpoint: UsbEndpoint? = null

            for (i in 0 until device.interfaceCount) {
                val iface = device.getInterface(i)
                for (j in 0 until iface.endpointCount) {
                    val ep = iface.getEndpoint(j)
                    if (ep.address == endpointAddress) {
                        targetInterface = iface
                        targetEndpoint = ep
                        break
                    }
                }
                if (targetEndpoint != null) break
            }

            if (targetInterface == null || targetEndpoint == null) {
                return Result.failure(IllegalArgumentException("Endpoint 0x%02X not found".format(endpointAddress)))
            }

            val claimed = connection.claimInterface(targetInterface, true)
            if (!claimed) {
                return Result.failure(IllegalStateException("Failed to claim USB interface ${targetInterface.id}"))
            }

            return try {
                val transferred = connection.bulkTransfer(
                    targetEndpoint,
                    data,
                    data.size,
                    timeoutMillis
                )
                if (transferred >= 0) {
                    log("Bulk transfer success: $transferred bytes")
                    Result.success(transferred)
                } else {
                    Result.failure(IllegalStateException("Bulk transfer failed with return code $transferred"))
                }
            } finally {
                connection.releaseInterface(targetInterface)
            }
        } finally {
            connection.close()
        }
    }

    /**
     * Submits an asynchronous [UsbRequest] on [endpointAddress] and awaits completion via
     * [UsbDeviceConnection.requestWait].
     */
    fun performUsbRequest(
        device: UsbDevice,
        endpointAddress: Int,
        data: ByteArray,
    ): Result<Int> {
        val manager = usbManager ?: return Result.failure(IllegalStateException("UsbManager unavailable"))
        if (!manager.hasPermission(device)) {
            return Result.failure(SecurityException("USB Permission not granted for ${device.deviceName}"))
        }
        val connection = manager.openDevice(device)
            ?: return Result.failure(IllegalStateException("Could not open UsbDeviceConnection"))

        val request = UsbRequest()
        try {
            var targetInterface: UsbInterface? = null
            var targetEndpoint: UsbEndpoint? = null
            for (i in 0 until device.interfaceCount) {
                val iface = device.getInterface(i)
                for (j in 0 until iface.endpointCount) {
                    val ep = iface.getEndpoint(j)
                    if (ep.address == endpointAddress) {
                        targetInterface = iface
                        targetEndpoint = ep
                        break
                    }
                }
                if (targetEndpoint != null) break
            }
            if (targetInterface == null || targetEndpoint == null) {
                return Result.failure(IllegalArgumentException("Endpoint 0x%02X not found".format(endpointAddress)))
            }
            if (!connection.claimInterface(targetInterface, true)) {
                return Result.failure(IllegalStateException("Failed to claim USB interface ${targetInterface.id}"))
            }
            return try {
                if (!request.initialize(connection, targetEndpoint)) {
                    return Result.failure(IllegalStateException("UsbRequest.initialize failed"))
                }
                request.clientData = "ep=0x%02X".format(endpointAddress)
                val buffer = ByteBuffer.wrap(data)
                if (!request.queue(buffer)) {
                    return Result.failure(IllegalStateException("UsbRequest.queue failed"))
                }
                val completed = connection.requestWait()
                if (completed != null) {
                    val tag = completed.clientData
                    log("UsbRequest completed (clientData=$tag) on endpoint 0x%02X (${data.size} B)".format(endpointAddress))
                    Result.success(data.size)
                } else {
                    request.cancel()
                    Result.failure(IllegalStateException("UsbDeviceConnection.requestWait returned null"))
                }
            } finally {
                request.close()
                connection.releaseInterface(targetInterface)
            }
        } finally {
            connection.close()
        }
    }

    /**
     * Opens a [UsbDeviceConnection] to inspect its native file descriptor ([UsbDeviceConnection.getFileDescriptor])
     * and raw USB descriptor bytes ([UsbDeviceConnection.getRawDescriptors]).
     */
    fun inspectConnectionDescriptors(device: UsbDevice): Result<String> {
        val manager = usbManager ?: return Result.failure(IllegalStateException("UsbManager unavailable"))
        if (!manager.hasPermission(device)) {
            return Result.failure(SecurityException("USB Permission not granted for ${device.deviceName}"))
        }
        val connection = manager.openDevice(device)
            ?: return Result.failure(IllegalStateException("Could not open UsbDeviceConnection"))
        return try {
            val fd = connection.fileDescriptor
            val raw = connection.rawDescriptors ?: ByteArray(0)
            val summary = "fd=$fd, rawDescriptors=${raw.size} B"
            log("Inspected connection for ${device.deviceName}: $summary")
            Result.success(summary)
        } finally {
            connection.close()
        }
    }

    /**
     * Executes a USB EP0 control transfer via [UsbDeviceConnection.controlTransfer]
     * (defaulting to a standard 18-byte `GET_DESCRIPTOR` device descriptor read).
     */
    fun performControlTransfer(
        device: UsbDevice,
        requestType: Int = 0x80,
        request: Int = 0x06,
        value: Int = 0x0100,
        index: Int = 0,
        length: Int = 18,
        timeoutMs: Int = 2000,
    ): Result<ByteArray> {
        val manager = usbManager ?: return Result.failure(IllegalStateException("UsbManager unavailable"))
        if (!manager.hasPermission(device)) {
            return Result.failure(SecurityException("USB Permission not granted for ${device.deviceName}"))
        }
        val connection = manager.openDevice(device)
            ?: return Result.failure(IllegalStateException("Could not open UsbDeviceConnection"))
        return try {
            val buffer = ByteArray(length)
            val transferred = connection.controlTransfer(requestType, request, value, index, buffer, length, timeoutMs)
            if (transferred >= 0) {
                log("controlTransfer(req=0x%02X) -> %d B".format(request, transferred))
                Result.success(buffer.copyOf(transferred))
            } else {
                Result.failure(IllegalStateException("controlTransfer failed (code=$transferred)"))
            }
        } finally {
            connection.close()
        }
    }

    /**
     * Applies a [UsbConfiguration] and [UsbInterface] alternate setting on [device] via
     * [UsbDeviceConnection.setConfiguration] and [UsbDeviceConnection.setInterface].
     */
    fun applyConfigurationAndInterface(
        device: UsbDevice,
        configurationIndex: Int = 0,
        interfaceIndex: Int = 0,
    ): Result<String> {
        val manager = usbManager ?: return Result.failure(IllegalStateException("UsbManager unavailable"))
        if (!manager.hasPermission(device)) {
            return Result.failure(SecurityException("USB Permission not granted for ${device.deviceName}"))
        }
        if (configurationIndex !in 0 until device.configurationCount) {
            return Result.failure(IllegalArgumentException("Configuration index $configurationIndex out of bounds"))
        }
        if (interfaceIndex !in 0 until device.interfaceCount) {
            return Result.failure(IllegalArgumentException("Interface index $interfaceIndex out of bounds"))
        }
        val connection = manager.openDevice(device)
            ?: return Result.failure(IllegalStateException("Could not open UsbDeviceConnection"))
        return try {
            val cfg = device.getConfiguration(configurationIndex)
            val iface = device.getInterface(interfaceIndex)
            val cfgOk = connection.setConfiguration(cfg)
            val claimed = connection.claimInterface(iface, true)
            val ifaceOk = if (claimed) {
                try {
                    connection.setInterface(iface)
                } finally {
                    connection.releaseInterface(iface)
                }
            } else {
                false
            }
            val summary = "setConfiguration(${cfg.id})=$cfgOk, setInterface(${iface.id})=$ifaceOk"
            log(summary)
            Result.success(summary)
        } finally {
            connection.close()
        }
    }

    private fun mapToDeviceItem(manager: UsbManager, device: UsbDevice): UsbDeviceItem {
        val hasPerm = manager.hasPermission(device)
        val configurations = mutableListOf<UsbConfigurationSpec>()
        for (c in 0 until device.configurationCount) {
            val cfg: UsbConfiguration = device.getConfiguration(c)
            configurations.add(
                UsbConfigurationSpec(
                    id = cfg.id,
                    name = cfg.name,
                    maxPowerMa = cfg.maxPower,
                    isSelfPowered = cfg.isSelfPowered,
                    isRemoteWakeup = cfg.isRemoteWakeup,
                    interfaceCount = cfg.interfaceCount,
                ),
            )
        }
        val interfaces = mutableListOf<UsbInterfaceSpec>()

        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            val endpoints = mutableListOf<UsbEndpointSpec>()
            for (j in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(j)
                endpoints.add(
                    UsbEndpointSpec(
                        address = ep.address,
                        endpointNumber = ep.endpointNumber,
                        direction = UsbEndpointDirection.fromInt(ep.direction),
                        kind = UsbEndpointKind.fromInt(ep.type),
                        maxPacketSize = ep.maxPacketSize,
                        interval = ep.interval
                    )
                )
            }
            interfaces.add(
                UsbInterfaceSpec(
                    id = iface.id,
                    name = iface.name,
                    interfaceClass = iface.interfaceClass,
                    interfaceSubclass = iface.interfaceSubclass,
                    interfaceProtocol = iface.interfaceProtocol,
                    className = resolveUsbClassName(iface.interfaceClass),
                    endpoints = endpoints
                )
            )
        }

        val manufacturer = if (hasPerm) {
            try { device.manufacturerName } catch (_: SecurityException) { null }
        } else null

        val product = if (hasPerm) {
            try { device.productName } catch (_: SecurityException) { null }
        } else null

        val serial = if (hasPerm) {
            try { device.serialNumber } catch (_: SecurityException) { null }
        } else null

        return UsbDeviceItem(
            deviceId = device.deviceId,
            deviceName = device.deviceName,
            vendorId = device.vendorId,
            productId = device.productId,
            deviceClass = device.deviceClass,
            deviceSubclass = device.deviceSubclass,
            deviceProtocol = device.deviceProtocol,
            className = resolveUsbClassName(device.deviceClass),
            manufacturerName = manufacturer,
            productName = product,
            serialNumber = serial,
            hasPermission = hasPerm,
            configurations = configurations,
            interfaces = interfaces,
            rawDevice = device
        )
    }

    private fun getDeviceFromIntent(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }

    private fun getAccessoryFromIntent(intent: Intent): UsbAccessory? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY)
        }
    }

    private fun log(msg: String) {
        val entry = "[${System.currentTimeMillis() % 100000}] $msg"
        _statusLogs.update { (listOf(entry) + it).take(50) }
    }
}
