package com.example.droidsample.sensors

import android.content.Context
import android.hardware.HardwareBuffer
import android.hardware.Sensor
import android.hardware.SensorDirectChannel
import android.hardware.SensorManager
import android.os.Build
import android.os.MemoryFile
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Backing memory transport for [SensorDirectChannel] (API 26+).
 *
 * @property displayName Human-readable transport label.
 */
enum class DirectChannelBackingType(val displayName: String) {
    /** Shared ashmem region wrapped by [MemoryFile]. */
    MEMORY_FILE("MemoryFile (Ashmem)"),

    /** Graphic/sensor shared buffer wrapped by [HardwareBuffer]. */
    HARDWARE_BUFFER("HardwareBuffer"),
}

/**
 * Reporting rate levels supported by [SensorDirectChannel.configure] (API 26+).
 *
 * @property displayName Human-readable rate label.
 * @property rateLevel Underlying [SensorDirectChannel] constant.
 */
enum class DirectChannelRateLevel(val displayName: String, val rateLevel: Int) {
    /** Stop direct reporting on the configured sensor. */
    STOP("Stop", SensorDirectChannel.RATE_STOP),

    /** Normal direct reporting rate (~50 Hz). */
    NORMAL("Normal (~50 Hz)", SensorDirectChannel.RATE_NORMAL),

    /** Fast direct reporting rate (~200 Hz). */
    FAST("Fast (~200 Hz)", SensorDirectChannel.RATE_FAST),

    /** Very fast direct reporting rate (~800 Hz). */
    VERY_FAST("Very Fast (~800 Hz)", SensorDirectChannel.RATE_VERY_FAST),
}

/**
 * Metadata snapshot for an active or recently probed [HardwareBuffer].
 *
 * @property formatName Human-readable [HardwareBuffer] pixel/blob format.
 * @property isSupported Result of [HardwareBuffer.isSupported] for sensor direct data usage.
 * @property width Buffer width in elements/bytes.
 * @property height Buffer height in elements.
 * @property layers Buffer layer count.
 * @property usageFlags Bitmask returned by [HardwareBuffer.getUsage].
 * @property isClosed Current closed state from [HardwareBuffer.isClosed].
 */
data class HardwareBufferProbeInfo(
    val formatName: String,
    val isSupported: Boolean,
    val width: Int,
    val height: Int,
    val layers: Int,
    val usageFlags: Long,
    val isClosed: Boolean,
)

/**
 * Metadata and ring-buffer preview snapshot for an active [MemoryFile].
 *
 * @property lengthBytes Allocated size from [MemoryFile.length].
 * @property isPurgingAllowed Purging state from [MemoryFile.isPurgingAllowed].
 * @property nonZeroByteCount Count of non-zero bytes observed in the sampled header window.
 * @property headerPreviewHex Hexadecimal dump of the first 64 bytes read via [MemoryFile.readBytes].
 */
data class MemoryFileProbeInfo(
    val lengthBytes: Int,
    val isPurgingAllowed: Boolean,
    val nonZeroByteCount: Int,
    val headerPreviewHex: String,
)

/**
 * UI state exposed by [DirectChannelLab] for interactive [SensorDirectChannel] diagnostics.
 *
 * @property isApiSupported Whether the device runs API 26+ where direct channels exist.
 * @property isChannelOpen Current open state from [SensorDirectChannel.isOpen].
 * @property activeSensorName Name of the sensor currently configured on the direct channel.
 * @property backingType Selected shared-memory backing transport.
 * @property rateLevel Selected direct reporting rate level.
 * @property reportToken Token returned by [SensorDirectChannel.configure] (> 0 on success).
 * @property hardwareBufferInfo Latest [HardwareBuffer] allocation metadata, if applicable.
 * @property memoryFileInfo Latest [MemoryFile] ring-buffer inspection, if applicable.
 * @property formatSupportMatrix Capability matrix from [HardwareBuffer.isSupported] across formats.
 * @property logs Chronological diagnostic log lines.
 */
