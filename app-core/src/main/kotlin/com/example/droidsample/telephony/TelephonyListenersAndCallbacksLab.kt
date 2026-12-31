package com.example.droidsample.telephony

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telephony.AccessNetworkConstants
import android.telephony.CarrierConfigManager
import android.telephony.CellIdentity
import android.telephony.CellInfo
import android.telephony.CellLocation
import android.telephony.NetworkScan
import android.telephony.NetworkScanRequest
import android.telephony.RadioAccessSpecifier
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.telephony.TelephonyScanManager
import android.telephony.emergency.EmergencyNumber
import android.telephony.ims.ImsReasonInfo
import android.telephony.satellite.SatelliteStateChangeListener
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.util.concurrent.Executor

/**
 * Snapshot of events captured by [TelephonyListenersAndCallbacksLab].
 */
data class TelephonyListenerEventLog(
    val source: String,
    val detail: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Comprehensive suite exercising all 15 previously uncovered telephony listener interfaces,
 * plus [TelephonyScanManager] and [NetworkScanRequest] inspection APIs.
 *
 * Listeners covered:
 * 1. [CarrierConfigManager.CarrierConfigChangeListener] (API 34+)
 * 2. [TelephonyCallback.ActiveDataSubscriptionIdListener] (API 31+)
 * 3. [TelephonyCallback.CallDisconnectCauseListener] (API 31+)
 * 4. [TelephonyCallback.CallForwardingIndicatorListener] (API 31+)
 * 5. [TelephonyCallback.CarrierNetworkListener] (API 31+)
 * 6. [TelephonyCallback.CellInfoListener] (API 31+)
 * 7. [TelephonyCallback.CellLocationListener] (API 31+)
 * 8. [TelephonyCallback.DataActivationStateListener] (API 31+)
 * 9. [TelephonyCallback.DataActivityListener] (API 31+)
 * 10. [TelephonyCallback.EmergencyNumberListListener] (API 31+)
 * 11. [TelephonyCallback.ImsCallDisconnectCauseListener] (API 31+)
 * 12. [TelephonyCallback.MessageWaitingIndicatorListener] (API 31+)
 * 13. [TelephonyCallback.RegistrationFailedListener] (API 31+)
 * 14. [TelephonyCallback.UserMobileDataStateListener] (API 31+)
 * 15. [SatelliteStateChangeListener] (API 36+)
 */
class TelephonyListenersAndCallbacksLab(private val context: Context) {

    private val telephonyManager: TelephonyManager? by lazy {
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    }

    private val carrierConfigManager: CarrierConfigManager? by lazy {
        context.getSystemService(Context.CARRIER_CONFIG_SERVICE) as? CarrierConfigManager
    }

    private var activeCallback: TelephonyCallback? = null
    private var activeCarrierConfigListener: CarrierConfigManager.CarrierConfigChangeListener? = null
    private var activeScan: NetworkScan? = null

    /**
     * Composite [TelephonyCallback] implementing all 13 API 31+ telephony callback listener interfaces.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    class CompositeTelephonyListener(
        private val onEvent: (TelephonyListenerEventLog) -> Unit
    ) : TelephonyCallback(),
        TelephonyCallback.ActiveDataSubscriptionIdListener,
        TelephonyCallback.CallDisconnectCauseListener,
        TelephonyCallback.CallForwardingIndicatorListener,
        TelephonyCallback.CarrierNetworkListener,
        TelephonyCallback.CellInfoListener,
        TelephonyCallback.CellLocationListener,
        TelephonyCallback.DataActivationStateListener,
        TelephonyCallback.DataActivityListener,
        TelephonyCallback.EmergencyNumberListListener,
        TelephonyCallback.ImsCallDisconnectCauseListener,
        TelephonyCallback.MessageWaitingIndicatorListener,
        TelephonyCallback.RegistrationFailedListener,
        TelephonyCallback.UserMobileDataStateListener {

        override fun onActiveDataSubscriptionIdChanged(subId: Int) {
            onEvent(TelephonyListenerEventLog("ActiveDataSubscriptionIdListener", "subId=$subId"))
        }

        override fun onCallDisconnectCauseChanged(disconnectCause: Int, preciseDisconnectCause: Int) {
            onEvent(
                TelephonyListenerEventLog(
                    "CallDisconnectCauseListener",
                    "cause=$disconnectCause, precise=$preciseDisconnectCause"
                )
            )
        }

        override fun onCallForwardingIndicatorChanged(cfi: Boolean) {
            onEvent(TelephonyListenerEventLog("CallForwardingIndicatorListener", "cfi=$cfi"))
        }

        override fun onCarrierNetworkChange(active: Boolean) {
            onEvent(TelephonyListenerEventLog("CarrierNetworkListener", "active=$active"))
        }

        override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
            onEvent(TelephonyListenerEventLog("CellInfoListener", "count=${cellInfo.size}"))
        }

        override fun onCellLocationChanged(location: CellLocation) {
            onEvent(TelephonyListenerEventLog("CellLocationListener", location.toString()))
        }

        override fun onDataActivationStateChanged(state: Int) {
            onEvent(TelephonyListenerEventLog("DataActivationStateListener", "state=$state"))
        }

        override fun onDataActivity(direction: Int) {
            onEvent(TelephonyListenerEventLog("DataActivityListener", "direction=$direction"))
        }

        override fun onEmergencyNumberListChanged(
            emergencyNumberList: MutableMap<Int, MutableList<EmergencyNumber>>
        ) {
            val total = emergencyNumberList.values.sumOf { it.size }
            onEvent(TelephonyListenerEventLog("EmergencyNumberListListener", "total=$total"))
        }

        override fun onImsCallDisconnectCauseChanged(imsReasonInfo: ImsReasonInfo) {
            onEvent(
                TelephonyListenerEventLog(
                    "ImsCallDisconnectCauseListener",
                    "code=${imsReasonInfo.code}, extraCode=${imsReasonInfo.extraCode}"
                )
            )
        }

        override fun onMessageWaitingIndicatorChanged(mwi: Boolean) {
            onEvent(TelephonyListenerEventLog("MessageWaitingIndicatorListener", "mwi=$mwi"))
        }

        override fun onRegistrationFailed(
            cellIdentity: CellIdentity,
            chosenPlmn: String,
            domain: Int,
            causeCode: Int,
            additionalCauseCode: Int
        ) {
            onEvent(
                TelephonyListenerEventLog(
                    "RegistrationFailedListener",
                    "plmn=$chosenPlmn, domain=$domain, cause=$causeCode, additional=$additionalCauseCode, id=$cellIdentity"
                )
            )
        }

        override fun onUserMobileDataStateChanged(enabled: Boolean) {
            onEvent(TelephonyListenerEventLog("UserMobileDataStateListener", "enabled=$enabled"))
        }
    }

    /**
     * Registers [CompositeTelephonyListener] with [TelephonyManager] (API 31+).
     */
    @SuppressLint("MissingPermission")
    fun registerCompositeTelephonyListener(
        executor: Executor = ContextCompat.getMainExecutor(context),
        onEvent: (TelephonyListenerEventLog) -> Unit
    ): String {
        val tm = telephonyManager ?: return "TelephonyManager unavailable"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "TelephonyCallback requires API 31+"
        }
        return try {
            val callback = CompositeTelephonyListener(onEvent)
            tm.registerTelephonyCallback(executor, callback)
            activeCallback = callback
            "Registered CompositeTelephonyListener (13 TelephonyCallback interfaces)"
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        } catch (t: Throwable) {
            "Error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Unregisters the active [CompositeTelephonyListener] if any (API 31+).
     */
    fun unregisterCompositeTelephonyListener(): String {
        val tm = telephonyManager ?: return "TelephonyManager unavailable"
        val cb = activeCallback ?: return "No active CompositeTelephonyListener"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "TelephonyCallback requires API 31+"
        }
        return try {
            tm.unregisterTelephonyCallback(cb)
            activeCallback = null
            "Unregistered CompositeTelephonyListener"
        } catch (t: Throwable) {
            "Error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Registers a [CarrierConfigManager.CarrierConfigChangeListener] (API 34+).
     */
    fun registerCarrierConfigChangeListener(
        executor: Executor = ContextCompat.getMainExecutor(context),
        onEvent: (TelephonyListenerEventLog) -> Unit
    ): String {
        val ccm = carrierConfigManager ?: return "CarrierConfigManager unavailable"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return "CarrierConfigChangeListener requires API 34+"
        }
        return try {
            val listener = CarrierConfigManager.CarrierConfigChangeListener {
                    logicalSlotIndex, subscriptionId, carrierId, specificCarrierId ->
                onEvent(
                    TelephonyListenerEventLog(
                        "CarrierConfigChangeListener",
                        "slot=$logicalSlotIndex, subId=$subscriptionId, carrierId=$carrierId, specific=$specificCarrierId"
                    )
                )
            }
            ccm.registerCarrierConfigChangeListener(executor, listener)
            activeCarrierConfigListener = listener
            "Registered CarrierConfigChangeListener"
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        } catch (t: Throwable) {
            "Error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Unregisters the active [CarrierConfigManager.CarrierConfigChangeListener] (API 34+).
     */
    fun unregisterCarrierConfigChangeListener(): String {
        val ccm = carrierConfigManager ?: return "CarrierConfigManager unavailable"
        val listener = activeCarrierConfigListener ?: return "No active CarrierConfigChangeListener"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return "CarrierConfigChangeListener requires API 34+"
        }
        return try {
            ccm.unregisterCarrierConfigChangeListener(listener)
            activeCarrierConfigListener = null
            "Unregistered CarrierConfigChangeListener"
        } catch (t: Throwable) {
            "Error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Creates a [SatelliteStateChangeListener] instance for API 36+ (`Build.VERSION_CODES.BAKLAVA`).
     */
    @RequiresApi(36)
    fun createSatelliteStateChangeListener(
        onEvent: (TelephonyListenerEventLog) -> Unit
    ): SatelliteStateChangeListener {
        return SatelliteStateChangeListener { isEnabled ->
            onEvent(
                TelephonyListenerEventLog(
                    "SatelliteStateChangeListener",
                    "isEnabled=$isEnabled"
                )
            )
        }
    }

    /**
     * Probes creation of [SatelliteStateChangeListener] with API 36 guard.
     */
    fun probeSatelliteStateChangeListener(
        onEvent: (TelephonyListenerEventLog) -> Unit
    ): String {
        return if (Build.VERSION.SDK_INT >= 36) {
            val listener = createSatelliteStateChangeListener(onEvent)
            listener.onEnabledStateChanged(false)
            "SatelliteStateChangeListener created (API 36+)"
        } else {
            "SatelliteStateChangeListener requires API 36+"
        }
    }

    /**
     * Builds and inspects a [NetworkScanRequest] covering all getter methods and scan type constants (API 28+).
     */
    fun buildAndInspectNetworkScanRequest(
        scanType: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            NetworkScanRequest.SCAN_TYPE_ONE_SHOT
        } else {
            0
        },
        searchPeriodicitySec: Int = 60,
        maxSearchTimeSec: Int = 120,
        incrementalResults: Boolean = true,
        incrementalResultsPeriodicitySec: Int = 10,
        plmns: ArrayList<String> = arrayListOf("310260")
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "NetworkScanRequest requires API 28+"
        }
        val specifiers = arrayOf(
            RadioAccessSpecifier(
                AccessNetworkConstants.AccessNetworkType.EUTRAN,
                intArrayOf(AccessNetworkConstants.EutranBand.BAND_2, AccessNetworkConstants.EutranBand.BAND_4),
                intArrayOf()
            )
        )
        val request = NetworkScanRequest(
            scanType,
            specifiers,
            searchPeriodicitySec,
            maxSearchTimeSec,
            incrementalResults,
            incrementalResultsPeriodicitySec,
            plmns
        )
        val scanTypeLabel = when (request.scanType) {
            NetworkScanRequest.SCAN_TYPE_ONE_SHOT -> "SCAN_TYPE_ONE_SHOT"
            NetworkScanRequest.SCAN_TYPE_PERIODIC -> "SCAN_TYPE_PERIODIC"
            else -> "SCAN_TYPE_${request.scanType}"
        }
        val scanManagerInstance = TelephonyScanManager()
        return "NetworkScanRequest(type=$scanTypeLabel, " +
            "periodicity=${request.searchPeriodicity}s, " +
            "maxSearchTime=${request.maxSearchTime}s, " +
            "incremental=${request.incrementalResults}, " +
            "incPeriod=${request.incrementalResultsPeriodicity}s, " +
            "plmns=${request.plmns}, " +
            "specifiers=${request.specifiers.size}, " +
            "manager=${scanManagerInstance.javaClass.simpleName})"
    }

    /**
     * Initiates a [NetworkScan] using [TelephonyScanManager.NetworkScanCallback] (API 28+).
     */
    @SuppressLint("MissingPermission")
    fun startNetworkScan(
        executor: Executor = ContextCompat.getMainExecutor(context),
        onEvent: (TelephonyListenerEventLog) -> Unit
    ): String {
        val tm = telephonyManager ?: return "TelephonyManager unavailable"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "NetworkScan requires API 28+"
        }
        return try {
            val specifiers = arrayOf(
                RadioAccessSpecifier(
                    AccessNetworkConstants.AccessNetworkType.EUTRAN,
                    intArrayOf(),
                    intArrayOf()
                )
            )
            val request = NetworkScanRequest(
                NetworkScanRequest.SCAN_TYPE_PERIODIC,
                specifiers,
                60,
                120,
                true,
                10,
                arrayListOf()
            )
            val callback = object : TelephonyScanManager.NetworkScanCallback() {
                override fun onResults(results: MutableList<CellInfo>?) {
                    onEvent(
                        TelephonyListenerEventLog(
                            "NetworkScanCallback.onResults",
                            "cells=${results?.size ?: 0}"
                        )
                    )
                }

                override fun onComplete() {
                    onEvent(TelephonyListenerEventLog("NetworkScanCallback.onComplete", "done"))
                }

                override fun onError(error: Int) {
                    onEvent(TelephonyListenerEventLog("NetworkScanCallback.onError", "error=$error"))
                }
            }
            activeScan = tm.requestNetworkScan(request, executor, callback)
            if (activeScan != null) "NetworkScan started" else "requestNetworkScan returned null"
        } catch (se: SecurityException) {
            "SecurityException: ${se.message}"
        } catch (t: Throwable) {
            "Error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /**
     * Stops the active [NetworkScan], if running (API 28+).
     */
    fun stopNetworkScan(): String {
        val scan = activeScan ?: return "No active NetworkScan"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "NetworkScan requires API 28+"
        }
        return try {
            scan.stopScan()
            activeScan = null
            "NetworkScan stopped"
        } catch (t: Throwable) {
            "Error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }
}
