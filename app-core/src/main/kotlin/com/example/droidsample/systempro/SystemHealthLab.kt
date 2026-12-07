package com.example.droidsample.systempro

import android.content.Context
import android.os.Build
import android.os.CpuHeadroomParams
import android.os.GpuHeadroomParams
import android.os.OutcomeReceiver
import android.os.PowerMonitor
import android.os.PowerMonitorReadings
import android.os.Process
import android.os.health.HealthStats
import android.os.health.PackageHealthStats
import android.os.health.PidHealthStats
import android.os.health.ProcessHealthStats
import android.os.health.SystemHealthManager
import android.os.health.UidHealthStats
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor

/**
 * Diagnostics wrapper for `android.os.health.SystemHealthManager`, `HealthStats`,
 * `PowerMonitor` (API 35+), and CPU/GPU headroom APIs (API 36+).
 */
class SystemHealthLab(private val context: Context) {

    private val healthManager: SystemHealthManager? =
        context.getSystemService(Context.SYSTEM_HEALTH_SERVICE) as? SystemHealthManager

    private val mainExecutor: Executor = Executor { runnable ->
        android.os.Handler(context.mainLooper).post(runnable)
    }

    /**
     * Captures a [SystemHealthSnapshot] via `SystemHealthManager.takeMyUidSnapshot()` and
     * inspects `UidHealthStats`, `PackageHealthStats`, `PidHealthStats`, and `ProcessHealthStats`.
     */
    fun takeMyUidHealthSnapshot(): DiagnosticOutcome<SystemHealthSnapshot> {
        val manager = healthManager
            ?: return DiagnosticOutcome.Error("SystemHealthManager unavailable")
        return runCatching {
            val stats = manager.takeMyUidSnapshot()
            // Exercise takeUidSnapshot and takeUidSnapshots for self UID as well
            val uid = Process.myUid()
            runCatching { manager.takeUidSnapshot(uid) }
            runCatching { manager.takeUidSnapshots(intArrayOf(uid)) }

            val userCpu = readMeasurement(stats, UidHealthStats.MEASUREMENT_USER_CPU_TIME_MS)
            val systemCpu = readMeasurement(stats, UidHealthStats.MEASUREMENT_SYSTEM_CPU_TIME_MS)
            val wifiRx = readMeasurement(stats, UidHealthStats.MEASUREMENT_WIFI_RX_BYTES)
            val wifiTx = readMeasurement(stats, UidHealthStats.MEASUREMENT_WIFI_TX_BYTES)
            val mobileRx = readMeasurement(stats, UidHealthStats.MEASUREMENT_MOBILE_RX_BYTES)
            val mobileTx = readMeasurement(stats, UidHealthStats.MEASUREMENT_MOBILE_TX_BYTES)

            val wakelocks = if (stats.hasTimers(UidHealthStats.TIMERS_WAKELOCKS_PARTIAL)) {
                stats.getTimers(UidHealthStats.TIMERS_WAKELOCKS_PARTIAL)
            } else {
                emptyMap()
            }
            val wakelockTimeMs = wakelocks.values.sumOf { it.time }

            val jobsCount = if (stats.hasTimers(UidHealthStats.TIMERS_JOBS)) {
                stats.getTimers(UidHealthStats.TIMERS_JOBS).size
            } else {
                0
            }
            val sensorsCount = if (stats.hasTimers(UidHealthStats.TIMERS_SENSORS)) {
                stats.getTimers(UidHealthStats.TIMERS_SENSORS).size
            } else {
                0
            }
            val fgTimer = if (stats.hasTimer(UidHealthStats.TIMER_FOREGROUND_ACTIVITY)) {
                stats.getTimer(UidHealthStats.TIMER_FOREGROUND_ACTIVITY)
            } else {
                null
            }

            val pkgStats = if (stats.hasStats(UidHealthStats.STATS_PACKAGES)) {
                stats.getStats(UidHealthStats.STATS_PACKAGES)
            } else {
                emptyMap()
            }
            // Touch PackageHealthStats, PidHealthStats, ProcessHealthStats keys for completeness
            pkgStats.values.firstOrNull()?.let { pkg ->
                if (pkg.hasStats(PackageHealthStats.STATS_SERVICES)) {
                    pkg.getStats(PackageHealthStats.STATS_SERVICES)
                }
            }
            val pidStats = if (stats.hasStats(UidHealthStats.STATS_PIDS)) {
                stats.getStats(UidHealthStats.STATS_PIDS)
            } else {
                emptyMap()
            }
            pidStats.values.firstOrNull()?.let { pid ->
                if (pid.hasMeasurement(PidHealthStats.MEASUREMENT_WAKE_SUM_MS)) {
                    pid.getMeasurement(PidHealthStats.MEASUREMENT_WAKE_SUM_MS)
                }
            }
            val procStats = if (stats.hasStats(UidHealthStats.STATS_PROCESSES)) {
                stats.getStats(UidHealthStats.STATS_PROCESSES)
            } else {
                emptyMap()
            }
            procStats.values.firstOrNull()?.let { proc ->
                if (proc.hasMeasurement(ProcessHealthStats.MEASUREMENT_USER_TIME_MS)) {
                    proc.getMeasurement(ProcessHealthStats.MEASUREMENT_USER_TIME_MS)
                }
            }

            SystemHealthSnapshot(
                dataType = stats.dataType ?: "UidHealthStats",
                userCpuTimeMs = userCpu,
                systemCpuTimeMs = systemCpu,
                wifiRxBytes = wifiRx,
                wifiTxBytes = wifiTx,
                mobileRxBytes = mobileRx,
                mobileTxBytes = mobileTx,
                partialWakelockCount = wakelocks.size,
                partialWakelockTimeMs = wakelockTimeMs,
                jobTimerCount = jobsCount,
                sensorTimerCount = sensorsCount,
                foregroundActivityCount = fgTimer?.count ?: 0,
                foregroundActivityTimeMs = fgTimer?.time ?: 0L,
                packageStatsCount = pkgStats.size,
                pidStatsCount = pidStats.size,
                processStatsCount = procStats.size,
            )
        }.fold(
            onSuccess = { DiagnosticOutcome.Available(it) },
            onFailure = { DiagnosticOutcome.Error(it.message ?: "Failed to read HealthStats") }
        )
    }

