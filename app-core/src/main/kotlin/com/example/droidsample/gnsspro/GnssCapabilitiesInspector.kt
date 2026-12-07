package com.example.droidsample.gnsspro

import android.content.Context
import android.location.GnssAntennaInfo
import android.location.GnssCapabilities
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Inspects GNSS hardware capabilities, chipset metadata, and antenna calibration details
 * exposed by [LocationManager].
 */
class GnssCapabilitiesInspector(
    private val context: Context
) {
    private val locationManager: LocationManager? by lazy {
        ContextCompat.getSystemService(context, LocationManager::class.java)
    }

    /**
     * Queries [LocationManager] for GNSS capabilities and hardware metadata across API levels.
     */
    fun inspectCapabilities(): Result<GnssHardwareCapabilities> {
        val manager = locationManager
            ?: return Result.failure(IllegalStateException("LocationManager service is unavailable"))

        return runCatching {
            val modelName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.gnssHardwareModelName?.takeIf { it.isNotBlank() }
            } else {
                null
            }

            val hardwareYear = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.gnssYearOfHardware.takeIf { it > 0 }
            } else {
                null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                readCapabilitiesApi30(manager.gnssCapabilities, modelName, hardwareYear)
            } else {
                GnssHardwareCapabilities(
                    isAvailable = manager.allProviders.contains(LocationManager.GPS_PROVIDER),
                    hardwareModelName = modelName,
                    hardwareYear = hardwareYear
                )
            }
        }
    }

    /**
     * Queries [LocationManager.getGnssAntennaInfos] (API 30+) and maps each entry to [AntennaSummary].
     * Returns an empty list on devices below API 30 or when antenna info is unsupported.
     */
    fun inspectAntennaInfos(): Result<List<AntennaSummary>> {
        val manager = locationManager
            ?: return Result.failure(IllegalStateException("LocationManager service is unavailable"))

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.success(emptyList())
        }

        return runCatching {
            readAntennaInfosApi30(manager)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readCapabilitiesApi30(
        capabilities: GnssCapabilities,
        modelName: String?,
        hardwareYear: Int?
    ): GnssHardwareCapabilities {
        val hasAntennaInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            capabilities.hasAntennaInfo()
        } else {
            @Suppress("DEPRECATION")
            capabilities.hasGnssAntennaInfo()
        }

        val hasPowerTotal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            capabilities.hasPowerTotal()
        } else {
            false
        }

        val hasSingleShotFix = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            capabilities.hasSingleShotFix()
        } else {
            false
        }

        val hasGeofencing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            capabilities.hasGeofencing()
        } else {
            false
        }

        val hasLowPowerMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            capabilities.hasLowPowerMode()
        } else {
            false
        }

        val signalTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            readSignalTypesApi34(capabilities)
        } else {
            emptyList()
        }

        return GnssHardwareCapabilities(
            isAvailable = true,
            hardwareModelName = modelName,
            hardwareYear = hardwareYear,
            hasMeasurements = capabilities.hasMeasurements(),
            hasNavigationMessages = capabilities.hasNavigationMessages(),
            hasAntennaInfo = hasAntennaInfo,
            hasPowerTotal = hasPowerTotal,
            hasSingleShotFix = hasSingleShotFix,
            hasGeofencing = hasGeofencing,
            hasLowPowerMode = hasLowPowerMode,
            supportedSignalTypes = signalTypes
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun readSignalTypesApi34(capabilities: GnssCapabilities): List<GnssSignalTypeSummary> {
        return capabilities.gnssSignalTypes.map { signalType ->
            GnssSignalTypeSummary(
                constellation = mapConstellation(signalType.constellationType),
                carrierFrequencyHz = signalType.carrierFrequencyHz,
                codeType = signalType.codeType
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readAntennaInfosApi30(manager: LocationManager): List<AntennaSummary> {
        val infos = manager.gnssAntennaInfos ?: return emptyList()
        return infos.map { it.toSummary() }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun GnssAntennaInfo.toSummary(): AntennaSummary {
        val offset = phaseCenterOffset
        val pcv = phaseCenterVariationCorrections
        val pcvGrid = pcv?.correctionsArray
        val meanPcv = pcvGrid?.let { computeMeanCorrection(it) }
        val gain = signalGainCorrections
        val gainGrid = gain?.correctionsArray
        val meanGain = gainGrid?.let { computeMeanCorrection(it) }

        return AntennaSummary(
            carrierFrequencyMHz = carrierFrequencyMHz,
            phaseCenterOffsetXMm = offset.xOffsetMm,
            phaseCenterOffsetXUncertaintyMm = offset.xOffsetUncertaintyMm,
            phaseCenterOffsetYMm = offset.yOffsetMm,
            phaseCenterOffsetYUncertaintyMm = offset.yOffsetUncertaintyMm,
            phaseCenterOffsetZMm = offset.zOffsetMm,
            phaseCenterOffsetZUncertaintyMm = offset.zOffsetUncertaintyMm,
            hasPhaseCenterVariationCorrections = pcv != null,
            phaseCenterVariationDeltaThetaDeg = pcv?.deltaTheta,
            phaseCenterVariationDeltaPhiDeg = pcv?.deltaPhi,
            phaseCenterVariationMeanCorrectionMm = meanPcv,
            phaseCenterVariationGridRows = pcvGrid?.size,
            phaseCenterVariationGridCols = pcvGrid?.firstOrNull()?.size,
            hasSignalGainCorrections = gain != null,
            signalGainDeltaThetaDeg = gain?.deltaTheta,
            signalGainDeltaPhiDeg = gain?.deltaPhi,
            signalGainGridRows = gainGrid?.size,
            signalGainGridCols = gainGrid?.firstOrNull()?.size,
            signalGainMeanDb = meanGain
        )
    }

    private fun computeMeanCorrection(grid: Array<DoubleArray>): Double? {
        var sum = 0.0
        var count = 0
        for (row in grid) {
            for (value in row) {
                sum += value
                count++
            }
        }
        return if (count > 0) sum / count else null
    }

    private fun mapConstellation(constellationType: Int): GnssConstellation = when (constellationType) {
        GnssStatus.CONSTELLATION_GPS -> GnssConstellation.GPS
        GnssStatus.CONSTELLATION_SBAS -> GnssConstellation.SBAS
        GnssStatus.CONSTELLATION_GLONASS -> GnssConstellation.GLONASS
        GnssStatus.CONSTELLATION_QZSS -> GnssConstellation.QZSS
        GnssStatus.CONSTELLATION_BEIDOU -> GnssConstellation.BEIDOU
        GnssStatus.CONSTELLATION_GALILEO -> GnssConstellation.GALILEO
        GnssStatus.CONSTELLATION_IRNSS -> GnssConstellation.IRNSS
        else -> GnssConstellation.UNKNOWN
    }
}
