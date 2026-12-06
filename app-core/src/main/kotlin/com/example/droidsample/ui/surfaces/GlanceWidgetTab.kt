package com.example.droidsample.ui.surfaces

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import com.example.droidsample.surfaces.AppShortcutsManager
import com.example.droidsample.surfaces.DeviceStatusGlanceWidget
import com.example.droidsample.surfaces.DeviceStatusTelemetryReader
import com.example.droidsample.surfaces.WidgetTelemetrySnapshot
import com.example.droidsample.surfaces.requestPinGlanceWidget
import kotlinx.coroutines.launch

/**
 * Interactive tab for previewing the Glance widget, inspecting live telemetry, and triggering widget actions.
 */
@Composable
internal fun GlanceWidgetTab(
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var snapshot by remember {
        mutableStateOf(DeviceStatusTelemetryReader.readSnapshot(context))
    }
    var activeWidgetCount by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var hasPhoneStatePermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPhoneStatePermission = granted
        snapshot = DeviceStatusTelemetryReader.readSnapshot(context)
        onShowMessage(
            if (granted) {
                "READ_PHONE_STATE granted; SIM count refreshed."
            } else {
                "READ_PHONE_STATE denied; SIM count defaults to 0."
            },
        )
    }

    suspend fun refreshTelemetryAndWidgets(pushUpdate: Boolean) {
        isRefreshing = true
        try {
            snapshot = DeviceStatusTelemetryReader.readSnapshot(context)
            val ids = runCatching {
                GlanceAppWidgetManager(context).getGlanceIds(DeviceStatusGlanceWidget::class.java)
            }.getOrDefault(emptyList())
            activeWidgetCount = ids.size
            if (pushUpdate) {
                runCatching {
                    DeviceStatusGlanceWidget().updateAll(context)
                }.onSuccess {
                    onShowMessage("Telemetry refreshed and ${ids.size} widget(s) updated.")
                }.onFailure { error ->
                    onShowMessage("Telemetry refreshed; widget update failed: ${error.message}")
                }
            }
        } finally {
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        refreshTelemetryAndWidgets(pushUpdate = false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GlanceWidgetPreviewCard(
            snapshot = snapshot,
            activeWidgetCount = activeWidgetCount,
            onRefreshClick = {
                coroutineScope.launch {
                    refreshTelemetryAndWidgets(pushUpdate = true)
                }
            },
        )

        LiveTelemetryCard(
            snapshot = snapshot,
            hasPhoneStatePermission = hasPhoneStatePermission,
            onRequestPhonePermission = {
                permissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            },
        )

        WidgetActionsCard(
            isRefreshing = isRefreshing,
            isPinSupportedApi = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
            onRefreshWidgets = {
                coroutineScope.launch {
                    refreshTelemetryAndWidgets(pushUpdate = true)
                }
            },
            onPinWidget = {
                coroutineScope.launch {
                    requestPinGlanceWidget(context)
                        .onSuccess { requested ->
                            onShowMessage(
                                if (requested) {
                                    "Pin widget request sent to launcher."
                                } else {
                                    "Pinning Glance widgets requires Android 8.0+ (API 26+) and a supported launcher."
                                },
                            )
                        }
                        .onFailure { error ->
                            onShowMessage("Failed to pin widget: ${error.message ?: "Unknown error"}")
                        }
                }
            },
            onTestDeepLink = {
                val intent = AppShortcutsManager.buildDeepLinkIntent(context, "surfaces")
                runCatching {
                    context.startActivity(intent)
                }.onFailure { error ->
                    onShowMessage("Could not open deep link: ${error.message ?: "No handler"}")
                }
            },
        )
    }
}

/**
 * Elevated card showing a live preview of the Glance widget from [snapshot] and [activeWidgetCount].
 */
@Composable
private fun GlanceWidgetPreviewCard(
    snapshot: WidgetTelemetrySnapshot,
    activeWidgetCount: Int,
    onRefreshClick: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Glance Widget Preview",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "$activeWidgetCount active",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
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
                        FilledTonalButton(
                            onClick = onRefreshClick,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh")
                        }
                    }

                    val chargingLabel = if (snapshot.isCharging) "Charging" else "Discharging"
                    Text(
                        text = "Battery: ${snapshot.batteryPercent}% ($chargingLabel)",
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
}

/**
 * Card displaying live [WidgetTelemetrySnapshot] metrics and a phone-state permission prompt if needed.
 */
@Composable
private fun LiveTelemetryCard(
    snapshot: WidgetTelemetrySnapshot,
    hasPhoneStatePermission: Boolean,
    onRequestPhonePermission: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "DeviceStatusTelemetryReader",
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (snapshot.isCharging) {
                        Icons.Filled.BatteryChargingFull
                    } else {
                        Icons.Filled.BatteryStd
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Battery: ${snapshot.batteryPercent}% (${if (snapshot.isCharging) "Charging" else "Discharging"})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { snapshot.batteryPercent.coerceIn(0, 100) / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            HorizontalDivider()

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Network Transport: ${snapshot.networkType}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SimCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                    Text(
                        text = "Active SIMs: ${snapshot.activeSimCount}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (!hasPhoneStatePermission) {
                    OutlinedButton(onClick = onRequestPhonePermission) {
                        Text("Grant READ_PHONE_STATE")
                    }
                }
            }

            if (!hasPhoneStatePermission) {
                Text(
                    text = "READ_PHONE_STATE is not granted; SIM count falls back to 0 safely.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Card providing controls to refresh active Glance widgets, pin the widget, or test its deep link.
 */
@Composable
private fun WidgetActionsCard(
    isRefreshing: Boolean,
    isPinSupportedApi: Boolean,
    onRefreshWidgets: () -> Unit,
    onPinWidget: () -> Unit,
    onTestDeepLink: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Widget Controls",
                style = MaterialTheme.typography.titleMedium,
            )

            Button(
                onClick = onRefreshWidgets,
                enabled = !isRefreshing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isRefreshing) "Updating..." else "Refresh Snapshot & Update All Widgets")
            }

            FilledTonalButton(
                onClick = onPinWidget,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.PushPin, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Pin Glance Widget to Home Screen")
            }

            if (!isPinSupportedApi) {
                Text(
                    text = "Pinning AppWidgets requires Android 8.0 (API 26+).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedButton(
                onClick = onTestDeepLink,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Launch Widget Deep Link (droidsample://route/surfaces)")
            }
        }
    }
}