    private fun readMeasurement(stats: HealthStats, key: Int): Long {
        return if (stats.hasMeasurement(key)) stats.getMeasurement(key) else 0L
    }

    /**
     * Queries supported `PowerMonitor` rails and their latest readings on API 35+.
     */
    fun queryPowerMonitors(onResult: (DiagnosticOutcome<List<PowerMonitorRecord>>) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            onResult(
                DiagnosticOutcome.UnsupportedApi(
                    minApi = Build.VERSION_CODES.VANILLA_ICE_CREAM,
                    feature = "PowerMonitor"
                )
            )
            return
        }
        val manager = healthManager ?: run {
            onResult(DiagnosticOutcome.Error("SystemHealthManager unavailable"))
            return
        }
        queryPowerMonitorsApi35(manager, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun queryPowerMonitorsApi35(
        manager: SystemHealthManager,
        onResult: (DiagnosticOutcome<List<PowerMonitorRecord>>) -> Unit
    ) {
        runCatching {
            manager.getSupportedPowerMonitors(mainExecutor) { monitors ->
                if (monitors.isEmpty()) {
                    onResult(DiagnosticOutcome.Available(emptyList()))
                    return@getSupportedPowerMonitors
                }
                manager.getPowerMonitorReadings(
                    monitors,
                    mainExecutor,
                    object : OutcomeReceiver<PowerMonitorReadings, RuntimeException> {
                        override fun onResult(readings: PowerMonitorReadings) {
                            val mapped = monitors.map { monitor ->
                                val typeLabel = when (monitor.type) {
                                    PowerMonitor.POWER_MONITOR_TYPE_CONSUMER -> "CONSUMER"
                                    PowerMonitor.POWER_MONITOR_TYPE_MEASUREMENT -> "MEASUREMENT"
                                    else -> "TYPE_${monitor.type}"
                                }
                                PowerMonitorRecord(
                                    name = monitor.name,
                                    typeLabel = typeLabel,
                                    consumedEnergyUws = readings.getConsumedEnergy(monitor),
                                    timestampMs = readings.getTimestampMillis(monitor),
                                )
                            }
                            onResult(DiagnosticOutcome.Available(mapped))
                        }

                        override fun onError(error: RuntimeException) {
                            onResult(DiagnosticOutcome.Error(error.message ?: "PowerMonitorReadings error"))
                        }
                    }
                )
            }
        }.onFailure { err ->
            onResult(DiagnosticOutcome.Error(err.message ?: "Failed to query PowerMonitor"))
        }
    }

    /**
     * Samples CPU and GPU headroom and window/interval capabilities on API 36+.
     */
    fun sampleHeadroom(): HeadroomSnapshot {
        if (Build.VERSION.SDK_INT < 36) {
            return HeadroomSnapshot(
                supported = false,
                cpuHeadroom = null,
                cpuWindowRangeMs = "API 36+",
                cpuMinIntervalMs = -1L,
                maxCpuTidsSize = 0,
                gpuHeadroom = null,
                gpuWindowRangeMs = "API 36+",
                gpuMinIntervalMs = -1L,
                error = "CPU/GPU headroom requires Android 16 (API 36+)"
            )
        }
        val manager = healthManager ?: return HeadroomSnapshot(
            supported = true,
            cpuHeadroom = null,
            cpuWindowRangeMs = "Unavailable",
            cpuMinIntervalMs = -1L,
            maxCpuTidsSize = 0,
            gpuHeadroom = null,
            gpuWindowRangeMs = "Unavailable",
            gpuMinIntervalMs = -1L,
            error = "SystemHealthManager unavailable"
        )
        return sampleHeadroomApi36(manager)
    }

    @RequiresApi(36)
    private fun sampleHeadroomApi36(manager: SystemHealthManager): HeadroomSnapshot {
        return runCatching {
            val cpuRange = manager.cpuHeadroomCalculationWindowRange
            val cpuMinInterval = manager.cpuHeadroomMinIntervalMillis
            val maxTids = manager.maxCpuHeadroomTidsSize
            val gpuRange = manager.gpuHeadroomCalculationWindowRange
            val gpuMinInterval = manager.gpuHeadroomMinIntervalMillis

            val cpuParams = CpuHeadroomParams.Builder()
                .setCalculationType(CpuHeadroomParams.CPU_HEADROOM_CALCULATION_TYPE_AVERAGE)
                .setCalculationWindowMillis(cpuRange.first)
                .build()
            val gpuParams = GpuHeadroomParams.Builder()
                .setCalculationType(GpuHeadroomParams.GPU_HEADROOM_CALCULATION_TYPE_AVERAGE)
                .setCalculationWindowMillis(gpuRange.first)
                .build()

            val cpuHeadroom = runCatching { manager.getCpuHeadroom(cpuParams) }.getOrNull()?.takeUnless { it.isNaN() }
            val gpuHeadroom = runCatching { manager.getGpuHeadroom(gpuParams) }.getOrNull()?.takeUnless { it.isNaN() }

            HeadroomSnapshot(
                supported = true,
                cpuHeadroom = cpuHeadroom,
                cpuWindowRangeMs = "${cpuRange.first}..${cpuRange.second} ms",
                cpuMinIntervalMs = cpuMinInterval,
                maxCpuTidsSize = maxTids,
                gpuHeadroom = gpuHeadroom,
                gpuWindowRangeMs = "${gpuRange.first}..${gpuRange.second} ms",
                gpuMinIntervalMs = gpuMinInterval,
            )
        }.getOrElse { err ->
            HeadroomSnapshot(
                supported = true,
                cpuHeadroom = null,
                cpuWindowRangeMs = "Error",
                cpuMinIntervalMs = -1L,
                maxCpuTidsSize = 0,
                gpuHeadroom = null,
                gpuWindowRangeMs = "Error",
                gpuMinIntervalMs = -1L,
                error = err.message ?: err::class.java.simpleName
            )
        }
    }
}
