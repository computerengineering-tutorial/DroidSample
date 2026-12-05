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
    val hasSignalGainCorrections: Boolean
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
 * Snapshot of [android.location.GnssClock] timing, bias, and drift metrics.
 */
data class GnssClockSnapshot(
    val timeNanos: Long,
    val fullBiasNanos: Long?,
    val biasNanos: Double?,
    val biasUncertaintyNanos: Double?,
    val driftNanosPerSecond: Double?,
    val driftUncertaintyNanosPerSecond: Double?,
    val hardwareClockDiscontinuityCount: Int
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
 * Batch of raw GNSS measurements paired with the receiver clock snapshot.
 */
data class RawGnssMeasurementBatch(
    val timestampMs: Long,
    val clock: GnssClockSnapshot,
    val measurements: List<RawGnssSatelliteMeasurement>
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
