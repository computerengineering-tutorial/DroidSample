package com.example.droidsample.gnsspro

/**
 * GNSS constellation identifiers mapped from [android.location.GnssStatus].
 */
enum class GnssConstellation {
    GPS,
    SBAS,
    GLONASS,
    QZSS,
    BEIDOU,
    GALILEO,
    IRNSS,
    UNKNOWN
}

/**
 * Common GNSS RF carrier frequency bands classified from carrier frequency in Hz.
 */
enum class GnssFrequencyBand {
    L1,
    L2,
    L5,
    E1,
    E5A,
    E5B,
    E6,
    B1,
    B2A,
    G1,
    G2,
    OTHER,
    UNKNOWN
}

/**
 * Decoded flags from [android.location.GnssMeasurement.getAccumulatedDeltaRangeState].
 */
enum class AccumulatedDeltaRangeStatus {
    UNKNOWN,
    VALID,
    RESET,
    CYCLE_SLIP,
    HALF_CYCLE_RESOLVED,
    HALF_CYCLE_REPORTED
}

/**
 * Summary of a supported GNSS signal type reported on Android 14 (API 34)+.
 */
data class GnssSignalTypeSummary(
    val constellation: GnssConstellation,
    val carrierFrequencyHz: Double,
    val codeType: String
)

/**
 * Immutable snapshot of GNSS hardware capabilities and metadata.
 */
data class GnssHardwareCapabilities(
    val isAvailable: Boolean,
    val hardwareModelName: String? = null,
    val hardwareYear: Int? = null,
    val hasMeasurements: Boolean = false,
    val hasNavigationMessages: Boolean = false,
    val hasAntennaInfo: Boolean = false,
    val hasPowerTotal: Boolean = false,
    val hasSingleShotFix: Boolean = false,
    val hasGeofencing: Boolean = false,
    val hasLowPowerMode: Boolean = false,
    val supportedSignalTypes: List<GnssSignalTypeSummary> = emptyList()
)

/**
 * Immutable summary of a single GNSS antenna calibration entry from [android.location.GnssAntennaInfo].
 *
 * @property carrierFrequencyMHz Carrier frequency in MHz.
 * @property phaseCenterOffsetXMm Phase center X offset in millimeters.
 * @property phaseCenterOffsetXUncertaintyMm Uncertainty of X offset in millimeters.
 * @property phaseCenterOffsetYMm Phase center Y offset in millimeters.
 * @property phaseCenterOffsetYUncertaintyMm Uncertainty of Y offset in millimeters.
 * @property phaseCenterOffsetZMm Phase center Z offset in millimeters.
 * @property phaseCenterOffsetZUncertaintyMm Uncertainty of Z offset in millimeters.
 * @property hasPhaseCenterVariationCorrections Whether phase center variation spherical corrections exist.
 * @property phaseCenterVariationDeltaThetaDeg Polar angle grid spacing in degrees for PCV corrections.
 * @property phaseCenterVariationDeltaPhiDeg Azimuthal angle grid spacing in degrees for PCV corrections.
 * @property phaseCenterVariationMeanCorrectionMm Mean PCV correction across the spherical grid in mm.
 * @property phaseCenterVariationGridRows Number of theta rows in the PCV spherical correction matrix.
 * @property phaseCenterVariationGridCols Number of phi columns in the PCV spherical correction matrix.
 * @property hasSignalGainCorrections Whether signal gain spherical corrections exist.
 * @property signalGainDeltaThetaDeg Polar angle grid spacing in degrees for signal gain corrections.
 * @property signalGainDeltaPhiDeg Azimuthal angle grid spacing in degrees for signal gain corrections.
 * @property signalGainGridRows Number of theta rows in the signal gain spherical correction matrix.
 * @property signalGainGridCols Number of phi columns in the signal gain spherical correction matrix.
 * @property signalGainMeanDb Mean signal gain correction across the spherical grid in dB.
 */
