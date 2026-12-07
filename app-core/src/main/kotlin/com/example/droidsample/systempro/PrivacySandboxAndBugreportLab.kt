package com.example.droidsample.systempro

import android.adservices.AdServicesState
import android.adservices.adid.AdId
import android.adservices.adid.AdIdManager
import android.adservices.adselection.AdSelectionManager
import android.adservices.appsetid.AppSetId
import android.adservices.appsetid.AppSetIdManager
import android.adservices.customaudience.CustomAudienceManager
import android.adservices.measurement.MeasurementManager
import android.adservices.ondevicepersonalization.OnDevicePersonalizationManager
import android.adservices.signals.ProtectedSignalsManager
import android.adservices.topics.GetTopicsRequest
import android.adservices.topics.GetTopicsResponse
import android.adservices.topics.TopicsManager
import android.content.Context
import android.os.Build
import android.os.BugreportManager
import android.os.Handler
import android.os.OutcomeReceiver
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions
import androidx.annotation.RequiresApi
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger

/**
 * Diagnostics lab for `android.adservices.*` Privacy Sandbox APIs (API 34+/35+)
 * and `android.os.BugreportManager` (API 29+/31+).
 */
class PrivacySandboxAndBugreportLab(private val context: Context) {

    private val mainHandler = Handler(context.mainLooper)
    private val mainExecutor: Executor = Executor { runnable -> mainHandler.post(runnable) }

    /**
     * Probes all `android.adservices.*` capabilities and queries Topics, AdId, AppSetId,
     * and Measurement API status asynchronously, delivering a combined [PrivacySandboxSnapshot].
     */
    fun probeAdServices(
        adsSdkName: String = context.packageName,
        recordObservation: Boolean = false,
        onComplete: (PrivacySandboxSnapshot) -> Unit,
    ) {
        val extVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { SdkExtensions.getExtensionVersion(SdkExtensions.AD_SERVICES) }.getOrDefault(0)
        } else {
            0
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onComplete(
                PrivacySandboxSnapshot(
                    supported = false,
                    adServicesExtensionVersion = extVersion,
                    topicsStatus = "Requires API 34+",
                    adIdValue = "Requires API 34+",
                    appSetIdValue = "Requires API 34+",
                    measurementApiStatus = "Requires API 34+",
                    lastError = "AdServices platform APIs require Android 14 (API 34+)",
                ),
            )
            return
        }
        probeAdServicesApi34(
            extVersion = extVersion,
            adsSdkName = adsSdkName,
            recordObservation = recordObservation,
            onComplete = onComplete,
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun probeAdServicesApi34(
        extVersion: Int,
        adsSdkName: String,
        recordObservation: Boolean,
        onComplete: (PrivacySandboxSnapshot) -> Unit,
    ) {
        val stateEnabled = runCatching { AdServicesState.isAdServicesStateEnabled() }.getOrDefault(false)
        val adSelectionOk = runCatching { AdSelectionManager.get(context) != null }.getOrDefault(false)
        val customAudienceOk = runCatching { CustomAudienceManager.get(context) != null }.getOrDefault(false)
        val protectedSignalsOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            probeProtectedSignalsApi35()
        } else {
            false
        }
        val odpOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            probeOnDevicePersonalizationApi35()
        } else {
            false
        }

        var snapshot = PrivacySandboxSnapshot(
            supported = true,
            adServicesEnabled = stateEnabled,
            adServicesExtensionVersion = extVersion,
            adSelectionAvailable = adSelectionOk,
            customAudienceAvailable = customAudienceOk,
            protectedSignalsAvailable = protectedSignalsOk,
            onDevicePersonalizationAvailable = odpOk,
        )

        val pending = AtomicInteger(4)
        fun finishOne() {
            if (pending.decrementAndGet() == 0) {
                mainHandler.post { onComplete(snapshot) }
            }
        }

        queryTopicsApi34(adsSdkName, recordObservation) { status, count, encCount ->
            snapshot = snapshot.copy(
                topicsStatus = status,
                topicsCount = count,
                encryptedTopicsCount = encCount,
            )
            finishOne()
        }

        queryAdIdApi34 { adIdStr, limitTracking ->
            snapshot = snapshot.copy(
                adIdValue = adIdStr,
                limitAdTracking = limitTracking,
            )
            finishOne()
        }

