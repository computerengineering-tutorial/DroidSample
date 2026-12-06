package com.example.droidsample.connectivity

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.bluetooth.BluetoothSocketSettings
import android.bluetooth.BluetoothStatusCodes
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.util.UUID

/** Represents the operational state of the local Bluetooth adapter. */
enum class BluetoothAdapterStatus {
    UNAVAILABLE,
    OFF,
    TURNING_ON,
    ON,
    TURNING_OFF
}

/** Represents the pairing (bond) state of a remote Bluetooth device. */
enum class DeviceBondStatus {
    NONE,
    BONDING,
    BONDED;

    companion object {
        fun fromInt(state: Int): DeviceBondStatus = when (state) {
            BluetoothDevice.BOND_BONDED -> BONDED
            BluetoothDevice.BOND_BONDING -> BONDING
            else -> NONE
        }
    }
}

/** Classifies a Bluetooth device by its supported radio transport (Classic, LE, or Dual). */
enum class BluetoothDeviceKind {
    CLASSIC,
    LE,
    DUAL,
    UNKNOWN;

    companion object {
        fun fromInt(type: Int): BluetoothDeviceKind = when (type) {
            BluetoothDevice.DEVICE_TYPE_CLASSIC -> CLASSIC
            BluetoothDevice.DEVICE_TYPE_LE -> LE
            BluetoothDevice.DEVICE_TYPE_DUAL -> DUAL
            else -> UNKNOWN
        }
    }
}

/** Represents the scan/discoverability mode of the local Bluetooth adapter. */
enum class BluetoothScanMode {
    NONE,
    CONNECTABLE,
    CONNECTABLE_DISCOVERABLE;

    companion object {
        fun fromInt(mode: Int): BluetoothScanMode = when (mode) {
            BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE -> CONNECTABLE_DISCOVERABLE
            BluetoothAdapter.SCAN_MODE_CONNECTABLE -> CONNECTABLE
            else -> NONE
        }
    }
}

/** Snapshot of hardware and protocol capabilities supported by the local [BluetoothAdapter]. */
data class BluetoothAdapterCapabilities(
    val isAvailable: Boolean = false,
    val isEnabled: Boolean = false,
    val scanMode: BluetoothScanMode = BluetoothScanMode.NONE,
    val discoverableTimeoutSeconds: Long? = null,
    val isMultipleAdvertisementSupported: Boolean = false,
    val isOffloadedFilteringSupported: Boolean = false,
    val isOffloadedScanBatchingSupported: Boolean = false,
    val isLe2MPhySupported: Boolean = false,
    val isLeCodedPhySupported: Boolean = false,
    val isLeExtendedAdvertisingSupported: Boolean = false,
    val isLePeriodicAdvertisingSupported: Boolean = false,
    val leMaximumAdvertisingDataLength: Int = 0,
    val maxConnectedAudioDevices: Int = 1,
    val isLeAudioSupported: Boolean = false
)

/** Snapshot of [BluetoothHeadset] (`BluetoothProfile.HEADSET`) proxy state and capabilities. */
data class HeadsetProfileSnapshot(
    val isProxyConnected: Boolean = false,
    val connectedDeviceCount: Int = 0,
    val activeDeviceName: String? = null,
    val isAudioConnected: Boolean = false,
    val isNoiseReductionSupported: Boolean = false,
    val isVoiceRecognitionSupported: Boolean = false,
    val audioStateLabel: String = "Disconnected"
)

/** Diagnostic snapshot of a [BluetoothSocket] before or after connection. */
data class BluetoothSocketSnapshot(
    val connectionTypeLabel: String,
    val isConnected: Boolean,
    val maxReceivePacketSize: Int,
    val maxTransmitPacketSize: Int,
    val remoteAddress: String?
)

/** Metadata for a paired or discovered Classic Bluetooth device. */
data class ClassicDeviceInfo(
    val name: String,
    val alias: String? = null,
    val address: String,
    val addressType: Int? = null,
    val bondState: DeviceBondStatus,
    val deviceKind: BluetoothDeviceKind,
    val majorClass: String,
    val classSummary: String = "Unknown",
    val uuids: List<String> = emptyList(),
    val rssi: Short? = null,
    val rawDevice: BluetoothDevice? = null
)

/** Manages Classic Bluetooth adapter state, device discovery, and paired devices via [BroadcastReceiver] and [StateFlow]s. */
class BluetoothClassicManager(private val context: Context) {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _adapterStatus = MutableStateFlow(resolveAdapterStatus())
    val adapterStatus: StateFlow<BluetoothAdapterStatus> = _adapterStatus.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<ClassicDeviceInfo>>(emptyList())
    val pairedDevices: StateFlow<List<ClassicDeviceInfo>> = _pairedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<ClassicDeviceInfo>>(emptyList())
    val discoveredDevices: StateFlow<List<ClassicDeviceInfo>> = _discoveredDevices.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _lastPairingEvent = MutableStateFlow<String?>(null)
    /** Latest pairing request, key-missing, or socket exchange diagnostic message. */
    val lastPairingEvent: StateFlow<String?> = _lastPairingEvent.asStateFlow()

