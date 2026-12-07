package com.example.droidsample.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Detailed snapshot of current device battery and power states.
 */
data class BatterySnapshot(
    val level: Int = -1,
    val scale: Int = 100,
    val percentage: Int = 0,
    val isCharging: Boolean = false,
    val pluggedSource: String = "Unplugged",
    val health: String = "Unknown",
    val temperatureCelsius: Double = 0.0,
    val voltageMv: Int = 0,
    val technology: String = "Li-ion",
    val present: Boolean = true,
    val isPowerSaveMode: Boolean = false,
    val isDeviceIdleMode: Boolean = false,
    val capacityPercent: Int = 0,
    val currentNowUa: Long = 0L,
    val currentAverageUa: Long = 0L
)

/**
 * Extended thermal, standby, discharge prediction, and charging-telemetry snapshot
 * gathered from [PowerManager] and [BatteryManager] across API 28–36.
 *
 * @property thermalStatus Current thermal status label (API 29+).
 * @property thermalHeadroom10s Predicted thermal headroom over 10s (API 30+, `NaN` if unavailable).
 * @property thermalThresholds Summary of thermal headroom thresholds (API 35+).
 * @property dischargePrediction Formatted remaining battery discharge prediction (API 31+).
 * @property isPredictionPersonalized Whether discharge prediction is personalized (API 31+).
 * @property isLowPowerStandbyEnabled Whether Low Power Standby is enabled (API 33+).
 * @property isExemptFromLowPowerStandby Whether app is exempt from Low Power Standby (API 33+).
 * @property isAllowedInLowPowerStandby Whether app is allowed in Low Power Standby (API 34+).
 * @property locationPowerSaveMode Location power save mode label (API 28+).
 * @property sustainedPerformanceSupported Whether sustained performance mode is supported.
 * @property chargeTimeRemainingMs Estimated charge time remaining in ms (`-1` if unavailable, API 28+).
 * @property cycleCount Battery cycle count from sticky intent (`-1` if unavailable, API 34+).
 * @property chargingStatusRaw Charging status code from sticky intent (`-1` if unavailable, API 34+).
 * @property capacityLevelLabel Capacity level label from sticky intent (API 36+).
 */
data class ThermalAndStandbySnapshot(
    val thermalStatus: String,
    val thermalHeadroom10s: Float,
    val thermalThresholds: String,
    val dischargePrediction: String,
    val isPredictionPersonalized: Boolean,
    val isLowPowerStandbyEnabled: Boolean,
    val isExemptFromLowPowerStandby: Boolean,
    val isAllowedInLowPowerStandby: Boolean,
    val locationPowerSaveMode: String,
    val sustainedPerformanceSupported: Boolean,
    val chargeTimeRemainingMs: Long,
    val cycleCount: Int,
    val chargingStatusRaw: Int,
    val capacityLevelLabel: String,
)

/**
 * Snapshot of [SystemClock] monotonic, uptime, thread, GNSS, and network clocks.
 *
 * @property uptimeMillis Milliseconds since boot excluding deep sleep.
 * @property uptimeNanos Nanoseconds since boot excluding deep sleep (API 34+ or scaled).
 * @property elapsedRealtimeMs Milliseconds since boot including deep sleep.
 * @property elapsedRealtimeNanos Nanoseconds since boot including deep sleep.
 * @property threadTimeMillis CPU time consumed by the current thread in milliseconds.
 * @property gnssClockSummary Current GNSS time clock ISO string or status (API 29+).
 * @property networkClockSummary Current Network time clock ISO string or status (API 33+).
 */
data class SystemClockSnapshot(
    val uptimeMillis: Long,
    val uptimeNanos: Long,
    val elapsedRealtimeMs: Long,
    val elapsedRealtimeNanos: Long,
    val threadTimeMillis: Long,
    val gnssClockSummary: String,
    val networkClockSummary: String,
)

/**
 * Helper manager interfacing with Android's BatteryManager and PowerManager.
 */
object PowerBatteryManager {

