package com.example.droidsample.systempro

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.PowerManager
import android.os.ProfilingManager
import android.os.ProfilingResult
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor
import java.util.function.Consumer

/**
 * Snapshot of [android.os.SecurityStateManager] global security state (API 35+).
 */
data class SecurityStateSnapshot(
    val isSupported: Boolean,
    val kernelVersion: String? = null,
    val systemSpl: String? = null,
    val vendorSpl: String? = null,
    val additionalEntries: Map<String, String> = emptyMap(),
    val error: String? = null
)

/**
 * Snapshot of [PowerManager] thermal, battery prediction, and power-save diagnostics.
 */
data class PowerDiagnosticsSnapshot(
    val isInteractive: Boolean,
    val isPowerSaveMode: Boolean,
    val isDeviceIdleMode: Boolean,
    val locationPowerSaveMode: Int?,
    val locationPowerSaveModeLabel: String,
    val thermalStatus: Int?,
    val thermalStatusLabel: String,
    val thermalHeadroom30s: Float?,
    val batteryDischargePredictionSeconds: Long?
)

/**
 * Snapshot of [NotificationManager] bubble and Do-Not-Disturb policy diagnostics.
 */
data class NotificationPolicySnapshot(
    val notificationsEnabled: Boolean,
    val bubblesAllowed: Boolean?,
    val bubblePreference: Int?,
    val bubblePreferenceLabel: String,
    val policyAccessGranted: Boolean,
    val interruptionFilter: Int,
    val interruptionFilterLabel: String
)

/**
 * Record of a [ProfilingManager] request or result callback (API 35+).
 */
data class ProfilingResultRecord(
    val profilingType: Int,
    val profilingTypeLabel: String,
    val tag: String?,
    val errorCode: Int,
    val errorLabel: String,
    val resultFilePath: String?,
    val errorMessage: String?,
    val timestampMs: Long = System.currentTimeMillis(),
    val triggerTypeLabel: String = "NONE",
)

/**
 * Extended system diagnostics covering [ProfilingManager] (API 35+),
 * [android.os.SecurityStateManager] (API 35+), [PowerManager], and [NotificationManager].
 */
class SystemExtendedDiagnostics(context: Context) {

    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(PowerManager::class.java)
    private val notificationManager = appContext.getSystemService(NotificationManager::class.java)
    private val mainExecutor: Executor = Executor { runnable ->
        android.os.Handler(appContext.mainLooper).post(runnable)
    }

    private val _securityState = MutableStateFlow(readSecurityState())
    val securityState: StateFlow<SecurityStateSnapshot> = _securityState.asStateFlow()

    private val _powerDiagnostics = MutableStateFlow(readPowerDiagnostics())
    val powerDiagnostics: StateFlow<PowerDiagnosticsSnapshot> = _powerDiagnostics.asStateFlow()

    private val _notificationPolicy = MutableStateFlow(readNotificationPolicy())
    val notificationPolicy: StateFlow<NotificationPolicySnapshot> = _notificationPolicy.asStateFlow()

    private val _profilingResults = MutableStateFlow<List<ProfilingResultRecord>>(emptyList())
    val profilingResults: StateFlow<List<ProfilingResultRecord>> = _profilingResults.asStateFlow()

    private var activeCancellationSignal: CancellationSignal? = null
    private var globalResultListener: Any? = null

    val isProfilingSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    val isProfilingTriggersSupported: Boolean
        get() = Build.VERSION.SDK_INT >= 36

    val isSecurityStateSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    /**
     * Refreshes security state, power diagnostics, and notification policy snapshots.
     */
    fun refreshAll() {
        _securityState.value = readSecurityState()
        _powerDiagnostics.value = readPowerDiagnostics()
        _notificationPolicy.value = readNotificationPolicy()
    }