    private val _scanMode = MutableStateFlow(resolveScanMode())
    val scanMode: StateFlow<BluetoothScanMode> = _scanMode.asStateFlow()

    private val _localName = MutableStateFlow(resolveLocalName())
    val localName: StateFlow<String?> = _localName.asStateFlow()

    private val _profileConnectionState = MutableStateFlow(BluetoothAdapter.STATE_DISCONNECTED)
    val profileConnectionState: StateFlow<Int> = _profileConnectionState.asStateFlow()

    private val _adapterCapabilities = MutableStateFlow(readAdapterCapabilities())
    /** Hardware and protocol capabilities of the local [BluetoothAdapter]. */
    val adapterCapabilities: StateFlow<BluetoothAdapterCapabilities> = _adapterCapabilities.asStateFlow()

    private val _headsetProfile = MutableStateFlow(HeadsetProfileSnapshot())
    /** Snapshot of the [BluetoothHeadset] (`BluetoothProfile.HEADSET`) profile proxy. */
    val headsetProfile: StateFlow<HeadsetProfileSnapshot> = _headsetProfile.asStateFlow()

    private var headsetProxy: BluetoothHeadset? = null
    private var isReceiverRegistered = false

    private val headsetServiceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.HEADSET && proxy is BluetoothHeadset) {
                headsetProxy = proxy
                refreshHeadsetProfile()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HEADSET) {
                headsetProxy = null
                _headsetProfile.value = HeadsetProfileSnapshot()
            }
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            intent ?: return
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    _adapterStatus.value = when (state) {
                        BluetoothAdapter.STATE_OFF -> BluetoothAdapterStatus.OFF
                        BluetoothAdapter.STATE_TURNING_ON -> BluetoothAdapterStatus.TURNING_ON
                        BluetoothAdapter.STATE_ON -> {
                            refreshPairedDevices()
                            refreshAdapterCapabilities()
                            BluetoothAdapterStatus.ON
                        }
                        BluetoothAdapter.STATE_TURNING_OFF -> BluetoothAdapterStatus.TURNING_OFF
                        else -> BluetoothAdapterStatus.UNAVAILABLE
                    }
                    _adapterCapabilities.value = readAdapterCapabilities()
                }

                BluetoothAdapter.ACTION_SCAN_MODE_CHANGED -> {
                    val mode = intent.getIntExtra(
                        BluetoothAdapter.EXTRA_SCAN_MODE,
                        BluetoothAdapter.SCAN_MODE_NONE
                    )
                    _scanMode.value = BluetoothScanMode.fromInt(mode)
                    _adapterCapabilities.value = readAdapterCapabilities()
                }

                BluetoothAdapter.ACTION_LOCAL_NAME_CHANGED -> {
                    _localName.value = intent.getStringExtra(BluetoothAdapter.EXTRA_LOCAL_NAME)
                }

                BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(
                        BluetoothAdapter.EXTRA_CONNECTION_STATE,
                        BluetoothAdapter.STATE_DISCONNECTED
                    )
                    _profileConnectionState.value = state
                    refreshHeadsetProfile()
                }

                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED -> {
                    val audioState = intent.getIntExtra(
                        BluetoothProfile.EXTRA_STATE,
                        BluetoothHeadset.STATE_AUDIO_DISCONNECTED
                    )
                    val audioLabel = when (audioState) {
                        BluetoothHeadset.STATE_AUDIO_CONNECTED -> "Audio Connected"
                        BluetoothHeadset.STATE_AUDIO_CONNECTING -> "Audio Connecting"
                        else -> "Audio Disconnected"
                    }
                    refreshHeadsetProfile(audioStateOverride = audioLabel)
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _isDiscovering.value = true
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isDiscovering.value = false
                }

                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = getBluetoothDeviceExtra(intent)

                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).let {
                        if (it == Short.MIN_VALUE) null else it
                    }

                    device?.let { handleDiscoveredDevice(it, rssi) }
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device: BluetoothDevice? = getBluetoothDeviceExtra(intent)
                    val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                    val previousBondState = intent.getIntExtra(
                        BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE,
                        BluetoothDevice.BOND_NONE
                    )
                    if (bondState != previousBondState) {
                        device?.let { handleBondStateChanged(it, bondState) }
                    }
                }

                BluetoothDevice.ACTION_NAME_CHANGED -> {
                    val device: BluetoothDevice? = getBluetoothDeviceExtra(intent)
                    val updatedName = intent.getStringExtra(BluetoothDevice.EXTRA_NAME)
                    if (device != null && !updatedName.isNullOrBlank()) {
                        updateDiscoveredDeviceInfo(device)
                    }
                }

                BluetoothDevice.ACTION_UUID -> {
                    val device: BluetoothDevice? = getBluetoothDeviceExtra(intent)
                    if (device != null) {
                        updateDiscoveredDeviceInfo(device)
                    }
                }

                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECT_REQUESTED -> {
                    val device: BluetoothDevice? = getBluetoothDeviceExtra(intent)
                    device?.let { updateDiscoveredDeviceInfo(it) }
                }

                BluetoothDevice.ACTION_PAIRING_REQUEST -> {
                    val device: BluetoothDevice? = getBluetoothDeviceExtra(intent)
                    val variant = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1)
                    val key = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_KEY, -1)
                    val variantLabel = when (variant) {
                        BluetoothDevice.PAIRING_VARIANT_PASSKEY_CONFIRMATION -> "PASSKEY_CONFIRMATION"
                        BluetoothDevice.PAIRING_VARIANT_PIN -> "PIN"
                        else -> "VARIANT($variant)"
                    }
                    _lastPairingEvent.value =
                        "Pairing request from ${device?.address ?: "unknown"}: $variantLabel (key=$key)"
                }

                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        intent.action == BluetoothDevice.ACTION_ALIAS_CHANGED
                    ) {
                        val device: BluetoothDevice? = getBluetoothDeviceExtra(intent)
                        device?.let { updateDiscoveredDeviceInfo(it) }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
                        intent.action == BluetoothDevice.ACTION_KEY_MISSING
                    ) {
                        val device: BluetoothDevice? = getBluetoothDeviceExtra(intent)
                        _lastPairingEvent.value = "Key missing for ${device?.address ?: "unknown"}"
                    }
                }
            }
        }
    }

    init {
        registerReceiver()
        refreshPairedDevices()
        bindHeadsetProfileProxy()
    }

    /** Registers the internal [BroadcastReceiver] for adapter, discovery, bond, and headset events. */
    fun registerReceiver() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED)
            addAction(BluetoothAdapter.ACTION_LOCAL_NAME_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothDevice.ACTION_UUID)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECT_REQUESTED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                addAction(BluetoothDevice.ACTION_ALIAS_CHANGED)
            }
            addAction(BluetoothDevice.ACTION_PAIRING_REQUEST)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                addAction(BluetoothDevice.ACTION_KEY_MISSING)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(bluetoothReceiver, filter)
        }
        isReceiverRegistered = true
    }

    /** Unregisters the internal [BroadcastReceiver] and closes any bound profile proxies. */
    fun unregisterReceiver() {
        headsetProxy?.let { proxy ->
            runCatching { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HEADSET, proxy) }
            headsetProxy = null
        }
        if (!isReceiverRegistered) return
        try {
            context.unregisterReceiver(bluetoothReceiver)
        } catch (_: IllegalArgumentException) {
        } finally {
            isReceiverRegistered = false
        }
    }

    /** Binds the [BluetoothProfile.HEADSET] proxy to inspect connected HFP devices and audio capabilities. */
    fun bindHeadsetProfileProxy() {
        val adapter = bluetoothAdapter ?: return
        runCatching {
            adapter.getProfileProxy(context, headsetServiceListener, BluetoothProfile.HEADSET)
        }
    }

    /** Refreshes [headsetProfile] from the currently bound [BluetoothHeadset] proxy. */
    @SuppressLint("MissingPermission")
    fun refreshHeadsetProfile(audioStateOverride: String? = null) {
        val proxy = headsetProxy
        if (proxy == null) {
            _headsetProfile.value = HeadsetProfileSnapshot()
            return
        }
        try {
            val connected = proxy.connectedDevices ?: emptyList()
            val matching = proxy.getDevicesMatchingConnectionStates(
                intArrayOf(BluetoothProfile.STATE_CONNECTED, BluetoothProfile.STATE_CONNECTING),
            )
            val first = connected.firstOrNull()
            val connState = if (first != null) proxy.getConnectionState(first) else BluetoothProfile.STATE_DISCONNECTED
            val audioConnected = first != null && proxy.isAudioConnected(first)
            val nrSupported = first != null && proxy.isNoiseReductionSupported(first)
            val vrSupported = first != null && proxy.isVoiceRecognitionSupported(first)
            _headsetProfile.value = HeadsetProfileSnapshot(
                isProxyConnected = true,
                connectedDeviceCount = connected.size,
                activeDeviceName = first?.name ?: first?.address,
                isAudioConnected = audioConnected,
                isNoiseReductionSupported = nrSupported,
                isVoiceRecognitionSupported = vrSupported,
                audioStateLabel = audioStateOverride
                    ?: "${if (audioConnected) "Audio Connected" else "Audio Disconnected"} (state=$connState, match=${matching.size})"
            )
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission for Headset: ${e.message}"
        }
    }

    /** Starts or stops Bluetooth voice recognition on the first connected [BluetoothHeadset] device. */
    @SuppressLint("MissingPermission")
    fun setHeadsetVoiceRecognition(enable: Boolean): Boolean {
        val proxy = headsetProxy ?: return false
        return try {
            val device = proxy.connectedDevices?.firstOrNull() ?: return false
            if (enable) proxy.startVoiceRecognition(device) else proxy.stopVoiceRecognition(device)
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            false
        }
    }

    /** Sends a vendor-specific AT result code to the first connected [BluetoothHeadset] device. */
    @SuppressLint("MissingPermission")
    fun sendHeadsetVendorCommand(command: String = "+XEVENT", arg: String = "0"): Boolean {
        val proxy = headsetProxy ?: return false
        return try {
            val device = proxy.connectedDevices?.firstOrNull() ?: return false
            proxy.sendVendorSpecificResultCode(device, command, arg)
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            false
        }
    }

    /** Inspects [socket] metadata including connection type, packet sizes, and remote address. */
    fun inspectSocket(socket: BluetoothSocket): BluetoothSocketSnapshot {
        val typeLabel = when (socket.connectionType) {
            BluetoothSocket.TYPE_RFCOMM -> "RFCOMM"
            BluetoothSocket.TYPE_SCO -> "SCO"
            BluetoothSocket.TYPE_L2CAP -> "L2CAP"
            BluetoothSocket.TYPE_LE -> "LE"
            else -> "TYPE(${socket.connectionType})"
        }
        return BluetoothSocketSnapshot(
            connectionTypeLabel = typeLabel,
            isConnected = socket.isConnected,
            maxReceivePacketSize = socket.maxReceivePacketSize,
            maxTransmitPacketSize = socket.maxTransmitPacketSize,
            remoteAddress = runCatching { socket.remoteDevice?.address }.getOrNull()
        )
    }

    private fun resolveAdapterStatus(): BluetoothAdapterStatus {
        val adapter = bluetoothAdapter ?: return BluetoothAdapterStatus.UNAVAILABLE
        return if (adapter.isEnabled) BluetoothAdapterStatus.ON else BluetoothAdapterStatus.OFF
    }

    @SuppressLint("MissingPermission")
    private fun resolveScanMode(): BluetoothScanMode {
        val adapter = bluetoothAdapter ?: return BluetoothScanMode.NONE
        return try {
            BluetoothScanMode.fromInt(adapter.scanMode)
        } catch (_: SecurityException) {
            BluetoothScanMode.NONE
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveLocalName(): String? {
        val adapter = bluetoothAdapter ?: return null
        return try {
            adapter.name
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * Queries hardware, LE PHY, advertising, and audio capabilities from the local [BluetoothAdapter]
     * and updates [adapterCapabilities].
     */
    @SuppressLint("MissingPermission")
    fun refreshAdapterCapabilities(): BluetoothAdapterCapabilities {
        val capabilities = readAdapterCapabilities()
        _adapterCapabilities.value = capabilities
        return capabilities
    }

    @SuppressLint("MissingPermission")
    private fun readAdapterCapabilities(): BluetoothAdapterCapabilities {
        val adapter = bluetoothAdapter ?: return BluetoothAdapterCapabilities(isAvailable = false)
        val discoverableTimeout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                adapter.discoverableTimeout?.seconds
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }
        val leAudioSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                adapter.isLeAudioSupported == BluetoothStatusCodes.FEATURE_SUPPORTED
            } catch (_: SecurityException) {
                false
            }
        } else {
            false
        }

        return BluetoothAdapterCapabilities(
            isAvailable = true,
            isEnabled = adapter.isEnabled,
            scanMode = resolveScanMode(),
            discoverableTimeoutSeconds = discoverableTimeout,
            isMultipleAdvertisementSupported = adapter.isMultipleAdvertisementSupported,
            isOffloadedFilteringSupported = adapter.isOffloadedFilteringSupported,
            isOffloadedScanBatchingSupported = adapter.isOffloadedScanBatchingSupported,
            isLe2MPhySupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter.isLe2MPhySupported,
            isLeCodedPhySupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter.isLeCodedPhySupported,
            isLeExtendedAdvertisingSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter.isLeExtendedAdvertisingSupported,
            isLePeriodicAdvertisingSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter.isLePeriodicAdvertisingSupported,
            leMaximumAdvertisingDataLength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                adapter.leMaximumAdvertisingDataLength
            } else {
                0
            },
            maxConnectedAudioDevices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    adapter.maxConnectedAudioDevices
                } catch (_: SecurityException) {
                    1
                }
            } else {
                1
            },
            isLeAudioSupported = leAudioSupported
        )
    }

    /**
     * Updates the friendly Bluetooth name of the local adapter.
     *
     * @return `true` if the rename request was accepted by the adapter.
     */
    @SuppressLint("MissingPermission")
    fun setLocalName(name: String): Boolean {
        val adapter = bluetoothAdapter ?: return false
        return try {
            val updated = adapter.setName(name)
            if (updated) {
                _localName.value = name
            }
            updated
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            false
        }
    }

    /**
     * Returns the current connection state for a specific [BluetoothProfile] (e.g. A2DP, HEADSET, GATT).
     */
    @SuppressLint("MissingPermission")
    fun getProfileConnectionState(profile: Int): Int {
        val adapter = bluetoothAdapter ?: return BluetoothAdapter.STATE_DISCONNECTED
        return try {
            adapter.getProfileConnectionState(profile)
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            BluetoothAdapter.STATE_DISCONNECTED
        }
    }

    /**
     * Sets a user-visible alias for [device] on Android 11 (API 30) and above.
     *
     * @return `true` if the alias update succeeded.
     */
    @SuppressLint("MissingPermission")
    fun setDeviceAlias(device: BluetoothDevice, alias: String?): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            _lastError.value = "Device alias requires Android 11 (API 30)+"
            return false
        }
        return try {
            val status = device.setAlias(alias)
            val isSuccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                status == BluetoothStatusCodes.SUCCESS
            } else {
                status == 0
            }
            if (isSuccess) {
                updateDiscoveredDeviceInfo(device)
                refreshPairedDevices()
                true
            } else {
                _lastError.value = "setAlias failed with status $status"
                false
            }
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            false
        }
    }

    /**
     * Initiates an SDP query to refresh the supported service UUIDs on [device].
     * Results are delivered asynchronously via [BluetoothDevice.ACTION_UUID].
     */
    @SuppressLint("MissingPermission")
    fun fetchDeviceUuids(device: BluetoothDevice): Boolean {
        return try {
            device.fetchUuidsWithSdp()
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            false
        }
    }

    /**
     * Creates a Classic RFCOMM [BluetoothSocket] to [device] for [serviceUuid].
     *
     * @param secure Whether to require authentication and encryption.
     */
    @SuppressLint("MissingPermission")
    fun openRfcommSocket(
        device: BluetoothDevice,
        serviceUuid: UUID,
        secure: Boolean = true
    ): BluetoothSocket? {
        return try {
            if (secure) {
                device.createRfcommSocketToServiceRecord(serviceUuid)
            } else {
                device.createInsecureRfcommSocketToServiceRecord(serviceUuid)
            }
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            null
        } catch (e: IOException) {
            _lastError.value = "Failed to create RFCOMM socket: ${e.message}"
            null
        }
    }

    /**
     * Creates an L2CAP Connection-Oriented Channel [BluetoothSocket] to [device] on [psm]
     * (Android 10 / API 29+).
     *
     * @param secure Whether to require encryption.
     */
    @SuppressLint("MissingPermission")
    fun openL2capChannel(
        device: BluetoothDevice,
        psm: Int,
        secure: Boolean = true
    ): BluetoothSocket? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _lastError.value = "L2CAP channels require Android 10 (API 29)+"
            return null
        }
        return try {
            if (secure) {
                device.createL2capChannel(psm)
            } else {
                device.createInsecureL2capChannel(psm)
            }
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            null
        } catch (e: IOException) {
            _lastError.value = "Failed to create L2CAP channel: ${e.message}"
            null
        }
    }

    /**
     * Opens a listening RFCOMM [BluetoothServerSocket] via [BluetoothAdapter.listenUsingRfcommWithServiceRecord].
     */
    @SuppressLint("MissingPermission")
    fun listenRfcommServer(serviceName: String, serviceUuid: UUID): BluetoothServerSocket? {
        val adapter = bluetoothAdapter ?: return null
        return try {
            adapter.listenUsingRfcommWithServiceRecord(serviceName, serviceUuid)
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            null
        } catch (e: IOException) {
            _lastError.value = "listenUsingRfcommWithServiceRecord failed: ${e.message}"
            null
        }
    }

    /**
     * Opens a listening L2CAP CoC [BluetoothServerSocket] on API 29+
     * (`listenUsingL2capChannel` / `listenUsingInsecureL2capChannel`).
     */
    @SuppressLint("MissingPermission")
    fun listenL2capServer(secure: Boolean = true): BluetoothServerSocket? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _lastError.value = "L2CAP server channels require Android 10 (API 29)+"
            return null
        }
        val adapter = bluetoothAdapter ?: return null
        return try {
            if (secure) {
                adapter.listenUsingL2capChannel()
            } else {
                adapter.listenUsingInsecureL2capChannel()
            }
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            null
        } catch (e: IOException) {
            _lastError.value = "listenL2capServer failed: ${e.message}"
            null
        }
    }

    /**
     * Resolves a remote BLE [BluetoothDevice] with explicit [addressType] on API 33+
     * (`BluetoothAdapter.getRemoteLeDevice`).
     */
    @SuppressLint("MissingPermission")
    fun getRemoteLeDevice(address: String, addressType: Int): BluetoothDevice? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            _lastError.value = "getRemoteLeDevice requires Android 13 (API 33)+"
            return null
        }
        val adapter = bluetoothAdapter ?: return null
        return try {
            adapter.getRemoteLeDevice(address.trim().uppercase(), addressType)
        } catch (e: IllegalArgumentException) {
            _lastError.value = "Invalid LE address or type: ${e.message}"
            null
        }
    }

    /**
     * Creates a [BluetoothSocket] using [BluetoothSocketSettings] on API 36+
     * (`BluetoothDevice.createUsingSocketSettings`).
     */
    @SuppressLint("MissingPermission")
    fun createSocketUsingSettings(
        device: BluetoothDevice,
        useL2cap: Boolean = false,
        serviceUuid: UUID? = null,
        psm: Int = 0,
    ): BluetoothSocket? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            _lastError.value = "createUsingSocketSettings requires Android 16 (API 36)+"
            return null
        }
        return try {
            val builder = BluetoothSocketSettings.Builder()
                .setSocketType(if (useL2cap) BluetoothSocket.TYPE_L2CAP else BluetoothSocket.TYPE_RFCOMM)
                .setAuthenticationRequired(true)
                .setEncryptionRequired(true)
            if (useL2cap && psm > 0) {
                builder.setL2capPsm(psm)
            } else if (serviceUuid != null) {
                builder.setRfcommUuid(serviceUuid)
                builder.setRfcommServiceName("DroidSampleSocket")
            }
            val settings = builder.build()
            summarizeSocketSettings(settings)
            device.createUsingSocketSettings(settings)
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            null
        } catch (e: IOException) {
            _lastError.value = "createUsingSocketSettings failed: ${e.message}"
            null
        }
    }

    /**
     * Opens a listening [BluetoothServerSocket] using [BluetoothSocketSettings] on API 36+
     * (`BluetoothAdapter.listenUsingSocketSettings`).
     */
    @SuppressLint("MissingPermission")
    fun listenUsingSocketSettings(
        useL2cap: Boolean = false,
        serviceUuid: UUID? = null,
        psm: Int = 0,
    ): BluetoothServerSocket? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            _lastError.value = "listenUsingSocketSettings requires Android 16 (API 36)+"
            return null
        }
        val adapter = bluetoothAdapter ?: return null
        return try {
            val builder = BluetoothSocketSettings.Builder()
                .setSocketType(if (useL2cap) BluetoothSocket.TYPE_L2CAP else BluetoothSocket.TYPE_RFCOMM)
                .setAuthenticationRequired(true)
                .setEncryptionRequired(true)
            if (useL2cap && psm > 0) {
                builder.setL2capPsm(psm)
            } else if (serviceUuid != null) {
                builder.setRfcommUuid(serviceUuid)
                builder.setRfcommServiceName("DroidSampleServerSocket")
            }
            val settings = builder.build()
            summarizeSocketSettings(settings)
            adapter.listenUsingSocketSettings(settings)
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            null
        } catch (e: IOException) {
            _lastError.value = "listenUsingSocketSettings failed: ${e.message}"
            null
        }
    }

    /**
     * Formats all [BluetoothSocketSettings] properties for diagnostics on API 36+.
     */
    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    fun summarizeSocketSettings(settings: BluetoothSocketSettings): String {
        return "type=${settings.socketType}, psm=${settings.l2capPsm}, " +
            "rfcommName=${settings.rfcommServiceName}, rfcommUuid=${settings.rfcommUuid}, " +
            "auth=${settings.isAuthenticationRequired}, enc=${settings.isEncryptionRequired}"
    }

    /**
     * Accepts a single incoming connection on [serverSocket] with [timeoutMs] and reports its PSM.
     */
    fun acceptServerSocketOnce(serverSocket: BluetoothServerSocket, timeoutMs: Int = 250): String {
        val psm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) serverSocket.psm else -1
        return try {
            val client = if (timeoutMs > 0) serverSocket.accept(timeoutMs) else serverSocket.accept()
            val summary = "Accepted ${client.remoteDevice?.address ?: "client"} (PSM=$psm)"
            runCatching { client.close() }
            summary
        } catch (e: IOException) {
            "Listen PSM=$psm (${e.message ?: "timed out"})"
        } finally {
            runCatching { serverSocket.close() }
        }
    }

    /**
     * Returns the device's identity address and decoded `ADDRESS_TYPE_*` on API 36+
     * (`BluetoothDevice.getIdentityAddressWithType`).
     */
    @SuppressLint("MissingPermission")
    fun getIdentityAddressSummary(device: BluetoothDevice): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return "Requires API 36+"
        }
        return try {
            val identity = device.identityAddressWithType
            val typeLabel = decodeAddressType(identity.addressType)
            "${identity.address} ($typeLabel)"
        } catch (e: SecurityException) {
            "Permission denied: ${e.message}"
        } catch (e: Throwable) {
            "Unavailable: ${e.message}"
        }
    }

    /**
     * Decodes a [BluetoothDevice] address type constant (`ADDRESS_TYPE_*`).
     */
    fun decodeAddressType(addressType: Int): String = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            addressType == BluetoothDevice.ADDRESS_TYPE_PUBLIC -> "PUBLIC"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            addressType == BluetoothDevice.ADDRESS_TYPE_RANDOM -> "RANDOM"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
            addressType == BluetoothDevice.ADDRESS_TYPE_ANONYMOUS -> "ANONYMOUS"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            addressType == BluetoothDevice.ADDRESS_TYPE_UNKNOWN -> "UNKNOWN"
        else -> "TYPE($addressType)"
    }

    /**
     * Confirms or rejects a passkey pairing request via [BluetoothDevice.setPairingConfirmation].
     */
    @SuppressLint("MissingPermission")
    fun confirmPairing(device: BluetoothDevice, confirm: Boolean): Boolean {
        return try {
            val result = device.setPairingConfirmation(confirm)
            _lastPairingEvent.value = "setPairingConfirmation($confirm) -> $result"
            result
        } catch (e: SecurityException) {
            _lastError.value = "setPairingConfirmation permission denied: ${e.message}"
            false
        }
    }

    /**
     * Submits a UTF-8 PIN for legacy pairing via [BluetoothDevice.setPin].
     */
    @SuppressLint("MissingPermission")
    fun submitPairingPin(device: BluetoothDevice, pin: String): Boolean {
        return try {
            val result = device.setPin(pin.toByteArray(Charsets.UTF_8))
            _lastPairingEvent.value = "setPin -> $result"
            result
        } catch (e: SecurityException) {
            _lastError.value = "setPin permission denied: ${e.message}"
            false
        }
    }

    /**
     * Connects a [BluetoothSocket], optionally writes [outboundPayload] to its [BluetoothSocket.getOutputStream],
     * reads available bytes from [BluetoothSocket.getInputStream], and closes it via [BluetoothSocket.close].
     */
    @SuppressLint("MissingPermission")
    fun connectAndExchangeSocket(
        socket: BluetoothSocket,
        outboundPayload: ByteArray? = null,
    ): Result<String> {
        return try {
            socket.connect()
            if (outboundPayload != null && outboundPayload.isNotEmpty()) {
                val outStream = socket.outputStream
                outStream.write(outboundPayload)
                outStream.flush()
            }
            val inStream = socket.inputStream
            val available = inStream.available()
            val responseText = if (available > 0) {
                val buffer = ByteArray(available.coerceAtMost(256))
                val read = inStream.read(buffer)
                if (read > 0) String(buffer, 0, read, Charsets.UTF_8) else ""
            } else {
                ""
            }
            val summary = "Connected (rx=${responseText.length} chars)"
            _lastPairingEvent.value = summary
            Result.success(summary)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: IOException) {
            Result.failure(e)
        } finally {
            try {
                socket.close()
            } catch (_: IOException) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices() {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) {
            _pairedDevices.value = emptyList()
            return
        }
        try {
            val bonded = adapter.bondedDevices ?: emptySet()
            _pairedDevices.value = bonded.map { it.toClassicDeviceInfo() }
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(): Boolean {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _lastError.value = "Bluetooth is not enabled"
            return false
        }
        _discoveredDevices.value = emptyList()
        try {
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
            return adapter.startDiscovery()
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_SCAN permission: ${e.message}"
            return false
        }
    }

    @SuppressLint("MissingPermission")
    fun cancelDiscovery(): Boolean {
        val adapter = bluetoothAdapter ?: return false
        try {
            return adapter.cancelDiscovery()
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_SCAN permission: ${e.message}"
            return false
        }
    }

    @SuppressLint("MissingPermission")
    fun pairDevice(device: BluetoothDevice): Boolean {
        try {
            return device.createBond()
        } catch (e: SecurityException) {
            _lastError.value = "Missing BLUETOOTH_CONNECT permission: ${e.message}"
            return false
        }
    }

    @SuppressLint("MissingPermission")
    fun pairDeviceByAddress(address: String): Boolean {
        val adapter = bluetoothAdapter ?: return false
        return try {
            val device = adapter.getRemoteDevice(address)
            pairDevice(device)
        } catch (e: Exception) {
            _lastError.value = "Unable to pair with $address: ${e.message}"
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleDiscoveredDevice(device: BluetoothDevice, rssi: Short?) {
        val info = device.toClassicDeviceInfo(rssi)
        _discoveredDevices.update { current ->
            val index = current.indexOfFirst { it.address == info.address }
            if (index >= 0) {
                current.toMutableList().apply { set(index, info) }
            } else {
                current + info
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleBondStateChanged(device: BluetoothDevice, bondStateInt: Int) {
        val bondStatus = DeviceBondStatus.fromInt(bondStateInt)
        refreshPairedDevices()
        _discoveredDevices.update { current ->
            current.map {
                if (it.address == device.address) it.copy(bondState = bondStatus) else it
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun updateDiscoveredDeviceInfo(device: BluetoothDevice) {
        val updated = device.toClassicDeviceInfo()
        _discoveredDevices.update { current ->
            current.map {
                if (it.address == updated.address) updated.copy(rssi = it.rssi) else it
            }
        }
    }

    private fun getBluetoothDeviceExtra(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.toClassicDeviceInfo(rssi: Short? = null): ClassicDeviceInfo {
        val deviceName = try {
            this.name ?: "Unknown Device"
        } catch (_: SecurityException) {
            "Restricted Name"
        }
        val deviceAlias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                this.alias
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }
        val macAddress = this.address ?: "00:00:00:00:00:00"
        val addrType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            try {
                this.addressType
            } catch (_: SecurityException) {
                null
            }
        } else {
            null
        }
        val bond = DeviceBondStatus.fromInt(this.bondState)
        val kind = BluetoothDeviceKind.fromInt(this.type)
        val majorClass = try {
            formatBluetoothClass(this.bluetoothClass)
        } catch (_: SecurityException) {
            "Unknown Class"
        }
        val classSummary = try {
            formatBluetoothClassDetails(this.bluetoothClass)
        } catch (_: SecurityException) {
            "Unknown"
        }
        val deviceUuids = try {
            this.uuids?.map { it.uuid.toString() } ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }

        return ClassicDeviceInfo(
            name = deviceName,
            alias = deviceAlias,
            address = macAddress,
            addressType = addrType,
            bondState = bond,
            deviceKind = kind,
            majorClass = majorClass,
            classSummary = classSummary,
            uuids = deviceUuids,
            rssi = rssi,
            rawDevice = this
        )
    }

    private fun formatBluetoothClass(btClass: BluetoothClass?): String {
        btClass ?: return "Unknown"
        return when (btClass.majorDeviceClass) {
            BluetoothClass.Device.Major.PHONE -> "Phone"
            BluetoothClass.Device.Major.COMPUTER -> "Computer"
            BluetoothClass.Device.Major.AUDIO_VIDEO -> "Audio / Video"
            BluetoothClass.Device.Major.PERIPHERAL -> "Peripheral"
            BluetoothClass.Device.Major.WEARABLE -> "Wearable"
            BluetoothClass.Device.Major.HEALTH -> "Health Device"
            BluetoothClass.Device.Major.NETWORKING -> "Networking"
            BluetoothClass.Device.Major.TOY -> "Toy"
            else -> "Misc (${btClass.deviceClass})"
        }
    }

    private fun formatBluetoothClassDetails(btClass: BluetoothClass?): String {
        btClass ?: return "Unavailable"
        val profiles = buildList {
            if (btClass.doesClassMatch(BluetoothClass.PROFILE_HEADSET)) add("Headset")
            if (btClass.doesClassMatch(BluetoothClass.PROFILE_A2DP)) add("A2DP")
            if (btClass.doesClassMatch(BluetoothClass.PROFILE_HID)) add("HID")
        }
        val services = buildList {
            if (btClass.hasService(BluetoothClass.Service.AUDIO)) add("Audio")
            if (btClass.hasService(BluetoothClass.Service.RENDER)) add("Render")
            if (btClass.hasService(BluetoothClass.Service.TELEPHONY)) add("Telephony")
            if (btClass.hasService(BluetoothClass.Service.NETWORKING)) add("Net")
        }
        return "dev=0x${btClass.deviceClass.toString(16)} · profiles=${profiles.ifEmpty { listOf("None") }.joinToString()} · svc=${services.ifEmpty { listOf("None") }.joinToString()}"
    }
}
