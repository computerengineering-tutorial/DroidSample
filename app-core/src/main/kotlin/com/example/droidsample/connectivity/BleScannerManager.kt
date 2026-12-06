package com.example.droidsample.connectivity

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** Structured representation of fields decoded from a BLE advertisement scan record. */
data class BleParsedScanRecord(
    val advertiseFlags: Int = -1,
    val serviceUuids: List<UUID> = emptyList(),
    val serviceSolicitationUuids: List<UUID> = emptyList(),
    val serviceData: Map<UUID, ByteArray> = emptyMap(),
    val manufacturerSpecificData: Map<Int, ByteArray> = emptyMap(),
    val advertisingDataMap: Map<Int, ByteArray> = emptyMap(),
    val txPowerLevel: Int? = null,
    val deviceName: String? = null
)

/** Parses raw BLE advertisement payload bytes into a [BleParsedScanRecord]. */
object BleScanRecordParser {
    private const val BASE_UUID_FORMAT = "%08x-0000-1000-8000-00805f9b34fb"

    fun parseFromBytes(bytes: ByteArray?): BleParsedScanRecord {
        if (bytes == null || bytes.isEmpty()) return BleParsedScanRecord()

        var advertiseFlags = -1
        val serviceUuids = mutableListOf<UUID>()
        val serviceData = mutableMapOf<UUID, ByteArray>()
        val manufacturerData = mutableMapOf<Int, ByteArray>()
        var txPowerLevel: Int? = null
        var localName: String? = null

        var index = 0
        while (index < bytes.size) {
            val length = bytes[index++].toInt() and 0xFF
            if (length == 0) break
            if (index + length > bytes.size) break

            val type = bytes[index++].toInt() and 0xFF
            val dataLength = length - 1

            when (type) {
                0x01 -> { // Flags
                    if (dataLength >= 1) {
                        advertiseFlags = bytes[index].toInt() and 0xFF
                    }
                }
                0x02, 0x03 -> { // Incomplete / Complete 16-bit Service UUIDs
                    parseUuids(bytes, index, dataLength, 2, serviceUuids)
                }
                0x04, 0x05 -> { // Incomplete / Complete 32-bit Service UUIDs
                    parseUuids(bytes, index, dataLength, 4, serviceUuids)
                }
                0x06, 0x07 -> { // Incomplete / Complete 128-bit Service UUIDs
                    parseUuids(bytes, index, dataLength, 16, serviceUuids)
                }
                0x08, 0x09 -> { // Shortened / Complete Local Name
                    localName = String(bytes, index, dataLength, Charsets.UTF_8)
                }
                0x0A -> { // TX Power Level
                    if (dataLength >= 1) {
                        txPowerLevel = bytes[index].toInt()
                    }
                }
                0x16 -> { // Service Data - 16 bit UUID
                    if (dataLength >= 2) {
                        val uuid16 = (bytes[index].toInt() and 0xFF) or ((bytes[index + 1].toInt() and 0xFF) shl 8)
                        val uuid = from16BitUuid(uuid16)
                        val payload = bytes.copyOfRange(index + 2, index + dataLength)
                        serviceData[uuid] = payload
                    }
                }
                0xFF -> { // Manufacturer Specific Data
                    if (dataLength >= 2) {
                        val companyId = (bytes[index].toInt() and 0xFF) or
                                ((bytes[index + 1].toInt() and 0xFF) shl 8)
                        val data = bytes.copyOfRange(index + 2, index + dataLength)
                        manufacturerData[companyId] = data
                    }
                }
            }
            index += dataLength
        }

        return BleParsedScanRecord(
            advertiseFlags = advertiseFlags,
            serviceUuids = serviceUuids,
            serviceData = serviceData,
            manufacturerSpecificData = manufacturerData,
            txPowerLevel = txPowerLevel,
            deviceName = localName
        )
    }

    fun from16BitUuid(value: Int): UUID {
        return UUID.fromString(String.format(BASE_UUID_FORMAT, value and 0xFFFF))
    }

