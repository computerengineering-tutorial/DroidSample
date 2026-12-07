package com.example.droidsample.storagepro

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.mtp.MtpConstants
import android.mtp.MtpDevice
import android.mtp.MtpDeviceInfo
import android.mtp.MtpEvent
import android.mtp.MtpObjectInfo
import android.mtp.MtpStorageInfo
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Inspects attached USB MTP (Media Transfer Protocol) devices using [UsbManager],
 * [MtpDevice], [MtpDeviceInfo], [MtpStorageInfo], [MtpObjectInfo], [MtpConstants],
 * and [MtpEvent].
 *
 * Gracefully reports an empty list when no USB MTP devices are connected or when
 * USB host permission has not yet been granted.
 */
class MtpStorageInspector(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val usbManager: UsbManager? = appContext.getSystemService(UsbManager::class.java)

    private val _inspectionState = MutableStateFlow(MtpInspectionState())

    /** Observable MTP device scan state for UI binding. */
    val inspectionState: StateFlow<MtpInspectionState> = _inspectionState.asStateFlow()

    /**
     * Scans all currently attached [UsbDevice]s via [UsbManager.getDeviceList] and
     * opens permitted devices with [MtpDevice.open] to inspect [MtpDeviceInfo],
     * [MtpStorageInfo], and root [MtpObjectInfo] entries.
     */
    suspend fun scanMtpDevices(): MtpInspectionState = withContext(Dispatchers.IO) {
        _inspectionState.value = _inspectionState.value.copy(
            isScanning = true,
            statusMessage = "Scanning USB host devices for MTP...",
        )

        val manager = usbManager
        if (manager == null) {
            val state = MtpInspectionState(
                devices = emptyList(),
                isScanning = false,
                statusMessage = "UsbManager system service unavailable on this device.",
            )
            _inspectionState.value = state
            return@withContext state
        }

        val usbDevices = runCatching { manager.deviceList.values.toList() }.getOrDefault(emptyList())
        if (usbDevices.isEmpty()) {
            val state = MtpInspectionState(
                devices = emptyList(),
                isScanning = false,
                statusMessage = "No USB devices attached. Connect an MTP camera/device via USB OTG.",
            )
            _inspectionState.value = state
            return@withContext state
        }

        val snapshots = usbDevices.map { usbDevice ->
            inspectUsbDevice(manager, usbDevice)
        }

        val state = MtpInspectionState(
            devices = snapshots,
            isScanning = false,
            statusMessage = "Found ${snapshots.size} USB device(s) • " +
                "${snapshots.count { it.hasUsbPermission }} permitted for MTP.",
        )
        _inspectionState.value = state
        state
    }

    /**
     * Probes the latest [MtpEvent] on the first permitted attached MTP device using
     * [MtpDevice.readEvent] with a pre-cancelled/timed [CancellationSignal] so the call
     * never blocks indefinitely on idle devices.
     */
    suspend fun probeMtpEvent(): String = withContext(Dispatchers.IO) {
        val manager = usbManager ?: return@withContext "UsbManager unavailable"
        val target = manager.deviceList.values.firstOrNull { manager.hasPermission(it) }
            ?: return@withContext "No permitted USB MTP device attached to probe events."

        val mtpDevice = MtpDevice(target)
        val connection = manager.openDevice(target)
            ?: return@withContext "Unable to open UsbDeviceConnection for ${target.deviceName}"

        try {
            if (!mtpDevice.open(connection)) {
                return@withContext "MtpDevice.open returned false for ${target.deviceName}"
            }
            val signal = CancellationSignal()
            signal.cancel()
            val eventResult = runCatching {
                val event: MtpEvent = mtpDevice.readEvent(signal)
                "MtpEvent code=0x${event.eventCode.toString(16)}, " +
                    "storage=0x${event.storageId.toString(16)}, " +
                    "handle=${event.objectHandle}, tx=${event.transactionId}"
            }
            eventResult.getOrElse { err ->
                "MtpEvent probe cancelled/idle (${err.javaClass.simpleName}: ${err.message})"
            }
        } finally {
            runCatching { mtpDevice.close() }
        }
    }

    /**
     * Returns a human-readable summary of key [MtpConstants] format and protection codes
     * used during MTP object inspection.
     */
    fun getMtpConstantsSummary(): String = buildString {
        append("ASSOC=0x${MtpConstants.FORMAT_ASSOCIATION.toString(16)}")
        append(" • JPEG=0x${MtpConstants.FORMAT_EXIF_JPEG.toString(16)}")
        append(" • MP4=0x${MtpConstants.FORMAT_MP4_CONTAINER.toString(16)}")
        append(" • PROT_NONE=${MtpConstants.PROTECTION_STATUS_NONE}")
    }

    private fun inspectUsbDevice(manager: UsbManager, usbDevice: UsbDevice): MtpDeviceSnapshot {
        val hasPerm = manager.hasPermission(usbDevice)
        val mtpDevice = MtpDevice(usbDevice)
        if (!hasPerm) {
            return MtpDeviceSnapshot(
                deviceId = mtpDevice.deviceId,
                deviceName = mtpDevice.deviceName,
                hasUsbPermission = false,
                manufacturer = usbDevice.manufacturerName.orEmpty(),
                model = usbDevice.productName.orEmpty(),
                version = "",
                serialNumber = "",
                supportsGetDeviceInfo = false,
                supportsObjectAddedEvent = false,
                supportedOperationsCount = 0,
                supportedEventsCount = 0,
                storages = emptyList(),
            )
        }

        val connection = manager.openDevice(usbDevice) ?: return MtpDeviceSnapshot(
            deviceId = mtpDevice.deviceId,
            deviceName = mtpDevice.deviceName,
            hasUsbPermission = true,
            manufacturer = usbDevice.manufacturerName.orEmpty(),
            model = usbDevice.productName.orEmpty(),
            version = "Connection failed",
            serialNumber = "",
            supportsGetDeviceInfo = false,
            supportsObjectAddedEvent = false,
            supportedOperationsCount = 0,
            supportedEventsCount = 0,
            storages = emptyList(),
        )

        return try {
            if (!mtpDevice.open(connection)) {
                return MtpDeviceSnapshot(
                    deviceId = mtpDevice.deviceId,
                    deviceName = mtpDevice.deviceName,
                    hasUsbPermission = true,
                    manufacturer = usbDevice.manufacturerName.orEmpty(),
                    model = usbDevice.productName.orEmpty(),
                    version = "Not an MTP interface",
                    serialNumber = "",
                    supportsGetDeviceInfo = false,
                    supportsObjectAddedEvent = false,
                    supportedOperationsCount = 0,
                    supportedEventsCount = 0,
                    storages = emptyList(),
                )
            }

            val devInfo: MtpDeviceInfo? = runCatching { mtpDevice.deviceInfo }.getOrNull()
            val storageIds: IntArray = runCatching { mtpDevice.storageIds }.getOrNull() ?: intArrayOf()
            val storages = storageIds.toList().mapNotNull { storageId ->
                inspectStorage(mtpDevice, storageId)
            }

            MtpDeviceSnapshot(
                deviceId = mtpDevice.deviceId,
                deviceName = mtpDevice.deviceName,
                hasUsbPermission = true,
                manufacturer = devInfo?.manufacturer.orEmpty(),
                model = devInfo?.model.orEmpty(),
                version = devInfo?.version.orEmpty(),
                serialNumber = devInfo?.serialNumber.orEmpty(),
                supportsGetDeviceInfo = devInfo?.isOperationSupported(MtpConstants.OPERATION_GET_DEVICE_INFO) == true,
                supportsObjectAddedEvent = devInfo?.isEventSupported(MtpEvent.EVENT_OBJECT_ADDED) == true,
                supportedOperationsCount = devInfo?.operationsSupported?.size ?: 0,
                supportedEventsCount = devInfo?.eventsSupported?.size ?: 0,
                storages = storages,
            )
        } finally {
            runCatching { mtpDevice.close() }
        }
    }

    private fun inspectStorage(mtpDevice: MtpDevice, storageId: Int): MtpStorageSnapshot? {
        val storageInfo: MtpStorageInfo = runCatching { mtpDevice.getStorageInfo(storageId) }.getOrNull()
            ?: return null
        val handles: IntArray = runCatching {
            mtpDevice.getObjectHandles(storageId, 0, -1)
        }.getOrNull() ?: intArrayOf()

        val sampleObjects = handles.take(10).mapNotNull { handle ->
            val obj: MtpObjectInfo = runCatching { mtpDevice.getObjectInfo(handle) }.getOrNull()
                ?: return@mapNotNull null
            val hasThumb = runCatching { mtpDevice.getThumbnail(handle)?.isNotEmpty() == true }.getOrDefault(false)
            MtpObjectSnapshot(
                objectHandle = obj.objectHandle,
                storageId = obj.storageId,
                name = obj.name.orEmpty(),
                format = obj.format,
                isAbstractObject = MtpConstants.isAbstractObject(obj.format),
                compressedSizeBytes = obj.compressedSizeLong,
                dateCreatedSec = obj.dateCreated,
                dateModifiedSec = obj.dateModified,
                protectionStatus = obj.protectionStatus,
                parentHandle = obj.parent,
                hasThumbnail = hasThumb,
            )
        }

        return MtpStorageSnapshot(
            storageId = storageInfo.storageId,
            description = storageInfo.description.orEmpty(),
            volumeIdentifier = storageInfo.volumeIdentifier.orEmpty(),
            maxCapacityBytes = storageInfo.maxCapacity,
            freeSpaceBytes = storageInfo.freeSpace,
            objectCount = handles.size,
            sampleObjects = sampleObjects,
        )
    }
}
