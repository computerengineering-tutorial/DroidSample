package com.example.droidsample.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssAntennaInfo
import android.location.GnssMeasurementsEvent
import android.location.GnssNavigationMessage
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Snapshot of raw GNSS measurements, NMEA sentences, navigation messages, and antenna info.
 */
data class GnssTelemetryState(
    val measurementCount: Int = 0,
    val lastMeasurementTimestampNanos: Long? = null,
    val lastNmeaSentence: String? = null,
    val lastNmeaTimestampMillis: Long? = null,
    val lastNavigationMessageType: Int? = null,
    val antennaInfoCount: Int = 0,
    val measurementsStatus: Int? = null,
    val navigationStatus: Int? = null
)

/**
 * Monitors raw GNSS telemetry streams from [LocationManager]:
 * - Raw GNSS measurements ([GnssMeasurementsEvent.Callback])
 * - NMEA 0183 sentences ([OnNmeaMessageListener])
 * - GNSS navigation messages ([GnssNavigationMessage.Callback])
 * - GNSS antenna phase center info ([GnssAntennaInfo.Listener], API 30+)
 */
class GnssTelemetryMonitor(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _telemetryState = MutableStateFlow(GnssTelemetryState())
    val telemetryState: StateFlow<GnssTelemetryState> = _telemetryState.asStateFlow()

    private var measurementsRegistered = false
    private var navigationRegistered = false
    private var nmeaRegistered = false
    private var antennaRegistered = false

    private val measurementsCallback = object : GnssMeasurementsEvent.Callback() {
        override fun onGnssMeasurementsReceived(eventArgs: GnssMeasurementsEvent) {
            _telemetryState.value = _telemetryState.value.copy(
                measurementCount = eventArgs.measurements.size,
                lastMeasurementTimestampNanos = eventArgs.clock.timeNanos
            )
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(status: Int) {
            _telemetryState.value = _telemetryState.value.copy(measurementsStatus = status)
        }
    }

    private val navigationCallback = object : GnssNavigationMessage.Callback() {
        override fun onGnssNavigationMessageReceived(event: GnssNavigationMessage) {
            _telemetryState.value = _telemetryState.value.copy(
                lastNavigationMessageType = event.type
            )
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(status: Int) {
            _telemetryState.value = _telemetryState.value.copy(navigationStatus = status)
        }
    }

    private val nmeaListener = OnNmeaMessageListener { message, timestamp ->
        _telemetryState.value = _telemetryState.value.copy(
            lastNmeaSentence = message,
            lastNmeaTimestampMillis = timestamp
        )
    }

    private val antennaListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        GnssAntennaInfo.Listener { antennaInfos ->
            _telemetryState.value = _telemetryState.value.copy(
                antennaInfoCount = antennaInfos.size
            )
        }
    } else null

    /**
     * Registers [GnssMeasurementsEvent.Callback] to receive raw pseudorange/carrier-phase measurements.
     */
    @SuppressLint("MissingPermission")
    fun startMeasurements(): Boolean {
        val lm = locationManager ?: return false
        if (measurementsRegistered) return true
        return try {
            val registered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.registerGnssMeasurementsCallback(
                    ContextCompat.getMainExecutor(context),
                    measurementsCallback
                )
            } else {
                lm.registerGnssMeasurementsCallback(measurementsCallback, mainHandler)
            }
            measurementsRegistered = registered
            registered
        } catch (e: SecurityException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Unregisters [GnssMeasurementsEvent.Callback].
     */
    fun stopMeasurements() {
        val lm = locationManager ?: return
        if (!measurementsRegistered) return
        try {
            lm.unregisterGnssMeasurementsCallback(measurementsCallback)
        } catch (e: Exception) {
            // Ignored
        } finally {
            measurementsRegistered = false
        }
    }

    /**
     * Registers [GnssNavigationMessage.Callback] to receive raw satellite navigation messages.
     */
    @SuppressLint("MissingPermission")
    fun startNavigationMessages(): Boolean {
        val lm = locationManager ?: return false
        if (navigationRegistered) return true
        return try {
            val registered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.registerGnssNavigationMessageCallback(
                    ContextCompat.getMainExecutor(context),
                    navigationCallback
                )
            } else {
                lm.registerGnssNavigationMessageCallback(navigationCallback, mainHandler)
            }
            navigationRegistered = registered
            registered
        } catch (e: SecurityException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Unregisters [GnssNavigationMessage.Callback].
     */
    fun stopNavigationMessages() {
        val lm = locationManager ?: return
        if (!navigationRegistered) return
        try {
            lm.unregisterGnssNavigationMessageCallback(navigationCallback)
        } catch (e: Exception) {
            // Ignored
        } finally {
            navigationRegistered = false
        }
    }

    /**
     * Registers [OnNmeaMessageListener] to receive NMEA 0183 sentences.
     */
    @SuppressLint("MissingPermission")
    fun startNmeaUpdates(): Boolean {
        val lm = locationManager ?: return false
        if (nmeaRegistered) return true
        return try {
            val registered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.addNmeaListener(ContextCompat.getMainExecutor(context), nmeaListener)
            } else {
                lm.addNmeaListener(nmeaListener, mainHandler)
            }
            nmeaRegistered = registered
            registered
        } catch (e: SecurityException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Unregisters [OnNmeaMessageListener].
     */
    fun stopNmeaUpdates() {
        val lm = locationManager ?: return
        if (!nmeaRegistered) return
        try {
            lm.removeNmeaListener(nmeaListener)
        } catch (e: Exception) {
            // Ignored
        } finally {
            nmeaRegistered = false
        }
    }

    /**
     * Registers [GnssAntennaInfo.Listener] on Android 11+ (API 30+).
     */
    @SuppressLint("MissingPermission")
    fun startAntennaInfoUpdates(): Boolean {
        val lm = locationManager ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (antennaRegistered) return true
        val listener = antennaListener as? GnssAntennaInfo.Listener ?: return false
        return try {
            val registered = lm.registerAntennaInfoListener(
                ContextCompat.getMainExecutor(context),
                listener
            )
            antennaRegistered = registered
            registered
        } catch (e: SecurityException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Unregisters [GnssAntennaInfo.Listener] on Android 11+ (API 30+).
     */
    fun stopAntennaInfoUpdates() {
        val lm = locationManager ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !antennaRegistered) return
        val listener = antennaListener as? GnssAntennaInfo.Listener ?: return
        try {
            lm.unregisterAntennaInfoListener(listener)
        } catch (e: Exception) {
            // Ignored
        } finally {
            antennaRegistered = false
        }
    }

    /**
     * Stops all active GNSS telemetry listeners.
     */
    fun stopAll() {
        stopMeasurements()
        stopNavigationMessages()
        stopNmeaUpdates()
        stopAntennaInfoUpdates()
    }
}
