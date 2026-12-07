package com.example.droidsample.gnsspro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssCapabilities
import android.location.GnssMeasurement
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.Location
import android.location.LocationManager
import android.location.altitude.AltitudeConverter
import android.os.Build
import android.os.Handler
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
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
 * Decoded [GnssMeasurement] signal, ADR, multipath, carrier-phase, and inter-signal bias snapshot.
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
    val accumulatedDeltaRangeUncertaintyMeters: Double = 0.0,
    val accumulatedDeltaRangeState: Int,
    val accumulatedDeltaRangeStateLabel: String,
    val multipathIndicator: Int,
    val multipathLabel: String,
    val snrInDb: Double?,
    val state: Int,
    val stateLabels: List<String>,
    val fullInterSignalBiasNanos: Double?,
    val fullInterSignalBiasUncertaintyNanos: Double? = null,
    val satelliteInterSignalBiasNanos: Double? = null,
    val satelliteInterSignalBiasUncertaintyNanos: Double? = null,
    val automaticGainControlLevelDb: Double? = null,
    val carrierCycles: Long? = null,
    val carrierPhase: Double? = null,
    val carrierPhaseUncertainty: Double? = null,
    val receivedSvTimeUncertaintyNanos: Long = 0L,
    val timeOffsetNanos: Double = 0.0,
    val codeType: String? = null,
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
     * Converts a WGS84 Height Above Ellipsoid (HAE) coordinate into orthometric Mean Sea Level (MSL)
     * altitude using [AltitudeConverter] on Android 14 (API 34+).
     */
    suspend fun convertToMslAltitude(
        latitudeDeg: Double,
        longitudeDeg: Double,
        haeAltitudeMeters: Double
    ): Result<AltitudeConversionResult> {
        val location = Location("gnsspro_msl_converter").apply {
            latitude = latitudeDeg
            longitude = longitudeDeg
            altitude = haeAltitudeMeters
            time = System.currentTimeMillis()
        }
        return convertLocationToMsl(location)
    }

    /**
     * Populates orthometric MSL altitude on [location] using [AltitudeConverter] (API 34+),
     * attempting the fast cached-tile path first and falling back to [Dispatchers.IO] tile loading.
     */
    suspend fun convertLocationToMsl(location: Location): Result<AltitudeConversionResult> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.success(
                AltitudeConversionResult(
                    latitudeDeg = location.latitude,
                    longitudeDeg = location.longitude,
                    haeAltitudeMeters = location.altitude,
                    mslAltitudeMeters = null,
                    mslAltitudeAccuracyMeters = null,
                    geoidUndulationMeters = null,
                    usedCachedTiles = false,
                    isSupported = false,
                    sourceLabel = "AltitudeConverter requires Android 14 (API 34+)"
                )
            )
        }

        return runCatching {
            convertLocationToMslApi34(location)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun convertLocationToMslApi34(location: Location): AltitudeConversionResult {
        val copy = Location(location)
        val converter = AltitudeConverter()
        val usedCache = converter.tryAddMslAltitudeToLocation(copy)
        if (!usedCache) {
            withContext(Dispatchers.IO) {
                converter.addMslAltitudeToLocation(appContext, copy)
            }
        }
        val msl = if (copy.hasMslAltitude()) copy.mslAltitudeMeters else null
        val mslAcc = if (copy.hasMslAltitudeAccuracy()) copy.mslAltitudeAccuracyMeters else null
        val undulation = msl?.let { copy.altitude - it }
        return AltitudeConversionResult(
            latitudeDeg = copy.latitude,
            longitudeDeg = copy.longitude,
            haeAltitudeMeters = copy.altitude,
            mslAltitudeMeters = msl,
            mslAltitudeAccuracyMeters = mslAcc,
            geoidUndulationMeters = undulation,
            usedCachedTiles = usedCache,
            isSupported = true,
            sourceLabel = if (usedCache) "AltitudeConverter (Cached Geoid)" else "AltitudeConverter (IO Geoid)"
        )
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
                accumulatedDeltaRangeUncertaintyMeters = 0.008,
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
                fullInterSignalBiasUncertaintyNanos = 0.45,
                satelliteInterSignalBiasNanos = 0.18,
                satelliteInterSignalBiasUncertaintyNanos = 0.12,
                automaticGainControlLevelDb = -14.2,
                carrierCycles = 9650L,
                carrierPhase = 0.412,
                carrierPhaseUncertainty = 0.004,
                receivedSvTimeUncertaintyNanos = 18L,
                timeOffsetNanos = 0.25,
                codeType = "C",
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
                accumulatedDeltaRangeUncertaintyMeters = 0.015,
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
                fullInterSignalBiasUncertaintyNanos = 0.72,
                satelliteInterSignalBiasNanos = -0.34,
                satelliteInterSignalBiasUncertaintyNanos = 0.19,
                automaticGainControlLevelDb = -12.8,
                carrierCycles = 5120L,
                carrierPhase = 0.785,
                carrierPhaseUncertainty = 0.009,
                receivedSvTimeUncertaintyNanos = 32L,
                timeOffsetNanos = -0.15,
                codeType = "Q",
                isSimulated = true
            )
        )
    }

    /**
     * Decodes a raw [GnssMeasurement] into a [GnssMeasurementDecoded] snapshot.
     */
    @Suppress("DEPRECATION")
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
        val fullIsbUnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && m.hasFullInterSignalBiasUncertaintyNanos()) {
            m.fullInterSignalBiasUncertaintyNanos
        } else {
            null
        }
        val satIsb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && m.hasSatelliteInterSignalBiasNanos()) {
            m.satelliteInterSignalBiasNanos
        } else {
            null
        }
        val satIsbUnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && m.hasSatelliteInterSignalBiasUncertaintyNanos()) {
            m.satelliteInterSignalBiasUncertaintyNanos
        } else {
            null
        }
        val agcLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m.hasAutomaticGainControlLevelDb()) {
            m.automaticGainControlLevelDb
        } else {
            null
        }
        val carrierCycles = if (m.hasCarrierCycles()) m.carrierCycles else null
        val carrierPhase = if (m.hasCarrierPhase()) m.carrierPhase else null
        val carrierPhaseUnc = if (m.hasCarrierPhaseUncertainty()) m.carrierPhaseUncertainty else null
        val codeType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && m.hasCodeType()) {
            m.codeType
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
            accumulatedDeltaRangeUncertaintyMeters = m.accumulatedDeltaRangeUncertaintyMeters,
            accumulatedDeltaRangeState = m.accumulatedDeltaRangeState,
            accumulatedDeltaRangeStateLabel = decodeAdrState(m.accumulatedDeltaRangeState),
            multipathIndicator = m.multipathIndicator,
            multipathLabel = decodeMultipath(m.multipathIndicator),
            snrInDb = snr,
            state = m.state,
            stateLabels = decodeMeasurementState(m.state),
            fullInterSignalBiasNanos = fullIsb,
            fullInterSignalBiasUncertaintyNanos = fullIsbUnc,
            satelliteInterSignalBiasNanos = satIsb,
            satelliteInterSignalBiasUncertaintyNanos = satIsbUnc,
            automaticGainControlLevelDb = agcLevel,
            carrierCycles = carrierCycles,
            carrierPhase = carrierPhase,
            carrierPhaseUncertainty = carrierPhaseUnc,
            receivedSvTimeUncertaintyNanos = m.receivedSvTimeUncertaintyNanos,
            timeOffsetNanos = m.timeOffsetNanos,
            codeType = codeType,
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
            items += capability("Power Singleband Acquisition", caps.hasPowerSinglebandAcquisition(), 34)
            items += capability("Power Multiband Acquisition", caps.hasPowerMultibandAcquisition(), 34)
            items += capability("Power Other Modes", caps.hasPowerOtherModes(), 34)
            items += capability("MSA (Assisted)", caps.hasMsa(), 34)
            items += capability("MSB (Based)", caps.hasMsb(), 34)
            items += capability("Scheduling", caps.hasScheduling(), 34)
            items += capability("On-Demand Time", caps.hasOnDemandTime(), 34)
            items += capability("Reflecting Plane Corrections", caps.hasMeasurementCorrectionsReflectingPlane(), 34)
            items += capability("Driving Corrections", caps.hasMeasurementCorrectionsForDriving(), 34)
            items += capability("Correlation Vectors", caps.hasMeasurementCorrelationVectors(), 34)
        } else {
            items += GnssCapabilityItem("Accumulated Delta Ranges", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Total", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Singleband Tracking", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Multiband Tracking", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Singleband Acquisition", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Multiband Acquisition", "API 34+", false, 34)
            items += GnssCapabilityItem("Power Other Modes", "API 34+", false, 34)
            items += GnssCapabilityItem("MSA (Assisted)", "API 34+", false, 34)
            items += GnssCapabilityItem("MSB (Based)", "API 34+", false, 34)
            items += GnssCapabilityItem("Scheduling", "API 34+", false, 34)
            items += GnssCapabilityItem("On-Demand Time", "API 34+", false, 34)
            items += GnssCapabilityItem("Reflecting Plane Corrections", "API 34+", false, 34)
            items += GnssCapabilityItem("Driving Corrections", "API 34+", false, 34)
            items += GnssCapabilityItem("Correlation Vectors", "API 34+", false, 34)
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
