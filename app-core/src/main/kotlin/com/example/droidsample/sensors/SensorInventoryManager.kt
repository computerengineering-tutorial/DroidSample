package com.example.droidsample.sensors

import android.content.Context
import android.hardware.HardwareBuffer
import android.hardware.Sensor
import android.hardware.SensorAdditionalInfo
import android.hardware.SensorDirectChannel
import android.hardware.SensorEvent
import android.hardware.SensorEventCallback
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.MemoryFile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Categorization of Android hardware and software sensors.
 */
enum class SensorCategory(val displayName: String) {
    ALL("All Sensors"),
    MOTION("Motion"),
    ENVIRONMENTAL("Environmental"),
    POSITION("Position & Orientation"),
    HEALTH("Health & Pedometer"),
    OTHER("Other")
}

/**
 * Sensor reporting mode indicating when events are dispatched.
 */
enum class SensorReportingMode(val displayName: String) {
    CONTINUOUS("Continuous"),
    ON_CHANGE("On Change"),
    ONE_SHOT("One-Shot"),
    SPECIAL_TRIGGER("Special Trigger"),
    UNKNOWN("Unknown")
}

/**
 * Comprehensive metadata description for a hardware or composite sensor.
 */
data class SensorMetadata(
    val id: Int,
    val name: String,
    val vendor: String,
    val version: Int,
    val type: Int,
    val typeName: String,
    val category: SensorCategory,
    val maxRange: Float,
    val resolution: Float,
    val powerMa: Float,
    val minDelayUs: Int,
    val maxDelayUs: Int,
    val reportingMode: SensorReportingMode,
    val isWakeUpSensor: Boolean,
    val isDynamicSensor: Boolean,
    val fifoMaxEventCount: Int,
    val fifoReservedEventCount: Int,
    val stringType: String,
    val isAdditionalInfoSupported: Boolean = false,
    val highestDirectReportRateLevel: Int = 0,
    val supportsMemoryFileDirectChannel: Boolean = false,
    val supportsHardwareBufferDirectChannel: Boolean = false,
    val debugSummary: String = ""
)

/**
 * Events emitted when hot-pluggable dynamic sensors are connected or disconnected.
 */
sealed class DynamicSensorEvent {
    data class Connected(val sensor: SensorMetadata) : DynamicSensorEvent()
    data class Disconnected(val sensor: SensorMetadata) : DynamicSensorEvent()
}

/**
 * Snapshot of a [SensorAdditionalInfo] frame delivered via [SensorEventCallback.onSensorAdditionalInfo].
 *
 * @property sensorName Name of the sensor that emitted the additional info frame.
 * @property sensorType Integer [Sensor] type constant.
 * @property type Additional info payload type (`SensorAdditionalInfo.TYPE_*`).
 * @property typeLabel Human-readable label for [type].
 * @property serial Sequence number of this additional info packet.
 * @property floatValuesSummary Formatted summary of [SensorAdditionalInfo.floatValues].
 * @property intValuesSummary Formatted summary of [SensorAdditionalInfo.intValues].
 * @property timestampMs Wall-clock epoch timestamp in milliseconds when the frame was received.
 */
data class SensorAdditionalInfoSample(
    val sensorName: String = "",
    val sensorType: Int = 0,
    val type: Int = 0,
    val typeLabel: String = "Unknown",
    val serial: Int = 0,
    val floatValuesSummary: String = "[]",
    val intValuesSummary: String = "[]",
    val timestampMs: Long = 0L,
)

