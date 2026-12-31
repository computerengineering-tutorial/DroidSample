@file:Suppress("DEPRECATION")

package com.example.droidsample.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.telephony.AccessNetworkConstants
import android.telephony.CellIdentity
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityTdscdma
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoCdma
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoTdscdma
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthCdma
import android.telephony.CellSignalStrengthGsm
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthWcdma
import android.telephony.DataFailCause
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Mobile cellular network technology type for a cell tower.
 */
enum class CellType(val displayName: String) {
    LTE("4G LTE"),
    NR("5G NR"),
    GSM("2G GSM"),
    WCDMA("3G WCDMA"),
    TDSCDMA("3G TD-SCDMA"),
    CDMA("2G/3G CDMA"),
    UNKNOWN("Unknown")
}

/**
 * Detailed radio metrics and identifiers for a detected cellular tower.
 */
data class CellTowerData(
    val cellType: CellType,
    val isRegistered: Boolean,
    val pci: Int?,                // Physical Cell Identifier
    val tac: Int?,                // Tracking Area Code (LTE/NR) or LAC (GSM/WCDMA)
    val ci: Long?,                // Cell Identity (CI for LTE, NCI for 5G, CID for GSM)
    val earfcnOrArfcn: Int?,      // Radio Frequency Channel Number
    val rsrpDbm: Int?,            // Reference Signal Received Power in dBm
    val rsrqDb: Int?,             // Reference Signal Received Quality in dB
    val rssnrDb: Int?,            // Reference Signal Signal-to-Noise Ratio in dB
    val cqi: Int?,                // Channel Quality Indicator
    val asuLevel: Int,            // Arbitrary Strength Unit
    val signalLevel: Int,         // 0 to 4
    val bandwidthKhz: Int?,       // Channel Bandwidth in kHz
    val mccMncString: String?,    // Network operator code
    val timestampMillis: Long = System.currentTimeMillis()
) {
    val displayTitle: String
        get() = "${cellType.displayName} ${if (isRegistered) "(Serving Cell)" else "(Neighbor Cell)"}"

    val rsrpFormatted: String
        get() = rsrpDbm?.let { "$it dBm" } ?: "N/A"

    val rsrqFormatted: String
        get() = rsrqDb?.let { "$it dB" } ?: "N/A"

    val rssnrFormatted: String
        get() = rssnrDb?.let { "$it dB" } ?: "N/A"

    val pciFormatted: String
        get() = pci?.takeIf { it != CellInfoScanner.UNAVAILABLE_INT }?.toString() ?: "N/A"

    val tacFormatted: String
        get() = tac?.takeIf { it != CellInfoScanner.UNAVAILABLE_INT }?.toString() ?: "N/A"

    val ciFormatted: String
        get() = ci?.takeIf { it != CellInfoScanner.UNAVAILABLE_LONG }?.toString() ?: "N/A"
}

/**
 * Output of a cellular tower inspection scan.
 */
