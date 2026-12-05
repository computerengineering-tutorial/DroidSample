package com.example.droidsample.audiopro

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * Wraps [MidiManager] with `FEATURE_MIDI` checks, device discovery, input/output port
 * management, incoming MIDI byte parsing, and outgoing MIDI message transmission.
 */
class MidiDeviceLab(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val hasMidiFeature: Boolean =
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)
    private val midiManager: MidiManager? = if (hasMidiFeature) {
        appContext.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    } else {
        null
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val packetIdGenerator = AtomicLong(1L)

    private val discoveredDevices = LinkedHashMap<Int, MidiDeviceInfo>()
    private var activeDevice: MidiDevice? = null
    private var activeDeviceInfo: MidiDeviceInfo? = null
    private var activeInputPort: MidiInputPort? = null
    private var activeOutputPort: MidiOutputPort? = null
    private var activeInputPortIndex: Int = 0
    private var activeOutputPortIndex: Int = 0
    private var isCallbackRegistered = false

    private val _state = MutableStateFlow<MidiLabState>(
        if (!hasMidiFeature) {
            MidiLabState.Unsupported("Device does not declare PackageManager.FEATURE_MIDI")
        } else if (midiManager == null) {
            MidiLabState.Unsupported("MidiManager system service unavailable")
        } else {
            MidiLabState.Ready()
        },
    )
    val state: StateFlow<MidiLabState> = _state.asStateFlow()

    private val _packetLogs = MutableStateFlow<List<MidiPacketLog>>(emptyList())
    val packetLogs: StateFlow<List<MidiPacketLog>> = _packetLogs.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<MidiPacketLog>(extraBufferCapacity = 64)
    val incomingPackets: SharedFlow<MidiPacketLog> = _incomingPackets.asSharedFlow()

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            discoveredDevices[device.id] = device
            publishReadyState()
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            discoveredDevices.remove(device.id)
            if (activeDeviceInfo?.id == device.id) {
                closeActiveDevice()
            } else {
                publishReadyState()
            }
        }
    }

    private val midiReceiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            if (count <= 0 || offset < 0 || offset + count > msg.size) return
            val slice = msg.copyOfRange(offset, offset + count)
            val deviceName = activeDeviceInfo?.displayName() ?: "Unknown MIDI Device"
            val parsed = parseMidiPacket(
                bytes = slice,
                direction = MidiDirection.INCOMING,
                deviceName = deviceName,
                portIndex = activeOutputPortIndex,
            )
            appendLog(parsed)
            _incomingPackets.tryEmit(parsed)
        }
    }

    init {
        if (midiManager != null) {
            refreshDevices()
        }
    }

    /**
     * Enumerates currently connected MIDI devices and updates [state].
     */
    fun refreshDevices(): List<MidiEndpointInfo> {
        val manager = midiManager ?: return emptyList()
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).toList()
        } else {
            @Suppress("DEPRECATION")
            manager.devices.toList()
        }
        discoveredDevices.clear()
        infos.forEach { discoveredDevices[it.id] = it }
        publishReadyState()
        return discoveredDevices.values.map { it.toEndpointInfo() }
    }

    /**
     * Registers [MidiManager.DeviceCallback] for hot-plug discovery.
     */
    fun startDiscovery() {
        val manager = midiManager ?: return
        if (isCallbackRegistered) return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.registerDeviceCallback(
                    MidiManager.TRANSPORT_MIDI_BYTE_STREAM,
                    mainExecutor,
                    deviceCallback,
                )
            } else {
                @Suppress("DEPRECATION")
                manager.registerDeviceCallback(deviceCallback, mainHandler)
            }
            isCallbackRegistered = true
            refreshDevices()
        }.onFailure { throwable ->
            _state.value = MidiLabState.Error(
                throwable.message ?: "Failed to register MIDI device callback",
            )
        }
    }

    /**
     * Unregisters [MidiManager.DeviceCallback].
     */
    fun stopDiscovery() {
        val manager = midiManager ?: return
        if (!isCallbackRegistered) return
        runCatching { manager.unregisterDeviceCallback(deviceCallback) }
        isCallbackRegistered = false
    }

    /**
     * Opens the MIDI device matching [deviceId] and connects its input/output ports when available.
     *
     * Note on Android MIDI port naming:
     * - Output ports on a [MidiDevice] emit bytes from the device into our [MidiReceiver].
     * - Input ports on a [MidiDevice] accept bytes sent from this app to the device.
     */
    fun openDevice(
        deviceId: Int,
        inputPortIndex: Int = 0,
        outputPortIndex: Int = 0,
    ): Result<Unit> {
        val manager = midiManager
            ?: return Result.failure(UnsupportedOperationException("MIDI is not supported on this device"))
        val info = discoveredDevices[deviceId]
            ?: return Result.failure(IllegalArgumentException("MIDI device $deviceId not found"))

        closeActiveDevice()

        return runCatching {
            manager.openDevice(
                info,
                { device ->
                    if (device == null) {
                        _state.value = MidiLabState.Error("Failed to open MIDI device ${info.displayName()}")
                        return@openDevice
                    }
                    activeDevice = device
                    activeDeviceInfo = info

                    if (info.inputPortCount > inputPortIndex && inputPortIndex >= 0) {
                        activeInputPort = device.openInputPort(inputPortIndex)
                        activeInputPortIndex = inputPortIndex
                    }
                    if (info.outputPortCount > outputPortIndex && outputPortIndex >= 0) {
                        activeOutputPort = device.openOutputPort(outputPortIndex)?.apply {
                            connect(midiReceiver)
                        }
                        activeOutputPortIndex = outputPortIndex
                    }
                    publishReadyState()
                },
                mainHandler,
            )
        }.onFailure { throwable ->
            _state.value = MidiLabState.Error(
                throwable.message ?: "Failed to open MIDI device",
            )
        }
    }

    /**
     * Sends a MIDI Note On message (channel 1..16, note 0..127, velocity 0..127).
     */
    fun sendNoteOn(channel: Int = 1, note: Int, velocity: Int = 100): Result<Unit> {
        val ch = (channel.coerceIn(1, 16) - 1)
        val status = (0x90 or ch).toByte()
        val data1 = note.coerceIn(0, 127).toByte()
        val data2 = velocity.coerceIn(0, 127).toByte()
        return sendRawBytes(byteArrayOf(status, data1, data2))
    }

    /**
     * Sends a MIDI Note Off message (channel 1..16, note 0..127, velocity 0..127).
     */
    fun sendNoteOff(channel: Int = 1, note: Int, velocity: Int = 0): Result<Unit> {
        val ch = (channel.coerceIn(1, 16) - 1)
        val status = (0x80 or ch).toByte()
        val data1 = note.coerceIn(0, 127).toByte()
        val data2 = velocity.coerceIn(0, 127).toByte()
        return sendRawBytes(byteArrayOf(status, data1, data2))
    }

    /**
     * Sends a MIDI Control Change (CC) message (channel 1..16, controller 0..127, value 0..127).
     */
    fun sendControlChange(channel: Int = 1, controller: Int, value: Int): Result<Unit> {
        val ch = (channel.coerceIn(1, 16) - 1)
        val status = (0xB0 or ch).toByte()
        val data1 = controller.coerceIn(0, 127).toByte()
        val data2 = value.coerceIn(0, 127).toByte()
        return sendRawBytes(byteArrayOf(status, data1, data2))
    }

    /**
     * Sends a 14-bit MIDI Pitch Bend message (channel 1..16, bendValue 0..16383, center = 8192).
     */
    fun sendPitchBend(channel: Int = 1, bendValue: Int = 8192): Result<Unit> {
        val ch = (channel.coerceIn(1, 16) - 1)
        val clamped = bendValue.coerceIn(0, 16383)
        val lsb = (clamped and 0x7F).toByte()
        val msb = ((clamped shr 7) and 0x7F).toByte()
        val status = (0xE0 or ch).toByte()
        return sendRawBytes(byteArrayOf(status, lsb, msb))
    }

    /**
     * Sends raw MIDI bytes to the currently opened input port and logs the packet.
     */
    fun sendRawBytes(bytes: ByteArray): Result<Unit> {
        val port = activeInputPort
            ?: return Result.failure(IllegalStateException("No MIDI input port is currently open"))
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("MIDI payload cannot be empty"))
        }

        return runCatching {
            port.send(bytes, 0, bytes.size)
            val deviceName = activeDeviceInfo?.displayName() ?: "MIDI Output"
            val parsed = parseMidiPacket(
                bytes = bytes,
                direction = MidiDirection.OUTGOING,
                deviceName = deviceName,
                portIndex = activeInputPortIndex,
            )
            appendLog(parsed)
        }
    }

    /**
     * Clears the accumulated MIDI packet log.
     */
    fun clearLogs() {
        _packetLogs.value = emptyList()
    }

    /**
     * Closes any open MIDI ports and the active [MidiDevice].
     */
    fun closeActiveDevice() {
        runCatching { activeOutputPort?.disconnect(midiReceiver) }
        runCatching { activeOutputPort?.close() }
        runCatching { activeInputPort?.close() }
        runCatching { activeDevice?.close() }
        activeOutputPort = null
        activeInputPort = null
        activeDevice = null
        activeDeviceInfo = null
        if (midiManager != null) {
            publishReadyState()
        }
    }

    /**
     * Stops discovery and releases all active MIDI resources.
     */
    fun release() {
        stopDiscovery()
        closeActiveDevice()
    }

    private fun publishReadyState() {
        if (midiManager == null) return
        _state.value = MidiLabState.Ready(
            devices = discoveredDevices.values.map { it.toEndpointInfo() },
            activeDeviceId = activeDeviceInfo?.id,
            isInputPortOpen = activeInputPort != null,
            isOutputPortOpen = activeOutputPort != null,
        )
    }

    private fun appendLog(entry: MidiPacketLog) {
        val current = _packetLogs.value
        val updated = (listOf(entry) + current).take(MAX_LOG_ENTRIES)
        _packetLogs.value = updated
    }

    private fun parseMidiPacket(
        bytes: ByteArray,
        direction: MidiDirection,
        deviceName: String,
        portIndex: Int,
    ): MidiPacketLog {
        val status = bytes[0].toInt() and 0xFF
        val command = status and 0xF0
        val channel = (status and 0x0F) + 1
        val data1 = if (bytes.size > 1) bytes[1].toInt() and 0x7F else 0
        val data2 = if (bytes.size > 2) bytes[2].toInt() and 0x7F else 0

        val messageType = when (command) {
            0x80 -> MidiMessageType.NOTE_OFF
            0x90 -> if (data2 == 0) MidiMessageType.NOTE_OFF else MidiMessageType.NOTE_ON
            0xB0 -> MidiMessageType.CONTROL_CHANGE
            0xE0 -> MidiMessageType.PITCH_BEND
            0xC0 -> MidiMessageType.PROGRAM_CHANGE
            else -> MidiMessageType.OTHER
        }

        val summary = when (messageType) {
            MidiMessageType.NOTE_ON -> "Ch $channel Note On #$data1 vel=$data2"
            MidiMessageType.NOTE_OFF -> "Ch $channel Note Off #$data1 vel=$data2"
            MidiMessageType.CONTROL_CHANGE -> "Ch $channel CC #$data1 val=$data2"
            MidiMessageType.PITCH_BEND -> {
                val bend = (data2 shl 7) or data1
                "Ch $channel Pitch Bend $bend"
            }
            MidiMessageType.PROGRAM_CHANGE -> "Ch $channel Program #$data1"
            MidiMessageType.OTHER -> "Raw (${bytes.size} bytes)"
        }

        val rawHex = bytes.joinToString(" ") { byte ->
            "%02X".format(byte.toInt() and 0xFF)
        }

        return MidiPacketLog(
            id = packetIdGenerator.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            direction = direction,
            deviceName = deviceName,
            portIndex = portIndex,
            channel = channel,
            messageType = messageType,
            data1 = data1,
            data2 = data2,
            summary = summary,
            rawHex = rawHex,
        )
    }

    private fun MidiDeviceInfo.toEndpointInfo(): MidiEndpointInfo {
        val props = properties
        val manufacturer = props.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER).orEmpty()
        val product = props.getString(MidiDeviceInfo.PROPERTY_PRODUCT).orEmpty()
        val name = displayName()
        val deviceType = when (type) {
            MidiDeviceInfo.TYPE_USB -> MidiDeviceType.USB
            MidiDeviceInfo.TYPE_VIRTUAL -> MidiDeviceType.VIRTUAL
            MidiDeviceInfo.TYPE_BLUETOOTH -> MidiDeviceType.BLUETOOTH
            else -> MidiDeviceType.UNKNOWN
        }
        return MidiEndpointInfo(
            deviceId = id,
            name = name,
            manufacturer = manufacturer,
            product = product,
            type = deviceType,
            inputPortCount = inputPortCount,
            outputPortCount = outputPortCount,
            isPrivate = isPrivate,
        )
    }

    private fun MidiDeviceInfo.displayName(): String {
        val props = properties
        return props.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: props.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
            ?: "MIDI Device #$id"
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 200
    }
}
