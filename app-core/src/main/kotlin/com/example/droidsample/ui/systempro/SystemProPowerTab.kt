package com.example.droidsample.ui.systempro

import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.PowerAndThermalLab
import com.example.droidsample.systempro.ProcessAndExitDiagnostics
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive tab for live thermal status observation, thermal headroom forecasting,
 * Doze / Battery Saver inspection, and timeout-guarded partial `WakeLock` controls.
 */
@Composable
internal fun PowerAndThermalTab(
    powerLab: PowerAndThermalLab,
    diagnostics: ProcessAndExitDiagnostics,
    modifier: Modifier = Modifier
) {
    val thermalFlow = remember(powerLab) { powerLab.observeThermalStatus() }
    val liveThermalStatus by thermalFlow.collectAsStateWithLifecycle(
        initialValue = powerLab.getCurrentThermalStatus()
    )
    val wakeLockState by powerLab.wakeLockState.collectAsStateWithLifecycle()

    var forecastSeconds by remember { mutableFloatStateOf(10f) }
    var headroomSec by remember {
        mutableStateOf(powerLab.getThermalHeadroom(10))
    }
    var snapshot by remember {
        mutableStateOf(powerLab.buildSnapshot(diagnostics = diagnostics, forecastSeconds = 10))
    }

    var wakeLockTag by remember { mutableStateOf("DroidSample:SystemProWakeLock") }
    var wakeLockTimeoutSec by remember { mutableFloatStateOf(30f) }
    var wakeLockFeedback by remember { mutableStateOf<String?>(null) }

    val thermalName = powerLab.mapThermalStatusName(liveThermalStatus)
    val isThermalElevated = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        liveThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SystemProSectionCard(
                title = "Live Thermal Status & Forecast",
                trailing = {
                    SystemProStatusChip(
                        text = thermalName,
                        containerColor = if (isThermalElevated) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (isThermalElevated) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
            ) {
                SystemProKeyValueRow(
                    label = "Thermal Status Code (API 29+)",
                    value = liveThermalStatus.toString()
                )
                val forecastInt = forecastSeconds.roundToInt().coerceIn(0, 60)
                Text(
                    text = "Headroom Forecast Window: ${forecastInt}s",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = forecastSeconds,
                    onValueChange = {
                        forecastSeconds = it
                        headroomSec = powerLab.getThermalHeadroom(it.roundToInt())
                    },
                    valueRange = 0f..60f
                )
                SystemProKeyValueRow(
                    label = "Thermal Headroom (API 30+)",
                    value = headroomSec?.let { String.format(Locale.US, "%.2f", it) }
                        ?: if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                            "Requires API 30+"
                        } else {
                            "Unavailable / NaN"
                        }
                )
                OutlinedButton(
                    onClick = {
                        headroomSec = powerLab.getThermalHeadroom(forecastInt)
                        snapshot = powerLab.buildSnapshot(
                            diagnostics = diagnostics,
                            forecastSeconds = forecastInt
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sample Thermal Headroom & Snapshot")
                }
            }
        }

        item {
            SystemProSectionCard(
                title = "Doze, Battery Saver & Power Snapshot"
            ) {
                SystemProKeyValueRow(
                    label = "Power Save Mode (Battery Saver)",
                    value = snapshot.isPowerSaveMode.toString()
                )
                SystemProKeyValueRow(
                    label = "Device Idle Mode (Doze)",
                    value = snapshot.isDeviceIdleMode.toString()
                )
                SystemProKeyValueRow(
                    label = "Interactive (Screen On)",
                    value = snapshot.isInteractive.toString()
                )
                SystemProKeyValueRow(
                    label = "Ignoring Battery Optimizations",
                    value = snapshot.isIgnoringBatteryOptimizations.toString()
                )
                SystemProKeyValueRow(
                    label = "App Standby Bucket",
                    value = "${snapshot.appStandbyBucketName} (${snapshot.appStandbyBucket})"
                )
                Button(
                    onClick = {
                        val forecastInt = forecastSeconds.roundToInt().coerceIn(0, 60)
                        snapshot = powerLab.buildSnapshot(
                            diagnostics = diagnostics,
                            forecastSeconds = forecastInt
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Power Snapshot")
                }
            }
        }

        item {
            SystemProSectionCard(
                title = "Partial WakeLock Lab",
                trailing = {
                    SystemProStatusChip(
                        text = if (wakeLockState.isHeld) "HELD" else "RELEASED",
                        containerColor = if (wakeLockState.isHeld) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        contentColor = if (wakeLockState.isHeld) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            ) {
                OutlinedTextField(
                    value = wakeLockTag,
                    onValueChange = { wakeLockTag = it },
                    label = { Text("WakeLock Tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val timeoutSec = wakeLockTimeoutSec.roundToInt().coerceIn(1, 600)
                Text(
                    text = "Timeout: ${timeoutSec}s (clamped 1s..600s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = wakeLockTimeoutSec,
                    onValueChange = { wakeLockTimeoutSec = it },
                    valueRange = 1f..600f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val result = powerLab.acquirePartialWakeLock(
                                tag = wakeLockTag,
                                timeoutMs = timeoutSec * 1_000L
                            )
                            wakeLockFeedback = result.fold(
                                onSuccess = { "Acquired '${it.tag}' for ${it.timeoutMs / 1000}s" },
                                onFailure = { "Acquire failed: ${it.message}" }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Acquire")
                    }
                    OutlinedButton(
                        onClick = {
                            powerLab.releaseWakeLock()
                            wakeLockFeedback = "WakeLock released"
                        },
                        enabled = wakeLockState.isHeld,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Release")
                    }
                }
                SystemProKeyValueRow(
                    label = "Active Tag",
                    value = wakeLockState.tag ?: "None"
                )
                SystemProKeyValueRow(
                    label = "Timeout / Acquired",
                    value = if (wakeLockState.isHeld && wakeLockState.acquiredAtMs != null) {
                        "${wakeLockState.timeoutMs / 1000}s @ ${formatSystemProTimestamp(wakeLockState.acquiredAtMs!!)}"
                    } else {
                        "Inactive"
                    }
                )
                if (wakeLockFeedback != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = wakeLockFeedback!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}