    private fun parseUuids(
        data: ByteArray,
        offset: Int,
        len: Int,
        uuidSize: Int,
        outList: MutableList<UUID>
    ) {
        var current = offset
        val end = offset + len
        while (current + uuidSize <= end) {
            when (uuidSize) {
                2 -> {
                    val uuid16 = (data[current].toInt() and 0xFF) or
                            ((data[current + 1].toInt() and 0xFF) shl 8)
                    outList.add(from16BitUuid(uuid16))
                }
                4 -> {
                    val uuid32 = (data[current].toLong() and 0xFF) or
                            ((data[current + 1].toLong() and 0xFF) shl 8) or
                            ((data[current + 2].toLong() and 0xFF) shl 16) or
                            ((data[current + 3].toLong() and 0xFF) shl 24)
                    val uuidStr = String.format("%08x-0000-1000-8000-00805f9b34fb", uuid32)
                    outList.add(UUID.fromString(uuidStr))
                }
                16 -> {
                    val bb = ByteBuffer.wrap(data, current, 16).order(ByteOrder.LITTLE_ENDIAN)
                    val lsb = bb.long
                    val msb = bb.long
                    outList.add(UUID(msb, lsb))
                }
            }
            current += uuidSize
        }
    }
}

/** Represents a BLE device discovered during scanning along with its RSSI, timestamp, and parsed scan record. */
data class BleDiscoveredDevice(
    val device: BluetoothDevice,
    val name: String,
    val address: String,
    val rssi: Int,
    val timestampNanos: Long,
    val parsedRecord: BleParsedScanRecord,
    val scanResultSummary: String = ""
)

/** BLE scan power/latency modes mapped to Android [ScanSettings] constants. */
enum class BleScanMode(val androidMode: Int) {
    LOW_LATENCY(ScanSettings.SCAN_MODE_LOW_LATENCY),
    BALANCED(ScanSettings.SCAN_MODE_BALANCED),
    LOW_POWER(ScanSettings.SCAN_MODE_LOW_POWER)
}

