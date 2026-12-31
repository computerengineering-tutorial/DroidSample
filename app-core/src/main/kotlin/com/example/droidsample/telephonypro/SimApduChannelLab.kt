package com.example.droidsample.telephonypro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.AccessNetworkConstants
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.IccOpenLogicalChannelResponse
import android.telephony.NetworkScanRequest
import android.telephony.RadioAccessSpecifier
import android.telephony.TelephonyManager
import android.telephony.TelephonyScanManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Provides safe, coroutine- and Flow-friendly wrappers around SIM APDU logical channels,
 * USSD requests (API 26+), and cellular network scans (API 28+).
 */
class SimApduChannelLab(private val context: Context) {

    private val telephonyManager: TelephonyManager? =
        context.getSystemService(TelephonyManager::class.java)

    /**
     * Opens a logical channel to the UICC/SIM application identified by [aid].
     * Requires carrier privileges or MODIFY_PHONE_STATE on modern Android.
     */
    suspend fun openLogicalChannel(
        aid: String,
        p2: Int = 0
    ): Result<SimLogicalChannelOpenResult> = withContext(Dispatchers.IO) {
        val tm = telephonyManager
            ?: return@withContext Result.failure(IllegalStateException("TelephonyManager unavailable."))

        try {
            val response: IccOpenLogicalChannelResponse? =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    tm.iccOpenLogicalChannel(aid, p2)
                } else {
                    @Suppress("DEPRECATION")
                    tm.iccOpenLogicalChannel(aid)
                }

            if (response == null) {
                return@withContext Result.failure(
                    IllegalStateException("iccOpenLogicalChannel returned null.")
                )
            }

            if (response.status != IccOpenLogicalChannelResponse.STATUS_NO_ERROR) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "Failed to open logical channel (status=${response.status})."
                    )
                )
            }

            Result.success(
                SimLogicalChannelOpenResult(
                    channelId = response.channel,
                    status = response.status,
                    selectResponseHex = response.selectResponse?.toHexString()
                )
            )
        } catch (se: SecurityException) {
            Result.failure(se)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Transmits an APDU command on an open SIM logical [channelId].
     */
    suspend fun transmitApdu(
        channelId: Int,
        cla: Int,
        instruction: Int,
        p1: Int,
        p2: Int,
        p3: Int,
        dataHex: String = ""
    ): Result<SimApduResult> = withContext(Dispatchers.IO) {
        val tm = telephonyManager
            ?: return@withContext Result.failure(IllegalStateException("TelephonyManager unavailable."))

        try {
            val rawResponse = tm.iccTransmitApduLogicalChannel(
                channelId,
                cla,
                instruction,
                p1,
                p2,
                p3,
                dataHex
            ) ?: return@withContext Result.failure(
                IllegalStateException("iccTransmitApduLogicalChannel returned null.")
            )

            Result.success(parseApduResponse(channelId, rawResponse))
        } catch (se: SecurityException) {
            Result.failure(se)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Closes a previously opened SIM logical [channelId].
     */
    suspend fun closeLogicalChannel(channelId: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        val tm = telephonyManager
            ?: return@withContext Result.failure(IllegalStateException("TelephonyManager unavailable."))

        try {
            Result.success(tm.iccCloseLogicalChannel(channelId))
        } catch (se: SecurityException) {
            Result.failure(se)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Sends a USSD request via [TelephonyManager.sendUssdRequest] (API 26+).
     * Requires [Manifest.permission.CALL_PHONE].
     */
    @SuppressLint("MissingPermission")
    suspend fun sendUssdRequest(ussdRequest: String): Result<UssdResponse> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(
                UnsupportedOperationException("sendUssdRequest requires Android O (API 26+).")
            )
        }
        val tm = telephonyManager
            ?: return Result.failure(IllegalStateException("TelephonyManager unavailable."))

        if (!hasPermission(Manifest.permission.CALL_PHONE)) {
            return Result.failure(
                SecurityException("CALL_PHONE permission is required for sendUssdRequest.")
            )
        }

        return sendUssdRequestApi26(tm, ussdRequest)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @SuppressLint("MissingPermission")
    private suspend fun sendUssdRequestApi26(
        tm: TelephonyManager,
        ussdRequest: String
    ): Result<UssdResponse> = suspendCancellableCoroutine { cont ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (cont.isActive) {
                cont.resume(
                    Result.failure(
                        UnsupportedOperationException("sendUssdRequest requires Android O (API 26+).")
                    )
                )
            }
            return@suspendCancellableCoroutine
        }
        val callback = object : TelephonyManager.UssdResponseCallback() {
            override fun onReceiveUssdResponse(
                telephonyManager: TelephonyManager,
                request: String,
                response: CharSequence
            ) {
                if (cont.isActive) {
                    cont.resume(
                        Result.success(
                            UssdResponse.Success(
                                request = request,
                                response = response.toString()
                            )
                        )
                    )
                }
            }

            override fun onReceiveUssdResponseFailed(
                telephonyManager: TelephonyManager,
                request: String,
                failureCode: Int
            ) {
                if (cont.isActive) {
                    cont.resume(
                        Result.success(
                            UssdResponse.Failure(
                                request = request,
                                failureCode = failureCode,
                                message = "USSD failed with code=$failureCode"
                            )
                        )
                    )
                }
            }
        }

        try {
            tm.sendUssdRequest(ussdRequest, callback, Handler(Looper.getMainLooper()))
        } catch (se: SecurityException) {
            if (cont.isActive) cont.resume(Result.failure(se))
        } catch (t: Throwable) {
            if (cont.isActive) cont.resume(Result.failure(t))
        }
    }

    /**
     * Starts a cellular network scan via [TelephonyManager.requestNetworkScan] (API 28+) and
     * streams [NetworkScanSnapshot] updates until completion, error, or collection cancellation.
     */
    fun observeNetworkScan(
        scanType: Int = NetworkScanRequest.SCAN_TYPE_ONE_SHOT,
        searchPeriodicitySec: Int = 5,
        maxSearchTimeSec: Int = 60,
        incrementalResults: Boolean = true,
        incrementalResultsPeriodicitySec: Int = 3
    ): Flow<NetworkScanSnapshot> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return flowOf(
                NetworkScanSnapshot(
                    status = NetworkScanStatus.UNAVAILABLE,
                    errorMessage = "Network scan requires Android P (API 28+)."
                )
            )
        }
        val tm = telephonyManager ?: return flowOf(
            NetworkScanSnapshot(
                status = NetworkScanStatus.UNAVAILABLE,
                errorMessage = "TelephonyManager is unavailable on this device."
            )
        )
        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            return flowOf(
                NetworkScanSnapshot(
                    status = NetworkScanStatus.ERROR,
                    errorMessage = "ACCESS_FINE_LOCATION permission is required for network scan."
                )
            )
        }
        return observeNetworkScanApi28(
            tm = tm,
            scanType = scanType,
            searchPeriodicitySec = searchPeriodicitySec,
            maxSearchTimeSec = maxSearchTimeSec,
            incrementalResults = incrementalResults,
            incrementalResultsPeriodicitySec = incrementalResultsPeriodicitySec
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun observeNetworkScanApi28(
        tm: TelephonyManager,
        scanType: Int,
        searchPeriodicitySec: Int,
        maxSearchTimeSec: Int,
        incrementalResults: Boolean,
        incrementalResultsPeriodicitySec: Int
    ): Flow<NetworkScanSnapshot> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            trySend(
                NetworkScanSnapshot(
                    status = NetworkScanStatus.UNAVAILABLE,
                    errorMessage = "Network scan requires Android P (API 28+)."
                )
            )
            close()
            return@callbackFlow
        }
        val specifiers = buildList {
            add(
                RadioAccessSpecifier(
                    AccessNetworkConstants.AccessNetworkType.EUTRAN,
                    null,
                    null
                )
            )
            add(
                RadioAccessSpecifier(
                    AccessNetworkConstants.AccessNetworkType.UTRAN,
                    null,
                    null
                )
            )
            add(
                RadioAccessSpecifier(
                    AccessNetworkConstants.AccessNetworkType.GERAN,
                    null,
                    null
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(
                    RadioAccessSpecifier(
                        AccessNetworkConstants.AccessNetworkType.NGRAN,
                        null,
                        null
                    )
                )
            }
        }.toTypedArray()

        val request = NetworkScanRequest(
            scanType,
            specifiers,
            searchPeriodicitySec,
            maxSearchTimeSec,
            incrementalResults,
            incrementalResultsPeriodicitySec,
            null
        )

        var latestCells: List<ScannedCellInfo> = emptyList()
        val callback = object : TelephonyScanManager.NetworkScanCallback() {
            override fun onResults(results: MutableList<CellInfo>) {
                latestCells = results.map { it.toScannedCellInfo() }
                trySend(
                    NetworkScanSnapshot(
                        status = NetworkScanStatus.RESULTS_RECEIVED,
                        cells = latestCells
                    )
                )
            }

            override fun onComplete() {
                trySend(
                    NetworkScanSnapshot(
                        status = NetworkScanStatus.COMPLETED,
                        cells = latestCells
                    )
                )
                close()
            }

            override fun onError(error: Int) {
                trySend(
                    NetworkScanSnapshot(
                        status = NetworkScanStatus.ERROR,
                        cells = latestCells,
                        errorCode = error,
                        errorMessage = "NetworkScanCallback error code=$error"
                    )
                )
                close()
            }
        }

        trySend(NetworkScanSnapshot(status = NetworkScanStatus.SCANNING))

        val networkScan = try {
            tm.requestNetworkScan(request, context.mainExecutor, callback)
        } catch (se: SecurityException) {
            trySend(
                NetworkScanSnapshot(
                    status = NetworkScanStatus.ERROR,
                    errorMessage = "SecurityException starting network scan: ${se.message}"
                )
            )
            close()
            return@callbackFlow
        } catch (t: Throwable) {
            trySend(
                NetworkScanSnapshot(
                    status = NetworkScanStatus.ERROR,
                    errorMessage = "Failed to start network scan: ${t.message}"
                )
            )
            close()
            return@callbackFlow
        }

        if (networkScan == null) {
            trySend(
                NetworkScanSnapshot(
                    status = NetworkScanStatus.UNAVAILABLE,
                    errorMessage = "requestNetworkScan returned null (unsupported or disallowed)."
                )
            )
            close()
            return@callbackFlow
        }

        awaitClose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    networkScan.stopScan()
                } catch (_: Throwable) {
                    // Ignore stop errors if scan already completed or modem reset.
                }
            }
        }
    }

    private fun parseApduResponse(channelId: Int, rawResponse: String): SimApduResult {
        val cleaned = rawResponse.trim().uppercase(Locale.ROOT)
        if (cleaned.length < 4) {
            return SimApduResult(
                channelId = channelId,
                responseHex = cleaned,
                payloadHex = cleaned,
                statusWord1 = 0,
                statusWord2 = 0,
                statusWordHex = "",
                isSuccess = false
            )
        }
        val swHex = cleaned.substring(cleaned.length - 4)
        val payload = cleaned.substring(0, cleaned.length - 4)
        val sw1 = swHex.substring(0, 2).toIntOrNull(16) ?: 0
        val sw2 = swHex.substring(2, 4).toIntOrNull(16) ?: 0
        val success = (sw1 == 0x90 && sw2 == 0x00) || sw1 == 0x61
        return SimApduResult(
            channelId = channelId,
            responseHex = cleaned,
            payloadHex = payload,
            statusWord1 = sw1,
            statusWord2 = sw2,
            statusWordHex = swHex,
            isSuccess = success
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @Suppress("DEPRECATION")
    private fun CellInfo.toScannedCellInfo(): ScannedCellInfo = when (this) {
        is CellInfoLte -> ScannedCellInfo(
            radioType = "LTE",
            mcc = cellIdentity.mccString,
            mnc = cellIdentity.mncString,
            operatorAlphaLong = cellIdentity.operatorAlphaLong?.toString(),
            signalStrengthDbm = cellSignalStrength.dbm,
            isRegistered = isRegistered
        )
        is CellInfoGsm -> ScannedCellInfo(
            radioType = "GSM",
            mcc = cellIdentity.mccString,
            mnc = cellIdentity.mncString,
            operatorAlphaLong = cellIdentity.operatorAlphaLong?.toString(),
            signalStrengthDbm = cellSignalStrength.dbm,
            isRegistered = isRegistered
        )
        is CellInfoWcdma -> ScannedCellInfo(
            radioType = "WCDMA",
            mcc = cellIdentity.mccString,
            mnc = cellIdentity.mncString,
            operatorAlphaLong = cellIdentity.operatorAlphaLong?.toString(),
            signalStrengthDbm = cellSignalStrength.dbm,
            isRegistered = isRegistered
        )
        is android.telephony.CellInfoCdma -> ScannedCellInfo(
            radioType = "CDMA",
            mcc = null,
            mnc = null,
            operatorAlphaLong = cellIdentity.operatorAlphaLong?.toString(),
            signalStrengthDbm = cellSignalStrength.dbm,
            isRegistered = isRegistered
        )
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && this is CellInfoNr) {
                val id = cellIdentity as? CellIdentityNr
                ScannedCellInfo(
                    radioType = "NR",
                    mcc = id?.mccString,
                    mnc = id?.mncString,
                    operatorAlphaLong = id?.operatorAlphaLong?.toString(),
                    signalStrengthDbm = cellSignalStrength.dbm,
                    isRegistered = isRegistered
                )
            } else {
                ScannedCellInfo(
                    radioType = javaClass.simpleName,
                    mcc = null,
                    mnc = null,
                    operatorAlphaLong = null,
                    signalStrengthDbm = null,
                    isRegistered = isRegistered
                )
            }
        }
    }

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { "%02X".format(it) }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
