package com.example.droidsample.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Geometric posture classification for foldable and dual-screen form factors.
 */
enum class DevicePosture(val displayName: String, val description: String) {
    CLOSED("Closed", "0° - Device is fully closed"),
    HALF_OPENED("Half-Opened / Flex", "1° - 169° - Laptop / tabletop tent posture"),
    FLAT("Flat / Unfolded", "170° - 190° - Fully flat tablet posture"),
    REVERSE_FLEX("Reverse Flex", "191° - 359° - Reverse folded / display outward"),
    FLIPPED("Flipped", "360° - Fully flipped back-to-back"),
    UNKNOWN("Unknown / Unavailable", "Hinge sensor not present on this hardware")
}

/**
 * Hinge angle reading for foldable devices.
 */
data class HingeAngleSample(
    val angleDegrees: Float = 0f,
    val posture: DevicePosture = DevicePosture.UNKNOWN,
    val timestamp: Long = 0L
)

/**
 * Head tracker sample from [Sensor.TYPE_HEAD_TRACKER] (API 33+) containing
 * Euler rotation vector, angular velocity, and discontinuity counter.
 */
data class HeadTrackerSample(
    val rx: Float = 0f,
    val ry: Float = 0f,
    val rz: Float = 0f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val vz: Float = 0f,
    val discontinuityCount: Int = 0,
    val timestamp: Long = 0L
)

/**
 * True-north heading sample from [Sensor.TYPE_HEADING] (API 33+).
 */
data class HeadingSample(
    val headingDegrees: Float = 0f,
    val accuracyDegrees: Float = 0f,
    val timestamp: Long = 0L
)

/**
 * 6-Degrees-of-Freedom pose sample from [Sensor.TYPE_POSE_6DOF] (API 24+).
 */
data class Pose6DofSample(
    val qx: Float = 0f,
    val qy: Float = 0f,
    val qz: Float = 0f,
    val qw: Float = 1f,
    val tx: Float = 0f,
    val ty: Float = 0f,
    val tz: Float = 0f,
    val deltaQx: Float = 0f,
    val deltaQy: Float = 0f,
    val deltaQz: Float = 0f,
    val deltaQw: Float = 1f,
    val deltaTx: Float = 0f,
    val deltaTy: Float = 0f,
    val deltaTz: Float = 0f,
    val sequenceNumber: Long = 0L,
    val timestamp: Long = 0L
)

/**
 * Manages novel and emerging hardware sensors such as the Foldable Hinge Angle sensor.
 */
class NovelSensorManager(private val context: Context) {

    private val sensorManager: SensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    /**
     * Checks if the device has a physical or virtual hinge angle sensor.
     */
    fun hasHingeAngleSensor(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            sensorManager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE) != null
        } else {
            false
        }
    }

    /**
     * Emits real-time hinge angle measurements (0° - 360°) and derived [DevicePosture].
     */
    fun observeHingeAngle(
        samplingDelay: SamplingDelay = SamplingDelay.UI
    ): Flow<HingeAngleSample> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            close()
            return@callbackFlow
        }

        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)
        if (sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event == null || event.values.isEmpty()) return
                val angle = event.values[0]
                val posture = classifyPosture(angle)

                trySend(
                    HingeAngleSample(
                        angleDegrees = angle,
                        posture = posture,
                        timestamp = event.timestamp
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        sensorManager.registerListener(listener, sensor, samplingDelay.delayUs)
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    /**
     * Checks if the device has a head tracker sensor ([Sensor.TYPE_HEAD_TRACKER], API 33+).
     */
    fun hasHeadTrackerSensor(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sensorManager.getDefaultSensor(Sensor.TYPE_HEAD_TRACKER) != null
        } else {
            false
        }
    }

    /**
     * Emits head-tracking orientation and angular velocity samples from [Sensor.TYPE_HEAD_TRACKER] (API 33+).
     */
    fun observeHeadTracker(
        samplingDelay: SamplingDelay = SamplingDelay.GAME
    ): Flow<HeadTrackerSample> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            close()
            return@callbackFlow
        }

        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_HEAD_TRACKER)
        if (sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event == null || event.values.size < 6) return
                val discontinuity = if (event.values.size > 6) event.values[6].toInt() else 0
                trySend(
                    HeadTrackerSample(
                        rx = event.values[0],
                        ry = event.values[1],
                        rz = event.values[2],
                        vx = event.values[3],
                        vy = event.values[4],
                        vz = event.values[5],
                        discontinuityCount = discontinuity,
                        timestamp = event.timestamp
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        sensorManager.registerListener(listener, sensor, samplingDelay.delayUs)
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    /**
     * Checks if the device has a fused true-north heading sensor ([Sensor.TYPE_HEADING], API 33+).
     */
    fun hasHeadingSensor(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sensorManager.getDefaultSensor(Sensor.TYPE_HEADING) != null
        } else {
            false
        }
    }

    /**
     * Emits true-north heading measurements in degrees from [Sensor.TYPE_HEADING] (API 33+).
     */
    fun observeHeading(
        samplingDelay: SamplingDelay = SamplingDelay.UI
    ): Flow<HeadingSample> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            close()
            return@callbackFlow
        }

        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_HEADING)
        if (sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event == null || event.values.isEmpty()) return
                val heading = event.values[0]
                val accuracy = if (event.values.size > 1) event.values[1] else 0f
                trySend(
                    HeadingSample(
                        headingDegrees = heading,
                        accuracyDegrees = accuracy,
                        timestamp = event.timestamp
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        sensorManager.registerListener(listener, sensor, samplingDelay.delayUs)
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    /**
     * Checks if the device has a 6-DoF pose sensor ([Sensor.TYPE_POSE_6DOF], API 24+).
     */
    fun hasPose6DofSensor(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            sensorManager.getDefaultSensor(Sensor.TYPE_POSE_6DOF) != null
        } else {
            false
        }
    }

    /**
     * Emits 6-Degrees-of-Freedom pose (rotation quaternion, translation, and deltas)
     * from [Sensor.TYPE_POSE_6DOF] (API 24+).
     */
    fun observePose6Dof(
        samplingDelay: SamplingDelay = SamplingDelay.GAME
    ): Flow<Pose6DofSample> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            close()
            return@callbackFlow
        }

        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_POSE_6DOF)
        if (sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event == null || event.values.size < 15) return
                trySend(
                    Pose6DofSample(
                        qx = event.values[0],
                        qy = event.values[1],
                        qz = event.values[2],
                        qw = event.values[3],
                        tx = event.values[4],
                        ty = event.values[5],
                        tz = event.values[6],
                        deltaQx = event.values[7],
                        deltaQy = event.values[8],
                        deltaQz = event.values[9],
                        deltaQw = event.values[10],
                        deltaTx = event.values[11],
                        deltaTy = event.values[12],
                        deltaTz = event.values[13],
                        sequenceNumber = event.values[14].toLong(),
                        timestamp = event.timestamp
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        sensorManager.registerListener(listener, sensor, samplingDelay.delayUs)
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    companion object {
        fun classifyPosture(angle: Float): DevicePosture {
            return when {
                angle <= 2f -> DevicePosture.CLOSED
                angle in 3f..169f -> DevicePosture.HALF_OPENED
                angle in 170f..190f -> DevicePosture.FLAT
                angle in 191f..358f -> DevicePosture.REVERSE_FLEX
                angle >= 359f -> DevicePosture.FLIPPED
                else -> DevicePosture.UNKNOWN
            }
        }
    }
}
