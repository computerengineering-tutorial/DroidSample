package com.example.droidsample.ui.home

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone

/**
 * Snapshot of detected hardware metrics on the current host device.
 */
data class DeviceCapabilitySnapshot(
    val deviceModel: String,
    val manufacturer: String,
    val androidVersion: String,
    val apiLevel: Int,
    val cameraCount: Int,
    val simCount: Int,
    val sensorCount: Int,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkType: String
)

/**
 * At-a-glance hardware telemetry and device capability overview banner built on [LabSectionCard].
 */
@Composable
fun CapabilitySummaryCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snapshot = remember(context) { inspectDeviceCapabilities(context) }
    val batteryTone = when {
        snapshot.isCharging -> LabTone.SUCCESS
        snapshot.batteryPercent <= 20 -> LabTone.ERROR
        snapshot.batteryPercent <= 40 -> LabTone.WARNING
        else -> LabTone.INFO
    }

    LabSectionCard(
        title = "${snapshot.manufacturer} ${snapshot.deviceModel}".trim(),
        subtitle = "${snapshot.androidVersion} • API ${snapshot.apiLevel}",
        icon = Icons.Default.Devices,
        modifier = modifier,
        badge = {
            LabStatusBadge(
                text = snapshot.networkType,
                tone = if (snapshot.networkType == "Offline") LabTone.WARNING else LabTone.SUCCESS,
                icon = Icons.Default.Wifi,
            )
        },
    ) {
        LabMetricGrid(
            columns = 4,
            metrics = listOf(
                LabMetric(
                    label = "Cameras",
                    value = "${snapshot.cameraCount}",
                    icon = Icons.Default.CameraAlt,
                    tone = LabTone.PRIMARY,
                ),
                LabMetric(
                    label = "SIMs",
                    value = "${snapshot.simCount}",
                    icon = Icons.Default.SimCard,
                    tone = LabTone.INFO,
                ),
                LabMetric(
                    label = "Sensors",
                    value = "${snapshot.sensorCount}",
                    icon = Icons.Default.Sensors,
                    tone = LabTone.NEUTRAL,
                ),
                LabMetric(
                    label = "Battery",
                    value = "${snapshot.batteryPercent}%",
                    icon = Icons.Default.BatteryChargingFull,
                    tone = batteryTone,
                ),
            ),
        )
    }
}

/**
 * Safely inspects the host device's hardware subsystems without crashing on missing permissions.
 */
internal fun inspectDeviceCapabilities(context: Context): DeviceCapabilitySnapshot {
    val appContext = context.applicationContext

    val cameraCount = runCatching {
        val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        cameraManager?.cameraIdList?.size ?: 0
    }.getOrDefault(0)

    val simCount = runCatching {
        val telephonyManager = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            telephonyManager?.activeModemCount ?: 1
        } else {
            val subManager = appContext.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            subManager?.activeSubscriptionInfoCount ?: 1
        }
    }.getOrDefault(1)

    val sensorCount = runCatching {
        val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sensorManager?.getSensorList(Sensor.TYPE_ALL)?.size ?: 0
    }.getOrDefault(0)

    var batteryPct = 100
    var isCharging = false
    runCatching {
        val batteryStatus = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (batteryStatus != null) {
            val level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                batteryPct = ((level / scale.toFloat()) * 100).toInt()
            }
            val status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }
    }

    var networkType = "Offline"
    runCatching {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(network)
        if (caps != null) {
            networkType = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                else -> "Connected"
            }
        }
    }

    return DeviceCapabilitySnapshot(
        deviceModel = Build.MODEL ?: "Android Device",
        manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() } ?: "",
        androidVersion = "Android ${Build.VERSION.RELEASE}",
        apiLevel = Build.VERSION.SDK_INT,
        cameraCount = cameraCount,
        simCount = simCount,
        sensorCount = sensorCount,
        batteryPercent = batteryPct,
        isCharging = isCharging,
        networkType = networkType,
    )
}