data class AntennaSummary(
    val carrierFrequencyMHz: Double,
    val phaseCenterOffsetXMm: Double,
    val phaseCenterOffsetXUncertaintyMm: Double,
    val phaseCenterOffsetYMm: Double,
    val phaseCenterOffsetYUncertaintyMm: Double,
    val phaseCenterOffsetZMm: Double,
    val phaseCenterOffsetZUncertaintyMm: Double,
    val hasPhaseCenterVariationCorrections: Boolean,
    val phaseCenterVariationDeltaThetaDeg: Double? = null,
    val phaseCenterVariationDeltaPhiDeg: Double? = null,
    val phaseCenterVariationMeanCorrectionMm: Double? = null,
    val phaseCenterVariationGridRows: Int? = null,
    val phaseCenterVariationGridCols: Int? = null,
    val hasSignalGainCorrections: Boolean,
    val signalGainDeltaThetaDeg: Double? = null,
    val signalGainDeltaPhiDeg: Double? = null,
    val signalGainGridRows: Int? = null,
    val signalGainGridCols: Int? = null,
    val signalGainMeanDb: Double? = null
)

/**
 * Supported NMEA sentence categories parsed by [NmeaStreamParser].
 */
enum class NmeaSentenceType {
    GGA,
    RMC,
    GSA,
    OTHER
}

/**
 * Parsed fields from a `$GPGGA` / `$GNGGA` NMEA sentence.
 */
data class NmeaGgaData(
    val utcTime: String?,
    val latitudeDeg: Double?,
    val longitudeDeg: Double?,
    val fixQuality: Int,
    val satelliteCount: Int?,
    val hdop: Double?,
    val altitudeMeters: Double?,
    val geoidSeparationMeters: Double?
)

/**
 * Parsed fields from a `$GPRMC` / `$GNRMC` NMEA sentence.
 */
data class NmeaRmcData(
    val utcTime: String?,
    val isActive: Boolean,
    val latitudeDeg: Double?,
    val longitudeDeg: Double?,
    val speedKnots: Double?,
    val speedMetersPerSecond: Double?,
    val bearingDegrees: Double?,
    val date: String?
)

/**
 * Parsed fields from a `$GPGSA` / `$GNGSA` NMEA sentence.
 */
data class NmeaGsaData(
    val mode: String?,
    val fixType: Int?,
    val activePrns: List<Int>,
    val pdop: Double?,
    val hdop: Double?,
    val vdop: Double?
)

/**
 * Immutable representation of a received NMEA sentence with checksum validation and parsed payload.
 */
data class ParsedNmeaSentence(
    val rawSentence: String,
    val timestampMs: Long,
    val sentenceId: String,
    val type: NmeaSentenceType,
    val isChecksumValid: Boolean,
    val gga: NmeaGgaData? = null,
    val rmc: NmeaRmcData? = null,
    val gsa: NmeaGsaData? = null
)

/**
 * Snapshot of [android.location.GnssClock] timing, bias, drift, and ISB reference metrics.
 */
data class GnssClockSnapshot(
    val timeNanos: Long,
    val fullBiasNanos: Long?,
    val biasNanos: Double?,
    val biasUncertaintyNanos: Double?,
    val driftNanosPerSecond: Double?,
    val driftUncertaintyNanosPerSecond: Double?,
    val hardwareClockDiscontinuityCount: Int,
    val elapsedRealtimeNanos: Long? = null,
    val elapsedRealtimeUncertaintyNanos: Double? = null,
    val leapSecond: Int? = null,
    val timeUncertaintyNanos: Double? = null,
    val referenceConstellationTypeForIsb: Int? = null,
    val referenceCodeTypeForIsb: String? = null,
    val referenceCarrierFrequencyHzForIsb: Double? = null
)

/**
 * Snapshot of a single [android.location.GnssAutomaticGainControl] entry (API 33+).
 *
 * @property constellation GNSS constellation for this AGC channel.
 * @property carrierFrequencyHz Carrier frequency in Hz.
 * @property levelDb Automatic gain control level in dB.
 */