/** Manages BLE device scanning via [BluetoothLeScanner] and exposes discovered devices and scan state as [StateFlow]s. */
class BleScannerManager(context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val bleScanner: BluetoothLeScanner?
        get() = bluetoothAdapter?.bluetoothLeScanner

    private val _isScanning = MutableStateFlow(false)
    /** Whether a BLE scan is currently active. */
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanResults = MutableStateFlow<List<BleDiscoveredDevice>>(emptyList())
    /** List of discovered BLE devices updated in real time during scanning. */
    val scanResults: StateFlow<List<BleDiscoveredDevice>> = _scanResults.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    /** Latest scan error message, or `null` if none. */
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _activeFilterSummary = MutableStateFlow<String?>(null)
    /** Diagnostic summary of the active [ScanFilter] configuration. */
    val activeFilterSummary: StateFlow<String?> = _activeFilterSummary.asStateFlow()

    private val _activeSettingsSummary = MutableStateFlow<String?>(null)
    /** Diagnostic summary of the active [ScanSettings] configuration. */
    val activeSettingsSummary: StateFlow<String?> = _activeSettingsSummary.asStateFlow()

    private var currentScanFilter: ScanFilter? = null

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            result ?: return
            val rawBytes = result.scanRecord?.bytes
            val parsedRecord = if (rawBytes != null) {
                BleScanRecordParser.parseFromBytes(rawBytes)
            } else {
                convertNativeScanRecord(result.scanRecord)
            }

            val deviceName = result.device?.name
                ?: parsedRecord.deviceName
                ?: "Unknown BLE Device"

            val item = BleDiscoveredDevice(
                device = result.device,
                name = deviceName,
                address = result.device.address ?: "00:00:00:00:00:00",
                rssi = result.rssi,
                timestampNanos = result.timestampNanos,
                parsedRecord = parsedRecord,
                scanResultSummary = summarizeScanResult(result, currentScanFilter)
            )

            _scanResults.update { list ->
                val existingIndex = list.indexOfFirst { it.address == item.address }
                if (existingIndex >= 0) {
                    list.toMutableList().apply { set(existingIndex, item) }
                } else {
                    list + item
                }
            }
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>?) {
            results?.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, it) }
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            _errorMessage.value = when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "Scan already started"
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "Application registration failed"
                SCAN_FAILED_FEATURE_UNSUPPORTED -> "BLE Scan unsupported on this device"
                SCAN_FAILED_INTERNAL_ERROR -> "Internal BLE scan error"
                else -> "BLE Scan failed with code: $errorCode"
            }
        }
    }

    /** Starts a BLE scan with optional [ScanFilter] and [ScanSettings] parameters (including API 26–34+ options). */
    @SuppressLint("MissingPermission")
    fun startScan(
        mode: BleScanMode = BleScanMode.BALANCED,
        serviceUuidFilter: UUID? = null,
        solicitationUuidFilter: UUID? = null,
        nameFilter: String? = null,
        addressFilter: String? = null,
        manufacturerIdFilter: Int? = null,
        advertisingDataTypeFilter: Int? = null,
        advertisingDataBytes: ByteArray? = null,
        autoBatch: Boolean = false,
        useAllSupportedPhy: Boolean = false
    ): Boolean {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _errorMessage.value = "Bluetooth is not enabled"
            return false
        }
        val scanner = bleScanner
        if (scanner == null) {
            _errorMessage.value = "BLE Scanner not available"
            return false
        }

        _errorMessage.value = null
        val filters = mutableListOf<ScanFilter>()
        val filterBuilder = ScanFilter.Builder()
        var hasFilter = false

        if (serviceUuidFilter != null) {
            filterBuilder.setServiceUuid(ParcelUuid(serviceUuidFilter))
            hasFilter = true
        }
        if (solicitationUuidFilter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            filterBuilder.setServiceSolicitationUuid(ParcelUuid(solicitationUuidFilter))
            hasFilter = true
        }
        if (!nameFilter.isNullOrBlank()) {
            filterBuilder.setDeviceName(nameFilter)
            hasFilter = true
        }
        if (!addressFilter.isNullOrBlank() && BluetoothAdapter.checkBluetoothAddress(addressFilter)) {
            filterBuilder.setDeviceAddress(addressFilter)
            hasFilter = true
        }
        if (manufacturerIdFilter != null) {
            filterBuilder.setManufacturerData(manufacturerIdFilter, byteArrayOf())
            hasFilter = true
        }
        if (advertisingDataTypeFilter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val payload = advertisingDataBytes ?: byteArrayOf()
            val mask = ByteArray(payload.size) { 0xFF.toByte() }
            filterBuilder.setAdvertisingDataTypeWithData(advertisingDataTypeFilter, payload, mask)
            hasFilter = true
        }
        if (hasFilter) {
            val builtFilter = filterBuilder.build()
            filters.add(builtFilter)
            currentScanFilter = builtFilter
            _activeFilterSummary.value = summarizeScanFilter(builtFilter)
        } else {
            currentScanFilter = null
            _activeFilterSummary.value = "No ScanFilter (all advertisements)"
        }

        val settingsBuilder = ScanSettings.Builder()
            .setScanMode(mode.androidMode)
        if (autoBatch && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            settingsBuilder
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES_AUTO_BATCH)
                .setReportDelay(ScanSettings.AUTO_BATCH_MIN_REPORT_DELAY_MILLIS)
        } else {
            settingsBuilder.setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
        }
        if (useAllSupportedPhy && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settingsBuilder
                .setLegacy(false)
                .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
        }
        val settings = settingsBuilder.build()
        _activeSettingsSummary.value = summarizeScanSettings(settings)

        return try {
            scanner.startScan(filters, settings, scanCallback)
            _isScanning.value = true
            true
        } catch (e: SecurityException) {
            _errorMessage.value = "Missing BLUETOOTH_SCAN permission: ${e.message}"
            false
        } catch (e: Exception) {
            _errorMessage.value = "Failed to start BLE scan: ${e.message}"
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!_isScanning.value) return
        val scanner = bleScanner ?: return
        try {
            scanner.stopScan(scanCallback)
        } catch (_: Exception) {
        } finally {
            _isScanning.value = false
        }
    }

    /**
     * Flushes pending batched BLE scan results from the controller via
     * [BluetoothLeScanner.flushPendingScanResults].
     */
    @SuppressLint("MissingPermission")
    fun flushPendingScanResults(): Boolean {
        if (!_isScanning.value) return false
        val scanner = bleScanner ?: return false
        return try {
            scanner.flushPendingScanResults(scanCallback)
            true
        } catch (e: Exception) {
            _errorMessage.value = "Failed to flush pending scan results: ${e.message}"
            false
        }
    }

    /** Clears the current list of discovered BLE devices. */
    fun clearResults() {
        _scanResults.value = emptyList()
    }

    private fun summarizeScanResult(result: ScanResult, activeFilter: ScanFilter?): String {
        val filterMatch = activeFilter?.matches(result)?.let { "match=$it" } ?: "match=N/A"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val dataStatusLabel = when (result.dataStatus) {
                ScanResult.DATA_COMPLETE -> "COMPLETE"
                ScanResult.DATA_TRUNCATED -> "TRUNCATED"
                else -> "${result.dataStatus}"
            }
            val txLabel = if (result.txPower == ScanResult.TX_POWER_NOT_PRESENT) "N/A" else "${result.txPower}dBm"
            val sidLabel = if (result.advertisingSid == ScanResult.SID_NOT_PRESENT) "N/A" else "${result.advertisingSid}"
            val perLabel = if (result.periodicAdvertisingInterval == ScanResult.PERIODIC_INTERVAL_NOT_PRESENT) {
                "N/A"
            } else {
                "${result.periodicAdvertisingInterval}"
            }
            "legacy=${result.isLegacy} · conn=${result.isConnectable} · phy=${result.primaryPhy}/${result.secondaryPhy} · sid=$sidLabel · tx=$txLabel · per=$perLabel · data=$dataStatusLabel · $filterMatch"
        } else {
            "ts=${result.timestampNanos} · $filterMatch"
        }
    }

    private fun summarizeScanFilter(filter: ScanFilter): String {
        val parts = buildList {
            filter.deviceName?.let { add("name=$it") }
            filter.deviceAddress?.let { add("addr=$it") }
            filter.serviceUuid?.let { add("svc=$it (mask=${filter.serviceUuidMask != null})") }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                filter.serviceSolicitationUuid?.let {
                    add("sol=$it (mask=${filter.serviceSolicitationUuidMask != null})")
                }
            }
            if (filter.manufacturerId >= 0) {
                add("mfg=0x${filter.manufacturerId.toString(16)} (len=${filter.manufacturerData?.size ?: 0}, mask=${filter.manufacturerDataMask?.size ?: 0})")
            }
            filter.serviceDataUuid?.let {
                add("svcData=$it (len=${filter.serviceData?.size ?: 0}, mask=${filter.serviceDataMask?.size ?: 0})")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && filter.advertisingDataType >= 0) {
                add("adType=0x${filter.advertisingDataType.toString(16)} (len=${filter.advertisingData?.size ?: 0}, mask=${filter.advertisingDataMask?.size ?: 0})")
            }
        }
        return if (parts.isEmpty()) filter.toString() else parts.joinToString(" · ")
    }

    private fun summarizeScanSettings(settings: ScanSettings): String {
        val legacyStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "legacy=${settings.legacy} · phy=${settings.phy}" else "legacy=true"
        return "mode=${settings.scanMode} · cb=${settings.callbackType} · delay=${settings.reportDelayMillis}ms · type=${settings.scanResultType} · $legacyStr"
    }

    private fun convertNativeScanRecord(record: ScanRecord?): BleParsedScanRecord {
        record ?: return BleParsedScanRecord()
        val uuids = record.serviceUuids?.map { it.uuid } ?: emptyList()
        val manufacturerData = mutableMapOf<Int, ByteArray>()
        val recordManufacturerData = record.manufacturerSpecificData
        if (recordManufacturerData != null) {
            for (i in 0 until recordManufacturerData.size()) {
                val key = recordManufacturerData.keyAt(i)
                val value = recordManufacturerData.valueAt(i)
                if (value != null) {
                    manufacturerData[key] = value
                }
            }
        }

        val serviceDataMap = mutableMapOf<UUID, ByteArray>()
        record.serviceData.forEach { (parcelUuid, bytes) ->
            if (parcelUuid != null && bytes != null) {
                serviceDataMap[parcelUuid.uuid] = bytes
            }
        }

        val advertisingDataMap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            record.advertisingDataMap.mapValues { it.value.copyOf() }
        } else {
            emptyMap()
        }
        val solicitationUuids = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            record.serviceSolicitationUuids.map { it.uuid }
        } else {
            emptyList()
        }

        return BleParsedScanRecord(
            advertiseFlags = record.advertiseFlags,
            serviceUuids = uuids,
            serviceSolicitationUuids = solicitationUuids,
            serviceData = serviceDataMap,
            manufacturerSpecificData = manufacturerData,
            advertisingDataMap = advertisingDataMap,
            txPowerLevel = record.txPowerLevel,
            deviceName = record.deviceName
        )
    }
}