    /**
     * Pure function to calculate battery percentage.
     */
    fun calculatePercentage(level: Int, scale: Int): Int {
        if (scale <= 0 || level < 0) return 0
        return ((level.toFloat() / scale.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    /**
     * Decodes temperature reported in tenths of a degree Celsius.
     */
    fun convertTemperature(rawTenths: Int): Double {
        return rawTenths / 10.0
    }

    /**
     * Converts battery health integer code to human readable description.
     */
    fun parseHealth(healthCode: Int): String {
        return when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Unspecified Failure"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
    }

    /**
     * Converts plugged status integer code to power source name.
     */
    fun parsePlugged(pluggedCode: Int): String {
        return when (pluggedCode) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Port"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Dock"
            0 -> "Unplugged (Battery)"
            else -> "Other ($pluggedCode)"
        }
    }

    /**
     * Retrieves instantaneous battery snapshot using sticky Intent.ACTION_BATTERY_CHANGED broadcast.
     */
    fun getBatterySnapshot(context: Context): BatterySnapshot {
        val batteryIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        return parseBatteryIntent(context, batteryIntent)
    }

    /**
     * Returns a real-time reactive Flow of [BatterySnapshot].
     */
    fun observeBattery(context: Context): Flow<BatterySnapshot> = callbackFlow {
        // Emit initial snapshot
        trySend(getBatterySnapshot(context))

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                    trySend(parseBatteryIntent(context, intent))
                }
            }
        }

        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        awaitClose {
            try {
                context.unregisterReceiver(receiver)
            } catch (e: Exception) {
                // Receiver might already be unregistered
            }
        }
    }

    /**
     * Decodes Intent.ACTION_BATTERY_CHANGED intent into [BatterySnapshot].
     */
    fun parseBatteryIntent(context: Context, intent: Intent?): BatterySnapshot {
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percentage = calculatePercentage(level, scale)

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        val pluggedCode = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val pluggedSource = parsePlugged(pluggedCode)

        val healthCode = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val health = parseHealth(healthCode)

        val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val temperature = convertTemperature(rawTemp)

        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"
        val present = intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true

        // PowerManager info
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSaveMode = powerManager?.isPowerSaveMode ?: false
        val isDeviceIdleMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            powerManager?.isDeviceIdleMode ?: false
        } else false

        // BatteryManager system service properties
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val capacity = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: percentage
        val currentNow = batteryManager?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0L
        val currentAvg = batteryManager?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE) ?: 0L

        return BatterySnapshot(
            level = level,
            scale = scale,
            percentage = percentage,
            isCharging = isCharging,
            pluggedSource = pluggedSource,
            health = health,
            temperatureCelsius = temperature,
            voltageMv = voltage,
            technology = technology,
            present = present,
            isPowerSaveMode = isPowerSaveMode,
            isDeviceIdleMode = isDeviceIdleMode,
            capacityPercent = capacity,
            currentNowUa = currentNow,
            currentAverageUa = currentAvg
        )
    }

    /**
     * Collects thermal headroom, discharge prediction, Low Power Standby, and extended
     * [BatteryManager] telemetry across API 28–36.
     */
    fun getThermalAndStandbySnapshot(context: Context): ThermalAndStandbySnapshot {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val stickyIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            describeThermalStatus(powerManager.currentThermalStatus)
        } else {
            "Unavailable (< API 29)"
        }

        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && powerManager != null) {
            try {
                powerManager.getThermalHeadroom(10)
            } catch (_: Exception) {
                Float.NaN
            }
        } else {
            Float.NaN
        }

        val thresholds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && powerManager != null) {
            try {
                powerManager.thermalHeadroomThresholds.entries.joinToString(", ") { (k, v) ->
                    "${describeThermalStatus(k)}=${"%.2f".format(v)}"
                }.ifEmpty { "None" }
            } catch (_: Exception) {
                "Unavailable"
            }
        } else {
            "API 35+ required"
        }

        val prediction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && powerManager != null) {
            try {
                val dur = powerManager.batteryDischargePrediction
                if (dur != null) "${dur.toMinutes()} min" else "Unavailable"
            } catch (_: Exception) {
                "Unavailable"
            }
        } else {
            "API 31+ required"
        }

        val personalized = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && powerManager != null) {
            try {
                powerManager.isBatteryDischargePredictionPersonalized
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        val lowPowerStandbyEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && powerManager != null) {
            powerManager.isLowPowerStandbyEnabled
        } else {
            false
        }

        val exemptFromStandby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && powerManager != null) {
            powerManager.isExemptFromLowPowerStandby
        } else {
            false
        }

        val allowedInStandby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && powerManager != null) {
            powerManager.isAllowedInLowPowerStandby(context.packageName)
        } else {
            false
        }

        val locationMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && powerManager != null) {
            when (powerManager.locationPowerSaveMode) {
                PowerManager.LOCATION_MODE_NO_CHANGE -> "NO_CHANGE"
                PowerManager.LOCATION_MODE_GPS_DISABLED_WHEN_SCREEN_OFF -> "GPS_OFF_SCREEN_OFF"
                PowerManager.LOCATION_MODE_ALL_DISABLED_WHEN_SCREEN_OFF -> "ALL_OFF_SCREEN_OFF"
                PowerManager.LOCATION_MODE_FOREGROUND_ONLY -> "FOREGROUND_ONLY"
                PowerManager.LOCATION_MODE_THROTTLE_REQUESTS_WHEN_SCREEN_OFF -> "THROTTLE_SCREEN_OFF"
                else -> "MODE_${powerManager.locationPowerSaveMode}"
            }
        } else {
            "API 28+ required"
        }

        val chargeTimeMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && batteryManager != null) {
            try {
                batteryManager.computeChargeTimeRemaining()
            } catch (_: Exception) {
                -1L
            }
        } else {
            -1L
        }

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            stickyIntent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1
        } else {
            -1
        }

        val chargingStatusRaw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            stickyIntent?.getIntExtra(BatteryManager.EXTRA_CHARGING_STATUS, -1) ?: -1
        } else {
            -1
        }

        val capacityLevelLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            when (stickyIntent?.getIntExtra(BatteryManager.EXTRA_CAPACITY_LEVEL, BatteryManager.BATTERY_CAPACITY_LEVEL_UNKNOWN)) {
                BatteryManager.BATTERY_CAPACITY_LEVEL_CRITICAL -> "CRITICAL"
                BatteryManager.BATTERY_CAPACITY_LEVEL_LOW -> "LOW"
                BatteryManager.BATTERY_CAPACITY_LEVEL_NORMAL -> "NORMAL"
                BatteryManager.BATTERY_CAPACITY_LEVEL_HIGH -> "HIGH"
                BatteryManager.BATTERY_CAPACITY_LEVEL_FULL -> "FULL"
                BatteryManager.BATTERY_CAPACITY_LEVEL_UNSUPPORTED -> "UNSUPPORTED"
                else -> "UNKNOWN"
            }
        } else {
            "API 36+ required"
        }

        return ThermalAndStandbySnapshot(
            thermalStatus = thermalStatus,
            thermalHeadroom10s = headroom,
            thermalThresholds = thresholds,
            dischargePrediction = prediction,
            isPredictionPersonalized = personalized,
            isLowPowerStandbyEnabled = lowPowerStandbyEnabled,
            isExemptFromLowPowerStandby = exemptFromStandby,
            isAllowedInLowPowerStandby = allowedInStandby,
            locationPowerSaveMode = locationMode,
            sustainedPerformanceSupported = powerManager?.isSustainedPerformanceModeSupported ?: false,
            chargeTimeRemainingMs = chargeTimeMs,
            cycleCount = cycleCount,
            chargingStatusRaw = chargingStatusRaw,
            capacityLevelLabel = capacityLevelLabel,
        )
    }

    /**
     * Observes live thermal status (API 29+) and thermal headroom (API 36+) changes.
     */
    fun observeThermalHeadroom(context: Context): Flow<String> = callbackFlow {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            trySend("Thermal listener unavailable (< API 29)")
            awaitClose { }
            return@callbackFlow
        }

        val statusListener = PowerManager.OnThermalStatusChangedListener { status ->
            trySend("Thermal status changed: ${describeThermalStatus(status)}")
        }
        powerManager.addThermalStatusListener(context.mainExecutor, statusListener)

        val headroomListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            PowerManager.OnThermalHeadroomChangedListener { headroom, forecast, _, _ ->
                trySend("Headroom=${"%.2f".format(headroom)}, Forecast=${"%.2f".format(forecast)}")
            }.also { listener ->
                try {
                    powerManager.addThermalHeadroomListener(context.mainExecutor, listener)
                } catch (_: Exception) {
                    // Device may not support headroom listener
                }
            }
        } else {
            null
        }

        awaitClose {
            try {
                powerManager.removeThermalStatusListener(statusListener)
            } catch (_: Exception) {
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && headroomListener != null) {
                try {
                    powerManager.removeThermalHeadroomListener(headroomListener)
                } catch (_: Exception) {
                }
            }
        }
    }

    /**
     * Reads [SystemClock] monotonic, uptime, thread, GNSS (API 29+), and network (API 33+) clocks.
     */
    fun getSystemClockSnapshot(): SystemClockSnapshot {
        val uptimeMs = SystemClock.uptimeMillis()
        val uptimeNs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            SystemClock.uptimeNanos()
        } else {
            uptimeMs * 1_000_000L
        }
        val gnssSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                SystemClock.currentGnssTimeClock().instant().toString()
            } catch (e: Exception) {
                "Unavailable (${e.javaClass.simpleName})"
            }
        } else {
            "API 29+ required"
        }
        val networkSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                SystemClock.currentNetworkTimeClock().instant().toString()
            } catch (e: Exception) {
                "Unavailable (${e.javaClass.simpleName})"
            }
        } else {
            "API 33+ required"
        }

        return SystemClockSnapshot(
            uptimeMillis = uptimeMs,
            uptimeNanos = uptimeNs,
            elapsedRealtimeMs = SystemClock.elapsedRealtime(),
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
            threadTimeMillis = SystemClock.currentThreadTimeMillis(),
            gnssClockSummary = gnssSummary,
            networkClockSummary = networkSummary,
        )
    }

    private fun describeThermalStatus(status: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "UNKNOWN"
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
}