data class GnssAgcSnapshot(
    val constellation: GnssConstellation,
    val carrierFrequencyHz: Long,
    val levelDb: Double
)

/**
 * Immutable raw satellite measurement decoded from [android.location.GnssMeasurement].
 */
data class RawGnssSatelliteMeasurement(
    val svid: Int,
    val constellation: GnssConstellation,
    val cn0DbHz: Double,
    val carrierFrequencyHz: Double?,
    val frequencyBand: GnssFrequencyBand,
    val pseudorangeRateMetersPerSecond: Double,
    val pseudorangeRateUncertaintyMetersPerSecond: Double,
    val accumulatedDeltaRangeMeters: Double,
    val accumulatedDeltaRangeState: Int,
    val accumulatedDeltaRangeStatuses: Set<AccumulatedDeltaRangeStatus>,
    val state: Int,
    val receivedSvTimeNanos: Long
)

/**
 * Batch of raw GNSS measurements paired with the receiver clock snapshot, tracking state, and AGC entries.
 *
 * @property timestampMs Epoch timestamp in milliseconds when the batch was received.
 * @property clock Receiver [GnssClockSnapshot].
 * @property measurements Decoded per-satellite raw measurements.
 * @property isFullTracking Whether the GNSS chipset is in full-tracking mode (API 33+), or `null` if unavailable.
 * @property automaticGainControls Per-constellation/frequency AGC levels (API 33+).
 */
data class RawGnssMeasurementBatch(
    val timestampMs: Long,
    val clock: GnssClockSnapshot,
    val measurements: List<RawGnssSatelliteMeasurement>,
    val isFullTracking: Boolean? = null,
    val automaticGainControls: List<GnssAgcSnapshot> = emptyList()
)

/**
 * Result of converting a WGS84 Height Above Ellipsoid (HAE) altitude to orthometric
 * Mean Sea Level (MSL) altitude using [android.location.altitude.AltitudeConverter] (API 34+).
 *
 * @property latitudeDeg Input latitude in degrees.
 * @property longitudeDeg Input longitude in degrees.
 * @property haeAltitudeMeters Input WGS84 ellipsoidal height (HAE) in meters.
 * @property mslAltitudeMeters Converted orthometric MSL altitude in meters, or `null` if unsupported.
 * @property mslAltitudeAccuracyMeters Estimated 1-sigma MSL altitude accuracy in meters.
 * @property geoidUndulationMeters Geoid undulation `N = HAE - MSL` in meters.
 * @property usedCachedTiles Whether the fast non-blocking cached tile path succeeded.
 * @property isSupported Whether `AltitudeConverter` (API 34+) is supported on this device.
 * @property sourceLabel Diagnostic source description for the conversion.
 */
data class AltitudeConversionResult(
    val latitudeDeg: Double,
    val longitudeDeg: Double,
    val haeAltitudeMeters: Double,
    val mslAltitudeMeters: Double?,
    val mslAltitudeAccuracyMeters: Float?,
    val geoidUndulationMeters: Double?,
    val usedCachedTiles: Boolean,
    val isSupported: Boolean,
    val sourceLabel: String
)

/**
 * Immutable snapshot of a decoded [android.location.GnssNavigationMessage].
 */
data class NavigationMessageSnapshot(
    val svid: Int,
    val type: Int,
    val typeLabel: String,
    val messageId: Int,
    val submessageId: Int,
    val status: Int,
    val dataLengthBytes: Int
)

/**
 * Lifecycle state for GNSS streaming operations suitable for UI observation.
 */
sealed interface GnssStreamState<out T> {
    data object Idle : GnssStreamState<Nothing>
    data object Listening : GnssStreamState<Nothing>
    data object PermissionDenied : GnssStreamState<Nothing>
    data object HardwareUnsupported : GnssStreamState<Nothing>
    data class Error(val message: String) : GnssStreamState<Nothing>
    data class Active<T>(val data: T) : GnssStreamState<T>
}