data class DirectChannelState(
    val isApiSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
    val isChannelOpen: Boolean = false,
    val activeSensorName: String = "None",
    val backingType: DirectChannelBackingType = DirectChannelBackingType.MEMORY_FILE,
    val rateLevel: DirectChannelRateLevel = DirectChannelRateLevel.NORMAL,
    val reportToken: Int = 0,
    val hardwareBufferInfo: HardwareBufferProbeInfo? = null,
    val memoryFileInfo: MemoryFileProbeInfo? = null,
    val formatSupportMatrix: List<Pair<String, Boolean>> = emptyList(),
    val logs: List<String> = emptyList(),
)

/**
 * Manages [SensorDirectChannel] lifecycle, [MemoryFile] ashmem ring-buffer inspection, and
 * [HardwareBuffer] capability probing on Android O (API 26) and newer.
 */
class DirectChannelLab(private val context: Context) {

    private val sensorManager: SensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    private val inventoryManager: SensorInventoryManager by lazy {
        SensorInventoryManager(context)
    }

    private val _state = MutableStateFlow(DirectChannelState())

    /**
     * Reactive [StateFlow] of the current [DirectChannelState].
     */
    val state: StateFlow<DirectChannelState> = _state.asStateFlow()

    private var activeChannel: SensorDirectChannel? = null
    private var activeMemoryFile: MemoryFile? = null
    private var activeHardwareBuffer: HardwareBuffer? = null

