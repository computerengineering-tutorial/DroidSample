package com.example.droidsample.gnsspro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssCapabilities
import android.location.GnssMeasurement
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * Capability matrix entry for [GnssCapabilities].
 */
data class GnssCapabilityItem(
    val name: String,
    val status: String,
    val supported: Boolean,
    val minApi: Int
)

/**
 * Full [GnssCapabilities] snapshot across API 30 / 31 / 34.
 */
data class GnssCapabilitiesMatrix(
    val isSupported: Boolean,
    val items: List<GnssCapabilityItem>
)

/**
 * Decoded [GnssMeasurement] signal, ADR, multipath, and inter-signal bias snapshot.
 */
data class GnssMeasurementDecoded(
    val svid: Int,
    val constellationType: Int,
    val constellationLabel: String,
    val cn0DbHz: Double,
    val basebandCn0DbHz: Double?,
    val carrierFrequencyHz: Float?,
    val pseudorangeRateMps: Double,
    val accumulatedDeltaRangeMeters: Double,
    val accumulatedDeltaRangeState: Int,
    val accumulatedDeltaRangeStateLabel: String,
    val multipathIndicator: Int,
    val multipathLabel: String,
    val snrInDb: Double?,
    val state: Int,
    val stateLabels: List<String>,
    val fullInterSignalBiasNanos: Double?,
    val isSimulated: Boolean = false
)

/**
 * Extended GNSS analyzer exposing [GnssCapabilities] (API 30+/31+/34+) and
 * [GnssMeasurement] live or decoded signal diagnostics.
 */
class GnssExtendedAnalyzer(context: Context) {

    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(LocationManager::class.java)
    private val mainHandler = Handler(appContext.mainLooper)
    private val mainExecutor: Executor = Executor { runnable -> mainHandler.post(runnable) }

    private val _capabilities = MutableStateFlow(readCapabilities())
    val capabilities: StateFlow<GnssCapabilitiesMatrix> = _capabilities.asStateFlow()

    private val _measurements = MutableStateFlow<List<GnssMeasurementDecoded>>(emptyList())
    val measurements: StateFlow<List<GnssMeasurementDecoded>> = _measurements.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private var measurementCallback: GnssMeasurementsEvent.Callback? = null

    /**
     * Refreshes the [GnssCapabilities] matrix.
     */
    fun refreshCapabilities() {
        _capabilities.value = readCapabilities()
    }

    /**
     * Starts live [GnssMeasurementsEvent.Callback] collection if `ACCESS_FINE_LOCATION` is granted.
     */
    @SuppressLint("MissingPermission")
    fun startLiveMeasurements(): Result<Unit> {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return Result.failure(SecurityException("ACCESS_FINE_LOCATION permission required"))
        }
        val lm = locationManager
            ?: return Result.failure(IllegalStateException("LocationManager unavailable"))

        if (measurementCallback != null) {
            return Result.success(Unit)
        }

        val callback = object : GnssMeasurementsEvent.Callback() {
            override fun onGnssMeasurementsReceived(eventArgs: GnssMeasurementsEvent) {
                val decoded = eventArgs.measurements.map { decodeMeasurement(it) }
                _measurements.value = decoded
            }
        }