data class CellScanResult(
    val towers: List<CellTowerData> = emptyList(),
    val hasLocationPermission: Boolean = false,
    val isLocationEnabled: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Scans nearby and serving cellular base stations / cell towers.
 * Parses 5G NR, 4G LTE, 3G WCDMA, and 2G GSM cell identities and signal parameters.
 */
@Suppress("DEPRECATION")
/**
 * Scans visible and serving cellular base stations across 5G NR, 4G LTE, 3G WCDMA, and 2G GSM.
 */
class CellInfoScanner(private val context: Context) {

    private val telephonyManager: TelephonyManager? by lazy {
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    }

    private val locationManager: LocationManager? by lazy {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    /**
     * Cellular tower scanning requires ACCESS_FINE_LOCATION on Android 10+ (API 29+).
     */
    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Checks if location service is globally enabled on the device.
     */
    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    /**
     * Queries all visible and connected cell towers via [TelephonyManager.getAllCellInfo].
     */
    @SuppressLint("MissingPermission")
    fun scanCellTowers(): CellScanResult {
        if (!hasLocationPermission()) {
            return CellScanResult(
                hasLocationPermission = false,
                isLocationEnabled = isLocationEnabled(),
                errorMessage = "ACCESS_FINE_LOCATION permission is required to scan cell towers."
            )
        }

        if (!isLocationEnabled()) {
            return CellScanResult(
                hasLocationPermission = true,
                isLocationEnabled = false,
                errorMessage = "Location services must be enabled on the device to scan cellular towers."
            )
        }

        val tm = telephonyManager ?: return CellScanResult(
            hasLocationPermission = true,
            isLocationEnabled = true,
            errorMessage = "Telephony service unavailable."
        )

        return try {
            val cellInfoList: List<CellInfo> = tm.allCellInfo ?: emptyList()
            val parsedTowers = cellInfoList.mapNotNull { parseCellInfo(it) }
                .sortedWith(compareByDescending<CellTowerData> { it.isRegistered }.thenByDescending { it.signalLevel })

            CellScanResult(
                towers = parsedTowers,
                hasLocationPermission = true,
                isLocationEnabled = true
            )
        } catch (se: SecurityException) {
            CellScanResult(
                hasLocationPermission = false,
                isLocationEnabled = isLocationEnabled(),
                errorMessage = "SecurityException accessing cell tower info: ${se.message}"
            )
        } catch (e: Exception) {
            CellScanResult(
                hasLocationPermission = true,
                isLocationEnabled = isLocationEnabled(),
                errorMessage = "Error scanning cell towers: ${e.message}"
            )
        }
    }

    private fun parseCellInfo(info: CellInfo): CellTowerData? {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info is CellInfoNr -> parseCellInfoNr(info)
            info is CellInfoLte -> parseCellInfoLte(info)
            info is CellInfoWcdma -> parseCellInfoWcdma(info)
            info is CellInfoGsm -> parseCellInfoGsm(info)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info is CellInfoTdscdma -> parseCellInfoTdscdma(info)
            info is CellInfoCdma -> parseCellInfoCdma(info)
            else -> null
        }
    }

    private fun parseCellInfoLte(info: CellInfoLte): CellTowerData {
        val identity: CellIdentityLte = info.cellIdentity
        val strength: CellSignalStrengthLte = info.cellSignalStrength

        val pci = sanitizeInt(identity.pci)
        val tac = sanitizeInt(identity.tac)
        val ci = sanitizeLong(identity.ci.toLong())
        val earfcn = sanitizeInt(identity.earfcn)
        val bw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) sanitizeInt(identity.bandwidth) else null
        val mccMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val mcc = identity.mccString
            val mnc = identity.mncString
            if (mcc != null && mnc != null) "$mcc-$mnc" else null
        } else {
            // [LEGACY - API 28] minSdk 24 fallback for CellIdentityLte.mcc/mnc. Modern equivalent: mccString/mncString [28+].
            @Suppress("DEPRECATION")
            if (identity.mcc > 0) "${identity.mcc}-${identity.mnc}" else null
        }

        val rsrp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) sanitizeInt(strength.rsrp) else null
        val rsrq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) sanitizeInt(strength.rsrq) else null
        val rssnr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) sanitizeInt(strength.rssnr) else null
        val cqi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) sanitizeInt(strength.cqi) else null

        return CellTowerData(
            cellType = CellType.LTE,
            isRegistered = info.isRegistered,
            pci = pci,
            tac = tac,
            ci = ci,
            earfcnOrArfcn = earfcn,
            rsrpDbm = rsrp ?: sanitizeInt(strength.dbm),
            rsrqDb = rsrq,
            rssnrDb = rssnr,
            cqi = cqi,
            asuLevel = strength.asuLevel,
            signalLevel = strength.level,
            bandwidthKhz = bw,
            mccMncString = mccMnc
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("NewApi")
    private fun parseCellInfoNr(info: CellInfoNr): CellTowerData {
        val identity = info.cellIdentity as? CellIdentityNr
        val strength = info.cellSignalStrength as? CellSignalStrengthNr

        val pci = identity?.let { sanitizeInt(it.pci) }
        val tac = identity?.let { sanitizeInt(it.tac) }
        val nci = identity?.let { sanitizeLong(it.nci) }
        val nrarfcn = identity?.let { sanitizeInt(it.nrarfcn) }
        val mccMnc = identity?.let { id ->
            val mcc = id.mccString
            val mnc = id.mncString
            if (mcc != null && mnc != null) "$mcc-$mnc" else null
        }

        val ssRsrp = strength?.let { sanitizeInt(it.ssRsrp) }
        val ssRsrq = strength?.let { sanitizeInt(it.ssRsrq) }
        val ssSinr = strength?.let { sanitizeInt(it.ssSinr) }
        val level = strength?.level ?: 0
        val asu = strength?.asuLevel ?: 0
        val dbm = strength?.let { sanitizeInt(it.dbm) }

        return CellTowerData(
            cellType = CellType.NR,
            isRegistered = info.isRegistered,
            pci = pci,
            tac = tac,
            ci = nci,
            earfcnOrArfcn = nrarfcn,
            rsrpDbm = ssRsrp ?: dbm,
            rsrqDb = ssRsrq,
            rssnrDb = ssSinr,
            cqi = null,
            asuLevel = asu,
            signalLevel = level,
            bandwidthKhz = null,
            mccMncString = mccMnc
        )
    }

    private fun parseCellInfoWcdma(info: CellInfoWcdma): CellTowerData {
        val identity: CellIdentityWcdma = info.cellIdentity
        val strength: CellSignalStrengthWcdma = info.cellSignalStrength

        val psc = sanitizeInt(identity.psc)
        val lac = sanitizeInt(identity.lac)
        val cid = sanitizeLong(identity.cid.toLong())
        val uarfcn = sanitizeInt(identity.uarfcn)
        val mccMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val mcc = identity.mccString
            val mnc = identity.mncString
            if (mcc != null && mnc != null) "$mcc-$mnc" else null
        } else {
            // [LEGACY - API 28] minSdk 24 fallback for CellIdentityWcdma.mcc/mnc. Modern equivalent: mccString/mncString [28+].
            @Suppress("DEPRECATION")
            if (identity.mcc > 0) "${identity.mcc}-${identity.mnc}" else null
        }

        return CellTowerData(
            cellType = CellType.WCDMA,
            isRegistered = info.isRegistered,
            pci = psc,
            tac = lac,
            ci = cid,
            earfcnOrArfcn = uarfcn,
            rsrpDbm = sanitizeInt(strength.dbm),
            rsrqDb = null,
            rssnrDb = null,
            cqi = null,
            asuLevel = strength.asuLevel,
            signalLevel = strength.level,
            bandwidthKhz = null,
            mccMncString = mccMnc
        )
    }

    private fun parseCellInfoGsm(info: CellInfoGsm): CellTowerData {
        val identity: CellIdentityGsm = info.cellIdentity
        val strength: CellSignalStrengthGsm = info.cellSignalStrength

        val bsic = sanitizeInt(identity.bsic)
        val lac = sanitizeInt(identity.lac)
        val cid = sanitizeLong(identity.cid.toLong())
        val arfcn = sanitizeInt(identity.arfcn)
        val mccMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val mcc = identity.mccString
            val mnc = identity.mncString
            if (mcc != null && mnc != null) "$mcc-$mnc" else null
        } else {
            // [LEGACY - API 28] minSdk 24 fallback for CellIdentityGsm.mcc/mnc. Modern equivalent: mccString/mncString [28+].
            @Suppress("DEPRECATION")
            if (identity.mcc > 0) "${identity.mcc}-${identity.mnc}" else null
        }

        return CellTowerData(
            cellType = CellType.GSM,
            isRegistered = info.isRegistered,
            pci = bsic,
            tac = lac,
            ci = cid,
            earfcnOrArfcn = arfcn,
            rsrpDbm = sanitizeInt(strength.dbm),
            rsrqDb = null,
            rssnrDb = null,
            cqi = null,
            asuLevel = strength.asuLevel,
            signalLevel = strength.level,
            bandwidthKhz = null,
            mccMncString = mccMnc
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("NewApi")
    private fun parseCellInfoTdscdma(info: CellInfoTdscdma): CellTowerData {
        val identity = info.cellIdentity
        val strength = info.cellSignalStrength

        val cpid = sanitizeInt(identity.cpid)
        val lac = sanitizeInt(identity.lac)
        val cid = sanitizeLong(identity.cid.toLong())
        val uarfcn = sanitizeInt(identity.uarfcn)
        val mccMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val mcc = identity.mccString
            val mnc = identity.mncString
            if (mcc != null && mnc != null) "$mcc-$mnc" else null
        } else null

        return CellTowerData(
            cellType = CellType.TDSCDMA,
            isRegistered = info.isRegistered,
            pci = cpid,
            tac = lac,
            ci = cid,
            earfcnOrArfcn = uarfcn,
            rsrpDbm = sanitizeInt(strength.dbm),
            rsrqDb = null,
            rssnrDb = null,
            cqi = null,
            asuLevel = strength.asuLevel,
            signalLevel = strength.level,
            bandwidthKhz = null,
            mccMncString = mccMnc
        )
    }

    private fun parseCellInfoCdma(info: CellInfoCdma): CellTowerData {
        // [LEGACY - API 36] CellInfoCdma/CellIdentityCdma (6 calls below) deprecated above targetSdk 34. Modern equivalent: none (CDMA sunset).
        val identity = info.cellIdentity
        val strength = info.cellSignalStrength

        val basestationId = sanitizeInt(identity.basestationId)
        val networkId = sanitizeInt(identity.networkId)
        val systemId = sanitizeLong(identity.systemId.toLong())

        return CellTowerData(
            cellType = CellType.CDMA,
            isRegistered = info.isRegistered,
            pci = basestationId,
            tac = networkId,
            ci = systemId,
            earfcnOrArfcn = null,
            rsrpDbm = sanitizeInt(strength.dbm),
            rsrqDb = null,
            rssnrDb = null,
            cqi = null,
            asuLevel = strength.asuLevel,
            signalLevel = strength.level,
            bandwidthKhz = null,
            mccMncString = null
        )
    }

    /**
     * Subclass exposing the protected [ServiceState.copyFrom] method for diagnostics.
     */
    private class DiagnosticServiceState : ServiceState() {
        fun copyStateFrom(other: ServiceState) {
            copyFrom(other)
        }
    }

    /**
     * Exercises [ServiceState] constructors, setters, [ServiceState.copyFrom], constants,
     * and API 28+/30+ getters (`getCdmaNetworkId`, `getCdmaSystemId`, `getCellBandwidths`, `isSearching`).
     */
    fun inspectServiceStateApis(source: ServiceState? = null): String {
        val primary = ServiceState()
        primary.setState(ServiceState.STATE_IN_SERVICE)
        primary.setRoaming(false)
        primary.setIsManualSelection(false)
        primary.setOperatorName("DroidSample Long", "Droid", "310260")

        val copiedByCtor = ServiceState(primary)
        val copiedByMethod = DiagnosticServiceState().apply {
            copyStateFrom(source ?: copiedByCtor)
        }

        val scratch = ServiceState()
        scratch.setStateOutOfService()
        val oosState = scratch.state
        scratch.setStateOff()
        val offState = scratch.state

        val stateConstants = listOf(
            "IN_SERVICE=${ServiceState.STATE_IN_SERVICE}",
            "OUT_OF_SERVICE=${ServiceState.STATE_OUT_OF_SERVICE}",
            "EMERGENCY_ONLY=${ServiceState.STATE_EMERGENCY_ONLY}",
            "POWER_OFF=${ServiceState.STATE_POWER_OFF}"
        ).joinToString(", ")

        val api28Part = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val duplexConstants = "FDD=${ServiceState.DUPLEX_MODE_FDD}, TDD=${ServiceState.DUPLEX_MODE_TDD}, " +
                "UNKNOWN=${ServiceState.DUPLEX_MODE_UNKNOWN}, UNKNOWN_ID=${ServiceState.UNKNOWN_ID}"
            val cdmaNetId = copiedByMethod.cdmaNetworkId
            val cdmaSysId = copiedByMethod.cdmaSystemId
            val bandwidths = copiedByMethod.cellBandwidths.contentToString()
            "cdmaNetId=$cdmaNetId, cdmaSysId=$cdmaSysId, bandwidths=$bandwidths, [$duplexConstants]"
        } else {
            "API 28+ getters unavailable"
        }

        val searchingPart = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "isSearching=${copiedByMethod.isSearching}"
        } else {
            "isSearching=N/A"
        }

        return "ServiceState(primary=${primary.state}, oos=$oosState, off=$offState, " +
            "$searchingPart, $api28Part, constants=[$stateConstants])"
    }

    /**
     * Inspects extended [CellInfo] metadata (`getCellConnectionStatus`, `CONNECTION_*`,
     * `getCellSignalStrength`, `getTimestampMillis`, `UNAVAILABLE`/`UNAVAILABLE_LONG`).
     */
    fun inspectCellInfoDetails(info: CellInfo): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val statusLabel = when (info.cellConnectionStatus) {
                CellInfo.CONNECTION_NONE -> "CONNECTION_NONE"
                CellInfo.CONNECTION_PRIMARY_SERVING -> "CONNECTION_PRIMARY_SERVING"
                CellInfo.CONNECTION_SECONDARY_SERVING -> "CONNECTION_SECONDARY_SERVING"
                CellInfo.CONNECTION_UNKNOWN -> "CONNECTION_UNKNOWN"
                else -> "STATUS_${info.cellConnectionStatus}"
            }
            parts.add("conn=$statusLabel")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            parts.add("unavailable=${CellInfo.UNAVAILABLE}, unavailableLong=${CellInfo.UNAVAILABLE_LONG}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            parts.add("tsMillis=${info.timestampMillis}, signalDbm=${info.cellSignalStrength.dbm}")
        }
        return "CellInfoDetails(${parts.joinToString(", ")})"
    }

    /**
     * Inspects extended [CellIdentityLte] getters (`getMobileNetworkOperator`, `getAdditionalPlmns`, `getBands`).
     */
    fun inspectCellIdentityLteDetails(identity: CellIdentityLte): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            parts.add("mno=${identity.mobileNetworkOperator}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            parts.add("additionalPlmns=${identity.additionalPlmns}")
            parts.add("bands=${identity.bands.contentToString()}")
        }
        return "CellIdentityLteDetails(${parts.joinToString(", ")})"
    }

    /**
     * Inspects extended [CellSignalStrengthGsm] getters (`getTimingAdvance`, `getBitErrorRate`, `getRssi`).
     */
    fun inspectCellSignalStrengthGsmDetails(gsm: CellSignalStrengthGsm): Map<String, Any?> {
        val timingAdvance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            sanitizeInt(gsm.timingAdvance)
        } else null
        val bitErrorRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            sanitizeInt(gsm.bitErrorRate)
        } else null
        val rssi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            sanitizeInt(gsm.rssi)
        } else null
        return mapOf(
            "timingAdvance" to timingAdvance,
            "bitErrorRate" to bitErrorRate,
            "rssi" to rssi
        )
    }

    /**
     * Inspects extended [CellSignalStrengthLte] getters (`getTimingAdvance`, `getRssi`, `getCqiTableIndex`).
     */
    fun inspectCellSignalStrengthLteDetails(strength: CellSignalStrengthLte): String {
        val parts = mutableListOf("ta=${strength.timingAdvance}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            parts.add("rssi=${strength.rssi}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            parts.add("cqiTableIndex=${strength.cqiTableIndex}")
        }
        return "CellSignalStrengthLteDetails(${parts.joinToString(", ")})"
    }

    /**
     * Inspects extended [CellSignalStrengthCdma] getters (`getCdmaDbm`, `getCdmaEcio`,
     * `getCdmaLevel`, `getEvdoEcio`, `getEvdoLevel`, `getEvdoSnr`).
     */
    fun inspectCellSignalStrengthCdmaDetails(strength: CellSignalStrengthCdma): String {
        return "CellSignalStrengthCdmaDetails(" +
            "cdmaDbm=${strength.cdmaDbm}, " +
            "cdmaEcio=${strength.cdmaEcio}, " +
            "cdmaLevel=${strength.cdmaLevel}, " +
            "evdoEcio=${strength.evdoEcio}, " +
            "evdoLevel=${strength.evdoLevel}, " +
            "evdoSnr=${strength.evdoSnr})"
    }

    /**
     * Inspects base [CellIdentity] metadata (`getOperatorAlphaShort`, API 28+).
     */
    fun inspectCellIdentityDetails(identity: CellIdentity): String {
        val alphaShort = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            identity.operatorAlphaShort
        } else {
            null
        }
        return "CellIdentityDetails(operatorAlphaShort=$alphaShort)"
    }

    /**
     * Inspects extended [CellIdentityGsm] getters (`getMobileNetworkOperator` API 28+, `getAdditionalPlmns` API 30+).
     */
    fun inspectCellIdentityGsmDetails(identity: CellIdentityGsm): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            parts.add("mno=${identity.mobileNetworkOperator}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            parts.add("additionalPlmns=${identity.additionalPlmns}")
        }
        return "CellIdentityGsmDetails(${parts.joinToString(", ")})"
    }

    /**
     * Inspects extended [CellIdentityNr] getters (`getAdditionalPlmns` API 30+, `getBands` API 30+).
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun inspectCellIdentityNrDetails(identity: CellIdentityNr): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            parts.add("additionalPlmns=${identity.additionalPlmns}")
            parts.add("bands=${identity.bands.contentToString()}")
        }
        return "CellIdentityNrDetails(${parts.joinToString(", ")})"
    }

    /**
     * Inspects extended [CellIdentityTdscdma] getters (`getMobileNetworkOperator` API 29+, `getAdditionalPlmns` API 30+).
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun inspectCellIdentityTdscdmaDetails(identity: CellIdentityTdscdma): String {
        val parts = mutableListOf("mno=${identity.mobileNetworkOperator}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            parts.add("additionalPlmns=${identity.additionalPlmns}")
        }
        return "CellIdentityTdscdmaDetails(${parts.joinToString(", ")})"
    }

    /**
     * Inspects extended [CellIdentityWcdma] getters (`getMobileNetworkOperator` API 28+, `getAdditionalPlmns` API 30+).
     */
    fun inspectCellIdentityWcdmaDetails(identity: CellIdentityWcdma): String {
        val parts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            parts.add("mno=${identity.mobileNetworkOperator}")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            parts.add("additionalPlmns=${identity.additionalPlmns}")
        }
        return "CellIdentityWcdmaDetails(${parts.joinToString(", ")})"
    }

    /**
     * Inspects extended [CellSignalStrengthNr] timing advance (`getTimingAdvanceMicros`, API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun inspectCellSignalStrengthNrDetails(strength: CellSignalStrengthNr): String {
        val taMicros = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            sanitizeInt(strength.timingAdvanceMicros)
        } else {
            null
        }
        return "CellSignalStrengthNrDetails(timingAdvanceMicros=$taMicros)"
    }

    /**
     * Inspects extended [CellSignalStrengthWcdma] Ec/No (`getEcNo`, API 30+).
     */
    fun inspectCellSignalStrengthWcdmaDetails(strength: CellSignalStrengthWcdma): String {
        val ecNo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            sanitizeInt(strength.ecNo)
        } else {
            null
        }
        return "CellSignalStrengthWcdmaDetails(ecNo=$ecNo)"
    }

    /**
     * Inspects [SignalStrength] copy constructor (API 31+) and typed [SignalStrength.getCellSignalStrengths] (API 29+).
     */
    fun inspectSignalStrengthDetails(signalStrength: SignalStrength): String {
        val parts = mutableListOf<String>()
        val target = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SignalStrength(signalStrength).also {
                parts.add("copied=true")
            }
        } else {
            signalStrength
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val lteCount = try {
                target.getCellSignalStrengths(CellSignalStrengthLte::class.java).size
            } catch (_: Throwable) {
                -1
            }
            parts.add("lteStrengthCount=$lteCount")
        }
        return "SignalStrengthDetails(${parts.joinToString(", ")})"
    }

    /**
     * Snapshot map of [AccessNetworkConstants.AccessNetworkType] constants (API 28+).
     */
    fun accessNetworkTypeConstants(): Map<String, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyMap()
        return mapOf(
            "UNKNOWN" to AccessNetworkConstants.AccessNetworkType.UNKNOWN,
            "GERAN" to AccessNetworkConstants.AccessNetworkType.GERAN,
            "UTRAN" to AccessNetworkConstants.AccessNetworkType.UTRAN,
            "EUTRAN" to AccessNetworkConstants.AccessNetworkType.EUTRAN,
            "CDMA2000" to AccessNetworkConstants.AccessNetworkType.CDMA2000,
            "IWLAN" to AccessNetworkConstants.AccessNetworkType.IWLAN,
            "NGRAN" to AccessNetworkConstants.AccessNetworkType.NGRAN
        )
    }

    /**
     * Snapshot map of [AccessNetworkConstants.EutranBand] constants (API 28+).
     */
    fun eutranBandConstants(): Map<String, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyMap()
        return mapOf(
            "BAND_1" to AccessNetworkConstants.EutranBand.BAND_1,
            "BAND_2" to AccessNetworkConstants.EutranBand.BAND_2,
            "BAND_3" to AccessNetworkConstants.EutranBand.BAND_3,
            "BAND_4" to AccessNetworkConstants.EutranBand.BAND_4,
            "BAND_5" to AccessNetworkConstants.EutranBand.BAND_5,
            "BAND_7" to AccessNetworkConstants.EutranBand.BAND_7,
            "BAND_8" to AccessNetworkConstants.EutranBand.BAND_8,
            "BAND_12" to AccessNetworkConstants.EutranBand.BAND_12,
            "BAND_13" to AccessNetworkConstants.EutranBand.BAND_13,
            "BAND_14" to AccessNetworkConstants.EutranBand.BAND_14,
            "BAND_17" to AccessNetworkConstants.EutranBand.BAND_17,
            "BAND_20" to AccessNetworkConstants.EutranBand.BAND_20,
            "BAND_25" to AccessNetworkConstants.EutranBand.BAND_25,
            "BAND_26" to AccessNetworkConstants.EutranBand.BAND_26,
            "BAND_28" to AccessNetworkConstants.EutranBand.BAND_28,
            "BAND_30" to AccessNetworkConstants.EutranBand.BAND_30,
            "BAND_38" to AccessNetworkConstants.EutranBand.BAND_38,
            "BAND_40" to AccessNetworkConstants.EutranBand.BAND_40,
            "BAND_41" to AccessNetworkConstants.EutranBand.BAND_41,
            "BAND_42" to AccessNetworkConstants.EutranBand.BAND_42,
            "BAND_48" to AccessNetworkConstants.EutranBand.BAND_48,
            "BAND_66" to AccessNetworkConstants.EutranBand.BAND_66,
            "BAND_71" to AccessNetworkConstants.EutranBand.BAND_71
        )
    }

    /**
     * Snapshot map of [AccessNetworkConstants.GeranBand] constants (API 28+).
     */
    fun geranBandConstants(): Map<String, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyMap()
        return mapOf(
            "BAND_T380" to AccessNetworkConstants.GeranBand.BAND_T380,
            "BAND_T410" to AccessNetworkConstants.GeranBand.BAND_T410,
            "BAND_450" to AccessNetworkConstants.GeranBand.BAND_450,
            "BAND_480" to AccessNetworkConstants.GeranBand.BAND_480,
            "BAND_710" to AccessNetworkConstants.GeranBand.BAND_710,
            "BAND_750" to AccessNetworkConstants.GeranBand.BAND_750,
            "BAND_T810" to AccessNetworkConstants.GeranBand.BAND_T810,
            "BAND_850" to AccessNetworkConstants.GeranBand.BAND_850,
            "BAND_P900" to AccessNetworkConstants.GeranBand.BAND_P900,
            "BAND_E900" to AccessNetworkConstants.GeranBand.BAND_E900,
            "BAND_R900" to AccessNetworkConstants.GeranBand.BAND_R900,
            "BAND_DCS1800" to AccessNetworkConstants.GeranBand.BAND_DCS1800,
            "BAND_PCS1900" to AccessNetworkConstants.GeranBand.BAND_PCS1900,
            "BAND_ER900" to AccessNetworkConstants.GeranBand.BAND_ER900
        )
    }

    /**
     * Snapshot map of [AccessNetworkConstants.UtranBand] constants (API 28+).
     */
    fun utranBandConstants(): Map<String, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyMap()
        return mapOf(
            "BAND_1" to AccessNetworkConstants.UtranBand.BAND_1,
            "BAND_2" to AccessNetworkConstants.UtranBand.BAND_2,
            "BAND_3" to AccessNetworkConstants.UtranBand.BAND_3,
            "BAND_4" to AccessNetworkConstants.UtranBand.BAND_4,
            "BAND_5" to AccessNetworkConstants.UtranBand.BAND_5,
            "BAND_6" to AccessNetworkConstants.UtranBand.BAND_6,
            "BAND_7" to AccessNetworkConstants.UtranBand.BAND_7,
            "BAND_8" to AccessNetworkConstants.UtranBand.BAND_8,
            "BAND_9" to AccessNetworkConstants.UtranBand.BAND_9,
            "BAND_10" to AccessNetworkConstants.UtranBand.BAND_10,
            "BAND_11" to AccessNetworkConstants.UtranBand.BAND_11,
            "BAND_12" to AccessNetworkConstants.UtranBand.BAND_12,
            "BAND_13" to AccessNetworkConstants.UtranBand.BAND_13,
            "BAND_14" to AccessNetworkConstants.UtranBand.BAND_14,
            "BAND_19" to AccessNetworkConstants.UtranBand.BAND_19,
            "BAND_20" to AccessNetworkConstants.UtranBand.BAND_20,
            "BAND_21" to AccessNetworkConstants.UtranBand.BAND_21,
            "BAND_22" to AccessNetworkConstants.UtranBand.BAND_22,
            "BAND_25" to AccessNetworkConstants.UtranBand.BAND_25,
            "BAND_26" to AccessNetworkConstants.UtranBand.BAND_26
        )
    }

    /**
     * Snapshot map of [AccessNetworkConstants.NgranBands] constants (API 30+).
     */
    fun ngranBandConstants(): Map<String, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyMap()
        return mapOf(
            "BAND_1" to AccessNetworkConstants.NgranBands.BAND_1,
            "BAND_2" to AccessNetworkConstants.NgranBands.BAND_2,
            "BAND_3" to AccessNetworkConstants.NgranBands.BAND_3,
            "BAND_5" to AccessNetworkConstants.NgranBands.BAND_5,
            "BAND_7" to AccessNetworkConstants.NgranBands.BAND_7,
            "BAND_8" to AccessNetworkConstants.NgranBands.BAND_8,
            "BAND_12" to AccessNetworkConstants.NgranBands.BAND_12,
            "BAND_14" to AccessNetworkConstants.NgranBands.BAND_14,
            "BAND_20" to AccessNetworkConstants.NgranBands.BAND_20,
            "BAND_25" to AccessNetworkConstants.NgranBands.BAND_25,
            "BAND_28" to AccessNetworkConstants.NgranBands.BAND_28,
            "BAND_38" to AccessNetworkConstants.NgranBands.BAND_38,
            "BAND_40" to AccessNetworkConstants.NgranBands.BAND_40,
            "BAND_41" to AccessNetworkConstants.NgranBands.BAND_41,
            "BAND_48" to AccessNetworkConstants.NgranBands.BAND_48,
            "BAND_66" to AccessNetworkConstants.NgranBands.BAND_66,
            "BAND_70" to AccessNetworkConstants.NgranBands.BAND_70,
            "BAND_71" to AccessNetworkConstants.NgranBands.BAND_71,
            "BAND_77" to AccessNetworkConstants.NgranBands.BAND_77,
            "BAND_78" to AccessNetworkConstants.NgranBands.BAND_78,
            "BAND_79" to AccessNetworkConstants.NgranBands.BAND_79,
            "BAND_257" to AccessNetworkConstants.NgranBands.BAND_257,
            "BAND_258" to AccessNetworkConstants.NgranBands.BAND_258,
            "BAND_260" to AccessNetworkConstants.NgranBands.BAND_260,
            "BAND_261" to AccessNetworkConstants.NgranBands.BAND_261
        )
    }

    /**
     * Snapshot map of key [DataFailCause] constants (API 30+).
     */
    fun dataFailCauseConstants(): Map<String, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyMap()
        return mapOf(
            "NONE" to DataFailCause.NONE,
            "OPERATOR_BARRED" to DataFailCause.OPERATOR_BARRED,
            "INSUFFICIENT_RESOURCES" to DataFailCause.INSUFFICIENT_RESOURCES,
            "MISSING_UNKNOWN_APN" to DataFailCause.MISSING_UNKNOWN_APN,
            "UNKNOWN_PDP_ADDRESS_TYPE" to DataFailCause.UNKNOWN_PDP_ADDRESS_TYPE,
            "USER_AUTHENTICATION" to DataFailCause.USER_AUTHENTICATION,
            "SERVICE_OPTION_NOT_SUPPORTED" to DataFailCause.SERVICE_OPTION_NOT_SUPPORTED,
            "SERVICE_OPTION_NOT_SUBSCRIBED" to DataFailCause.SERVICE_OPTION_NOT_SUBSCRIBED,
            "SERVICE_OPTION_OUT_OF_ORDER" to DataFailCause.SERVICE_OPTION_OUT_OF_ORDER,
            "NETWORK_FAILURE" to DataFailCause.NETWORK_FAILURE,
            "SIGNAL_LOST" to DataFailCause.SIGNAL_LOST,
            "REGISTRATION_FAIL" to DataFailCause.REGISTRATION_FAIL,
            "SLICE_REJECTED" to DataFailCause.SLICE_REJECTED,
            "SIM_CARD_CHANGED" to DataFailCause.SIM_CARD_CHANGED,
            "THERMAL_MITIGATION" to DataFailCause.THERMAL_MITIGATION,
            "UNKNOWN" to DataFailCause.UNKNOWN
        )
    }

    companion object {
        const val UNAVAILABLE_INT: Int = Int.MAX_VALUE
        const val UNAVAILABLE_LONG: Long = Long.MAX_VALUE

        fun sanitizeInt(value: Int): Int? {
            return if (value == UNAVAILABLE_INT || value == -1 || value == CellInfo.UNAVAILABLE) null else value
        }

        fun sanitizeLong(value: Long): Long? {
            return if (value == UNAVAILABLE_LONG || value == -1L || value == CellInfo.UNAVAILABLE_LONG) null else value
        }
    }
}
