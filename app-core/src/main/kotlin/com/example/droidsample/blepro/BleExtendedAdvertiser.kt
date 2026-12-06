package com.example.droidsample.blepro

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.PeriodicAdvertisingParameters
import android.bluetooth.le.TransportBlock
import android.bluetooth.le.TransportDiscoveryData
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Production-grade BLE Advertiser supporting both legacy [AdvertiseData]/[AdvertiseSettings]
 * and BLE 5.0 Extended & Periodic Advertising via [AdvertisingSetParameters] and
 * [AdvertisingSetCallback] on API 26+.
 */
class BleExtendedAdvertiser(
    private val context: Context,
) {
    private val _advertisingState = MutableStateFlow<BleAdvertisingState>(BleAdvertisingState.Idle)
    /** Current state of the BLE advertiser. */
    val advertisingState: StateFlow<BleAdvertisingState> = _advertisingState.asStateFlow()

    private val _capabilities = MutableStateFlow(queryCapabilities())
    /** Hardware and adapter capabilities for BLE advertising. */
    val capabilities: StateFlow<BleAdvertisingCapabilities> = _capabilities.asStateFlow()

    private val _logs = MutableStateFlow<List<BleGattLogEntry>>(emptyList())
    /** Diagnostic log entries for advertiser operations. */
    val logs: StateFlow<List<BleGattLogEntry>> = _logs.asStateFlow()

    private val _lastAdvertiseDataSummary = MutableStateFlow<String?>(null)
    /** Inspection summary of the most recently built [AdvertiseData] and [TransportDiscoveryData]. */
    val lastAdvertiseDataSummary: StateFlow<String?> = _lastAdvertiseDataSummary.asStateFlow()

    private val _lastParametersSummary = MutableStateFlow<String?>(null)
    /** Inspection summary of the most recently built [AdvertisingSetParameters]. */
    val lastParametersSummary: StateFlow<String?> = _lastParametersSummary.asStateFlow()

    @Volatile
    private var legacyCallback: AdvertiseCallback? = null

    @Volatile
    private var activeExtendedCallback: Any? = null

    @Volatile
    private var activeAdvertisingSet: Any? = null

    @Volatile
    private var currentConfig: BleAdvertisingConfig? = null

    /**
     * Re-queries Bluetooth adapter and BLE 5.0 advertising hardware capabilities.
     */
    fun refreshCapabilities(): BleAdvertisingCapabilities {
        val caps = queryCapabilities()
        _capabilities.value = caps
        return caps
    }

    /**
     * Starts either legacy BLE advertising or API 26+ extended/periodic advertising
     * according to [config].
     */
    @SuppressLint("MissingPermission")
    fun startAdvertising(config: BleAdvertisingConfig): Result<Unit> {
        if (!hasAdvertisePermission()) {
            val reason = "Missing BLUETOOTH_ADVERTISE permission"
            _advertisingState.value = BleAdvertisingState.Unsupported(reason)
            return Result.failure(SecurityException(reason))
        }

        val adapter = getEnabledAdapter()
        val advertiser = adapter?.bluetoothLeAdvertiser
        if (adapter == null || advertiser == null) {
            val reason = "BLE advertiser unavailable (Bluetooth disabled or unsupported)"
            _advertisingState.value = BleAdvertisingState.Unsupported(reason)
            return Result.failure(IllegalStateException(reason))
        }

        stopAdvertising()
        refreshCapabilities()
        currentConfig = config
        _advertisingState.value = BleAdvertisingState.Starting

        return if (config.useExtendedAdvertising) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                val reason = "BLE 5.0 Extended Advertising requires API 26+"
                _advertisingState.value = BleAdvertisingState.Unsupported(reason)
                Result.failure(UnsupportedOperationException(reason))
            } else {
                startExtendedAdvertising(advertiser, config)
            }
        } else {
            startLegacyAdvertising(advertiser, config)
        }
    }

    /**
     * Updates advertising payload data on an active API 26+ [AdvertisingSet].
     */
    @SuppressLint("MissingPermission")
    fun updateAdvertisingData(config: BleAdvertisingConfig): Result<Unit> {
        if (!hasAdvertisePermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_ADVERTISE permission"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Dynamic data update requires API 26+"))
        }
        val set = activeAdvertisingSet as? AdvertisingSet
            ?: return Result.failure(IllegalStateException("No active extended advertising set"))

        return try {
            val data = buildAdvertiseData(config)
            set.setAdvertisingData(data)
            if (config.periodicAdvertisingEnabled && !config.isLegacyMode && !config.isConnectable) {
                set.setPeriodicAdvertisingData(data)
            }
            currentConfig = config
            log("ADV", "Updated extended advertising data")
            Result.success(Unit)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Updates scan response data on an active API 26+ [AdvertisingSet] (`setScanResponseData`).
     */
    @SuppressLint("MissingPermission")
    fun updateScanResponseData(config: BleAdvertisingConfig): Result<Unit> {
        if (!hasAdvertisePermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_ADVERTISE permission"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Dynamic scan response update requires API 26+"))
        }
        val set = activeAdvertisingSet as? AdvertisingSet
            ?: return Result.failure(IllegalStateException("No active extended advertising set"))
        return try {
            val scanResponse = buildAdvertiseData(config)
            set.setScanResponseData(scanResponse)
            log("ADV", "Updated extended scan response data")
            Result.success(Unit)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Updates advertising parameters on an active API 26+ [AdvertisingSet] (`setAdvertisingParameters`).
     */
    @SuppressLint("MissingPermission")
    fun updateAdvertisingParameters(config: BleAdvertisingConfig): Result<Unit> {
        if (!hasAdvertisePermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_ADVERTISE permission"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Dynamic parameter update requires API 26+"))
        }
        val set = activeAdvertisingSet as? AdvertisingSet
            ?: return Result.failure(IllegalStateException("No active extended advertising set"))
        return try {
            val params = buildAdvertisingSetParameters(config)
            set.setAdvertisingParameters(params)
            currentConfig = config
            log("ADV", "Requested live setAdvertisingParameters update")
            Result.success(Unit)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Updates periodic advertising parameters on an active API 26+ [AdvertisingSet]
     * (`setPeriodicAdvertisingParameters`).
     */
    @SuppressLint("MissingPermission")
    fun updatePeriodicAdvertisingParameters(config: BleAdvertisingConfig): Result<Unit> {
        if (!hasAdvertisePermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_ADVERTISE permission"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Periodic parameter update requires API 26+"))
        }
        val set = activeAdvertisingSet as? AdvertisingSet
            ?: return Result.failure(IllegalStateException("No active extended advertising set"))
        return try {
            val periodicParams = PeriodicAdvertisingParameters.Builder()
                .setIncludeTxPower(config.includeTxPowerLevel)
                .setInterval(config.periodicInterval.coerceIn(MIN_PERIODIC_INTERVAL, MAX_PERIODIC_INTERVAL))
                .build()
            set.setPeriodicAdvertisingParameters(periodicParams)
            currentConfig = config
            log("ADV", "Requested live setPeriodicAdvertisingParameters update")
            Result.success(Unit)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Enables or pauses an active API 26+ [AdvertisingSet] (`enableAdvertising`).
     */
    @SuppressLint("MissingPermission")
    fun setAdvertisingEnabled(enable: Boolean): Result<Unit> {
        if (!hasAdvertisePermission()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_ADVERTISE permission"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("enableAdvertising requires API 26+"))
        }
        val set = activeAdvertisingSet as? AdvertisingSet
            ?: return Result.failure(IllegalStateException("No active extended advertising set"))
        return try {
            set.enableAdvertising(enable, 0, 0)
            log("ADV", "Requested AdvertisingSet.enableAdvertising($enable)")
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(e)
        }
    }

    /**
     * Stops any active legacy or extended advertising session.
     */
    @SuppressLint("MissingPermission")
    fun stopAdvertising(): Result<Unit> {
        val advertiser = getEnabledAdapter()?.bluetoothLeAdvertiser
        if (advertiser != null && hasAdvertisePermission()) {
            legacyCallback?.let { cb ->
                try {
                    advertiser.stopAdvertising(cb)
                } catch (_: SecurityException) {
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                (activeExtendedCallback as? AdvertisingSetCallback)?.let { cb ->
                    try {
                        advertiser.stopAdvertisingSet(cb)
                    } catch (_: SecurityException) {
                    }
                }
            }
        }
        legacyCallback = null
        activeExtendedCallback = null
        activeAdvertisingSet = null
        _advertisingState.value = BleAdvertisingState.Idle
        log("ADV", "Advertising stopped")
        return Result.success(Unit)
    }

    @SuppressLint("MissingPermission")
    private fun startLegacyAdvertising(
        advertiser: BluetoothLeAdvertiser,
        config: BleAdvertisingConfig,
    ): Result<Unit> {
        val settings = buildLegacySettings(config)
        val data = try {
            buildAdvertiseData(config)
        } catch (e: IllegalArgumentException) {
            _advertisingState.value = BleAdvertisingState.Error(e.message ?: "Invalid advertise data")
            return Result.failure(e)
        }

        val callback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                _advertisingState.value = BleAdvertisingState.Active(
                    isExtended = false,
                    txPowerDbm = settingsInEffect.txPowerLevel,
                    periodicActive = false,
                )
                log("ADV", "Legacy advertising started (mode=${settingsInEffect.mode})")
            }

            override fun onStartFailure(errorCode: Int) {
                val message = decodeLegacyError(errorCode)
                legacyCallback = null
                _advertisingState.value = BleAdvertisingState.Error(message, errorCode)
                log("ADV", "Legacy advertising failed: $message ($errorCode)")
            }
        }

        legacyCallback = callback
        return try {
            advertiser.startAdvertising(settings, data, callback)
            Result.success(Unit)
        } catch (e: SecurityException) {
            legacyCallback = null
            _advertisingState.value = BleAdvertisingState.Error("Permission denied: ${e.message}")
            Result.failure(e)
        } catch (e: IllegalArgumentException) {
            legacyCallback = null
            _advertisingState.value = BleAdvertisingState.Error("Invalid config: ${e.message}")
            Result.failure(e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @SuppressLint("MissingPermission")
    private fun startExtendedAdvertising(
        advertiser: BluetoothLeAdvertiser,
        config: BleAdvertisingConfig,
    ): Result<Unit> {
        val parameters = try {
            buildAdvertisingSetParameters(config)
        } catch (e: IllegalArgumentException) {
            _advertisingState.value = BleAdvertisingState.Error(e.message ?: "Invalid extended parameters")
            return Result.failure(e)
        }

        val data = try {
            buildAdvertiseData(config)
        } catch (e: IllegalArgumentException) {
            _advertisingState.value = BleAdvertisingState.Error(e.message ?: "Invalid advertise data")
            return Result.failure(e)
        }

        val periodicAllowed = config.periodicAdvertisingEnabled && !config.isLegacyMode && !config.isConnectable
        val periodicParams = if (periodicAllowed) {
            PeriodicAdvertisingParameters.Builder()
                .setIncludeTxPower(config.includeTxPowerLevel)
                .setInterval(config.periodicInterval.coerceIn(MIN_PERIODIC_INTERVAL, MAX_PERIODIC_INTERVAL))
                .build()
        } else {
            null
        }
        val periodicData = if (periodicAllowed) data else null

        val callback = object : AdvertisingSetCallback() {
            override fun onAdvertisingSetStarted(
                advertisingSet: AdvertisingSet?,
                txPower: Int,
                status: Int,
            ) {
                if (status == ADVERTISE_SUCCESS && advertisingSet != null) {
                    activeAdvertisingSet = advertisingSet
                    _advertisingState.value = BleAdvertisingState.Active(
                        isExtended = !config.isLegacyMode,
                        txPowerDbm = txPower,
                        periodicActive = periodicAllowed,
                    )
                    log(
                        "ADV",
                        "Extended advertising started (txPower=$txPower dBm, legacy=${config.isLegacyMode}, periodic=$periodicAllowed)",
                    )
                } else {
                    val message = decodeExtendedError(status)
                    activeExtendedCallback = null
                    activeAdvertisingSet = null
                    _advertisingState.value = BleAdvertisingState.Error(message, status)
                    log("ADV", "Extended advertising failed: $message ($status)")
                }
            }

            override fun onAdvertisingSetStopped(advertisingSet: AdvertisingSet?) {
                activeAdvertisingSet = null
                activeExtendedCallback = null
                _advertisingState.value = BleAdvertisingState.Idle
                log("ADV", "Extended advertising set stopped")
            }

            override fun onAdvertisingEnabled(
                advertisingSet: AdvertisingSet?,
                enable: Boolean,
                status: Int,
            ) {
                log("ADV", "Extended advertising enabled=$enable (status=$status)")
            }

            override fun onAdvertisingDataSet(advertisingSet: AdvertisingSet?, status: Int) {
                log("ADV", "Advertising data set (status=$status)")
            }

            override fun onScanResponseDataSet(advertisingSet: AdvertisingSet?, status: Int) {
                log("ADV", "Scan response data set (status=$status)")
            }

            override fun onAdvertisingParametersUpdated(
                advertisingSet: AdvertisingSet?,
                txPower: Int,
                status: Int,
            ) {
                log("ADV", "Advertising parameters updated (txPower=$txPower, status=$status)")
            }

            override fun onPeriodicAdvertisingParametersUpdated(
                advertisingSet: AdvertisingSet?,
                status: Int,
            ) {
                log("ADV", "Periodic advertising parameters updated (status=$status)")
            }

            override fun onPeriodicAdvertisingDataSet(advertisingSet: AdvertisingSet?, status: Int) {
                log("ADV", "Periodic advertising data set (status=$status)")
            }

            override fun onPeriodicAdvertisingEnabled(
                advertisingSet: AdvertisingSet?,
                enable: Boolean,
                status: Int,
            ) {
                log("ADV", "Periodic advertising enabled=$enable (status=$status)")
            }
        }

        activeExtendedCallback = callback
        return try {
            val maxEvents = 0
            val duration = (config.timeoutMillis / 10).coerceIn(0, 65535)
            advertiser.startAdvertisingSet(
                parameters,
                data,
                null,
                periodicParams,
                periodicData,
                duration,
                maxEvents,
                callback,
            )
            Result.success(Unit)
        } catch (e: SecurityException) {
            activeExtendedCallback = null
            _advertisingState.value = BleAdvertisingState.Error("Permission denied: ${e.message}")
            Result.failure(e)
        } catch (e: IllegalArgumentException) {
            activeExtendedCallback = null
            _advertisingState.value = BleAdvertisingState.Error("Invalid extended config: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Builds a legacy [AdvertiseSettings] instance from [config].
     */
    fun buildLegacySettings(config: BleAdvertisingConfig): AdvertiseSettings {
        val mode = when (config.advertiseMode) {
            BleAdvertiseMode.LOW_POWER -> AdvertiseSettings.ADVERTISE_MODE_LOW_POWER
            BleAdvertiseMode.BALANCED -> AdvertiseSettings.ADVERTISE_MODE_BALANCED
            BleAdvertiseMode.LOW_LATENCY -> AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY
        }
        val txPower = when (config.txPowerLevel) {
            BleTxPowerLevel.ULTRA_LOW -> AdvertiseSettings.ADVERTISE_TX_POWER_ULTRA_LOW
            BleTxPowerLevel.LOW -> AdvertiseSettings.ADVERTISE_TX_POWER_LOW
            BleTxPowerLevel.MEDIUM -> AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM
            BleTxPowerLevel.HIGH -> AdvertiseSettings.ADVERTISE_TX_POWER_HIGH
        }
        return AdvertiseSettings.Builder()
            .setAdvertiseMode(mode)
            .setTxPowerLevel(txPower)
            .setConnectable(config.isConnectable)
            .setTimeout(config.timeoutMillis.coerceIn(0, 180_000))
            .build()
    }

    /**
     * Builds an [AdvertiseData] payload with optional device name, TX power, service UUID,
     * service data, and manufacturer-specific data.
     */
    fun buildAdvertiseData(config: BleAdvertisingConfig): AdvertiseData {
        val builder = AdvertiseData.Builder()
            .setIncludeDeviceName(config.includeDeviceName)
            .setIncludeTxPowerLevel(config.includeTxPowerLevel)

        if (config.manufacturerData.isNotEmpty()) {
            builder.addManufacturerData(config.manufacturerId, config.manufacturerData)
        }

        val rawUuid = config.serviceUuid?.trim().orEmpty()
        if (rawUuid.isNotEmpty()) {
            val parcelUuid = ParcelUuid.fromString(rawUuid)
            builder.addServiceUuid(parcelUuid)
            if (config.serviceData.isNotEmpty()) {
                builder.addServiceData(parcelUuid, config.serviceData)
            }
        }

        val solicitationUuid = config.serviceSolicitationUuid?.trim().orEmpty()
        if (solicitationUuid.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.addServiceSolicitationUuid(ParcelUuid.fromString(solicitationUuid))
        }

        if (config.includeTransportDiscoveryData && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val parsedPayload = parseHexBytes(config.transportDataHex)
            val payload = if (parsedPayload.isEmpty()) byteArrayOf(0x01, 0x02) else parsedPayload
            val block = TransportBlock(
                config.transportOrgId.coerceIn(0, 255),
                0,
                payload.size,
                payload,
            )
            val tdsData = TransportDiscoveryData(1, listOf(block))
            builder.addTransportDiscoveryData(tdsData)
        }

        val data = builder.build()
        _lastAdvertiseDataSummary.value = summarizeAdvertiseData(data)
        return data
    }

    /**
     * Builds an [AdvertiseData] from [config] and returns a detailed getter/payload summary
     * covering [AdvertiseData], [TransportDiscoveryData], and [TransportBlock] fields.
     */
    fun inspectAdvertiseData(config: BleAdvertisingConfig): String {
        val data = buildAdvertiseData(config)
        val summary = summarizeAdvertiseData(data)
        _lastAdvertiseDataSummary.value = summary
        return summary
    }

    private fun summarizeAdvertiseData(data: AdvertiseData): String {
        val svcCount = data.serviceUuids?.size ?: 0
        val svcDataCount = data.serviceData?.size ?: 0
        val mfgCount = data.manufacturerSpecificData?.size() ?: 0
        val solCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            data.serviceSolicitationUuids?.size ?: 0
        } else {
            0
        }
        val tdsSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val tdsList = data.transportDiscoveryData
            if (tdsList.isEmpty()) {
                "tds=0"
            } else {
                tdsList.joinToString("; ") { tds ->
                    val blocks = tds.transportBlocks.joinToString { b ->
                        "Block(org=${b.orgId}, flags=0x${b.tdsFlags.toString(16)}, len=${b.transportDataLength}, data=${b.transportData?.size ?: 0}B, total=${b.totalBytes()}B, raw=${b.toByteArray()?.size ?: 0}B)"
                    }
                    "TDS(type=${tds.transportDataType}, total=${tds.totalBytes()}B, raw=${tds.toByteArray()?.size ?: 0}B, blocks=[$blocks])"
                }
            }
        } else {
            "tds=API33+"
        }
        return "name=${data.includeDeviceName} · txPwr=${data.includeTxPowerLevel} · svcUuids=$svcCount · solUuids=$solCount · svcData=$svcDataCount · mfg=$mfgCount · $tdsSummary"
    }

    /**
     * Decodes a [BluetoothStatusCodes] integer into a human-readable diagnostic string.
     */
    fun decodeBluetoothStatusCode(statusCode: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return "Status=$statusCode (BluetoothStatusCodes requires API 33+)"
        }
        return when (statusCode) {
            BluetoothStatusCodes.SUCCESS -> "SUCCESS"
            BluetoothStatusCodes.ERROR_BLUETOOTH_NOT_ENABLED -> "ERROR_BLUETOOTH_NOT_ENABLED"
            BluetoothStatusCodes.ERROR_BLUETOOTH_NOT_ALLOWED -> "ERROR_BLUETOOTH_NOT_ALLOWED"
            BluetoothStatusCodes.ERROR_DEVICE_NOT_BONDED -> "ERROR_DEVICE_NOT_BONDED"
            BluetoothStatusCodes.ERROR_GATT_WRITE_NOT_ALLOWED -> "ERROR_GATT_WRITE_NOT_ALLOWED"
            BluetoothStatusCodes.ERROR_GATT_WRITE_REQUEST_BUSY -> "ERROR_GATT_WRITE_REQUEST_BUSY"
            BluetoothStatusCodes.ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION ->
                "ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION"
            BluetoothStatusCodes.ERROR_PROFILE_SERVICE_NOT_BOUND -> "ERROR_PROFILE_SERVICE_NOT_BOUND"
            BluetoothStatusCodes.FEATURE_SUPPORTED -> "FEATURE_SUPPORTED"
            BluetoothStatusCodes.FEATURE_NOT_SUPPORTED -> "FEATURE_NOT_SUPPORTED"
            BluetoothStatusCodes.FEATURE_NOT_CONFIGURED -> "FEATURE_NOT_CONFIGURED"
            BluetoothStatusCodes.ERROR_UNKNOWN -> "ERROR_UNKNOWN"
            else -> "STATUS_CODE_$statusCode"
        }
    }

    private fun parseHexBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "").replace(":", "").trim()
        if (clean.length < 2 || clean.length % 2 != 0) return ByteArray(0)
        return try {
            ByteArray(clean.length / 2) { idx ->
                clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            ByteArray(0)
        }
    }

    /**
     * Builds BLE 5.0 [AdvertisingSetParameters] on API 26+ and records its inspected properties.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun buildAdvertisingSetParameters(config: BleAdvertisingConfig): AdvertisingSetParameters {
        val txPower = when (config.txPowerLevel) {
            BleTxPowerLevel.ULTRA_LOW -> AdvertisingSetParameters.TX_POWER_ULTRA_LOW
            BleTxPowerLevel.LOW -> AdvertisingSetParameters.TX_POWER_LOW
            BleTxPowerLevel.MEDIUM -> AdvertisingSetParameters.TX_POWER_MEDIUM
            BleTxPowerLevel.HIGH -> AdvertisingSetParameters.TX_POWER_HIGH
        }.coerceIn(AdvertisingSetParameters.TX_POWER_MIN, AdvertisingSetParameters.TX_POWER_MAX)

        // BLE 5.0 spec forbids LE 2M as primary advertising PHY; fallback to LE 1M if selected.
        val primaryPhy = when (config.primaryPhy) {
            BlePhy.LE_CODED -> BluetoothDevice.PHY_LE_CODED
            BlePhy.LE_1M, BlePhy.LE_2M -> BluetoothDevice.PHY_LE_1M
        }
        val secondaryPhy = when (config.secondaryPhy) {
            BlePhy.LE_2M -> BluetoothDevice.PHY_LE_2M
            BlePhy.LE_CODED -> BluetoothDevice.PHY_LE_CODED
            BlePhy.LE_1M -> BluetoothDevice.PHY_LE_1M
        }

        // Extended non-legacy connectable sets cannot simultaneously be scannable.
        val scannable = if (config.isLegacyMode) true else !config.isConnectable

        val builder = AdvertisingSetParameters.Builder()
            .setLegacyMode(config.isLegacyMode)
            .setConnectable(config.isConnectable)
            .setScannable(scannable)
            .setAnonymous(config.isAnonymous)
            .setIncludeTxPower(config.includeTxPowerLevel)
            .setInterval(
                config.interval.coerceIn(
                    AdvertisingSetParameters.INTERVAL_MIN,
                    AdvertisingSetParameters.INTERVAL_MAX,
                ),
            )
            .setTxPowerLevel(txPower)
            .setPrimaryPhy(primaryPhy)
            .setSecondaryPhy(secondaryPhy)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            builder.setDiscoverable(config.isDiscoverable)
        }

        val params = builder.build()
        _lastParametersSummary.value = describeAdvertisingSetParameters(params)
        return params
    }

    /**
     * Inspects an [AdvertisingSetParameters] instance and formats its flags, interval, and TX power.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun describeAdvertisingSetParameters(params: AdvertisingSetParameters): String {
        val intervalLabel = when (params.interval) {
            AdvertisingSetParameters.INTERVAL_LOW -> "INTERVAL_LOW"
            AdvertisingSetParameters.INTERVAL_MEDIUM -> "INTERVAL_MEDIUM"
            AdvertisingSetParameters.INTERVAL_HIGH -> "INTERVAL_HIGH"
            else -> "${params.interval}"
        }
        val discoverableLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            params.isDiscoverable.toString()
        } else {
            "n/a(API<34)"
        }
        return "legacy=${params.isLegacy}, scannable=${params.isScannable}, " +
            "anonymous=${params.isAnonymous}, includeTxPower=${params.includeTxPower()}, " +
            "discoverable=$discoverableLabel, interval=$intervalLabel, " +
            "txPower=${params.txPowerLevel} [${AdvertisingSetParameters.TX_POWER_MIN}..${AdvertisingSetParameters.TX_POWER_MAX}]"
    }

    /**
     * Returns standard [AdvertisingSetParameters] interval preset pairs (label to value).
     */
    fun getExtendedIntervalPresets(): List<Pair<String, Int>> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            listOf(
                "Low (${AdvertisingSetParameters.INTERVAL_LOW})" to AdvertisingSetParameters.INTERVAL_LOW,
                "Med (${AdvertisingSetParameters.INTERVAL_MEDIUM})" to AdvertisingSetParameters.INTERVAL_MEDIUM,
                "High (${AdvertisingSetParameters.INTERVAL_HIGH})" to AdvertisingSetParameters.INTERVAL_HIGH,
            )
        } else {
            emptyList()
        }

    private fun queryCapabilities(): BleAdvertisingCapabilities {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: return BleAdvertisingCapabilities()

        val isEnabled = adapter.isEnabled
        val multiAdv = adapter.isMultipleAdvertisementSupported
        val modernSummary = buildString {
            append("offloadFilter=${adapter.isOffloadedFilteringSupported}")
            append(" · offloadBatch=${adapter.isOffloadedScanBatchingSupported}")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    append(" · leAudio=${decodeBluetoothStatusCode(adapter.isLeAudioSupported)}")
                    append(" · bcastSrc=${decodeBluetoothStatusCode(adapter.isLeAudioBroadcastSourceSupported)}")
                    append(" · bcastAsst=${decodeBluetoothStatusCode(adapter.isLeAudioBroadcastAssistantSupported)}")
                } catch (_: SecurityException) {
                    append(" · leAudio=SecurityException")
                }
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            BleAdvertisingCapabilities(
                isBluetoothAvailable = true,
                isBluetoothEnabled = isEnabled,
                isMultipleAdvertisementSupported = multiAdv,
                isExtendedAdvertisingSupported = adapter.isLeExtendedAdvertisingSupported,
                isLe2MPhySupported = adapter.isLe2MPhySupported,
                isLeCodedPhySupported = adapter.isLeCodedPhySupported,
                isPeriodicAdvertisingSupported = adapter.isLePeriodicAdvertisingSupported,
                maxAdvertisingDataLength = adapter.leMaximumAdvertisingDataLength,
                adapterModernSummary = modernSummary,
            )
        } else {
            BleAdvertisingCapabilities(
                isBluetoothAvailable = true,
                isBluetoothEnabled = isEnabled,
                isMultipleAdvertisementSupported = multiAdv,
                maxAdvertisingDataLength = LEGACY_MAX_ADV_BYTES,
                adapterModernSummary = modernSummary,
            )
        }
    }

    private fun getEnabledAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        return if (adapter != null && adapter.isEnabled) adapter else null
    }

    private fun hasAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_ADVERTISE,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_ADMIN,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun decodeLegacyError(errorCode: Int): String = when (errorCode) {
        AdvertiseCallback.ADVERTISE_FAILED_DATA_TOO_LARGE -> "Advertising data exceeds 31-byte legacy limit"
        AdvertiseCallback.ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "Too many active advertisers"
        AdvertiseCallback.ADVERTISE_FAILED_ALREADY_STARTED -> "Advertising already started"
        AdvertiseCallback.ADVERTISE_FAILED_INTERNAL_ERROR -> "Internal Bluetooth stack error"
        AdvertiseCallback.ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "Advertising not supported on this device"
        else -> "Advertising error ($errorCode)"
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun decodeExtendedError(status: Int): String = when (status) {
        AdvertisingSetCallback.ADVERTISE_FAILED_DATA_TOO_LARGE -> "Extended advertising data too large"
        AdvertisingSetCallback.ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "Too many active advertising sets"
        AdvertisingSetCallback.ADVERTISE_FAILED_ALREADY_STARTED -> "Advertising set already started"
        AdvertisingSetCallback.ADVERTISE_FAILED_INTERNAL_ERROR -> "Internal Bluetooth stack error"
        AdvertisingSetCallback.ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "Extended advertising unsupported"
        else -> "Extended advertising error ($status)"
    }

    private fun log(tag: String, message: String, payloadHex: String? = null) {
        val entry = BleGattLogEntry(tag = tag, message = message, payloadHex = payloadHex)
        _logs.update { current -> (current + entry).takeLast(MAX_LOG_ENTRIES) }
    }

    private companion object {
        const val LEGACY_MAX_ADV_BYTES = 31
        const val MIN_PERIODIC_INTERVAL = 80
        const val MAX_PERIODIC_INTERVAL = 65519
        const val MAX_LOG_ENTRIES = 100
    }
}