    /**
     * Returns all sensors on the device that support the requested [backingType].
     */
    fun getCompatibleSensors(backingType: DirectChannelBackingType): List<SensorMetadata> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
        return inventoryManager.getAllSensors().filter { meta ->
            when (backingType) {
                DirectChannelBackingType.MEMORY_FILE -> meta.supportsMemoryFileDirectChannel
                DirectChannelBackingType.HARDWARE_BUFFER -> meta.supportsHardwareBufferDirectChannel
            }
        }
    }

    /**
     * Probes [HardwareBuffer.isSupported] across common formats and usage flags (API 26+).
     */
    fun probeHardwareBufferFormats() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            appendLog("HardwareBuffer requires API 26+.")
            return
        }
        val matrix = probeFormatMatrixApi26()
        _state.update { it.copy(formatSupportMatrix = matrix) }
        val supportedCount = matrix.count { it.second }
        appendLog("Probed ${matrix.size} HardwareBuffer format combinations ($supportedCount supported).")
    }

    /**
     * Allocates the chosen [backingType] buffer, creates a [SensorDirectChannel], and configures
     * [sensorType] at [rateLevel] (API 26+).
     */
    fun startAndConfigure(
        sensorType: Int,
        backingType: DirectChannelBackingType,
        rateLevel: DirectChannelRateLevel,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            appendLog("SensorDirectChannel requires Android 8.0 (API 26+).")
            return
        }
        stopAndCloseInternal(silent = true)

        val sensor = sensorManager.getDefaultSensor(sensorType)
        if (sensor == null) {
            appendLog("No default sensor found for type $sensorType.")
            return
        }

        startChannelApi26(sensor, backingType, rateLevel)
    }

    /**
     * Reconfigures the active [SensorDirectChannel] to [rateLevel] (including [DirectChannelRateLevel.STOP]).
     */
    fun reconfigureRate(sensorType: Int, rateLevel: DirectChannelRateLevel) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = activeChannel
        val sensor = sensorManager.getDefaultSensor(sensorType)
        if (channel == null || sensor == null || !channel.isOpen) {
            appendLog("Cannot reconfigure: no open direct channel.")
            return
        }
        val token = channel.configure(sensor, rateLevel.rateLevel)
        _state.update {
            it.copy(
                rateLevel = rateLevel,
                reportToken = token,
                isChannelOpen = channel.isOpen,
            )
        }
        appendLog("Reconfigured ${sensor.name} -> ${rateLevel.displayName} (token=$token).")
    }

    /**
     * Reads the first 64 bytes from the active [MemoryFile] ring buffer using [MemoryFile.readBytes].
     */
    fun readMemoryFileSample() {
        val mf = activeMemoryFile
        if (mf == null) {
            appendLog("No active MemoryFile to inspect.")
            return
        }
        val sample = inspectMemoryFile(mf)
        _state.update { it.copy(memoryFileInfo = sample) }
        appendLog("Read ${sample.lengthBytes}B MemoryFile (${sample.nonZeroByteCount} non-zero bytes in 64B header).")
    }

    /**
     * Closes any open [SensorDirectChannel] and releases its underlying [MemoryFile] or [HardwareBuffer].
     */
    fun stopAndClose() {
        stopAndCloseInternal(silent = false)
    }

    /**
     * Clears diagnostic log entries from [DirectChannelState.logs].
     */
    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun probeFormatMatrixApi26(): List<Pair<String, Boolean>> {
        val sensorUsage = HardwareBuffer.USAGE_SENSOR_DIRECT_DATA or HardwareBuffer.USAGE_CPU_READ_OFTEN
        val gfxUsage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_CPU_WRITE_OFTEN
        return listOf(
            "BLOB + SENSOR_DIRECT" to HardwareBuffer.isSupported(4096, 1, HardwareBuffer.BLOB, 1, sensorUsage),
            "BLOB + CPU_READ_OFTEN" to HardwareBuffer.isSupported(1024, 1, HardwareBuffer.BLOB, 1, HardwareBuffer.USAGE_CPU_READ_OFTEN),
            "RGBA_8888 + GPU_SAMPLED" to HardwareBuffer.isSupported(64, 64, HardwareBuffer.RGBA_8888, 1, gfxUsage),
            "RGBA_FP16 + GPU_SAMPLED" to HardwareBuffer.isSupported(64, 64, HardwareBuffer.RGBA_FP16, 1, gfxUsage),
            "RGB_565 + GPU_SAMPLED" to HardwareBuffer.isSupported(64, 64, HardwareBuffer.RGB_565, 1, gfxUsage),
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun startChannelApi26(
        sensor: Sensor,
        backingType: DirectChannelBackingType,
        rateLevel: DirectChannelRateLevel,
    ) {
        when (backingType) {
            DirectChannelBackingType.MEMORY_FILE -> {
                try {
                    val mf = MemoryFile("droid_direct_sensor", DIRECT_BUFFER_BYTES)
                    val zeroInit = ByteArray(64)
                    mf.writeBytes(zeroInit, 0, 0, zeroInit.size)
                    try {
                        @Suppress("DEPRECATION")
                        mf.allowPurging(false)
                    } catch (_: IOException) {
                        // Some devices disallow changing purging state; non-fatal.
                    }
                    // Verify stream accessors are valid on the ashmem region
                    val streamAvailable = mf.inputStream != null && mf.outputStream != null
                    val channel = sensorManager.createDirectChannel(mf)
                    val token = channel.configure(sensor, rateLevel.rateLevel)
                    activeMemoryFile = mf
                    activeChannel = channel
                    val mfProbe = inspectMemoryFile(mf)
                    _state.update {
                        it.copy(
                            isChannelOpen = channel.isOpen,
                            activeSensorName = sensor.name,
                            backingType = backingType,
                            rateLevel = rateLevel,
                            reportToken = token,
                            memoryFileInfo = mfProbe,
                            hardwareBufferInfo = null,
                        )
                    }
                    appendLog(
                        "Opened MemoryFile channel (type=${SensorDirectChannel.TYPE_MEMORY_FILE}, " +
                            "streams=$streamAvailable, token=$token, open=${channel.isOpen}).",
                    )
                } catch (e: Exception) {
                    appendLog("MemoryFile channel failed: ${e.message ?: e::class.java.simpleName}")
                }
            }

            DirectChannelBackingType.HARDWARE_BUFFER -> {
                val usage = HardwareBuffer.USAGE_SENSOR_DIRECT_DATA or HardwareBuffer.USAGE_CPU_READ_OFTEN
                val supported = HardwareBuffer.isSupported(
                    DIRECT_BUFFER_BYTES,
                    1,
                    HardwareBuffer.BLOB,
                    1,
                    usage,
                )
                if (!supported) {
                    val fallbackInfo = HardwareBufferProbeInfo(
                        formatName = "BLOB",
                        isSupported = false,
                        width = DIRECT_BUFFER_BYTES,
                        height = 1,
                        layers = 1,
                        usageFlags = usage,
                        isClosed = true,
                    )
                    _state.update {
                        it.copy(
                            isChannelOpen = false,
                            activeSensorName = sensor.name,
                            backingType = backingType,
                            hardwareBufferInfo = fallbackInfo,
                            memoryFileInfo = null,
                        )
                    }
                    appendLog("HardwareBuffer BLOB + USAGE_SENSOR_DIRECT_DATA not supported on this device.")
                    return
                }
                try {
                    val hb = HardwareBuffer.create(
                        DIRECT_BUFFER_BYTES,
                        1,
                        HardwareBuffer.BLOB,
                        1,
                        usage,
                    )
                    val channel = sensorManager.createDirectChannel(hb)
                    val token = channel.configure(sensor, rateLevel.rateLevel)
                    activeHardwareBuffer = hb
                    activeChannel = channel
                    val info = HardwareBufferProbeInfo(
                        formatName = "BLOB",
                        isSupported = true,
                        width = hb.width,
                        height = hb.height,
                        layers = hb.layers,
                        usageFlags = hb.usage,
                        isClosed = hb.isClosed,
                    )
                    _state.update {
                        it.copy(
                            isChannelOpen = channel.isOpen,
                            activeSensorName = sensor.name,
                            backingType = backingType,
                            rateLevel = rateLevel,
                            reportToken = token,
                            hardwareBufferInfo = info,
                            memoryFileInfo = null,
                        )
                    }
                    appendLog(
                        "Opened HardwareBuffer channel (type=${SensorDirectChannel.TYPE_HARDWARE_BUFFER}, " +
                            "token=$token, open=${channel.isOpen}).",
                    )
                } catch (e: Exception) {
                    appendLog("HardwareBuffer channel failed: ${e.message ?: e::class.java.simpleName}")
                }
            }
        }
    }

    private fun inspectMemoryFile(mf: MemoryFile): MemoryFileProbeInfo {
        val buf = ByteArray(64)
        val readCount = try {
            mf.readBytes(buf, 0, 0, buf.size)
        } catch (_: IOException) {
            0
        }
        val slice = buf.take(readCount.coerceAtLeast(0))
        val nonZero = slice.count { it != 0.toByte() }
        val hex = slice.chunked(16).joinToString("\n") { row ->
            row.joinToString(" ") { b -> String.format(Locale.US, "%02X", b.toInt() and 0xFF) }
        }
        @Suppress("DEPRECATION")
        val purgingAllowed = mf.isPurgingAllowed
        return MemoryFileProbeInfo(
            lengthBytes = mf.length(),
            isPurgingAllowed = purgingAllowed,
            nonZeroByteCount = nonZero,
            headerPreviewHex = hex.ifEmpty { "(empty)" },
        )
    }

    private fun stopAndCloseInternal(silent: Boolean) {
        try {
            activeChannel?.close()
        } catch (_: Exception) {
        }
        activeChannel = null

        try {
            activeMemoryFile?.close()
        } catch (_: Exception) {
        }
        activeMemoryFile = null

        var closedHwInfo = _state.value.hardwareBufferInfo
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activeHardwareBuffer?.let { hb ->
                try {
                    hb.close()
                } catch (_: Exception) {
                }
                closedHwInfo = closedHwInfo?.copy(isClosed = hb.isClosed)
            }
        }
        activeHardwareBuffer = null

        _state.update {
            it.copy(
                isChannelOpen = false,
                reportToken = 0,
                hardwareBufferInfo = closedHwInfo,
            )
        }
        if (!silent) {
            appendLog("Direct channel and backing buffer closed.")
        }
    }

    private fun appendLog(message: String) {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        _state.update { state ->
            state.copy(logs = (listOf("[$ts] $message") + state.logs).take(60))
        }
    }

    private companion object {
        private const val DIRECT_BUFFER_BYTES = 4096
    }
}
