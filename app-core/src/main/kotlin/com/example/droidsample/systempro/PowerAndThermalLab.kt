package com.example.droidsample.systempro

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.Executor

/**
 * Wrapper around `PowerManager` for thermal monitoring, power-save/doze inspection,
 * and timeout-guarded partial `WakeLock` management.
 */
class PowerAndThermalLab(private val context: Context) {

    private val powerManager: PowerManager? =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private var activeWakeLock: PowerManager.WakeLock? = null

    private val _wakeLockState = MutableStateFlow(
        WakeLockState(
            isHeld = false,
            tag = null,
            timeoutMs = 0L,
            acquiredAtMs = null
        )
    )
    val wakeLockState: StateFlow<WakeLockState> = _wakeLockState.asStateFlow()

    /**
     * Returns `PowerManager.currentThermalStatus` on API 29+, or `-1` when unsupported.
     */
    fun getCurrentThermalStatus(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return -1
        val pm = powerManager ?: return -1
        return getCurrentThermalStatusApi29(pm)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun getCurrentThermalStatusApi29(pm: PowerManager): Int = pm.currentThermalStatus

    /**
     * Observes `PowerManager.addThermalStatusListener` as a cold [Flow] on API 29+.
     * Emits `-1` immediately and closes on pre-API 29 devices.
     */
    fun observeThermalStatus(
        executor: Executor = Executor { it.run() }
    ): Flow<Int> = callbackFlow {
        val pm = powerManager
        if (pm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            trySend(-1)
            close()
            return@callbackFlow
        }

        val listener = registerThermalListenerApi29(pm, executor) { status ->
            trySend(status)
        }
        trySend(getCurrentThermalStatusApi29(pm))

        awaitClose {
            unregisterThermalListenerApi29(pm, listener)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun registerThermalListenerApi29(
        pm: PowerManager,
        executor: Executor,
        onStatusChanged: (Int) -> Unit
    ): PowerManager.OnThermalStatusChangedListener {
        val listener = PowerManager.OnThermalStatusChangedListener { status ->
            onStatusChanged(status)
        }
        pm.addThermalStatusListener(executor, listener)
        return listener
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun unregisterThermalListenerApi29(
        pm: PowerManager,
        listener: PowerManager.OnThermalStatusChangedListener
    ) {
        runCatching { pm.removeThermalStatusListener(listener) }
    }

    /**
     * Queries `PowerManager.getThermalHeadroom(forecastSeconds)` on API 30+.
     * Returns `null` if unsupported or if the platform returns `NaN`.
     */
    fun getThermalHeadroom(forecastSeconds: Int = 10): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val pm = powerManager ?: return null
        val clampedForecast = forecastSeconds.coerceIn(0, 60)
        val headroom = getThermalHeadroomApi30(pm, clampedForecast)
        return headroom.takeUnless { it.isNaN() }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun getThermalHeadroomApi30(pm: PowerManager, forecastSeconds: Int): Float =
        pm.getThermalHeadroom(forecastSeconds)

    fun isPowerSaveMode(): Boolean = powerManager?.isPowerSaveMode ?: false

    fun isDeviceIdleMode(): Boolean = powerManager?.isDeviceIdleMode ?: false

    fun isInteractive(): Boolean = powerManager?.isInteractive ?: false

    fun isIgnoringBatteryOptimizations(): Boolean =
        powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false

    /**
     * Acquires a non-reference-counted `PARTIAL_WAKE_LOCK` with a strict clamped timeout.
     */
    fun acquirePartialWakeLock(
        tag: String = DEFAULT_WAKELOCK_TAG,
        timeoutMs: Long = DEFAULT_WAKELOCK_TIMEOUT_MS
    ): Result<WakeLockState> {
        val pm = powerManager
            ?: return Result.failure(IllegalStateException("PowerManager unavailable"))

        val clampedTimeoutMs = timeoutMs.coerceIn(MIN_WAKELOCK_TIMEOUT_MS, MAX_WAKELOCK_TIMEOUT_MS)
        val sanitizedTag = tag.ifBlank { DEFAULT_WAKELOCK_TAG }

        releaseWakeLock()

        return runCatching {
            val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, sanitizedTag).apply {
                setReferenceCounted(false)
                acquire(clampedTimeoutMs)
            }
            activeWakeLock = lock
            val state = WakeLockState(
                isHeld = lock.isHeld,
                tag = sanitizedTag,
                timeoutMs = clampedTimeoutMs,
                acquiredAtMs = System.currentTimeMillis()
            )
            _wakeLockState.value = state
            state
        }
    }

    /**
     * Safely releases the active `WakeLock` if currently held.
     */
    fun releaseWakeLock(): WakeLockState {
        val lock = activeWakeLock
        if (lock != null) {
            runCatching {
                if (lock.isHeld) {
                    lock.release()
                }
            }
            activeWakeLock = null
        }
        val cleared = WakeLockState(
            isHeld = false,
            tag = null,
            timeoutMs = 0L,
            acquiredAtMs = null
        )
        _wakeLockState.value = cleared
        return cleared
    }

    /**
     * Builds a combined [PowerThermalSnapshot], optionally enriched with app standby bucket info.
     */
    fun buildSnapshot(
        diagnostics: ProcessAndExitDiagnostics? = null,
        forecastSeconds: Int = 10
    ): PowerThermalSnapshot {
        val status = getCurrentThermalStatus()
        val standby = diagnostics?.getAppStandbyBucket()
        return PowerThermalSnapshot(
            thermalStatus = status,
            thermalStatusName = mapThermalStatusName(status),
            thermalHeadroomSec = getThermalHeadroom(forecastSeconds),
            isPowerSaveMode = isPowerSaveMode(),
            isDeviceIdleMode = isDeviceIdleMode(),
            isInteractive = isInteractive(),
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations(),
            appStandbyBucket = standby?.bucketCode ?: -1,
            appStandbyBucketName = standby?.bucketName ?: "UNQUERIED"
        )
    }

    fun mapThermalStatusName(status: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "UNSUPPORTED_PRE_API_29"
        return when (status) {
            PowerManager.THERMAL_STATUS_NONE -> "NONE"
            PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
            PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
            PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
            PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
            else -> "UNKNOWN($status)"
        }
    }

    companion object {
        private const val DEFAULT_WAKELOCK_TAG = "DroidSample:SystemProWakeLock"
        const val MIN_WAKELOCK_TIMEOUT_MS = 1_000L
        const val DEFAULT_WAKELOCK_TIMEOUT_MS = 30_000L
        const val MAX_WAKELOCK_TIMEOUT_MS = 10 * 60 * 1_000L
    }
}