        return runCatching {
            val registered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.registerGnssMeasurementsCallback(mainExecutor, callback)
            } else {
                @Suppress("DEPRECATION")
                lm.registerGnssMeasurementsCallback(callback, mainHandler)
            }
            if (!registered) {
                error("GNSS measurements callback registration returned false")
            }
            measurementCallback = callback
            _isListening.value = true
        }
    }

    /**
     * Stops live [GnssMeasurementsEvent.Callback] collection.
     */
    fun stopLiveMeasurements() {
        val callback = measurementCallback ?: return
        locationManager?.unregisterGnssMeasurementsCallback(callback)
        measurementCallback = null
        _isListening.value = false
    }

    /**
     * Populates representative decoded [GnssMeasurementDecoded] entries for indoor inspection.
     */
    fun loadSampleMeasurements() {
        _measurements.value = listOf(
            GnssMeasurementDecoded(
                svid = 12,
                constellationType = GnssStatus.CONSTELLATION_GPS,
                constellationLabel = "GPS",
                cn0DbHz = 39.4,
                basebandCn0DbHz = 36.8,
                carrierFrequencyHz = 1_575_420_000f,
                pseudorangeRateMps = -412.65,
                accumulatedDeltaRangeMeters = 1842.315,
                accumulatedDeltaRangeState = GnssMeasurement.ADR_STATE_VALID,
                accumulatedDeltaRangeStateLabel = decodeAdrState(GnssMeasurement.ADR_STATE_VALID),
                multipathIndicator = GnssMeasurement.MULTIPATH_INDICATOR_NOT_DETECTED,
                multipathLabel = decodeMultipath(GnssMeasurement.MULTIPATH_INDICATOR_NOT_DETECTED),
                snrInDb = 31.2,
                state = GnssMeasurement.STATE_TOW_DECODED or GnssMeasurement.STATE_BIT_SYNC or GnssMeasurement.STATE_CODE_LOCK,
                stateLabels = decodeMeasurementState(
                    GnssMeasurement.STATE_TOW_DECODED or GnssMeasurement.STATE_BIT_SYNC or GnssMeasurement.STATE_CODE_LOCK
                ),
                fullInterSignalBiasNanos = -3.42,
                isSimulated = true
            ),
            GnssMeasurementDecoded(
                svid = 24,
                constellationType = GnssStatus.CONSTELLATION_GALILEO,
                constellationLabel = "GALILEO",
                cn0DbHz = 34.1,
                basebandCn0DbHz = 31.5,
                carrierFrequencyHz = 1_176_450_000f,
                pseudorangeRateMps = 289.14,
                accumulatedDeltaRangeMeters = -910.440,
                accumulatedDeltaRangeState = GnssMeasurement.ADR_STATE_VALID or GnssMeasurement.ADR_STATE_HALF_CYCLE_RESOLVED,
                accumulatedDeltaRangeStateLabel = decodeAdrState(
                    GnssMeasurement.ADR_STATE_VALID or GnssMeasurement.ADR_STATE_HALF_CYCLE_RESOLVED
                ),
                multipathIndicator = GnssMeasurement.MULTIPATH_INDICATOR_DETECTED,
                multipathLabel = decodeMultipath(GnssMeasurement.MULTIPATH_INDICATOR_DETECTED),
                snrInDb = 26.7,
                state = GnssMeasurement.STATE_GAL_E1C_2ND_CODE_LOCK or GnssMeasurement.STATE_CODE_LOCK,
                stateLabels = decodeMeasurementState(
                    GnssMeasurement.STATE_GAL_E1C_2ND_CODE_LOCK or GnssMeasurement.STATE_CODE_LOCK
                ),
                fullInterSignalBiasNanos = 1.85,
                isSimulated = true
            )
        )
    }

    /**
     * Decodes a raw [GnssMeasurement] into a [GnssMeasurementDecoded] snapshot.
     */
    fun decodeMeasurement(m: GnssMeasurement): GnssMeasurementDecoded {
        val basebandCn0 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && m.hasBasebandCn0DbHz()) {
            m.basebandCn0DbHz
        } else {
            null
        }
        val carrierFreq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m.hasCarrierFrequencyHz()) {
            m.carrierFrequencyHz
        } else {
            null
        }
        val snr = if (m.hasSnrInDb()) m.snrInDb else null
        val fullIsb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && m.hasFullInterSignalBiasNanos()) {
            m.fullInterSignalBiasNanos
        } else {
            null
        }

        return GnssMeasurementDecoded(
            svid = m.svid,
            constellationType = m.constellationType,
            constellationLabel = decodeConstellation(m.constellationType),
            cn0DbHz = m.cn0DbHz,
            basebandCn0DbHz = basebandCn0,
            carrierFrequencyHz = carrierFreq,
            pseudorangeRateMps = m.pseudorangeRateMetersPerSecond,
            accumulatedDeltaRangeMeters = m.accumulatedDeltaRangeMeters,
            accumulatedDeltaRangeState = m.accumulatedDeltaRangeState,
            accumulatedDeltaRangeStateLabel = decodeAdrState(m.accumulatedDeltaRangeState),
            multipathIndicator = m.multipathIndicator,
            multipathLabel = decodeMultipath(m.multipathIndicator),
            snrInDb = snr,
            state = m.state,
            stateLabels = decodeMeasurementState(m.state),
            fullInterSignalBiasNanos = fullIsb,
            isSimulated = false
        )
    }

    private fun readCapabilities(): GnssCapabilitiesMatrix {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return GnssCapabilitiesMatrix(isSupported = false, items = emptyList())
        }
        val lm = locationManager
            ?: return GnssCapabilitiesMatrix(isSupported = false, items = emptyList())
        return readCapabilitiesApi30(lm.gnssCapabilities)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readCapabilitiesApi30(caps: GnssCapabilities): GnssCapabilitiesMatrix {
        val items = mutableListOf(
            capability("Measurements", caps.hasMeasurements(), 30),
            capability("Navigation Messages", caps.hasNavigationMessages(), 30),
            capability("Antenna Info", caps.hasAntennaInfo(), 30),
            capability("Measurement Corrections", caps.hasMeasurementCorrections(), 30),
            capability("LOS Sats Corrections", caps.hasMeasurementCorrectionsLosSats(), 30),
            capability("Excess Path Corrections", caps.hasMeasurementCorrectionsExcessPathLength(), 30),
            capability("Low Power Mode", caps.hasLowPowerMode(), 30),
            capability("Satellite Blocklist", caps.hasSatelliteBlocklist(), 30)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            items += capability("Satellite PVT", caps.hasSatellitePvt(), 31)
        } else {
            items += GnssCapabilityItem("Satellite PVT", "API 31+", false, 31)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val adrCap = caps.hasAccumulatedDeltaRange()
            val adrStatus = when (adrCap) {
                GnssCapabilities.CAPABILITY_SUPPORTED -> "SUPPORTED"
                GnssCapabilities.CAPABILITY_UNSUPPORTED -> "UNSUPPORTED"
                else -> "UNKNOWN"
            }
            items += GnssCapabilityItem(
                name = "Accumulated Delta Ranges",
                status = adrStatus,
                supported = adrCap == GnssCapabilities.CAPABILITY_SUPPORTED,
                minApi = 34
            )
            items += capability("Power Total", caps.hasPowerTotal(), 34)
            items += capability("Power Singleband Tracking", caps.hasPowerSinglebandTracking(), 34)
            items += capability("Power Multiband Tracking", caps.hasPowerMultibandTracking(), 34)
        } else {
            items += GnssCapabilityItem("Accumulated Delta Ranges", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Total", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Singleband Tracking", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Multiband Tracking", "API 34+", false, 34)
        }

        return GnssCapabilitiesMatrix(isSupported = true, items = items)
    }

    private fun capability(name: String, supported: Boolean, minApi: Int): GnssCapabilityItem =
        GnssCapabilityItem(
            name = name,
            status = if (supported) "SUPPORTED" else "UNSUPPORTED",
            supported = supported,
            minApi = minApi
        )

    companion object {
        fun decodeConstellation(type: Int): String = when (type) {
            GnssStatus.CONSTELLATION_GPS -> "GPS"
            GnssStatus.CONSTELLATION_SBAS -> "SBAS"
            GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
            GnssStatus.CONSTELLATION_QZSS -> "QZSS"
            GnssStatus.CONSTELLATION_BEIDOU -> "BEIDOU"
            GnssStatus.CONSTELLATION_GALILEO -> "GALILEO"
            GnssStatus.CONSTELLATION_IRNSS -> "IRNSS"
            else -> "UNKNOWN($type)"
        }

        fun decodeMultipath(indicator: Int): String = when (indicator) {
            GnssMeasurement.MULTIPATH_INDICATOR_UNKNOWN -> "UNKNOWN"
            GnssMeasurement.MULTIPATH_INDICATOR_DETECTED -> "DETECTED"
            GnssMeasurement.MULTIPATH_INDICATOR_NOT_DETECTED -> "NOT_DETECTED"
            else -> "INDICATOR_$indicator"
        }

        fun decodeAdrState(state: Int): String {
            if (state == GnssMeasurement.ADR_STATE_UNKNOWN) return "UNKNOWN"
            val flags = buildList {
                if (state and GnssMeasurement.ADR_STATE_VALID != 0) add("VALID")
                if (state and GnssMeasurement.ADR_STATE_RESET != 0) add("RESET")
                if (state and GnssMeasurement.ADR_STATE_CYCLE_SLIP != 0) add("CYCLE_SLIP")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    if (state and GnssMeasurement.ADR_STATE_HALF_CYCLE_RESOLVED != 0) {
                        add("HALF_CYCLE_RESOLVED")
                    }
                    if (state and GnssMeasurement.ADR_STATE_HALF_CYCLE_REPORTED != 0) {
                        add("HALF_CYCLE_REPORTED")
                    }
                }
            }
            return if (flags.isEmpty()) "STATE_$state" else flags.joinToString(" | ")
        }

        fun decodeMeasurementState(state: Int): List<String> {
            if (state == GnssMeasurement.STATE_UNKNOWN) return listOf("UNKNOWN")
            return buildList {
                if (state and GnssMeasurement.STATE_CODE_LOCK != 0) add("CODE_LOCK")
                if (state and GnssMeasurement.STATE_BIT_SYNC != 0) add("BIT_SYNC")
                if (state and GnssMeasurement.STATE_SUBFRAME_SYNC != 0) add("SUBFRAME_SYNC")
                if (state and GnssMeasurement.STATE_TOW_DECODED != 0) add("TOW_DECODED")
                if (state and GnssMeasurement.STATE_MSEC_AMBIGUOUS != 0) add("MSEC_AMBIGUOUS")
                if (state and GnssMeasurement.STATE_SYMBOL_SYNC != 0) add("SYMBOL_SYNC")
                if (state and GnssMeasurement.STATE_GLO_STRING_SYNC != 0) add("GLO_STRING_SYNC")
                if (state and GnssMeasurement.STATE_GLO_TOD_DECODED != 0) add("GLO_TOD_DECODED")
                if (state and GnssMeasurement.STATE_BDS_D2_BIT_SYNC != 0) add("BDS_D2_BIT_SYNC")
                if (state and GnssMeasurement.STATE_BDS_D2_SUBFRAME_SYNC != 0) add("BDS_D2_SUBFRAME_SYNC")
                if (state and GnssMeasurement.STATE_GAL_E1BC_CODE_LOCK != 0) add("GAL_E1BC_CODE_LOCK")
                if (state and GnssMeasurement.STATE_GAL_E1C_2ND_CODE_LOCK != 0) add("GAL_E1C_2ND_CODE_LOCK")
                if (state and GnssMeasurement.STATE_GAL_E1B_PAGE_SYNC != 0) add("GAL_E1B_PAGE_SYNC")
                if (state and GnssMeasurement.STATE_SBAS_SYNC != 0) add("SBAS_SYNC")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    if (state and GnssMeasurement.STATE_TOW_KNOWN != 0) add("TOW_KNOWN")
                    if (state and GnssMeasurement.STATE_GLO_TOD_KNOWN != 0) add("GLO_TOD_KNOWN")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (state and GnssMeasurement.STATE_2ND_CODE_LOCK != 0) add("2ND_CODE_LOCK")
                }
            }
        }
    }
}