    /**
     * Registers a global listener for all [ProfilingManager] results (API 35+).
     */
    fun registerForAllProfilingResults(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("ProfilingManager requires API 35+"))
        }
        return registerForAllProfilingResultsApi35()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun registerForAllProfilingResultsApi35(): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(ProfilingManager::class.java)
            ?: error("ProfilingManager unavailable")
        if (globalResultListener == null) {
            val listener = Consumer<ProfilingResult> { result ->
                recordProfilingResult(profilingType = -1, result = result)
            }
            manager.registerForAllProfilingResults(mainExecutor, listener)
            globalResultListener = listener
        }
    }

    /**
     * Unregisters the global [ProfilingManager] results listener (API 35+).
     */
    fun unregisterForAllProfilingResults(): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("ProfilingManager requires API 35+"))
        }
        return unregisterForAllProfilingResultsApi35()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun unregisterForAllProfilingResultsApi35(): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(ProfilingManager::class.java)
            ?: error("ProfilingManager unavailable")
        @Suppress("UNCHECKED_CAST")
        val listener = globalResultListener as? Consumer<ProfilingResult>
        if (listener != null) {
            manager.unregisterForAllProfilingResults(listener)
            globalResultListener = null
        }
    }

    /**
     * Registers default `ProfilingTrigger` entries (`TRIGGER_TYPE_APP_FULLY_DRAWN`, `TRIGGER_TYPE_ANR`) on API 36+.
     */
    fun addDefaultProfilingTriggers(): Result<Unit> {
        if (Build.VERSION.SDK_INT < 36) {
            return Result.failure(UnsupportedOperationException("ProfilingTrigger requires API 36+"))
        }
        return addDefaultProfilingTriggersApi36()
    }

    @RequiresApi(36)
    private fun addDefaultProfilingTriggersApi36(): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(ProfilingManager::class.java)
            ?: error("ProfilingManager unavailable")
        val triggers = listOf(
            android.os.ProfilingTrigger.Builder(android.os.ProfilingTrigger.TRIGGER_TYPE_APP_FULLY_DRAWN)
                .setRateLimitingPeriodHours(1)
                .build(),
            android.os.ProfilingTrigger.Builder(android.os.ProfilingTrigger.TRIGGER_TYPE_ANR)
                .setRateLimitingPeriodHours(1)
                .build(),
        )
        manager.addProfilingTriggers(triggers)
    }

    /**
     * Removes `ProfilingTrigger` entries by type on API 36+.
     */
    fun removeProfilingTriggerByType(triggerType: Int): Result<Unit> {
        if (Build.VERSION.SDK_INT < 36) {
            return Result.failure(UnsupportedOperationException("ProfilingTrigger requires API 36+"))
        }
        return removeProfilingTriggerByTypeApi36(triggerType)
    }

    @RequiresApi(36)
    private fun removeProfilingTriggerByTypeApi36(triggerType: Int): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(ProfilingManager::class.java)
            ?: error("ProfilingManager unavailable")
        manager.removeProfilingTriggersByType(intArrayOf(triggerType))
    }

    /**
     * Clears all registered `ProfilingTrigger` entries on API 36+.
     */
    fun clearProfilingTriggers(): Result<Unit> {
        if (Build.VERSION.SDK_INT < 36) {
            return Result.failure(UnsupportedOperationException("ProfilingTrigger requires API 36+"))
        }
        return clearProfilingTriggersApi36()
    }

    @RequiresApi(36)
    private fun clearProfilingTriggersApi36(): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(ProfilingManager::class.java)
            ?: error("ProfilingManager unavailable")
        manager.clearProfilingTriggers()
    }

    /**
     * Requests a profiling capture via [ProfilingManager] (API 35+).
     *
     * Supported types:
     * - [ProfilingManager.PROFILING_TYPE_JAVA_HEAP_DUMP]
     * - [ProfilingManager.PROFILING_TYPE_HEAP_PROFILE]
     * - [ProfilingManager.PROFILING_TYPE_STACK_SAMPLING]
     * - [ProfilingManager.PROFILING_TYPE_SYSTEM_TRACE]
     */
    fun requestProfiling(profilingType: Int, tag: String? = "droidsample"): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("ProfilingManager requires API 35+"))
        }
        return requestProfilingApi35(profilingType, tag)
    }

    /**
     * Cancels any in-flight profiling request.
     */
    fun cancelActiveProfiling() {
        activeCancellationSignal?.cancel()
        activeCancellationSignal = null
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun requestProfilingApi35(profilingType: Int, tag: String?): Result<Unit> = runCatching {
        val manager = appContext.getSystemService(ProfilingManager::class.java)
            ?: error("ProfilingManager unavailable")
        activeCancellationSignal?.cancel()
        val cancellationSignal = CancellationSignal()
        activeCancellationSignal = cancellationSignal
        val params = Bundle()
        manager.requestProfiling(
            profilingType,
            params,
            tag,
            cancellationSignal,
            mainExecutor
        ) { result ->
            recordProfilingResult(profilingType = profilingType, result = result)
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun recordProfilingResult(profilingType: Int, result: ProfilingResult) {
        val errorLabel = when (result.errorCode) {
            ProfilingResult.ERROR_NONE -> "ERROR_NONE"
            ProfilingResult.ERROR_FAILED_RATE_LIMIT_SYSTEM -> "RATE_LIMIT_SYSTEM"
            ProfilingResult.ERROR_FAILED_RATE_LIMIT_PROCESS -> "RATE_LIMIT_PROCESS"
            ProfilingResult.ERROR_FAILED_PROFILING_IN_PROGRESS -> "IN_PROGRESS"
            ProfilingResult.ERROR_FAILED_EXECUTING -> "FAILED_EXECUTING"
            ProfilingResult.ERROR_FAILED_POST_PROCESSING -> "FAILED_POST_PROCESSING"
            ProfilingResult.ERROR_FAILED_NO_DISK_SPACE -> "NO_DISK_SPACE"
            ProfilingResult.ERROR_FAILED_INVALID_REQUEST -> "INVALID_REQUEST"
            ProfilingResult.ERROR_UNKNOWN -> "ERROR_UNKNOWN"
            else -> "ERROR_${result.errorCode}"
        }
        val triggerLabel = if (Build.VERSION.SDK_INT >= 36) {
            when (result.triggerType) {
                android.os.ProfilingTrigger.TRIGGER_TYPE_ANR -> "ANR"
                android.os.ProfilingTrigger.TRIGGER_TYPE_APP_FULLY_DRAWN -> "APP_FULLY_DRAWN"
                android.os.ProfilingTrigger.TRIGGER_TYPE_NONE -> "NONE"
                else -> "TRIGGER_${result.triggerType}"
            }
        } else {
            "API_35"
        }
        val record = ProfilingResultRecord(
            profilingType = profilingType,
            profilingTypeLabel = profilingTypeLabel(profilingType),
            tag = result.tag,
            errorCode = result.errorCode,
            errorLabel = errorLabel,
            resultFilePath = result.resultFilePath,
            errorMessage = result.errorMessage,
            triggerTypeLabel = triggerLabel,
        )
        _profilingResults.value = listOf(record) + _profilingResults.value.take(19)
    }

    private fun readSecurityState(): SecurityStateSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return SecurityStateSnapshot(
                isSupported = false,
                error = "SecurityStateManager requires Android 15 (API 35+)"
            )
        }
        return readSecurityStateApi35()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun readSecurityStateApi35(): SecurityStateSnapshot {
        return try {
            val manager = appContext.getSystemService(android.os.SecurityStateManager::class.java)
                ?: return SecurityStateSnapshot(
                    isSupported = true,
                    error = "SecurityStateManager service unavailable"
                )
            val bundle = manager.globalSecurityState
            val kernel = bundle.getString(android.os.SecurityStateManager.KEY_KERNEL_VERSION)
            val systemSpl = bundle.getString(android.os.SecurityStateManager.KEY_SYSTEM_SPL)
            val vendorSpl = bundle.getString(android.os.SecurityStateManager.KEY_VENDOR_SPL)
            val knownKeys = setOf(
                android.os.SecurityStateManager.KEY_KERNEL_VERSION,
                android.os.SecurityStateManager.KEY_SYSTEM_SPL,
                android.os.SecurityStateManager.KEY_VENDOR_SPL
            )
            val extras = buildMap {
                for (key in bundle.keySet()) {
                    if (key !in knownKeys) {
                        @Suppress("DEPRECATION")
                        put(key, bundle.get(key)?.toString() ?: "null")
                    }
                }
            }
            SecurityStateSnapshot(
                isSupported = true,
                kernelVersion = kernel,
                systemSpl = systemSpl,
                vendorSpl = vendorSpl,
                additionalEntries = extras
            )
        } catch (t: Throwable) {
            SecurityStateSnapshot(
                isSupported = true,
                error = t.message ?: t::class.java.simpleName
            )
        }
    }

    private fun readPowerDiagnostics(): PowerDiagnosticsSnapshot {
        val pm = powerManager ?: return PowerDiagnosticsSnapshot(
            isInteractive = false,
            isPowerSaveMode = false,
            isDeviceIdleMode = false,
            locationPowerSaveMode = null,
            locationPowerSaveModeLabel = "Unavailable",
            thermalStatus = null,
            thermalStatusLabel = "Unavailable",
            thermalHeadroom30s = null,
            batteryDischargePredictionSeconds = null
        )

        val locationMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.locationPowerSaveMode
        } else {
            null
        }
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.currentThermalStatus
        } else {
            null
        }
        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getThermalHeadroom(30).takeUnless { it.isNaN() }
        } else {
            null
        }
        val dischargePredictionSeconds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            pm.batteryDischargePrediction?.seconds
        } else {
            null
        }

        return PowerDiagnosticsSnapshot(
            isInteractive = pm.isInteractive,
            isPowerSaveMode = pm.isPowerSaveMode,
            isDeviceIdleMode = pm.isDeviceIdleMode,
            locationPowerSaveMode = locationMode,
            locationPowerSaveModeLabel = locationPowerSaveModeLabel(locationMode),
            thermalStatus = thermalStatus,
            thermalStatusLabel = thermalStatusLabel(thermalStatus),
            thermalHeadroom30s = headroom,
            batteryDischargePredictionSeconds = dischargePredictionSeconds
        )
    }

    private fun readNotificationPolicy(): NotificationPolicySnapshot {
        val nm = notificationManager ?: return NotificationPolicySnapshot(
            notificationsEnabled = false,
            bubblesAllowed = null,
            bubblePreference = null,
            bubblePreferenceLabel = "Unavailable",
            policyAccessGranted = false,
            interruptionFilter = NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
            interruptionFilterLabel = "UNKNOWN"
        )

        @Suppress("DEPRECATION")
        val bubblesAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            nm.areBubblesAllowed()
        } else {
            null
        }
        val bubblePref = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            nm.bubblePreference
        } else {
            null
        }
        val filter = nm.currentInterruptionFilter

        return NotificationPolicySnapshot(
            notificationsEnabled = nm.areNotificationsEnabled(),
            bubblesAllowed = bubblesAllowed,
            bubblePreference = bubblePref,
            bubblePreferenceLabel = bubblePreferenceLabel(bubblePref),
            policyAccessGranted = nm.isNotificationPolicyAccessGranted,
            interruptionFilter = filter,
            interruptionFilterLabel = interruptionFilterLabel(filter)
        )
    }

    companion object {
        const val PROFILING_TYPE_JAVA_HEAP_DUMP = 1
        const val PROFILING_TYPE_HEAP_PROFILE = 2
        const val PROFILING_TYPE_STACK_SAMPLING = 3
        const val PROFILING_TYPE_SYSTEM_TRACE = 4

        fun profilingTypeLabel(type: Int): String {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                return when (type) {
                    ProfilingManager.PROFILING_TYPE_JAVA_HEAP_DUMP -> "JAVA_HEAP_DUMP"
                    ProfilingManager.PROFILING_TYPE_HEAP_PROFILE -> "HEAP_PROFILE"
                    ProfilingManager.PROFILING_TYPE_STACK_SAMPLING -> "STACK_SAMPLING"
                    ProfilingManager.PROFILING_TYPE_SYSTEM_TRACE -> "SYSTEM_TRACE"
                    -1 -> "GLOBAL_LISTENER"
                    else -> "TYPE_$type"
                }
            }
            return "TYPE_$type"
        }

        private fun locationPowerSaveModeLabel(mode: Int?): String {
            if (mode == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return "API 28+"
            return when (mode) {
                PowerManager.LOCATION_MODE_NO_CHANGE -> "NO_CHANGE"
                PowerManager.LOCATION_MODE_GPS_DISABLED_WHEN_SCREEN_OFF -> "GPS_DISABLED_WHEN_SCREEN_OFF"
                PowerManager.LOCATION_MODE_ALL_DISABLED_WHEN_SCREEN_OFF -> "ALL_DISABLED_WHEN_SCREEN_OFF"
                PowerManager.LOCATION_MODE_FOREGROUND_ONLY -> "FOREGROUND_ONLY"
                PowerManager.LOCATION_MODE_THROTTLE_REQUESTS_WHEN_SCREEN_OFF -> "THROTTLE_WHEN_SCREEN_OFF"
                else -> "MODE_$mode"
            }
        }

        private fun thermalStatusLabel(status: Int?): String {
            if (status == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "API 29+"
            return when (status) {
                PowerManager.THERMAL_STATUS_NONE -> "NONE"
                PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
                PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
                PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
                PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
                else -> "STATUS_$status"
            }
        }

        private fun bubblePreferenceLabel(pref: Int?): String {
            if (pref == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return "API 31+"
            return when (pref) {
                NotificationManager.BUBBLE_PREFERENCE_NONE -> "NONE"
                NotificationManager.BUBBLE_PREFERENCE_ALL -> "ALL"
                NotificationManager.BUBBLE_PREFERENCE_SELECTED -> "SELECTED"
                else -> "PREF_$pref"
            }
        }

        private fun interruptionFilterLabel(filter: Int): String = when (filter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> "ALL"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "PRIORITY"
            NotificationManager.INTERRUPTION_FILTER_NONE -> "NONE (Total Silence)"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> "ALARMS_ONLY"
            else -> "UNKNOWN"
        }
    }
}