/**
 * Reference physical constants and coordinate axis identifiers exposed by [SensorManager].
 *
 * @property axisX Positive X-axis identifier ([SensorManager.AXIS_X]).
 * @property axisY Positive Y-axis identifier ([SensorManager.AXIS_Y]).
 * @property axisZ Positive Z-axis identifier ([SensorManager.AXIS_Z]).
 * @property axisMinusX Negative X-axis identifier ([SensorManager.AXIS_MINUS_X]).
 * @property axisMinusY Negative Y-axis identifier ([SensorManager.AXIS_MINUS_Y]).
 * @property axisMinusZ Negative Z-axis identifier ([SensorManager.AXIS_MINUS_Z]).
 * @property gravityEarth Standard Earth gravity in m/s² ([SensorManager.GRAVITY_EARTH]).
 * @property gravityMoon Lunar surface gravity in m/s² ([SensorManager.GRAVITY_MOON]).
 * @property gravityMars Martian surface gravity in m/s² ([SensorManager.GRAVITY_MARS]).
 * @property lightSunlightMax Maximum direct sunlight illuminance in lx ([SensorManager.LIGHT_SUNLIGHT_MAX]).
 * @property lightOvercast Overcast sky illuminance in lx ([SensorManager.LIGHT_OVERCAST]).
 * @property pressureStandardAtmosphere Standard sea-level atmospheric pressure in hPa ([SensorManager.PRESSURE_STANDARD_ATMOSPHERE]).
 */
data class SensorReferenceConstants(
    val axisX: Int = SensorManager.AXIS_X,
    val axisY: Int = SensorManager.AXIS_Y,
    val axisZ: Int = SensorManager.AXIS_Z,
    val axisMinusX: Int = SensorManager.AXIS_MINUS_X,
    val axisMinusY: Int = SensorManager.AXIS_MINUS_Y,
    val axisMinusZ: Int = SensorManager.AXIS_MINUS_Z,
    val gravityEarth: Float = SensorManager.GRAVITY_EARTH,
    val gravityMoon: Float = SensorManager.GRAVITY_MOON,
    val gravityMars: Float = SensorManager.GRAVITY_MARS,
    val lightSunlightMax: Float = SensorManager.LIGHT_SUNLIGHT_MAX,
    val lightOvercast: Float = SensorManager.LIGHT_OVERCAST,
    val pressureStandardAtmosphere: Float = SensorManager.PRESSURE_STANDARD_ATMOSPHERE,
)

/**
 * Discovers and inspects device hardware and synthetic sensors via [SensorManager].
 */
class SensorInventoryManager(private val context: Context) {

    private val sensorManager: SensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    /**
     * Queries all available sensors on the device.
     */
    fun getAllSensors(): List<SensorMetadata> {
        val rawList = sensorManager.getSensorList(Sensor.TYPE_ALL) ?: emptyList()
        return rawList.map { sensorToMetadata(it) }
    }

    /**
     * Filters sensors by broad architectural category.
     */
    fun getSensorsByCategory(category: SensorCategory): List<SensorMetadata> {
        val all = getAllSensors()
        return if (category == SensorCategory.ALL) all else all.filter { it.category == category }
    }

    /**
     * Checks if a specific sensor type is present on this hardware.
     */
    fun isSensorAvailable(sensorType: Int): Boolean {
        return sensorManager.getDefaultSensor(sensorType) != null
    }

    /**
     * Returns the default sensor instance for a given type.
     */
    fun getDefaultSensor(sensorType: Int): Sensor? {
        return sensorManager.getDefaultSensor(sensorType)
    }

