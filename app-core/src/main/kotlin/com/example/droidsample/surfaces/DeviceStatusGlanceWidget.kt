package com.example.droidsample.surfaces

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.telephony.SubscriptionManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Glance AppWidget displaying live battery, network transport, active SIM count,
 * and a quick-launch deep-link action into DroidSample.
 */
class DeviceStatusGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = DeviceStatusTelemetryReader.readSnapshot(context)
        val launchAction = buildDeepLinkLaunchAction(context)

        provideContent {
            GlanceTheme {
                DeviceStatusWidgetContent(
                    snapshot = snapshot,
                    launchAction = launchAction,
                )
            }
        }
    }

    private fun buildDeepLinkLaunchAction(context: Context): Action {
        val deepLinkIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("droidsample://route/surfaces"),
        ).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val resolved = deepLinkIntent.resolveActivity(context.packageManager)
        val targetIntent = if (resolved != null) {
            deepLinkIntent
        } else {
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP) }
                ?: deepLinkIntent
        }
        return actionStartActivity(targetIntent)
    }
}

/**
 * Renders the Glance widget layout displaying [snapshot] telemetry and invoking [launchAction] on tap.
 */
@Composable
private fun DeviceStatusWidgetContent(
    snapshot: WidgetTelemetrySnapshot,
    launchAction: Action,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .padding(12.dp)
            .clickable(launchAction),
        verticalAlignment = Alignment.Top,
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "DroidSample",
                style = TextStyle(
                    color = GlanceTheme.colors.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = "Refresh",
                style = TextStyle(
                    color = GlanceTheme.colors.secondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = GlanceModifier
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .clickable(actionRunCallback<RefreshDeviceStatusAction>()),
            )
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        val chargingLabel = if (snapshot.isCharging) "Charging" else "Discharging"
        Text(
            text = "Battery: ${snapshot.batteryPercent}% ($chargingLabel)",
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 13.sp,
            ),
        )

        Spacer(modifier = GlanceModifier.height(2.dp))

        Text(
            text = "Network: ${snapshot.networkType} | SIMs: ${snapshot.activeSimCount}",
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 12.sp,
            ),
        )

        Spacer(modifier = GlanceModifier.defaultWeight())

        Text(
            text = "Updated ${snapshot.updatedAtFormatted} • Tap to open",
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp,
            ),
        )
    }
}

/**
 * Glance [ActionCallback] that triggers an immediate refresh of the widget instance.
 */
class RefreshDeviceStatusAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        DeviceStatusGlanceWidget().update(context, glanceId)
    }
}

/**
 * AppWidgetReceiver hosting [DeviceStatusGlanceWidget].
 */
class DeviceStatusGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DeviceStatusGlanceWidget()
}

/**
 * Requests the system launcher to pin [DeviceStatusGlanceWidget] to the home screen.
 *
 * Returns `Result.success(false)` on API levels below 26 or launchers that do not support pinning.
 */
suspend fun requestPinGlanceWidget(
    context: Context,
    successCallback: PendingIntent? = null,
): Result<Boolean> = runCatching {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        return@runCatching false
    }
    GlanceAppWidgetManager(context).requestPinGlanceAppWidget(
        receiver = DeviceStatusGlanceWidgetReceiver::class.java,
        preview = DeviceStatusGlanceWidget(),
        successCallback = successCallback,
    )
}

/**
 * Reads live battery, network transport, and SIM telemetry safely for widget rendering.
 */
object DeviceStatusTelemetryReader {

    fun readSnapshot(context: Context): WidgetTelemetrySnapshot {
        val (batteryPercent, isCharging) = readBatteryState(context)
        val networkType = readNetworkTransport(context)
        val activeSimCount = readActiveSimCount(context)
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        return WidgetTelemetrySnapshot(
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            networkType = networkType,
            activeSimCount = activeSimCount,
            updatedAtFormatted = timestamp,
        )
    }

    private fun readBatteryState(context: Context): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return 0 to false
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return percent.coerceIn(0, 100) to charging
    }

    private fun readNetworkTransport(context: Context): String {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return "Unavailable"
        return try {
            val network = cm.activeNetwork ?: return "Offline"
            val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
                else -> "Connected"
            }
        } catch (_: SecurityException) {
            "Permission required"
        }
    }

    private fun readActiveSimCount(context: Context): Int {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return 0

        val subManager = context.getSystemService(SubscriptionManager::class.java) ?: return 0
        return try {
            subManager.activeSubscriptionInfoCount
        } catch (_: SecurityException) {
            0
        }
    }
}