        queryAppSetIdApi34 { appSetIdStr, scopeStr ->
            snapshot = snapshot.copy(
                appSetIdValue = appSetIdStr,
                appSetScope = scopeStr,
            )
            finishOne()
        }

        queryMeasurementStatusApi34 { statusLabel ->
            snapshot = snapshot.copy(measurementApiStatus = statusLabel)
            finishOne()
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun probeProtectedSignalsApi35(): Boolean =
        runCatching { ProtectedSignalsManager.get(context) != null }.getOrDefault(false)

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun probeOnDevicePersonalizationApi35(): Boolean =
        runCatching { context.getSystemService(OnDevicePersonalizationManager::class.java) != null }.getOrDefault(false)

    /**
     * Queries `TopicsManager.getTopics` (API 34+) and returns `(statusLabel, topicCount, encryptedTopicCount)`.
     */
    fun queryTopics(
        adsSdkName: String,
        recordObservation: Boolean,
        onResult: (status: String, topicCount: Int, encryptedCount: Int) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("Requires API 34+", 0, 0)
            return
        }
        queryTopicsApi34(adsSdkName, recordObservation, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun queryTopicsApi34(
        adsSdkName: String,
        recordObservation: Boolean,
        onResult: (status: String, topicCount: Int, encryptedCount: Int) -> Unit,
    ) {
        runCatching {
            val manager = TopicsManager.get(context)
            val request = GetTopicsRequest.Builder()
                .setAdsSdkName(adsSdkName.ifBlank { context.packageName })
                .setShouldRecordObservation(recordObservation)
                .build()
            manager.getTopics(
                request,
                mainExecutor,
                object : OutcomeReceiver<GetTopicsResponse, Exception> {
                    override fun onResult(result: GetTopicsResponse) {
                        val topics = result.topics
                        val encCount = runCatching { result.encryptedTopics.size }.getOrDefault(0)
                        val summary = if (topics.isEmpty()) {
                            "0 topics returned"
                        } else {
                            topics.joinToString { "T#${it.topicId}(v${it.taxonomyVersion}/${it.modelVersion})" }
                        }
                        onResult(summary, topics.size, encCount)
                    }

                    override fun onError(error: Exception) {
                        onResult("${error::class.java.simpleName}: ${error.message}", 0, 0)
                    }
                },
            )
        }.onFailure { err ->
            onResult("${err::class.java.simpleName}: ${err.message}", 0, 0)
        }
    }

    /**
     * Queries `AdIdManager.getAdId` and `AppSetIdManager.getAppSetId` (API 34+).
     */
    fun queryAdAndAppSetIds(
        onResult: (adId: String, limitTracking: Boolean, appSetId: String, scope: String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("Requires API 34+", false, "Requires API 34+", "N/A")
            return
        }
        var adIdVal = "Pending"
        var limit = false
        var appSetVal = "Pending"
        var scopeVal = "N/A"
        val pending = AtomicInteger(2)
        fun checkDone() {
            if (pending.decrementAndGet() == 0) {
                mainHandler.post { onResult(adIdVal, limit, appSetVal, scopeVal) }
            }
        }
        queryAdIdApi34 { id, lim ->
            adIdVal = id
            limit = lim
            checkDone()
        }
        queryAppSetIdApi34 { id, sc ->
            appSetVal = id
            scopeVal = sc
            checkDone()
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun queryAdIdApi34(onResult: (String, Boolean) -> Unit) {
        runCatching {
            val manager = AdIdManager.get(context)
            manager.getAdId(
                mainExecutor,
                object : OutcomeReceiver<AdId, Exception> {
                    override fun onResult(result: AdId) {
                        val label = if (result.adId == AdId.ZERO_OUT) "ZERO_OUT" else result.adId
                        onResult(label, result.isLimitAdTrackingEnabled)
                    }

                    override fun onError(error: Exception) {
                        onResult("${error::class.java.simpleName}: ${error.message}", false)
                    }
                },
            )
        }.onFailure { err ->
            onResult("${err::class.java.simpleName}: ${err.message}", false)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun queryAppSetIdApi34(onResult: (String, String) -> Unit) {
        runCatching {
            val manager = AppSetIdManager.get(context)
            manager.getAppSetId(
                mainExecutor,
                object : OutcomeReceiver<AppSetId, Exception> {
                    override fun onResult(result: AppSetId) {
                        val scopeLabel = when (result.scope) {
                            AppSetId.SCOPE_APP -> "SCOPE_APP"
                            AppSetId.SCOPE_DEVELOPER -> "SCOPE_DEVELOPER"
                            else -> "SCOPE_${result.scope}"
                        }
                        onResult(result.id, scopeLabel)
                    }

                    override fun onError(error: Exception) {
                        onResult("${error::class.java.simpleName}: ${error.message}", "Error")
                    }
                },
            )
        }.onFailure { err ->
            onResult("${err::class.java.simpleName}: ${err.message}", "Error")
        }
    }

    /**
     * Queries `MeasurementManager.getMeasurementApiStatus` (API 34+).
     */
    fun queryMeasurementStatus(onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onResult("Requires API 34+")
            return
        }
        queryMeasurementStatusApi34(onResult)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun queryMeasurementStatusApi34(onResult: (String) -> Unit) {
        runCatching {
            val manager = MeasurementManager.get(context)
            manager.getMeasurementApiStatus(
                mainExecutor,
                object : OutcomeReceiver<Int, Exception> {
                    override fun onResult(result: Int) {
                        val label = when (result) {
                            MeasurementManager.MEASUREMENT_API_STATE_ENABLED -> "ENABLED"
                            MeasurementManager.MEASUREMENT_API_STATE_DISABLED -> "DISABLED"
                            else -> "STATE_$result"
                        }
                        onResult(label)
                    }

                    override fun onError(error: Exception) {
                        onResult("${error::class.java.simpleName}: ${error.message}")
                    }
                },
            )
        }.onFailure { err ->
            onResult("${err::class.java.simpleName}: ${err.message}")
        }
    }

    /**
     * Probes `android.os.BugreportManager` availability (API 29+).
     */
    fun probeBugreportManager(): BugreportProbeResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return BugreportProbeResult(
                supported = false,
                serviceAvailable = false,
                statusLabel = "API 29+ Required",
                lastError = "BugreportManager requires Android 10 (API 29+)",
            )
        }
        return probeBugreportManagerApi29()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun probeBugreportManagerApi29(): BugreportProbeResult {
        val manager = context.getSystemService(BugreportManager::class.java)
        return BugreportProbeResult(
            supported = true,
            serviceAvailable = manager != null,
            statusLabel = if (manager != null) "BugreportManager Ready" else "Service Unavailable",
            lastError = if (manager == null) "Context.BUGREPORT_SERVICE returned null" else null,
        )
    }

    /**
     * Attempts `BugreportManager.startConnectivityBugreport` (API 31+), catching `SecurityException`
     * gracefully when `android.permission.DUMP` is not held by a regular app.
     */
    fun startConnectivityBugreport(onStatus: (String) -> Unit): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Result.failure(UnsupportedOperationException("startConnectivityBugreport requires API 31+"))
        }
        return startConnectivityBugreportApi31(onStatus)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun startConnectivityBugreportApi31(onStatus: (String) -> Unit): Result<String> = runCatching {
        val manager = context.getSystemService(BugreportManager::class.java)
            ?: error("BugreportManager unavailable")
        val outFile = File(context.cacheDir, "connectivity_bugreport_probe.zip")
        val pfd = ParcelFileDescriptor.open(
            outFile,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_READ_WRITE,
        )
        val callback = object : BugreportManager.BugreportCallback() {
            override fun onProgress(progress: Float) {
                onStatus("Bugreport progress: ${progress.toInt()}%")
            }

            override fun onError(errorCode: Int) {
                runCatching { pfd.close() }
                onStatus("Bugreport error code: $errorCode")
            }

            override fun onFinished() {
                runCatching { pfd.close() }
                onStatus("Connectivity bugreport finished (${outFile.length()} B)")
            }

            override fun onEarlyReportFinished() {
                onStatus("Connectivity bugreport early report finished")
            }
        }
        try {
            manager.startConnectivityBugreport(pfd, mainExecutor, callback)
            "Started connectivity bugreport"
        } catch (sec: SecurityException) {
            runCatching { pfd.close() }
            throw sec
        }
    }

    /**
     * Calls `BugreportManager.cancelBugreport()` (API 29+), catching `SecurityException`
     * gracefully when `android.permission.DUMP` is absent.
     */
    fun cancelBugreport(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("cancelBugreport requires API 29+"))
        }
        return cancelBugreportApi29()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun cancelBugreportApi29(): Result<Unit> = runCatching {
        val manager = context.getSystemService(BugreportManager::class.java)
            ?: error("BugreportManager unavailable")
        manager.cancelBugreport()
    }
}
