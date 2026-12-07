package com.example.droidsample.ui.systempro

import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.systempro.PowerAndThermalLab
import com.example.droidsample.systempro.ProcessAndExitDiagnostics
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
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
    modifier: Modifier = Modifier,
) {
    val thermalFlow = remember(powerLab) { powerLab.observeThermalStatus() }
    val liveThermalStatus by thermalFlow.collectAsStateWithLifecycle(
        initialValue = powerLab.getCurrentThermalStatus(),
    )
    val wakeLockState by powerLab.wakeLockState.collectAsStateWithLifecycle()

    var forecastSeconds by remember { mutableFloatStateOf(10f) }
    var headroomSec by remember { mutableStateOf(powerLab.getThermalHeadroom(10)) }
    var snapshot by remember { mutableStateOf(powerLab.buildSnapshot(diagnostics = diagnostics, forecastSeconds = 10)) }

    var wakeLockTag by remember { mutableStateOf("DroidSample:SystemProWakeLock") }
    var wakeLockTimeoutSec by remember { mutableFloatStateOf(30f) }
    var wakeLockFeedback by remember { mutableStateOf<String?>(null) }

    val thermalName = powerLab.mapThermalStatusName(liveThermalStatus)
    val isThermalElevated = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        liveThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
    val forecastInt = forecastSeconds.roundToInt().coerceIn(0, 60)
    val timeoutSec = wakeLockTimeoutSec.roundToInt().coerceIn(1, 600)

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Live Thermal Status & Forecast",
                badge = {
                    LabStatusBadge(
                        text = thermalName,
                        tone = if (isThermalElevated) LabTone.ERROR else LabTone.SUCCESS,
                    )
                },
            ) {
                LabKeyValueRow("Thermal Status Code (API 29+)", liveThermalStatus.toString())
                LabLabeledSlider(
                    label = "Headroom Forecast Window",
                    value = forecastSeconds,
                    onValueChange = {
                        forecastSeconds = it
                        headroomSec = powerLab.getThermalHeadroom(it.roundToInt())
                    },
                    valueText = "${forecastInt}s",
                    valueRange = 0f..60f,
                )
                LabKeyValueRow(
                    label = "Thermal Headroom (API 30+)",
                    value = headroomSec?.let { String.format(Locale.US, "%.2f", it) }
                        ?: if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) "Requires API 30+" else "Unavailable / NaN",
                )
                LabQuickActions(
                    "Sample Thermal Headroom & Snapshot" to {
                        headroomSec = powerLab.getThermalHeadroom(forecastInt)
                        snapshot = powerLab.buildSnapshot(diagnostics = diagnostics, forecastSeconds = forecastInt)
                    },
                    style = LabActionStyle.OUTLINED,
                )
            }
        }

        item {
            LabSectionCard(title = "Doze, Battery Saver & Power Snapshot") {
                LabBooleanList(
                    "Power Save Mode (Battery Saver)" to snapshot.isPowerSaveMode,
                    "Device Idle Mode (Doze)" to snapshot.isDeviceIdleMode,
                    "Interactive (Screen On)" to snapshot.isInteractive,
                    "Ignoring Battery Optimizations" to snapshot.isIgnoringBatteryOptimizations,
                    trueLabel = "true",
                    falseLabel = "false",
                )
                LabKeyValueList(
                    "Snapshot Thermal Status" to "${snapshot.thermalStatusName} (${snapshot.thermalStatus})",
                    "Snapshot Thermal Headroom" to (snapshot.thermalHeadroomSec?.let { String.format(Locale.US, "%.2f s", it) } ?: "Unavailable"),
                    "App Standby Bucket" to "${snapshot.appStandbyBucketName} (${snapshot.appStandbyBucket})",
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Refresh Power Snapshot", {
                            snapshot = powerLab.buildSnapshot(diagnostics = diagnostics, forecastSeconds = forecastInt)
                        }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "Partial WakeLock Lab",
                badge = {
                    LabStatusBadge(
                        text = if (wakeLockState.isHeld) "HELD" else "RELEASED",
                        tone = if (wakeLockState.isHeld) LabTone.WARNING else LabTone.NEUTRAL,
                    )
                },
            ) {
                LabTextField(value = wakeLockTag, onValueChange = { wakeLockTag = it }, label = "WakeLock Tag")
                LabLabeledSlider(
                    label = "Timeout (1s..600s)",
                    value = wakeLockTimeoutSec,
                    onValueChange = { wakeLockTimeoutSec = it },
                    valueText = "${timeoutSec}s",
                    valueRange = 1f..600f,
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Acquire", {
                            val result = powerLab.acquirePartialWakeLock(tag = wakeLockTag, timeoutMs = timeoutSec * 1_000L)
                            wakeLockFeedback = result.fold(
                                onSuccess = { "Acquired '${it.tag}' for ${it.timeoutMs / 1000}s" },
                                onFailure = { "Acquire failed: ${it.message}" },
                            )
                        }),
                        LabAction("Release", {
                            powerLab.releaseWakeLock()
                            wakeLockFeedback = "WakeLock released"
                        }, style = LabActionStyle.OUTLINED, enabled = wakeLockState.isHeld),
                    ),
                )
                LabKeyValueList(
                    "Active Tag" to (wakeLockState.tag ?: "None"),
                    "Timeout / Acquired" to if (wakeLockState.isHeld && wakeLockState.acquiredAtMs != null) {
                        "${wakeLockState.timeoutMs / 1000}s @ ${LabFormatters.formatTimestamp(wakeLockState.acquiredAtMs!!, withDate = true)}"
                    } else {
                        "Inactive"
                    },
                )
                wakeLockFeedback?.let { LabBanner(message = it, tone = LabTone.INFO) }
            }
        }
    }
}
