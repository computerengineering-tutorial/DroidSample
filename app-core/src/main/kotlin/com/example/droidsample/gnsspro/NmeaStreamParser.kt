package com.example.droidsample.gnsspro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Streams and parses NMEA 0183 sentences from [LocationManager] via [OnNmeaMessageListener] (API 24+).
 */
class NmeaStreamParser(
    private val context: Context
) {
    private val locationManager: LocationManager? by lazy {
        ContextCompat.getSystemService(context, LocationManager::class.java)
    }

    private val _streamState = MutableStateFlow<GnssStreamState<ParsedNmeaSentence>>(GnssStreamState.Idle)
    val streamState: StateFlow<GnssStreamState<ParsedNmeaSentence>> = _streamState.asStateFlow()

    /**
     * Observes incoming NMEA sentences as a cold [Flow] of [ParsedNmeaSentence].
     * Updates [streamState] with lifecycle, permission, and latest parsed sentence state.
     */
    @SuppressLint("MissingPermission")
    fun observeNmeaSentences(): Flow<ParsedNmeaSentence> = callbackFlow {
        val manager = locationManager
        if (manager == null) {
            _streamState.value = GnssStreamState.HardwareUnsupported
            close()
            return@callbackFlow
        }

        if (!hasFineLocationPermission()) {
            _streamState.value = GnssStreamState.PermissionDenied
            close()
            return@callbackFlow
        }

        val listener = OnNmeaMessageListener { message, timestamp ->
            val parsed = parseSentence(message, timestamp)
            _streamState.value = GnssStreamState.Active(parsed)
            trySend(parsed)
        }

        val registered = try {
            _streamState.value = GnssStreamState.Listening
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.addNmeaListener(ContextCompat.getMainExecutor(context), listener)
            } else {
                @Suppress("DEPRECATION")
                manager.addNmeaListener(listener, Handler(Looper.getMainLooper()))
            }
        } catch (se: SecurityException) {
            _streamState.value = GnssStreamState.PermissionDenied
            close(se)
            return@callbackFlow
        } catch (e: Exception) {
            _streamState.value = GnssStreamState.Error(e.message ?: "Failed to register NMEA listener")
            close(e)
            return@callbackFlow
        }

        if (!registered) {
            _streamState.value = GnssStreamState.HardwareUnsupported
            close()
            return@callbackFlow
        }

        awaitClose {
            runCatching { manager.removeNmeaListener(listener) }
            if (_streamState.value !is GnssStreamState.PermissionDenied &&
                _streamState.value !is GnssStreamState.HardwareUnsupported
            ) {
                _streamState.value = GnssStreamState.Idle
            }
        }
    }

    /**
     * Validates the NMEA `*XX` XOR checksum of [sentence].
     */
    fun verifyChecksum(sentence: String): Boolean {
        val trimmed = sentence.trim()
        val dollarIndex = trimmed.indexOf('$')
        val starIndex = trimmed.lastIndexOf('*')
        if (dollarIndex < 0 || starIndex <= dollarIndex + 1 || starIndex + 2 >= trimmed.length) {
            return false
        }

        val expectedHex = trimmed.substring(starIndex + 1, starIndex + 3)
        val expected = expectedHex.toIntOrNull(16) ?: return false

        var xor = 0
        for (i in (dollarIndex + 1) until starIndex) {
            xor = xor xor trimmed[i].code
        }
        return (xor and 0xFF) == expected
    }

    /**
     * Parses a raw NMEA sentence string into a [ParsedNmeaSentence].
     */
    fun parseSentence(
        rawSentence: String,
        timestampMs: Long = System.currentTimeMillis()
    ): ParsedNmeaSentence {
        val trimmed = rawSentence.trim()
        val isChecksumValid = verifyChecksum(trimmed)

        val payload = trimmed
            .substringAfter('$', missingDelimiterValue = trimmed)
            .substringBefore('*')
        val fields = payload.split(',')
        val sentenceId = fields.firstOrNull().orEmpty().uppercase()

        return when {
            sentenceId == "GPGGA" || sentenceId == "GNGGA" -> ParsedNmeaSentence(
                rawSentence = trimmed,
                timestampMs = timestampMs,
                sentenceId = sentenceId,
                type = NmeaSentenceType.GGA,
                isChecksumValid = isChecksumValid,
                gga = parseGga(fields)
            )
            sentenceId == "GPRMC" || sentenceId == "GNRMC" -> ParsedNmeaSentence(
                rawSentence = trimmed,
                timestampMs = timestampMs,
                sentenceId = sentenceId,
                type = NmeaSentenceType.RMC,
                isChecksumValid = isChecksumValid,
                rmc = parseRmc(fields)
            )
            sentenceId == "GPGSA" || sentenceId == "GNGSA" -> ParsedNmeaSentence(
                rawSentence = trimmed,
                timestampMs = timestampMs,
                sentenceId = sentenceId,
                type = NmeaSentenceType.GSA,
                isChecksumValid = isChecksumValid,
                gsa = parseGsa(fields)
            )
            else -> ParsedNmeaSentence(
                rawSentence = trimmed,
                timestampMs = timestampMs,
                sentenceId = sentenceId,
                type = NmeaSentenceType.OTHER,
                isChecksumValid = isChecksumValid
            )
        }
    }

    private fun parseGga(fields: List<String>): NmeaGgaData {
        val utcTime = fields.getOrNull(1)?.takeIf { it.isNotEmpty() }
        val lat = parseNmeaCoordinate(fields.getOrNull(2), fields.getOrNull(3))
        val lon = parseNmeaCoordinate(fields.getOrNull(4), fields.getOrNull(5))
        val fixQuality = fields.getOrNull(6)?.toIntOrNull() ?: 0
        val satCount = fields.getOrNull(7)?.toIntOrNull()
        val hdop = fields.getOrNull(8)?.toDoubleOrNull()
        val altitude = fields.getOrNull(9)?.toDoubleOrNull()
        val geoidSeparation = fields.getOrNull(11)?.toDoubleOrNull()

        return NmeaGgaData(
            utcTime = utcTime,
            latitudeDeg = lat,
            longitudeDeg = lon,
            fixQuality = fixQuality,
            satelliteCount = satCount,
            hdop = hdop,
            altitudeMeters = altitude,
            geoidSeparationMeters = geoidSeparation
        )
    }

    private fun parseRmc(fields: List<String>): NmeaRmcData {
        val utcTime = fields.getOrNull(1)?.takeIf { it.isNotEmpty() }
        val isActive = fields.getOrNull(2).equals("A", ignoreCase = true)
        val lat = parseNmeaCoordinate(fields.getOrNull(3), fields.getOrNull(4))
        val lon = parseNmeaCoordinate(fields.getOrNull(5), fields.getOrNull(6))
        val speedKnots = fields.getOrNull(7)?.toDoubleOrNull()
        val speedMps = speedKnots?.times(KNOTS_TO_METERS_PER_SECOND)
        val bearing = fields.getOrNull(8)?.toDoubleOrNull()
        val date = fields.getOrNull(9)?.takeIf { it.isNotEmpty() }

        return NmeaRmcData(
            utcTime = utcTime,
            isActive = isActive,
            latitudeDeg = lat,
            longitudeDeg = lon,
            speedKnots = speedKnots,
            speedMetersPerSecond = speedMps,
            bearingDegrees = bearing,
            date = date
        )
    }

    private fun parseGsa(fields: List<String>): NmeaGsaData {
        val mode = fields.getOrNull(1)?.takeIf { it.isNotEmpty() }
        val fixType = fields.getOrNull(2)?.toIntOrNull()
        val activePrns = (3..14).mapNotNull { index ->
            fields.getOrNull(index)?.takeIf { it.isNotBlank() }?.toIntOrNull()
        }
        val pdop = fields.getOrNull(15)?.toDoubleOrNull()
        val hdop = fields.getOrNull(16)?.toDoubleOrNull()
        val vdop = fields.getOrNull(17)?.toDoubleOrNull()

        return NmeaGsaData(
            mode = mode,
            fixType = fixType,
            activePrns = activePrns,
            pdop = pdop,
            hdop = hdop,
            vdop = vdop
        )
    }

    private fun parseNmeaCoordinate(rawValue: String?, hemisphere: String?): Double? {
        if (rawValue.isNullOrBlank() || hemisphere.isNullOrBlank()) return null
        val dotIndex = rawValue.indexOf('.')
        if (dotIndex < 3) return null

        val degDigits = dotIndex - 2
        val degrees = rawValue.substring(0, degDigits).toDoubleOrNull() ?: return null
        val minutes = rawValue.substring(degDigits).toDoubleOrNull() ?: return null
        val decimal = degrees + (minutes / 60.0)

        return when (hemisphere.uppercase()) {
            "S", "W" -> -decimal
            "N", "E" -> decimal
            else -> null
        }
    }

    private fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private companion object {
        const val KNOTS_TO_METERS_PER_SECOND = 0.514444
    }
}
