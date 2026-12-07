package com.example.droidsample.ui.surfaces

import android.Manifest
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.surfaces.AppShortcutsManager
import com.example.droidsample.surfaces.AppWidgetHostLab
import com.example.droidsample.surfaces.AppWidgetProviderSummary
import com.example.droidsample.surfaces.DeviceStatusGlanceWidget
import com.example.droidsample.surfaces.DeviceStatusGlanceWidgetReceiver
import com.example.droidsample.surfaces.DeviceStatusTelemetryReader
import com.example.droidsample.surfaces.WidgetTelemetrySnapshot
import com.example.droidsample.surfaces.requestPinGlanceWidget
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.launch

/**
 * Interactive tab for previewing the Glance widget, inspecting live telemetry,
 * managing [android.appwidget.AppWidgetHost] IDs, and inspecting installed AppWidget providers.
 */
@Composable
internal fun GlanceWidgetTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val widgetHostLab = remember(context) { AppWidgetHostLab(context) }
    val hostState by widgetHostLab.state.collectAsStateWithLifecycle()

    DisposableEffect(widgetHostLab) {
        onDispose { widgetHostLab.release() }
    }

    var snapshot by remember { mutableStateOf(DeviceStatusTelemetryReader.readSnapshot(context)) }
    var activeWidgetCount by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var selectedProviderComponent by remember { mutableStateOf<String?>(null) }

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
            widgetHostLab.refreshProviders()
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

        item {
            LabSectionCard(
                title = "AppWidgetHost & Manager Lab",
                subtitle = hostState.previewStatus,
                icon = Icons.Default.Widgets,
                badge = {
                    LabStatusBadge(
                        text = "${hostState.installedProviders.size} providers",
                        tone = LabTone.INFO,
                    )
                },
            ) {
                LabBooleanList(
                    "Pin AppWidget Supported" to hostState.isPinSupported,
                    "AppWidgetHost Listening" to hostState.hostListening,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "Allocated Host IDs" to if (hostState.allocatedWidgetIds.isEmpty()) "None" else hostState.allocatedWidgetIds.joinToString(", "),
                    "Profile Providers (API 26+)" to "${hostState.profileProviderCount}",
                    "Widget Preview (API 35+)" to hostState.widgetPreviewSummary,
                    "Partial Update" to hostState.partialUpdateStatus,
                    monospace = true,
                )
                LabSwitchRow(
                    title = "AppWidgetHost Listening",
                    subtitle = "Calls startListening() / stopListening() on AppWidgetHost",
                    checked = hostState.hostListening,
                    onCheckedChange = { listening ->
                        widgetHostLab.setHostListening(listening)
                    },
                )
                val targetPreviewComponent = remember(selectedProviderComponent, context) {
                    selectedProviderComponent?.let { ComponentName.unflattenFromString(it) }
                        ?: ComponentName(context, DeviceStatusGlanceWidgetReceiver::class.java)
                }
                LabActionRow(
                    listOf(
                        LabAction("Allocate ID", {
                            widgetHostLab.allocateWidgetId()
                                .onSuccess { id -> onShowMessage("Allocated AppWidget ID #$id") }
                                .onFailure { onShowMessage("Allocate failed: ${it.message}") }
                        }, Icons.Default.Add),
                        LabAction("Delete Last ID", {
                            val lastId = hostState.allocatedWidgetIds.lastOrNull()
                            if (lastId != null) {
                                widgetHostLab.deleteWidgetId(lastId)
                                onShowMessage("Deleted AppWidget ID #$lastId")
                            } else {
                                onShowMessage("No allocated AppWidget IDs to delete.")
                            }
                        }, Icons.Default.Delete, LabActionStyle.OUTLINED, enabled = hostState.allocatedWidgetIds.isNotEmpty()),
                        LabAction("Refresh Providers", {
                            val refreshed = widgetHostLab.refreshProviders()
                            onShowMessage("Discovered ${refreshed.installedProviders.size} AppWidget provider(s).")
                        }, Icons.Default.Refresh, LabActionStyle.TONAL),
                        LabAction("Set Preview (35+)", {
                            widgetHostLab.setWidgetPreview(targetPreviewComponent, "DroidSample ${snapshot.batteryPercent}%")
                                .onSuccess { ok -> onShowMessage("setWidgetPreview: $ok") }
                                .onFailure { onShowMessage("setWidgetPreview failed: ${it.message}") }
                        }, Icons.Default.Widgets, LabActionStyle.TONAL),
                        LabAction("Get Preview (35+)", {
                            val present = widgetHostLab.hasGeneratedPreview(targetPreviewComponent)
                            onShowMessage("getWidgetPreview present=$present")
                        }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                        LabAction("Remove Preview (35+)", {
                            widgetHostLab.removeWidgetPreview(targetPreviewComponent)
                                .onSuccess { onShowMessage("Removed widget preview.") }
                                .onFailure { onShowMessage("removeWidgetPreview failed: ${it.message}") }
                        }, Icons.Default.Delete, LabActionStyle.OUTLINED),
                        LabAction("Partial Update", {
                            val lastId = hostState.allocatedWidgetIds.lastOrNull()
                            if (lastId != null) {
                                widgetHostLab.partiallyUpdateWidget(lastId, "Battery ${snapshot.batteryPercent}%")
                                    .onSuccess { onShowMessage("partiallyUpdateAppWidget dispatched for #$lastId") }
                                    .onFailure { onShowMessage("Partial update failed: ${it.message}") }
                            } else {
                                onShowMessage("Allocate a widget ID first.")
                            }
                        }, Icons.Default.Refresh, LabActionStyle.OUTLINED, enabled = hostState.allocatedWidgetIds.isNotEmpty()),
                    ),
                )

                val previewId = hostState.allocatedWidgetIds.lastOrNull()
                val previewInfo = selectedProviderComponent?.let { widgetHostLab.findProviderInfo(it) }
                if (previewId != null && previewInfo != null) {
                    Text(
                        text = "AppWidgetHostView Preview (ID #$previewId)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AndroidView(
                        factory = { ctx ->
                            widgetHostLab.createHostView(ctx, previewId, previewInfo)
                                ?: android.widget.TextView(ctx).apply { text = "HostView unavailable" }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp, max = 180.dp),
                    )
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "Installed AppWidget Providers (${hostState.installedProviders.size})",
                icon = Icons.Default.Widgets,
                initialExpanded = false,
            ) {
                if (hostState.installedProviders.isEmpty()) {
                    Text(
                        text = "No AppWidget providers reported on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    hostState.installedProviders.take(12).forEachIndexed { index, provider ->
                        if (index > 0) HorizontalDivider()
                        AppWidgetProviderRow(
                            provider = provider,
                            onPreview = {
                                selectedProviderComponent = provider.providerComponent
                                onShowMessage("Selected ${provider.label} for AppWidgetHostView preview.")
                            },
                            onPin = {
                                val cn = ComponentName.unflattenFromString(provider.providerComponent)
                                if (cn != null) {
                                    val hasPreview = widgetHostLab.hasGeneratedPreview(cn)
                                    widgetHostLab.requestPinProvider(cn)
                                        .onSuccess { ok ->
                                            onShowMessage(
                                                if (ok) "Pin requested for ${provider.label} (API 35 preview=$hasPreview)."
                                                else "Launcher does not support pinning ${provider.label}.",
                                            )
                                        }
                                        .onFailure { onShowMessage("Pin failed: ${it.message}") }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Row displaying metadata and pin/preview actions for an [AppWidgetProviderSummary].
 */
@Composable
private fun AppWidgetProviderRow(
    provider: AppWidgetProviderSummary,
    onPreview: () -> Unit,
    onPin: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
        Text(text = provider.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        LabKeyValueList(
            "Component" to provider.providerComponent,
            "Package" to provider.packageName,
            "Description" to provider.description,
            "Min Size" to "${provider.minWidthDp} × ${provider.minHeightDp} dp",
            "Target Cells" to "${provider.targetCellWidth} × ${provider.targetCellHeight}",
            "Resize / Category" to "${provider.resizeModeLabel} • ${provider.categoryLabel}",
            "Configurable" to if (provider.isConfigurable) "Yes" else "No",
            monospace = true,
        )
        LabQuickActions(
            "Preview in Host" to onPreview,
            "Request Pin" to onPin,
            style = LabActionStyle.OUTLINED,
        )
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
