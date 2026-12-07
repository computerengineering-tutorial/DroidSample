package com.example.droidsample.ui.surfaces

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.glance.appwidget.updateAll
import com.example.droidsample.surfaces.AppShortcutsManager
import com.example.droidsample.surfaces.DeviceStatusGlanceWidget
import com.example.droidsample.surfaces.DeviceStatusTelemetryReader
import com.example.droidsample.surfaces.WidgetTelemetrySnapshot
import com.example.droidsample.surfaces.requestPinGlanceWidget
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch

/**
 * Interactive tab for previewing the Glance widget, inspecting live telemetry, and triggering widget actions.
 */
@Composable
internal fun GlanceWidgetTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf(DeviceStatusTelemetryReader.readSnapshot(context)) }
    var activeWidgetCount by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }

    val phonePermissionState = rememberLabPermissionState(
        permissions = listOf(Manifest.permission.READ_PHONE_STATE),
    ) { results ->
        val granted = results[Manifest.permission.READ_PHONE_STATE] == true
        snapshot = DeviceStatusTelemetryReader.readSnapshot(context)
        onShowMessage(if (granted) "READ_PHONE_STATE granted; SIM count refreshed." else "READ_PHONE_STATE denied; SIM count defaults to 0.")
    }

    suspend fun refreshTelemetryAndWidgets(pushUpdate: Boolean) {
        isRefreshing = true
        try {
            snapshot = DeviceStatusTelemetryReader.readSnapshot(context)
            val ids = runCatching {
                androidx.glance.appwidget.GlanceAppWidgetManager(context).getGlanceIds(DeviceStatusGlanceWidget::class.java)
            }.getOrDefault(emptyList())
            activeWidgetCount = ids.size
            if (pushUpdate) {
                runCatching { DeviceStatusGlanceWidget().updateAll(context) }
                    .onSuccess { onShowMessage("Telemetry refreshed and ${ids.size} widget(s) updated.") }
                    .onFailure { onShowMessage("Telemetry refreshed; widget update failed: ${it.message}") }
            }
        } finally {
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) { refreshTelemetryAndWidgets(pushUpdate = false) }

    LabTabPage(modifier = modifier) {
        if (!phonePermissionState.allGranted) {
            item {
                LabPermissionBanner(
                    state = phonePermissionState,
                    title = "Phone State Permission (Optional)",
                    description = "READ_PHONE_STATE is not granted; SIM count falls back to 0 safely.",
                    optional = true,
                    actionLabel = "Grant",
                )
            }
        }

        item {
            LabMetricCard(
                title = "Widget Telemetry",
                columns = 2,
                metrics = listOf(
                    LabMetric("Battery", "${snapshot.batteryPercent}%", if (snapshot.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd, if (snapshot.batteryPercent > 20) LabTone.SUCCESS else LabTone.WARNING),
                    LabMetric("Network", snapshot.networkType, Icons.Default.Wifi, LabTone.INFO),
                    LabMetric("Active SIMs", "${snapshot.activeSimCount}", Icons.Default.SimCard, LabTone.PRIMARY),
                    LabMetric("Widgets", "$activeWidgetCount active", Icons.Default.Widgets, if (activeWidgetCount > 0) LabTone.SUCCESS else LabTone.NEUTRAL),
                ),
            )
        }

        item {
            GlanceWidgetPreviewCard(
                snapshot = snapshot,
                activeWidgetCount = activeWidgetCount,
                onRefreshClick = { coroutineScope.launch { refreshTelemetryAndWidgets(pushUpdate = true) } },
            )
        }

        item {
            LabSectionCard(
                title = "DeviceStatusTelemetryReader",
                icon = if (snapshot.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
            ) {
                LinearProgressIndicator(
                    progress = { snapshot.batteryPercent.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                LabKeyValueList(
                    "Battery" to "${snapshot.batteryPercent}% (${if (snapshot.isCharging) "Charging" else "Discharging"})",
                    "Network Transport" to snapshot.networkType,
                    "Active SIMs" to "${snapshot.activeSimCount}",
                    "Updated" to snapshot.updatedAtFormatted,
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(title = "Widget Controls", icon = Icons.Default.Tune) {
                LabActionRow(
                    listOf(
                        LabAction(
                            if (isRefreshing) "Updating..." else "Refresh & Update All",
                            { coroutineScope.launch { refreshTelemetryAndWidgets(pushUpdate = true) } },
                            Icons.Default.Refresh,
                            enabled = !isRefreshing,
                        ),
                        LabAction("Pin Glance Widget", {
                            coroutineScope.launch {
                                requestPinGlanceWidget(context = context)
                                    .onSuccess { requested ->
                                        onShowMessage(
                                            if (requested) "Pin widget request sent to launcher."
                                            else "Pinning Glance widgets requires Android 8.0+ (API 26+) and a supported launcher.",
                                        )
                                    }
                                    .onFailure { onShowMessage("Failed to pin widget: ${it.message ?: "Unknown error"}") }
                            }
                        }, Icons.Default.PushPin, LabActionStyle.TONAL),
                        LabAction("Launch Deep Link", {
                            val intent = AppShortcutsManager.buildDeepLinkIntent(context, "surfaces")
                            runCatching { context.startActivity(intent) }
                                .onFailure { onShowMessage("Could not open deep link: ${it.message ?: "No handler"}") }
                        }, Icons.AutoMirrored.Filled.Launch, LabActionStyle.OUTLINED),
                    ),
                )
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    LabBanner(message = "Pinning AppWidgets requires Android 8.0 (API 26+).", tone = LabTone.INFO)
                }
            }
        }
    }
}

/**
 * Section card showing a live preview of the Glance widget from [snapshot] and [activeWidgetCount].
 */
@Composable
private fun GlanceWidgetPreviewCard(
    snapshot: WidgetTelemetrySnapshot,
    activeWidgetCount: Int,
    onRefreshClick: () -> Unit,
) {
    LabSectionCard(
        title = "Glance Widget Preview",
        badge = { LabStatusBadge("$activeWidgetCount active", tone = if (activeWidgetCount > 0) LabTone.SUCCESS else LabTone.NEUTRAL) },
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = DroidSpacing.xs,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(DroidSpacing.md),
                verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "DroidSample",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    LabQuickActions("Refresh" to onRefreshClick, style = LabActionStyle.TONAL)
                }
                Text(
                    text = "Battery: ${snapshot.batteryPercent}% (${if (snapshot.isCharging) "Charging" else "Discharging"})",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Network: ${snapshot.networkType} | SIMs: ${snapshot.activeSimCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Updated ${snapshot.updatedAtFormatted} • Tap to open",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
