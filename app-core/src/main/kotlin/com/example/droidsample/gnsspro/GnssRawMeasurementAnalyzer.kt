package com.example.droidsample.gnsspro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssClock
import android.location.GnssMeasurement
import android.location.GnssMeasurementsEvent
import android.location.GnssNavigationMessage
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.function.Consumer
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Streams and decodes raw GNSS measurements ([GnssMeasurementsEvent.Callback]),
 * navigation messages ([GnssNavigationMessage.Callback]), and single-shot or continuous
 * [LocationListener] / `getCurrentLocation` (API 30+) fixes.
 */
class GnssRawMeasurementAnalyzer(
    private val context: Context
) {
    private val locationManager: LocationManager? by lazy {
        ContextCompat.getSystemService(context, LocationManager::class.java)
    }

    private val _measurementState =
        MutableStateFlow<GnssStreamState<RawGnssMeasurementBatch>>(GnssStreamState.Idle)
    val measurementState: StateFlow<GnssStreamState<RawGnssMeasurementBatch>> =
        _measurementState.asStateFlow()

    private val _navigationState =
        MutableStateFlow<GnssStreamState<NavigationMessageSnapshot>>(GnssStreamState.Idle)
    val navigationState: StateFlow<GnssStreamState<NavigationMessageSnapshot>> =
        _navigationState.asStateFlow()

    private val _lastFlushCompletedCode = MutableStateFlow<Int?>(null)
    val lastFlushCompletedCode: StateFlow<Int?> = _lastFlushCompletedCode.asStateFlow()

    private val flushListener = object : LocationListener {
        override fun onLocationChanged(location: Location) = Unit

        override fun onFlushComplete(requestCode: Int) {
            _lastFlushCompletedCode.value = requestCode
        }

        override fun onProviderEnabled(provider: String) = Unit

        override fun onProviderDisabled(provider: String) = Unit

        @Deprecated("Deprecated in API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    /**
     * Requests a flush of batched locations for [provider] via [LocationManager.requestFlush] (API 31+).
     * Completion is reported asynchronously through [LocationListener.onFlushComplete] to [lastFlushCompletedCode].
     */
    @SuppressLint("MissingPermission")
    fun requestLocationFlush(
        provider: String = LocationManager.GPS_PROVIDER,
        requestCode: Int = 1
    ): Result<Unit> {
        val manager = locationManager
            ?: return Result.failure(IllegalStateException("LocationManager service is unavailable"))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("LocationManager.requestFlush requires API 31+"))
        }
        return runCatching {
            manager.requestFlush(provider, flushListener, requestCode)
        }
    }

    /**
     * Registers [GnssMeasurementsEvent.Callback] (API 24+) and emits decoded batches
     * containing [GnssClockSnapshot] and [RawGnssSatelliteMeasurement] entries.
     */
    @SuppressLint("MissingPermission")
    fun observeRawMeasurements(): Flow<RawGnssMeasurementBatch> = callbackFlow {
        val manager = locationManager
        if (manager == null) {
            _measurementState.value = GnssStreamState.HardwareUnsupported
            close()
            return@callbackFlow
        }

        if (!hasFineLocationPermission()) {
            _measurementState.value = GnssStreamState.PermissionDenied
            close()
            return@callbackFlow
        }

        val callback = object : GnssMeasurementsEvent.Callback() {
            override fun onGnssMeasurementsReceived(eventArgs: GnssMeasurementsEvent) {
                val isFullTracking = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    eventArgs.hasIsFullTracking()
                ) {
                    eventArgs.isFullTracking
                } else {
                    null
                }
                val agcList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    eventArgs.gnssAutomaticGainControls.map { agc ->
                        GnssAgcSnapshot(
                            constellation = mapConstellation(agc.constellationType),
                            carrierFrequencyHz = agc.carrierFrequencyHz,
                            levelDb = agc.levelDb
                        )
                    }
                } else {
                    emptyList()
                }
                val batch = RawGnssMeasurementBatch(
                    timestampMs = System.currentTimeMillis(),
                    clock = decodeClock(eventArgs.clock),
                    measurements = eventArgs.measurements.map { decodeMeasurement(it) },
                    isFullTracking = isFullTracking,
                    automaticGainControls = agcList
                )
                _measurementState.value = GnssStreamState.Active(batch)
                trySend(batch)
            }

            @Deprecated("Deprecated in API 30")
            @Suppress("DEPRECATION")
            override fun onStatusChanged(status: Int) {
                if (status == STATUS_NOT_SUPPORTED || status == STATUS_LOCATION_DISABLED) {
                    _measurementState.value = GnssStreamState.HardwareUnsupported
                }
            }
        }

        val registered = try {
            _measurementState.value = GnssStreamState.Listening
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.registerGnssMeasurementsCallback(
                    ContextCompat.getMainExecutor(context),
                    callback
                )
            } else {
                @Suppress("DEPRECATION")
                manager.registerGnssMeasurementsCallback(
                    callback,
                    Handler(Looper.getMainLooper())
                )
            }
        } catch (se: SecurityException) {
            _measurementState.value = GnssStreamState.PermissionDenied
            close(se)
            return@callbackFlow
        } catch (e: Exception) {
            _measurementState.value =
                GnssStreamState.Error(e.message ?: "Failed to register GNSS measurements callback")
            close(e)
            return@callbackFlow
        }

        if (!registered) {
            _measurementState.value = GnssStreamState.HardwareUnsupported
            close()
            return@callbackFlow
        }

        awaitClose {
            runCatching { manager.unregisterGnssMeasurementsCallback(callback) }
            if (_measurementState.value !is GnssStreamState.PermissionDenied &&
                _measurementState.value !is GnssStreamState.HardwareUnsupported
            ) {
                _measurementState.value = GnssStreamState.Idle
            }
        }
    }

    /**
     * Registers [GnssNavigationMessage.Callback] (API 24+) and emits decoded navigation message snapshots.
     */
    @SuppressLint("MissingPermission")
    fun observeNavigationMessages(): Flow<NavigationMessageSnapshot> = callbackFlow {
        val manager = locationManager
        if (manager == null) {
            _navigationState.value = GnssStreamState.HardwareUnsupported
            close()
            return@callbackFlow
        }

        if (!hasFineLocationPermission()) {
            _navigationState.value = GnssStreamState.PermissionDenied
            close()
            return@callbackFlow
        }

        val callback = object : GnssNavigationMessage.Callback() {
            override fun onGnssNavigationMessageReceived(event: GnssNavigationMessage) {
                val snapshot = NavigationMessageSnapshot(
                    svid = event.svid,
                    type = event.type,
                    typeLabel = mapNavigationMessageType(event.type),
                    messageId = event.messageId,
                    submessageId = event.submessageId,
                    status = event.status,
                    dataLengthBytes = event.data.size
                )
                _navigationState.value = GnssStreamState.Active(snapshot)
                trySend(snapshot)
            }

            @Deprecated("Deprecated in API 30")
            @Suppress("DEPRECATION")
            override fun onStatusChanged(status: Int) {
                if (status == STATUS_NOT_SUPPORTED || status == STATUS_LOCATION_DISABLED) {
                    _navigationState.value = GnssStreamState.HardwareUnsupported
                }
            }
        }

        val registered = try {
            _navigationState.value = GnssStreamState.Listening
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.registerGnssNavigationMessageCallback(
                    ContextCompat.getMainExecutor(context),
                    callback
                )
            } else {
                @Suppress("DEPRECATION")
                manager.registerGnssNavigationMessageCallback(
                    callback,
                    Handler(Looper.getMainLooper())
                )
            }
        } catch (se: SecurityException) {
            _navigationState.value = GnssStreamState.PermissionDenied
            close(se)
            return@callbackFlow
        } catch (e: Exception) {
            _navigationState.value =
                GnssStreamState.Error(e.message ?: "Failed to register navigation message callback")
            close(e)
            return@callbackFlow
        }

        if (!registered) {
            _navigationState.value = GnssStreamState.HardwareUnsupported
            close()
            return@callbackFlow
        }

        awaitClose {
            runCatching { manager.unregisterGnssNavigationMessageCallback(callback) }
            if (_navigationState.value !is GnssStreamState.PermissionDenied &&
                _navigationState.value !is GnssStreamState.HardwareUnsupported
            ) {
                _navigationState.value = GnssStreamState.Idle
            }
        }
    }

    /**
     * Requests a single current location fix using [LocationManager.getCurrentLocation] on API 30+
     * with [CancellationSignal] support, falling back to a single-fix [LocationListener] on API 24-29.
     */
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocationFix(
        provider: String = LocationManager.GPS_PROVIDER,
        cancellationSignal: CancellationSignal = CancellationSignal()
    ): Result<Location> {
        val manager = locationManager
            ?: return Result.failure(IllegalStateException("LocationManager service is unavailable"))

        if (!hasLocationPermission()) {
            return Result.failure(SecurityException("Location permission not granted"))
        }

        if (!manager.allProviders.contains(provider)) {
            return Result.failure(IllegalArgumentException("Location provider '$provider' is unavailable"))
        }

        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation {
                cancellationSignal.cancel()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    manager.getCurrentLocation(
                        provider,
                        cancellationSignal,
                        ContextCompat.getMainExecutor(context),
                        Consumer { location ->
                            if (continuation.isActive) {
                                if (location != null) {
                                    continuation.resume(Result.success(location))
                                } else {
                                    continuation.resume(
                                        Result.failure(IllegalStateException("Failed to obtain current location fix"))
                                    )
                                }
                            }
                        }
                    )
                } catch (se: SecurityException) {
                    if (continuation.isActive) continuation.resume(Result.failure(se))
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resume(Result.failure(e))
                }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        manager.removeUpdates(this)
                        if (continuation.isActive) {
                            continuation.resume(Result.success(location))
                        }
                    }

                    @Deprecated("Deprecated in API 29")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

                    override fun onProviderDisabled(disabledProvider: String) {
                        if (disabledProvider == provider) {
                            manager.removeUpdates(this)
                            if (continuation.isActive) {
                                continuation.resume(
                                    Result.failure(IllegalStateException("Provider '$provider' disabled"))
                                )
                            }
                        }
                    }
                }

                cancellationSignal.setOnCancelListener {
                    runCatching { manager.removeUpdates(listener) }
                    if (continuation.isActive) {
                        continuation.resume(
                            Result.failure(IllegalStateException("Location request cancelled"))
                        )
                    }
                }

                try {
                    manager.requestLocationUpdates(
                        provider,
                        0L,
                        0f,
                        listener,
                        Looper.getMainLooper()
                    )
                } catch (se: SecurityException) {
                    if (continuation.isActive) continuation.resume(Result.failure(se))
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resume(Result.failure(e))
                }
            }
        }
    }

    /**
     * Observes continuous location updates via [LocationListener] as a cold [Flow].
     */
    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(
        provider: String = LocationManager.GPS_PROVIDER,
        minTimeMs: Long = 1000L,
        minDistanceMeters: Float = 0f
    ): Flow<Location> = callbackFlow {
        val manager = locationManager
        if (manager == null || !manager.allProviders.contains(provider)) {
            close(IllegalStateException("Location provider '$provider' is unavailable"))
            return@callbackFlow
        }

        if (!hasLocationPermission()) {
            close(SecurityException("Location permission not granted"))
            return@callbackFlow
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(location)
            }

            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }

        try {
            manager.requestLocationUpdates(
                provider,
                minTimeMs,
                minDistanceMeters,
                listener,
                Looper.getMainLooper()
            )
        } catch (se: SecurityException) {
            close(se)
            return@callbackFlow
        } catch (e: Exception) {
            close(e)
            return@callbackFlow
        }

        awaitClose {
            runCatching { manager.removeUpdates(listener) }
        }
    }

    /**
     * Classifies a GNSS carrier frequency (Hz) and constellation into a [GnssFrequencyBand].
     */
    fun classifyFrequencyBand(
        carrierFrequencyHz: Double?,
        constellation: GnssConstellation
    ): GnssFrequencyBand {
        if (carrierFrequencyHz == null || carrierFrequencyHz <= 0.0) {
            return GnssFrequencyBand.UNKNOWN
        }
        val mhz = carrierFrequencyHz / 1_000_000.0
        return when {
            abs(mhz - 1575.42) < 2.0 -> when (constellation) {
                GnssConstellation.GALILEO -> GnssFrequencyBand.E1
                else -> GnssFrequencyBand.L1
            }
            abs(mhz - 1176.45) < 2.0 -> when (constellation) {
                GnssConstellation.GALILEO -> GnssFrequencyBand.E5A
                GnssConstellation.BEIDOU -> GnssFrequencyBand.B2A
                else -> GnssFrequencyBand.L5
            }
            abs(mhz - 1227.60) < 2.0 -> GnssFrequencyBand.L2
            abs(mhz - 1207.14) < 2.0 -> GnssFrequencyBand.E5B
            abs(mhz - 1278.75) < 2.0 -> GnssFrequencyBand.E6
            abs(mhz - 1561.098) < 2.0 -> GnssFrequencyBand.B1
            mhz in 1592.0..1611.0 -> GnssFrequencyBand.G1
            mhz in 1237.0..1254.0 -> GnssFrequencyBand.G2
            else -> GnssFrequencyBand.OTHER
        }
    }

    private fun decodeClock(clock: GnssClock): GnssClockSnapshot {
        val elapsedRealtimeNanos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            clock.hasElapsedRealtimeNanos()
        ) {
            clock.elapsedRealtimeNanos
        } else {
            null
        }
        val elapsedRealtimeUncertaintyNanos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            clock.hasElapsedRealtimeUncertaintyNanos()
        ) {
            clock.elapsedRealtimeUncertaintyNanos
        } else {
            null
        }
        val refConstellation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            clock.hasReferenceConstellationTypeForIsb()
        ) {
            clock.referenceConstellationTypeForIsb
        } else {
            null
        }
        val refCodeType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            clock.hasReferenceCodeTypeForIsb()
        ) {
            clock.referenceCodeTypeForIsb
        } else {
            null
        }
        val refCarrierFreq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            clock.hasReferenceCarrierFrequencyHzForIsb()
        ) {
            clock.referenceCarrierFrequencyHzForIsb
        } else {
            null
        }
        return GnssClockSnapshot(
            timeNanos = clock.timeNanos,
            fullBiasNanos = if (clock.hasFullBiasNanos()) clock.fullBiasNanos else null,
            biasNanos = if (clock.hasBiasNanos()) clock.biasNanos else null,
            biasUncertaintyNanos = if (clock.hasBiasUncertaintyNanos()) clock.biasUncertaintyNanos else null,
            driftNanosPerSecond = if (clock.hasDriftNanosPerSecond()) clock.driftNanosPerSecond else null,
            driftUncertaintyNanosPerSecond = if (clock.hasDriftUncertaintyNanosPerSecond()) {
                clock.driftUncertaintyNanosPerSecond
            } else {
                null
            },
            hardwareClockDiscontinuityCount = clock.hardwareClockDiscontinuityCount,
            elapsedRealtimeNanos = elapsedRealtimeNanos,
            elapsedRealtimeUncertaintyNanos = elapsedRealtimeUncertaintyNanos,
            leapSecond = if (clock.hasLeapSecond()) clock.leapSecond else null,
            timeUncertaintyNanos = if (clock.hasTimeUncertaintyNanos()) clock.timeUncertaintyNanos else null,
            referenceConstellationTypeForIsb = refConstellation,
            referenceCodeTypeForIsb = refCodeType,
            referenceCarrierFrequencyHzForIsb = refCarrierFreq
        )
    }

    private fun decodeMeasurement(measurement: GnssMeasurement): RawGnssSatelliteMeasurement {
        val constellation = mapConstellation(measurement.constellationType)
        val carrierHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            measurement.hasCarrierFrequencyHz()
        ) {
            measurement.carrierFrequencyHz.toDouble()
        } else {
            null
        }
        val adrState = measurement.accumulatedDeltaRangeState

        return RawGnssSatelliteMeasurement(
            svid = measurement.svid,
            constellation = constellation,
            cn0DbHz = measurement.cn0DbHz,
            carrierFrequencyHz = carrierHz,
            frequencyBand = classifyFrequencyBand(carrierHz, constellation),
            pseudorangeRateMetersPerSecond = measurement.pseudorangeRateMetersPerSecond,
            pseudorangeRateUncertaintyMetersPerSecond =
                measurement.pseudorangeRateUncertaintyMetersPerSecond,
            accumulatedDeltaRangeMeters = measurement.accumulatedDeltaRangeMeters,
            accumulatedDeltaRangeState = adrState,
            accumulatedDeltaRangeStatuses = decodeAdrState(adrState),
            state = measurement.state,
            receivedSvTimeNanos = measurement.receivedSvTimeNanos
        )
    }

    private fun decodeAdrState(adrState: Int): Set<AccumulatedDeltaRangeStatus> {
        if (adrState == GnssMeasurement.ADR_STATE_UNKNOWN) {
            return setOf(AccumulatedDeltaRangeStatus.UNKNOWN)
        }
        val flags = mutableSetOf<AccumulatedDeltaRangeStatus>()
        if ((adrState and GnssMeasurement.ADR_STATE_VALID) != 0) {
            flags += AccumulatedDeltaRangeStatus.VALID
        }
        if ((adrState and GnssMeasurement.ADR_STATE_RESET) != 0) {
            flags += AccumulatedDeltaRangeStatus.RESET
        }
        if ((adrState and GnssMeasurement.ADR_STATE_CYCLE_SLIP) != 0) {
            flags += AccumulatedDeltaRangeStatus.CYCLE_SLIP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if ((adrState and GnssMeasurement.ADR_STATE_HALF_CYCLE_RESOLVED) != 0) {
                flags += AccumulatedDeltaRangeStatus.HALF_CYCLE_RESOLVED
            }
            if ((adrState and GnssMeasurement.ADR_STATE_HALF_CYCLE_REPORTED) != 0) {
                flags += AccumulatedDeltaRangeStatus.HALF_CYCLE_REPORTED
            }
        }
        return if (flags.isEmpty()) setOf(AccumulatedDeltaRangeStatus.UNKNOWN) else flags
    }

    private fun mapConstellation(constellationType: Int): GnssConstellation = when {
        constellationType == GnssStatus.CONSTELLATION_GPS -> GnssConstellation.GPS
        constellationType == GnssStatus.CONSTELLATION_SBAS -> GnssConstellation.SBAS
        constellationType == GnssStatus.CONSTELLATION_GLONASS -> GnssConstellation.GLONASS
        constellationType == GnssStatus.CONSTELLATION_QZSS -> GnssConstellation.QZSS
        constellationType == GnssStatus.CONSTELLATION_BEIDOU -> GnssConstellation.BEIDOU
        constellationType == GnssStatus.CONSTELLATION_GALILEO -> GnssConstellation.GALILEO
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            constellationType == GnssStatus.CONSTELLATION_IRNSS -> GnssConstellation.IRNSS
        else -> GnssConstellation.UNKNOWN
    }

    private fun mapNavigationMessageType(type: Int): String = when (type) {
        GnssNavigationMessage.TYPE_GPS_L1CA -> "GPS L1 C/A"
        GnssNavigationMessage.TYPE_GPS_L2CNAV -> "GPS L2 CNAV"
        GnssNavigationMessage.TYPE_GPS_L5CNAV -> "GPS L5 CNAV"
        GnssNavigationMessage.TYPE_GPS_CNAV2 -> "GPS CNAV2"
        GnssNavigationMessage.TYPE_GLO_L1CA -> "GLONASS L1 C/A"
        GnssNavigationMessage.TYPE_BDS_D1 -> "BeiDou D1"
        GnssNavigationMessage.TYPE_BDS_D2 -> "BeiDou D2"
        GnssNavigationMessage.TYPE_GAL_I -> "Galileo I/NAV"
        GnssNavigationMessage.TYPE_GAL_F -> "Galileo F/NAV"
        GnssNavigationMessage.TYPE_UNKNOWN -> "UNKNOWN"
        else -> "TYPE_$type"
    }

    private fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasLocationPermission(): Boolean {
        return hasFineLocationPermission() ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }
}