    /**
     * Checks whether the device supports hot-pluggable dynamic sensor discovery (API 24+).
     */
    fun isDynamicSensorDiscoverySupported(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            sensorManager.isDynamicSensorDiscoverySupported
        } else {
            false
        }
    }

    /**
     * Queries currently connected dynamic sensors of the given [sensorType] (API 24+).
     */
    fun getDynamicSensors(sensorType: Int = Sensor.TYPE_ALL): List<SensorMetadata> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return emptyList()
        val rawList = sensorManager.getDynamicSensorList(sensorType) ?: emptyList()
        return rawList.map { sensorToMetadata(it) }
    }

    /**
     * Observes dynamic sensor connection and disconnection events via
     * [SensorManager.registerDynamicSensorCallback] (API 24+).
     */
    fun observeDynamicSensors(): Flow<DynamicSensorEvent> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !isDynamicSensorDiscoverySupported()) {
            close()
            return@callbackFlow
        }

        val callback = object : SensorManager.DynamicSensorCallback() {
            override fun onDynamicSensorConnected(sensor: Sensor?) {
                if (sensor != null) {
                    trySend(DynamicSensorEvent.Connected(sensorToMetadata(sensor)))
                }
            }

            override fun onDynamicSensorDisconnected(sensor: Sensor?) {
                if (sensor != null) {
                    trySend(DynamicSensorEvent.Disconnected(sensorToMetadata(sensor)))
                }
            }
        }

        sensorManager.registerDynamicSensorCallback(callback)
        awaitClose {
            sensorManager.unregisterDynamicSensorCallback(callback)
        }
    }

    /**
     * Creates a [SensorDirectChannel] backed by a [MemoryFile] for low-latency direct reporting (API 26+).
     * Returns null on older API levels or if creation fails.
     */
    fun createMemoryFileDirectChannel(memoryFile: MemoryFile): SensorDirectChannel? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            sensorManager.createDirectChannel(memoryFile)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Creates a [SensorDirectChannel] backed by a [HardwareBuffer] for low-latency direct reporting (API 26+).
     * Returns null on older API levels or if creation fails.
     */
    fun createHardwareBufferDirectChannel(hardwareBuffer: HardwareBuffer): SensorDirectChannel? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            sensorManager.createDirectChannel(hardwareBuffer)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Checks whether the default sensor of [sensorType] supports the given [SensorDirectChannel] type (API 26+).
     */
    fun isDirectChannelSupported(sensorType: Int, channelType: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val sensor = sensorManager.getDefaultSensor(sensorType) ?: return false
        return sensor.isDirectChannelTypeSupported(channelType)
    }

    /**
     * Flushes the hardware FIFO for all sensors registered with [listener].
     */
    fun flush(listener: SensorEventListener): Boolean {
        return sensorManager.flush(listener)
    }

    /**
     * Observes [SensorAdditionalInfo] packets emitted by the default sensor of [sensorType]
     * using [SensorEventCallback.onSensorAdditionalInfo].
     */
    fun observeAdditionalInfo(sensorType: Int = Sensor.TYPE_ACCELEROMETER): Flow<SensorAdditionalInfoSample> = callbackFlow {
        val sensor = sensorManager.getDefaultSensor(sensorType)
        if (sensor == null) {
            close()
            return@callbackFlow
        }

        val callback = object : SensorEventCallback() {
            override fun onSensorAdditionalInfo(info: SensorAdditionalInfo) {
                val floatSummary = info.floatValues?.joinToString(prefix = "[", postfix = "]") {
                    String.format(java.util.Locale.US, "%.3f", it)
                } ?: "[]"
                val intSummary = info.intValues?.joinToString(prefix = "[", postfix = "]") ?: "[]"
                trySend(
                    SensorAdditionalInfoSample(
                        sensorName = info.sensor?.name ?: sensor.name,
                        sensorType = info.sensor?.type ?: sensor.type,
                        type = info.type,
                        typeLabel = describeAdditionalInfoType(info.type),
                        serial = info.serial,
                        floatValuesSummary = floatSummary,
                        intValuesSummary = intSummary,
                        timestampMs = System.currentTimeMillis(),
                    )
                )
            }

            override fun onSensorChanged(event: SensorEvent) {}
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
            override fun onFlushCompleted(sensor: Sensor) {}
        }

        sensorManager.registerListener(callback, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        awaitClose { sensorManager.unregisterListener(callback) }
    }

    private fun sensorToMetadata(sensor: Sensor): SensorMetadata {
        val reportingMode = when (sensor.reportingMode) {
            Sensor.REPORTING_MODE_CONTINUOUS -> SensorReportingMode.CONTINUOUS
            Sensor.REPORTING_MODE_ON_CHANGE -> SensorReportingMode.ON_CHANGE
            Sensor.REPORTING_MODE_ONE_SHOT -> SensorReportingMode.ONE_SHOT
            Sensor.REPORTING_MODE_SPECIAL_TRIGGER -> SensorReportingMode.SPECIAL_TRIGGER
            else -> SensorReportingMode.UNKNOWN
        }

        val isDynamic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            sensor.isDynamicSensor
        } else {
            false
        }

        val sensorId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            sensor.id
        } else {
            sensor.type
        }

        val additionalInfoSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            sensor.isAdditionalInfoSupported
        } else {
            false
        }

        val highestDirectRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            sensor.highestDirectReportRateLevel
        } else {
            0
        }

        val supportsMemoryFile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            sensor.isDirectChannelTypeSupported(SensorDirectChannel.TYPE_MEMORY_FILE)
        } else {
            false
        }

        val supportsHardwareBuffer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            sensor.isDirectChannelTypeSupported(SensorDirectChannel.TYPE_HARDWARE_BUFFER)
        } else {
            false
        }

        val stringType = sensor.stringType?.takeIf { it.isNotBlank() }
            ?: getCanonicalStringType(sensor.type)

        return SensorMetadata(
            id = sensorId,
            name = sensor.name.orEmpty(),
            vendor = sensor.vendor.orEmpty(),
            version = sensor.version,
            type = sensor.type,
            typeName = getSensorTypeName(sensor.type),
            category = getSensorCategory(sensor.type),
            maxRange = sensor.maximumRange,
            resolution = sensor.resolution,
            powerMa = sensor.power,
            minDelayUs = sensor.minDelay,
            maxDelayUs = sensor.maxDelay,
            reportingMode = reportingMode,
            isWakeUpSensor = sensor.isWakeUpSensor,
            isDynamicSensor = isDynamic,
            fifoMaxEventCount = sensor.fifoMaxEventCount,
            fifoReservedEventCount = sensor.fifoReservedEventCount,
            stringType = stringType,
            isAdditionalInfoSupported = additionalInfoSupported,
            highestDirectReportRateLevel = highestDirectRate,
            supportsMemoryFileDirectChannel = supportsMemoryFile,
            supportsHardwareBufferDirectChannel = supportsHardwareBuffer,
            debugSummary = sensor.toString()
        )
    }

    companion object {
        @Suppress("DEPRECATION")
        fun getSensorCategory(sensorType: Int): SensorCategory {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                when (sensorType) {
                    Sensor.TYPE_ACCELEROMETER_LIMITED_AXES,
                    Sensor.TYPE_ACCELEROMETER_LIMITED_AXES_UNCALIBRATED,
                    Sensor.TYPE_GYROSCOPE_LIMITED_AXES,
                    Sensor.TYPE_GYROSCOPE_LIMITED_AXES_UNCALIBRATED -> return SensorCategory.MOTION

                    Sensor.TYPE_HEAD_TRACKER,
                    Sensor.TYPE_HEADING -> return SensorCategory.POSITION
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sensorType == Sensor.TYPE_HINGE_ANGLE) {
                return SensorCategory.POSITION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && sensorType == Sensor.TYPE_POSE_6DOF) {
                return SensorCategory.MOTION
            }

            return when (sensorType) {
                Sensor.TYPE_ACCELEROMETER,
                Sensor.TYPE_ACCELEROMETER_UNCALIBRATED,
                Sensor.TYPE_GYROSCOPE,
                Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
                Sensor.TYPE_GRAVITY,
                Sensor.TYPE_LINEAR_ACCELERATION,
                Sensor.TYPE_ROTATION_VECTOR,
                Sensor.TYPE_GAME_ROTATION_VECTOR -> SensorCategory.MOTION

                Sensor.TYPE_LIGHT,
                Sensor.TYPE_PRESSURE,
                Sensor.TYPE_AMBIENT_TEMPERATURE,
                Sensor.TYPE_RELATIVE_HUMIDITY,
                Sensor.TYPE_TEMPERATURE -> SensorCategory.ENVIRONMENTAL

                Sensor.TYPE_MAGNETIC_FIELD,
                Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED,
                Sensor.TYPE_PROXIMITY,
                Sensor.TYPE_ORIENTATION,
                Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> SensorCategory.POSITION

                Sensor.TYPE_STEP_COUNTER,
                Sensor.TYPE_STEP_DETECTOR,
                Sensor.TYPE_SIGNIFICANT_MOTION,
                Sensor.TYPE_HEART_RATE,
                Sensor.TYPE_HEART_BEAT -> SensorCategory.HEALTH

                else -> SensorCategory.OTHER
            }
        }

        fun getSensorTypeName(sensorType: Int): String {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                when (sensorType) {
                    Sensor.TYPE_ACCELEROMETER_LIMITED_AXES -> return "Accelerometer (Limited Axes)"
                    Sensor.TYPE_ACCELEROMETER_LIMITED_AXES_UNCALIBRATED -> return "Accelerometer (Limited Axes, Uncalibrated)"
                    Sensor.TYPE_GYROSCOPE_LIMITED_AXES -> return "Gyroscope (Limited Axes)"
                    Sensor.TYPE_GYROSCOPE_LIMITED_AXES_UNCALIBRATED -> return "Gyroscope (Limited Axes, Uncalibrated)"
                    Sensor.TYPE_HEAD_TRACKER -> return "Head Tracker"
                    Sensor.TYPE_HEADING -> return "Heading"
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                if (sensorType == Sensor.TYPE_POSE_6DOF) return "6DoF Pose"
                if (sensorType >= Sensor.TYPE_DEVICE_PRIVATE_BASE) return "Device Private ($sensorType)"
            }

            return when (sensorType) {
                Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
                Sensor.TYPE_ACCELEROMETER_UNCALIBRATED -> "Accelerometer (Uncalibrated)"
                Sensor.TYPE_GYROSCOPE -> "Gyroscope"
                Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> "Gyroscope (Uncalibrated)"
                Sensor.TYPE_GRAVITY -> "Gravity"
                Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Acceleration"
                Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
                Sensor.TYPE_GAME_ROTATION_VECTOR -> "Game Rotation Vector"
                Sensor.TYPE_LIGHT -> "Ambient Light"
                Sensor.TYPE_PRESSURE -> "Barometer / Pressure"
                Sensor.TYPE_AMBIENT_TEMPERATURE -> "Ambient Temperature"
                Sensor.TYPE_RELATIVE_HUMIDITY -> "Relative Humidity"
                Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer (Magnetic Field)"
                Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> "Magnetometer (Uncalibrated)"
                Sensor.TYPE_PROXIMITY -> "Proximity"
                Sensor.TYPE_STEP_COUNTER -> "Step Counter"
                Sensor.TYPE_STEP_DETECTOR -> "Step Detector"
                Sensor.TYPE_SIGNIFICANT_MOTION -> "Significant Motion"
                Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> "Geomagnetic Rotation Vector"
                Sensor.TYPE_STATIONARY_DETECT -> "Stationary Detect"
                Sensor.TYPE_MOTION_DETECT -> "Motion Detect"
                Sensor.TYPE_HEART_RATE -> "Heart Rate"
                Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT -> "Off-body Detect"
                Sensor.TYPE_HINGE_ANGLE -> "Hinge Angle"
                else -> "Custom / Unknown ($sensorType)"
            }
        }

        /**
         * Maps a [Sensor] integer type constant to its canonical [Sensor].STRING_TYPE_* identifier.
         */
        @Suppress("DEPRECATION")
        fun getCanonicalStringType(sensorType: Int): String {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                when (sensorType) {
                    Sensor.TYPE_ACCELEROMETER_LIMITED_AXES -> return Sensor.STRING_TYPE_ACCELEROMETER_LIMITED_AXES
                    Sensor.TYPE_ACCELEROMETER_LIMITED_AXES_UNCALIBRATED -> {
                        return Sensor.STRING_TYPE_ACCELEROMETER_LIMITED_AXES_UNCALIBRATED
                    }
                    Sensor.TYPE_GYROSCOPE_LIMITED_AXES -> return Sensor.STRING_TYPE_GYROSCOPE_LIMITED_AXES
                    Sensor.TYPE_GYROSCOPE_LIMITED_AXES_UNCALIBRATED -> {
                        return Sensor.STRING_TYPE_GYROSCOPE_LIMITED_AXES_UNCALIBRATED
                    }
                    Sensor.TYPE_HEAD_TRACKER -> return Sensor.STRING_TYPE_HEAD_TRACKER
                    Sensor.TYPE_HEADING -> return Sensor.STRING_TYPE_HEADING
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sensorType == Sensor.TYPE_HINGE_ANGLE) {
                return Sensor.STRING_TYPE_HINGE_ANGLE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                sensorType == Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT
            ) {
                return Sensor.STRING_TYPE_LOW_LATENCY_OFFBODY_DETECT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && sensorType == Sensor.TYPE_POSE_6DOF) {
                return Sensor.STRING_TYPE_POSE_6DOF
            }

            return when (sensorType) {
                Sensor.TYPE_ACCELEROMETER -> Sensor.STRING_TYPE_ACCELEROMETER
                Sensor.TYPE_ACCELEROMETER_UNCALIBRATED -> Sensor.STRING_TYPE_ACCELEROMETER_UNCALIBRATED
                Sensor.TYPE_GYROSCOPE -> Sensor.STRING_TYPE_GYROSCOPE
                Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> Sensor.STRING_TYPE_GYROSCOPE_UNCALIBRATED
                Sensor.TYPE_GRAVITY -> Sensor.STRING_TYPE_GRAVITY
                Sensor.TYPE_LINEAR_ACCELERATION -> Sensor.STRING_TYPE_LINEAR_ACCELERATION
                Sensor.TYPE_ROTATION_VECTOR -> Sensor.STRING_TYPE_ROTATION_VECTOR
                Sensor.TYPE_GAME_ROTATION_VECTOR -> Sensor.STRING_TYPE_GAME_ROTATION_VECTOR
                Sensor.TYPE_LIGHT -> Sensor.STRING_TYPE_LIGHT
                Sensor.TYPE_PRESSURE -> Sensor.STRING_TYPE_PRESSURE
                Sensor.TYPE_AMBIENT_TEMPERATURE -> Sensor.STRING_TYPE_AMBIENT_TEMPERATURE
                Sensor.TYPE_RELATIVE_HUMIDITY -> Sensor.STRING_TYPE_RELATIVE_HUMIDITY
                Sensor.TYPE_TEMPERATURE -> Sensor.STRING_TYPE_TEMPERATURE
                Sensor.TYPE_MAGNETIC_FIELD -> Sensor.STRING_TYPE_MAGNETIC_FIELD
                Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> Sensor.STRING_TYPE_MAGNETIC_FIELD_UNCALIBRATED
                Sensor.TYPE_PROXIMITY -> Sensor.STRING_TYPE_PROXIMITY
                Sensor.TYPE_ORIENTATION -> Sensor.STRING_TYPE_ORIENTATION
                Sensor.TYPE_STEP_COUNTER -> Sensor.STRING_TYPE_STEP_COUNTER
                Sensor.TYPE_STEP_DETECTOR -> Sensor.STRING_TYPE_STEP_DETECTOR
                Sensor.TYPE_SIGNIFICANT_MOTION -> Sensor.STRING_TYPE_SIGNIFICANT_MOTION
                Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> Sensor.STRING_TYPE_GEOMAGNETIC_ROTATION_VECTOR
                Sensor.TYPE_STATIONARY_DETECT -> Sensor.STRING_TYPE_STATIONARY_DETECT
                Sensor.TYPE_MOTION_DETECT -> Sensor.STRING_TYPE_MOTION_DETECT
                Sensor.TYPE_HEART_RATE -> Sensor.STRING_TYPE_HEART_RATE
                Sensor.TYPE_HEART_BEAT -> Sensor.STRING_TYPE_HEART_BEAT
                else -> "android.sensor.unknown.$sensorType"
            }
        }

        /**
         * Maps a [SensorAdditionalInfo] `TYPE_*` constant to a human-readable label.
         */
        fun describeAdditionalInfoType(type: Int): String = when (type) {
            SensorAdditionalInfo.TYPE_FRAME_BEGIN -> "FRAME_BEGIN"
            SensorAdditionalInfo.TYPE_FRAME_END -> "FRAME_END"
            SensorAdditionalInfo.TYPE_INTERNAL_TEMPERATURE -> "INTERNAL_TEMPERATURE"
            SensorAdditionalInfo.TYPE_SAMPLING -> "SAMPLING"
            SensorAdditionalInfo.TYPE_SENSOR_PLACEMENT -> "SENSOR_PLACEMENT"
            SensorAdditionalInfo.TYPE_UNTRACKED_DELAY -> "UNTRACKED_DELAY"
            SensorAdditionalInfo.TYPE_VEC3_CALIBRATION -> "VEC3_CALIBRATION"
            else -> "TYPE_$type"
        }

        /**
         * Returns the [SensorReferenceConstants] snapshot of [SensorManager] axis and physical
         * reference constants.
         */
        fun getReferenceConstants(): SensorReferenceConstants = SensorReferenceConstants()
    }
}
